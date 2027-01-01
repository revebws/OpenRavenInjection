package io.github.raveninjection.agent;

import io.github.raveninjection.asm.ClassReader;
import io.github.raveninjection.asm.ClassWriter;
import io.github.raveninjection.asm.Type;
import io.github.raveninjection.asm.commons.ClassRemapper;
import io.github.raveninjection.asm.commons.Remapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.security.MessageDigest;
import java.security.cert.Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

final class PayloadLoader extends URLClassLoader {
   private final RuntimeNamespace names;
   private final ClassLoader shared;
   private final CodeSource codeSource;
   private final Map<String, byte[]> classes = new ConcurrentHashMap<>();
   private final Map<String, byte[]> generated = new HashMap<>();
   private final JarFile source;
   private AccessorLinks accessors;
   private String qaDigest;
   private volatile Map<String, String> witness;
   private final Set<String> recorded = ConcurrentHashMap.newKeySet();
   private final Remapper recorder = new Remapper(589824) {
      @Override
      public String map(String text) {
         return PayloadLoader.this.record("c\u0000" + text, PayloadLoader.this.names.map(text));
      }

      @Override
      public String mapFieldName(String text, String text2, String text3) {
         return PayloadLoader.this.record("f\u0000" + text + "\u0000" + text2 + "\u0000" + text3, PayloadLoader.this.names.mapFieldName(text, text2, text3));
      }

      @Override
      public String mapMethodName(String text, String text2, String text3) {
         return PayloadLoader.this.record("m\u0000" + text + "\u0000" + text2 + "\u0000" + text3, PayloadLoader.this.names.mapMethodName(text, text2, text3));
      }
   };
   private static final String ADAPTED = "io/github/raveninjection/client/runtime/InjectionResources";
   private volatile FutureTask<Boolean> restoring;

   PayloadLoader(Path path, ClassLoader classLoader, RuntimeNamespace runtimeNamespace) throws Exception {
      super(new URL[]{path.toUri().toURL()}, classLoader);
      this.names = runtimeNamespace;
      this.shared = PayloadLoader.class.getClassLoader();
      this.codeSource = new CodeSource(path.toUri().toURL(), (Certificate[])null);
      this.source = new JarFile(path.toFile());
      runtimeNamespace.addPayloadHierarchy(this.source);
   }

   @Override
   protected Class<?> loadClass(String text, boolean flag) throws ClassNotFoundException {
      synchronized (this.getClassLoadingLock(text)) {
         Class loadedClass = this.findLoadedClass(text);
         if (loadedClass == null && (owned(text) || this.generated.containsKey(text.replace('.', '/')))) {
            try {
               loadedClass = this.findClass(text);
            } catch (ClassNotFoundException exception) {
            }
         }

         if (loadedClass == null) {
            try {
               loadedClass = this.getParent().loadClass(text);
            } catch (ClassNotFoundException exception2) {
               loadedClass = this.shared.loadClass(text);
            }
         }

         if (flag) {
            this.resolveClass(loadedClass);
         }

         return loadedClass;
      }
   }

   @Override
   protected Class<?> findClass(String text) throws ClassNotFoundException {
      try {
         byte[] byteValues = this.generated.get(text.replace('.', '/'));
         if (byteValues == null) {
            byteValues = this.mappedBytes(text.replace('.', '/'));
         }

         if (this.accessors != null
            && (owned(text) || this.generated.containsKey(text.replace('.', '/')))
            && !this.accessors.isAccessor(text.replace('.', '/'))) {
            byteValues = this.accessors.adapt(byteValues);
         }

         return this.defineClass(text, byteValues, 0, byteValues.length, this.codeSource);
      } catch (IOException exception) {
         throw new ClassNotFoundException(text, exception);
      }
   }

   void addGenerated(String text, byte[] bytes) {
      this.generated.put(text, bytes);
   }

   RuntimeNamespace names() {
      return this.names;
   }

