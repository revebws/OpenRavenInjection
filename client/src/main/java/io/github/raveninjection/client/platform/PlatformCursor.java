package io.github.raveninjection.client.platform;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import org.lwjgl.input.Mouse;

public final class PlatformCursor {
   private static MethodHandle icon;
   private static boolean resolved;

   private PlatformCursor() {
   }

   public static void arrow() {
      if (!resolved) {
         resolved = true;

         try {
            Class<?> cursor = Class.forName("org.polyfrost.oneconfig.internal.legacy.FullscreenCursor");
            icon = MethodHandles.publicLookup().findStatic(cursor, "setIcon", MethodType.methodType(void.class, int.class));
         } catch (ReflectiveOperationException exception) {
         }
      }

      if (Mouse.isCreated() && Mouse.isGrabbed()) {
         Mouse.setGrabbed(false);
      }

      if (icon != null) {
         try {
            icon.invokeExact((int)0);
         } catch (Throwable failure) {
            icon = null;
         }
      }
   }
}
