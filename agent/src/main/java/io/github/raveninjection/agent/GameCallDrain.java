package io.github.raveninjection.agent;

import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.TimeUnit;

final class GameCallDrain {
   private GameCallDrain() {
   }

   static void await(Set<String> set, long time) throws InterruptedException {
      if (!set.isEmpty()) {
         if (contains(Thread.currentThread().getStackTrace(), set)) {
            throw new IllegalStateException("Unload must finish outside active game calls");
         }

         long time2 = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(time);

         while (true) {
            boolean flag = false;

            for (Entry entry : Thread.getAllStackTraces().entrySet()) {
               if (contains((StackTraceElement[])entry.getValue(), set)) {
                  flag = true;
                  break;
               }
            }

            if (!flag) {
               return;
            }

            if (System.nanoTime() >= time2) {
               throw new IllegalStateException("Active game calls did not finish before Unload");
            }

            Thread.sleep(2L);
         }
      }
   }

   private static boolean contains(StackTraceElement[] stackTraceElements, Set<String> set) {
      for (StackTraceElement stackTraceElement : stackTraceElements) {
         if (set.contains(stackTraceElement.getClassName())) {
            return true;
         }
      }

      return false;
   }
}
