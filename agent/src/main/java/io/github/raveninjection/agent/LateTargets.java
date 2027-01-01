package io.github.raveninjection.agent;

import io.github.raveninjection.asm.ClassReader;
import io.github.raveninjection.asm.ClassWriter;
import io.github.raveninjection.asm.Handle;
import io.github.raveninjection.asm.Type;
import io.github.raveninjection.asm.tree.AbstractInsnNode;
import io.github.raveninjection.asm.tree.AnnotationNode;
import io.github.raveninjection.asm.tree.ClassNode;
import io.github.raveninjection.asm.tree.FieldInsnNode;
import io.github.raveninjection.asm.tree.FrameNode;
import io.github.raveninjection.asm.tree.IincInsnNode;
import io.github.raveninjection.asm.tree.InsnList;
import io.github.raveninjection.asm.tree.InvokeDynamicInsnNode;
import io.github.raveninjection.asm.tree.LabelNode;
import io.github.raveninjection.asm.tree.LdcInsnNode;
import io.github.raveninjection.asm.tree.LineNumberNode;
import io.github.raveninjection.asm.tree.LocalVariableAnnotationNode;
import io.github.raveninjection.asm.tree.LocalVariableNode;
import io.github.raveninjection.asm.tree.MethodInsnNode;
import io.github.raveninjection.asm.tree.MethodNode;
import io.github.raveninjection.asm.tree.TypeInsnNode;
import io.github.raveninjection.asm.tree.VarInsnNode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

final class LateTargets {
   private static final int FIELD_VALUE_READ = -2;

   private LateTargets() {
   }

