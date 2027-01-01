package io.github.raveninjection.agent;

import io.github.raveninjection.asm.ClassReader;
import io.github.raveninjection.asm.ClassWriter;
import io.github.raveninjection.asm.Handle;
import io.github.raveninjection.asm.Type;
import io.github.raveninjection.asm.commons.ClassRemapper;
import io.github.raveninjection.asm.commons.Remapper;
import io.github.raveninjection.asm.tree.AbstractInsnNode;
import io.github.raveninjection.asm.tree.ClassNode;
import io.github.raveninjection.asm.tree.FieldInsnNode;
import io.github.raveninjection.asm.tree.InsnNode;
import io.github.raveninjection.asm.tree.InvokeDynamicInsnNode;
import io.github.raveninjection.asm.tree.LdcInsnNode;
import io.github.raveninjection.asm.tree.MethodInsnNode;
import io.github.raveninjection.asm.tree.MethodNode;
import io.github.raveninjection.asm.tree.VarInsnNode;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;

final class AccessorLinks {
   private final Map<String, String> targets = new HashMap<>();
   private final MethodLinks links;
   private final Set<String> widenedFields = new HashSet<>();
   private final Set<String> widenedSignatures = new HashSet<>();
   private final Set<String> widenedNames = new HashSet<>();
   private final Map<String, String> fieldOwners = new ConcurrentHashMap<>();

   AccessorLinks(WeavePlan weavePlan, MethodLinks methodLinks) {
      this(weavePlan.names, methodLinks, new String(weavePlan.context.resources.get("raven-accesswidener.txt"), StandardCharsets.UTF_8));

      for (Entry entry : weavePlan.transformed.entrySet()) {
         ClassNode key = WeavePlan.node(weavePlan.originals.get(entry.getKey()));

         for (String text : ((ClassNode)entry.getValue()).interfaces) {
            if (!key.interfaces.contains(text)
               && (text.startsWith("keystrokesmod/") || text.startsWith("io/github/raveninjection/client/") || text.startsWith("com/tires/"))) {
               this.targets.put(text, ((ClassNode)entry.getValue()).name);
            }
         }
      }
   }

   AccessorLinks(RuntimeNamespace runtimeNamespace, MethodLinks methodLinks, String text) {
      this.links = methodLinks;

      for (String text2 : text.split("\\r?\\n")) {
         String[] texts = text2.trim().split("\\s+");
         if (texts.length >= 5 && texts[1].equals("field")) {
            String text3 = runtimeNamespace.mapFieldName(texts[2], texts[3], texts[4]) + ":" + runtimeNamespace.mapDesc(texts[4]);
            this.widenedFields.add(runtimeNamespace.map(texts[2]) + ";" + text3);
            this.widenedSignatures.add(text3);
            this.widenedNames.add(text3.substring(0, text3.indexOf(58)));
         }
      }
   }

   boolean isAccessor(String text) {
      return this.targets.containsKey(text);
   }

   int size() {
      return this.targets.size();
   }

   byte[] adapt(byte[] bytes) {
      if (!this.references(bytes)) {
         return bytes;
      }

      ClassNode classNode = WeavePlan.node(bytes);
      ArrayList arrayList = new ArrayList();

      try {
         for (MethodNode methodNode : classNode.methods) {
            for (AbstractInsnNode abstractInsnNode : methodNode.instructions.toArray()) {
               if (abstractInsnNode instanceof MethodInsnNode) {
                  String text2 = this.targets.get(((MethodInsnNode)abstractInsnNode).owner);
                  if (text2 != null) {
                     boolean opcode = ((MethodInsnNode)abstractInsnNode).getOpcode() == 184;
                     int index = this.links.sourceMethod(text2, ((MethodInsnNode)abstractInsnNode).name, ((MethodInsnNode)abstractInsnNode).desc, opcode);
                     methodNode.instructions.set(((MethodInsnNode)abstractInsnNode), SchemaExternalizer.dynamic(opcode ? ((MethodInsnNode)abstractInsnNode).desc : SchemaExternalizer.prepend(((MethodInsnNode)abstractInsnNode).desc, text2), index));
                  }
               } else if (abstractInsnNode instanceof FieldInsnNode) {
                  String text3 = this.widenedOwner(((FieldInsnNode)abstractInsnNode));
                  if (text3 != null) {
                     String opcode2 = ((FieldInsnNode)abstractInsnNode).getOpcode() == 180
                        ? "(L" + ((FieldInsnNode)abstractInsnNode).owner + ";)" + ((FieldInsnNode)abstractInsnNode).desc
                        : (
                           ((FieldInsnNode)abstractInsnNode).getOpcode() == 181
                              ? "(L" + ((FieldInsnNode)abstractInsnNode).owner + ";" + ((FieldInsnNode)abstractInsnNode).desc + ")V"
                              : (((FieldInsnNode)abstractInsnNode).getOpcode() == 178 ? "()" + ((FieldInsnNode)abstractInsnNode).desc : "(" + ((FieldInsnNode)abstractInsnNode).desc + ")V")
                        );
                     methodNode.instructions
                        .set(((FieldInsnNode)abstractInsnNode), SchemaExternalizer.dynamic(opcode2, this.links.member(((FieldInsnNode)abstractInsnNode).getOpcode(), text3, ((FieldInsnNode)abstractInsnNode).name, ((FieldInsnNode)abstractInsnNode).desc, text3)));
                  }
               } else if (abstractInsnNode instanceof InvokeDynamicInsnNode) {
                  for (int i = 0; i < ((InvokeDynamicInsnNode)abstractInsnNode).bsmArgs.length; i++) {
                     if (((InvokeDynamicInsnNode)abstractInsnNode).bsmArgs[i] instanceof Handle) {
                        ((InvokeDynamicInsnNode)abstractInsnNode).bsmArgs[i] = this.handle((Handle)((InvokeDynamicInsnNode)abstractInsnNode).bsmArgs[i], classNode.name, arrayList);
                     }
                  }
               } else if (abstractInsnNode instanceof LdcInsnNode && ((LdcInsnNode)abstractInsnNode).cst instanceof Handle) {
                  ((LdcInsnNode)abstractInsnNode).cst = this.handle((Handle)((LdcInsnNode)abstractInsnNode).cst, classNode.name, arrayList);
               }
            }
         }
      } catch (Exception exception) {
         throw new IllegalStateException("Could not adapt client accessors: " + classNode.name, exception);
      }

      classNode.methods.addAll(arrayList);
      ClassWriter classWriter = new ClassWriter(1);
      classNode.accept(new ClassRemapper(classWriter, new Remapper(589824) {
         @Override
         public String map(String text) {
            String text4 = AccessorLinks.this.targets.get(text);
            return text4 == null ? text : text4;
         }
      }));
      return classWriter.toByteArray();
   }

