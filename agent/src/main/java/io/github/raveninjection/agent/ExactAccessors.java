package io.github.raveninjection.agent;

import io.github.raveninjection.asm.Type;
import io.github.raveninjection.asm.tree.AbstractInsnNode;
import io.github.raveninjection.asm.tree.AnnotationNode;
import io.github.raveninjection.asm.tree.ClassNode;
import io.github.raveninjection.asm.tree.FieldInsnNode;
import io.github.raveninjection.asm.tree.FieldNode;
import io.github.raveninjection.asm.tree.MethodNode;
import java.lang.reflect.Field;
import java.util.List;

final class ExactAccessors {
   private ExactAccessors() {
   }

   static void adapt(ClassNode classNode, List<ClassNode> list, ClassLoader classLoader, List<String> list2) throws Exception {
      if (list != null) {
         for (ClassNode classNode2 : list) {
            for (MethodNode methodNode : classNode2.methods) {
               AnnotationNode annotationNode = annotation(methodNode.visibleAnnotations);
               if (annotationNode == null) {
                  annotationNode = annotation(methodNode.invisibleAnnotations);
               }

               if (annotationNode != null) {
                  String text = String.valueOf(LateTargets.value(annotationNode, "value"));
                  Type returnType = Type.getReturnType(methodNode.desc);
                  Type[] argumentTypes = Type.getArgumentTypes(methodNode.desc);
                  boolean sort = returnType.getSort() == 0;
                  if (sort && argumentTypes.length != 1 || !sort && argumentTypes.length != 0) {
                     throw new IllegalStateException("Invalid field accessor signature: " + classNode2.name + "." + methodNode.name + methodNode.desc);
                  }

                  String text2 = (sort ? argumentTypes[0] : returnType).getDescriptor();
                  String text3 = owner(classNode, text, text2, classLoader);
                  MethodNode methodNode2 = null;

                  for (MethodNode methodNode3 : classNode.methods) {
                     if (methodNode3.name.equals(methodNode.name) && methodNode3.desc.equals(methodNode.desc)) {
                        methodNode2 = methodNode3;
                        break;
                     }
                  }

                  if (methodNode2 == null) {
                     for (MethodNode methodNode4 : classNode.methods) {
                        if (methodNode4.desc.equals(methodNode.desc)) {
                           AnnotationNode annotationNode2 = metadata(methodNode4, "MixinRenamed");
                           AnnotationNode annotationNode3 = annotation(methodNode4.visibleAnnotations);
                           if (annotationNode3 == null) {
                              annotationNode3 = annotation(methodNode4.invisibleAnnotations);
                           }

                           AnnotationNode annotationNode4 = metadata(methodNode4, "MixinMerged");
                           boolean flag = annotationNode2 != null && methodNode.name.equals(LateTargets.value(annotationNode2, "originalName"));
                           boolean flag2 = annotationNode3 != null
                              && text.equals(LateTargets.value(annotationNode3, "value"))
                              && annotationNode4 != null
                              && classNode2.name.replace('/', '.').equals(LateTargets.value(annotationNode4, "mixin"));
                           if (flag || flag2) {
                              if (methodNode2 != null) {
                                 throw new IllegalStateException("Ambiguous generated accessor: " + methodNode.name);
                              }

                              methodNode2 = methodNode4;
                           }
                        }
                     }
                  }

                  if (methodNode2 == null) {
                     StringBuilder stringBuilder = new StringBuilder();

                     for (MethodNode methodNode5 : classNode.methods) {
                        if (methodNode5.desc.equals(methodNode.desc)) {
                           stringBuilder.append(methodNode5.name).append(';');
                        }
                     }

                     throw new IllegalStateException("Generated field accessor is missing: " + methodNode.name + methodNode.desc + " in " + stringBuilder);
                  }

                  if (annotation(methodNode2.visibleAnnotations) != null || annotation(methodNode2.invisibleAnnotations) != null) {
                     int index = 0;

                     for (AbstractInsnNode abstractInsnNode : methodNode2.instructions) {
                        if (abstractInsnNode instanceof FieldInsnNode) {
                           boolean opcode = ((FieldInsnNode)abstractInsnNode).getOpcode() == 181 || ((FieldInsnNode)abstractInsnNode).getOpcode() == 179;
                           if (opcode == sort && ((FieldInsnNode)abstractInsnNode).desc.equals(text2)) {
                              index++;
                              if (!((FieldInsnNode)abstractInsnNode).name.equals(text) || !((FieldInsnNode)abstractInsnNode).owner.equals(text3)) {
                                 list2.add(methodNode.name + ": exact field " + ((FieldInsnNode)abstractInsnNode).owner + ";" + ((FieldInsnNode)abstractInsnNode).name + " -> " + text3 + ";" + text);
                                 ((FieldInsnNode)abstractInsnNode).owner = text3;
                                 ((FieldInsnNode)abstractInsnNode).name = text;
                              }
                           }
                        }
                     }

                     if (index != 1) {
                        throw new IllegalStateException("Field accessor has an unexpected body: " + methodNode2.name + methodNode2.desc);
                     }
                  }
               }
            }
         }
      }
   }

   private static String owner(ClassNode classNode, String text, String text2, ClassLoader classLoader) throws Exception {
      for (FieldNode fieldNode : classNode.fields) {
         if (fieldNode.name.equals(text) && fieldNode.desc.equals(text2)) {
            return classNode.name;
         }
      }

      for (Class type = classNode.superName == null ? null : Class.forName(classNode.superName.replace('/', '.'), false, classLoader);
         type != null;
         type = type.getSuperclass()
      ) {
         try {
            Field declaredField = type.getDeclaredField(text);
            if (Type.getDescriptor(declaredField.getType()).equals(text2)) {
               return type.getName().replace('.', '/');
            }
         } catch (NoSuchFieldException exception) {
         }
      }

      throw new NoSuchFieldException(classNode.name + ";" + text + ":" + text2);
   }

   private static AnnotationNode annotation(List<AnnotationNode> list) {
      if (list != null) {
         for (AnnotationNode annotationNode : list) {
            if (annotationNode.desc.equals("Lorg/spongepowered/asm/mixin/gen/Accessor;")) {
               return annotationNode;
            }
         }
      }

      return null;
   }

   private static AnnotationNode metadata(MethodNode methodNode, String text) {
      String text2 = "Lorg/spongepowered/asm/mixin/transformer/meta/" + text + ";";
      if (methodNode.visibleAnnotations != null) {
         for (AnnotationNode annotationNode : methodNode.visibleAnnotations) {
            if (annotationNode.desc.equals(text2)) {
               return annotationNode;
            }
         }
      }

      if (methodNode.invisibleAnnotations != null) {
         for (AnnotationNode annotationNode2 : methodNode.invisibleAnnotations) {
            if (annotationNode2.desc.equals(text2)) {
               return annotationNode2;
            }
         }
      }

      return null;
   }
}
