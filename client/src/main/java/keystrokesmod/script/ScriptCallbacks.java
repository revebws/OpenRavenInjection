package keystrokesmod.script;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

public final class ScriptCallbacks {
   private ScriptCallbacks() {
   }

   public static MethodHandle bind(Method method, Object receiver) throws IllegalAccessException {
      method.setAccessible(true);
      MethodHandle handle = MethodHandles.lookup().unreflect(method);
      if (!Modifier.isStatic(method.getModifiers())) {
         handle = handle.bindTo(receiver);
      }

      return handle.asSpreader(Object[].class, method.getParameterCount()).asType(MethodType.methodType(Object.class, Object[].class));
   }
}
