package io.github.raveninjection.agent;

import io.github.raveninjection.asm.ClassReader;
import io.github.raveninjection.asm.ClassWriter;
import io.github.raveninjection.asm.Handle;
import io.github.raveninjection.asm.Type;
import io.github.raveninjection.asm.commons.MethodRemapper;
import io.github.raveninjection.asm.commons.Remapper;
import io.github.raveninjection.asm.tree.AbstractInsnNode;
import io.github.raveninjection.asm.tree.ClassNode;
import io.github.raveninjection.asm.tree.FieldInsnNode;
import io.github.raveninjection.asm.tree.FieldNode;
import io.github.raveninjection.asm.tree.FrameNode;
import io.github.raveninjection.asm.tree.InsnNode;
import io.github.raveninjection.asm.tree.InvokeDynamicInsnNode;
import io.github.raveninjection.asm.tree.JumpInsnNode;
import io.github.raveninjection.asm.tree.LabelNode;
import io.github.raveninjection.asm.tree.LdcInsnNode;
import io.github.raveninjection.asm.tree.MethodInsnNode;
import io.github.raveninjection.asm.tree.MethodNode;
import io.github.raveninjection.asm.tree.TryCatchBlockNode;
import io.github.raveninjection.asm.tree.TypeInsnNode;
import io.github.raveninjection.asm.tree.VarInsnNode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;

final class SchemaExternalizer {
   private static final Handle BOOTSTRAP = new Handle(
      6,
      "io/github/raveninjection/hook/LinkBridge",
      "bootstrap",
      "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;I)Ljava/lang/invoke/CallSite;",
      false
   );
   final byte[] host;
   final String companionName;
   final byte[] companion;
   final String gameCompanionName;
   final byte[] gameCompanion;
   String stateName;
   byte[] stateBytes;
   String staticInitializer;
   final int movedMethods;
   final int cleanMethods;
   private final ClassNode original;
   private final ClassNode transformed;
   private final ClassNode helper;
   private final ClassNode gameHelper;
   private final MethodLinks links;
   private final CleanSideEffects sideEffects;
   private final Map<String, MethodNode> extra = new HashMap<>();
   private final Map<String, Integer> hookIds = new HashMap<>();
   private final Map<String, String> helperMethods = new HashMap<>();
   private final Map<String, String> helperOwners = new HashMap<>();
   private final Set<String> stateFields = new HashSet<>();
   private final Set<String> hostMethods = new HashSet<>();
   private final Map<String, MethodNode> constructors = new HashMap<>();

   SchemaExternalizer(byte[] bytes, ClassNode classNode, MethodLinks methodLinks) throws Exception {
      this(bytes, classNode, methodLinks, Collections.emptyList());
   }

   SchemaExternalizer(byte[] bytes, ClassNode classNode, MethodLinks methodLinks, List<ClassNode> list) throws Exception {
      this(bytes, classNode, methodLinks, list, false);
   }

