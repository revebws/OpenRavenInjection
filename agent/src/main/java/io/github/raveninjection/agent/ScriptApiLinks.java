package io.github.raveninjection.agent;

import io.github.raveninjection.asm.Type;
import io.github.raveninjection.asm.tree.AbstractInsnNode;
import io.github.raveninjection.asm.tree.ClassNode;
import io.github.raveninjection.asm.tree.FieldInsnNode;
import io.github.raveninjection.asm.tree.MethodInsnNode;
import io.github.raveninjection.asm.tree.MethodNode;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

final class ScriptApiLinks {
   private ScriptApiLinks() {
   }

   static Map<String, Object> verify(ClassLoader classLoader) throws Exception {
      Class type = Class.forName("keystrokesmod.Raven", false, classLoader);
      Class type2 = Class.forName("io.github.raveninjection.client.platform.NativeRuntime", false, classLoader);
      Map map = (Map)type2.getMethod("injectedClassAliases").invoke(null);
      Method declaredMethod = classLoader.getClass().getDeclaredMethod("mappedBytes", String.class);
      declaredMethod.setAccessible(true);
      Field declaredField = classLoader.getClass().getDeclaredField("accessors");
      declaredField.setAccessible(true);
      Object object = declaredField.get(classLoader);
      Method declaredMethod2 = object.getClass().getDeclaredMethod("adapt", byte[].class);
      declaredMethod2.setAccessible(true);
      ArrayList arrayList = new ArrayList();
      HashSet hashSet = new HashSet();
      int index = 0;
      JarFile jarFile = new JarFile(Paths.get(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toFile());

      try {
         Enumeration enumeration = jarFile.entries();

         while (enumeration.hasMoreElements()) {
            String name2 = ((JarEntry)enumeration.nextElement()).getName();
            if (name2.endsWith(".class")
               && (
                  name2.startsWith("keystrokesmod/script/ScriptDefaults")
                     || name2.startsWith("keystrokesmod/script/model/")
                     || name2.startsWith("keystrokesmod/script/packet/")
               )) {
               String text = name2.substring(0, name2.length() - 6);
               index++;
               Class type3 = Class.forName(text.replace('/', '.'), false, classLoader);
               type3.getDeclaredMethods();
               type3.getDeclaredFields();
               type3.getDeclaredConstructors();
               byte[] byteValues = (byte[])declaredMethod.invoke(classLoader, text);
               byteValues = (byte[])declaredMethod2.invoke(object, byteValues);
               ClassNode classNode = WeavePlan.node(byteValues);

               for (MethodNode methodNode : classNode.methods) {
                  for (AbstractInsnNode abstractInsnNode : methodNode.instructions) {
                     String text2;
                     String text3;
                     String text4;
                     boolean flag;
                     if (abstractInsnNode instanceof MethodInsnNode) {
                        text2 = ((MethodInsnNode)abstractInsnNode).owner;
                        text3 = ((MethodInsnNode)abstractInsnNode).name;
                        text4 = ((MethodInsnNode)abstractInsnNode).desc;
                        flag = false;
                     } else {
                        if (!(abstractInsnNode instanceof FieldInsnNode)) {
                           continue;
                        }

                        text2 = ((FieldInsnNode)abstractInsnNode).owner;
                        text3 = ((FieldInsnNode)abstractInsnNode).name;
                        text4 = ((FieldInsnNode)abstractInsnNode).desc;
                        flag = true;
                     }

                     Object object2 = map.get(text2.replace('/', '.'));
                     if (text2.startsWith("net/minecraft/") || object2 instanceof String && ((String)object2).startsWith("net.minecraft.")) {
                        String text5 = text2 + ";" + text3 + text4;
                        if (hashSet.add(text5)) {
                           Class type4 = Class.forName(text2.replace('/', '.'), false, classLoader);
                           if (flag ? !hasField(type4, text3, text4) : !hasMethod(type4, text3, text4, new HashSet<>())) {
                              arrayList.add(text + "." + methodNode.name + " -> " + text5);
                           }
                        }
                     }
                  }
               }
            }
         }
      } catch (Throwable exception) {
         try {
            jarFile.close();
         } catch (Throwable exception2) {
            exception.addSuppressed(exception2);
         }

         throw exception;
      }

      jarFile.close();
      if (!arrayList.isEmpty()) {
         throw new IllegalStateException("Script API has unresolved Minecraft members: " + arrayList);
      }

      LinkedHashMap linkedHashMap = new LinkedHashMap();
      linkedHashMap.put("scriptApiClassesLinked", index);
      linkedHashMap.put("scriptApiMinecraftMembersLinked", hashSet.size());
      linkedHashMap.put("scriptApiUnresolvedMembers", arrayList);
      return linkedHashMap;
   }

   private static boolean hasField(Class<?> type, String text, String text2) {
      if (type == null) {
         return false;
      }

      for (Field field : type.getDeclaredFields()) {
         if (field.getName().equals(text) && Type.getDescriptor(field.getType()).equals(text2)) {
            return true;
         }
      }

      for (Class type2 : type.getInterfaces()) {
         if (hasField(type2, text, text2)) {
            return true;
         }
      }

      return hasField(type.getSuperclass(), text, text2);
   }

   private static boolean hasMethod(Class<?> type, String text, String text2, Set<Class<?>> set) {
      if (type != null && set.add(type)) {
         if (text.equals("<init>")) {
            for (Constructor constructor : type.getDeclaredConstructors()) {
               if (Type.getConstructorDescriptor(constructor).equals(text2)) {
                  return true;
               }
            }

            return false;
         } else {
            for (Method method : type.getDeclaredMethods()) {
               if (method.getName().equals(text) && Type.getMethodDescriptor(method).equals(text2)) {
                  return true;
               }
            }

            for (Class type2 : type.getInterfaces()) {
               if (hasMethod(type2, text, text2, set)) {
                  return true;
               }
            }

            return hasMethod(type.getSuperclass(), text, text2, set) || type.isInterface() && hasMethod(Object.class, text, text2, set);
         }
      } else {
         return false;
      }
   }
}
