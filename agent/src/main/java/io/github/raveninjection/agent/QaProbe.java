package io.github.raveninjection.agent;

import io.github.raveninjection.asm.ClassReader;
import io.github.raveninjection.asm.ClassWriter;
import io.github.raveninjection.asm.commons.ClassRemapper;
import java.io.InputStream;
import java.lang.instrument.ClassDefinition;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

final class QaProbe {
   private QaProbe() {
   }

   static Map<String, Object> run(Instrumentation instrumentation, Class<?> type, Path path, Path path2, final boolean flag) throws Exception {
      final ClassLoader classLoader = RuntimeStateProbe.payload(type);
      if (classLoader == null) {
         throw new IllegalStateException("Inject Raven before starting the QA harness");
      }

      boolean flag2 = true;
      if (flag) {
         try (JarFile jarFile = new JarFile(path2.toFile())) {
            flag2 = jarFile.getJarEntry("META-INF/raven-qa/manual-stream") == null;
         }
      }

      final boolean flag3 = flag && flag2;
      if (flag) {
         Method declaredMethod = classLoader.getClass().getDeclaredMethod("loadQaArchive", Path.class);
         declaredMethod.setAccessible(true);

         try {
            declaredMethod.invoke(classLoader, path2);
         } catch (InvocationTargetException exception) {
            Throwable cause = exception.getCause();
            if (!(cause instanceof IllegalStateException) || cause.getMessage() == null || !cause.getMessage().startsWith("Restart the isolated game")) {
               throw new IllegalStateException("The QA archive could not be loaded", cause);
            }

            GameTasks.run(type, new RuntimeNamespace(type), new Consumer<Object>() {
               @Override
               public void accept(Object object) {
                  try {
                     classLoader.loadClass("io.github.raveninjection.client.qa.InjectedQa").getMethod("stop").invoke(null);
                  } catch (Exception exception2) {
                     throw new IllegalStateException("Stop QA before refreshing its classes", exception2);
                  }
               }
            });
            refresh(instrumentation, type, classLoader, path2);
         }
      }

      final CountDownLatch countDownLatch = new CountDownLatch(1);
      final AutoCloseable[] autoCloseables = new AutoCloseable[1];
      Map map = GameTasks.run(
         type,
         new RuntimeNamespace(type),
         new Consumer<Object>() {
            @Override
            public void accept(Object object) {
               try {
                  if (flag3) {
                     classLoader.loadClass("io.github.raveninjection.client.runtime.InjectionRuntime").getMethod("startStreamSpoofQa").invoke(null);
                  }

                  classLoader.loadClass("io.github.raveninjection.client.qa.InjectedQa").getMethod(flag ? "start" : "stop").invoke(null);
                  if (flag) {
                     autoCloseables[0] = (AutoCloseable)classLoader.loadClass("io.github.raveninjection.client.runtime.InjectionRuntime")
                        .getMethod("verifyFrames", int.class, Runnable.class)
                        .invoke(null, 8, (Runnable)countDownLatch::countDown);
                  }
               } catch (Throwable exception2) {
                  Throwable throwable = exception2;

                  while (throwable instanceof InvocationTargetException && throwable.getCause() != null) {
                     throwable = throwable.getCause();
                  }

                  throw new IllegalStateException("The isolated QA harness could not be " + (flag ? "started" : "stopped"), throwable);
               }
            }
         }
      );
      if (flag) {
         try {
            if (!countDownLatch.await(15L, TimeUnit.SECONDS)) {
               throw new IllegalStateException("The QA harness did not complete eight live frames");
            }

            map.putAll(GameTasks.run(type, new RuntimeNamespace(type), new Consumer<Object>() {
               @Override
               public void accept(Object object) {
                  try {
                     classLoader.loadClass("io.github.raveninjection.client.qa.InjectedQa").getMethod("assertHealthy").invoke(null);
                  } catch (Exception exception2) {
                     throw new IllegalStateException("The QA harness failed its live-frame check", exception2);
                  }
               }
            }));
            map.put("qaFirstFrameVerified", true);
         } catch (Exception exception3) {
            GameTasks.run(type, new RuntimeNamespace(type), new Consumer<Object>() {
               @Override
               public void accept(Object object) {
                  try {
                     classLoader.loadClass("io.github.raveninjection.client.qa.InjectedQa").getMethod("stop").invoke(null);
                  } catch (Exception exception2) {
                     throw new IllegalStateException("QA cleanup failed", exception2);
                  }
               }
            });
            throw new IllegalStateException("The QA harness failed its first live frame", exception3);
         } finally {
            if (autoCloseables[0] != null) {
               autoCloseables[0].close();
            }
         }
      }

      map.remove("originalCodeRestored");
      map.put("temporaryTaskHookRemoved", true);
      map.put("qaActive", flag);
      return map;
   }