   SchemaExternalizer(byte[] bytes, ClassNode classNode, MethodLinks methodLinks, List<ClassNode> list, boolean flag) throws Exception {
      this.links = methodLinks;
      this.original = WeavePlan.node(bytes);
      this.transformed = classNode;
      this.companionName = this.original.name + "$$Raven$" + UUID.randomUUID().toString().replace("-", "");
      this.helper = new ClassNode();
      this.helper.version = Math.max(52, classNode.version);
      this.helper.access = 49;
      this.helper.name = this.companionName;
      this.helper.superName = "java/lang/Object";
      this.helper.sourceFile = this.original.sourceFile == null ? "RavenInjected.java" : this.original.sourceFile;
      this.gameCompanionName = this.companionName + "$Game";
      this.gameHelper = new ClassNode();
      this.gameHelper.version = this.helper.version;
      this.gameHelper.access = this.helper.access;
      this.gameHelper.name = this.gameCompanionName;
      this.gameHelper.superName = this.helper.superName;
      this.gameHelper.sourceFile = this.helper.sourceFile;
      this.sideEffects = flag ? new CleanSideEffects(methodLinks.payload.names(), this.gameHelper) : null;
      HashSet hashSet = new HashSet();

      for (FieldNode fieldNode : this.original.fields) {
         hashSet.add(fieldNode.name + ":" + fieldNode.desc);
      }

      ClassNode classNode2 = new ClassNode();
      classNode2.version = 52;
      classNode2.access = 49;
      classNode2.name = this.companionName + "$State";
      classNode2.superName = "java/lang/Object";

      for (FieldNode fieldNode2 : classNode.fields) {
         if (!hashSet.contains(fieldNode2.name + ":" + fieldNode2.desc)) {
            this.stateFields.add(fieldNode2.name + ":" + fieldNode2.desc);
            classNode2.fields.add(new FieldNode(1 | fieldNode2.access & 72, fieldNode2.name, fieldNode2.desc, null, fieldNode2.value));
         }
      }

      ArrayList<MethodNode> arrayList = new ArrayList<>();
      if (!this.stateFields.isEmpty()) {
         MethodNode methodNode = new MethodNode(1, "<init>", "()V", null, null);
         methodNode.instructions.add(new VarInsnNode(25, 0));
         methodNode.instructions.add(new MethodInsnNode(183, "java/lang/Object", "<init>", "()V", false));
         methodNode.instructions.add(new InsnNode(177));
         classNode2.methods.add(methodNode);
         this.stateName = classNode2.name;
         this.stateBytes = WeavePlan.bytes(classNode2);
         MethodNode methodNode2 = new MethodNode(9, "initializeState", "(L" + this.original.name + ";)V", null, null);
         MethodNode methodNode3 = new MethodNode(9, "initializeStatics", "()V", null, null);

         for (final ClassNode classNode3 : list) {
            for (MethodNode methodNode4 : classNode3.methods) {
               if (methodNode4.name.equals("<init>") || methodNode4.name.equals("<clinit>")) {
                  boolean flag2 = false;

                  for (AbstractInsnNode abstractInsnNode : methodNode4.instructions) {
                     if (abstractInsnNode instanceof FieldInsnNode && ((FieldInsnNode)abstractInsnNode).owner.equals(classNode3.name) && this.stateFields.contains(((FieldInsnNode)abstractInsnNode).name + ":" + ((FieldInsnNode)abstractInsnNode).desc)) {
                        flag2 = true;
                     }
                  }

                  if (flag2) {
                     MethodNode methodNode5 = methodNode4.name.equals("<init>") ? constructorTail(methodNode4, classNode3.name, classNode3.superName) : cloneMethod(methodNode4);
                     MethodNode methodNode6 = new MethodNode();
                     methodNode5.accept(new MethodRemapper(methodNode6, new Remapper(589824) {
                        @Override
                        public String map(String text) {
                           return text.equals(classNode3.name) ? SchemaExternalizer.this.original.name : text;
                        }
                     }));
                     MethodNode methodNode7 = methodNode4.name.equals("<init>") ? methodNode2 : methodNode3;

                     for (AbstractInsnNode abstractInsnNode2 : methodNode6.instructions.toArray()) {
                        if (abstractInsnNode2.getOpcode() == 177 || abstractInsnNode2 instanceof FrameNode) {
                           methodNode6.instructions.remove(abstractInsnNode2);
                        }
                     }

                     methodNode7.instructions.add(methodNode6.instructions);
                  }
               }
            }
         }

         String text2 = null;
         if (methodNode2.instructions.size() != 0) {
            methodNode2.instructions.add(new InsnNode(177));
            arrayList.add(methodNode2);
            text2 = methodNode2.name;
         }

         if (methodNode3.instructions.size() != 0) {
            methodNode3.instructions.add(new InsnNode(177));
            arrayList.add(methodNode3);
            this.staticInitializer = methodNode3.name;
         }

         methodLinks.state(this.original.name, this.stateName, this.companionName, text2);
      }

      HashMap hashMap = new HashMap();

      for (MethodNode methodNode8 : this.original.methods) {
         String text3 = methodNode8.name + methodNode8.desc;
         hashMap.put(text3, methodNode8);
         this.hostMethods.add(text3);
      }

      int index = 0;

      for (MethodNode methodNode9 : classNode.methods) {
         MethodNode methodNode10 = (MethodNode)hashMap.get(methodNode9.name + methodNode9.desc);
         if ((methodNode10 == null || !Arrays.equals(fingerprint(methodNode10), fingerprint(methodNode9))) && !methodNode9.name.equals("<clinit>")) {
            MethodNode methodNode11 = methodNode9;
            if (methodNode9.name.equals("<init>")) {
               if (methodNode10 == null) {
                  throw new IllegalStateException("A source mixin added a constructor: " + this.original.name);
               }

               methodNode11 = constructorTail(methodNode9, this.original.name, this.original.superName);
               this.constructors.put(methodNode9.desc, cloneMethod(methodNode9));
            }

            if ((methodNode9.access & 1280) == 0) {
               String text4 = methodNode9.name + methodNode9.desc;
               String text5 = "body" + index++;
               String text6 = staticDescriptor(this.original.name, methodNode9.desc, methodNode9.access);
               String text7 = ownsReferences(methodNode11) ? this.companionName : this.gameCompanionName;
               this.helperMethods.put(text4, text5);
               this.helperOwners.put(text4, text7);
               this.hookIds.put(text4, methodLinks.companion(text7, text5, text6));
               if (methodNode10 == null) {
                  methodLinks.sourceMethod(this.original.name, methodNode9.name, methodNode9.desc, this.hookIds.get(text4));
               }

               this.extra.put(text4, methodNode11);
            }
         }
      }

      for (Entry entry : this.extra.entrySet()) {
         MethodNode value2 = cloneMethod((MethodNode)entry.getValue());
         value2.name = this.helperMethods.get(entry.getKey());
         value2.desc = staticDescriptor(this.original.name, value2.desc, value2.access);
         value2.access = 9;
         value2.signature = null;
         value2.visibleAnnotations = null;
         value2.invisibleAnnotations = null;
         ClassNode key = this.helperOwners.get(entry.getKey()).equals(this.companionName) ? this.helper : this.gameHelper;
         this.rewrite(value2, key);
         key.methods.add(value2);
      }

      for (MethodNode methodNode12 : arrayList) {
         this.rewrite(methodNode12, this.helper);
         this.helper.methods.add(methodNode12);
      }

      int index2 = 0;

      for (MethodNode methodNode13 : this.original.methods) {
         Integer integer = this.hookIds.get(methodNode13.name + methodNode13.desc);
         if (integer != null) {
            if (methodNode13.name.equals("<init>")) {
               this.constructorWrapper(methodNode13, this.constructors.get(methodNode13.desc), integer);
            } else {
               MethodNode methodNode14 = flag && !this.presentationBoundary(this.extra.get(methodNode13.name + methodNode13.desc)) ? cloneMethod(methodNode13) : null;
               this.wrapper(methodNode13, integer, this.original.name);
               if (methodNode14 != null) {
                  methodNode14.name = "clean" + index2++;
                  methodNode14.desc = staticDescriptor(this.original.name, methodNode14.desc, methodNode14.access);
                  methodNode14.access = 9;
                  methodNode14.signature = null;
                  methodNode14.visibleAnnotations = null;
                  methodNode14.invisibleAnnotations = null;
                  this.rewrite(methodNode14, this.gameHelper);
                  this.gameHelper.methods.add(methodNode14);
                  this.cleanWrapper(methodNode13, methodNode14.name, methodNode14.desc);
               }
            }
         }
      }

      this.cleanMethods = index2;
      this.movedMethods = this.extra.size();
      if (this.original.version >= 51) {
         this.original.version = Math.max(52, this.original.version);
      }

      this.host = WeavePlan.bytes(this.original);
      this.companion = this.writeCompanion(this.helper);
      this.gameCompanion = this.writeCompanion(this.gameHelper);
   }

