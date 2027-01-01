package io.github.raveninjection.agent;

import io.github.raveninjection.asm.ClassReader;
import io.github.raveninjection.asm.ClassVisitor;
import io.github.raveninjection.asm.ClassWriter;
import io.github.raveninjection.asm.FieldVisitor;
import io.github.raveninjection.asm.MethodVisitor;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.jar.JarFile;

final class FrameProbe {
   private FrameProbe() {
   }

   static Map<String, Object> run(Instrumentation instrumentation, Class<?> type, Path path) throws Exception {
      return run(instrumentation, type, path, null, 8);
   }

   static Map<String, Object> task(Instrumentation instrumentation, Class<?> type, Path path, Consumer<Object> consumer) throws Exception {
      return run(instrumentation, type, path, consumer, 1);
   }

   private static Map<String, Object> run(Instrumentation instrumentation, Class<?> type, Path path, Consumer<Object> consumer, int index) throws Exception {
      return run(instrumentation, type, path, consumer, index, null);
   }

   static Map<String, Object> observe(Instrumentation instrumentation, Class<?> type, Path path, Predicate<Object> predicate) throws Exception {
      return run(instrumentation, type, path, null, Integer.MAX_VALUE, predicate);
   }

   private static Map<String, Object> run(
      Instrumentation instrumentation, final Class<?> type, Path path, final Consumer<Object> consumer, final int index, final Predicate<Object> predicate
   ) throws Exception {
      Class type2;
      try {
         type2 = Class.forName("io.github.raveninjection.hook.FrameBridge", true, type.getClassLoader());
      } catch (ClassNotFoundException exception) {
         byte[] byteValues;
         try (
            JarFile jarFile = new JarFile(path.toFile());
            InputStream exception2 = jarFile.getInputStream(jarFile.getJarEntry("io.github.raveninjection.hook.FrameBridge".replace('.', '/') + ".class"));
         ) {
            ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            byte[] byteValues2 = new byte[8192];

            int index2;
            while ((index2 = exception2.read(byteValues2)) >= 0) {
               byteArrayOutputStream.write(byteValues2, 0, index2);
            }

            byteValues = byteArrayOutputStream.toByteArray();
         }

         new ClassDefiner(instrumentation, type).define("io.github.raveninjection.hook.FrameBridge", byteValues);
         type2 = Class.forName("io.github.raveninjection.hook.FrameBridge", true, type.getClassLoader());
      }

      Class type3 = type2;
      synchronized (type3) {
         final Field field = type3.getField("handler");
         if (field.get(null) != null) {
            throw new IllegalStateException("A game-thread task is already active");
         }

         type3.getField("failure").set(null, null);
         final String text4 = loopMethod(type);
         final Method method = Class.forName("org.lwjgl.opengl.GL11", false, type.getClassLoader()).getMethod("glGetString", int.class);
         final CountDownLatch countDownLatch = new CountDownLatch(1);
         final LinkedHashMap linkedHashMap = new LinkedHashMap();
         final Throwable[] throwables = new Throwable[1];
         final Thread[] threads = new Thread[1];
         final int[] indexs = new int[1];
         field.set(null, new Consumer<Object>() {
            private int frames;

            @Override
            public void accept(Object object) {
               if (this.frames < index && throwables[0] == null) {
                  try {
                     threads[0] = Thread.currentThread();
                     if (!type.isInstance(object)) {
                        throw new IllegalStateException("Unexpected game-thread receiver");
                     }

                     if (this.frames == 0) {
                        String text5 = (String)method.invoke(null, 7938);
                        if (text5 == null || text5.isEmpty()) {
                           throw new IllegalStateException("The game thread has no OpenGL context");
                        }

                        linkedHashMap.put("gameThread", Thread.currentThread().getName());
                        linkedHashMap.put("openGlContextVerified", true);
                        linkedHashMap.put("loopMethod", text4);
                        if (consumer != null) {
                           consumer.accept(object);
                        }
                     }

                     this.frames++;
                     indexs[0] = this.frames;
                     if (predicate == null ? this.frames == index : predicate.test(object)) {
                        linkedHashMap.put("observedFrames", this.frames);
                        field.set(null, null);
                        countDownLatch.countDown();
                     }
                  } catch (Throwable exception3) {
                     throwables[0] = exception3;

                     try {
                        field.set(null, null);
                     } catch (IllegalAccessException exception4) {
                     }

                     countDownLatch.countDown();
                  }
               }
            }
         });
         final boolean[] flags = new boolean[1];
         ClassFileTransformer classFileTransformer = new ClassFileTransformer() {
            @Override
            public byte[] transform(ClassLoader classLoader, String text, Class<?> typex, ProtectionDomain protectionDomain, byte[] bytes) {
               if (type != type) {
                  return null;
               }

               try {
                  ClassReader classReader = new ClassReader(bytes);
                  ClassWriter classWriter = new ClassWriter(classReader, 1);
                  final int[] byteValues = new int[1];
                  classReader.accept(new ClassVisitor(589824, classWriter) {
                     @Override
                     public MethodVisitor visitMethod(int index, String textx, String text2, String text3, String[] texts) {
                        MethodVisitor classReader = super.visitMethod(index, textx, text2, text3, texts);
                        if (textx.equals(text4) && text2.equals("()V") && (index & 8) == 0) {
                           byteValues[0]++;
                           return new MethodVisitor(589824, classReader) {
                              @Override
                              public void visitCode() {
                                 super.visitCode();
                                 super.visitVarInsn(25, 0);
                                 super.visitMethodInsn(184, "io/github/raveninjection/hook/FrameBridge", "onFrame", "(Ljava/lang/Object;)V", false);
                              }
                           };
                        } else {
                           return classReader;
                        }
                     }
                  }, 0);
                  if (byteValues[0] != 1) {
                     throw new IllegalStateException("The game loop hook is ambiguous");
                  }

                  byte[] jarFile = classWriter.toByteArray();
                  if (!FrameProbe.schema(bytes).equals(FrameProbe.schema(jarFile))) {
                     throw new IllegalStateException("The game class schema changed");
                  }

                  flags[0] = true;
                  return jarFile;
               } catch (Throwable exception2) {
                  throwables[0] = exception2;
                  countDownLatch.countDown();
                  return null;
               }
            }
         };
         boolean flag = false;

         try {
            instrumentation.addTransformer(classFileTransformer, true);
            MethodLinks.retransform(instrumentation, type);
            flag = flags[0];
            if (!flag && throwables[0] == null) {
               throw new IllegalStateException("The game class was not transformed");
            }

            if (!countDownLatch.await(predicate != null ? 20L : (consumer == null ? 12L : 35L), TimeUnit.SECONDS)) {
               IllegalStateException illegalStateException = new IllegalStateException(
                  "The game did not finish the client-thread task: completed=" + indexs[0] + ", required=" + (predicate == null ? index : "observer")
               );
               Thread thread2 = threads[0];
               if (thread2 == null) {
                  for (Thread thread3 : Thread.getAllStackTraces().keySet()) {
                     if (thread3.getName().equals("Client thread")) {
                        thread2 = thread3;
                     }
                  }
               }

               if (thread2 != null) {
                  IllegalStateException illegalStateException2 = new IllegalStateException("Game thread at timeout: " + thread2.getState());
                  illegalStateException2.setStackTrace(thread2.getStackTrace());
                  illegalStateException.addSuppressed(illegalStateException2);
               }

               throw illegalStateException;
            }

            if (throwables[0] != null) {
               throw new IllegalStateException("The game-thread hook failed", throwables[0]);
            }

            linkedHashMap.put("classSchemaPreserved", true);
         } finally {
            field.set(null, null);
            instrumentation.removeTransformer(classFileTransformer);
            if (flag) {
               MethodLinks.retransform(instrumentation, type);
            }
         }

         linkedHashMap.put("originalCodeRestored", true);
         return linkedHashMap;
      }
   }

