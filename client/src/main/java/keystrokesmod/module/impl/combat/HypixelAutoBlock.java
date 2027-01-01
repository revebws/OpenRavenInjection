package keystrokesmod.module.impl.combat;

import keystrokesmod.mixin.impl.accessor.IAccessorKeyBinding;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.player.AutoBlockin;
import keystrokesmod.module.impl.player.Scaffold;
import keystrokesmod.utility.BlockUtils;
import keystrokesmod.utility.CombatTargeting;
import keystrokesmod.utility.ReflectionUtils;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import net.minecraft.world.World;

public final class HypixelAutoBlock {
   private boolean holdingUse;
   private boolean unblockingForAttack;
   private boolean wasUnblockingForAttack;
   private boolean suppressManualUse;
   private boolean shouldBlockNow;
   private boolean queuedAttackClick;
   private int fullHoldTicks;
   private boolean visualBlocking;
   private int visualBlockTicks;
   private World lastWorld;

   public void tick(double range, boolean ignoreTeammates, boolean holdRightClick) {
      Minecraft mc = Minecraft.getMinecraft();
      if (mc.theWorld != this.lastWorld) {
         this.lastWorld = mc.theWorld;
         this.reset(false);
      }

      boolean base = this.isBaseValid(mc);
      if (!base) {
         boolean stopRealUse = Utils.nullCheck() && !mc.thePlayer.isDead && !mc.thePlayer.isSpectator() && Utils.holdingSword();
         this.reset(stopRealUse);
      } else {
         boolean threat = this.hasFullThreat(mc, range, ignoreTeammates);
         boolean kaEngaged = this.isKillAuraEngaged(mc);
         if (threat || kaEngaged) {
            this.fullHoldTicks = 10;
         } else if (this.fullHoldTicks > 0) {
            this.fullHoldTicks--;
         }

         boolean fullInCombat = threat || kaEngaged || this.fullHoldTicks > 0;
         boolean rawRightClickDown = mc.inGameHasFocus && Utils.isBindDown(mc.gameSettings.keyBindUseItem);
         boolean flag = fullInCombat && (!holdRightClick || rawRightClickDown);
         this.shouldBlockNow = flag;
         this.wasUnblockingForAttack = this.unblockingForAttack;
         this.unblockingForAttack = false;
         this.suppressManualUse = false;
         boolean isUsing = mc.thePlayer.isUsingItem();
         KeyBinding attackKey = mc.gameSettings.keyBindAttack;
         int attackPresses = ((IAccessorKeyBinding)attackKey).getPressTime();
         boolean kaWantsAttack = ModuleManager.killAura != null && ModuleManager.killAura.wantsToHit();
         boolean flag3 = attackPresses > 0 && this.isAimingEntity(mc);
         boolean wantsAttack = flag3 || kaWantsAttack || this.queuedAttackClick;
         boolean aimingInteractableWithoutRawRmb = !rawRightClickDown && this.isAimingInteractable(mc);
         if ((isUsing || this.holdingUse) && wantsAttack) {
            if (flag3) {
               this.queuedAttackClick = true;
               ((IAccessorKeyBinding)attackKey).setPressTime(0);
            }

            this.unblockingForAttack = true;
            this.suppressManualUse = true;
            this.holdingUse = false;
         } else if (this.wasUnblockingForAttack && !isUsing) {
            if (this.queuedAttackClick) {
               this.queuedAttackClick = false;
               if (attackPresses == 0 && !kaWantsAttack) {
                  KeyBinding.onTick(attackKey.getKeyCode());
               }
            }

            this.holdingUse = this.shouldBlockNow && !aimingInteractableWithoutRawRmb;
            if (this.holdingUse) {
               ((IAccessorMinecraft)mc).setRightClickDelayTimer(0);
            }
         } else {
            if (!isUsing && this.queuedAttackClick) {
               this.queuedAttackClick = false;
            }

            this.holdingUse = this.shouldBlockNow && !aimingInteractableWithoutRawRmb;
            if (this.holdingUse && !isUsing) {
               ((IAccessorMinecraft)mc).setRightClickDelayTimer(0);
            }

            if (!this.shouldBlockNow && isUsing && !rawRightClickDown) {
               this.suppressManualUse = true;
            }
         }

         boolean flag2 = flag || this.holdingUse || this.wasUnblockingForAttack || holdRightClick && fullInCombat;
         this.visualBlocking = base && flag2;
         this.visualBlockTicks = this.visualBlocking ? Math.min(this.visualBlockTicks + 1, 72000) : 0;
      }
   }