   private void cleanWrapper(MethodNode methodNode, String text, String text2) {
      MethodNode methodNode2 = new MethodNode();
      LabelNode labelNode = new LabelNode();
      methodNode2.instructions.add(new MethodInsnNode(184, "io/github/raveninjection/hook/StreamBridge", "clean", "()Z", false));
      methodNode2.instructions.add(new JumpInsnNode(153, labelNode));
      int index = 0;
      if ((methodNode.access & 8) == 0) {
         methodNode2.instructions.add(new VarInsnNode(25, index++));
      }

      loadArguments(methodNode2, methodNode.desc, index);
      methodNode2.instructions.add(new MethodInsnNode(184, this.gameCompanionName, text, text2, false));
      methodNode2.instructions.add(new InsnNode(Type.getReturnType(methodNode.desc).getOpcode(172)));
      methodNode2.instructions.add(labelNode);
      if (this.original.version >= 50) {
         methodNode2.instructions.add(new FrameNode(3, 0, null, 0, null));
      }

      methodNode.instructions.insert(methodNode2.instructions);
   }

   private boolean presentationBoundary(MethodNode methodNode) {
      for (AbstractInsnNode abstractInsnNode : methodNode.instructions) {
         if (abstractInsnNode instanceof MethodInsnNode) {
            if (streamBoundary(((MethodInsnNode)abstractInsnNode))) {
               return true;
            }

            MethodNode methodNode2 = ((MethodInsnNode)abstractInsnNode).owner.equals(this.original.name) ? this.extra.get(((MethodInsnNode)abstractInsnNode).name + ((MethodInsnNode)abstractInsnNode).desc) : null;
            if (methodNode2 != null && methodNode2 != methodNode) {
               for (AbstractInsnNode abstractInsnNode2 : methodNode2.instructions) {
                  if (abstractInsnNode2 instanceof MethodInsnNode && streamBoundary(((MethodInsnNode)abstractInsnNode2))) {
                     return true;
                  }
               }
            }
         }
      }

      return false;
   }