   boolean references(byte[] bytes) {
      ClassReader classReader = new ClassReader(bytes);

      for (int i = 1; i < classReader.getItemCount(); i++) {
         int item = classReader.getItem(i);
         if (item > 0 && bytes[item - 1] == 1) {
            String text = utf8(bytes, item);
            if (text == null || this.targets.containsKey(text) || this.widenedNames.contains(text)) {
               return true;
            }

            for (int j = text.indexOf(76); j >= 0; j = text.indexOf(76, j + 1)) {
               int index = j + 1;

               while (index < text.length() && text.charAt(index) != ';' && text.charAt(index) != '<') {
                  index++;
               }

               if (index > j + 1 && this.targets.containsKey(text.substring(j + 1, index))) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   private static String utf8(byte[] bytes, int index) {
      int index2 = (bytes[index] & 255) << 8 | bytes[index + 1] & 255;
      int index3 = index + 2 + index2;
      if (index3 > bytes.length) {
         return null;
      }

      char[] characters = new char[index2];
      int index4 = 0;
      int index5 = index + 2;

      while (index5 < index3) {
         int index6 = bytes[index5++] & 255;
         if (index6 < 128) {
            characters[index4++] = (char)index6;
         } else if ((index6 & 224) != 192 || index5 >= index3) {
            if ((index6 & 240) != 224 || index5 + 1 >= index3) {
               return null;
            }

            characters[index4++] = (char)((index6 & 15) << 12 | (bytes[index5] & 63) << 6 | bytes[index5 + 1] & 63);
            index5 += 2;
         } else {
            characters[index4++] = (char)((index6 & 31) << 6 | bytes[index5++] & 63);
         }
      }

      return new String(characters, 0, index4);
   }

   private String widenedOwner(FieldInsnNode fieldInsnNode) throws Exception {
      String text = fieldInsnNode.name + ":" + fieldInsnNode.desc;
      if (!this.widenedSignatures.contains(text)) {
         return null;
      }

      String text2 = fieldInsnNode.owner + ";" + text;
      if (this.widenedFields.contains(text2)) {
         return fieldInsnNode.owner;
      }

      String text3 = this.fieldOwners.get(text2);
      if (text3 == null) {
         text3 = "";

         try {
            Field field = resolveField(Class.forName(fieldInsnNode.owner.replace('/', '.'), false, this.links.game), fieldInsnNode.name, fieldInsnNode.desc);
            String name2 = field.getDeclaringClass().getName().replace('.', '/');
            if (this.widenedFields.contains(name2 + ";" + text)) {
               text3 = name2;
            }
         } catch (ClassNotFoundException | NoSuchFieldException exception) {
         }

         this.fieldOwners.put(text2, text3);
      }

      return text3.isEmpty() ? null : text3;
   }

   private static Field resolveField(Class<?> type, String text, String text2) throws NoSuchFieldException {
      try {
         Field declaredField = type.getDeclaredField(text);
         if (Type.getDescriptor(declaredField.getType()).equals(text2)) {
            return declaredField;
         }
      } catch (NoSuchFieldException exception) {
      }

      for (Class type2 : type.getInterfaces()) {
         try {
            return resolveField(type2, text, text2);
         } catch (NoSuchFieldException exception2) {
         }
      }

      Class superclass = type.getSuperclass();
      if (superclass != null) {
         return resolveField(superclass, text, text2);
      } else {
         throw new NoSuchFieldException(type.getName() + "." + text + ":" + text2);
      }
   }

   private Handle handle(Handle handle, String text, List<MethodNode> list) throws Exception {
      String owner = this.targets.get(handle.getOwner());
      if (owner == null) {
         return handle;
      }

      boolean tag = handle.getTag() == 6;
      String text2 = tag ? handle.getDesc() : SchemaExternalizer.prepend(handle.getDesc(), owner);
      int index = this.links.sourceMethod(owner, handle.getName(), handle.getDesc(), tag);
      String text3 = "raven$accessor$" + list.size();
      MethodNode methodNode = new MethodNode(4106, text3, text2, null, null);
      int index2 = 0;

      for (Type type : Type.getArgumentTypes(text2)) {
         methodNode.instructions.add(new VarInsnNode(type.getOpcode(21), index2));
         index2 += type.getSize();
      }

      methodNode.instructions.add(SchemaExternalizer.dynamic(text2, index));
      methodNode.instructions.add(new InsnNode(Type.getReturnType(text2).getOpcode(172)));
      list.add(methodNode);
      return new Handle(6, text, text3, text2, false);
   }
}
