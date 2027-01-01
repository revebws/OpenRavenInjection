package io.github.raveninjection.agent;

import io.github.raveninjection.asm.Type;
import io.github.raveninjection.asm.tree.AbstractInsnNode;
import io.github.raveninjection.asm.tree.AnnotationNode;
import io.github.raveninjection.asm.tree.ClassNode;
import io.github.raveninjection.asm.tree.MethodInsnNode;
import io.github.raveninjection.asm.tree.MethodNode;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.instrument.UnmodifiableClassException;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

final class DelegatedCape {
   private DelegatedCape() {
   }

   static void adapt(Instrumentation instrumentation, WeavePlan weavePlan, Map<String, String> map) throws Exception {
      for (Entry entry : map.entrySet()) {
         if (((String)entry.getKey()).endsWith("/MixinLayerCape")) {
            ClassNode key = WeavePlan.node(weavePlan.context.classes.get(entry.getKey()));
            ClassNode value2 = WeavePlan.node(weavePlan.context.classes.get(entry.getValue()));
            ArrayList arrayList = new ArrayList();

            for (MethodNode methodNode : key.methods) {
               for (AnnotationNode annotationNode : annotations(methodNode)) {
                  if (annotationNode.desc.endsWith("/Redirect;")) {
                     Object object = LateTargets.value(annotationNode, "at");
                     if (object instanceof List) {
                        object = ((List)object).get(0);
                     }

                     arrayList.add(String.valueOf(LateTargets.value((AnnotationNode)object, "target")));
                  }
               }
            }

            if (!arrayList.isEmpty()) {
               boolean flag = false;

               for (MethodNode methodNode2 : value2.methods) {
                  if (contains(methodNode2, arrayList)) {
                     flag = true;
                  }
               }

               if (!flag) {
                  final LinkedHashSet linkedHashSet = new LinkedHashSet();

                  for (MethodNode methodNode3 : value2.methods) {
                     for (AbstractInsnNode abstractInsnNode : methodNode3.instructions) {
                        if (abstractInsnNode instanceof MethodInsnNode
                           && ((MethodInsnNode)abstractInsnNode).owner.startsWith("net/badlion/")
                           && ((MethodInsnNode)abstractInsnNode).desc.contains("L" + weavePlan.names.map("net/minecraft/client/entity/AbstractClientPlayer") + ";")) {
                           try {
                              linkedHashSet.add(Class.forName(((MethodInsnNode)abstractInsnNode).owner.replace('/', '.'), false, weavePlan.context.game));
                           } catch (ClassNotFoundException exception) {
                           }
                        }
                     }
                  }

                  if (linkedHashSet.isEmpty()) {
                     relax(weavePlan, entry, key, "no delegate");
                  } else {
                     final LinkedHashMap linkedHashMap = new LinkedHashMap();
                     ClassFileTransformer classFileTransformer = new ClassFileTransformer() {
                        @Override
                        public byte[] transform(ClassLoader classLoader, String text, Class<?> type, ProtectionDomain protectionDomain, byte[] bytes) {
                           if (linkedHashSet.contains(type)) {
                              linkedHashMap.put(type, (byte[])bytes.clone());
                           }

                           return null;
                        }
                     };
                     instrumentation.addTransformer(classFileTransformer, true);

                     try {
                        instrumentation.retransformClasses((Class[])linkedHashSet.toArray(new Class[0]));
                     } catch (UnmodifiableClassException exception2) {
                     } finally {
                        instrumentation.removeTransformer(classFileTransformer);
                     }

                     Class type2 = null;
                     MethodNode methodNode4 = null;
                     boolean flag2 = false;

                     for (Entry entry2 : ((java.util.Map<?, ?>) linkedHashMap).entrySet()) {
                        for (MethodNode methodNode5 : WeavePlan.node((byte[])entry2.getValue()).methods) {
                           if (contains(methodNode5, arrayList)) {
                              if (methodNode4 != null) {
                                 flag2 = true;
                              }

                              type2 = (Class)entry2.getKey();
                              methodNode4 = methodNode5;
                           }
                        }
                     }

                     if (methodNode4 != null && !flag2 && (methodNode4.access & 8) != 0) {
                        String name2 = type2.getName().replace('.', '/');

                        for (AnnotationNode annotationNode2 : key.invisibleAnnotations) {
                           if (annotationNode2.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;")) {
                              LateTargets.set(annotationNode2, "value", Collections.singletonList(Type.getObjectType(name2)));
                           }
                        }

                        key.fields.clear();
                        key.methods.removeIf(value3 -> value3.name.startsWith("<"));

                        for (MethodNode methodNode6 : key.methods) {
                           LateTargets.makeStatic(methodNode6, key);

                           for (AnnotationNode annotationNode3 : annotations(methodNode6)) {
                              if (annotationNode3.desc.endsWith("/Redirect;")) {
                                 LateTargets.set(annotationNode3, "method", Collections.singletonList(methodNode4.name + methodNode4.desc));
                              }
                           }
                        }

                        String value4 = (String)entry.getValue();
                        entry.setValue(name2);
                        boolean flag3 = map.containsValue(value4);
                        if (!flag3) {
                           Class type3 = null;

                           for (Class type4 : weavePlan.originals.keySet()) {
                              if (type4.getName().replace('.', '/').equals(value4)) {
                                 type3 = type4;
                              }
                           }

                           if (type3 != null) {
                              weavePlan.originals.remove(type3);
                           }
                        }

                        weavePlan.originals.put(type2, (byte[])linkedHashMap.get(type2));
                        weavePlan.context.classes.put(name2, (byte[])linkedHashMap.get(type2));
                        weavePlan.context.classes.put((String)entry.getKey(), WeavePlan.bytes(key));
                        weavePlan.adaptations.add("Cape operations: " + value4 + " -> " + name2 + ";" + methodNode4.name + methodNode4.desc);
                     } else {
                        relax(
                           weavePlan,
                           entry,
                           key,
                           methodNode4 == null ? "no delegated renderer" : (flag2 ? "ambiguous delegated renderer" : "delegated renderer requires receiver state")
                        );
                     }
                  }
               }
            }
         }
      }
   }

   private static void relax(WeavePlan weavePlan, Entry<String, String> entry, ClassNode classNode, String text) {
      for (MethodNode methodNode : classNode.methods) {
         for (AnnotationNode annotationNode : annotations(methodNode)) {
            if (annotationNode.desc.endsWith("/Redirect;")) {
               if (annotationNode.values == null) {
                  annotationNode.values = new ArrayList<>();
               }

               if (LateTargets.value(annotationNode, "require") != null) {
                  LateTargets.set(annotationNode, "require", 0);
               } else {
                  annotationNode.values.add("require");
                  annotationNode.values.add(0);
               }
            }
         }
      }

      weavePlan.context.classes.put((String)entry.getKey(), WeavePlan.bytes(classNode));
      weavePlan.adaptations.add("Cape operations skipped: " + (String)entry.getValue() + " (" + text + ")");
   }

   private static boolean contains(MethodNode methodNode, List<String> list) {
      for (String text : list) {
         if (!LateTargets.matches(methodNode, "INVOKE", text)) {
            return false;
         }
      }

      return true;
   }

   private static List<AnnotationNode> annotations(MethodNode methodNode) {
      ArrayList arrayList = new ArrayList();
      if (methodNode.visibleAnnotations != null) {
         arrayList.addAll(methodNode.visibleAnnotations);
      }

      if (methodNode.invisibleAnnotations != null) {
         arrayList.addAll(methodNode.invisibleAnnotations);
      }

      return arrayList;
   }
}
