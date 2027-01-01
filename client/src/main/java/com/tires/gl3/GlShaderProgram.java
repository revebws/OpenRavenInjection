package com.tires.gl3;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

public final class GlShaderProgram {
   private GlShaderProgram() {
   }

   public static int compileProgram(String text, String text2) {
      int index = compileShader(35633, text);

      int index2;
      try {
         index2 = compileShader(35632, text2);
      } catch (RuntimeException | Error exception) {
         GL20.glDeleteShader(index);
         throw exception;
      }

      int index3 = GL20.glCreateProgram();
      if (index3 == 0) {
         GL20.glDeleteShader(index);
         GL20.glDeleteShader(index2);
         throw new IllegalStateException("Failed to create shader program");
      } else {
         GL20.glAttachShader(index3, index);
         GL20.glAttachShader(index3, index2);
         GL20.glLinkProgram(index3);
         GL20.glDeleteShader(index);
         GL20.glDeleteShader(index2);
         int index4 = GL20.glGetProgrami(index3, 35714);
         if (index4 == 0) {
            String text3 = programLog(index3);
            GL20.glDeleteProgram(index3);
            throw new IllegalStateException("Shader link failed: " + text3);
         } else {
            return index3;
         }
      }
   }

   private static int compileShader(int index, String text) {
      int index2 = GL20.glCreateShader(index);
      if (index2 == 0) {
         throw new IllegalStateException("Failed to create shader type " + index);
      } else {
         GL20.glShaderSource(index2, text);
         GL20.glCompileShader(index2);
         int index3 = GL20.glGetShaderi(index2, 35713);
         if (index3 == 0) {
            String text2 = shaderLog(index2);
            GL20.glDeleteShader(index2);
            throw new IllegalStateException("Shader compile failed: " + text2);
         } else {
            return index2;
         }
      }
   }

   private static String programLog(int index) {
      int index2 = GL20.glGetProgrami(index, 35716);
      if (index2 <= 0) {
         return "";
      }

      ByteBuffer byteBuffer = ByteBuffer.allocateDirect(index2);
      IntBuffer intBuffer = IntBuffer.allocate(1);
      GL20.glGetProgramInfoLog(index, intBuffer, byteBuffer);
      return decode(byteBuffer, intBuffer.get(0));
   }

   private static String shaderLog(int index) {
      int index2 = GL20.glGetShaderi(index, 35716);
      if (index2 <= 0) {
         return "";
      }

      ByteBuffer byteBuffer = ByteBuffer.allocateDirect(index2);
      IntBuffer intBuffer = IntBuffer.allocate(1);
      GL20.glGetShaderInfoLog(index, intBuffer, byteBuffer);
      return decode(byteBuffer, intBuffer.get(0));
   }

   private static String decode(ByteBuffer byteBuffer, int index) {
      int index2 = Math.min(index, byteBuffer.capacity());
      byte[] byteValues = new byte[index2];
      ByteBuffer byteBuffer2 = (ByteBuffer)((Buffer)byteBuffer).position(0);
      byteBuffer.get(byteValues);
      return new String(byteValues, StandardCharsets.UTF_8).trim();
   }

   public static void deleteProgram(int index) {
      if (index != 0) {
         GL20.glDeleteProgram(index);
      }

      GL11.glGetError();
   }
}
