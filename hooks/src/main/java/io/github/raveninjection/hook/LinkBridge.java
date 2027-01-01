package io.github.raveninjection.hook;

import java.lang.invoke.CallSite;
import java.lang.invoke.MethodType;
import java.lang.invoke.MethodHandles.Lookup;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

public final class LinkBridge {
   private static final AtomicInteger sequence = new AtomicInteger();
   public static volatile Function<Object[], CallSite> linker;

   private LinkBridge() {
   }

   public static int nextId() {
      return sequence.incrementAndGet();
   }

   public static CallSite bootstrap(Lookup var0, String var1, MethodType var2, int var3) {
      Function var4 = linker;
      if (var4 == null) {
         throw new IllegalStateException("Raven runtime links are not installed");
      } else {
         return (CallSite)var4.apply(new Object[]{var0, var2, var3});
      }
   }
}