   public void reset(boolean stopRealUse) {
      Minecraft mc = Minecraft.getMinecraft();
      if (stopRealUse
         && this.holdingUse
         && mc.thePlayer != null
         && mc.playerController != null
         && !mc.thePlayer.isDead
         && !mc.thePlayer.isSpectator()
         && mc.thePlayer.isUsingItem()
         && Utils.holdingSword()
         && !Utils.isBindDown(mc.gameSettings.keyBindUseItem)) {
         mc.playerController.onStoppedUsingItem(mc.thePlayer);
      }

      this.holdingUse = false;
      this.unblockingForAttack = false;
      this.wasUnblockingForAttack = false;
      this.suppressManualUse = false;
      this.shouldBlockNow = false;
      this.queuedAttackClick = false;
      this.fullHoldTicks = 0;
      this.visualBlocking = false;
      this.visualBlockTicks = 0;
      ReflectionUtils.setItemInUse(false);
   }

   public boolean shouldForceUseDown() {
      return this.holdingUse && !this.unblockingForAttack && !this.suppressManualUse;
   }

   public boolean shouldSuppressUseDown() {
      return this.unblockingForAttack || this.suppressManualUse;
   }

   public boolean shouldCancelAttackClick() {
      Minecraft mc = Minecraft.getMinecraft();
      if (mc.thePlayer == null) {
         return false;
      } else if (this.unblockingForAttack) {
         return true;
      } else if (mc.thePlayer.isUsingItem()) {
         this.unblockingForAttack = true;
         this.suppressManualUse = true;
         this.holdingUse = false;
         this.queuedAttackClick = true;
         return true;
      } else {
         return false;
      }
   }

   public boolean isVisualBlocking() {
      return this.visualBlocking;
   }

   public int getVisualBlockTicks() {
      return this.visualBlockTicks;
   }

   public boolean isHoldingUse() {
      return this.holdingUse;
   }

   public boolean isUnblockingForAttack() {
      return this.unblockingForAttack;
   }

   private boolean isBaseValid(Minecraft mc) {
      if (Utils.nullCheck() && !mc.thePlayer.isDead && !mc.thePlayer.isSpectator() && mc.currentScreen == null) {
         Scaffold scaffold = (Scaffold)ModuleManager.getModule(Scaffold.class);
         if (!Scaffold.active && (scaffold == null || !scaffold.isEnabled() && !scaffold.isControllingUse())) {
            if (ModuleManager.bedAura != null && ModuleManager.bedAura.isActivelyMining()) {
               return false;
            } else {
               return AutoBlockin.active ? false : Utils.holdingSword();
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private boolean hasFullThreat(Minecraft mc, double range, boolean ignoreTeammates) {
      double rangeSq = range * range;

      for (EntityPlayer player : mc.theWorld.playerEntities) {
         if (CombatTargeting.isTrackablePlayer(player, ignoreTeammates)
            && !player.isSpectator()
            && player.isEntityAlive()
            && RotationUtils.distanceSqFromEyeToClosestOnAABB(player) <= rangeSq) {
            return true;
         }
      }

      return false;
   }

   private boolean isKillAuraEngaged(Minecraft mc) {
      KillAura ka = ModuleManager.killAura;
      if (ka == null || !ka.isEnabled()) {
         return false;
      } else {
         return ka.getRenderTarget() != null
            ? true
            : KillAura.target != null && !KillAura.target.isDead && KillAura.target.deathTime == 0 && KillAura.target.worldObj == mc.theWorld;
      }
   }

   private boolean isAimingEntity(Minecraft minecraft) {
      MovingObjectPosition objectMouseOver2 = minecraft.objectMouseOver;
      return objectMouseOver2 != null && objectMouseOver2.typeOfHit == MovingObjectType.ENTITY && objectMouseOver2.entityHit != null;
   }

   private boolean isAimingInteractable(Minecraft mc) {
      MovingObjectPosition hit = mc.objectMouseOver;
      return hit != null && hit.typeOfHit == MovingObjectType.BLOCK && BlockUtils.isInteractable(hit);
   }
}
