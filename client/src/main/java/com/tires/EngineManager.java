package com.tires;

import com.tires.gl3.GL3RenderEngine;
import com.tires.logging.TiresLog;
import com.tires.vulkan.VulkanRenderEngine;
import com.tires.vulkan.WindowsHwnd;
import net.minecraft.client.Minecraft;

public class EngineManager {
   private static volatile EngineManager instance;
   private static final long ATTACH_RETRY_NANOS = 250000000L;
   private static final int MAX_ATTACH_ATTEMPTS = 120;
   private static final long FPS_WINDOW_NANOS = 500000000L;
   private RenderEngine engine;
   private RenderAPI preferredAPI = RenderAPI.OPENGL;
   private boolean initialized;
   private Throwable lastError;
   private long lastAttachAttemptNanos;
   private int attachAttempts;
   private int knownWidth = -1;
   private int knownHeight = -1;
   private double fpsValue;
   private long fpsFrames;
   private long fpsWindowStartNanos;

   public static EngineManager getInstance() {
      EngineManager engineManager = instance;
      if (engineManager == null) {
         synchronized (EngineManager.class) {
            engineManager = instance;
            if (engineManager == null) {
               engineManager = new EngineManager();
               instance = engineManager;
            }
         }
      }

      return engineManager;
   }

   public synchronized void setPreferredAPI(RenderAPI renderAPI) {
      this.preferredAPI = renderAPI;
   }

   public synchronized RenderAPI getPreferredAPI() {
      return this.preferredAPI;
   }

   public synchronized boolean isInitialized() {
      return this.initialized;
   }

   public synchronized RenderEngine getEngine() {
      return this.engine;
   }

   public synchronized Throwable getLastError() {
      return this.lastError;
   }

   public synchronized double fps() {
      return this.fpsValue;
   }

   public synchronized RenderAPI activeApi() {
      return this.initialized && this.engine != null ? this.engine.api() : this.preferredAPI;
   }

   public synchronized void init(Minecraft minecraft, RenderAPI renderAPI) {
      this.init(minecraft, renderAPI, 0L);
   }

   public synchronized void init(Minecraft minecraft, RenderAPI renderAPI, long time) {
      if (this.initialized) {
         this.shutdown();
      }

      this.preferredAPI = renderAPI;
      this.lastError = null;
      this.attachAttempts = 0;
      this.lastAttachAttemptNanos = 0L;
      this.fpsValue = 0.0;
      this.fpsFrames = 0L;
      this.fpsWindowStartNanos = System.nanoTime();
      if (minecraft != null) {
         this.knownWidth = minecraft.displayWidth;
         this.knownHeight = minecraft.displayHeight;
      }

      TiresLog.info("Starting engine: " + renderAPI);

      try {
         this.engine = this.createEngine(minecraft, renderAPI, time);
         this.engine.init();
         this.initialized = true;
         TiresLog.info("Engine ready: " + this.statusText());
      } catch (Throwable exception) {
         this.lastError = exception;
         shutdownEngineQuietly(this.engine);
         this.engine = null;
         TiresLog.error(renderAPI + " could not be started", exception);
         if (renderAPI != RenderAPI.OPENGL) {
            try {
               TiresLog.warn("Falling back to OpenGL");
               this.engine = this.createEngine(minecraft, RenderAPI.OPENGL, 0L);
               this.engine.init();
               this.initialized = true;
               TiresLog.info("Engine ready: " + this.statusText());
            } catch (Throwable exception2) {
               this.lastError = exception2;
               shutdownEngineQuietly(this.engine);
               this.engine = null;
               this.initialized = false;
               TiresLog.error("The OpenGL fallback could not be started either", exception2);
            }
         } else {
            this.initialized = false;
         }
      }
   }

   private RenderEngine createEngine(Minecraft minecraft, RenderAPI renderAPI, long time) {
      switch (renderAPI) {
         case OPENGL:
            return new GL3RenderEngine(minecraft.displayWidth, minecraft.displayHeight);
         case VULKAN:
            VulkanRenderEngine vulkanRenderEngine = new VulkanRenderEngine(minecraft.displayWidth, minecraft.displayHeight);
            if (time != 0L) {
               vulkanRenderEngine.init(time, minecraft.displayWidth, minecraft.displayHeight);
            }

            return vulkanRenderEngine;
         default:
            throw new IllegalStateException("Unknown RenderAPI: " + renderAPI);
      }
   }

   private static void shutdownEngineQuietly(RenderEngine renderEngine) {
      if (renderEngine != null) {
         try {
            renderEngine.shutdown();
         } catch (Throwable exception) {
         }
      }
   }

