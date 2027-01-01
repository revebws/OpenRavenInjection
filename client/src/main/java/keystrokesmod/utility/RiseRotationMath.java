package keystrokesmod.utility;

import java.util.Random;
import net.minecraft.util.MathHelper;

public final class RiseRotationMath {
   private RiseRotationMath() {
   }

   public static float snapYaw(float yaw) {
      return Math.round(MathHelper.wrapAngleTo180_float(yaw) / 45.0F) * 45.0F;
   }

   public static float approach(float value, float target, float limit) {
      return value + MathHelper.clamp_float(MathHelper.wrapAngleTo180_float(target - value), -limit, limit);
   }

   public static double step(float sensitivity) {
      float factor = sensitivity * 0.6F + 0.2F;
      return factor * factor * factor * 8.0F * 0.15;
   }

   public static void quantize(float yaw, float pitch, float baseYaw, float basePitch, float sensitivity, float[] result) {
      quantize(yaw, pitch, baseYaw, basePitch, sensitivity, Math.random(), result);
   }

   public static void quantize(float yaw, float pitch, float baseYaw, float basePitch, float sensitivity, double jitter, float[] result) {
      float factor = (float)(sensitivity * (1.0 + jitter / 1000000.0) * 0.6F + 0.2F);
      double step = factor * factor * factor * 8.0F * 0.15;
      result[0] = baseYaw + (float)(Math.round((yaw - baseYaw) / step) * step);
      result[1] = MathHelper.clamp_float(basePitch + (float)(Math.round((pitch - basePitch) / step) * step), -90.0F, 90.0F);
   }

   public static void smooth(
      float yaw, float pitch, float previousYaw, float previousPitch, double speed, float baseYaw, float basePitch, float sensitivity, float[] result
   ) {
      smooth(yaw, pitch, previousYaw, previousPitch, speed, baseYaw, basePitch, sensitivity, Math.random(), Math.random(), Math.random(), Math.random(), result);
   }

   public static void smooth(
      float yaw,
      float pitch,
      float previousYaw,
      float previousPitch,
      double speed,
      float baseYaw,
      float basePitch,
      float sensitivity,
      Random random,
      float[] result
   ) {
      smooth(
         yaw,
         pitch,
         previousYaw,
         previousPitch,
         speed,
         baseYaw,
         basePitch,
         sensitivity,
         random.nextDouble(),
         random.nextDouble(),
         random.nextDouble(),
         random.nextDouble(),
         result
      );
   }

   private static void smooth(
      float yaw,
      float pitch,
      float previousYaw,
      float previousPitch,
      double speed,
      float baseYaw,
      float basePitch,
      float sensitivity,
      double speedJitter,
      double yawJitter,
      double pitchJitter,
      double gcdJitter,
      float[] result
   ) {
      double dy = MathHelper.wrapAngleTo180_float(yaw - previousYaw);
      double dp = pitch - previousPitch;
      double distance = Math.sqrt(dy * dy + dp * dp);
      double limit = speed * 36.0 + speedJitter;
      if (distance < 1.0E-4) {
         result[0] = previousYaw;
         result[1] = previousPitch;
      } else {
         float nextYaw = previousYaw + (float)MathHelper.clamp_double(dy, -limit * Math.abs(dy / distance), limit * Math.abs(dy / distance));
         float nextPitch = previousPitch + (float)MathHelper.clamp_double(dp, -limit * Math.abs(dp / distance), limit * Math.abs(dp / distance));
         nextYaw += (float)((yawJitter - 0.5) / 1000.0);
         nextPitch += (float)((pitchJitter - 0.5) / 1000.0);
         quantize(nextYaw, nextPitch, baseYaw, basePitch, sensitivity, gcdJitter, result);
      }
   }
}
