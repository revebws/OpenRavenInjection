package io.github.raveninjection.client.runtime;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

public final class OrnitheResources {
   private OrnitheResources() {
   }

   public static boolean add(Object object, Object object2) {
      if (object == null) {
         return false;
      }

      String name = object.getClass().getName();
      if (!name.startsWith("net.ornithemc.osl.resource.loader.")) {
         return false;
      }

      try {
         Field field = null;

         for (Class type = object.getClass(); type != null && field == null; type = type.getSuperclass()) {
            for (Field field2 : type.getDeclaredFields()) {
               if (field2.getName().equals("resourceManager")) {
                  field = field2;
               }
            }
         }

         if (field == null) {
            return false;
         }

         field.setAccessible(true);
         Object object3 = field.get(object);
         if (object3 == null) {
            return false;
         }

         Class type2 = Class.forName(name.substring(0, name.lastIndexOf(46)) + ".WrappedResourcePack", true, object.getClass().getClassLoader());
         Object object4 = null;

         for (Constructor constructor : type2.getConstructors()) {
            if (constructor.getParameterCount() == 1 && constructor.getParameterTypes()[0].isInstance(object2)) {
               object4 = constructor.newInstance(object2);
            }
         }

         if (object4 == null) {
            return false;
         }

         for (Method method : object3.getClass().getMethods()) {
            if (method.getName().equals("add") && method.getParameterCount() == 1 && method.getParameterTypes()[0].isInstance(object4)) {
               method.invoke(object3, object4);
               return true;
            }
         }

         return false;
      } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
         return false;
      }
   }
}