   static byte[] adapt(byte[] bytes, ClassNode classNode, List<String> list, RuntimeNamespace runtimeNamespace) {
      ClassNode classNode2 = new ClassNode();
      new ClassReader(bytes).accept(classNode2, 8);
      StreamHudTargets.adapt(classNode2, classNode, runtimeNamespace, list);

      for (MethodNode methodNode : classNode2.methods) {
         ArrayList<AnnotationNode> arrayList = new ArrayList<>();
         if (methodNode.visibleAnnotations != null) {
            arrayList.addAll(methodNode.visibleAnnotations);
         }

         if (methodNode.invisibleAnnotations != null) {
            arrayList.addAll(methodNode.invisibleAnnotations);
         }

         for (AnnotationNode annotationNode : arrayList) {
            if (classNode2.name.equals("io/github/raveninjection/client/mixin/ArgentumEffectsMixin")) {
               HandlerArguments.adapt(methodNode, annotationNode, classNode, list);
            }

            Object object = value(annotationNode, "method");
            Object object2 = value(annotationNode, "at");
            if (object2 instanceof AnnotationNode) {
               object2 = Collections.singletonList(object2);
            }

            if (object instanceof List && object2 instanceof List && ((List)object2).size() == 1) {
               AnnotationNode annotationNode2 = (AnnotationNode)((List)object2).get(0);
               String text = String.valueOf(value(annotationNode2, "value"));
               String text2 = String.valueOf(value(annotationNode2, "target"));
               int index = value(annotationNode2, "opcode") instanceof Number ? ((Number)value(annotationNode2, "opcode")).intValue() : -1;
               if (index < 0 && text.equals("FIELD") && annotationNode.desc.endsWith("/ModifyExpressionValue;")) {
                  index = -2;
               }

               if (text.equals("INVOKE") || text.equals("FIELD") || text.equals("STORE") || text.equals("LOAD")) {
                  ArrayList arrayList2 = new ArrayList();

                  for (Object object3 : (List)object) {
                     MethodNode methodNode2 = method(classNode, String.valueOf(object3));
                     if (methodNode2 == null || matches(methodNode2, text, text2, index)) {
                        interactionPoint(methodNode, annotationNode2, methodNode2, text2, runtimeNamespace, list);
                        arrayList2.add(object3);
                     } else if (!text.equals("STORE") && !text.equals("LOAD")) {
                        MethodInsnNode methodInsnNode = text.equals("FIELD") ? redirectedField(classNode, methodNode2, text2, runtimeNamespace) : null;
                        if (methodInsnNode != null && (annotationNode.desc.endsWith("/ModifyExpressionValue;") || annotationNode.desc.endsWith("/WrapOperation;") && hasNoContextTail(methodNode))
                           )
                         {
                           if (annotationNode.desc.endsWith("/WrapOperation;") && methodInsnNode.getOpcode() != 184) {
                              prependOperationReceiver(methodNode, methodInsnNode.owner);
                           }

                           text2 = "L" + methodInsnNode.owner + ";" + methodInsnNode.name + methodInsnNode.desc;
                           text = "INVOKE";
                           set(annotationNode2, "value", text);
                           set(annotationNode2, "target", text2);
                           set(annotationNode2, "opcode", -1);
                           arrayList2.add(object3);
                           list.add(methodNode.name + ": preserve redirected field operation " + text2);
                        } else {
                           LateTargets.Selection selection = text.equals("FIELD")
                                 && annotationNode.desc.endsWith("/ModifyExpressionValue;")
                                 && detachable(annotationNode, methodNode, text2)
                              ? operationWrapper(classNode, methodNode2, text, text2, runtimeNamespace, index)
                              : null;
                           if (selection != null) {
                              if ((selection.method.access & 8) != 0 && (methodNode.access & 8) == 0) {
                                 makeStatic(methodNode, classNode2);
                              }

                              set(annotationNode2, "value", "INVOKE");
                              set(annotationNode2, "target", selection.member);
                              set(annotationNode2, "opcode", -1);
                              arrayList2.add(selection.method.name + selection.method.desc);
                              list.add(methodNode.name + ": preserve wrapped field value " + selection.member);
                           } else {
                              String text3 = text.equals("INVOKE") && annotationNode.desc.endsWith("/Inject;") ? redirected(methodNode2, text2) : null;
                              if (text3 == null) {
                                 text3 = equivalent(methodNode2, text, text2, runtimeNamespace, index);
                              }

                              if (text3 != null) {
                                 list.add(methodNode.name + ": " + text2 + " -> " + text3);
                                 set(annotationNode2, "target", text3);
                                 if (text.equals("FIELD") && text3.indexOf(40) >= 0) {
                                    text = "INVOKE";
                                    set(annotationNode2, "value", text);
                                 }

                                 if (annotationNode.desc.endsWith("/Redirect;")) {
                                    redirectReceiver(methodNode, text2, text3, runtimeNamespace, list);
                                 }

                                 text2 = text3;
                                 arrayList2.add(object3);
                              } else {
                                 MethodNode methodNode3 = null;
                                 String text4 = text2;
                                 if (text2.equals("Lorg/lwjgl/input/Keyboard;next()Z") || text2.equals("Lorg/lwjgl/input/Mouse;next()Z")) {
                                    String text5 = "net/minecraft/client/settings/KeyBinding";
                                    String text6 = "L"
                                       + runtimeNamespace.map(text5)
                                       + ";"
                                       + runtimeNamespace.mapMethodName(text5, "setKeyBindState", "(IZ)V")
                                       + "(IZ)V";

                                    for (MethodNode methodNode4 : classNode.methods) {
                                       if (matches(methodNode4, "INVOKE", "Lorg/lwjgl/input/Keyboard;next()Z")
                                          && matches(methodNode4, "INVOKE", "Lorg/lwjgl/input/Mouse;next()Z")
                                          && matches(methodNode4, "INVOKE", text6)) {
                                          if (methodNode3 != null) {
                                             methodNode3 = null;
                                             break;
                                          }

                                          methodNode3 = methodNode4;
                                       }
                                    }
                                 }

                                 for (MethodNode methodNode5 : classNode.methods) {
                                    if (methodNode5.name.startsWith(methodNode2.name + "$mixinextras$wrapped$") && methodNode5.desc.equals(methodNode2.desc)) {
                                       String text7 = matches(methodNode5, text, text2, index) ? text2 : equivalent(methodNode5, text, text2, runtimeNamespace, index);
                                       if (text7 != null) {
                                          if (methodNode3 != null) {
                                             methodNode3 = null;
                                             break;
                                          }

                                          methodNode3 = methodNode5;
                                          text4 = text7;
                                       }
                                    }
                                 }

                                 if (methodNode3 == null && annotationNode.desc.endsWith("/WrapOperation;") && hasNoContextTail(methodNode)) {
                                    List<LateTargets.Selection> list2 = reachableOperations(classNode, methodNode2, text, text2, runtimeNamespace, index);
                                    if (list2.size() > 1) {
                                       boolean flag = true;
                                       boolean flag2 = (((LateTargets.Selection)list2.get(0)).method.access & 8) != 0;

                                       for (LateTargets.Selection selection2 : (Iterable<LateTargets.Selection>) list2) {
                                          if (!selection2.member.equals(((LateTargets.Selection)list2.get(0)).member) || (selection2.method.access & 8) != 0 != flag2) {
                                             flag = false;
                                          }
                                       }

                                       if (flag) {
                                          if (flag2 && (methodNode.access & 8) == 0) {
                                             makeStatic(methodNode, classNode2);
                                          }

                                          set(annotationNode2, "target", ((LateTargets.Selection)list2.get(0)).member);

                                          for (LateTargets.Selection selection3 : list2) {
                                             arrayList2.add(selection3.method.name + selection3.method.desc);
                                          }

                                          list.add(methodNode.name + ": preserve wrapped operation across " + list2.size() + " reachable bridges");
                                          continue;
                                       }
                                    }

                                    for (MethodNode methodNode6 : classNode.methods) {
                                       if (matches(methodNode6, text, text2, index)) {
                                          if (methodNode3 != null) {
                                             methodNode3 = null;
                                             break;
                                          }

                                          methodNode3 = methodNode6;
                                       }
                                    }
                                 }

                                 if (methodNode3 == null && text.equals("INVOKE") && annotationNode.desc.endsWith("/Inject;")) {
                                    LateTargets.Selection selection4 = operationWrapper(classNode, methodNode2, text2, runtimeNamespace);
                                    if (selection4 != null) {
                                       methodNode3 = selection4.method;
                                       text4 = selection4.member;
                                    }
                                 }

                                 if (methodNode3 == null && (detachable(annotationNode, methodNode, text2) || receiverOnlyCallback(annotationNode, methodNode))) {
                                    LateTargets.Selection selection5 = reachable(classNode, methodNode2, text, text2, runtimeNamespace, index);
                                    if (selection5 != null) {
                                       methodNode3 = selection5.method;
                                       text4 = selection5.member;
                                    }
                                 }

                                 if (methodNode3 == null) {
                                    arrayList2.add(object3);
                                 } else {
                                    if ((methodNode3.access & 8) != 0 && (methodNode.access & 8) == 0) {
                                       makeStatic(methodNode, classNode2);
                                    }

                                    adaptCallback(annotationNode, methodNode, methodNode3, list);
                                    if (!text4.equals(text2)) {
                                       set(annotationNode2, "target", text4);
                                       if (text.equals("FIELD") && text4.indexOf(40) >= 0) {
                                          text = "INVOKE";
                                          set(annotationNode2, "value", text);
                                       }

                                       text2 = text4;
                                    }

                                    interactionPoint(methodNode, annotationNode2, methodNode3, text2, runtimeNamespace, list);
                                    arrayList2.add(methodNode3.name + methodNode3.desc);
                                    list.add(methodNode.name + ": " + object3 + " -> " + methodNode3.name + methodNode3.desc);
                                 }
                              }
                           }
                        }
                     } else {
                        MethodNode methodNode7 = null;
                        ArrayList<MethodNode> arrayList3 = new ArrayList<>();

                        for (MethodNode methodNode8 : classNode.methods) {
                           if (methodNode8.name.startsWith(methodNode2.name + "$mixinextras$wrapped$") && methodNode8.desc.equals(methodNode2.desc)) {
                              arrayList3.add(methodNode8);
                           }
                        }

                        if (arrayList3.size() == 1) {
                           methodNode7 = (MethodNode)arrayList3.get(0);
                        } else if (text.equals("STORE")) {
                           for (MethodNode methodNode9 : arrayList3) {
                              if (stores(methodNode9, Type.getReturnType(methodNode.desc))) {
                                 if (methodNode7 != null) {
                                    methodNode7 = null;
                                    break;
                                 }

                                 methodNode7 = methodNode9;
                              }
                           }
                        }

                        MethodNode methodNode10 = methodNode7 == null ? methodNode2 : methodNode7;
                        boolean flag3 = false;
                        if (methodNode10.localVariables != null) {
                           for (LocalVariableNode localVariableNode : methodNode10.localVariables) {
                              if (localVariableNode.desc.equals("Z")) {
                                 flag3 = true;
                              }
                           }
                        }

                        if (!flag3 && annotationNode.desc.endsWith("/ModifyVariable;") && methodNode.desc.equals("(Z)Z") && stores(methodNode10, Type.INT_TYPE)) {
                           methodNode.desc = "(I)I";
                           list.add(methodNode.name + ": inferred boolean local uses the JVM integer type");
                        }

                        if (annotationNode.desc.endsWith("/ModifyVariable;") && methodNode.name.equals("nameHider$hideRenderedName")) {
                           boolean flag4 = false;

                           for (AbstractInsnNode abstractInsnNode : methodNode10.instructions) {
                              if (abstractInsnNode instanceof MethodInsnNode && ((MethodInsnNode)abstractInsnNode).name.equals("getCachedFormattedName")) {
                                 flag4 = true;
                              }
                           }

                           MethodInsnNode methodInsnNode2 = flag4 ? storedString(methodNode10) : null;
                           if (methodInsnNode2 != null) {
                              annotationNode.desc = "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;";
                              annotationNode2 = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/At;");
                              annotationNode2.values = new ArrayList<>(Arrays.asList("value", "INVOKE", "target", "L" + methodInsnNode2.owner + ";" + methodInsnNode2.name + methodInsnNode2.desc));
                              annotationNode.values = new ArrayList<>(Arrays.asList("method", object, "at", annotationNode2, "require", 1));
                              list.add(methodNode.name + ": transform the stored display-name expression");
                           }
                        }

                        if (methodNode7 != null) {
                           arrayList2.add(methodNode7.name + methodNode7.desc);
                           list.add(methodNode.name + ": " + object3 + " -> " + methodNode7.name + methodNode7.desc);
                        } else {
                           arrayList2.add(object3);
                        }
                     }
                  }

                  set(annotationNode, "method", arrayList2);
               }
            }
         }
      }

      ClassWriter classWriter = new ClassWriter(0);
      classNode2.accept(classWriter);
      return classWriter.toByteArray();
   }

