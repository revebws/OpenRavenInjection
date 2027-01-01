package io.github.raveninjection.agent;

import io.github.raveninjection.asm.Handle;
import io.github.raveninjection.asm.Type;
import io.github.raveninjection.asm.tree.AbstractInsnNode;
import io.github.raveninjection.asm.tree.AnnotationNode;
import io.github.raveninjection.asm.tree.ClassNode;
import io.github.raveninjection.asm.tree.FieldInsnNode;
import io.github.raveninjection.asm.tree.InvokeDynamicInsnNode;
import io.github.raveninjection.asm.tree.MethodInsnNode;
import io.github.raveninjection.asm.tree.MethodNode;
import io.github.raveninjection.asm.tree.VarInsnNode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class StreamHudTargets {
   private static final String OWNER = "net/minecraft/client/gui/GuiIngame";
   private static final String MIXIN = "io/github/raveninjection/client/stream/mixin/StreamHudMixin";
   private static final String[] HOOKS = new String[]{
      "ravenstream$damageClock", "ravenstream$healingClock", "ravenstream$expiryClock", "ravenstream$resetClock"
   };

   private StreamHudTargets() {
   }

   static void adapt(ClassNode classNode, ClassNode classNode2, RuntimeNamespace runtimeNamespace, List<String> list) {
      if (classNode.name.equals("io/github/raveninjection/client/stream/mixin/StreamHudMixin")) {
         String text = runtimeNamespace.memberSelector("Lnet/minecraft/client/Minecraft;getSystemTime()J");
         String text2 = runtimeNamespace.mapFieldName("net/minecraft/client/gui/GuiIngame", "lastSystemTime", "J");
         HashSet hashSet = new HashSet();
         int index = 0;

         for (MethodNode methodNode : classNode.methods) {
            if (site(methodNode.name) >= 0) {
               AnnotationNode annotationNode = redirect(methodNode);
               AnnotationNode annotationNode2 = point(annotationNode);
               if (!methodNode.desc.equals("()J") || annotationNode2 == null || !text.equals(LateTargets.value(annotationNode2, "target"))) {
                  return;
               }

               int index2 = 0;

               for (AbstractInsnNode abstractInsnNode : methodNode.instructions) {
                  if (abstractInsnNode instanceof VarInsnNode) {
                     return;
                  }

                  if (abstractInsnNode instanceof MethodInsnNode && member((MethodInsnNode)abstractInsnNode).equals(text)) {
                     index2++;
                  }
               }

               if (index2 != 1) {
                  return;
               }

               index++;
               Object object = LateTargets.value(annotationNode, "method");
               if (object instanceof List) {
                  for (Object object2 : (List)object) {
                     MethodNode methodNode2 = method(classNode2, String.valueOf(object2));
                     if (methodNode2 != null) {
                        hashSet.add(methodNode2);
                     }
                  }
               }
            }
         }

         if (index == HOOKS.length) {
            ArrayList arrayList = new ArrayList();

            for (MethodNode methodNode3 : classNode2.methods) {
               StreamHudTargets.Group group2 = group(classNode2, methodNode3, runtimeNamespace, text2);
               if (group2 != null) {
                  arrayList.add(group2);
               }
            }

            StreamHudTargets.Group group3 = unique(arrayList, hashSet);
            if (group3 == null && !hashSet.isEmpty()) {
               group3 = unique(arrayList, reachable(classNode2, hashSet));
            }

            if (group3 == null && arrayList.size() == 1) {
               group3 = (StreamHudTargets.Group)arrayList.get(0);
            }

            if (group3 != null) {
               for (MethodNode methodNode4 : classNode.methods) {
                  int index3 = site(methodNode4.name);
                  if (index3 >= 0) {
                     AnnotationNode annotationNode3 = redirect(methodNode4);
                     AnnotationNode annotationNode4 = point(annotationNode3);
                     if (annotationNode3 != null && annotationNode4 != null) {
                        String text3 = group3.method.name + group3.method.desc;
                        List list2 = Collections.singletonList(text3);
                        int index4 = group3.ordinals[index3];
                        MethodInsnNode methodInsnNode = group3.clocks.get(index3);
                        String text4 = member(methodInsnNode);
                        if (!list2.equals(LateTargets.value(annotationNode3, "method"))
                           || !Integer.valueOf(index4).equals(LateTargets.value(annotationNode4, "ordinal"))
                           || !text4.equals(text)) {
                           list.add(methodNode4.name + ": health clock -> " + text3 + " " + text4 + " ordinal " + index4);
                           LateTargets.set(annotationNode3, "method", list2);
                           LateTargets.set(annotationNode4, "ordinal", index4);
                           LateTargets.set(annotationNode4, "target", text4);
                           if (!text4.equals(text)) {
                              for (AbstractInsnNode abstractInsnNode2 : methodNode4.instructions.toArray()) {
                                 if (abstractInsnNode2 instanceof MethodInsnNode && member((MethodInsnNode)abstractInsnNode2).equals(text)) {
                                    MethodInsnNode methodInsnNode2 = (MethodInsnNode)abstractInsnNode2;
                                    ArrayList<Type> arrayList2 = new ArrayList<>();
                                    if (methodInsnNode.getOpcode() != 184) {
                                       arrayList2.add(Type.getObjectType(methodInsnNode.owner));
                                    }

                                    Collections.addAll(arrayList2, Type.getArgumentTypes(methodInsnNode.desc));
                                    methodNode4.desc = Type.getMethodDescriptor(Type.LONG_TYPE, (Type[])arrayList2.toArray(new Type[0]));
                                    int index5 = (methodNode4.access & 8) != 0 ? 0 : 1;

                                    for (Type type : arrayList2) {
                                       methodNode4.instructions.insertBefore(methodInsnNode2, new VarInsnNode(type.getOpcode(21), index5));
                                       index5 += type.getSize();
                                    }

                                    methodNode4.maxLocals = Math.max(methodNode4.maxLocals, index5);
                                    methodNode4.localVariables = null;
                                    methodInsnNode2.setOpcode(methodInsnNode.getOpcode());
                                    methodInsnNode2.owner = methodInsnNode.owner;
                                    methodInsnNode2.name = methodInsnNode.name;
                                    methodInsnNode2.desc = methodInsnNode.desc;
                                    methodInsnNode2.itf = methodInsnNode.itf;
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static StreamHudTargets.Group group(ClassNode classNode, MethodNode methodNode, RuntimeNamespace runtimeNamespace, String text) {
      if ((methodNode.access & 8) == 0 && !methodNode.name.startsWith("<")) {
         boolean flag = false;
         boolean flag2 = false;
         boolean flag3 = false;
         String text2 = runtimeNamespace.mapFieldName("net/minecraft/client/gui/GuiIngame", "playerHealth", "I");
         String text3 = runtimeNamespace.mapFieldName("net/minecraft/client/gui/GuiIngame", "lastPlayerHealth", "I");
         String text4 = runtimeNamespace.mapFieldName("net/minecraft/client/gui/GuiIngame", "healthUpdateCounter", "J");
         ArrayList arrayList = new ArrayList();
         ArrayList arrayList2 = new ArrayList();
         ArrayList arrayList3 = new ArrayList();
         HashMap hashMap = new HashMap();

         for (AbstractInsnNode abstractInsnNode : methodNode.instructions) {
            if (abstractInsnNode instanceof FieldInsnNode && ((FieldInsnNode)abstractInsnNode).owner.equals(classNode.name)) {
               flag |= ((FieldInsnNode)abstractInsnNode).name.equals(text2) && ((FieldInsnNode)abstractInsnNode).desc.equals("I");
               flag2 |= ((FieldInsnNode)abstractInsnNode).name.equals(text3) && ((FieldInsnNode)abstractInsnNode).desc.equals("I");
               flag3 |= ((FieldInsnNode)abstractInsnNode).name.equals(text4) && ((FieldInsnNode)abstractInsnNode).desc.equals("J");
            }

            if (abstractInsnNode instanceof MethodInsnNode
               && Type.getReturnType(((MethodInsnNode)abstractInsnNode).desc).equals(Type.LONG_TYPE)
               && (((MethodInsnNode)abstractInsnNode).getOpcode() != 183 || ((MethodInsnNode)abstractInsnNode).owner.equals(classNode.name))) {
               String text5 = member(((MethodInsnNode)abstractInsnNode));
               Integer integer = (Integer)hashMap.get(text5);
               int index = integer == null ? 0 : integer;
               hashMap.put(text5, index + 1);
               AbstractInsnNode abstractInsnNode2 = next(((MethodInsnNode)abstractInsnNode));
               byte byteValue = 0;
               if (healthTime(abstractInsnNode2, classNode.name, text, 181)) {
                  byteValue = 1;
               } else if (abstractInsnNode2 instanceof VarInsnNode && abstractInsnNode2.getOpcode() == 25 && ((VarInsnNode)abstractInsnNode2).var == 0) {
                  AbstractInsnNode abstractInsnNode3 = next(abstractInsnNode2);
                  AbstractInsnNode abstractInsnNode4 = abstractInsnNode3 == null ? null : next(abstractInsnNode3);
                  if (healthTime(abstractInsnNode3, classNode.name, text, 180) && abstractInsnNode4 != null && abstractInsnNode4.getOpcode() == 101) {
                     byteValue = 2;
                  }
               }

               if (byteValue != 0) {
                  arrayList.add(index);
                  arrayList2.add(Integer.valueOf(byteValue));
                  arrayList3.add(((MethodInsnNode)abstractInsnNode));
               }
            }
         }

         return flag && flag2 && flag3 && arrayList2.equals(Arrays.asList(1, 1, 2, 1))
            ? new StreamHudTargets.Group(
               methodNode, new int[]{(Integer)arrayList.get(0), (Integer)arrayList.get(1), (Integer)arrayList.get(2), (Integer)arrayList.get(3)}, arrayList3
            )
            : null;
      } else {
         return null;
      }
   }

   private static String member(MethodInsnNode methodInsnNode) {
      return "L" + methodInsnNode.owner + ";" + methodInsnNode.name + methodInsnNode.desc;
   }

   private static boolean healthTime(AbstractInsnNode abstractInsnNode, String text, String text2, int index) {
      if (abstractInsnNode instanceof FieldInsnNode && abstractInsnNode.getOpcode() == index) {
         FieldInsnNode fieldInsnNode = (FieldInsnNode)abstractInsnNode;
         return fieldInsnNode.owner.equals(text) && fieldInsnNode.name.equals(text2) && fieldInsnNode.desc.equals("J");
      } else {
         return false;
      }
   }

   private static AbstractInsnNode next(AbstractInsnNode abstractInsnNode) {
      AbstractInsnNode next2 = abstractInsnNode.getNext();

      while (next2 != null && next2.getOpcode() < 0) {
         next2 = next2.getNext();
      }

      return next2;
   }

   private static StreamHudTargets.Group unique(List<StreamHudTargets.Group> list, Set<MethodNode> set) {
      StreamHudTargets.Group group = null;

      for (StreamHudTargets.Group group2 : list) {
         if (set.contains(group2.method)) {
            if (group != null) {
               return null;
            }

            group = group2;
         }
      }

      return group;
   }

   private static Set<MethodNode> reachable(ClassNode classNode, Set<MethodNode> set) {
      HashSet hashSet = new HashSet();
      ArrayDeque arrayDeque = new ArrayDeque(set);

      while (!arrayDeque.isEmpty()) {
         MethodNode methodNode = (MethodNode)arrayDeque.removeFirst();
         if (hashSet.add(methodNode)) {
            for (AbstractInsnNode abstractInsnNode : methodNode.instructions) {
               if (abstractInsnNode instanceof MethodInsnNode) {
                  if (((MethodInsnNode)abstractInsnNode).owner.equals(classNode.name)) {
                     add(arrayDeque, method(classNode, ((MethodInsnNode)abstractInsnNode).name + ((MethodInsnNode)abstractInsnNode).desc));
                  }
               } else if (abstractInsnNode instanceof InvokeDynamicInsnNode) {
                  for (Object object : ((InvokeDynamicInsnNode)abstractInsnNode).bsmArgs) {
                     if (object instanceof Handle && ((Handle)object).getOwner().equals(classNode.name)) {
                        add(arrayDeque, method(classNode, ((Handle)object).getName() + ((Handle)object).getDesc()));
                     }
                  }
               }
            }
         }
      }

      return hashSet;
   }

   private static void add(ArrayDeque<MethodNode> arrayDeque, MethodNode methodNode) {
      if (methodNode != null) {
         arrayDeque.addLast(methodNode);
      }
   }

   private static MethodNode method(ClassNode classNode, String text) {
      for (MethodNode methodNode : classNode.methods) {
         if (text.equals(methodNode.name) || text.equals(methodNode.name + methodNode.desc)) {
            return methodNode;
         }
      }

      return null;
   }

   private static int site(String text) {
      for (int i = 0; i < HOOKS.length; i++) {
         if (HOOKS[i].equals(text)) {
            return i;
         }
      }

      return -1;
   }

   private static AnnotationNode redirect(MethodNode methodNode) {
      if (methodNode.visibleAnnotations != null) {
         for (AnnotationNode annotationNode : methodNode.visibleAnnotations) {
            if (annotationNode.desc.endsWith("/Redirect;")) {
               return annotationNode;
            }
         }
      }

      if (methodNode.invisibleAnnotations != null) {
         for (AnnotationNode annotationNode2 : methodNode.invisibleAnnotations) {
            if (annotationNode2.desc.endsWith("/Redirect;")) {
               return annotationNode2;
            }
         }
      }

      return null;
   }

   private static AnnotationNode point(AnnotationNode annotationNode) {
      if (annotationNode == null) {
         return null;
      } else {
         Object object = LateTargets.value(annotationNode, "at");
         if (object instanceof AnnotationNode) {
            return (AnnotationNode)object;
         } else {
            return object instanceof List && ((List)object).size() == 1 && ((List)object).get(0) instanceof AnnotationNode
               ? (AnnotationNode)((List)object).get(0)
               : null;
         }
      }
   }

   private static final class Group {
      final MethodNode method;
      final int[] ordinals;
      final List<MethodInsnNode> clocks;

      Group(MethodNode methodNode, int[] indexs, List<MethodInsnNode> list) {
         this.method = methodNode;
         this.ordinals = indexs;
         this.clocks = list;
      }
   }
}
