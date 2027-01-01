package io.github.raveninjection.agent;

import io.github.raveninjection.asm.Type;
import io.github.raveninjection.asm.tree.AbstractInsnNode;
import io.github.raveninjection.asm.tree.ClassNode;
import io.github.raveninjection.asm.tree.FieldInsnNode;
import io.github.raveninjection.asm.tree.InsnList;
import io.github.raveninjection.asm.tree.InsnNode;
import io.github.raveninjection.asm.tree.JumpInsnNode;
import io.github.raveninjection.asm.tree.LabelNode;
import io.github.raveninjection.asm.tree.MethodInsnNode;
import io.github.raveninjection.asm.tree.MethodNode;
import io.github.raveninjection.asm.tree.TypeInsnNode;
import io.github.raveninjection.asm.tree.VarInsnNode;
import java.util.HashMap;
import java.util.Map;

final class CleanSideEffects {
   private static final String BRIDGE = "io/github/raveninjection/hook/StreamBridge";
   private final String entity;
   private final String counter;
   private final String chunk;
   private final String updates;
   private final ClassNode adapters;
   private final Map<String, String> randomAdapters = new HashMap<>();

   CleanSideEffects(RuntimeNamespace runtimeNamespace, ClassNode classNode) {
      this(
         runtimeNamespace.map("net/minecraft/entity/Entity"),
         runtimeNamespace.mapFieldName("net/minecraft/entity/Entity", "nextEntityID", "I"),
         runtimeNamespace.map("net/minecraft/client/renderer/chunk/RenderChunk"),
         runtimeNamespace.mapFieldName("net/minecraft/client/renderer/chunk/RenderChunk", "renderChunksUpdated", "I"),
         classNode
      );
   }

   CleanSideEffects(String text, String text2, ClassNode classNode) {
      this(text, text2, "net/minecraft/client/renderer/chunk/RenderChunk", "renderChunksUpdated", classNode);
   }

   CleanSideEffects(String text, String text2, String text3, String text4, ClassNode classNode) {
      this.entity = text;
      this.counter = text2;
      this.chunk = text3;
      this.updates = text4;
      this.adapters = classNode;
   }

   int mark(ClassNode classNode) {
      int index = 0;

      for (MethodNode methodNode : classNode.methods) {
         if (!methodNode.name.equals("<clinit>") && (methodNode.access & 1280) == 0) {
            for (AbstractInsnNode abstractInsnNode : methodNode.instructions) {
               if (this.effect(abstractInsnNode)) {
                  methodNode.instructions.insert(new InsnNode(0));
                  index++;
                  break;
               }
            }
         }
      }

      return index;
   }

   private boolean effect(AbstractInsnNode abstractInsnNode) {
      if (abstractInsnNode instanceof FieldInsnNode) {
         return ((FieldInsnNode)abstractInsnNode).desc.equals("I")
            && (
               ((FieldInsnNode)abstractInsnNode).owner.equals(this.entity) && ((FieldInsnNode)abstractInsnNode).name.equals(this.counter) && (((FieldInsnNode)abstractInsnNode).getOpcode() == 178 || ((FieldInsnNode)abstractInsnNode).getOpcode() == 179)
                  || ((FieldInsnNode)abstractInsnNode).owner.equals(this.chunk) && ((FieldInsnNode)abstractInsnNode).name.equals(this.updates) && ((FieldInsnNode)abstractInsnNode).getOpcode() == 179
            );
      } else {
         return !(abstractInsnNode instanceof MethodInsnNode)
            ? false
            : ((MethodInsnNode)abstractInsnNode).owner.equals("java/util/Random") && (!((MethodInsnNode)abstractInsnNode).name.equals("<init>") || ((MethodInsnNode)abstractInsnNode).desc.equals("()V"))
               || ((MethodInsnNode)abstractInsnNode).owner.equals("java/lang/Math") && ((MethodInsnNode)abstractInsnNode).name.equals("random") && ((MethodInsnNode)abstractInsnNode).desc.equals("()D")
               || ((MethodInsnNode)abstractInsnNode).owner.equals("java/util/UUID") && ((MethodInsnNode)abstractInsnNode).name.equals("randomUUID") && ((MethodInsnNode)abstractInsnNode).desc.equals("()Ljava/util/UUID;");
      }
   }