   private static void interactionPoint(
      MethodNode methodNode, AnnotationNode annotationNode, MethodNode methodNode2, String text, RuntimeNamespace runtimeNamespace, List<String> list
   ) {
      if (methodNode2 != null
         && methodNode.name.equals("injectBeforeChatVisibility")
         && text.equals(runtimeNamespace.memberSelector("Lnet/minecraft/client/entity/EntityPlayerSP;isUsingItem()Z"))) {
         String text2 = runtimeNamespace.memberSelector("Lnet/minecraft/client/settings/GameSettings;keyBindAttack:Lnet/minecraft/client/settings/KeyBinding;");
         String text3 = runtimeNamespace.memberSelector("Lnet/minecraft/client/settings/KeyBinding;isPressed()Z");
         int index = -1;

         for (AbstractInsnNode abstractInsnNode : methodNode2.instructions) {
            if (abstractInsnNode instanceof MethodInsnNode) {
               String text4 = "L" + ((MethodInsnNode)abstractInsnNode).owner + ";" + ((MethodInsnNode)abstractInsnNode).name + ((MethodInsnNode)abstractInsnNode).desc;
               if (text4.equals(text)) {
                  index++;
               }

               if (index >= 0 && text4.equals(text3)) {
                  AbstractInsnNode previous = ((MethodInsnNode)abstractInsnNode).getPrevious();

                  while (previous != null && previous.getOpcode() < 0) {
                     previous = previous.getPrevious();
                  }

                  if (previous instanceof FieldInsnNode && text2.equals("L" + ((FieldInsnNode)previous).owner + ";" + ((FieldInsnNode)previous).name + ":" + ((FieldInsnNode)previous).desc)) {
                     Object object = value(annotationNode, "ordinal");
                     if (!(object instanceof Number) || ((Number)object).intValue() != index) {
                        set(annotationNode, "ordinal", index);
                        list.add(methodNode.name + ": item-state check " + index + " before attack-key consumption");
                     }

                     return;
                  }
               }
            }
         }
      }
   }

   private static void redirectReceiver(MethodNode methodNode, String text, String text2, RuntimeNamespace runtimeNamespace, List<String> list) {
      int index2 = text.indexOf(59);
      int index3 = text2.indexOf(59);
      if (index2 > 0 && index3 > 0 && text.indexOf(40) >= 0 && text2.indexOf(40) >= 0) {
         String text3 = text.substring(1, index2);
         String text4 = text2.substring(1, index3);
         Type[] argumentTypes = Type.getArgumentTypes(methodNode.desc);
         if (!text3.equals(text4)
            && argumentTypes.length != 0
            && argumentTypes[0].getInternalName().equals(text3)
            && argumentTypes[0].getSort() == 10
            && runtimeNamespace.assignable(text4, text3)) {
            argumentTypes[0] = Type.getObjectType(text4);
            methodNode.desc = Type.getMethodDescriptor(Type.getReturnType(methodNode.desc), argumentTypes);
            methodNode.signature = null;
            int index4 = (methodNode.access & 8) == 0 ? 1 : 0;
            if (methodNode.localVariables != null) {
               for (LocalVariableNode localVariableNode : methodNode.localVariables) {
                  if (localVariableNode.index == index4 && localVariableNode.desc.equals("L" + text3 + ";")) {
                     localVariableNode.desc = "L" + text4 + ";";
                     localVariableNode.signature = null;
                  }
               }
            }

            list.add(methodNode.name + ": redirect receiver " + text3 + " -> " + text4);
         }
      }
   }

