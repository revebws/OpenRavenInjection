package io.github.raveninjection.client.stream;

import io.github.raveninjection.hook.ArcStreamBridge;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import org.apache.logging.log4j.LogManager;

final class ArcStreamTransport implements AutoCloseable {
   private final Minecraft mc;
   private final Object renderer;
   private final Method inFrame;
   private final Method adapter;
   private final Method openImages;
   private final Method closeImages;
   private final Method imageTo;
   private final Method flush;
   private final Method window;
   private final Field frameSink;
   private long token;
   private boolean bound;
   private int width;
   private int height;

   static boolean supported(Minecraft minecraft) {
      try {
         ClassLoader classLoader = minecraft.getClass().getClassLoader();
         Class type = Class.forName("dev.aetheris.mc189.arc.ArcFrame", false, classLoader);
         if (!Boolean.TRUE.equals(type.getMethod("full").invoke(null))) {
            return false;
         }

         String text = String.valueOf(type.getMethod("rendererName").invoke(null));
         if (!text.equals("d3d11") && !text.equals("d3d12")) {
            return false;
         }

         Object object = type.getMethod("renderer").invoke(null);
         Class type2 = Class.forName("dev.aetheris.arc.api.ArcRenderer", false, classLoader);
         type2.getMethod("openImages", long.class, long[].class, long.class, int.class, int.class);
         type2.getMethod("imageTo", int.class);
         return object != null && ((Number)type2.getMethod("adapter").invoke(object)).longValue() != 0L;
      } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
         return false;
      }
   }

   static ArcStreamTransport connect(Minecraft minecraft) throws Exception {
      Class type;
      try {
         type = Class.forName("dev.aetheris.mc189.arc.ArcFrame", false, minecraft.getClass().getClassLoader());
      } catch (ClassNotFoundException exception) {
         return null;
      }

      return !Boolean.TRUE.equals(type.getMethod("full").invoke(null)) ? null : new ArcStreamTransport(minecraft, type);
   }

   private ArcStreamTransport(Minecraft minecraft, Class<?> type) throws Exception {
      this.mc = minecraft;
      this.renderer = type.getMethod("renderer").invoke(null);
      if (this.renderer == null) {
         throw new IllegalStateException("The Aetheris ARC renderer is unavailable");
      }

      ClassLoader classLoader = type.getClassLoader();
      Class type2 = Class.forName("dev.aetheris.arc.api.ArcRenderer", false, classLoader);
      this.inFrame = type2.getMethod("inFrame");
      this.adapter = type2.getMethod("adapter");
      this.openImages = type2.getMethod("openImages", long.class, long[].class, long.class, int.class, int.class);
      this.closeImages = type2.getMethod("closeImages");
      this.imageTo = type2.getMethod("imageTo", int.class);
      this.flush = Class.forName("dev.aetheris.mc189.compat.CompatRecorder", false, classLoader).getMethod("flush");
      this.window = Class.forName("dev.aetheris.mc189.arc.D3d11Probe", false, classLoader).getMethod("gameHwnd");
      this.frameSink = type.getDeclaredField("frameSink");
      this.frameSink.setAccessible(true);
      ArcStreamBridge.load(NativeAssets.extract(NativeAssets.library()).toString());
   }

   private void requireAvailable() throws Exception {
      if (this.frameSink.get(null) != null) {
         throw new IllegalStateException("Stop the Aetheris video export before enabling StreamProof");
      }
   }

   boolean inFrame() throws Exception {
      return Boolean.TRUE.equals(this.inFrame.invoke(this.renderer));
   }

   long start() throws Exception {
      this.requireAvailable();
      long time = ((Number)this.adapter.invoke(this.renderer)).longValue();
      long time2 = ((Number)this.window.invoke(null)).longValue();
      if (time != 0L && time2 != 0L) {
         this.token = ArcStreamBridge.open(NativeAssets.extract(NativeAssets.presenter()).toString(), time2, time, this.mc.displayWidth, this.mc.displayHeight);
         if (!this.inFrame()) {
            this.bind();
         }

         return this.token;
      } else {
         throw new IllegalStateException("ARC did not provide its rendering adapter and window");
      }
   }

   private void bind() throws Exception {
      this.requireAvailable();
      if (this.bound) {
         this.closeImages.invoke(this.renderer);
         this.bound = false;
      }

      this.width = this.mc.displayWidth;
      this.height = this.mc.displayHeight;
      long[] times = ArcStreamBridge.images(this.token, this.width, this.height);
      if (times != null
         && times.length >= 3
         && Boolean.TRUE.equals(this.openImages.invoke(this.renderer, times[0], Arrays.copyOfRange(times, 2, times.length), times[1], this.width, this.height))) {
         this.bound = true;
      } else {
         throw new IllegalStateException("ARC cannot export this renderer's frames through shared GPU images");
      }
   }

   void capture() throws Exception {
      this.requireAvailable();
      if (this.bound && this.width == this.mc.displayWidth && this.height == this.mc.displayHeight) {
         int index = ArcStreamBridge.acquire(this.token);
         if (index >= 0) {
            boolean flag = true;

            try {
               this.flush.invoke(null);
               long time = ((Number)this.imageTo.invoke(this.renderer, index)).longValue();
               if (time == -2L) {
                  throw new IllegalStateException("ARC lost the shared presentation images");
               }

               if (time < 0L) {
                  throw new IllegalStateException("ARC refused the private frame snapshot");
               }

               if (time != 0L) {
                  flag = false;
                  ArcStreamBridge.submit(this.token, index, time, this.width, this.height);
                  return;
               }
            } finally {
               if (flag) {
                  ArcStreamBridge.cancel(this.token, index);
               }
            }
         }
      }
   }

   void afterFrame() throws Exception {
      if (this.token != 0L && !this.inFrame()) {
         if (!this.bound || this.width != this.mc.displayWidth || this.height != this.mc.displayHeight) {
            this.bind();
         }

         ArcStreamBridge.poll(this.token);
      }
   }

   long accepted() {
      return this.token == 0L ? 0L : ArcStreamBridge.counters(this.token)[0];
   }

   boolean ready() {
      return this.token != 0L && ArcStreamBridge.state(this.token) == 1 && ArcStreamBridge.counters(this.token)[1] > 0L;
   }

   @Override
   public void close() {
      long token2 = this.token;
      this.token = 0L;
      if (token2 != 0L) {
         try {
            if (this.bound) {
               this.bound = false;
               if (this.inFrame()) {
                  Thread thread = new Thread(() -> this.mc.addScheduledTask(() -> {
                     try {
                        this.closeImages.invoke(this.renderer);
                     } catch (Exception exception) {
                        LogManager.getLogger("RavenInjection").error("ARC image cleanup failed", exception);
                     }
                  }), "Raven ARC cleanup");
                  thread.setDaemon(true);
                  thread.setContextClassLoader(this.mc.getClass().getClassLoader());
                  thread.start();
               } else {
                  this.closeImages.invoke(this.renderer);
               }
            }
         } catch (Exception exception2) {
            throw new IllegalStateException("Cannot release ARC presentation images", exception2);
         } finally {
            ArcStreamBridge.close(token2);
         }
      }
   }
}