   boolean hasClass(String text) {
      return this.source.getJarEntry(text + ".class") != null;
   }

   void accessors(AccessorLinks accessorLinks) {
      this.accessors = accessorLinks;
   }

   synchronized void loadQaArchive(Path path) throws Exception {
      byte[] allBytes = Files.readAllBytes(path);
      String text = Arrays.toString(MessageDigest.getInstance("SHA-256").digest(allBytes));
      if (this.qaDigest != null) {
         if (!this.qaDigest.equals(text)) {
            throw new IllegalStateException("Restart the isolated game before loading an updated QA archive");
         }
      } else {
         try (JarFile jarFile = new JarFile(path.toFile())) {
            this.names.addPayloadHierarchy(jarFile);
            LinkedHashMap linkedHashMap = new LinkedHashMap();
            Enumeration enumeration = jarFile.entries();

            while (enumeration.hasMoreElements()) {
               JarEntry jarEntry = (JarEntry)enumeration.nextElement();
               if (jarEntry.getName().endsWith(".class") && !jarEntry.getName().startsWith("META-INF/")) {
                  if (this.source.getJarEntry(jarEntry.getName()) != null) {
                     throw new IllegalArgumentException("The QA archive contains an application class: " + jarEntry.getName());
                  }

                  byte[] byteValues;
                  try (InputStream inputStream = jarFile.getInputStream(jarEntry)) {
                     ClassReader classReader = new ClassReader(inputStream);
                     if (classReader.readUnsignedShort(6) > 52) {
                        throw new IllegalArgumentException("The QA archive must target Java 8");
                     }

                     ClassWriter classWriter = new ClassWriter(0);
                     classReader.accept(new ClassRemapper(classWriter, this.names), 0);
                     byteValues = classWriter.toByteArray();
                  }

                  linkedHashMap.put(jarEntry.getName().substring(0, jarEntry.getName().length() - 6), byteValues);
               }
            }

            this.generated.putAll(linkedHashMap);
            this.qaDigest = text;
         }
      }
   }

   byte[] mappedBytes(String text) throws IOException {
      try {
         return this.classes.computeIfAbsent(text, value -> {
            try {
               return this.readMappedBytes(value);
            } catch (IOException exception) {
               throw new UncheckedIOException(exception);
            }
         });
      } catch (UncheckedIOException exception2) {
         throw exception2.getCause();
      }
   }

   private byte[] readMappedBytes(String text) throws IOException {
      JarEntry jarEntry = this.source.getJarEntry(text + ".class");
      if (jarEntry == null) {
         throw new IOException("Client class is missing: " + text);
      }

      byte[] byteValues;
      try (InputStream inputStream = this.source.getInputStream(jarEntry)) {
         ClassReader classReader = new ClassReader(inputStream);
         ClassWriter classWriter = new ClassWriter(0);
         boolean flag = this.witness != null;
         classReader.accept(new ClassRemapper(classWriter, flag ? this.recorder : this.names), 0);
         byteValues = classWriter.toByteArray();
         if (flag) {
            this.recorded.add(text);
         }
      }

      if (text.equals("io/github/raveninjection/client/runtime/InjectionResources")) {
         try {
            byteValues = ResourcePackAdapter.adapt(byteValues, this.getParent().loadClass(this.names.map("net/minecraft/client/resources/IResourcePack").replace('/', '.')));
         } catch (ClassNotFoundException exception) {
            throw new IOException("The client resource pack interface is missing", exception);
         }
      }

      return byteValues;
   }

   private String record(String text, String text2) {
      Map witness2 = this.witness;
      if (witness2 != null) {
         witness2.putIfAbsent(text, text2);
      }

      return text2;
   }

   boolean restorePrepared(Path path, String text) {
      this.witness = new ConcurrentHashMap<>();
      boolean flag = this.restore(path, text);
      if (flag) {
         this.witness = null;
      }

      return flag;
   }