   private static MethodInsnNode redirectedField(ClassNode classNode, MethodNode methodNode, String text, RuntimeNamespace runtimeNamespace) {
      int index = text.indexOf(59);
      int index2 = text.indexOf(58);
      if (index >= 0 && index2 >= index) {
         String text2 = text.substring(0, index + 1);
         String text3 = text.substring(index2 + 1);
         String text4 = "(" + text2 + ")" + text3;
         String text5 = "(" + text2 + text3 + ")V";
         MethodInsnNode methodInsnNode = null;

         for (AbstractInsnNode abstractInsnNode : methodNode.instructions) {
            if (abstractInsnNode instanceof MethodInsnNode
               && ((MethodInsnNode)abstractInsnNode).owner.equals(classNode.name)
               && ((MethodInsnNode)abstractInsnNode).name.startsWith("redirect$")
               && (((MethodInsnNode)abstractInsnNode).desc.equals(text4) || ((MethodInsnNode)abstractInsnNode).desc.equals(text5))) {
               MethodNode methodNode2 = method(classNode, ((MethodInsnNode)abstractInsnNode).name + ((MethodInsnNode)abstractInsnNode).desc);
               if (methodNode2 != null) {
                  int index3 = ((MethodInsnNode)abstractInsnNode).desc.equals(text5) ? 181 : 180;
                  boolean flag = matches(methodNode2, "FIELD", text, index3) || equivalent(methodNode2, "FIELD", text, runtimeNamespace, index3) != null;
                  if (!flag && ((MethodInsnNode)abstractInsnNode).desc.equals(text4) && text.equals(runtimeNamespace.memberSelector("Lnet/minecraft/client/Minecraft;inGameHasFocus:Z"))) {
                     for (AbstractInsnNode abstractInsnNode2 : methodNode2.instructions) {
                        if (abstractInsnNode2 instanceof MethodInsnNode
                           && ((MethodInsnNode)abstractInsnNode2).owner.equals("com/github/chromaticforge/freelook/hook/FreelookHook")
                           && ((MethodInsnNode)abstractInsnNode2).name.equals("overrideMouse")
                           && ((MethodInsnNode)abstractInsnNode2).desc.equals("()Z")) {
                           flag = true;
                        }
                     }
                  }

                  if (flag) {
                     if (methodInsnNode != null && (!methodInsnNode.name.equals(((MethodInsnNode)abstractInsnNode).name) || !methodInsnNode.desc.equals(((MethodInsnNode)abstractInsnNode).desc))) {
                        return null;
                     }

                     methodInsnNode = ((MethodInsnNode)abstractInsnNode);
                  }
               }
            }
         }

         return methodInsnNode;
      } else {
         return null;
      }
   }

   private static void prependOperationReceiver(MethodNode methodNode, String text) {
      int index2 = (methodNode.access & 8) == 0 ? 1 : 0;

      for (AbstractInsnNode abstractInsnNode : methodNode.instructions) {
         if (abstractInsnNode instanceof VarInsnNode) {
            if (((VarInsnNode)abstractInsnNode).var >= index2) {
               ((VarInsnNode)abstractInsnNode).var++;
            }
         } else if (abstractInsnNode instanceof IincInsnNode) {
            if (((IincInsnNode)abstractInsnNode).var >= index2) {
               ((IincInsnNode)abstractInsnNode).var++;
            }
         } else if (abstractInsnNode instanceof FrameNode && ((FrameNode)abstractInsnNode).local != null) {
            ((FrameNode)abstractInsnNode).local.add(index2, text);
         }
      }

      Type[] argumentTypes = Type.getArgumentTypes(methodNode.desc);
      Type[] types = new Type[argumentTypes.length + 1];
      types[0] = Type.getObjectType(text);
      System.arraycopy(argumentTypes, 0, types, 1, argumentTypes.length);
      methodNode.desc = Type.getMethodDescriptor(Type.getReturnType(methodNode.desc), types);
      int index3 = index2 + 1;

      for (int i = 0; i < argumentTypes.length - 1; i++) {
         index3 += argumentTypes[i].getSize();
      }

      InsnList insnList = new InsnList();
      insnList.add(new VarInsnNode(25, index3));
      insnList.add(new VarInsnNode(25, index2));
      insnList.add(
         new MethodInsnNode(
            184,
            "io/github/raveninjection/client/runtime/OperationArguments",
            "withReceiver",
            "(Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;Ljava/lang/Object;)Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;",
            false
         )
      );
      insnList.add(new VarInsnNode(58, index3));
      methodNode.instructions.insert(insnList);
      methodNode.maxLocals++;
      methodNode.maxStack = Math.max(2, methodNode.maxStack);
      methodNode.signature = null;
      methodNode.parameters = null;
      methodNode.visibleParameterAnnotations = methodNode.invisibleParameterAnnotations = null;
      if (methodNode.localVariables != null) {
         for (LocalVariableNode localVariableNode : methodNode.localVariables) {
            if (localVariableNode.index >= index2) {
               localVariableNode.index++;
            }
         }
      }

      if (methodNode.visibleLocalVariableAnnotations != null) {
         for (LocalVariableAnnotationNode localVariableAnnotationNode : methodNode.visibleLocalVariableAnnotations) {
            for (int j = 0; j < localVariableAnnotationNode.index.size(); j++) {
               if (localVariableAnnotationNode.index.get(j) >= index2) {
                  localVariableAnnotationNode.index.set(j, localVariableAnnotationNode.index.get(j) + 1);
               }
            }
         }
      }

      if (methodNode.invisibleLocalVariableAnnotations != null) {
         for (LocalVariableAnnotationNode localVariableAnnotationNode2 : methodNode.invisibleLocalVariableAnnotations) {
            for (int k = 0; k < localVariableAnnotationNode2.index.size(); k++) {
               if (localVariableAnnotationNode2.index.get(k) >= index2) {
                  localVariableAnnotationNode2.index.set(k, localVariableAnnotationNode2.index.get(k) + 1);
               }
            }
         }
      }
   }