   private static boolean streamBoundary(MethodInsnNode methodInsnNode) {
      return methodInsnNode.owner.equals("io/github/raveninjection/client/stream/StreamRenderer") && methodInsnNode.name.equals("beforeSwap")
         || methodInsnNode.owner.equals("io/github/raveninjection/client/stream/CleanWorldView") && methodInsnNode.name.equals("stopIfOwned")
         || methodInsnNode.owner.equals("io/github/raveninjection/hook/StreamBridge") && methodInsnNode.name.equals("clean");
   }

   private byte[] writeCompanion(ClassNode classNode) {
      ClassWriter classWriter = frameWriter(this.links.payload);
      classNode.accept(classWriter);
      byte[] byteValues = classWriter.toByteArray();
      ClassNode classNode2 = new ClassNode();
      new ClassReader(byteValues).accept(classNode2, 4);

      for (MethodNode methodNode : classNode2.methods) {
         int index = 0;

         for (Type type : Type.getArgumentTypes(methodNode.desc)) {
            index += type.getSize();
         }

         if (index > methodNode.maxLocals) {
            throw new IllegalStateException(
               "Invalid companion locals: "
                  + methodNode.name
                  + methodNode.desc
                  + " requires "
                  + index
                  + " but has "
                  + methodNode.maxLocals
                  + ", instructions="
                  + methodNode.instructions.size()
            );
         }
      }

      return byteValues;
   }

   static byte[] rebuildFrames(byte[] bytes, ClassLoader classLoader) {
      ClassWriter classWriter = frameWriter(classLoader);
      new ClassReader(bytes).accept(classWriter, 4);
      return classWriter.toByteArray();
   }

