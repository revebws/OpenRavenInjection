package com.tires.gl3;

import com.tires.RenderAPI;
import com.tires.RenderEngine;
import com.tires.logging.TiresLog;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.HashSet;
import java.util.Set;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

public class GL3RenderEngine implements RenderEngine {
   private static final String VERTEX_SHADER = "#version 330 core\nlayout(location = 0) in vec2 aPos;\nvoid main() { gl_Position = vec4(aPos, 0.0, 1.0); }\n";
   private static final String FRAGMENT_SHADER = "#version 330 core\nout vec4 fragColor;\nvoid main() { fragColor = vec4(1.0, 0.25, 0.6, 1.0); }\n";
   private int width;
   private int height;
   private boolean initialized;
   private float clearR;
   private float clearG;
   private float clearB;
   private float clearA = 1.0F;
   private int program;
   private int vertexArray;
   private int vertexBuffer;
   private boolean triangleReady;
   private long framesRendered;
   private final Set<String> reportedErrors = new HashSet<>();
   private boolean stateSaved;
   private boolean savedDepthTest;
   private int savedDepthFunction;
   private boolean savedDepthMask;
   private boolean savedBlend;
   private int savedBlendSrcRgb;
   private int savedBlendDstRgb;
   private int savedBlendSrcAlpha;
   private int savedBlendDstAlpha;
   private boolean savedCullFace;
   private int savedCullFaceMode;
   private int savedFrontFace;

   public GL3RenderEngine(int index, int index2) {
      this.width = index;
      this.height = index2;
   }

   @Override
   public RenderAPI api() {
      return RenderAPI.OPENGL;
   }

   @Override
   public void init() {
      if (!this.initialized) {
         tryCreateCapabilities();
         GL11.glClearColor(this.clearR, this.clearG, this.clearB, this.clearA);
         GL11.glViewport(0, 0, Math.max(this.width, 0), Math.max(this.height, 0));
         this.logGLError("GL3RenderEngine.init");
         this.buildTriangle();
         this.initialized = true;
         String text = GL11.glGetString(7938);
         TiresLog.info(
            "OpenGL engine ready ("
               + this.width
               + "x"
               + this.height
               + ", version: "
               + (text == null ? "unknown" : text)
               + ", demo triangle: "
               + (this.triangleReady ? "ready" : "none")
               + ")"
         );
      }
   }

   private static void tryCreateCapabilities() {
      try {
         Class.forName("org.lwjgl.opengl.GL").getMethod("createCapabilities").invoke(null);
      } catch (Throwable exception) {
      }
   }

   private void buildTriangle() {
      try {
         this.program = GlShaderProgram.compileProgram(
            "#version 330 core\nlayout(location = 0) in vec2 aPos;\nvoid main() { gl_Position = vec4(aPos, 0.0, 1.0); }\n",
            "#version 330 core\nout vec4 fragColor;\nvoid main() { fragColor = vec4(1.0, 0.25, 0.6, 1.0); }\n"
         );
         this.vertexArray = GL30.glGenVertexArrays();
         GL30.glBindVertexArray(this.vertexArray);
         float[] values = new float[]{-0.5F, -0.5F, 0.5F, -0.5F, 0.0F, 0.5F};
         ByteBuffer byteBuffer = ByteBuffer.allocateDirect(values.length * 4).order(ByteOrder.nativeOrder());
         FloatBuffer floatBuffer = byteBuffer.asFloatBuffer();
         FloatBuffer floatBuffer2 = (FloatBuffer)((Buffer)floatBuffer.put(values)).flip();
         this.vertexBuffer = GL15.glGenBuffers();
         GL15.glBindBuffer(34962, this.vertexBuffer);
         GL15.glBufferData(34962, floatBuffer, 35044);
         GL20.glVertexAttribPointer(0, 2, 5126, false, 0, 0L);
         GL20.glEnableVertexAttribArray(0);
         GL15.glBindBuffer(34962, 0);
         GL30.glBindVertexArray(0);
         this.triangleReady = true;
         this.logGLError("GL3RenderEngine.buildTriangle");
      } catch (Throwable exception) {
         this.triangleReady = false;
         TiresLog.error("The OpenGL demo triangle could not be prepared", exception);
         if (this.vertexBuffer != 0) {
            GL15.glDeleteBuffers(this.vertexBuffer);
            this.vertexBuffer = 0;
         }

         if (this.vertexArray != 0) {
            GL30.glDeleteVertexArrays(this.vertexArray);
            this.vertexArray = 0;
         }

         GlShaderProgram.deleteProgram(this.program);
         this.program = 0;
      }
   }

   private void logGLError(String text) {
      int index;
      while ((index = GL11.glGetError()) != 0) {
         String text2 = text + ":" + index;
         if (this.reportedErrors.add(text2)) {
            TiresLog.warn("OpenGL error 0x" + Integer.toHexString(index) + " @ " + text);
         }
      }
   }