   private static void adaptCallback(AnnotationNode annotationNode, MethodNode methodNode, MethodNode methodNode2, List<String> list) {
      if (annotationNode.desc.endsWith("/Inject;") && !Type.getReturnType(methodNode2.desc).equals(Type.VOID_TYPE)) {
         Type[] argumentTypes = Type.getArgumentTypes(methodNode.desc);
         if (argumentTypes.length != 0) {
            String text = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";
            if (argumentTypes[argumentTypes.length - 1].getDescriptor().equals(text)) {
               String text2 = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;";
               int index2 = (methodNode.access & 8) == 0 ? 1 : 0;

               for (int i = 0; i < argumentTypes.length - 1; i++) {
                  index2 += argumentTypes[i].getSize();
               }

               argumentTypes[argumentTypes.length - 1] = Type.getType(text2);
               methodNode.desc = Type.getMethodDescriptor(Type.getReturnType(methodNode.desc), argumentTypes);
               methodNode.signature = null;
               if (methodNode.localVariables != null) {
                  for (LocalVariableNode localVariableNode : methodNode.localVariables) {
                     if (localVariableNode.index == index2 && localVariableNode.desc.equals(text)) {
                        localVariableNode.desc = text2;
                        localVariableNode.signature = null;
                     }
                  }
               }

               list.add(methodNode.name + ": use CallbackInfoReturnable for " + methodNode2.name + methodNode2.desc);
            }
         }
      }
   }

   private static boolean stores(MethodNode methodNode, Type type) {
      for (AbstractInsnNode abstractInsnNode : methodNode.instructions) {
         if (abstractInsnNode instanceof VarInsnNode && abstractInsnNode.getOpcode() == type.getOpcode(54)) {
            if (type.getSort() != 10 && type.getSort() != 9) {
               return true;
            }

            AbstractInsnNode previous = abstractInsnNode.getPrevious();

            while (previous instanceof LabelNode || previous instanceof LineNumberNode || previous instanceof FrameNode) {
               previous = previous.getPrevious();
            }

            if (previous instanceof MethodInsnNode && Type.getReturnType(((MethodInsnNode)previous).desc).equals(type)) {
               return true;
            }

            if (previous instanceof LdcInsnNode && ((LdcInsnNode)previous).cst instanceof String && type.getInternalName().equals("java/lang/String")) {
               return true;
            }

            if (previous instanceof TypeInsnNode && previous.getOpcode() == 192 && ((TypeInsnNode)previous).desc.equals(type.getInternalName())) {
               return true;
            }
         }
      }

      return false;
   }

   private static MethodInsnNode storedString(MethodNode methodNode) {
      for (AbstractInsnNode abstractInsnNode : methodNode.instructions) {
         if (abstractInsnNode.getOpcode() == 58) {
            AbstractInsnNode previous = abstractInsnNode.getPrevious();

            while (previous instanceof LabelNode || previous instanceof LineNumberNode || previous instanceof FrameNode) {
               previous = previous.getPrevious();
            }

            if (previous instanceof MethodInsnNode && Type.getReturnType(((MethodInsnNode)previous).desc).getDescriptor().equals("Ljava/lang/String;")) {
               return (MethodInsnNode)previous;
            }
         }
      }

      return null;
   }

   private static String redirected(MethodNode methodNode, String text) {
      int index = text.indexOf(59);
      int index2 = text.indexOf(40);
      if (index > 0 && index2 > 0) {
         String text2 = text.substring(index2);
         String text3 = SchemaExternalizer.prepend(text2, text.substring(1, index));
         String text4 = null;

         for (AbstractInsnNode abstractInsnNode : methodNode.instructions) {
            if (abstractInsnNode instanceof MethodInsnNode && ((MethodInsnNode)abstractInsnNode).name.startsWith("redirect$") && (((MethodInsnNode)abstractInsnNode).desc.equals(text2) || ((MethodInsnNode)abstractInsnNode).desc.equals(text3))) {
               String text5 = "L" + ((MethodInsnNode)abstractInsnNode).owner + ";" + ((MethodInsnNode)abstractInsnNode).name + ((MethodInsnNode)abstractInsnNode).desc;
               if (text4 != null && !text4.equals(text5)) {
                  return null;
               }

               text4 = text5;
            }
         }

         return text4;
      } else {
         return null;
      }
   }

   private static String equivalent(MethodNode methodNode, String text, String text2, RuntimeNamespace runtimeNamespace) {
      return equivalent(methodNode, text, text2, runtimeNamespace, -1);
   }

