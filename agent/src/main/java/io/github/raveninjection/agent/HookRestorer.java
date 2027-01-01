package io.github.raveninjection.agent;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;

final class HookRestorer {
   private HookRestorer() {
   }

   static void restore(Instrumentation instrumentation, ClassFileTransformer classFileTransformer, Class<?>[] types) throws Exception {
      boolean flag = instrumentation.removeTransformer(classFileTransformer);

      try {
         if (types.length != 0) {
            instrumentation.retransformClasses(types);
         }
      } catch (Throwable exception) {
         if (flag) {
            try {
               instrumentation.addTransformer(classFileTransformer, true);
            } catch (Throwable exception2) {
               exception.addSuppressed(exception2);
            }
         }

         if (exception instanceof Exception) {
            throw (Exception)exception;
         } else {
            throw (Error)exception;
         }
      }
   }
}
