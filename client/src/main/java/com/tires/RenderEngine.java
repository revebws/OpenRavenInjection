package com.tires;

import com.tires.logging.TiresLog;
import org.lwjgl.opengl.GL11;

public interface RenderEngine {
   RenderAPI api();

   void init();

   void beginFrame();

   void endFrame();

   void present();

   void resize(int index, int index2);

   void clearColor(float value, float value2, float value3, float value4);

   void shutdown();

   default long framesRendered() {
      return 0L;
   }

   default void checkGLError(String text) {
      int index;
      while ((index = GL11.glGetError()) != 0) {
         TiresLog.warn("OpenGL error 0x" + Integer.toHexString(index) + " @ " + text);
      }
   }
}