   private static String equivalent(MethodNode methodNode, String text, String text2, RuntimeNamespace runtimeNamespace, int index) {
      String text3 = null;

      for (AbstractInsnNode abstractInsnNode : methodNode.instructions) {
         String text4 = null;
         if (text.equals("FIELD") && abstractInsnNode instanceof FieldInsnNode) {
            if (!fieldOpcodeMatches(((FieldInsnNode)abstractInsnNode).getOpcode(), index)) {
               continue;
            }

            if (runtimeNamespace.equivalentField(((FieldInsnNode)abstractInsnNode).owner, ((FieldInsnNode)abstractInsnNode).name, ((FieldInsnNode)abstractInsnNode).desc, text2)) {
               text4 = "L" + ((FieldInsnNode)abstractInsnNode).owner + ";" + ((FieldInsnNode)abstractInsnNode).name + ":" + ((FieldInsnNode)abstractInsnNode).desc;
            }
         } else if (text.equals("INVOKE") && abstractInsnNode instanceof MethodInsnNode) {
            if (runtimeNamespace.equivalentMethod(((MethodInsnNode)abstractInsnNode).owner, ((MethodInsnNode)abstractInsnNode).name, ((MethodInsnNode)abstractInsnNode).desc, text2)) {
               text4 = "L" + ((MethodInsnNode)abstractInsnNode).owner + ";" + ((MethodInsnNode)abstractInsnNode).name + ((MethodInsnNode)abstractInsnNode).desc;
            }

            int index2 = text2.indexOf(59);
            int index3 = text2.indexOf(40);
            if (index2 > 0
               && index3 > 0
               && ((MethodInsnNode)abstractInsnNode).owner.equals("net/minecraftforge/client/ForgeHooksClient")
               && ((MethodInsnNode)abstractInsnNode).name.equals("drawScreen")
               && ((MethodInsnNode)abstractInsnNode).getOpcode() == 184
               && ((MethodInsnNode)abstractInsnNode).desc.equals(SchemaExternalizer.prepend(text2.substring(index3), text2.substring(1, index2)))) {
               text4 = "L" + ((MethodInsnNode)abstractInsnNode).owner + ";" + ((MethodInsnNode)abstractInsnNode).name + ((MethodInsnNode)abstractInsnNode).desc;
            }
         }

         if (abstractInsnNode instanceof MethodInsnNode) {
            String text5 = "net/minecraft/entity/player/EntityPlayer";
            if (text.equals("FIELD") && ((MethodInsnNode)abstractInsnNode).owner.startsWith("net/badlion/") && ((MethodInsnNode)abstractInsnNode).desc.equals("()F")) {
               boolean flag = text2.equals("L" + runtimeNamespace.map(text5) + ";" + runtimeNamespace.mapFieldName(text5, "rotationYaw", "F") + ":F");
               boolean flag2 = text2.equals("L" + runtimeNamespace.map(text5) + ";" + runtimeNamespace.mapFieldName(text5, "rotationPitch", "F") + ":F");
               if (flag && ((MethodInsnNode)abstractInsnNode).name.equals("getPlayerViewY") || flag2 && ((MethodInsnNode)abstractInsnNode).name.equals("getPlayerViewX")) {
                  text4 = "L" + ((MethodInsnNode)abstractInsnNode).owner + ";" + ((MethodInsnNode)abstractInsnNode).name + ((MethodInsnNode)abstractInsnNode).desc;
               }
            }

            String text6 = "net/minecraft/client/entity/EntityPlayerSP";
            if (text.equals("INVOKE")
               && ((MethodInsnNode)abstractInsnNode).owner.equals("net/badlion/client/mods/misc/Perspective")
               && ((MethodInsnNode)abstractInsnNode).name.equals("setAngles")
               && ((MethodInsnNode)abstractInsnNode).desc.equals("(FF)V")
               && text2.equals("L" + runtimeNamespace.map(text6) + ";" + runtimeNamespace.mapMethodName(text6, "setAngles", "(FF)V") + "(FF)V")) {
               text4 = "L" + ((MethodInsnNode)abstractInsnNode).owner + ";" + ((MethodInsnNode)abstractInsnNode).name + ((MethodInsnNode)abstractInsnNode).desc;
            }

            String text7 = "net/minecraft/client/renderer/GlStateManager";
            if (text.equals("INVOKE")
               && ((MethodInsnNode)abstractInsnNode).owner.startsWith("net/badlion/")
               && ((MethodInsnNode)abstractInsnNode).name.equals("glRotatef")
               && ((MethodInsnNode)abstractInsnNode).desc.equals("(FFFF)V")
               && text2.equals("L" + runtimeNamespace.map(text7) + ";" + runtimeNamespace.mapMethodName(text7, "rotate", "(FFFF)V") + "(FFFF)V")) {
               text4 = "L" + ((MethodInsnNode)abstractInsnNode).owner + ";" + ((MethodInsnNode)abstractInsnNode).name + ((MethodInsnNode)abstractInsnNode).desc;
            }
         }

         if (text4 != null) {
            if (text3 != null && !text3.equals(text4)) {
               return null;
            }

            text3 = text4;
         }
      }

      return text3;
   }

   private static boolean detachable(AnnotationNode annotationNode, MethodNode methodNode, String text) {
      if (annotationNode.desc.endsWith("/WrapOperation;") && hasNoContextTail(methodNode)) {
         return true;
      }

      Type[] argumentTypes = Type.getArgumentTypes(methodNode.desc);
      if ((annotationNode.desc.endsWith("/ModifyExpressionValue;") || annotationNode.desc.endsWith("/ModifyArg;"))
         && argumentTypes.length == 1
         && argumentTypes[0].equals(Type.getReturnType(methodNode.desc))) {
         return true;
      }

      if (annotationNode.desc.endsWith("/Redirect;")) {
         int index = text.indexOf(40);
         int index2 = text.indexOf(59);
         if (index > 0 && index2 > 0) {
            String text2 = text.substring(index);
            return methodNode.desc.equals(text2) || methodNode.desc.equals(SchemaExternalizer.prepend(text2, text.substring(1, index2)));
         }

         int index3 = text.indexOf(58);
         if (index2 > 0 && index3 > index2) {
            String text3 = "L" + text.substring(1, index2) + ";";
            String text4 = text.substring(index3 + 1);
            return methodNode.desc.equals("(" + text3 + text4 + ")V") || methodNode.desc.equals("(" + text3 + ")" + text4);
         }
      }

      if (annotationNode.desc.endsWith("/Inject;")
         && argumentTypes.length != 0
         && argumentTypes[argumentTypes.length - 1].getDescriptor().equals("Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;")) {
         for (AbstractInsnNode abstractInsnNode : methodNode.instructions) {
            if (abstractInsnNode instanceof VarInsnNode || abstractInsnNode instanceof IincInsnNode) {
               return false;
            }
         }

         methodNode.desc = "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V";
         methodNode.localVariables = null;
         methodNode.maxLocals = (methodNode.access & 8) == 0 ? 2 : 1;
         return true;
      } else {
         return false;
      }
   }

   private static boolean receiverOnlyCallback(AnnotationNode annotationNode, MethodNode methodNode) {
      return annotationNode.desc.endsWith("/Inject;") && methodNode.desc.equals("(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V");
   }

   private static LateTargets.Selection reachable(ClassNode classNode, MethodNode methodNode, String text, String text2, RuntimeNamespace runtimeNamespace) {
      return reachable(classNode, methodNode, text, text2, runtimeNamespace, -1);
   }