   private static ClassWriter frameWriter(final ClassLoader classLoader) {
      return new ClassWriter(3) {
         @Override
         protected String getCommonSuperClass(String text, String text2) {
            try {
               Class type = Class.forName(text.replace('/', '.'), false, classLoader);
               Class type2 = Class.forName(text2.replace('/', '.'), false, classLoader);
               if (type.isAssignableFrom(type2)) {
                  return text;
               }

               if (type2.isAssignableFrom(type)) {
                  return text2;
               }

               if (!type.isInterface() && !type2.isInterface()) {
                  do {
                     type = type.getSuperclass();
                  } while (!type.isAssignableFrom(type2));

                  return Type.getInternalName(type);
               } else {
                  return "java/lang/Object";
               }
            } catch (ClassNotFoundException exception) {
               throw new IllegalStateException("Could not resolve frame types: " + text + ", " + text2, exception);
            }
         }
      };
   }

   private void rewrite(MethodNode methodNode, ClassNode classNode) throws Exception {
      if (this.sideEffects != null) {
         this.sideEffects.rewrite(methodNode);
      }

      for (AbstractInsnNode abstractInsnNode : methodNode.instructions.toArray()) {
         if (abstractInsnNode instanceof MethodInsnNode) {
            String text = ((MethodInsnNode)abstractInsnNode).name + ((MethodInsnNode)abstractInsnNode).desc;
            Integer integer = ((MethodInsnNode)abstractInsnNode).owner.equals(this.original.name) && !this.hostMethods.contains(text) ? this.hookIds.get(text) : null;
            String opcode = ((MethodInsnNode)abstractInsnNode).getOpcode() == 184 ? ((MethodInsnNode)abstractInsnNode).desc : prepend(((MethodInsnNode)abstractInsnNode).desc, ((MethodInsnNode)abstractInsnNode).owner);
            if (integer != null) {
               methodNode.instructions.set(((MethodInsnNode)abstractInsnNode), dynamic(opcode, integer));
            } else if (!((MethodInsnNode)abstractInsnNode).name.equals("<init>") && this.needsAccess(((MethodInsnNode)abstractInsnNode).owner, ((MethodInsnNode)abstractInsnNode).name, ((MethodInsnNode)abstractInsnNode).desc, ((MethodInsnNode)abstractInsnNode).getOpcode())) {
               if (((MethodInsnNode)abstractInsnNode).getOpcode() == 183) {
                  opcode = prepend(((MethodInsnNode)abstractInsnNode).desc, this.original.name);
               }

               methodNode.instructions
                  .set(((MethodInsnNode)abstractInsnNode), dynamic(opcode, this.links.member(((MethodInsnNode)abstractInsnNode).getOpcode(), ((MethodInsnNode)abstractInsnNode).owner, ((MethodInsnNode)abstractInsnNode).name, ((MethodInsnNode)abstractInsnNode).desc, this.original.name)));
            }
         } else if (!(abstractInsnNode instanceof FieldInsnNode)) {
            if (abstractInsnNode instanceof InvokeDynamicInsnNode) {
               ((InvokeDynamicInsnNode)abstractInsnNode).bsm = this.rewriteHandle(((InvokeDynamicInsnNode)abstractInsnNode).bsm, classNode);

               for (int i = 0; i < ((InvokeDynamicInsnNode)abstractInsnNode).bsmArgs.length; i++) {
                  if (((InvokeDynamicInsnNode)abstractInsnNode).bsmArgs[i] instanceof Handle) {
                     ((InvokeDynamicInsnNode)abstractInsnNode).bsmArgs[i] = this.rewriteHandle((Handle)((InvokeDynamicInsnNode)abstractInsnNode).bsmArgs[i], classNode);
                  }
               }
            } else if (abstractInsnNode instanceof LdcInsnNode && ((LdcInsnNode)abstractInsnNode).cst instanceof Handle) {
               ((LdcInsnNode)abstractInsnNode).cst = this.rewriteHandle((Handle)((LdcInsnNode)abstractInsnNode).cst, classNode);
            }
         } else {
            boolean flag = ((FieldInsnNode)abstractInsnNode).owner.equals(this.original.name) && this.stateFields.contains(((FieldInsnNode)abstractInsnNode).name + ":" + ((FieldInsnNode)abstractInsnNode).desc);
            if (flag || this.needsAccess(((FieldInsnNode)abstractInsnNode).owner, ((FieldInsnNode)abstractInsnNode).name, ((FieldInsnNode)abstractInsnNode).desc, ((FieldInsnNode)abstractInsnNode).getOpcode())) {
               String opcode2 = ((FieldInsnNode)abstractInsnNode).getOpcode() == 180
                  ? "(L" + ((FieldInsnNode)abstractInsnNode).owner + ";)" + ((FieldInsnNode)abstractInsnNode).desc
                  : (
                     ((FieldInsnNode)abstractInsnNode).getOpcode() == 181
                        ? "(L" + ((FieldInsnNode)abstractInsnNode).owner + ";" + ((FieldInsnNode)abstractInsnNode).desc + ")V"
                        : (((FieldInsnNode)abstractInsnNode).getOpcode() == 178 ? "()" + ((FieldInsnNode)abstractInsnNode).desc : "(" + ((FieldInsnNode)abstractInsnNode).desc + ")V")
                  );
               methodNode.instructions
                  .set(
                     ((FieldInsnNode)abstractInsnNode),
                     dynamic(
                        opcode2,
                        flag
                           ? this.links.stateField(((FieldInsnNode)abstractInsnNode).getOpcode(), ((FieldInsnNode)abstractInsnNode).owner, ((FieldInsnNode)abstractInsnNode).name)
                           : this.links.member(((FieldInsnNode)abstractInsnNode).getOpcode(), ((FieldInsnNode)abstractInsnNode).owner, ((FieldInsnNode)abstractInsnNode).name, ((FieldInsnNode)abstractInsnNode).desc, this.original.name)
                     )
                  );
            }
         }
      }
   }

