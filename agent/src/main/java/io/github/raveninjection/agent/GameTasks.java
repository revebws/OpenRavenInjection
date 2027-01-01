package io.github.raveninjection.agent;

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

final class GameTasks {
   private GameTasks() {
   }

   static Map<String, Object> run(Class<?> type, RuntimeNamespace runtimeNamespace, Consumer<Object> consumer) throws Exception {
      String text = runtimeNamespace.mapMethodName("net/minecraft/client/Minecraft", "getMinecraft", "()Lnet/minecraft/client/Minecraft;");
      Method declaredMethod = type.getDeclaredMethod(text);
      declaredMethod.setAccessible(true);
      Object object = declaredMethod.invoke(null);
      if (object == null) {
         throw new IllegalStateException("Minecraft is not initialized");
      }

      String text2 = runtimeNamespace.mapMethodName(
         "net/minecraft/client/Minecraft", "addScheduledTask", "(Ljava/lang/Runnable;)Lcom/google/common/util/concurrent/ListenableFuture;"
      );
      Method declaredMethod2 = type.getDeclaredMethod(text2, Runnable.class);
      declaredMethod2.setAccessible(true);
      Method method = Class.forName("org.lwjgl.opengl.GL11", false, type.getClassLoader()).getMethod("glGetString", int.class);
      CountDownLatch countDownLatch = new CountDownLatch(1);
      AtomicInteger atomicInteger = new AtomicInteger();
      Throwable[] throwables = new Throwable[1];
      LinkedHashMap linkedHashMap = new LinkedHashMap();
      Runnable runnable = () -> {
         if (atomicInteger.compareAndSet(0, 1)) {
            try {
               String text3 = (String)method.invoke(null, 7938);
               if (text3 == null || text3.isEmpty()) {
                  throw new IllegalStateException("The scheduled game task has no OpenGL context");
               }

               linkedHashMap.put("gameThread", Thread.currentThread().getName());
               linkedHashMap.put("openGlContextVerified", true);
               linkedHashMap.put("gameThreadDispatch", "scheduled-task");
               consumer.accept(object);
            } catch (Throwable exception) {
               throwables[0] = exception;
            } finally {
               atomicInteger.set(2);
               countDownLatch.countDown();
            }
         }
      };
      Object object2 = declaredMethod2.invoke(object, runnable);
      boolean flag = false;
      boolean flag2 = false;

      try {
         flag = countDownLatch.await(45L, TimeUnit.SECONDS);
      } catch (InterruptedException exception2) {
         flag2 = true;
      }

      if (!flag) {
         if (atomicInteger.compareAndSet(0, 3)) {
            if (object2 instanceof Future) {
               ((Future)object2).cancel(false);
            }

            if (flag2) {
               Thread.currentThread().interrupt();
            }

            throw new IllegalStateException("Minecraft did not begin its scheduled client-thread task");
         }

         while (true) {
            try {
               countDownLatch.await();
               break;
            } catch (InterruptedException exception3) {
               flag2 = true;
            }
         }
      }

      if (flag2) {
         Thread.currentThread().interrupt();
      }

      if (throwables[0] != null) {
         throw new IllegalStateException("The scheduled client-thread task failed", throwables[0]);
      }

      linkedHashMap.put("classSchemaPreserved", true);
      linkedHashMap.put("temporaryTaskHookUsed", false);
      return linkedHashMap;
   }
}
