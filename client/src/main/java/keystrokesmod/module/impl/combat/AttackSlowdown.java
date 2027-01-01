package keystrokesmod.module.impl.combat;

import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.movement.KeepSprint;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

public final class AttackSlowdown {
   private static EntityPlayer player;
   private static Entity target;
   private static double motionX;
   private static double motionZ;

   private AttackSlowdown() {
   }

   public static void begin(EntityPlayer attacker, Entity victim) {
      player = attacker;
      target = victim;
      motionX = attacker.motionX;
      motionZ = attacker.motionZ;
   }

   public static boolean resetsSprint(EntityPlayer attacker) {
      if (attacker == player) {
         attacker.motionX = motionX;
         attacker.motionZ = motionZ;
      }

      Entity victim = attacker == player ? target : null;
      player = null;
      target = null;
      if ((ModuleManager.velocity == null || !ModuleManager.velocity.forcesAttackSlowdown())
         && (ModuleManager.airPush == null || !ModuleManager.airPush.forcesAttackSlowdown())) {
         if (victim != null && ModuleManager.keepSprint != null && ModuleManager.keepSprint.isEnabled() && KeepSprint.mode.getInput() == 1.0) {
            KeepSprint.keepSprint(attacker, victim);
            return false;
         } else if (victim != null && ModuleManager.reduce != null && ModuleManager.reduce.isEnabled()) {
            Reduce.reduce(victim);
            return false;
         } else if (victim != null && ModuleManager.keepSprint != null && ModuleManager.keepSprint.isEnabled()) {
            KeepSprint.keepSprint(attacker, victim);
            return false;
         } else {
            Velocity.applyAttackSlowdown(attacker, 0.6, 0.6);
            return true;
         }
      } else {
         Velocity.applyAttackSlowdown(attacker, 0.6, 0.6);
         return true;
      }
   }
}
