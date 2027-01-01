package io.github.raveninjection.agent;

import com.llamalad7.mixinextras.MixinExtrasBootstrap;
import io.github.raveninjection.agent.weave.WeaveContext;
import io.github.raveninjection.asm.ClassReader;
import io.github.raveninjection.asm.tree.AbstractInsnNode;
import io.github.raveninjection.asm.tree.AnnotationNode;
import io.github.raveninjection.asm.tree.ClassNode;
import io.github.raveninjection.asm.tree.FieldInsnNode;
import io.github.raveninjection.asm.tree.MethodInsnNode;
import io.github.raveninjection.asm.tree.MethodNode;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.MixinEnvironment.Side;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

final class WeaveProbe {
   private WeaveProbe() {
   }

   static Map<String, Object> run(Instrumentation instrumentation, Class<?> type, Path path, Path path2) throws Exception {
      RuntimeNamespace runtimeNamespace = new RuntimeNamespace(type);
      final Class type2 = Class.forName(runtimeNamespace.map("net/minecraft/client/renderer/EntityRenderer").replace('/', '.'), false, type.getClassLoader());
      final byte[][] byteValues = new byte[1][];
      ClassFileTransformer classFileTransformer = new ClassFileTransformer() {
         @Override
         public byte[] transform(ClassLoader classLoader, String text, Class<?> typex, ProtectionDomain protectionDomain, byte[] bytes) {
            if (typex == type2) {
               byteValues[0] = (byte[])bytes.clone();
            }

            return null;
         }
      };
      instrumentation.addTransformer(classFileTransformer, true);

      try {
         instrumentation.retransformClasses(type2);
      } finally {
         instrumentation.removeTransformer(classFileTransformer);
      }

      if (byteValues[0] == null) {
         throw new IllegalStateException("Renderer bytecode was not captured");
      }

      WeaveContext weaveContext = new WeaveContext(type.getClassLoader());
      weaveContext.classes.put(type2.getName().replace('.', '/'), byteValues[0]);

      try (
         JarFile jarFile = new JarFile(path.toFile());
         PayloadLoader payloadLoader = new PayloadLoader(path, type.getClassLoader(), runtimeNamespace);
      ) {
         Enumeration enumeration = jarFile.entries();

         while (enumeration.hasMoreElements()) {
            String name2 = ((JarEntry)enumeration.nextElement()).getName();
            if (name2.endsWith(".class")) {
               weaveContext.classes.put(name2.substring(0, name2.length() - 6), payloadLoader.mappedBytes(name2.substring(0, name2.length() - 6)));
            }
         }
      }

      String text2 = "io/github/raveninjection/client/mixin/NativeFrameMixin";
      ClassNode classNode = new ClassNode();
      new ClassReader(byteValues[0]).accept(classNode, 8);
      ArrayList arrayList = new ArrayList();

      try (
         JarFile jarFile2 = new JarFile(path.toFile());
         InputStream jarEntry = jarFile2.getInputStream(jarFile2.getJarEntry(text2 + ".class"));
      ) {
         ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
         byte[] byteValues2 = new byte[8192];

         int index;
         while ((index = jarEntry.read(byteValues2)) >= 0) {
            byteArrayOutputStream.write(byteValues2, 0, index);
         }

         weaveContext.classes.put(text2, LateTargets.adapt(MixinMapper.map(byteArrayOutputStream.toByteArray(), runtimeNamespace), classNode, arrayList, runtimeNamespace));
      }

      String property = System.getProperty("java.specification.version");
      String text3 = property.startsWith("1.") ? property.substring(2) : property;
      String text4 = "{\"required\":true,\"minVersion\":\"0.8\",\"package\":\"io.github.raveninjection.client.mixin\",\"compatibilityLevel\":\"JAVA_"
         + text3
         + "\",\"client\":[\"NativeFrameMixin\"],\"injectors\":{\"defaultRequire\":1}}";
      weaveContext.resources.put("raven-weave-probe.mixins.json", text4.getBytes(StandardCharsets.UTF_8));
      WeaveContext.current = weaveContext;
      MixinBootstrap.init();
      MixinEnvironment defaultEnvironment = MixinEnvironment.getDefaultEnvironment();
      defaultEnvironment.setSide(Side.CLIENT);
      Class type3 = Class.forName("org.spongepowered.asm.mixin.transformer.MixinTransformer");
      Constructor declaredConstructor = type3.getDeclaredConstructor();
      declaredConstructor.setAccessible(true);
      IMixinTransformer iMixinTransformer = (IMixinTransformer)declaredConstructor.newInstance();
      MixinExtrasBootstrap.init();
      Mixins.addConfiguration("raven-weave-probe.mixins.json");
      ClassNode classNode2 = new ClassNode();
      new ClassReader(byteValues[0]).accept(classNode2, 8);
      ClassNode classNode3 = new ClassNode();
      new ClassReader(weaveContext.classes.get(text2)).accept(classNode3, 1);
      StringBuilder stringBuilder = new StringBuilder("namespace=" + runtimeNamespace.namespace + "\n");

      for (MethodNode methodNode : classNode3.methods) {
         stringBuilder.append("mixin ").append(methodNode.name).append(methodNode.desc).append('\n');
         if (methodNode.visibleAnnotations != null) {
            for (AnnotationNode annotationNode : methodNode.visibleAnnotations) {
               stringBuilder.append("  ").append(annotationNode.desc).append(' ').append(annotationNode.values).append('\n');
            }
         }
      }

      for (MethodNode methodNode2 : classNode2.methods) {
         stringBuilder.append("target ").append(methodNode2.name).append(methodNode2.desc).append('\n');

         for (AbstractInsnNode abstractInsnNode : methodNode2.instructions) {
            if (abstractInsnNode instanceof MethodInsnNode) {
               stringBuilder.append("  call ").append(((MethodInsnNode)abstractInsnNode).owner).append(';').append(((MethodInsnNode)abstractInsnNode).name).append(((MethodInsnNode)abstractInsnNode).desc).append('\n');
            } else if (abstractInsnNode instanceof FieldInsnNode) {
               stringBuilder.append("  field ").append(((FieldInsnNode)abstractInsnNode).owner).append(';').append(((FieldInsnNode)abstractInsnNode).name).append(':').append(((FieldInsnNode)abstractInsnNode).desc).append('\n');
            }
         }
      }

      Files.write(path2.resolve("weave-symbols.txt"), stringBuilder.toString().getBytes(StandardCharsets.UTF_8));
      int index2 = classNode2.fields.size();
      int index3 = classNode2.methods.size();
      if (!iMixinTransformer.transformClass(defaultEnvironment, type2.getName(), classNode2)) {
         throw new IllegalStateException("The source frame mixin was not applied");
      }

      if (classNode2.methods.size() <= index3) {
         throw new IllegalStateException("The source frame hooks were not generated");
      }

      LinkedHashMap linkedHashMap = new LinkedHashMap();
      linkedHashMap.put("sourceMixinTransformed", true);
      linkedHashMap.put("addedMethods", classNode2.methods.size() - index3);
      linkedHashMap.put("addedFields", classNode2.fields.size() - index2);
      linkedHashMap.put("hostCodeInstalled", false);
      linkedHashMap.put("lateTargetAdaptations", arrayList);
      return linkedHashMap;
   }
}
