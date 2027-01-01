package io.github.raveninjection.agent;

import java.io.File;
import java.io.IOException;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

final class ScriptProbe {
   private ScriptProbe() {
   }

   static Map<String, Object> run(Instrumentation instrumentation, Class<?> type, Path path) throws Exception {
      final ClassLoader classLoader = RuntimeStateProbe.payload(type);
      if (classLoader == null) {
         throw new IllegalStateException("Raven has not been injected");
      }

      final LinkedHashMap linkedHashMap = new LinkedHashMap();
      linkedHashMap.putAll(ScriptApiLinks.verify(classLoader));
      linkedHashMap.putAll(
         GameTasks.run(
            type,
            new RuntimeNamespace(type),
            new Consumer<Object>() {
               @Override
               public void accept(Object object) {
                  ArrayList arrayList = new ArrayList();
                  Object object2 = null;
                  List list = null;

                  try {
                     Class type2 = Class.forName("keystrokesmod.Raven", false, classLoader);
                     object2 = type2.getField("scriptManager").get(null);
                     if (object2 == null) {
                        throw new IllegalStateException("Script manager is not initialized");
                     }

                     Field field = object2.getClass().getField("imports");
                     list = (List)field.get(object2);
                     ArrayList arrayList2 = new ArrayList();

                     for (Object object3 : list) {
                        arrayList2.add(String.valueOf(object3));
                     }

                     arrayList2.add("net.minecraft.client.Minecraft");
                     arrayList2.add("net.minecraft.util.Timer");
                     field.set(object2, arrayList2);
                     arrayList2.add("net.minecraft.client.gui.GuiScreen");
                     Class type3 = Class.forName("keystrokesmod.script.Script", true, classLoader);
                     Object constructor = type3.getConstructor(String.class).newInstance("RavenInjectionCheck");
                     arrayList.add(constructor);
                     String text = "public static class Nested { int value(){return 42;} } public int value(){return new Nested().value();} public static class AChild extends ZParent {} public static class ZParent extends GuiScreen {} public int inherited(){return new AChild().width;} public boolean alias(){return Minecraft.getMinecraft()!=null;} public boolean player(){return client.getPlayer()!=null;} public float timerSpeed(){return ((keystrokesmod.mixin.impl.accessor.IAccessorMinecraft)Minecraft.getMinecraft()).getTimer().timerSpeed;}";
                     type3.getMethod("setCode", String.class).invoke(constructor, text);
                     if (!Boolean.TRUE.equals(type3.getMethod("run").invoke(constructor)) || type3.getField("error").getBoolean(constructor)) {
                        throw new IllegalStateException("The runtime script failed to compile/load: " + type3.getField("compileError").get(constructor));
                     }

                     Class type4 = (Class)type3.getField("clazz").get(constructor);
                     Object object4 = type3.getField("instance").get(constructor);
                     if (!Integer.valueOf(42).equals(type4.getMethod("value").invoke(object4))) {
                        throw new AssertionError("Nested script execution failed");
                     }

                     if (!Boolean.TRUE.equals(type4.getMethod("alias").invoke(object4))) {
                        throw new AssertionError("Named Minecraft calls were not remapped");
                     }

                     if (!Integer.valueOf(0).equals(type4.getMethod("inherited").invoke(object4))) {
                        throw new AssertionError("Forward nested hierarchy fields were not remapped");
                     }

                     linkedHashMap.put("forwardNestedMinecraftHierarchy", true);
                     float value2 = (Float)type4.getMethod("timerSpeed").invoke(object4);
                     if (Float.isNaN(value2) || value2 <= 0.0F) {
                        throw new AssertionError("The script accessor bridge failed");
                     }

                     linkedHashMap.put("compiledScriptExecuted", true);
                     linkedHashMap.put("nestedScriptExecuted", true);
                     linkedHashMap.put("minecraftCallsMapped", true);
                     linkedHashMap.put("accessorCallsMapped", true);
                     linkedHashMap.put("playerApiReturnedEntity", type4.getMethod("player").invoke(object4));
                     Object constructor2 = type3.getConstructor(String.class).newInstance("RavenInjectionInvalid");
                     arrayList.add(constructor2);
                     type3.getMethod("setCode", String.class).invoke(constructor2, "public void broken( { }");
                     if (Boolean.TRUE.equals(type3.getMethod("run").invoke(constructor2)) || !type3.getField("error").getBoolean(constructor2)) {
                        throw new AssertionError("Invalid script was accepted");
                     }

                     String text2 = (String)type3.getField("compileError").get(constructor2);
                     if (text2.isEmpty() || text2.contains("NullPointerException")) {
                        throw new AssertionError("Invalid-script diagnostics were lost: " + text2);
                     }

                     linkedHashMap.put("invalidScriptRejected", true);
                     linkedHashMap.put("invalidScriptDiagnosticPreserved", true);
                     Object constructor3 = type3.getConstructor(String.class).newInstance("RavenInjectionBlocked");
                     arrayList.add(constructor3);
                     type3.getMethod("setCode", String.class).invoke(constructor3, "public Object unsafe(){return java.lang.Runtime.getRuntime();}");
                     boolean flag = Boolean.TRUE.equals(type3.getMethod("run").invoke(constructor3));
                     boolean flag2 = !flag;
                     if (flag) {
                        Class type5 = (Class)type3.getField("clazz").get(constructor3);
                        Object object5 = type3.getField("instance").get(constructor3);

                        try {
                           type5.getMethod("unsafe").invoke(object5);
                        } catch (InvocationTargetException exception) {
                           flag2 = exception.getCause() instanceof LinkageError || exception.getCause() instanceof SecurityException;
                        }
                     }

                     if (!flag2) {
                        throw new AssertionError("The script class policy was bypassed");
                     }

                     linkedHashMap.put("blockedClassStillDenied", true);
                     linkedHashMap.put("compiler", object2.getClass().getField("compiler").get(object2).getClass().getName());
                  } catch (Throwable exception2) {
                     Throwable throwable = exception2;

                     while (throwable instanceof InvocationTargetException && throwable.getCause() != null) {
                        throwable = throwable.getCause();
                     }

                     throw new IllegalStateException("Runtime script verification failed", throwable);
                  } finally {
                     if (object2 != null) {
                        try {
                           if (list != null) {
                              object2.getClass().getField("imports").set(object2, list);
                           }

                           File file = new File((String)object2.getClass().getField("COMPILED_DIR").get(object2));

                           for (Object object6 : arrayList) {
                              String text3 = (String)object6.getClass().getField("scriptName").get(object6);
                              File[] files = file.listFiles(
                                 (value3, value4) -> value4.equals(text3 + ".class") || value4.equals(text3 + ".java") || value4.startsWith(text3 + "$")
                              );
                              if (files != null) {
                                 for (File file2 : files) {
                                    if (!file2.delete()) {
                                       throw new IOException("Could not remove generated verification output");
                                    }
                                 }
                              }
                           }

                           linkedHashMap.put("verificationFilesRemoved", true);
                        } catch (Exception exception3) {
                           throw new IllegalStateException("Script verification cleanup failed", exception3);
                        }
                     }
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
