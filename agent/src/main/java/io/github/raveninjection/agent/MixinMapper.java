package io.github.raveninjection.agent;

import io.github.raveninjection.asm.ClassReader;
import io.github.raveninjection.asm.ClassWriter;
import io.github.raveninjection.asm.Type;
import io.github.raveninjection.asm.commons.ClassRemapper;
import io.github.raveninjection.asm.commons.Remapper;
import io.github.raveninjection.asm.tree.AnnotationNode;
import io.github.raveninjection.asm.tree.ClassNode;
import io.github.raveninjection.asm.tree.FieldNode;
import io.github.raveninjection.asm.tree.MethodNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

final class MixinMapper {
   private MixinMapper() {
   }

   static byte[] map(byte[] bytes, final RuntimeNamespace runtimeNamespace) {
      final ClassNode classNode = new ClassNode();
      new ClassReader(bytes).accept(classNode, 0);
      AnnotationNode annotationNode = annotation(classNode.visibleAnnotations, classNode.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Mixin;");
      Object object = value(annotationNode, "value");
      String text4;
      if (object instanceof List && !((List)object).isEmpty()) {
         text4 = ((Type)((List)object).get(0)).getInternalName();
      } else {
         Object object2 = value(annotationNode, "targets");
         if (!(object2 instanceof List) || ((List)object2).isEmpty()) {
            throw new IllegalStateException("Mixin target is missing: " + classNode.name);
         }

         text4 = String.valueOf(((List)object2).get(0)).replace('.', '/');
      }

      final String text5 = text4;
      final HashSet hashSet = new HashSet();
      final HashSet hashSet2 = new HashSet();

      for (FieldNode fieldNode : classNode.fields) {
         if (annotation(fieldNode.visibleAnnotations, fieldNode.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Shadow;") != null) {
            hashSet.add(fieldNode.name);
         }
      }

      for (MethodNode methodNode : classNode.methods) {
         AnnotationNode annotationNode2 = annotation(methodNode.visibleAnnotations, methodNode.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/gen/Accessor;");
         if (annotationNode2 != null && value(annotationNode2, "value") == null) {
            String text6 = methodNode.name.replaceFirst("^(get|set|is)", "");
            text6 = Character.toLowerCase(text6.charAt(0)) + text6.substring(1);
            if (annotationNode2.values == null) {
               annotationNode2.values = new ArrayList<>();
            }

            annotationNode2.values.add("value");
            annotationNode2.values.add(text6);
         }

         if (annotation(methodNode.visibleAnnotations, methodNode.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Shadow;") != null
            || annotation(methodNode.visibleAnnotations, methodNode.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Overwrite;") != null) {
            hashSet2.add(methodNode.name + methodNode.desc);
         }

         rewrite(methodNode.visibleAnnotations, runtimeNamespace, text5, methodNode.desc);
         rewrite(methodNode.invisibleAnnotations, runtimeNamespace, text5, methodNode.desc);
      }

      ClassWriter classWriter = new ClassWriter(0);
      classNode.accept(new ClassRemapper(classWriter, new Remapper(589824) {
         @Override
         public String map(String text) {
            return runtimeNamespace.map(text);
         }

         @Override
         public String mapFieldName(String text, String text2, String text3) {
            return runtimeNamespace.mapFieldName(text.equals(classNode.name) && hashSet.contains(text2) ? text5 : text, text2, text3);
         }

         @Override
         public String mapMethodName(String text, String text2, String text3) {
            return runtimeNamespace.mapMethodName(text.equals(classNode.name) && hashSet2.contains(text2 + text3) ? text5 : text, text2, text3);
         }
      }));
      return classWriter.toByteArray();
   }

   private static void rewrite(List<AnnotationNode> list, RuntimeNamespace runtimeNamespace, String text, String text2) {
      if (list != null) {
         for (AnnotationNode annotationNode : list) {
            if (annotationNode.values != null) {
               for (byte byteValue = 0; byteValue < annotationNode.values.size(); byteValue += 2) {
                  String text3 = (String)annotationNode.values.get(byteValue);
                  Object object = annotationNode.values.get(byteValue + 1);
                  if (text3.equals("method")) {
                     annotationNode.values.set(byteValue + 1, selectors(object, runtimeNamespace, text));
                  } else if (annotationNode.desc.equals("Lorg/spongepowered/asm/mixin/injection/At;") && text3.equals("target") && object instanceof String) {
                     annotationNode.values.set(byteValue + 1, runtimeNamespace.memberSelector((String)object));
                  } else if (annotationNode.desc.equals("Lorg/spongepowered/asm/mixin/gen/Accessor;") && text3.equals("value") && object instanceof String) {
                     annotationNode.values.set(byteValue + 1, runtimeNamespace.mapFieldName(text, (String)object, text2));
                  } else if (annotationNode.desc.equals("Lorg/spongepowered/asm/mixin/gen/Invoker;") && text3.equals("value") && object instanceof String) {
                     annotationNode.values.set(byteValue + 1, runtimeNamespace.mapMethodName(text, (String)object, text2));
                  } else if (object instanceof AnnotationNode) {
                     rewrite(Collections.singletonList((AnnotationNode)object), runtimeNamespace, text, text2);
                  } else if (object instanceof List) {
                     for (Object object2 : (List)object) {
                        if (object2 instanceof AnnotationNode) {
                           rewrite(Collections.singletonList((AnnotationNode)object2), runtimeNamespace, text, text2);
                        }
                     }
                  }
               }

               if (annotationNode.desc.equals("Lorg/spongepowered/asm/mixin/injection/Redirect;")) {
                  Object object3 = value(annotationNode, "at");
                  if (object3 instanceof List && ((List)object3).size() == 1) {
                     int index = annotationNode.values.indexOf("at");
                     annotationNode.values.set(index + 1, ((List)object3).get(0));
                  }
               }
            }
         }
      }
   }

   private static Object selectors(Object object, RuntimeNamespace runtimeNamespace, String text) {
      if (object instanceof String) {
         return runtimeNamespace.methodSelectors(text, (String)object);
      }

      if (object instanceof List) {
         ArrayList arrayList = new ArrayList();

         for (Object object2 : (List)object) {
            if (object2 instanceof String) {
               arrayList.addAll(runtimeNamespace.methodSelectors(text, (String)object2));
            } else {
               arrayList.add(object2);
            }
         }

         return arrayList;
      } else {
         return object;
      }
   }

   private static Object value(AnnotationNode annotationNode, String text) {
      if (annotationNode != null && annotationNode.values != null) {
         for (byte byteValue = 0; byteValue < annotationNode.values.size(); byteValue += 2) {
            if (text.equals(annotationNode.values.get(byteValue))) {
               return annotationNode.values.get(byteValue + 1);
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private static AnnotationNode annotation(List<AnnotationNode> list, List<AnnotationNode> list2, String text) {
      if (list != null) {
         for (AnnotationNode annotationNode : list) {
            if (annotationNode.desc.equals(text)) {
               return annotationNode;
            }
         }
      }

      if (list2 != null) {
         for (AnnotationNode annotationNode2 : list2) {
            if (annotationNode2.desc.equals(text)) {
               return annotationNode2;
            }
         }
      }

      return null;
   }
}