   private static String loopMethod(Class<?> type) throws NoSuchMethodException {
      String[] name = type.getName().equals("ave") ? new String[]{"av"} : new String[]{"runGameLoop", "func_71411_J", "m_97212553"};

      for (String text : name) {
         try {
            Method declaredMethod = type.getDeclaredMethod(text);
            if (declaredMethod.getReturnType() == void.class) {
               return text;
            }
         } catch (NoSuchMethodException exception) {
         }
      }

      throw new NoSuchMethodException("Minecraft 1.8.9 game loop");
   }

   static List<String> schema(byte[] bytes) {
      final ArrayList arrayList = new ArrayList();
      new ClassReader(bytes).accept(new ClassVisitor(589824) {
         @Override
         public void visit(int index, int index2, String text, String text2, String text3, String[] texts) {
            arrayList.add(index2 + ":" + text + ":" + text3 + ":" + Arrays.toString(texts));
         }

         @Override
         public FieldVisitor visitField(int index, String text, String text2, String text3, Object object) {
            arrayList.add("F:" + index + ":" + text + ":" + text2);
            return null;
         }

         @Override
         public MethodVisitor visitMethod(int index, String text, String text2, String text3, String[] texts) {
            arrayList.add("M:" + index + ":" + text + ":" + text2);
            return null;
         }
      }, 7);
      return arrayList;
   }
}