   private void disableAfterFailure(String text, Throwable throwable) {
      this.lastError = throwable;
      TiresLog.error(text + " failed, shutting down the engine", throwable);
      shutdownEngineQuietly(this.engine);
      this.engine = null;
      this.initialized = false;
   }

   public synchronized void tryAttachSurface() {
      if (this.initialized && this.engine instanceof VulkanRenderEngine vulkanRenderEngine) {
         if (!vulkanRenderEngine.pipelineReady()) {
            long time = System.nanoTime();
            if (this.attachAttempts <= 0 || time - this.lastAttachAttemptNanos >= 250000000L) {
               if (this.attachAttempts < 120) {
                  this.lastAttachAttemptNanos = time;
                  this.attachAttempts++;
                  long time2 = WindowsHwnd.find();
                  if (time2 == 0L) {
                     if (this.attachAttempts == 120) {
                        TiresLog.warn("Window not found, the Vulkan surface could not be attached");
                     }
                  } else {
                     try {
                        vulkanRenderEngine.attachSurfaceFromHwnd(time2);
                     } catch (Throwable exception) {
                        this.disableAfterFailure("Vulkan surface attachment", exception);
                     }
                  }
               }
            }
         }
      }
   }

   public synchronized void syncSize(int index, int index2) {
      if (index != this.knownWidth || index2 != this.knownHeight) {
         this.knownWidth = index;
         this.knownHeight = index2;
         if (this.initialized && this.engine != null && index > 0 && index2 > 0) {
            try {
               this.engine.resize(index, index2);
            } catch (Throwable exception) {
               this.disableAfterFailure("Resizing", exception);
            }
         }
      }
   }

   public synchronized void beginFrame() {
      if (this.initialized && this.engine != null) {
         try {
            this.engine.beginFrame();
         } catch (Throwable exception) {
            this.disableAfterFailure("beginFrame", exception);
         }
      }
   }

   public synchronized void endFrame() {
      if (this.initialized && this.engine != null) {
         try {
            this.engine.endFrame();
         } catch (Throwable exception) {
            this.disableAfterFailure("endFrame", exception);
         }
      }
   }

   public synchronized void present() {
      if (this.initialized && this.engine != null) {
         try {
            this.engine.present();
         } catch (Throwable exception) {
            this.disableAfterFailure("present", exception);
            return;
         }

         this.fpsFrames++;
         long time = System.nanoTime();
         long time2 = time - this.fpsWindowStartNanos;
         if (time2 >= 500000000L) {
            this.fpsValue = this.fpsFrames * 1.0E9 / time2;
            this.fpsFrames = 0L;
            this.fpsWindowStartNanos = time;
         }
      }
   }

   public synchronized void resize(int index, int index2) {
      this.knownWidth = index;
      this.knownHeight = index2;
      if (this.initialized && this.engine != null) {
         try {
            this.engine.resize(index, index2);
         } catch (Throwable exception) {
            this.disableAfterFailure("resize", exception);
         }
      }
   }

   public synchronized void clearColor(float value, float value2, float value3, float value4) {
      if (this.initialized && this.engine != null) {
         try {
            this.engine.clearColor(value, value2, value3, value4);
         } catch (Throwable exception) {
            this.disableAfterFailure("clearColor", exception);
         }
      }
   }

   public synchronized long framesRendered() {
      return this.initialized && this.engine != null ? this.engine.framesRendered() : 0L;
   }

   public synchronized String statusText() {
      if (this.initialized && this.engine != null) {
         String text = this.fpsValue > 0.0 ? " · " + Math.round(this.fpsValue) + " fps" : "";
         if (this.engine instanceof VulkanRenderEngine vulkanRenderEngine) {
            return vulkanRenderEngine.pipelineReady() ? "Tires running [Vulkan] " + vulkanRenderEngine.framesRendered() + " frames" + text : "Tires running [Vulkan device]";
         } else {
            return "Tires running [OpenGL] " + this.engine.framesRendered() + " frames" + text;
         }
      } else {
         return "Tires off";
      }
   }

   public synchronized void shutdown() {
      if (this.engine != null) {
         shutdownEngineQuietly(this.engine);
         this.engine = null;
         TiresLog.info("Engine stopped");
      }

      this.initialized = false;
      this.attachAttempts = 0;
      this.lastAttachAttemptNanos = 0L;
      this.fpsValue = 0.0;
      this.fpsFrames = 0L;
   }
}