   void restorePreparedLater(Path path, String text) {
      this.witness = new ConcurrentHashMap<>();
      FutureTask futureTask = new FutureTask<>(() -> {
         boolean flag = this.restore(path, text);
         if (flag) {
            this.witness = null;
         }

         return flag;
      });
      this.restoring = futureTask;
      Thread thread = new Thread(futureTask, "Raven payload cache restore");
      thread.setDaemon(true);
      thread.start();
   }

   Boolean preparedRestored() {
      FutureTask restoring2 = this.restoring;
      if (restoring2 == null) {
         return null;
      }

      boolean flag = false;

      try {
         while (true) {
            try {
               return (Boolean)restoring2.get();
            } catch (InterruptedException exception) {
               flag = true;
            }
         }
      } catch (ExecutionException exception2) {
         return false;
      } finally {
         if (flag) {
            Thread.currentThread().interrupt();
         }
      }
   }

   private boolean restore(Path path, String text) {
      HashMap hashMap = new HashMap();
      boolean flag = PreparedCache.read(path, text, value -> {
         Map witness = PreparedCache.readWitness(value);

         for (Entry entry : ((java.util.Map<?, ?>) witness).entrySet()) {
            if (!((String)entry.getValue()).equals(this.ask((String)entry.getKey()))) {
               return false;
            }
         }

         int int2 = value.readInt();
         if (int2 >= 0 && int2 <= 1000000) {
            for (int i = 0; i < int2; i++) {
               String string = PreparedCache.readString(value);
               byte[] bytes = PreparedCache.readBytes(value);
               if (string.equals("io/github/raveninjection/client/runtime/InjectionResources") || this.source.getJarEntry(string + ".class") == null) {
                  return false;
               }

               hashMap.put(string, bytes);
            }

            return true;
         } else {
            return false;
         }
      });
      if (flag) {
         for (Entry entry2 : ((java.util.Map<?, ?>) hashMap).entrySet()) {
            this.classes.putIfAbsent((String)entry2.getKey(), (byte[])entry2.getValue());
         }
      }

      return flag;
   }

   private String ask(String text) {
      String[] texts = text.split("\u0000", -1);
      if (texts[0].equals("c") && texts.length == 2) {
         return this.names.map(texts[1]);
      } else if (texts[0].equals("f") && texts.length == 4) {
         return this.names.mapFieldName(texts[1], texts[2], texts[3]);
      } else {
         return texts[0].equals("m") && texts.length == 4 ? this.names.mapMethodName(texts[1], texts[2], texts[3]) : null;
      }
   }

   void storePrepared(Path path, String text) {
      Map witness2 = this.witness;
      this.witness = null;
      if (witness2 != null) {
         HashMap hashMap = new HashMap(witness2);
         TreeMap treeMap = new TreeMap();

         for (String text2 : this.recorded) {
            byte[] byteValues = this.classes.get(text2);
            if (byteValues != null && !text2.equals("io/github/raveninjection/client/runtime/InjectionResources")) {
               treeMap.put(text2, byteValues);
            }
         }

         if (!treeMap.isEmpty()) {
            PreparedCache.writeLater("Raven payload cache", path, text, value -> {
               PreparedCache.writeWitness(value, hashMap);
               value.writeInt(treeMap.size());

               for (Entry entry : ((java.util.Map<?, ?>) treeMap).entrySet()) {
                  PreparedCache.writeString(value, (String)entry.getKey());
                  PreparedCache.writeBytes(value, (byte[])entry.getValue());
               }
            });
         }
      }
   }

   void configureAliases() throws Exception {
      Class type = this.loadClass("io.github.raveninjection.client.platform.NativeRuntime");
      type.getMethod("configureInjection", Map.class, Map.class).invoke(null, this.names.classAliases(), this.names.fieldAliases(this.source));
   }

