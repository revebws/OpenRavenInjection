package keystrokesmod.utility.rewound;

import keystrokesmod.event.PlayerMoveEvent;
import keystrokesmod.event.StrafeEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorEntity;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.potion.Potion;
import net.minecraft.util.MovementInput;

public final class RewoundMovement {
   private static final double[] DEPTH_STRIDER = new double[]{1.0, 1.4304347400741908, 1.7347825295420372, 1.9217390955733897};

   public static boolean moving() {
      EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
      return player.moveForward != 0.0F || player.moveStrafing != 0.0F;
   }

   public static double direction() {
      return direction(Minecraft.getMinecraft().thePlayer.rotationYaw);
   }

   public static double direction(float yaw) {
      EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
      if (player.moveForward < 0.0F) {
         yaw += 180.0F;
      }

      float factor = player.moveForward < 0.0F ? -0.5F : (player.moveForward > 0.0F ? 0.5F : 1.0F);
      if (player.moveStrafing > 0.0F) {
         yaw -= 90.0F * factor;
      }

      if (player.moveStrafing < 0.0F) {
         yaw += 90.0F * factor;
      }

      return Math.toRadians(yaw);
   }

   public static double allowedDistance() {
      EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
      boolean modifiers = false;
      double distance;
      if (((IAccessorEntity)player).getIsInWeb()) {
         distance = 0.105;
      } else if (player.isInWater() || player.isInLava()) {
         distance = 0.11500000208616258;
         int depth = Math.min(3, Math.max(0, EnchantmentHelper.getDepthStriderModifier(player)));
         if (depth > 0) {
            distance *= DEPTH_STRIDER[depth];
            modifiers = true;
         }
      } else if (player.isSneaking()) {
         distance = 0.0663000026345253;
      } else {
         distance = 0.221;
         modifiers = true;
      }

      if (modifiers) {
         if (Math.abs(player.moveForward) >= 0.8F || Math.abs(player.moveStrafing) >= 0.8F) {
            distance *= 1.3F;
         }

         if (player.isPotionActive(Potion.moveSpeed) && player.getActivePotionEffect(Potion.moveSpeed).getDuration() > 0) {
            distance *= 1.0 + 0.2 * (player.getActivePotionEffect(Potion.moveSpeed).getAmplifier() + 1);
         }

         if (player.isPotionActive(Potion.moveSlowdown)) {
            distance = 0.29;
         }
      }

      return distance;
   }

   public static double jumpMotion(double base) {
      EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
      return player.isPotionActive(Potion.jump) ? base + (player.getActivePotionEffect(Potion.jump).getAmplifier() + 1) * 0.1F : base;
   }

   public static void strafe(StrafeEvent event, double speed, double retainedMotion) {
      EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
      event.setFriction((float)(event.getForward() != 0.0F && event.getStrafe() != 0.0F ? speed * 0.98F : speed));
      player.motionX *= retainedMotion;
      player.motionZ *= retainedMotion;
   }

   public static void horizontal(PlayerMoveEvent event, double speed) {
      horizontal(event, speed, Minecraft.getMinecraft().thePlayer.rotationYaw);
   }

   public static void horizontal(PlayerMoveEvent event, double speed, float yaw) {
      double direction = direction(yaw);
      event.x = -Math.sin(direction) * speed;
      event.z = Math.cos(direction) * speed;
   }

   public static void phaseHorizontal(PlayerMoveEvent event, double speed, float yaw) {
      MovementInput input = Minecraft.getMinecraft().thePlayer.movementInput;
      double forward = input.moveForward;
      double strafe = input.moveStrafe;
      if (forward != 0.0) {
         if (strafe > 0.0) {
            yaw += forward > 0.0 ? -45.0F : 45.0F;
         } else if (strafe < 0.0) {
            yaw += forward > 0.0 ? 45.0F : -45.0F;
         }

         strafe = 0.0;
         forward = forward > 0.0 ? 1.0 : -1.0;
      }

      double cosine = Math.cos(Math.toRadians(yaw + 90.0F));
      double sine = Math.sin(Math.toRadians(yaw + 90.0F));
      event.x = forward * speed * cosine + strafe * speed * sine;
      event.z = forward * speed * sine - strafe * speed * cosine;
   }

   public static void stop() {
      EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
      if (player != null) {
         player.motionX = 0.0;
         player.motionZ = 0.0;
      }
   }

   public static void timer(float speed) {
      ((IAccessorMinecraft)Minecraft.getMinecraft()).getTimer().timerSpeed = speed;
   }

   private RewoundMovement() {
   }
}
