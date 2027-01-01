package keystrokesmod.utility;

import keystrokesmod.module.impl.world.AntiBot;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MovingObjectPosition;

public final class CombatTargeting implements IMinecraftInstance {
   private CombatTargeting() {
   }

   public static EntityPlayer findTarget(double maxDistanceSq) {
      return findTarget(maxDistanceSq, true);
   }

   public static EntityPlayer findTarget(double maxDistanceSq, boolean ignoreTeammates) {
      EntityPlayer mouseOverTarget = getMouseOverTarget(maxDistanceSq, ignoreTeammates);
      return mouseOverTarget != null ? mouseOverTarget : findClosestTarget(maxDistanceSq, ignoreTeammates);
   }

   public static EntityPlayer findClosestTarget(double maxDistanceSq) {
      return findClosestTarget(maxDistanceSq, true);
   }

   public static EntityPlayer findClosestTarget(double maxDistanceSq, boolean ignoreTeammates) {
      if (mc != null && mc.theWorld != null) {
         EntityPlayer closest = null;
         double closestDistanceSq = Double.MAX_VALUE;

         for (EntityPlayer player : mc.theWorld.playerEntities) {
            if (isTrackablePlayer(player, ignoreTeammates)) {
               double distanceSq = RotationUtils.distanceSqFromEyeToClosestOnAABB(player);
               if (distanceSq <= maxDistanceSq && distanceSq < closestDistanceSq) {
                  closestDistanceSq = distanceSq;
                  closest = player;
               }
            }
         }

         return closest;
      } else {
         return null;
      }
   }

   public static EntityPlayer getMouseOverTarget(double maxDistanceSq) {
      return getMouseOverTarget(maxDistanceSq, true);
   }

   public static EntityPlayer getMouseOverTarget(double maxDistanceSq, boolean ignoreTeammates) {
      if (mc != null && mc.objectMouseOver != null) {
         MovingObjectPosition objectMouseOver = mc.objectMouseOver;
         return asValidPlayer(objectMouseOver.entityHit, maxDistanceSq, ignoreTeammates);
      } else {
         return null;
      }
   }

   public static EntityPlayer asValidPlayer(Entity entity, double maxDistanceSq) {
      return asValidPlayer(entity, maxDistanceSq, true);
   }

   public static EntityPlayer asValidPlayer(Entity entity, double maxDistanceSq, boolean ignoreTeammates) {
      if (!(entity instanceof EntityPlayer player)) {
         return null;
      } else {
         return isValidPlayer(player, maxDistanceSq, ignoreTeammates) ? player : null;
      }
   }

   public static boolean isValidPlayer(EntityPlayer player, double maxDistanceSq) {
      return isValidPlayer(player, maxDistanceSq, true);
   }

   public static boolean isValidPlayer(EntityPlayer player, double maxDistanceSq, boolean ignoreTeammates) {
      return isTrackablePlayer(player, ignoreTeammates) && isWithinRange(player, maxDistanceSq);
   }

   public static boolean isTrackablePlayer(EntityPlayer player) {
      return isTrackablePlayer(player, true);
   }

   public static boolean isTrackablePlayer(EntityPlayer player, boolean ignoreTeammates) {
      if (!Utils.nullCheck() || player == null || player == mc.thePlayer || player.isDead || player.deathTime != 0) {
         return false;
      } else {
         return Utils.isFriended(player) || AntiBot.isBot(player) ? false : !ignoreTeammates || !Utils.isTeammate(player);
      }
   }

   public static boolean isWithinRange(EntityPlayer player, double maxDistanceSq) {
      return player == null ? false : RotationUtils.distanceSqFromEyeToClosestOnAABB(player) <= maxDistanceSq;
   }
}
