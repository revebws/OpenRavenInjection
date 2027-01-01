package io.github.raveninjection.client.stream;

final class PortalVisualTiming {
   private PortalVisualTiming() {
   }

   static int remaining(int duration, int capturedTick, int currentTick) {
      int elapsed = currentTick - capturedTick;
      return elapsed >= 0 && elapsed < duration ? duration - elapsed : 0;
   }

   static float next(float current, boolean portal, int nauseaDuration) {
      if (portal) {
         current += 0.0125F;
         if (current >= 1.0F) {
            current = 1.0F;
         }
      } else if (nauseaDuration > 60) {
         current += 0.006666667F;
         if (current > 1.0F) {
            current = 1.0F;
         }
      } else {
         if (current > 0.0F) {
            current -= 0.05F;
         }

         if (current < 0.0F) {
            current = 0.0F;
         }
      }

      return current;
   }
}
