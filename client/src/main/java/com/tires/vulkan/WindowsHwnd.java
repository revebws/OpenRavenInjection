package com.tires.vulkan;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public final class WindowsHwnd {
   private static volatile Field displayImplField;

   private WindowsHwnd() {
   }

   public static long find() {
      try {
         Field field = displayImplField;
         if (field == null) {
            Class type = Class.forName("org.lwjgl.opengl.Display");
            field = type.getDeclaredField("display_impl");
            field.setAccessible(true);
            displayImplField = field;
         }

         Object object = field.get(null);
         if (object == null) {
            return 0L;
         }

         long time = peerHwnd(object);
         if (time != 0L) {
            return time;
         }

         long time2 = invokeLong(object, "getHwnd");
         if (time2 != 0L) {
            return time2;
         }

         Field field2 = findField(object.getClass(), "hwnd");
         if (field2 != null) {
            field2.setAccessible(true);
            return field2.getLong(object);
         }
      } catch (Throwable exception) {
      }

      return 0L;
   }

   private static long peerHwnd(Object object) {
      try {
         Field field = findField(object.getClass(), "peer_info");
         if (field == null) {
            return 0L;
         }

         field.setAccessible(true);
         Object object2 = field.get(object);
         return object2 == null ? 0L : invokeLong(object2, "getHwnd");
      } catch (Throwable exception) {
         return 0L;
      }
   }

   private static long invokeLong(Object object, String text) {
      try {
         Method method = object.getClass().getMethod(text);
         method.setAccessible(true);
         Object object2 = method.invoke(object);
         return object2 instanceof Number ? ((Number)object2).longValue() : 0L;
      } catch (Throwable exception) {
         return 0L;
      }
   }

   private static Field findField(Class<?> type, String text) {
      for (Class type2 = type; type2 != null; type2 = type2.getSuperclass()) {
         try {
            return type2.getDeclaredField(text);
         } catch (NoSuchFieldException exception) {
         }
      }

      return null;
   }
}
