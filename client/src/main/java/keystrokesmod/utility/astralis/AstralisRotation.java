package keystrokesmod.utility.astralis;

public final class AstralisRotation {
   private AstralisRotation() {
   }

   public static float step(float sensitivity) {
      double value = (double)sensitivity * 0.6F + 0.2F;
      return (float)(value * value * value * 8.0 * 0.15F);
   }

   public static float[] quantize(float yaw, float pitch, float previousYaw, float previousPitch, float sensitivity) {
      float quantum = step(sensitivity);
      float yawDelta = (yaw - previousYaw) % 360.0F;
      if (yawDelta >= 180.0F) {
         yawDelta -= 360.0F;
      }

      if (yawDelta < -180.0F) {
         yawDelta += 360.0F;
      }

      float pitchDelta = pitch - previousPitch;
      return new float[]{previousYaw + (yawDelta - yawDelta % quantum), previousPitch + (pitchDelta - pitchDelta % quantum)};
   }
}
