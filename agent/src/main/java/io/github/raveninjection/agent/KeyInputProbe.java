package io.github.raveninjection.agent;

import io.github.raveninjection.asm.ClassReader;
import io.github.raveninjection.asm.ClassVisitor;
import io.github.raveninjection.asm.ClassWriter;
import io.github.raveninjection.asm.MethodVisitor;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.security.ProtectionDomain;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.jar.JarFile;

final class KeyInputProbe {
   private static final String BRIDGE = "io.github.raveninjection.hook.KeyProbeBridge";

   private KeyInputProbe() {
   }

   static Map<String, Object> run(final Instrumentation instrumentation, Class<?> type, Path path, boolean flag) throws Exception {
      ClassLoader classLoader2 = RuntimeStateProbe.payload(type);
      if (classLoader2 == null) {
         throw new IllegalStateException("Raven has not been injected");
      }

      final Class type2 = Class.forName("io.github.raveninjection.client.runtime.Lifecycle", false, classLoader2);
      JarFile jarFile = new JarFile(path.toFile());

      Class type3;
      try {
         type3 = new ClassDefiner(instrumentation, type2)
            .define(
               "io.github.raveninjection.hook.KeyProbeBridge",
               WeavePlan.read(jarFile, "io.github.raveninjection.hook.KeyProbeBridge".replace('.', '/') + ".class")
            );
      } catch (Throwable exception) {
         try {
            jarFile.close();
         } catch (Throwable exception2) {
            exception.addSuppressed(exception2);
         }

         throw exception;
      }

      jarFile.close();
      final Field field = type3.getField("restore");
      if (flag) {
         if (field.get(null) != null) {
            throw new IllegalStateException("An input probe is already active");
         }

         type3.getMethod("reset").invoke(null);
         final Throwable[] throwables = new Throwable[1];
         final boolean[] flags = new boolean[1];
         final ClassFileTransformer classFileTransformer = new ClassFileTransformer() {
            @Override
            public byte[] transform(ClassLoader classLoader, String text, Class<?> typex, ProtectionDomain protectionDomain, byte[] bytes) {
               if (typex != type2) {
                  return null;
               }

               try {
                  ClassReader classReader = new ClassReader(bytes);
                  ClassWriter classWriter = new ClassWriter(classReader, 1);
                  classReader.accept(new ClassVisitor(589824, classWriter) {
                     @Override
                     public MethodVisitor visitMethod(int index, String textx, String text2, String text3, String[] texts) {
                        MethodVisitor classReader = super.visitMethod(index, textx, text2, text3, texts);
                        if (textx.equals("keyboard") && text2.equals("()V")) {
                           flags[0] = true;
                           return new MethodVisitor(589824, classReader) {
                              @Override
                              public void visitCode() {
                                 super.visitCode();
                                 super.visitMethodInsn(184, "org/lwjgl/input/Keyboard", "getEventKey", "()I", false);
                                 super.visitMethodInsn(184, "org/lwjgl/input/Keyboard", "getEventKeyState", "()Z", false);
                                 super.visitMethodInsn(184, "org/lwjgl/input/Keyboard", "isRepeatEvent", "()Z", false);
                                 super.visitMethodInsn(184, "org/lwjgl/opengl/Display", "isActive", "()Z", false);
                                 super.visitMethodInsn(184, "io.github.raveninjection.hook.KeyProbeBridge".replace('.', '/'), "before", "(IZZZ)V", false);
                              }

                              @Override
                              public void visitInsn(int index) {
                                 if (index == 177) {
                                    super.visitFieldInsn(178, "io/github/raveninjection/client/runtime/Lifecycle", "requestedGui", "Z");
                                    super.visitMethodInsn(184, "io.github.raveninjection.hook.KeyProbeBridge".replace('.', '/'), "after", "(Z)V", false);
                                 }

                                 super.visitInsn(index);
                              }
                           };
                        } else {
                           return classReader;
                        }
                     }
                  }, 0);
                  byte[] byteValues = classWriter.toByteArray();
                  if (!FrameProbe.schema(bytes).equals(FrameProbe.schema(byteValues))) {
                     throw new IllegalStateException("The input probe changed the client schema");
                  } else {
                     return byteValues;
                  }
               } catch (Throwable exception3) {
                  throwables[0] = exception3;
                  return null;
               }
            }
         };
         instrumentation.addTransformer(classFileTransformer, true);

         try {
            MethodLinks.retransform(instrumentation, type2);
            if (throwables[0] != null || !flags[0]) {
               throw new IllegalStateException("Could not install the input probe", throwables[0]);
            }

            field.set(null, new Runnable() {
               @Override
               public void run() {
                  instrumentation.removeTransformer(classFileTransformer);

                  try {
                     MethodLinks.retransform(instrumentation, type2);
                     field.set(null, null);
                  } catch (Exception exception4) {
                     throw new IllegalStateException("Could not restore the client input handler", exception4);
                  }
               }
            });
         } catch (Throwable exception5) {
            instrumentation.removeTransformer(classFileTransformer);
            MethodLinks.retransform(instrumentation, type2);
            throw exception5;
         }
      } else {
         Runnable byteValues = (Runnable)field.get(null);
         if (byteValues == null) {
            throw new IllegalStateException("No input probe is active");
         }

         byteValues.run();
      }

      LinkedHashMap linkedHashMap = new LinkedHashMap();
      linkedHashMap.put("inputProbeActive", field.get(null) != null);

      for (String text4 : new String[]{"calls", "insertDown", "insertUp", "insertRepeat", "insertInactive", "insertRequested", "escapeDown", "unknown"}) {
         linkedHashMap.put(text4, type3.getField(text4).get(null));
      }

      linkedHashMap.put("inputCodeRestored", !flag);
      return linkedHashMap;
   }
}