   private static void refresh(Instrumentation instrumentation, Class<?> type, ClassLoader classLoader, Path path) throws Exception {
      RuntimeNamespace runtimeNamespace = new RuntimeNamespace(type);
      Field declaredField = classLoader.getClass().getDeclaredField("source");
      declaredField.setAccessible(true);
      JarFile jarFile = (JarFile)declaredField.get(classLoader);
      runtimeNamespace.addPayloadHierarchy(jarFile);
      LinkedHashMap linkedHashMap = new LinkedHashMap();

      try (JarFile jarFile2 = new JarFile(path.toFile())) {
         runtimeNamespace.addPayloadHierarchy(jarFile2);
         Enumeration enumeration = jarFile2.entries();

         while (enumeration.hasMoreElements()) {
            JarEntry jarEntry = (JarEntry)enumeration.nextElement();
            if (jarEntry.getName().endsWith(".class") && !jarEntry.getName().startsWith("META-INF/")) {
               if (jarFile.getJarEntry(jarEntry.getName()) != null || jarEntry.getName().startsWith("net/minecraft/")) {
                  throw new IllegalArgumentException("QA refresh cannot replace an application or game class");
               }

               try (InputStream inputStream = jarFile2.getInputStream(jarEntry)) {
                  ClassReader classReader = new ClassReader(inputStream);
                  if (classReader.readUnsignedShort(6) > 52) {
                     throw new IllegalArgumentException("QA must target Java 8");
                  }

                  ClassWriter classWriter = new ClassWriter(0);
                  classReader.accept(new ClassRemapper(classWriter, runtimeNamespace), 0);
                  linkedHashMap.put(classReader.getClassName(), classWriter.toByteArray());
               }
            }
         }
      }

      final LinkedHashMap linkedHashMap2 = new LinkedHashMap();
      final LinkedHashMap linkedHashMap3 = new LinkedHashMap();
      Field declaredField2 = classLoader.getClass().getDeclaredField("accessors");
      declaredField2.setAccessible(true);
      Object object = declaredField2.get(classLoader);
      Method declaredMethod = object.getClass().getDeclaredMethod("adapt", byte[].class);
      declaredMethod.setAccessible(true);

      for (Class type2 : instrumentation.getAllLoadedClasses()) {
         if (type2.getClassLoader() == classLoader && linkedHashMap.containsKey(type2.getName().replace('.', '/'))) {
            linkedHashMap3.put(type2, (byte[])declaredMethod.invoke(object, linkedHashMap.get(type2.getName().replace('.', '/'))));
         }
      }

      ClassFileTransformer classFileTransformer = new ClassFileTransformer() {
         @Override
         public byte[] transform(ClassLoader classLoader, String text, Class<?> typex, ProtectionDomain protectionDomain, byte[] bytes) {
            if (linkedHashMap3.containsKey(typex)) {
               linkedHashMap2.put(typex, (byte[])bytes.clone());
            }

            return null;
         }
      };
      instrumentation.addTransformer(classFileTransformer, true);

      try {
         if (!linkedHashMap3.isEmpty()) {
            instrumentation.retransformClasses((Class[])linkedHashMap3.keySet().toArray(new Class[0]));
         }
      } finally {
         instrumentation.removeTransformer(classFileTransformer);
      }

      ArrayList arrayList = new ArrayList();

      for (Entry entry : ((java.util.Map<?, ?>) linkedHashMap3).entrySet()) {
         byte[] key = (byte[])linkedHashMap2.get(entry.getKey());
         if (key == null) {
            throw new IllegalStateException("The loaded QA bytecode could not be captured");
         }

         List list = FrameProbe.schema(key);
         List value = FrameProbe.schema((byte[])entry.getValue());
         Collections.sort(list);
         Collections.sort(value);
         if (!list.equals(value)) {
            ArrayList arrayList2 = new ArrayList(list);
            arrayList2.removeAll(value);
            ArrayList arrayList3 = new ArrayList(value);
            arrayList3.removeAll(list);
            throw new IllegalStateException(
               "Restart the isolated game after a QA schema change: " + ((Class)entry.getKey()).getName() + "; removed=" + arrayList2 + "; added=" + arrayList3
            );
         }

         arrayList.add(new ClassDefinition((Class<?>)entry.getKey(), (byte[])entry.getValue()));
      }

      if (!arrayList.isEmpty()) {
         instrumentation.redefineClasses((ClassDefinition[])arrayList.toArray(new ClassDefinition[0]));
      }

      Method declaredMethod2 = classLoader.getClass().getDeclaredMethod("addGenerated", String.class, byte[].class);
      declaredMethod2.setAccessible(true);

      for (Entry entry2 : ((java.util.Map<?, ?>) linkedHashMap).entrySet()) {
         declaredMethod2.invoke(classLoader, entry2.getKey(), entry2.getValue());
      }

      Field declaredField3 = classLoader.getClass().getDeclaredField("qaDigest");
      declaredField3.setAccessible(true);
      declaredField3.set(classLoader, Arrays.toString(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))));
   }
}
