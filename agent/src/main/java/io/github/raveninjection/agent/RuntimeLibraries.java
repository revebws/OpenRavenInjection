package io.github.raveninjection.agent;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.instrument.Instrumentation;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

final class RuntimeLibraries {
   private RuntimeLibraries() {
   }

   static void install(Instrumentation instrumentation, Class<?> type, Path path) throws Exception {
      ClassDefiner classDefiner = new ClassDefiner(instrumentation, type);

      try (JarFile jarFile = new JarFile(path.toFile())) {
         String text = "io.github.raveninjection.hook.ArcStreamBridge";
         String text2 = text.replace('.', '/') + ".class";
         if (jarFile.getJarEntry(text2) != null) {
            Class type2;
            try {
               type2 = Class.forName(text, false, type.getClassLoader());
            } catch (ClassNotFoundException exception) {
               type2 = classDefiner.define(text, WeavePlan.read(jarFile, text2));
            }

            if (type2.getField("ABI").getInt(null) != 1) {
               throw new IllegalStateException("Restart Minecraft before using this ARC StreamProof build");
            }
         }

         for (String text3 : new String[]{
            "org.spongepowered.asm.mixin.injection.callback.Cancellable",
            "org.spongepowered.asm.mixin.injection.callback.CancellationException",
            "org.spongepowered.asm.mixin.injection.callback.CallbackInfo",
            "org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable",
            "com.llamalad7.mixinextras.injector.wrapoperation.Operation"
         }) {
            try {
               Class.forName(text3, false, type.getClassLoader());
            } catch (ClassNotFoundException exception2) {
               classDefiner.define(text3, WeavePlan.read(jarFile, text3.replace('.', '/') + ".class"));
            }
         }

         String text4 = "io.github.raveninjection.hook.StreamBridge";
         String text5 = text4.replace('.', '/') + ".class";
         if (jarFile.getJarEntry(text5) != null) {
            Class type3;
            try {
               type3 = Class.forName(text4, false, type.getClassLoader());
            } catch (ClassNotFoundException exception3) {
               type3 = classDefiner.define(text4, WeavePlan.read(jarFile, text5));
            }

            Enumeration enumeration = jarFile.entries();

            while (enumeration.hasMoreElements()) {
               String name = ((JarEntry)enumeration.nextElement()).getName();
               if (name.startsWith(text4.replace('.', '/') + "$") && name.endsWith(".class")) {
                  String text6 = name.substring(0, name.length() - 6).replace('/', '.');

                  try {
                     Class.forName(text6, false, type.getClassLoader());
                  } catch (ClassNotFoundException exception4) {
                     classDefiner.define(text6, WeavePlan.read(jarFile, name));
                  }
               }
            }

            try {
               if (type3.getField("ABI").getInt(null) != 4) {
                  throw new NoSuchFieldException("ABI");
               }
            } catch (NoSuchFieldException exception5) {
               throw new IllegalStateException("Restart Minecraft before using this StreamProof build; an older bridge is still loaded", exception5);
            }
         }
      }

      for (String text7 : new String[]{
         "com.llamalad7.mixinextras.injector.wrapoperation.IncorrectArgumentCountException",
         "com.llamalad7.mixinextras.injector.wrapoperation.WrapOperationRuntime"
      }) {
         try {
            Class.forName(text7, false, type.getClassLoader());
         } catch (ClassNotFoundException exception6) {
            try (InputStream resourceAsStream = RuntimeLibraries.class.getClassLoader().getResourceAsStream(text7.replace('.', '/') + ".class")) {
               if (resourceAsStream == null) {
                  throw new IllegalStateException("Operation runtime support is missing");
               }

               ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
               byte[] byteValues = new byte[8192];

               int index;
               while ((index = resourceAsStream.read(byteValues)) >= 0) {
                  byteArrayOutputStream.write(byteValues, 0, index);
               }

               classDefiner.define(text7, byteArrayOutputStream.toByteArray());
            }
         }
      }
   }
}
