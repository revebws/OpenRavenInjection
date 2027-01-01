package io.github.raveninjection.client.runtime;

public final class MouseRotationScope {
   private static final ThreadLocal<Boolean> ACTIVE = ThreadLocal.withInitial(() -> Boolean.FALSE);

   private MouseRotationScope() {
   }

   public static void begin() {
      ACTIVE.set(Boolean.TRUE);
   }

   public static void clear() {
      ACTIVE.set(Boolean.FALSE);
   }

   public static boolean consume() {
      if (!ACTIVE.get()) {
         return false;
      }

      ACTIVE.set(Boolean.FALSE);
      return true;
   }
}
