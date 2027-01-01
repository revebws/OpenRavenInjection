package io.github.raveninjection.agent;

import io.github.raveninjection.asm.ClassReader;
import io.github.raveninjection.asm.ClassVisitor;
import io.github.raveninjection.asm.ClassWriter;
import io.github.raveninjection.asm.Label;
import io.github.raveninjection.asm.MethodVisitor;
import io.github.raveninjection.asm.Type;
import java.awt.image.BufferedImage;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

final class ResourcePackAdapter {
   private ResourcePackAdapter() {
   }

   static byte[] adapt(byte[] bytes, Class<?> type) {
      Method method = null;

      for (Method method2 : type.getDeclaredMethods()) {
         if (method2.getName().equals("getImageDataIfExists")) {
            method = method2;
         }
      }

      if (method == null) {
         return bytes;
      }

      final String returnType = Type.getInternalName(method.getReturnType());
      final String methodDescriptor = Type.getMethodDescriptor(method);

      try {
         Constructor constructor2 = method.getReturnType().getConstructor(BufferedImage.class);
         if (!Modifier.isPublic(constructor2.getModifiers()) || !Modifier.isPublic(method.getReturnType().getModifiers())) {
            throw new IllegalStateException("The resource image constructor is not public");
         }
      } catch (NoSuchMethodException exception) {
         throw new IllegalStateException("The client image format is unsupported", exception);
      }

      final ClassReader classReader = new ClassReader(bytes);
      final ClassWriter classWriter = new ClassWriter(classReader, 3);
      classReader.accept(
         new ClassVisitor(589824, classWriter) {
            @Override
            public void visitEnd() {
               MethodVisitor methodVisitor = classWriter.visitMethod(1, "getImageDataIfExists", methodDescriptor, null, new String[]{"java/io/IOException"});
               methodVisitor.visitCode();
               methodVisitor.visitVarInsn(25, 0);
               methodVisitor.visitVarInsn(25, 1);
               methodVisitor.visitMethodInsn(
                  182, classReader.getClassName(), "imageIfExists", "(" + Type.getArgumentTypes(methodDescriptor)[0].getDescriptor() + ")Ljava/awt/image/BufferedImage;", false
               );
               methodVisitor.visitVarInsn(58, 2);
               methodVisitor.visitVarInsn(25, 2);
               Label label = new Label();
               methodVisitor.visitJumpInsn(199, label);
               methodVisitor.visitInsn(1);
               methodVisitor.visitInsn(176);
               methodVisitor.visitLabel(label);
               methodVisitor.visitTypeInsn(187, returnType);
               methodVisitor.visitInsn(89);
               methodVisitor.visitVarInsn(25, 2);
               methodVisitor.visitMethodInsn(183, returnType, "<init>", "(Ljava/awt/image/BufferedImage;)V", false);
               methodVisitor.visitInsn(176);
               methodVisitor.visitMaxs(0, 0);
               methodVisitor.visitEnd();
               super.visitEnd();
            }
         },
         0
      );
      return classWriter.toByteArray();
   }
}
