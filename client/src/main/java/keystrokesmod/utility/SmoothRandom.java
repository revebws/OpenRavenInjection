package keystrokesmod.utility;

import java.util.concurrent.ThreadLocalRandom;

public final class SmoothRandom {
   private double timestamp;
   private float left;
   private float right;

   public float sample(float low, float high, double duration, double now) {
      if (now > this.timestamp + duration) {
         this.timestamp = now;
         if (this.left == 0.0F && this.right == 0.0F) {
            do {
               this.left = next();
               this.right = next();
            } while (Math.abs(this.left - this.right) < 0.2F);
         } else {
            this.left = this.right;

            do {
               this.right = next();
            } while (Math.abs(this.left - this.right) < 0.2F);
         }
      }

      double phase = (now - this.timestamp) / duration;
      double curve = (this.right - this.left) * phase + this.left;
      return (float)((high - low) * curve + low);
   }

   public boolean gate(float low, float high, double duration, double now) {
      float comparison = next();
      return this.sample(low, high, duration, now) > comparison;
   }

   public static double now() {
      return System.nanoTime() / 1.0E9;
   }

   private static float next() {
      return ThreadLocalRandom.current().nextFloat();
   }
}
