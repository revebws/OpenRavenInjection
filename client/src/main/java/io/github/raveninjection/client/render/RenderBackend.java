package io.github.raveninjection.client.render;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.MethodHandles.Lookup;
import net.minecraft.client.Minecraft;

public final class RenderBackend {
   private static final MethodHandle FULL;
   private static final MethodHandle BARRIER;

   private RenderBackend() {
   }

   public static boolean usesCompatibilityRenderer() {
      if (FULL == null) {
         return false;
      }

      try {
         return (boolean)FULL.invokeExact();
      } catch (Throwable exception) {
         throw new IllegalStateException("Cannot read the Aetheris renderer state", exception);
      }
   }

   public static void flushTextureDraws() {
      if (usesCompatibilityRenderer()) {
         try {
            BARRIER.invokeExact();
         } catch (Throwable exception) {
            throw new IllegalStateException("Cannot flush the Aetheris renderer", exception);
         }
      }
   }

   static {
      Object object = null;
      Object object2 = null;

      try {
         Class type = Class.forName("dev.aetheris.mc189.compat.CompatRecorder", false, Minecraft.class.getClassLoader());
         Lookup lookup = MethodHandles.publicLookup();
         object = lookup.findStatic(type, "full", MethodType.methodType(boolean.class));
         object2 = lookup.findStatic(type, "barrier", MethodType.methodType(void.class));
      } catch (ClassNotFoundException | NoSuchMethodException | IllegalAccessException | LinkageError exception) {
         object = null;
         object2 = null;
      }

      FULL = (MethodHandle)object;
      BARRIER = (MethodHandle)object2;
   }
}
