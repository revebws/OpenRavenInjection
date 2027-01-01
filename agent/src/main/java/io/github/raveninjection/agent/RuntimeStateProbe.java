package io.github.raveninjection.agent;

import java.io.File;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

final class RuntimeStateProbe {
   private RuntimeStateProbe() {
   }

   static ClassLoader payload(Class<?> type) throws Exception {
      Class type2;
      try {
         type2 = Class.forName("io.github.raveninjection.hook.LinkBridge", false, type.getClassLoader());
      } catch (ClassNotFoundException exception) {
         return null;
      }

      Object object = type2.getField("linker").get(null);
      if (object == null) {
         return null;
      }

      Field declaredField = object.getClass().getDeclaredField("payload");
      declaredField.setAccessible(true);
      return (ClassLoader)declaredField.get(object);
   }

   static Map<String, Object> run(Instrumentation instrumentation, Class<?> type, Path path) throws Exception {
      final ClassLoader classLoader = payload(type);
      if (classLoader == null) {
         throw new IllegalStateException("Raven has not been injected into this instance");
      }

      final LinkedHashMap linkedHashMap = new LinkedHashMap();
      linkedHashMap.putAll(
         FrameProbe.task(
            instrumentation,
            type,
            path,
            new Consumer<Object>() {
               @Override
               public void accept(Object object) {
                  try {
                     Class type2 = Class.forName("io.github.raveninjection.client.runtime.Lifecycle", false, classLoader);

                     for (String text : new String[]{"ready", "requestedGui", "lastKey", "lastKeyState", "lastKeyTime"}) {
                        Field declaredField = type2.getDeclaredField(text);
                        declaredField.setAccessible(true);
                        linkedHashMap.put(text, declaredField.get(null));
                     }

                     Class type3 = Class.forName("io.github.raveninjection.client.runtime.GuiKeyBinding", false, classLoader);
                     linkedHashMap.put("guiNativeKey", type3.getMethod("nativeKey").invoke(null));
                     Class type4 = Class.forName("keystrokesmod.module.impl.client.Rise", false, classLoader);
                     linkedHashMap.put("riseEnabled", type4.getMethod("isActive").invoke(null));
                     Class type5 = Class.forName("keystrokesmod.module.ModuleManager", false, classLoader);
                     Class type6 = Class.forName("keystrokesmod.module.Module", false, classLoader);
                     Object object2 = type5.getMethod("getModule", String.class).invoke(null, "Interface");
                     linkedHashMap.put("riseInterfaceEnabled", object2 != null && Boolean.TRUE.equals(type6.getMethod("isEnabled").invoke(object2)));
                     Object object3 = Class.forName("keystrokesmod.Raven", false, classLoader).getField("currentProfile").get(null);
                     linkedHashMap.put("activeProfile", object3 == null ? null : object3.getClass().getMethod("getName").invoke(object3));
                     Class type7 = Class.forName("io.github.raveninjection.client.platform.ReflectionAccess", false, classLoader);

                     for (String text2 : new String[]{"theWorld", "thePlayer", "currentScreen", "inGameHasFocus", "mcDataDir"}) {
                        Field field = (Field)type7.getMethod("findField", Class.class, String[].class).invoke(null, object.getClass(), new String[]{text2});
                        Object object4 = field.get(object);
                        linkedHashMap.put(
                           text2,
                           object4 == null
                              ? "null"
                              : (object4 instanceof Boolean ? object4 : (object4 instanceof File ? ((File)object4).getCanonicalPath() : object4.getClass().getName()))
                        );
                     }

                     Class type8 = Class.forName("org.lwjgl.opengl.Display", false, object.getClass().getClassLoader());
                     linkedHashMap.put("displayActive", type8.getMethod("isActive").invoke(null));
                  } catch (Exception exception) {
                     throw new IllegalStateException("Could not inspect the injected runtime", exception);
                  }
               }
            }
         )
      );
      linkedHashMap.remove("originalCodeRestored");
      linkedHashMap.put("temporaryTaskHookRemoved", true);
      return linkedHashMap;
   }
}