   private static LateTargets.Selection reachable(
      ClassNode classNode, MethodNode methodNode, String text, String text2, RuntimeNamespace runtimeNamespace, int index
   ) {
      HashSet hashSet = new HashSet();
      List<MethodNode> list = Collections.singletonList(methodNode);

      while (!list.isEmpty()) {
         ArrayList arrayList = new ArrayList();
         LateTargets.Selection selection = null;

         for (MethodNode methodNode2 : list) {
            if (hashSet.add(methodNode2)) {
               String text3 = matches(methodNode2, text, text2, index) ? text2 : equivalent(methodNode2, text, text2, runtimeNamespace, index);
               if (text3 != null) {
                  if (selection != null && selection.method != methodNode2) {
                     return null;
                  }

                  selection = new LateTargets.Selection(methodNode2, text3);
               }

               for (AbstractInsnNode abstractInsnNode : methodNode2.instructions) {
                  if (abstractInsnNode instanceof MethodInsnNode) {
                     if (((MethodInsnNode)abstractInsnNode).owner.equals(classNode.name)
                        && !((MethodInsnNode)abstractInsnNode).name.startsWith("handler$")
                        && !((MethodInsnNode)abstractInsnNode).name.startsWith("localvar$")
                        && !((MethodInsnNode)abstractInsnNode).name.startsWith("modifyExpressionValue$")
                        && !((MethodInsnNode)abstractInsnNode).name.startsWith("wrapMethod$")) {
                        MethodNode methodNode3 = method(classNode, ((MethodInsnNode)abstractInsnNode).name + ((MethodInsnNode)abstractInsnNode).desc);
                        if (methodNode3 != null) {
                           arrayList.add(methodNode3);
                        }
                     }
                  } else if (abstractInsnNode instanceof InvokeDynamicInsnNode) {
                     for (Object object : ((InvokeDynamicInsnNode)abstractInsnNode).bsmArgs) {
                        if (object instanceof Handle && ((Handle)object).getOwner().equals(classNode.name)) {
                           MethodNode methodNode4 = method(classNode, ((Handle)object).getName() + ((Handle)object).getDesc());
                           if (methodNode4 != null) {
                              arrayList.add(methodNode4);
                           }
                        }
                     }
                  }
               }
            }
         }

         if (selection != null) {
            return selection;
         }

         list = arrayList;
      }

      return null;
   }

   private static List<LateTargets.Selection> reachableOperations(
      ClassNode classNode, MethodNode methodNode, String text, String text2, RuntimeNamespace runtimeNamespace, int index
   ) {
      ArrayList arrayList = new ArrayList();
      HashSet hashSet = new HashSet();
      ArrayDeque arrayDeque = new ArrayDeque();
      arrayDeque.add(methodNode);

      while (!arrayDeque.isEmpty()) {
         MethodNode methodNode2 = (MethodNode)arrayDeque.removeFirst();
         if (hashSet.add(methodNode2)) {
            String text3 = matches(methodNode2, text, text2, index) ? text2 : equivalent(methodNode2, text, text2, runtimeNamespace, index);
            if (text3 != null) {
               arrayList.add(new LateTargets.Selection(methodNode2, text3));
            }

            for (AbstractInsnNode abstractInsnNode : methodNode2.instructions) {
               if (abstractInsnNode instanceof MethodInsnNode) {
                  if (((MethodInsnNode)abstractInsnNode).owner.equals(classNode.name)
                     && !((MethodInsnNode)abstractInsnNode).name.startsWith("handler$")
                     && !((MethodInsnNode)abstractInsnNode).name.startsWith("localvar$")
                     && !((MethodInsnNode)abstractInsnNode).name.startsWith("modifyExpressionValue$")
                     && !((MethodInsnNode)abstractInsnNode).name.startsWith("wrapMethod$")) {
                     MethodNode methodNode3 = method(classNode, ((MethodInsnNode)abstractInsnNode).name + ((MethodInsnNode)abstractInsnNode).desc);
                     if (methodNode3 != null) {
                        arrayDeque.addLast(methodNode3);
                     }
                  }
               } else if (abstractInsnNode instanceof InvokeDynamicInsnNode) {
                  for (Object object : ((InvokeDynamicInsnNode)abstractInsnNode).bsmArgs) {
                     if (object instanceof Handle) {
                        MethodNode owner2 = ((Handle)object).getOwner().equals(classNode.name) ? method(classNode, ((Handle)object).getName() + ((Handle)object).getDesc()) : null;
                        if (owner2 != null) {
                           arrayDeque.addLast(owner2);
                        }
                     }
                  }
               }
            }
         }
      }

      return arrayList;
   }

   private static LateTargets.Selection operationWrapper(ClassNode classNode, MethodNode methodNode, String text, RuntimeNamespace runtimeNamespace) {
      return operationWrapper(classNode, methodNode, "INVOKE", text, runtimeNamespace, -1);
   }

   private static LateTargets.Selection operationWrapper(
      ClassNode classNode, MethodNode methodNode, String text, String text2, RuntimeNamespace runtimeNamespace, int index
   ) {
      LateTargets.Selection selection = null;

      for (MethodNode methodNode2 : classNode.methods) {
         if (methodNode2 == methodNode || methodNode2.name.startsWith(methodNode.name + "$mixinextras$wrapped$") && methodNode2.desc.equals(methodNode.desc)) {
            for (AbstractInsnNode abstractInsnNode : methodNode2.instructions) {
               if (abstractInsnNode instanceof InvokeDynamicInsnNode) {
                  boolean flag = false;

                  for (Object object : ((InvokeDynamicInsnNode)abstractInsnNode).bsmArgs) {
                     if (object instanceof Handle) {
                        MethodNode owner2 = ((Handle)object).getOwner().equals(classNode.name) ? method(classNode, ((Handle)object).getName() + ((Handle)object).getDesc()) : null;
                        if (owner2 != null && reachable(classNode, owner2, text, text2, runtimeNamespace, index) != null) {
                           flag = true;
                        }
                     }
                  }

                  if (flag) {
                     AbstractInsnNode next = abstractInsnNode.getNext();

                     while (next instanceof LabelNode || next instanceof LineNumberNode || next instanceof FrameNode) {
                        next = next.getNext();
                     }

                     if (next instanceof MethodInsnNode
                        && ((MethodInsnNode)next).owner.equals(classNode.name)
                        && ((MethodInsnNode)next).name.startsWith("wrapOperation$")
                        && ((MethodInsnNode)next).desc.contains("Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;")
                        && (!text.equals("FIELD") || Type.getReturnType(((MethodInsnNode)next).desc).equals(Type.getType(text2.substring(text2.indexOf(58) + 1))))) {
                        String text3 = "L" + ((MethodInsnNode)next).owner + ";" + ((MethodInsnNode)next).name + ((MethodInsnNode)next).desc;
                        if (selection != null && (selection.method != methodNode2 || !selection.member.equals(text3))) {
                           return null;
                        }

                        selection = new LateTargets.Selection(methodNode2, text3);
                     }
                  }
               }
            }
         }
      }

      return selection;
   }