   private Handle rewriteHandle(Handle handle, ClassNode classNode) throws Exception {
      String name2 = handle.getName() + handle.getDesc();
      String owner = handle.getOwner().equals(this.original.name) && !this.hostMethods.contains(name2) ? this.helperMethods.get(name2) : null;
      if (owner != null) {
         MethodNode methodNode = this.extra.get(name2);
         String text = staticDescriptor(this.original.name, methodNode.desc, methodNode.access);
         String text2 = this.helperOwners.get(name2);
         return text2.equals(this.companionName) && classNode == this.gameHelper
            ? this.shim(classNode, text, this.hookIds.get(name2))
            : new Handle(6, text2, owner, text, false);
      }

      short shortValue;
      switch (handle.getTag()) {
         case 5:
            shortValue = 182;
            break;
         case 6:
            shortValue = 184;
            break;
         case 7:
            shortValue = 183;
            break;
         case 8:
         default:
            return handle;
         case 9:
            shortValue = 185;
      }

      if (!this.needsAccess(handle.getOwner(), handle.getName(), handle.getDesc(), shortValue)) {
         return handle;
      }

      String text3 = shortValue == 184 ? handle.getDesc() : prepend(handle.getDesc(), shortValue == 183 ? this.original.name : handle.getOwner());
      return this.shim(classNode, text3, this.links.member(shortValue, handle.getOwner(), handle.getName(), handle.getDesc(), this.original.name));
   }

   private Handle shim(ClassNode classNode, String text, int index) {
      String text2 = "access" + classNode.methods.size();
      MethodNode methodNode = new MethodNode(9, text2, text, null, null);
      loadArguments(methodNode, text, 0);
      methodNode.instructions.add(dynamic(text, index));
      methodNode.instructions.add(new InsnNode(Type.getReturnType(text).getOpcode(172)));
      classNode.methods.add(methodNode);
      return new Handle(6, classNode.name, text2, text, false);
   }

