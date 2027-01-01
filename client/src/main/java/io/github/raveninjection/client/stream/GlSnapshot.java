package io.github.raveninjection.client.stream;

import java.nio.Buffer;
import java.nio.IntBuffer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ARBFramebufferObject;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

final class GlSnapshot {
   private int matrix;
   private int texture;
   private int program;
   private int read;
   private int draw;
   private int array;
   private int element;
   private int vao;
   private boolean core;
   private boolean arc;
   private Object context;
   private final IntBuffer integer = BufferUtils.createIntBuffer(16);

   void save() {
      this.save(false);
   }

   private int integer(int index) {
      IntBuffer intBuffer = (IntBuffer)((Buffer)this.integer).clear();
      GL11.glGetInteger(index, this.integer);
      return this.integer.get(0);
   }

   void save(boolean flag) {
      this.arc = flag;
      this.context = RenderContext.currentIdentity();
      this.core = !flag && GLContext.getCapabilities().OpenGL30;
      this.matrix = this.integer(2976);
      this.texture = this.integer(34016);
      if (!flag) {
         this.program = this.integer(35725);
         this.read = this.integer(36010);
         this.draw = this.integer(36006);
         this.array = this.integer(34964);
         this.element = this.integer(34965);
         if (this.core) {
            this.vao = this.integer(34229);
         }
      }

      GL11.glPushAttrib(1048575);
      if (!flag) {
         GL11.glPushClientAttrib(3);
      }

      GL11.glMatrixMode(5889);
      GL11.glPushMatrix();
      GL11.glMatrixMode(5888);
      GL11.glPushMatrix();

      for (int i = 0; i < 2; i++) {
         GL13.glActiveTexture(33984 + i);
         GL11.glMatrixMode(5890);
         GL11.glPushMatrix();
      }

      GL13.glActiveTexture(this.texture);
      GL11.glMatrixMode(this.matrix);
   }

   void restore() {
      if (RenderContext.matches(this.context)) {
         for (int unit = 1; unit >= 0; unit--) {
            GL13.glActiveTexture(33984 + unit);
            GL11.glMatrixMode(5890);
            GL11.glPopMatrix();
         }

         GL11.glMatrixMode(5888);
         GL11.glPopMatrix();
         GL11.glMatrixMode(5889);
         GL11.glPopMatrix();
         if (!this.arc) {
            if (this.core) {
               GL30.glBindVertexArray(this.vao);
            }

            GL11.glPopClientAttrib();
            if (this.core) {
               GL30.glBindFramebuffer(36008, this.read);
               GL30.glBindFramebuffer(36009, this.draw);
            } else {
               ARBFramebufferObject.glBindFramebuffer(36008, this.read);
               ARBFramebufferObject.glBindFramebuffer(36009, this.draw);
            }
         }

         GL11.glPopAttrib();
         if (!this.arc) {
            GL15.glBindBuffer(34962, this.array);
            GL15.glBindBuffer(34963, this.element);
            GL20.glUseProgram(this.program);
         }

         GL13.glActiveTexture(this.texture);
         GL11.glMatrixMode(this.matrix);
      }
   }
}