   static void makeStatic(MethodNode methodNode, ClassNode classNode) {
      if ((methodNode.access & 8) == 0) {
         for (AbstractInsnNode abstractInsnNode : methodNode.instructions.toArray()) {
            if (abstractInsnNode instanceof VarInsnNode && ((VarInsnNode)abstractInsnNode).var == 0) {
               AbstractInsnNode next = abstractInsnNode.getNext();

               while (next instanceof LabelNode || next instanceof LineNumberNode || next instanceof FrameNode) {
                  next = next.getNext();
               }

               if (next instanceof MethodInsnNode && ((MethodInsnNode)next).owner.equals(classNode.name) && Type.getArgumentTypes(((MethodInsnNode)next).desc).length == 0) {
                  MethodNode methodNode2 = method(classNode, ((MethodInsnNode)next).name + ((MethodInsnNode)next).desc);
                  if (methodNode2 != null && methodNode2 != methodNode) {
                     boolean flag = false;

                     for (AbstractInsnNode abstractInsnNode2 : methodNode2.instructions) {
                        if (abstractInsnNode2 instanceof VarInsnNode && ((VarInsnNode)abstractInsnNode2).var == 0) {
                           flag = true;
                        }
                     }

                     if (!flag) {
                        makeStatic(methodNode2, classNode);
                     }
                  }
               }
            }
         }

         for (MethodNode methodNode3 : classNode.methods) {
            for (AbstractInsnNode abstractInsnNode3 : methodNode3.instructions.toArray()) {
               if (abstractInsnNode3 instanceof MethodInsnNode) {
                  MethodNode methodNode4 = ((MethodInsnNode)abstractInsnNode3).owner.equals(classNode.name) ? method(classNode, ((MethodInsnNode)abstractInsnNode3).name + ((MethodInsnNode)abstractInsnNode3).desc) : null;
                  if (methodNode4 != null && (methodNode4.access & 8) != 0 && ((MethodInsnNode)abstractInsnNode3).getOpcode() != 184) {
                     AbstractInsnNode previous = ((MethodInsnNode)abstractInsnNode3).getPrevious();

                     while (previous instanceof LabelNode || previous instanceof LineNumberNode || previous instanceof FrameNode) {
                        previous = previous.getPrevious();
                     }

                     if (Type.getArgumentTypes(((MethodInsnNode)abstractInsnNode3).desc).length == 0 && previous instanceof VarInsnNode && ((VarInsnNode)previous).var == 0) {
                        methodNode3.instructions.remove(previous);
                        ((MethodInsnNode)abstractInsnNode3).setOpcode(184);
                     }
                  }
               }
            }
         }

         for (AbstractInsnNode abstractInsnNode4 : methodNode.instructions) {
            if (abstractInsnNode4 instanceof VarInsnNode && ((VarInsnNode)abstractInsnNode4).var == 0) {
               throw new IllegalStateException("A late static target needs receiver state: " + methodNode.name);
            }
         }

         methodNode.access = methodNode.access & -6 | 2 | 8;

         for (AbstractInsnNode abstractInsnNode5 : methodNode.instructions) {
            if (abstractInsnNode5 instanceof VarInsnNode) {
               ((VarInsnNode)abstractInsnNode5).var--;
            } else if (abstractInsnNode5 instanceof IincInsnNode) {
               ((IincInsnNode)abstractInsnNode5).var--;
            } else if (abstractInsnNode5 instanceof FrameNode && ((FrameNode)abstractInsnNode5).local != null && !((FrameNode)abstractInsnNode5).local.isEmpty()) {
               ((FrameNode)abstractInsnNode5).local.remove(0);
            }
         }

         if (methodNode.localVariables != null) {
            methodNode.localVariables.removeIf(value -> value.index == 0);

            for (LocalVariableNode localVariableNode : methodNode.localVariables) {
               localVariableNode.index--;
            }
         }

         methodNode.maxLocals--;
      }
   }

   private static boolean hasNoContextTail(MethodNode methodNode) {
      Type[] argumentTypes = Type.getArgumentTypes(methodNode.desc);
      return argumentTypes.length > 0 && argumentTypes[argumentTypes.length - 1].getDescriptor().equals("Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;");
   }

   private static MethodNode method(ClassNode classNode, String text) {
      for (MethodNode methodNode : classNode.methods) {
         if (text.equals(methodNode.name + methodNode.desc) || text.equals(methodNode.name)) {
            return methodNode;
         }
      }

      return null;
   }

   static boolean matches(MethodNode methodNode, String text, String text2) {
      return matches(methodNode, text, text2, -1);
   }

   static boolean matches(MethodNode methodNode, String text, String text2, int index) {
      for (AbstractInsnNode abstractInsnNode : methodNode.instructions) {
         if (text.equals("INVOKE") && abstractInsnNode instanceof MethodInsnNode && text2.equals("L" + ((MethodInsnNode)abstractInsnNode).owner + ";" + ((MethodInsnNode)abstractInsnNode).name + ((MethodInsnNode)abstractInsnNode).desc)) {
            return true;
         }

         if (text.equals("FIELD")
            && abstractInsnNode instanceof FieldInsnNode
            && fieldOpcodeMatches(((FieldInsnNode)abstractInsnNode).getOpcode(), index)
            && text2.equals("L" + ((FieldInsnNode)abstractInsnNode).owner + ";" + ((FieldInsnNode)abstractInsnNode).name + ":" + ((FieldInsnNode)abstractInsnNode).desc)) {
            return true;
         }
      }

      return false;
   }

   private static boolean fieldOpcodeMatches(int index, int index2) {
      return index2 == -2 ? index == 180 || index == 178 : index2 < 0 || index == index2;
   }

   static Object value(AnnotationNode annotationNode, String text) {
      if (annotationNode.values == null) {
         return null;
      }

      for (byte byteValue = 0; byteValue < annotationNode.values.size(); byteValue += 2) {
         if (text.equals(annotationNode.values.get(byteValue))) {
            return annotationNode.values.get(byteValue + 1);
         }
      }

      return null;
   }

   static void set(AnnotationNode annotationNode, String text, Object object) {
      for (byte byteValue = 0; byteValue < annotationNode.values.size(); byteValue += 2) {
         if (text.equals(annotationNode.values.get(byteValue))) {
            annotationNode.values.set(byteValue + 1, object);
            return;
         }
      }
   }

   private static final class Selection {
      final MethodNode method;
      final String member;

      Selection(MethodNode methodNode, String text) {
         this.method = methodNode;
         this.member = text;
      }
   }
}