   private void captureState() {
      if (!this.stateSaved) {
         this.savedDepthTest = GL11.glIsEnabled(2929);
         this.savedDepthFunction = GL11.glGetInteger(2932);
         this.savedDepthMask = GL11.glGetBoolean(2930);
         this.savedBlend = GL11.glIsEnabled(3042);
         this.savedBlendSrcRgb = GL11.glGetInteger(32969);
         this.savedBlendDstRgb = GL11.glGetInteger(32968);
         this.savedBlendSrcAlpha = GL11.glGetInteger(32971);
         this.savedBlendDstAlpha = GL11.glGetInteger(32970);
         this.savedCullFace = GL11.glIsEnabled(2884);
         this.savedCullFaceMode = GL11.glGetInteger(2885);
         this.savedFrontFace = GL11.glGetInteger(2886);
         this.stateSaved = true;
      }
   }

   private void applyEngineState() {
      GL11.glEnable(2929);
      GL11.glDepthFunc(513);
      GL11.glEnable(2884);
      GL11.glCullFace(1029);
      GL11.glFrontFace(2305);
      GL11.glEnable(3042);
      GL11.glBlendFunc(770, 771);
   }

   private void restoreState() {
      if (this.stateSaved) {
         this.stateSaved = false;
         if (this.savedDepthTest) {
            GL11.glEnable(2929);
         } else {
            GL11.glDisable(2929);
         }

         GL11.glDepthFunc(this.savedDepthFunction);
         GL11.glDepthMask(this.savedDepthMask);
         GL14.glBlendFuncSeparate(this.savedBlendSrcRgb, this.savedBlendDstRgb, this.savedBlendSrcAlpha, this.savedBlendDstAlpha);
         if (this.savedBlend) {
            GL11.glEnable(3042);
         } else {
            GL11.glDisable(3042);
         }

         GL11.glCullFace(this.savedCullFaceMode);
         GL11.glFrontFace(this.savedFrontFace);
         if (this.savedCullFace) {
            GL11.glEnable(2884);
         } else {
            GL11.glDisable(2884);
         }
      }
   }

   public void drawTriangle() {
      if (!this.initialized) {
         this.init();
      }

      if (this.triangleReady) {
         boolean flag = !this.stateSaved;
         this.captureState();
         this.applyEngineState();
         GL20.glUseProgram(this.program);
         GL30.glBindVertexArray(this.vertexArray);
         GL11.glDrawArrays(4, 0, 3);
         GL30.glBindVertexArray(0);
         GL20.glUseProgram(0);
         if (flag) {
            this.restoreState();
         }

         this.logGLError("GL3RenderEngine.drawTriangle");
      }
   }

   @Override
   public void beginFrame() {
      if (!this.initialized) {
         this.init();
      }

      if (this.initialized) {
         this.captureState();
         this.applyEngineState();
         this.logGLError("GL3RenderEngine.beginFrame");
      }
   }

   @Override
   public void endFrame() {
      this.restoreState();
      this.logGLError("GL3RenderEngine.endFrame");
   }

   @Override
   public void present() {
      this.framesRendered++;
      this.logGLError("GL3RenderEngine.present");
   }

   @Override
   public long framesRendered() {
      return this.framesRendered;
   }

   @Override
   public void resize(int index, int index2) {
      this.width = index;
      this.height = index2;
      if (this.initialized && index > 0 && index2 > 0) {
         GL11.glViewport(0, 0, index, index2);
         this.logGLError("GL3RenderEngine.resize");
      }
   }

   @Override
   public void clearColor(float value, float value2, float value3, float value4) {
      this.clearR = value;
      this.clearG = value2;
      this.clearB = value3;
      this.clearA = value4;
      if (this.initialized) {
         GL11.glClearColor(value, value2, value3, value4);
         this.logGLError("GL3RenderEngine.clearColor");
      }
   }

   public void clear() {
      GL11.glClear(16640);
      this.logGLError("GL3RenderEngine.clear");
   }

   @Override
   public void shutdown() {
      this.restoreState();
      if (this.initialized) {
         if (this.vertexBuffer != 0) {
            GL15.glDeleteBuffers(this.vertexBuffer);
            this.vertexBuffer = 0;
         }

         if (this.vertexArray != 0) {
            GL30.glDeleteVertexArrays(this.vertexArray);
            this.vertexArray = 0;
         }

         GlShaderProgram.deleteProgram(this.program);
         this.program = 0;
         this.triangleReady = false;
         this.initialized = false;
      }
   }

   public int width() {
      return this.width;
   }

   public int height() {
      return this.height;
   }

   public boolean initialized() {
      return this.initialized;
   }

   public boolean triangleReady() {
      return this.triangleReady;
   }
}
