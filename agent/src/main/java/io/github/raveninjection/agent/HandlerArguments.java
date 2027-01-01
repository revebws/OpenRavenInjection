package io.github.raveninjection.agent;

import io.github.raveninjection.asm.Opcodes;
import io.github.raveninjection.asm.Type;
import io.github.raveninjection.asm.tree.AbstractInsnNode;
import io.github.raveninjection.asm.tree.AnnotationNode;
import io.github.raveninjection.asm.tree.ClassNode;
import io.github.raveninjection.asm.tree.FrameNode;
import io.github.raveninjection.asm.tree.IincInsnNode;
import io.github.raveninjection.asm.tree.LocalVariableAnnotationNode;
import io.github.raveninjection.asm.tree.LocalVariableNode;
import io.github.raveninjection.asm.tree.MethodNode;
import io.github.raveninjection.asm.tree.VarInsnNode;
import java.util.ArrayList;
import java.util.List;

final class HandlerArguments {
   private HandlerArguments() {
   }

   static void adapt(MethodNode methodNode, AnnotationNode annotationNode, ClassNode classNode, List<String> list) {
      if (annotationNode.desc.endsWith("/Inject;")) {
         Type[] argumentTypes = Type.getArgumentTypes(methodNode.desc);
         if (argumentTypes.length > 1 && argumentTypes[argumentTypes.length - 1].getDescriptor().startsWith("Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo")) {
            Object object = LateTargets.value(annotationNode, "method");
            if (object instanceof List && ((List)object).size() == 1) {
               String text = String.valueOf(((List)object).get(0));
               Type[] types = null;

               for (MethodNode methodNode2 : classNode.methods) {
                  if (text.equals(methodNode2.name) || text.equals(methodNode2.name + methodNode2.desc)) {
                     Type[] argumentTypes2 = Type.getArgumentTypes(methodNode2.desc);
                     int index2 = argumentTypes2.length - argumentTypes.length + 1;
                     if (index2 > 0) {
                        boolean flag = true;

                        for (int i = 0; i < argumentTypes.length - 1; i++) {
                           if (!argumentTypes[i].equals(argumentTypes2[i + index2])) {
                              flag = false;
                           }
                        }

                        if (flag) {
                           if (types != null) {
                              return;
                           }

                           types = argumentTypes2;
                        }
                     }
                  }
               }

               if (types != null) {
                  int index3 = types.length - argumentTypes.length + 1;
                  int index4 = 0;
                  ArrayList arrayList = new ArrayList();

                  for (int j = 0; j < index3; j++) {
                     Type argument = types[j];
                     index4 += argument.getSize();
                     if (argument.getSort() == 10 || argument.getSort() == 9) {
                        arrayList.add(argument.getInternalName());
                     } else if (argument.getSort() == 7) {
                        arrayList.add(Opcodes.LONG);
                     } else if (argument.getSort() == 8) {
                        arrayList.add(Opcodes.DOUBLE);
                     } else if (argument.getSort() == 6) {
                        arrayList.add(Opcodes.FLOAT);
                     } else {
                        arrayList.add(Opcodes.INTEGER);
                     }
                  }

                  int index5 = (methodNode.access & 8) == 0 ? 1 : 0;

                  for (AbstractInsnNode abstractInsnNode : methodNode.instructions) {
                     if (abstractInsnNode instanceof VarInsnNode && ((VarInsnNode)abstractInsnNode).var >= index5) {
                        ((VarInsnNode)abstractInsnNode).var += index4;
                     } else if (abstractInsnNode instanceof IincInsnNode && ((IincInsnNode)abstractInsnNode).var >= index5) {
                        ((IincInsnNode)abstractInsnNode).var += index4;
                     } else if (abstractInsnNode instanceof FrameNode && ((FrameNode)abstractInsnNode).local != null) {
                        ((FrameNode)abstractInsnNode).local.addAll(index5, arrayList);
                     }
                  }

                  if (methodNode.localVariables != null) {
                     for (LocalVariableNode localVariableNode : methodNode.localVariables) {
                        if (localVariableNode.index >= index5) {
                           localVariableNode.index += index4;
                        }
                     }
                  }

                  adjust(methodNode.visibleLocalVariableAnnotations, index5, index4);
                  adjust(methodNode.invisibleLocalVariableAnnotations, index5, index4);
                  Type[] types2 = new Type[argumentTypes.length + index3];
                  System.arraycopy(types, 0, types2, 0, index3);
                  System.arraycopy(argumentTypes, 0, types2, index3, argumentTypes.length);
                  methodNode.desc = Type.getMethodDescriptor(Type.getReturnType(methodNode.desc), types2);
                  methodNode.maxLocals += index4;
                  methodNode.signature = null;
                  methodNode.parameters = null;
                  methodNode.visibleParameterAnnotations = null;
                  methodNode.invisibleParameterAnnotations = null;
                  list.add(methodNode.name + ": preserve captured arguments after " + index3 + " new context argument(s)");
               }
            }
         }
      }
   }

   private static void adjust(List<LocalVariableAnnotationNode> list, int index, int index2) {
      if (list != null) {
         for (LocalVariableAnnotationNode localVariableAnnotationNode : list) {
            for (int i = 0; i < localVariableAnnotationNode.index.size(); i++) {
               if (localVariableAnnotationNode.index.get(i) >= index) {
                  localVariableAnnotationNode.index.set(i, localVariableAnnotationNode.index.get(i) + index2);
               }
            }
         }
      }
   }
}
