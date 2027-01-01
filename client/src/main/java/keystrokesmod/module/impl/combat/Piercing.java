package keystrokesmod.module.impl.combat;

import com.google.common.base.Predicates;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EntitySelectors;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;

public class Piercing extends Module {
   private SliderSetting sortMode;
   private ButtonSetting ignoreBlocks;
   private ButtonSetting ignoreTeammates;
   private ButtonSetting ignoreNonPlayer;
   private ButtonSetting weaponOnly;
   private ButtonSetting insideHitboxOnly;
   private int lastMouseOverTick = -1;
   private String[] sortModes = new String[]{"Hurt time", "Health"};

   public Piercing() {
      super("Piercing", category.combat);
      this.registerSetting(this.sortMode = new SliderSetting("Sort mode", 0, this.sortModes));
      this.registerSetting(this.ignoreBlocks = new ButtonSetting("Ignore blocks", false));
      this.registerSetting(this.ignoreNonPlayer = new ButtonSetting("Ignore non-players", true));
      this.registerSetting(this.ignoreTeammates = new ButtonSetting("Ignore teammates", true));
      this.registerSetting(this.weaponOnly = new ButtonSetting("Weapon only", false));
      this.registerSetting(this.insideHitboxOnly = new ButtonSetting("Inside hitbox only", false));
   }

   @Override
   public String getInfo() {
      return this.sortModes[(int)this.sortMode.getInput()];
   }

   public boolean shouldOverrideMouseOver() {
      if (!this.isEnabled()) {
         return false;
      } else if (mc == null || mc.thePlayer == null || mc.theWorld == null) {
         return false;
      } else {
         return this.weaponOnly.isToggled() && !Utils.holdingWeapon()
            ? false
            : this.ignoreBlocks.isToggled() || mc.objectMouseOver == null || mc.objectMouseOver.typeOfHit != MovingObjectType.BLOCK;
      }
   }

   public void modifyMouseOverFromGetMouseOver(float partialTicks) {
      if (this.shouldOverrideMouseOver()) {
         this.keystrokesmod$modifyMouseOverVanillaLook(partialTicks);
      }
   }

   private void keystrokesmod$modifyMouseOverVanillaLook(float partialTicks) {
      Entity viewEntity = mc.getRenderViewEntity();
      if (viewEntity != null && mc.theWorld != null) {
         double reach = mc.playerController.getBlockReachDistance();
         Vec3 eyes = viewEntity.getPositionEyes(partialTicks);
         if (mc.playerController.extendedReach()) {
            reach = 6.0;
         }

         Vec3 look = viewEntity.getLook(partialTicks);
         Vec3 rayEnd = eyes.addVector(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach);
         Entity best = null;
         Vec3 bestHit = null;
         double bestDist = Double.MAX_VALUE;
         boolean bestLiving = false;
         int bestHurt = Integer.MAX_VALUE;
         float bestHp = Float.POSITIVE_INFINITY;
         int modeSel = (int)this.sortMode.getInput();

         for (Entity e : mc.theWorld
            .getEntitiesInAABBexcluding(
               viewEntity,
               viewEntity.getEntityBoundingBox().addCoord(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach).expand(1.0, 1.0, 1.0),
               Predicates.and(EntitySelectors.NOT_SPECTATING, Entity::canBeCollidedWith)
            )) {
            if ((!this.ignoreNonPlayer.isToggled() || e instanceof EntityPlayer)
               && (!this.ignoreTeammates.isToggled() || !Utils.isTeammate(e))
               && !AntiBot.isBot(e)
               && (!(e instanceof EntityPlayer) || !Utils.isFriended((EntityPlayer)e))) {
               float cb = e.getCollisionBorderSize();
               AxisAlignedBB bb = e.getEntityBoundingBox().expand(cb, cb, cb);
               MovingObjectPosition hit = bb.calculateIntercept(eyes, rayEnd);
               boolean inside = bb.isVecInside(eyes);
               if (inside || hit != null) {
                  double dist = inside ? 0.0 : eyes.distanceTo(hit.hitVec);
                  if ((mc.playerController.extendedReach() || !(dist > 3.0))
                     && !(dist > reach)
                     && !(dist >= bestDist)
                     && (!this.insideHitboxOnly.isToggled() || !(dist > 0.1F))
                     && (e != viewEntity.ridingEntity || best == null)) {
                     boolean living = e instanceof EntityLivingBase;
                     int hurt = living ? ((EntityLivingBase)e).hurtTime : Integer.MAX_VALUE;
                     float hp = living ? ((EntityLivingBase)e).getHealth() : Float.POSITIVE_INFINITY;
                     boolean take = false;
                     if (best == null) {
                        take = true;
                     } else if (living && !bestLiving) {
                        take = true;
                     } else if (living == bestLiving) {
                        if (!living) {
                           take = dist < bestDist;
                        } else if (modeSel == 0) {
                           if (hurt < bestHurt) {
                              take = true;
                           } else if (hurt == bestHurt && dist < bestDist) {
                              take = true;
                           }
                        } else if (hp < bestHp) {
                           take = true;
                        } else if (hp == bestHp && dist < bestDist) {
                           take = true;
                        }
                     }

                     if (take) {
                        best = e;
                        bestHit = inside ? (hit == null ? eyes : hit.hitVec) : hit.hitVec;
                        bestDist = dist;
                        bestLiving = living;
                        bestHurt = hurt;
                        bestHp = hp;
                     }
                  }
               }
            }
         }

         if (best != null && reach > 3.0 && bestDist > 3.0 && !mc.playerController.extendedReach()) {
            mc.objectMouseOver = new MovingObjectPosition(MovingObjectType.MISS, bestHit, null, new BlockPos(bestHit));
         } else {
            if (best != null) {
               mc.objectMouseOver = new MovingObjectPosition(best, bestHit);
               if (best instanceof EntityLivingBase || best instanceof EntityItemFrame) {
                  mc.pointedEntity = best;
               }
            }
         }
      }
   }
}
