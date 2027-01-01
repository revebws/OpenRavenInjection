package io.github.raveninjection.client.gui;

public final class UiMotion {
   private UiMotion() {
   }

   public static float approach(float value, float target, float seconds, float speed) {
      return Math.abs(target - value) < 0.001F ? target : value + (target - value) * (1.0F - (float)Math.exp(-Math.min(0.1F, Math.max(0.0F, seconds)) * speed));
   }

   public static float ease(float progress) {
      float rest = 1.0F - Math.max(0.0F, Math.min(1.0F, progress));
      return 1.0F - rest * rest * rest;
   }

   public static float smoothstep(float progress) {
      float t = Math.max(0.0F, Math.min(1.0F, progress));
      return t * t * (3.0F - 2.0F * t);
   }

   public static float springOut(float progress) {
      if (progress <= 0.0F) {
         return 0.0F;
      }

      if (progress >= 1.0F) {
         return 1.0F;
      }

      float p = progress - 1.0F;
      return 1.0F + p * p * (2.08F * p + 1.08F);
   }
}
