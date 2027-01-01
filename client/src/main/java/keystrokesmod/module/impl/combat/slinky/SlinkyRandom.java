package keystrokesmod.module.impl.combat.slinky;

import java.security.SecureRandom;

public final class SlinkyRandom {
   public static final SlinkyRandom SHARED = fresh();
   private int a;
   private int b;
   private int c;
   private int d;

   private SlinkyRandom(int index, int index2, int index3, int index4) {
      this.a = index;
      this.b = index2;
      this.c = index3;
      this.d = index4;
   }

   private static SlinkyRandom fresh() {
      SecureRandom secureRandom = new SecureRandom();
      int index = secureRandom.nextInt();
      int index2 = secureRandom.nextInt();
      int index3 = secureRandom.nextInt();
      int index4 = secureRandom.nextInt();
      if ((index | index2 | index3 | index4) == 0) {
         index4 = 1;
      }

      return new SlinkyRandom(index, index2, index3, index4);
   }

   public static double now() {
      return System.nanoTime() / 1.0E9;
   }

   private int next() {
      int index = this.d + this.a;
      int index2 = Integer.rotateLeft(this.b ^ this.d, 11);
      int index3 = this.c ^ this.a ^ this.b;
      int index4 = this.a ^ this.b ^ this.d;
      int index5 = this.c ^ this.a ^ this.b << 9;
      this.a = index4;
      this.b = index3;
      this.c = index5;
      this.d = index2;
      return index;
   }

   public float interval(float value, float value2) {
      float value3 = this.next() >>> 8;
      value3 *= 5.9604645E-8F;
      value3 *= value2 - value;
      return value3 + value;
   }

   public boolean chance(float value) {
      return value > this.interval(0.0F, 1.0F);
   }

   public static final class Gaussian {
      private boolean valid;
      private float cached;

      public float sample(SlinkyRandom slinkyRandom) {
         if (this.valid) {
            this.valid = false;
            return this.cached;
         }

         float value;
         float value2;
         float value3;
         do {
            float value4 = (slinkyRandom.next() >>> 8) * 5.9604645E-8F;
            value = value4 + value4 - 1.0F;
            value4 = (slinkyRandom.next() >>> 8) * 5.9604645E-8F;
            value2 = value4 + value4 - 1.0F;
            value3 = (float)Math.sqrt((double)value * value + (double)value2 * value2);
         } while (value3 >= 1.0F || value3 == 0.0F);

         float value5 = (float)Math.sqrt((float)Math.log(value3) * -2.0F / value3);
         this.cached = value2 * value5;
         this.valid = true;
         return value * value5;
      }
   }

   public static final class Smooth {
      private double timestamp;
      private float left;
      private float right;

      public float sample(float value, float value2, double amount, double amount2, SlinkyRandom slinkyRandom) {
         if (amount2 > this.timestamp + amount) {
            this.timestamp = amount2;
            if (this.left == 0.0F && this.right == 0.0F) {
               do {
                  this.left = slinkyRandom.interval(0.0F, 1.0F);
                  this.right = slinkyRandom.interval(0.0F, 1.0F);
               } while (0.2 > Math.abs(this.left - this.right));
            } else {
               this.left = this.right;

               do {
                  this.right = slinkyRandom.interval(0.0F, 1.0F);
               } while (0.2 > Math.abs(this.left - this.right));
            }
         }

         double amount3 = (amount2 - this.timestamp) / amount;
         double amount4 = (this.right - this.left) * amount3 + this.left;
         return (float)((value2 - value) * amount4 + value);
      }

      public boolean gate(float value, float value2, double amount, double amount2, SlinkyRandom slinkyRandom) {
         float amount3 = slinkyRandom.interval(0.0F, 1.0F);
         return this.sample(value, value2, amount, amount2, slinkyRandom) > amount3;
      }
   }
}
