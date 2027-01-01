package io.github.raveninjection.client.runtime;

import net.minecraft.client.gui.GuiIngame;

public final class HudMessageRuntime {
   private static volatile HudMessageRuntime.Observer observer;

   private HudMessageRuntime() {
   }

   public static void observe(HudMessageRuntime.Observer value) {
      observer = value;
   }

   public static void record(GuiIngame hud, String message, boolean playing) {
      HudMessageRuntime.Observer value = observer;
      if (value == null) {
         hud.setRecordPlaying(message, playing);
      } else {
         value.beginPrivate(hud);

         try {
            hud.setRecordPlaying(message, playing);
         } finally {
            value.endPrivate();
         }
      }
   }

   public static void title(GuiIngame hud, String title, String subtitle, int fadeIn, int duration, int fadeOut) {
      HudMessageRuntime.Observer value = observer;
      if (value == null) {
         hud.displayTitle(title, subtitle, fadeIn, duration, fadeOut);
      } else {
         value.beginPrivate(hud);

         try {
            hud.displayTitle(title, subtitle, fadeIn, duration, fadeOut);
         } finally {
            value.endPrivate();
         }
      }
   }

   public interface Observer {
      void beginPrivate(GuiIngame guiIngame);

      void endPrivate();
   }
}
