package io.github.raveninjection.hook;

import java.util.function.Consumer;

public final class FrameBridge {
   public static volatile Consumer<Object> handler;
   public static volatile Throwable failure;

   private FrameBridge() {
   }

   public static void onFrame(Object var0) {
      Consumer var1 = handler;
      if (var1 != null) {
         try {
            var1.accept(var0);
         } catch (Throwable var3) {
            failure = var3;
            handler = null;
         }
      }
   }
}
