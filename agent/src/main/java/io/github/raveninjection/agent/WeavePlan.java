package io.github.raveninjection.agent;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.llamalad7.mixinextras.MixinExtrasBootstrap;
import io.github.raveninjection.agent.weave.WeaveContext;
import io.github.raveninjection.asm.ClassReader;
import io.github.raveninjection.asm.ClassWriter;
import io.github.raveninjection.asm.Type;
import io.github.raveninjection.asm.commons.ClassRemapper;
import io.github.raveninjection.asm.commons.Remapper;
import io.github.raveninjection.asm.tree.AbstractInsnNode;
import io.github.raveninjection.asm.tree.AnnotationNode;
import io.github.raveninjection.asm.tree.ClassNode;
import io.github.raveninjection.asm.tree.FieldInsnNode;
import io.github.raveninjection.asm.tree.FieldNode;
import io.github.raveninjection.asm.tree.FrameNode;
import io.github.raveninjection.asm.tree.InnerClassNode;
import io.github.raveninjection.asm.tree.InsnNode;
import io.github.raveninjection.asm.tree.LineNumberNode;
import io.github.raveninjection.asm.tree.MethodInsnNode;
import io.github.raveninjection.asm.tree.MethodNode;
import io.github.raveninjection.asm.tree.VarInsnNode;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.MixinEnvironment.Side;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

final class WeavePlan implements Closeable {
   final RuntimeNamespace names;
   final PayloadLoader payload;
   final Map<Class<?>, byte[]> originals = new LinkedHashMap<>();
   final Map<Class<?>, ClassNode> transformed = new LinkedHashMap<>();
   final Map<String, byte[]> generated = new LinkedHashMap<>();
   final List<String> adaptations = new ArrayList<>();
   final List<String> failures = new ArrayList<>();
   final List<String> failureTraces = new ArrayList<>();
   final StringBuilder failureSymbols = new StringBuilder();
   final WeaveContext context;
   final Map<String, List<ClassNode>> sourceInitializers = new LinkedHashMap<>();
   final Map<String, Object> timings = new LinkedHashMap<>();
   int sourceMixins;
   boolean streamSpoof;
   private static boolean mixinBootstrapped;

   WeavePlan(Instrumentation instrumentation, Class<?> type, Path path, boolean flag) throws Exception {
      this(instrumentation, type, path, flag, true);
   }

