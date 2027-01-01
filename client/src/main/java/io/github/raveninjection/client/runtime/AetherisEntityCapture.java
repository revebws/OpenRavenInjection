package io.github.raveninjection.client.runtime;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;

public final class AetherisEntityCapture {
   private static boolean resolved;
   private static Field capturing;
   private static Method abort;

   private AetherisEntityCapture() {
   }

   public static void abort(String text) {
      if (!resolved) {
         resolved = true;

         try {
            Class type = Class.forName("dev.aetheris.mc189.arc.EntityCapture", false, Minecraft.class.getClassLoader());
            Field declaredField = type.getDeclaredField("capturing");
            declaredField.setAccessible(true);
            Method method = type.getMethod("abort", String.class);
            capturing = declaredField;
            abort = method;
         } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
         }
      }

      if (abort != null) {
         try {
            if (capturing.getBoolean(null)) {
               abort.invoke(null, text);
            }
         } catch (ReflectiveOperationException | LinkageError | RuntimeException exception2) {
            abort = null;
         }
      }
   }
}