   Map<String, Object> verify() throws Exception {
      this.configureAliases();
      Class type = Class.forName("keystrokesmod.Raven", false, this);
      Class type2 = Class.forName("keystrokesmod.module.ModuleManager", false, this);
      Class type3 = Class.forName("io.github.raveninjection.client.gui.DropdownLayout", false, this);
      Class type4 = this.loadClass("io.github.raveninjection.client.platform.NativeSymbols");
      Class type5 = this.getParent().loadClass(this.names.map("net/minecraft/client/Minecraft").replace('/', '.'));
      Object object = type4.getMethod("className", Class.class).invoke(null, type5);
      if (!"net.minecraft.client.Minecraft".equals(object)) {
         throw new IllegalStateException("Injected class alias provider failed");
      }

      if (type.getClassLoader() == this && type2.getClassLoader() == this && type3.getClassLoader() == this) {
         if (this.findResource("assets/raveninjection/fonts/Inter-SemiBold.ttf") != null && this.findResource("assets/raveninjection/gui/atlas.png") != null) {
            LinkedHashMap linkedHashMap = new LinkedHashMap();
            linkedHashMap.put("payloadClassLoaderVerified", true);
            linkedHashMap.put("nativeAliasProviderVerified", true);
            linkedHashMap.put("clientAndDropdownLinked", true);
            linkedHashMap.put("uiResourcesAvailable", true);
            Class type6 = this.getParent().loadClass(this.names.map("net/minecraft/client/resources/IResourcePack").replace('/', '.'));
            ArrayList arrayList = new ArrayList();

            for (Method method : type6.getDeclaredMethods()) {
               arrayList.add(method.getName() + Type.getMethodDescriptor(method));
               if (method.getName().equals("getImageDataIfExists")) {
                  ArrayList arrayList2 = new ArrayList();

                  for (Method method2 : method.getReturnType().getDeclaredMethods()) {
                     arrayList2.add(method2.getName() + Type.getMethodDescriptor(method2));
                  }

                  for (Constructor constructor : method.getReturnType().getDeclaredConstructors()) {
                     arrayList2.add("<init>" + Type.getConstructorDescriptor(constructor));
                  }

                  Collections.sort(arrayList2);
                  linkedHashMap.put("resourceImageMethods", arrayList2);
               }
            }

            Collections.sort(arrayList);
            linkedHashMap.put("resourcePackInterfaceMethods", arrayList);
            return linkedHashMap;
         } else {
            throw new IllegalStateException("Client UI resources are missing");
         }
      } else {
         throw new IllegalStateException("The game resolved a different client payload");
      }
   }

   @Override
   public URL getResource(String text) {
      if (text.startsWith("assets/")) {
         URL resource = this.findResource(text);
         if (resource != null) {
            return resource;
         }
      }

      return super.getResource(text);
   }

   @Override
   public void close() throws IOException {
      this.source.close();
      super.close();
   }

   private static boolean owned(String text) {
      return text.startsWith("keystrokesmod.")
         || text.startsWith("io.github.raveninjection.client.")
         || text.startsWith("com.tires.")
         || text.startsWith("io.github.raveninjection.jvmdg.")
         || text.startsWith("xyz.wagyourtail.jvmdg.")
         || text.startsWith("org.java_websocket.")
         || text.startsWith("io.github.raveninjection.slf4j.")
         || text.startsWith("com.google.gson.")
         || text.startsWith("com.viaversion.")
         || text.startsWith("it.unimi.dsi.fastutil.")
         || text.startsWith("org.yaml.snakeyaml.")
         || text.startsWith("com.velocitypowered.")
         || text.startsWith("org.lwjgl.vulkan.")
         || text.startsWith("org.lwjgl.system.")
         || text.startsWith("org.lwjgl.util.shaderc.")
         || text.equals("org.lwjgl.PointerBuffer")
         || text.equals("org.lwjgl.CLongBuffer")
         || text.equals("org.lwjgl.BufferUtils")
         || text.startsWith("org.lwjgl.Version");
   }
}
