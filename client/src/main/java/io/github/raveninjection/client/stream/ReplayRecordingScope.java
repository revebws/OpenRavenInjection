package io.github.raveninjection.client.stream;

import io.github.raveninjection.hook.StreamBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

final class ReplayRecordingScope implements AutoCloseable {
   private final Minecraft mc;
   private final PotionVisualState potions;
   private final WeatherVisualState weather;
   private final CameraVisualState camera;
   private final BobbingVisualState bobbing;
   private final ViewVisualState views;
   private GuiScreen screen;
   private int stage;
   private boolean clean;

   ReplayRecordingScope(
      Minecraft minecraft,
      PotionVisualState potionVisualState,
      WeatherVisualState weatherVisualState,
      CameraVisualState cameraVisualState,
      BobbingVisualState bobbingVisualState,
      ViewVisualState viewVisualState
   ) {
      this.mc = minecraft;
      this.potions = potionVisualState;
      this.weather = weatherVisualState;
      this.camera = cameraVisualState;
      this.bobbing = bobbingVisualState;
      this.views = viewVisualState;
   }

   ReplayRecordingScope begin(float value, GuiScreen guiScreen) throws Exception {
      if (!this.clean && this.stage == 0) {
         this.screen = this.mc.currentScreen;

         try {
            StreamBridge.beginClean();
            this.clean = true;
            this.stage = 1;
            this.potions.begin();
            this.stage = 2;
            this.weather.begin(value);
            this.stage = 3;
            this.camera.begin();
            this.stage = 4;
            this.bobbing.begin();
            this.stage = 5;
            this.views.begin();
            this.mc.currentScreen = guiScreen;
            return this;
         } catch (Throwable exception) {
            try {
               this.close();
            } catch (Throwable exception2) {
               exception.addSuppressed(exception2);
            }

            throw exception;
         }
      } else {
         throw new IllegalStateException("Nested replay recording projection");
      }
   }

   @Override
   public void close() throws Exception {
      Throwable throwable = null;

      while (this.stage > 0) {
         int index = this.stage--;

         try {
            if (index == 5) {
               this.views.restore();
            } else if (index == 4) {
               this.bobbing.restore();
            } else if (index == 3) {
               this.camera.restore();
            } else if (index == 2) {
               this.weather.restore();
            } else {
               this.potions.restore();
            }
         } catch (Throwable exception) {
            if (throwable == null) {
               throwable = exception;
            } else {
               throwable.addSuppressed(exception);
            }
         }
      }

      if (this.clean) {
         try {
            this.mc.currentScreen = this.screen;
            this.screen = null;
         } finally {
            this.clean = false;
            StreamBridge.endClean();
         }
      }

      if (throwable instanceof Error) {
         throw (Error)throwable;
      }

      if (throwable instanceof Exception) {
         throw (Exception)throwable;
      }
   }
}
