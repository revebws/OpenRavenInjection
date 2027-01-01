package io.github.raveninjection.client.render;

import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;
import org.apache.logging.log4j.LogManager;

public final class StreamSpoof {
   private static final ClassValue<Boolean> PRIVATE_SCREENS = new ClassValue<Boolean>() {
      protected Boolean computeValue(Class<?> type) {
         String name = type.getName();
         return name.startsWith("keystrokesmod.") || name.startsWith("io.github.raveninjection.");
      }
   };
   private static volatile String library;
   private static boolean active;
   private static boolean attempted;
   private static boolean presented;
   private static boolean framed;
   private static boolean suppressDepth;
   private static boolean held;
   private static boolean depthRequested = true;
   private static int depth;
   private static int cleanDepth;
   private static int generation;
   private static int cleanTexture;
   private static Framebuffer target;

   private StreamSpoof() {
   }

   public static void configure(String path) {
      library = path;
   }

   public static boolean active() {
      return active;
   }

   public static void framebufferCreated() {
      generation++;
   }

   public static void startFrame() {
      if (active) {
         framed = true;
      } else if (library != null && !attempted) {
         attempted = true;

         String failure;
         try {
            System.load(library);
            failure = nStart();
         } catch (Throwable error) {
            failure = error.toString();
         }

         if (failure == null) {
            framed = true;
            active = true;
            LogManager.getLogger("RavenInjection").info("StreamProof active");
         } else {
            String reason = failure;
            LogManager.getLogger("RavenInjection").warn("StreamProof unavailable: {}", reason);
            Minecraft.getMinecraft().addScheduledTask(() -> Utils.sendMessage("&cStreamProof unavailable: " + reason));
         }
      }
   }

   public static boolean isPrivate(Object screen) {
      return active && screen != null && PRIVATE_SCREENS.get(screen.getClass());
   }

   public static void begin() {
      if (active && cleanDepth == 0 && depth++ == 0) {
         open(false);
      }
   }

   public static void end() {
      if (active && cleanDepth == 0 && depth > 0 && --depth == 0) {
         close();
      }
   }

   public static boolean beginClean() {
      if (!active || depth != 0 || cleanDepth++ != 0) {
         return active && cleanDepth > 0;
      } else if (!open(true)) {
         cleanDepth = 0;
         return false;
      } else {
         boolean requested = depthRequested;
         suppressDepth = true;
         GlStateManager.depthMask(false);
         depthRequested = requested;
         return true;
      }
   }

   public static void endClean() {
      if (active && cleanDepth != 0 && --cleanDepth == 0) {
         suppressDepth = false;
         GlStateManager.depthMask(depthRequested);
         close();
      }
   }

   public static boolean holdClean() {
      if (!held && beginClean()) {
         held = true;
         return true;
      } else {
         return false;
      }
   }

   public static void releaseClean() {
      if (held) {
         held = false;
         endClean();
      }
   }

   public static boolean depthMask(boolean enabled) {
      depthRequested = enabled;
      return enabled && !suppressDepth;
   }

   public static int present(Framebuffer framebuffer) {
      if (!active) {
         return 0;
      }

      presented = true;
      if (!framed) {
         return cleanTexture;
      }

      framed = false;
      if (suppressDepth) {
         suppressDepth = false;
         GlStateManager.depthMask(depthRequested);
      }

      cleanDepth = 0;
      depth = 0;
      held = false;
      target = null;
      if (OpenGlHelper.isFramebufferEnabled() && framebuffer != null) {
         cleanTexture = nPresent(
            framebuffer.framebufferObject, framebuffer.framebufferTexture, framebuffer.framebufferTextureWidth, framebuffer.framebufferTextureHeight
         );
         return cleanTexture;
      } else {
         nIdle();
         cleanTexture = 0;
         return 0;
      }
   }

   public static void display() {
      if (active) {
         if (!presented) {
            nIdle();
            cleanTexture = 0;
         }

         presented = false;
      }
   }

   public static int screenshotTexture() {
      return active ? cleanTexture : 0;
   }

   public static void shutdown() {
      library = null;
      if (active) {
         active = false;
         if (suppressDepth) {
            suppressDepth = false;
            GlStateManager.depthMask(depthRequested);
         }

         held = false;
         cleanTexture = 0;
         cleanDepth = 0;
         depth = 0;
         target = null;
         nStop();
      }
   }

   private static boolean open(boolean clean) {
      if (!OpenGlHelper.isFramebufferEnabled()) {
         return false;
      } else {
         Framebuffer framebuffer = Minecraft.getMinecraft().getFramebuffer();
         if (framebuffer != null && framebuffer.framebufferObject >= 0) {
            target = framebuffer;
            nBegin(
               framebuffer.framebufferObject,
               framebuffer.framebufferTexture,
               framebuffer.framebufferTextureWidth,
               framebuffer.framebufferTextureHeight,
               generation,
               clean
            );
            return true;
         } else {
            return false;
         }
      }
   }

   private static void close() {
      Framebuffer framebuffer = target;
      target = null;
      if (framebuffer != null) {
         nEnd(framebuffer.framebufferObject);
      }
   }

   private static native String nStart();

   private static native void nBegin(int index, int index2, int index3, int index4, int index5, boolean flag);

   private static native void nEnd(int index);

   private static native int nPresent(int index, int index2, int index3, int index4);

   private static native void nIdle();

   private static native void nStop();
}
