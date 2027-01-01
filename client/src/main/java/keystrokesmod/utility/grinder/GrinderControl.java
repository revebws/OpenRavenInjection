package keystrokesmod.utility.grinder;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import org.lwjgl.input.Keyboard;

public final class GrinderControl {
   private static final Minecraft mc = Minecraft.getMinecraft();

   public static void key(KeyBinding binding, boolean pressed) {
      KeyBinding.setKeyBindState(binding.getKeyCode(), pressed);
   }

   public static void release() {
      GameSettings settings = mc.gameSettings;

      for (KeyBinding binding : new KeyBinding[]{
         settings.keyBindForward, settings.keyBindBack, settings.keyBindLeft, settings.keyBindRight, settings.keyBindJump, settings.keyBindSprint
      }) {
         key(binding, false);
      }

      boolean sneak = mc.thePlayer != null && mc.thePlayer.isRiding() && Keyboard.isKeyDown(settings.keyBindSneak.getKeyCode());
      key(settings.keyBindSneak, sneak);
   }

   public static void forward() {
      key(mc.gameSettings.keyBindForward, true);
      key(mc.gameSettings.keyBindSprint, true);
   }

   public static float[] angles(double x, double y, double z) {
      EntityPlayerSP player = mc.thePlayer;
      double dx = x - player.posX;
      double dy = y - (player.posY + player.getEyeHeight());
      double dz = z - player.posZ;
      double horizontal = Math.sqrt(dx * dx + dz * dz);
      return new float[]{(float)Math.toDegrees(Math.atan2(dz, dx)) - 90.0F, (float)(-Math.toDegrees(Math.atan2(dy, horizontal)))};
   }

   public static void aim(double x, double y, double z, double yawSpeed, double pitchSpeed) {
      float[] target = angles(x, y, z);
      EntityPlayerSP player = mc.thePlayer;
      float yawDelta = MathHelper.wrapAngleTo180_float(target[0] - player.rotationYaw);
      float pitchDelta = MathHelper.wrapAngleTo180_float(target[1] - player.rotationPitch);
      float yawStep = clamp(nudge(yawDelta * (float)(yawSpeed / 100.0)), -30.0F, 30.0F);
      float pitchStep = clamp(nudge(pitchDelta * (float)(pitchSpeed / 100.0)), -30.0F, 30.0F);
      float sensitivity = mc.gameSettings.mouseSensitivity * 0.6F + 0.2F;
      float grid = sensitivity * sensitivity * sensitivity * 8.0F;
      float yawQuantized = Math.round(yawStep / grid) * grid;
      float pitchQuantized = Math.round(pitchStep / grid) * grid;
      if (yawQuantized == 0.0F) {
         yawQuantized = yawStep;
      }

      if (pitchQuantized == 0.0F) {
         pitchQuantized = pitchStep;
      }

      player.rotationYaw = player.rotationYaw + clamp(yawQuantized, Math.min(0.0F, yawDelta), Math.max(0.0F, yawDelta));
      player.rotationPitch = clamp(player.rotationPitch + clamp(pitchQuantized, Math.min(0.0F, pitchDelta), Math.max(0.0F, pitchDelta)), -90.0F, 90.0F);
   }

   private static float nudge(float value) {
      return value == 0.0F ? 0.0F : value + Math.copySign(0.05F, value);
   }

   private static float clamp(float value, float min, float max) {
      return Math.max(min, Math.min(max, value));
   }

   public static boolean visible(Vec3 from, Vec3 to) {
      return mc.theWorld.rayTraceBlocks(from, to, false, true, false) == null;
   }

   public static Vec3 eyes(Entity entity) {
      return new Vec3(entity.posX, entity.posY + entity.getEyeHeight(), entity.posZ);
   }

   public static boolean sees(EntityPlayer target) {
      return visible(eyes(mc.thePlayer), eyes(target));
   }

   public static boolean mostlyVisible(Entity target) {
      AxisAlignedBB box = target.getEntityBoundingBox();
      double sx = (box.maxX - box.minX) * 0.15;
      double sy = (box.maxY - box.minY) * 0.15;
      double sz = (box.maxZ - box.minZ) * 0.15;
      box = box.contract(sx, sy, sz);
      Vec3 eye = eyes(mc.thePlayer);
      int visible = 0;
      double[] xs = new double[]{box.minX, box.maxX};
      double[] ys = new double[]{box.minY, box.maxY};
      double[] zs = new double[]{box.minZ, box.maxZ};

      for (double x : xs) {
         for (double y : ys) {
            for (double z : zs) {
               if (visible(eye, new Vec3(x, y, z))) {
                  visible++;
               }
            }
         }
      }

      if (visible(eye, new Vec3((box.minX + box.maxX) / 2.0, (box.minY + box.maxY) / 2.0, (box.minZ + box.maxZ) / 2.0))) {
         visible++;
      }

      return visible >= 7;
   }

   public static boolean lookingAt(EntityPlayer viewer, Entity at, float yawTolerance, float pitchTolerance) {
      double dx = at.posX - viewer.posX;
      double dy = at.posY + at.getEyeHeight() - (viewer.posY + viewer.getEyeHeight());
      double dz = at.posZ - viewer.posZ;
      float yaw = (float)Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
      float pitch = (float)(-Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))));
      return Math.abs(MathHelper.wrapAngleTo180_float(yaw - viewer.rotationYawHead)) <= yawTolerance
         && Math.abs(MathHelper.wrapAngleTo180_float(pitch - viewer.rotationPitch)) <= pitchTolerance;
   }

   public static float yawDifference(Entity target) {
      double dx = target.posX - mc.thePlayer.posX;
      double dz = target.posZ - mc.thePlayer.posZ;
      float yaw = (float)Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
      return Math.abs(MathHelper.wrapAngleTo180_float(yaw - mc.thePlayer.rotationYaw));
   }

   private GrinderControl() {
   }
}