   private static boolean ownsReferences(MethodNode methodNode) {
      if (own(methodNode.desc)) {
         return true;
      }

      for (AbstractInsnNode abstractInsnNode : methodNode.instructions) {
         if (abstractInsnNode instanceof MethodInsnNode) {
            if (own(((MethodInsnNode)abstractInsnNode).owner) || own(((MethodInsnNode)abstractInsnNode).desc)) {
               return true;
            }
         } else if (abstractInsnNode instanceof FieldInsnNode) {
            if (own(((FieldInsnNode)abstractInsnNode).owner) || own(((FieldInsnNode)abstractInsnNode).desc)) {
               return true;
            }
         } else {
            if (abstractInsnNode instanceof TypeInsnNode && own(((TypeInsnNode)abstractInsnNode).desc)) {
               return true;
            }

            if (abstractInsnNode instanceof LdcInsnNode && own(String.valueOf(((LdcInsnNode)abstractInsnNode).cst))) {
               return true;
            }

            if (abstractInsnNode instanceof InvokeDynamicInsnNode) {
               if (own(((InvokeDynamicInsnNode)abstractInsnNode).desc) || own(((InvokeDynamicInsnNode)abstractInsnNode).bsm.toString())) {
                  return true;
               }

               for (Object object : ((InvokeDynamicInsnNode)abstractInsnNode).bsmArgs) {
                  if (own(String.valueOf(object))) {
                     return true;
                  }
               }
            }
         }
      }

      return false;
   }

   private static boolean own(String text) {
      return text.contains("keystrokesmod/")
         || text.contains("io/github/raveninjection/client/")
         || text.contains("io/github/raveninjection/jvmdg/")
         || text.contains("com/tires/");
   }

   private boolean needsAccess(String text, String text2, String text3, int index) throws Exception {
      return this.links.needsAccess(text, text2, text3, index);
   }

   static InvokeDynamicInsnNode dynamic(String text, int index) {
      return new InvokeDynamicInsnNode("raven", text, BOOTSTRAP, index);
   }

   static String prepend(String text, String text2) {
      return "(L" + text2 + ";" + text.substring(1);
   }

   static String staticDescriptor(String text, String text2, int index) {
      return (index & 8) == 0 ? prepend(text2, text) : text2;
   }

   private static MethodNode constructorTail(MethodNode methodNode, String text, String text2) {
      MethodNode methodNode2 = cloneMethod(methodNode);
      boolean flag = false;

      for (AbstractInsnNode abstractInsnNode : methodNode2.instructions.toArray()) {
         methodNode2.instructions.remove(abstractInsnNode);
         if (abstractInsnNode instanceof MethodInsnNode
            && ((MethodInsnNode)abstractInsnNode).getOpcode() == 183
            && ((MethodInsnNode)abstractInsnNode).name.equals("<init>")
            && (((MethodInsnNode)abstractInsnNode).owner.equals(text) || ((MethodInsnNode)abstractInsnNode).owner.equals(text2))) {
            flag = true;
            break;
         }
      }

      if (!flag) {
         throw new IllegalStateException("A constructor initialization point was not found: " + text + methodNode.desc);
      }

      HashSet hashSet = new HashSet();

      for (AbstractInsnNode abstractInsnNode2 : methodNode2.instructions) {
         if (abstractInsnNode2 instanceof LabelNode) {
            hashSet.add((LabelNode)abstractInsnNode2);
         }
      }

      for (TryCatchBlockNode tryCatchBlockNode : methodNode2.tryCatchBlocks) {
         if (!hashSet.contains(tryCatchBlockNode.start) || !hashSet.contains(tryCatchBlockNode.end) || !hashSet.contains(tryCatchBlockNode.handler)) {
            throw new IllegalStateException("A constructor handler crosses initialization: " + text);
         }
      }

      methodNode2.localVariables = null;
      methodNode2.visibleLocalVariableAnnotations = null;
      methodNode2.invisibleLocalVariableAnnotations = null;
      return methodNode2;
   }