   void rewrite(MethodNode methodNode) {
      for (AbstractInsnNode abstractInsnNode : methodNode.instructions.toArray()) {
         if (abstractInsnNode instanceof TypeInsnNode && abstractInsnNode.getOpcode() == 187 && ((TypeInsnNode)abstractInsnNode).desc.equals("java/util/Random")) {
            AbstractInsnNode abstractInsnNode2 = next(abstractInsnNode);
            AbstractInsnNode constructor = abstractInsnNode2 == null ? null : next(abstractInsnNode2);
            if (abstractInsnNode2 != null
               && abstractInsnNode2.getOpcode() == 89
               && constructor instanceof MethodInsnNode
               && ((MethodInsnNode)constructor).owner.equals("java/util/Random")
               && ((MethodInsnNode)constructor).name.equals("<init>")
               && ((MethodInsnNode)constructor).desc.equals("()V")) {
               methodNode.instructions.remove(abstractInsnNode);
               methodNode.instructions.remove(abstractInsnNode2);
               methodNode.instructions
                  .set(constructor, new MethodInsnNode(184, "io/github/raveninjection/hook/StreamBridge", "newRandom", "()Ljava/util/Random;", false));
            }
         } else if (abstractInsnNode instanceof MethodInsnNode) {
            if (((MethodInsnNode)abstractInsnNode).owner.equals("java/lang/Math") && ((MethodInsnNode)abstractInsnNode).name.equals("random") && ((MethodInsnNode)abstractInsnNode).desc.equals("()D")) {
               ((MethodInsnNode)abstractInsnNode).owner = "io/github/raveninjection/hook/StreamBridge";
               ((MethodInsnNode)abstractInsnNode).name = "mathRandom";
            } else if (((MethodInsnNode)abstractInsnNode).owner.equals("java/util/UUID") && ((MethodInsnNode)abstractInsnNode).name.equals("randomUUID") && ((MethodInsnNode)abstractInsnNode).desc.equals("()Ljava/util/UUID;")) {
               ((MethodInsnNode)abstractInsnNode).owner = "io/github/raveninjection/hook/StreamBridge";
               ((MethodInsnNode)abstractInsnNode).name = "randomUuid";
            } else if (((MethodInsnNode)abstractInsnNode).owner.equals("java/util/Random") && ((MethodInsnNode)abstractInsnNode).getOpcode() == 182 && !((MethodInsnNode)abstractInsnNode).name.equals("<init>")) {
               String text = "(Ljava/util/Random;" + ((MethodInsnNode)abstractInsnNode).desc.substring(1);
               methodNode.instructions.set(((MethodInsnNode)abstractInsnNode), new MethodInsnNode(184, this.adapters.name, this.adapter(((MethodInsnNode)abstractInsnNode)), text, false));
            }
         } else if (abstractInsnNode instanceof FieldInsnNode && this.effect(abstractInsnNode)) {
            FieldInsnNode fieldInsnNode = (FieldInsnNode)abstractInsnNode;
            LabelNode labelNode = new LabelNode();
            LabelNode labelNode2 = new LabelNode();
            InsnList insnList = new InsnList();
            insnList.add(new MethodInsnNode(184, "io/github/raveninjection/hook/StreamBridge", "clean", "()Z", false));
            insnList.add(new JumpInsnNode(153, labelNode));
            if (fieldInsnNode.owner.equals(this.entity) && fieldInsnNode.name.equals(this.counter)) {
               insnList.add(
                  new MethodInsnNode(184, "io/github/raveninjection/hook/StreamBridge", "entityCounter", fieldInsnNode.getOpcode() == 178 ? "()I" : "(I)V", false)
               );
            } else {
               insnList.add(new InsnNode(87));
            }

            insnList.add(new JumpInsnNode(167, labelNode2));
            insnList.add(labelNode);
            insnList.add(new FieldInsnNode(fieldInsnNode.getOpcode(), fieldInsnNode.owner, fieldInsnNode.name, fieldInsnNode.desc));
            insnList.add(labelNode2);
            methodNode.instructions.insertBefore(fieldInsnNode, insnList);
            methodNode.instructions.remove(fieldInsnNode);
         }
      }
   }

   private String adapter(MethodInsnNode methodInsnNode) {
      String text = methodInsnNode.name + methodInsnNode.desc;
      String text2 = this.randomAdapters.get(text);
      if (text2 != null) {
         return text2;
      }

      text2 = "ravenstream$rng$" + this.randomAdapters.size();
      this.randomAdapters.put(text, text2);
      MethodNode methodNode = new MethodNode(9, text2, "(Ljava/util/Random;" + methodInsnNode.desc.substring(1), null, null);
      methodNode.instructions.add(new VarInsnNode(25, 0));
      boolean flag = methodInsnNode.name.equals("setSeed") && methodInsnNode.desc.equals("(J)V");
      if (flag) {
         methodNode.instructions.add(new VarInsnNode(22, 1));
      }

      methodNode.instructions
         .add(
            new MethodInsnNode(
               184,
               "io/github/raveninjection/hook/StreamBridge",
               flag ? "seededRandom" : "random",
               flag ? "(Ljava/util/Random;J)Ljava/util/Random;" : "(Ljava/util/Random;)Ljava/util/Random;",
               false
            )
         );
      int index = 1;

      for (Type type : Type.getArgumentTypes(methodInsnNode.desc)) {
         methodNode.instructions.add(new VarInsnNode(type.getOpcode(21), index));
         index += type.getSize();
      }

      methodNode.instructions.add(new MethodInsnNode(182, methodInsnNode.owner, methodInsnNode.name, methodInsnNode.desc, false));
      methodNode.instructions.add(new InsnNode(Type.getReturnType(methodInsnNode.desc).getOpcode(172)));
      this.adapters.methods.add(methodNode);
      return text2;
   }

   private static AbstractInsnNode next(AbstractInsnNode abstractInsnNode) {
      if (abstractInsnNode == null) {
         return null;
      }

      abstractInsnNode = abstractInsnNode.getNext();

      while (abstractInsnNode != null && abstractInsnNode.getOpcode() < 0) {
         abstractInsnNode = abstractInsnNode.getNext();
      }

      return abstractInsnNode;
   }
}
