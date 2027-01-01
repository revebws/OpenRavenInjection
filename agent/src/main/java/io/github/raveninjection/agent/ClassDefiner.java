package io.github.raveninjection.agent;

import java.lang.instrument.Instrumentation;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.security.ProtectionDomain;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

final class ClassDefiner {
   private final ClassLoader loader;
   private final ProtectionDomain domain;
   private final Method define;
   private final Method find;

   ClassDefiner(Instrumentation instrumentation, Class<?> type) throws Exception {
      this.loader = type.getClassLoader();
      this.domain = type.getProtectionDomain();
      openJavaLang(instrumentation);
      this.find = ClassLoader.class.getDeclaredMethod("findLoadedClass", String.class);
      this.define = ClassLoader.class.getDeclaredMethod("defineClass", String.class, byte[].class, int.class, int.class, ProtectionDomain.class);
      this.find.setAccessible(true);
      this.define.setAccessible(true);
   }

   Class<?> define(String text, byte[] bytes) throws Exception {
      Class type = (Class)this.find.invoke(this.loader, text);
      if (type != null) {
         return type;
      }

      try {
         return (Class<?>)this.define.invoke(this.loader, text, bytes, 0, bytes.length, this.domain);
      } catch (InvocationTargetException exception) {
         Throwable cause = exception.getCause();
         if (cause instanceof Exception) {
            throw (Exception)cause;
         } else if (cause instanceof Error) {
            throw (Error)cause;
         } else {
            throw exception;
         }
      }
   }

   private static void openJavaLang(Instrumentation instrumentation) throws Exception {
      Class type;
      try {
         type = Class.forName("java.lang.Module");
      } catch (ClassNotFoundException exception) {
         return;
      }

      Object object = Class.class.getMethod("getModule").invoke(Object.class);
      Object object2 = Class.class.getMethod("getModule").invoke(ClassDefiner.class);
      HashMap hashMap = new HashMap();
      hashMap.put("java.lang", Collections.singleton(object2));
      Method method = Instrumentation.class.getMethod("redefineModule", type, Set.class, Map.class, Map.class, Set.class, Map.class);
      method.invoke(instrumentation, object, Collections.emptySet(), Collections.emptyMap(), hashMap, Collections.emptySet(), Collections.emptyMap());
   }
}