   private void constructorWrapper(MethodNode methodNode, MethodNode methodNode2, int index) {
      MethodNode methodNode3 = cloneMethod(methodNode2);
      boolean flag = false;

      for (AbstractInsnNode abstractInsnNode : methodNode3.instructions.toArray()) {
         if (flag) {
            methodNode3.instructions.remove(abstractInsnNode);
         } else if (abstractInsnNode instanceof MethodInsnNode
            && ((MethodInsnNode)abstractInsnNode).getOpcode() == 183
            && ((MethodInsnNode)abstractInsnNode).name.equals("<init>")
            && (((MethodInsnNode)abstractInsnNode).owner.equals(this.original.name) || ((MethodInsnNode)abstractInsnNode).owner.equals(this.original.superName))) {
            flag = true;
         }
      }

      this.wrapper(methodNode, index, this.original.name);
      methodNode.instructions.insert(methodNode3.instructions);
   }

   private static MethodNode cloneMethod(MethodNode methodNode) {
      MethodNode methodNode2 = new MethodNode(methodNode.access, methodNode.name, methodNode.desc, methodNode.signature, methodNode.exceptions.toArray(new String[0]));
      methodNode.accept(methodNode2);

      for (AbstractInsnNode abstractInsnNode : methodNode2.instructions) {
         if (abstractInsnNode instanceof InvokeDynamicInsnNode) {
            ((InvokeDynamicInsnNode)abstractInsnNode).bsmArgs = (Object[])((InvokeDynamicInsnNode)abstractInsnNode).bsmArgs.clone();
         }
      }

      return methodNode2;
   }

   static byte[] fingerprint(MethodNode methodNode) {
      ClassWriter classWriter = new ClassWriter(0);
      classWriter.visit(52, 1, "RavenMethod", null, "java/lang/Object", null);
      MethodNode methodNode2 = cloneMethod(methodNode);
      methodNode2.visibleAnnotations = null;
      methodNode2.invisibleAnnotations = null;
      methodNode2.visibleTypeAnnotations = null;
      methodNode2.invisibleTypeAnnotations = null;
      methodNode2.visibleParameterAnnotations = null;
      methodNode2.invisibleParameterAnnotations = null;
      methodNode2.annotationDefault = null;
      methodNode2.attrs = null;
      methodNode2.parameters = null;
      methodNode2.accept(classWriter);
      classWriter.visitEnd();
      return classWriter.toByteArray();
   }

   private void wrapper(MethodNode methodNode, int index, String text) {
      methodNode.instructions.clear();
      methodNode.tryCatchBlocks.clear();
      methodNode.localVariables = null;
      methodNode.visibleLocalVariableAnnotations = null;
      methodNode.invisibleLocalVariableAnnotations = null;
      int index2 = 0;
      if ((methodNode.access & 8) == 0) {
         methodNode.instructions.add(new VarInsnNode(25, index2++));
      }

      index2 = loadArguments(methodNode, methodNode.desc, index2);
      String text2 = staticDescriptor(text, methodNode.desc, methodNode.access);
      if (this.original.version < 51) {
         String text3 = "link" + index;
         MethodNode methodNode2 = new MethodNode(9, text3, text2, null, null);
         methodNode2.maxLocals = loadArguments(methodNode2, text2, 0);
         methodNode2.maxStack = methodNode2.maxLocals + 2;
         methodNode2.instructions.add(dynamic(text2, index));
         methodNode2.instructions.add(new InsnNode(Type.getReturnType(text2).getOpcode(172)));
         this.gameHelper.methods.add(methodNode2);
         methodNode.instructions.add(new MethodInsnNode(184, this.gameCompanionName, text3, text2, false));
      } else {
         methodNode.instructions.add(dynamic(text2, index));
      }

      methodNode.instructions.add(new InsnNode(Type.getReturnType(methodNode.desc).getOpcode(172)));
      methodNode.maxLocals = index2;
      methodNode.maxStack = index2 + 2;
   }

   private static int loadArguments(MethodNode methodNode, String text, int index) {
      for (Type type : Type.getArgumentTypes(text)) {
         methodNode.instructions.add(new VarInsnNode(type.getOpcode(21), index));
         index += type.getSize();
      }

      return index;
   }
}