   WeavePlan(Instrumentation instrumentation, Class<?> type, Path path, boolean flag, boolean flag2) throws Exception {
      long time = System.nanoTime();
      this.names = new RuntimeNamespace(type);
      time = StartupTimings.mark(this.timings, "Namespace", time);
      StartupProgress.update(0.2, "Preparing client", false);
      this.payload = new PayloadLoader(path, type.getClassLoader(), this.names);
      Path path2 = null;
      String text2 = null;
      String text3 = null;
      String text4 = null;

      try {
         path2 = PreparedCache.root();
         if (path2 != null) {
            text2 = PreparedCache.agentDigest();
            text3 = PreparedCache.digest(path);
         }
      } catch (Exception exception) {
         path2 = null;
      }

      if (path2 != null) {
         text4 = PreparedCache.key("raven-payload-1", text2, text3, this.names.namespace);
         this.payload.restorePreparedLater(path2.resolve("payload-" + text4 + ".bin"), text4);
      }

      time = StartupTimings.mark(this.timings, "PayloadHierarchy", time);
      StartupProgress.update(0.24, "Preparing client", false);
      this.context = new WeaveContext(type.getClassLoader());
      this.context.classSource = value -> {
         try {
            return this.payload.hasClass(value) ? this.payload.mappedBytes(value) : null;
         } catch (IOException exception2) {
            throw new UncheckedIOException(exception2);
         }
      };
      ArrayList<JsonObject> arrayList = new ArrayList<>();
      ArrayList arrayList2 = new ArrayList();
      LinkedHashMap linkedHashMap = new LinkedHashMap();
      LinkedHashMap linkedHashMap2 = new LinkedHashMap();
      HashSet hashSet = new HashSet();
      JarFile jarFile = new JarFile(path.toFile());

      try {
         this.context.resources.put("raven-accesswidener.txt", read(jarFile, "raveninjection.accesswidener"));
         Enumeration enumeration = jarFile.entries();

         while (enumeration.hasMoreElements()) {
            String name2 = ((JarEntry)enumeration.nextElement()).getName();
            if (name2.endsWith(".class")) {
               arrayList2.add(name2.substring(0, name2.length() - 6));
            }
         }

         this.streamSpoof = flag2 && jarFile.getJarEntry("raveninjection-stream.mixins.json") != null;

         for (String text5 : new String[]{
            "raveninjection.mixins.json", "raveninjection-native.mixins.json", "raveninjection-stream.mixins.json", "com/tires/tires.mixins.json"
         }) {
            if (!text5.equals("raveninjection-stream.mixins.json") || this.streamSpoof) {
               if (jarFile.getJarEntry(text5) == null) {
                  if (!text5.equals("raveninjection-stream.mixins.json")) {
                     throw new IllegalStateException("Required mixin configuration is missing: " + text5);
                  }
               } else {
                  JsonObject jsonObject;
                  try (InputStreamReader inputStreamReader = new InputStreamReader(jarFile.getInputStream(jarFile.getJarEntry(text5)), StandardCharsets.UTF_8)) {
                     jsonObject = JsonParser.parseReader(inputStreamReader).getAsJsonObject();
                  }

                  JsonArray jsonArray = new JsonArray();

                  for (JsonElement jsonElement : jsonObject.getAsJsonArray("client")) {
                     String text6 = jsonObject.get("package").getAsString().replace('.', '/') + "/" + jsonElement.getAsString().replace('.', '/');
                     if (!flag || text6.endsWith("/NativeFrameMixin")) {
                        byte[] byteValues = MixinMapper.map(read(jarFile, text6 + ".class"), this.names);
                        ClassNode classNode = node(byteValues);
                        List<String> list = targets(classNode);
                        boolean flag3 = false;

                        for (String text7 : list) {
                           try {
                              linkedHashMap2.put(text7, Class.forName(text7.replace('/', '.'), false, type.getClassLoader()));
                           } catch (ClassNotFoundException exception3) {
                              boolean flag4 = annotation(classNode.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Pseudo;") != null
                                 || annotation(classNode.visibleAnnotations, "Lorg/spongepowered/asm/mixin/Pseudo;") != null;
                              if (!flag4) {
                                 throw exception3;
                              }

                              flag3 = true;
                           }
                        }

                        if (!flag3) {
                           if (list.size() != 1) {
                              throw new IllegalStateException("Multiple mixin targets need explicit adaptation: " + text6);
                           }

                           this.context.classes.put(text6, deferStateInitializers(byteValues));
                           String text8 = (String)list.get(0);
                           List list2 = this.sourceInitializers.get(text8);
                           if (list2 == null) {
                              list2 = new ArrayList();
                              this.sourceInitializers.put(text8, list2);
                           }

                           list2.add(classNode);
                           linkedHashMap.put(text6, (String)list.get(0));
                           jsonArray.add(jsonElement);
                           this.sourceMixins++;
                        }
                     }
                  }

                  jsonObject.add("client", jsonArray);
                  String property = System.getProperty("java.specification.version");
                  jsonObject.addProperty("compatibilityLevel", "JAVA_" + (property.startsWith("1.") ? property.substring(2) : property));
                  jsonObject.remove("refmap");
                  arrayList.add(jsonObject);
               }
            }
         }
      } catch (Throwable exception4) {
         try {
            jarFile.close();
         } catch (Throwable exception5) {
            exception4.addSuppressed(exception5);
         }

         throw exception4;
      }

      jarFile.close();
      if (this.streamSpoof && !flag) {
         for (String text9 : new String[]{
            "net/minecraft/client/particle/EntityFX",
            "net/minecraft/client/particle/EntityRainFX",
            "net/minecraft/client/particle/EntitySmokeFX",
            "net/minecraft/util/MathHelper",
            "net/minecraft/client/renderer/chunk/RenderChunk"
         }) {
            String text10 = this.names.map(text9);
            hashSet.add(text10);
            linkedHashMap2.put(text10, Class.forName(text10.replace('/', '.'), false, type.getClassLoader()));
         }
      }

      try (ClassPreparation classPreparation = new ClassPreparation(this.payload, arrayList2)) {
         this.timings.put("startupParallelPreparation", classPreparation.parallel());
         this.timings.put("startupPayloadClassCount", arrayList2.size());
         final HashSet hashSet2 = new HashSet(linkedHashMap2.values());
         time = StartupTimings.mark(this.timings, "ClassPreparation", time);
         ClassFileTransformer classFileTransformer = new ClassFileTransformer() {
            @Override
            public byte[] transform(ClassLoader classLoader, String text, Class<?> typex, ProtectionDomain protectionDomain, byte[] bytes) {
               if (hashSet2.contains(typex)) {
                  WeavePlan.this.originals.put(typex, (byte[])bytes.clone());
               }

               return null;
            }
         };
         instrumentation.addTransformer(classFileTransformer, true);

         try {
            instrumentation.retransformClasses((Class[])linkedHashMap2.values().toArray(new Class[0]));
         } finally {
            instrumentation.removeTransformer(classFileTransformer);
         }

         time = StartupTimings.mark(this.timings, "OriginalCapture", time);
         StartupProgress.update(0.3, "Preparing game integration", false);
         long time2 = time;

         for (Entry entry : ((java.util.Map<?, ?>) linkedHashMap2).entrySet()) {
            byte[] value2 = this.originals.get(entry.getValue());
            if (value2 == null) {
               throw new IllegalStateException("Target bytecode was not captured: " + (String)entry.getKey());
            }

            ClassNode classNode2 = node(value2);

            for (MethodNode methodNode : classNode2.methods) {
               if (methodNode.visibleAnnotations != null) {
                  methodNode.visibleAnnotations.removeIf(value3 -> value3.desc.equals("Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;"));
               }
            }

            this.context.classes.put((String)entry.getKey(), bytes(classNode2));
         }

         DelegatedCape.adapt(instrumentation, this, linkedHashMap);

         for (Entry entry2 : ((java.util.Map<?, ?>) linkedHashMap).entrySet()) {
            this.context
               .classes
               .put(
                  (String)entry2.getKey(),
                  LateTargets.adapt(this.context.classes.get(entry2.getKey()), node(this.context.classes.get(entry2.getValue())), this.adaptations, this.names)
               );
         }

         time2 = StartupTimings.mark(this.timings, "TargetAdaptation", time2);
         StartupProgress.update(0.36, "Preparing game integration", false);
         WeaveContext.current = this.context;
         int index = 0;
         ArrayList arrayList3 = new ArrayList();

         for (JsonObject jsonObject2 : arrayList) {
            String text11 = "raven-late-" + index++ + ".mixins.json";
            this.context.resources.put(text11, jsonObject2.toString().getBytes(StandardCharsets.UTF_8));
            arrayList3.add(text11);
         }

         ArrayList arrayList4 = new ArrayList();

         for (Class type2 : this.originals.keySet()) {
            String name3 = type2.getName().replace('.', '/');
            arrayList4.add(name3 + "=" + PreparedCache.digest(this.context.classes.get(name3)));
         }

         Collections.sort(arrayList4);
         String text12 = path2 == null
            ? null
            : PreparedCache.key(
               "raven-weave-1",
               text2,
               text3,
               this.names.namespace,
               String.valueOf(this.streamSpoof),
               String.valueOf(flag),
               System.getProperty("java.specification.version"),
               String.join(";", arrayList3),
               String.join(";", arrayList4)
            );
         Path path3 = text12 == null ? null : path2.resolve("weave-" + text12 + ".bin");
         HashMap hashMap = new HashMap();
         LinkedHashMap linkedHashMap3 = new LinkedHashMap();
         boolean flag5 = path3 != null && PreparedCache.read(path3, text12, exception2 -> this.readWeave(exception2, hashMap, linkedHashMap3));
         if (path3 != null) {
            this.timings.put("startupWeaveCacheHit", flag5);
         }

         if (!flag5) {
            this.weave(type, arrayList3, hashSet, path3, text12);
         } else {
            for (Class type3 : this.originals.keySet()) {
               byte[] name4 = (byte[])hashMap.get(type3.getName().replace('.', '/'));
               if (name4 != null) {
                  ClassNode classNode3 = node(name4);
                  ExactAccessors.adapt(classNode3, this.sourceInitializers.get(classNode3.name), type.getClassLoader(), this.adaptations);
                  this.transformed.put(type3, classNode3);
               }
            }

            this.generated.putAll(linkedHashMap3);
            StartupProgress.update(0.52, "Preparing game integration", false);
         }

         StartupTimings.mark(this.timings, "MixinWeaving", time);
         long time3 = System.nanoTime();
         classPreparation.await();
         StartupTimings.mark(this.timings, "PreparationWait", time3);
         if (text4 != null) {
            this.timings.put("startupPayloadCacheHit", Boolean.TRUE.equals(this.payload.preparedRestored()));
            this.payload.storePrepared(path2.resolve("payload-" + text4 + ".bin"), text4);
         }
      }
   }

   private void weave(Class<?> type, List<String> list, Set<String> set, Path path, String text) throws Exception {
      long time = System.nanoTime();
      boolean flag = !mixinBootstrapped;
      ConcurrentHashMap concurrentHashMap = new ConcurrentHashMap();
      this.context.reads = path != null && flag ? (value, value2) -> concurrentHashMap.putIfAbsent(value, PreparedCache.digest(value2)) : null;
      LinkedHashMap linkedHashMap = new LinkedHashMap();
      String text2 = null;

      try {
         MixinBootstrap.init();
         mixinBootstrapped = true;
         MixinEnvironment defaultEnvironment = MixinEnvironment.getDefaultEnvironment();
         defaultEnvironment.setSide(Side.CLIENT);
         Constructor constructor = Class.forName("org.spongepowered.asm.mixin.transformer.MixinTransformer").getDeclaredConstructor();
         constructor.setAccessible(true);
         IMixinTransformer iMixinTransformer = (IMixinTransformer)constructor.newInstance();
         MixinExtrasBootstrap.init();

         for (String text3 : list) {
            Mixins.addConfiguration(text3);
         }

         time = StartupTimings.mark(this.timings, "MixinBootstrap", time);
         int index = 0;

         for (Entry entry : this.originals.entrySet()) {
            ClassNode name2 = node(this.context.classes.get(((Class)entry.getKey()).getName().replace('.', '/')));

            try {
               boolean flag2 = iMixinTransformer.transformClass(defaultEnvironment, ((Class)entry.getKey()).getName(), name2);
               int index2 = this.streamSpoof ? new CleanSideEffects(this.names, new ClassNode()).mark(name2) : 0;
               if (!flag2 && !set.contains(name2.name)) {
                  throw new IllegalStateException("No source mixins applied");
               }

               if (!flag2 && index2 == 0) {
                  continue;
               }

               String[] texts = new String[1];
               byte[] byteValues = text2 == null ? serialized(name2, node((byte[])entry.getValue()), texts) : null;
               if (byteValues != null) {
                  linkedHashMap.put(name2.name, byteValues);
               } else if (text2 == null) {
                  text2 = "round-trip:" + name2.name + ":" + texts[0];
               }

               ExactAccessors.adapt(name2, this.sourceInitializers.get(name2.name), type.getClassLoader(), this.adaptations);
               this.transformed.put((Class<?>)entry.getKey(), name2);
            } catch (Throwable exception) {
               Throwable throwable = exception;

               while (throwable.getCause() != null) {
                  throwable = throwable.getCause();
               }

               this.failures.add(((Class)entry.getKey()).getName() + ": " + throwable.toString());
               StringWriter stringWriter = new StringWriter();
               exception.printStackTrace(new PrintWriter(stringWriter));
               this.failureTraces.add(stringWriter.toString());
               symbols(node(this.context.classes.get(((Class)entry.getKey()).getName().replace('.', '/'))), this.failureSymbols);
            }

            index++;
            StartupProgress.update(0.38 + 0.14 * index / this.originals.size(), "Preparing game integration", false);
         }

         time = StartupTimings.mark(this.timings, "MixinTransforms", time);
         final HashSet<String> hashSet = new HashSet<>();

         for (ClassNode classNode : this.transformed.values()) {
            classNode.accept(new ClassRemapper(new ClassWriter(0), new Remapper(589824) {
               @Override
               public String map(String text) {
                  hashSet.add(text);
                  return text;
               }
            }));
         }

         for (String text4 : hashSet) {
            boolean flag3 = false;

            for (Class type2 : this.originals.keySet()) {
               if (text4.startsWith(type2.getName().replace('.', '/') + "$")) {
                  flag3 = true;
               }
            }

            if (flag3) {
               byte[] byteValues2 = iMixinTransformer.generateClass(defaultEnvironment, text4.replace('/', '.'));
               if (byteValues2 != null) {
                  ClassNode classNode2 = node(byteValues2);
                  classNode2.access = publicAccess(classNode2.access);
                  classNode2.nestHostClass = null;
                  classNode2.nestMembers = null;

                  for (FieldNode fieldNode : classNode2.fields) {
                     fieldNode.access = publicAccess(fieldNode.access);
                  }

                  for (MethodNode methodNode : classNode2.methods) {
                     methodNode.access = publicAccess(methodNode.access);
                  }

                  for (InnerClassNode innerClassNode : classNode2.innerClasses) {
                     if (innerClassNode.name.equals(classNode2.name)) {
                        innerClassNode.access = publicAccess(innerClassNode.access);
                     }
                  }

                  this.generated.put(text4, bytes(classNode2));
               }
            }
         }
      } finally {
         this.context.reads = null;
      }

      if (path != null) {
         if (text2 == null && !flag) {
            text2 = "mixin-already-bootstrapped";
         }

         if (text2 == null && !this.failures.isEmpty()) {
            text2 = "failures";
         }

         if (text2 == null && concurrentHashMap.isEmpty()) {
            text2 = "no-recorded-reads";
         }

         if (text2 == null) {
            text2 = external(linkedHashMap, this.generated);
         }

         this.timings.put("startupWeaveCacheStore", text2 == null ? "stored" : text2);
         if (text2 == null) {
            HashMap hashMap = new HashMap(concurrentHashMap);
            LinkedHashMap linkedHashMap2 = new LinkedHashMap(linkedHashMap);
            LinkedHashMap linkedHashMap3 = new LinkedHashMap<>(this.generated);
            PreparedCache.writeLater("Raven weave cache", path, text, value3 -> {
               PreparedCache.writeWitness(value3, hashMap);
               value3.writeInt(linkedHashMap2.size());

               for (Entry entry2 : ((java.util.Map<?, ?>) linkedHashMap2).entrySet()) {
                  PreparedCache.writeString(value3, (String)entry2.getKey());
                  PreparedCache.writeBytes(value3, (byte[])entry2.getValue());
               }

               value3.writeInt(linkedHashMap3.size());

               for (Entry entry3 : ((java.util.Map<?, ?>) linkedHashMap3).entrySet()) {
                  PreparedCache.writeString(value3, (String)entry3.getKey());
                  PreparedCache.writeBytes(value3, (byte[])entry3.getValue());
               }
            });
         }
      }
   }

   private boolean readWeave(DataInputStream dataInputStream, Map<String, byte[]> map, Map<String, byte[]> map2) throws IOException {
      Map witness = PreparedCache.readWitness(dataInputStream);
      if (witness.isEmpty()) {
         return false;
      }

      for (Entry entry : ((java.util.Map<?, ?>) witness).entrySet()) {
         String key = (String)entry.getKey();
         byte[] byteValues;
         if (key.startsWith("class:")) {
            byteValues = this.context.bytecode(key.substring(6));
         } else {
            if (!key.startsWith("resource:")) {
               return false;
            }

            byteValues = this.context.readResource(key.substring(9));
         }

         if (!((String)entry.getValue()).equals(PreparedCache.digest(byteValues))) {
            return false;
         }
      }

      HashSet<String> hashSet = new HashSet<>();

      for (Class type : this.originals.keySet()) {
         hashSet.add(type.getName().replace('.', '/'));
      }

      int int2 = dataInputStream.readInt();
      if (int2 >= 0 && int2 <= hashSet.size()) {
         for (int i = 0; i < int2; i++) {
            String string = PreparedCache.readString(dataInputStream);
            if (!hashSet.contains(string)) {
               return false;
            }

            map.put(string, PreparedCache.readBytes(dataInputStream));
         }

         int2 = dataInputStream.readInt();
         if (int2 >= 0 && int2 <= 65536) {
            for (int j = 0; j < int2; j++) {
               String string2 = PreparedCache.readString(dataInputStream);
               boolean flag = false;

               for (String text : hashSet) {
                  if (string2.startsWith(text + "$")) {
                     flag = true;
                  }
               }

               if (!flag) {
                  return false;
               }

               map2.put(string2, PreparedCache.readBytes(dataInputStream));
            }

            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   static byte[] serialized(ClassNode classNode, ClassNode classNode2) {
      return serialized(classNode, classNode2, new String[1]);
   }

   static byte[] serialized(ClassNode classNode, ClassNode classNode2, String[] texts) {
      String text = "";

      try {
         ClassWriter classWriter = new ClassWriter(0);
         classNode.accept(classWriter);
         byte[] byteValues = classWriter.toByteArray();
         ClassNode classNode3 = node(byteValues);
         if (classNode3.methods.size() == classNode.methods.size() && classNode3.fields.size() == classNode.fields.size()) {
            HashMap hashMap = new HashMap();

            for (MethodNode methodNode : classNode2.methods) {
               hashMap.put(methodNode.name + methodNode.desc, SchemaExternalizer.fingerprint(methodNode));
            }

            for (int i = 0; i < classNode.methods.size(); i++) {
               MethodNode methodNode2 = classNode.methods.get(i);
               MethodNode methodNode3 = classNode3.methods.get(i);
               text = methodNode2.name + methodNode2.desc;
               if (!methodNode2.name.equals(methodNode3.name) || !methodNode2.desc.equals(methodNode3.desc) || methodNode2.access != methodNode3.access) {
                  texts[0] = "header:" + text;
                  return null;
               }

               byte[] byteValues2 = SchemaExternalizer.fingerprint(methodNode2);
               byte[] byteValues3 = SchemaExternalizer.fingerprint(methodNode3);
               if (!Arrays.equals(byteValues2, byteValues3)) {
                  if (!Arrays.equals(SchemaExternalizer.fingerprint(withoutFrames(methodNode2)), SchemaExternalizer.fingerprint(withoutFrames(methodNode3)))) {
                     texts[0] = "code:" + text + ":" + difference(withoutFrames(methodNode2), withoutFrames(methodNode3));
                     return null;
                  }

                  byte[] byteValues4 = (byte[])hashMap.get(methodNode2.name + methodNode2.desc);
                  if (byteValues4 != null && (Arrays.equals(byteValues4, byteValues2) || Arrays.equals(byteValues4, byteValues3))) {
                     texts[0] = "decision:" + text;
                     return null;
                  }
               }
            }

            return byteValues;
         } else {
            texts[0] = "shape";
            return null;
         }
      } catch (RuntimeException exception2) {
         texts[0] = "exception:" + text + ":" + exception2;
         return null;
      }
   }

   private static String difference(MethodNode methodNode, MethodNode methodNode2) {
      if (methodNode.maxStack == methodNode2.maxStack && methodNode.maxLocals == methodNode2.maxLocals) {
         if (methodNode.tryCatchBlocks.size() != methodNode2.tryCatchBlocks.size()) {
            return "handlers";
         }

         int index = methodNode.localVariables == null ? 0 : methodNode.localVariables.size();
         int index2 = methodNode2.localVariables == null ? 0 : methodNode2.localVariables.size();
         if (index != index2) {
            return "locals " + index + "->" + index2;
         }

         AbstractInsnNode[] abstractInsnNodes = methodNode.instructions.toArray();
         AbstractInsnNode[] abstractInsnNodes2 = methodNode2.instructions.toArray();
         int index3 = 0;
         int index4 = 0;
         int index5 = 0;

         while (index3 < abstractInsnNodes.length || index4 < abstractInsnNodes2.length) {
            while (index3 < abstractInsnNodes.length && abstractInsnNodes[index3].getOpcode() < 0 && !(abstractInsnNodes[index3] instanceof LineNumberNode)) {
               index3++;
            }

            while (index4 < abstractInsnNodes2.length && abstractInsnNodes2[index4].getOpcode() < 0 && !(abstractInsnNodes2[index4] instanceof LineNumberNode)) {
               index4++;
            }

            if (index3 < abstractInsnNodes.length && index4 < abstractInsnNodes2.length) {
               AbstractInsnNode abstractInsnNode = abstractInsnNodes[index3++];
               AbstractInsnNode abstractInsnNode2 = abstractInsnNodes2[index4++];
               if (abstractInsnNode.getOpcode() == abstractInsnNode2.getOpcode() && abstractInsnNode.getClass() == abstractInsnNode2.getClass()) {
                  index5++;
                  continue;
               }

               return "instruction "
                  + index5
                  + " "
                  + abstractInsnNode.getClass().getSimpleName()
                  + ":"
                  + abstractInsnNode.getOpcode()
                  + "->"
                  + abstractInsnNode2.getClass().getSimpleName()
                  + ":"
                  + abstractInsnNode2.getOpcode();
            }

            return "length at " + index5;
         }

         return "attributes";
      } else {
         return "limits " + methodNode.maxStack + "/" + methodNode.maxLocals + "->" + methodNode2.maxStack + "/" + methodNode2.maxLocals;
      }
   }

   private static MethodNode withoutFrames(MethodNode methodNode) {
      MethodNode methodNode2 = new MethodNode(
         589824,
         methodNode.access,
         methodNode.name,
         methodNode.desc,
         methodNode.signature,
         methodNode.exceptions == null ? null : methodNode.exceptions.toArray(new String[0])
      );
      methodNode.accept(methodNode2);

      for (AbstractInsnNode abstractInsnNode : methodNode2.instructions.toArray()) {
         if (abstractInsnNode instanceof FrameNode || abstractInsnNode instanceof LineNumberNode) {
            methodNode2.instructions.remove(abstractInsnNode);
         }
      }

      return methodNode2;
   }

   private static String external(Map<String, byte[]> map, Map<String, byte[]> map2) {
      final HashSet<String> hashSet = new HashSet<>();
      ArrayList<byte[]> arrayList = new ArrayList<>(map.values());
      arrayList.addAll(map2.values());

      for (byte[] byteValues : arrayList) {
         new ClassReader(byteValues).accept(new ClassRemapper(new ClassWriter(0), new Remapper(589824) {
            @Override
            public String map(String text) {
               hashSet.add(text);
               return text;
            }
         }), 0);
      }

      ClassLoader classLoader = WeavePlan.class.getClassLoader();

      for (String text2 : hashSet) {
         if ((text2.startsWith("org/spongepowered/") || text2.startsWith("com/llamalad7/")) && classLoader.getResource(text2 + ".class") == null) {
            return "external:" + text2;
         }
      }

      return null;
   }

   private static int publicAccess(int index) {
      return index & -7 | 1;
   }

   void writeFailures(Path path) throws IOException {
      Files.createDirectories(path);
      Files.write(path.resolve("weave-failures.txt"), this.failureTraces, StandardCharsets.UTF_8);
      Files.write(path.resolve("weave-members.txt"), this.failureSymbols.toString().getBytes(StandardCharsets.UTF_8));
      StringBuilder stringBuilder = new StringBuilder("namespace ").append(this.names.namespace).append('\n');

      for (String text : this.adaptations) {
         stringBuilder.append("adaptation ").append(text).append('\n');
      }

      byte[] byteValues = this.context.classes.get("io/github/raveninjection/client/stream/mixin/StreamHudMixin");
      if (byteValues != null) {
         for (MethodNode methodNode : node(byteValues).methods) {
            if (methodNode.name.startsWith("ravenstream$") && methodNode.name.endsWith("Clock")) {
               stringBuilder.append("hook ").append(methodNode.name).append(methodNode.desc).append('\n');
               ArrayList<AnnotationNode> arrayList = new ArrayList<>();
               if (methodNode.visibleAnnotations != null) {
                  arrayList.addAll(methodNode.visibleAnnotations);
               }

               if (methodNode.invisibleAnnotations != null) {
                  arrayList.addAll(methodNode.invisibleAnnotations);
               }

               for (AnnotationNode annotationNode : arrayList) {
                  if (annotationNode.desc.endsWith("/Redirect;")) {
                     stringBuilder.append("  methods ").append(LateTargets.value(annotationNode, "method")).append('\n');
                     Object object = LateTargets.value(annotationNode, "at");
                     if (object instanceof List && ((List)object).size() == 1) {
                        object = ((List)object).get(0);
                     }

                     if (object instanceof AnnotationNode) {
                        stringBuilder.append("  target ")
                           .append(LateTargets.value((AnnotationNode)object, "target"))
                           .append(" ordinal ")
                           .append(LateTargets.value((AnnotationNode)object, "ordinal"))
                           .append('\n');
                     }
                  }
               }
            }
         }
      }

      Files.write(path.resolve("hook-mappings.txt"), stringBuilder.toString().getBytes(StandardCharsets.UTF_8));
   }

   private static void symbols(ClassNode classNode, StringBuilder stringBuilder) {
      stringBuilder.append("class ").append(classNode.name).append('\n');

      for (MethodNode methodNode : classNode.methods) {
         stringBuilder.append("method ").append(methodNode.name).append(methodNode.desc).append('\n');

         for (AbstractInsnNode abstractInsnNode : methodNode.instructions) {
            if (abstractInsnNode instanceof MethodInsnNode) {
               stringBuilder.append("  call ").append(((MethodInsnNode)abstractInsnNode).owner).append(';').append(((MethodInsnNode)abstractInsnNode).name).append(((MethodInsnNode)abstractInsnNode).desc).append('\n');
            } else if (abstractInsnNode instanceof FieldInsnNode) {
               stringBuilder.append("  field ").append(((FieldInsnNode)abstractInsnNode).owner).append(';').append(((FieldInsnNode)abstractInsnNode).name).append(':').append(((FieldInsnNode)abstractInsnNode).desc).append('\n');
            } else if (abstractInsnNode instanceof VarInsnNode && abstractInsnNode.getOpcode() == 58) {
               stringBuilder.append("  astore ").append(((VarInsnNode)abstractInsnNode).var).append('\n');
            }
         }
      }
   }

   static ClassNode node(byte[] bytes) {
      ClassNode classNode = new ClassNode();
      new ClassReader(bytes).accept(classNode, 8);
      return classNode;
   }

   private static byte[] deferStateInitializers(byte[] bytes) {
      ClassNode classNode = node(bytes);
      HashSet hashSet = new HashSet();

      for (FieldNode fieldNode : classNode.fields) {
         if (annotation(fieldNode.visibleAnnotations, "Lorg/spongepowered/asm/mixin/Shadow;") == null
            && annotation(fieldNode.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Shadow;") == null) {
            hashSet.add(fieldNode.name + ":" + fieldNode.desc);
         }
      }

      for (MethodNode methodNode : classNode.methods) {
         if (methodNode.name.equals("<init>") || methodNode.name.equals("<clinit>")) {
            boolean flag = false;

            for (AbstractInsnNode abstractInsnNode : methodNode.instructions) {
               if (abstractInsnNode instanceof FieldInsnNode
                  && (((FieldInsnNode)abstractInsnNode).getOpcode() == 181 || ((FieldInsnNode)abstractInsnNode).getOpcode() == 179)
                  && ((FieldInsnNode)abstractInsnNode).owner.equals(classNode.name)
                  && hashSet.contains(((FieldInsnNode)abstractInsnNode).name + ":" + ((FieldInsnNode)abstractInsnNode).desc)) {
                  flag = true;
               }
            }

            if (flag) {
               boolean flag2 = methodNode.name.equals("<clinit>");

               for (AbstractInsnNode abstractInsnNode2 : methodNode.instructions.toArray()) {
                  if (flag2) {
                     methodNode.instructions.remove(abstractInsnNode2);
                  } else if (abstractInsnNode2 instanceof MethodInsnNode
                     && ((MethodInsnNode)abstractInsnNode2).getOpcode() == 183
                     && ((MethodInsnNode)abstractInsnNode2).name.equals("<init>")
                     && ((MethodInsnNode)abstractInsnNode2).owner.equals(classNode.superName)) {
                     flag2 = true;
                  }
               }

               methodNode.instructions.add(new InsnNode(177));
               methodNode.tryCatchBlocks.clear();
               methodNode.localVariables = null;
               methodNode.visibleLocalVariableAnnotations = null;
               methodNode.invisibleLocalVariableAnnotations = null;
            }
         }
      }

      return bytes(classNode);
   }

   static byte[] bytes(ClassNode classNode) {
      ClassWriter classWriter = new ClassWriter(1);
      classNode.accept(classWriter);
      return classWriter.toByteArray();
   }

   static byte[] read(JarFile jarFile, String text) throws IOException {
      try (InputStream jarEntry = jarFile.getInputStream(jarFile.getJarEntry(text))) {
         ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
         byte[] byteValues = new byte[8192];

         int index;
         while ((index = jarEntry.read(byteValues)) >= 0) {
            byteArrayOutputStream.write(byteValues, 0, index);
         }

         return byteArrayOutputStream.toByteArray();
      }
   }

   private static List<String> targets(ClassNode classNode) {
      AnnotationNode annotationNode = annotation(classNode.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Mixin;");
      if (annotationNode == null) {
         annotationNode = annotation(classNode.visibleAnnotations, "Lorg/spongepowered/asm/mixin/Mixin;");
      }

      ArrayList arrayList = new ArrayList();

      for (byte byteValue = 0; byteValue < annotationNode.values.size(); byteValue += 2) {
         if (annotationNode.values.get(byteValue).equals("value")) {
            for (Object object : (List)annotationNode.values.get(byteValue + 1)) {
               arrayList.add(((Type)object).getInternalName());
            }
         }

         if (annotationNode.values.get(byteValue).equals("targets")) {
            for (Object object2 : (List)annotationNode.values.get(byteValue + 1)) {
               arrayList.add(String.valueOf(object2).replace('.', '/'));
            }
         }
      }

      return arrayList;
   }

   private static AnnotationNode annotation(List<AnnotationNode> list, String text) {
      if (list != null) {
         for (AnnotationNode annotationNode : list) {
            if (annotationNode.desc.equals(text)) {
               return annotationNode;
            }
         }
      }

      return null;
   }

   @Override
   public void close() throws IOException {
      this.payload.close();
   }

   void snapshot(Instrumentation instrumentation, Path path) throws Exception {
      Files.createDirectories(path);
      final LinkedHashMap linkedHashMap = new LinkedHashMap<>(this.originals);
      final HashSet hashSet = new HashSet();

      for (byte[] byteValues : this.originals.values()) {
         ClassNode classNode = node(byteValues);
         if (classNode.name.equals(this.names.map("net/minecraft/client/renderer/entity/layers/LayerCape"))
            || classNode.name.equals(this.names.map("net/minecraft/client/renderer/EntityRenderer"))) {
            for (MethodNode methodNode : classNode.methods) {
               for (AbstractInsnNode abstractInsnNode : methodNode.instructions) {
                  if (abstractInsnNode instanceof MethodInsnNode) {
                     String owner2 = ((MethodInsnNode)abstractInsnNode).owner;
                     if (owner2.startsWith("net/badlion/")
                        && (owner2.endsWith("/Perspective") || classNode.name.equals(this.names.map("net/minecraft/client/renderer/entity/layers/LayerCape")))) {
                        hashSet.add(Class.forName(owner2.replace('/', '.'), false, this.context.game));
                     }
                  }
               }
            }
         }
      }

      ClassFileTransformer classFileTransformer = new ClassFileTransformer() {
         @Override
         public byte[] transform(ClassLoader classLoader, String text, Class<?> type, ProtectionDomain protectionDomain, byte[] bytes) {
            if (hashSet.contains(type)) {
               linkedHashMap.put(type, (byte[])bytes.clone());
            }

            return null;
         }
      };
      instrumentation.addTransformer(classFileTransformer, true);

      try {
         if (!hashSet.isEmpty()) {
            instrumentation.retransformClasses((Class[])hashSet.toArray(new Class[0]));
         }
      } finally {
         instrumentation.removeTransformer(classFileTransformer);
      }

      for (Entry entry : ((java.util.Map<?, ?>) linkedHashMap).entrySet()) {
         Files.write(path.resolve(((Class)entry.getKey()).getName() + ".class"), (byte[])entry.getValue());
      }
   }

   Map<String, Object> report() {
      LinkedHashMap linkedHashMap = new LinkedHashMap();
      linkedHashMap.put("sourceMixins", this.sourceMixins);
      linkedHashMap.put("targetClasses", this.originals.size());
      linkedHashMap.put("transformedClasses", this.transformed.size());
      linkedHashMap.put("lateTargetAdaptations", this.adaptations);
      linkedHashMap.put("generatedMixinClasses", this.generated.size());
      linkedHashMap.put("transformationFailures", this.failures);
      linkedHashMap.put("hostCodeInstalled", false);
      return linkedHashMap;
   }
}
