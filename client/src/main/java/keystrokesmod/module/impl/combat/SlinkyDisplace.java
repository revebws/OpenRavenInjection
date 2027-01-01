package keystrokesmod.module.impl.combat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import keystrokesmod.Raven;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.lag.api.EnumLagDirection;
import keystrokesmod.lag.api.LagRequest;
import keystrokesmod.lag.timeout.ModuleBackedTimeout;
import keystrokesmod.mixin.impl.accessor.IAccessorEntityOtherPlayerMP;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;

final class SlinkyDisplace {
   static final String[] DIRECTIONS = new String[]{"Left", "Right", "Random", "Strafe", "Strafe (inverted)", "Void"};
   private static final int VOID = 5;
   private final Displace owner;
   private final Minecraft mc = Minecraft.getMinecraft();
   private final List<Setting> settings = new ArrayList<>();
   private final GroupSetting group;
   private final SliderSetting direction;
   private final ButtonSetting lastStrafe;
   private final SliderSetting cooldown;
   private final ButtonSetting notTakingKnockback;
   private final ButtonSetting facingAway;
   private LagRequest blink;
   private boolean packetPending;
   private boolean active;
   private boolean wasActive;
   private boolean inputSeen;
   private int inputTicks;
   private int activationTicks;
   private int movementDirection;
   private float retainedYaw;
   private float retainedPitch;
   private float pendingYaw;
   private float pendingPitch;

   SlinkyDisplace(Displace displace) {
      this.owner = displace;
      this.group = this.add(new GroupSetting("Slinky"));
      this.group.setOpened(true);
      this.direction = this.add(new SliderSetting(this.group, "Slinky direction", 0, DIRECTIONS));
      this.lastStrafe = this.add(new ButtonSetting(this.group, "Use last strafe direction", false));
      this.cooldown = this.add(new SliderSetting(this.group, "Slinky cooldown", " ticks", 5.0, 0.0, 50.0, 1.0));
      this.notTakingKnockback = this.add(new ButtonSetting(this.group, "Not taking knockback", false));
      this.facingAway = this.add(new ButtonSetting(this.group, "Target facing away", false));
   }

   private <T extends Setting> T add(T setting) {
      this.settings.add(setting);
      this.owner.registerSetting(setting);
      return (T)setting;
   }

   void visibility(boolean flag) {
      for (Setting setting : this.settings) {
         setting.setVisible(flag, this.owner);
      }

      if (flag) {
         int input = (int)this.direction.getInput();
         this.lastStrafe.setVisible(input == 3 || input == 4, this.owner);
      }
   }

   boolean voidDirection() {
      return (int)this.direction.getInput() == 5;
   }

   boolean attacking() {
      return this.active || this.wasActive;
   }

   static int direction(int index, int index2, boolean flag) {
      switch (index) {
         case 0:
            return -1;
         case 1:
            return 1;
         case 2:
            return flag ? 1 : -1;
         case 3:
            return index2;
         case 4:
            return -index2;
         default:
            throw new IllegalArgumentException("direction");
      }
   }

   boolean preAttack(MovingObjectPosition movingObjectPosition) {
      if (this.active) {
         return true;
      }

      if (Utils.nullCheck()
         && movingObjectPosition != null
         && movingObjectPosition.typeOfHit == MovingObjectType.ENTITY
         && movingObjectPosition.entityHit instanceof EntityOtherPlayerMP) {
         EntityPlayer entityHit2 = (EntityPlayer)movingObjectPosition.entityHit;
         if (!this.hostile(entityHit2)) {
            return false;
         }

         this.inputSeen = true;
         if (this.wasActive || this.inputTicks < 9 || this.cooldown.getInput() > this.activationTicks) {
            return false;
         }

         if (ModuleManager.timerRange != null && ModuleManager.timerRange.frozenOrAdvancing()) {
            return false;
         }

         if (this.notTakingKnockback.isToggled() && this.reducing(movingObjectPosition)) {
            return false;
         }

         if (this.owner.requiresWeapon() && !Utils.holdingWeapon()) {
            return false;
         }

         boolean knockbackModifier = EnchantmentHelper.getKnockbackModifier(this.mc.thePlayer) > 0;
         if (knockbackModifier || !this.owner.requiresKnockbackItem() && this.mc.thePlayer.isSprinting()) {
            if (!this.owner.canDisplace(entityHit2)) {
               return false;
            }

            float rotationYaw2 = this.mc.thePlayer.rotationYaw;
            float rotationPitch2 = this.mc.thePlayer.rotationPitch;
            if (this.facingAway.isToggled() && !(100.0F > Math.abs(MathHelper.wrapAngleTo180_float(serverYaw(entityHit2) - rotationYaw2)))) {
               return false;
            }

            ThreadLocalRandom threadLocalRandom = ThreadLocalRandom.current();
            int input = (int)this.direction.getInput();
            float value;
            if (input == 5) {
               Float bestVoidYaw = this.owner.findBestVoidYaw(entityHit2, rotationYaw2);
               if (bestVoidYaw == null) {
                  return false;
               }

               value = MathHelper.wrapAngleTo180_float(bestVoidYaw - rotationYaw2);
            } else {
               int index = direction(input, this.movementDirection, input == 2 && threadLocalRandom.nextBoolean());
               if (index == 0) {
                  return false;
               }

               value = (this.owner.flickAngle() - threadLocalRandom.nextFloat() * 10.0F) * index;
            }

            float value2 = 10.0F + threadLocalRandom.nextFloat() * 10.0F;
            if (!threadLocalRandom.nextBoolean()) {
               value2 = -value2;
            }

            this.retainedYaw = rotationYaw2;
            this.retainedPitch = rotationPitch2;
            this.pendingYaw = value;
            this.pendingPitch = value2;
            this.applyPending();
            this.active = true;
            this.activationTicks = 0;
            if (this.owner.hidesRotation()) {
               this.packetPending = true;
               this.startBlink();
            }

            this.owner.slinkyFlick(entityHit2, this.mc.thePlayer.rotationYaw);
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   void clickMouse() {
      if (this.inputTicks >= 10 && this.inputSeen) {
         this.inputTicks = 0;
      }
   }

   void rotation(ClientRotationEvent clientRotationEvent) {
      if (this.active && Utils.nullCheck()) {
         clientRotationEvent.claimExactRotations(
            this.mc.thePlayer.rotationYaw, MathHelper.clamp_float(this.mc.thePlayer.rotationPitch, -90.0F, 90.0F), true, this.owner
         );
      }
   }

   void update() {
      this.inputTicks++;
      this.activationTicks++;
      this.wasActive = this.active;
      this.inputSeen = false;
      if (!Utils.nullCheck()) {
         this.active = false;
      } else {
         float moveStrafing2 = this.mc.thePlayer.moveStrafing;
         int index = (moveStrafing2 > 0.0F ? 1 : 0) - (moveStrafing2 < 0.0F ? 1 : 0);
         if (!this.lastStrafe.isToggled() || index != 0) {
            this.movementDirection = index;
         }

         if (this.active) {
            this.pendingYaw = this.retainedYaw - this.mc.thePlayer.rotationYaw;
            this.pendingPitch = this.retainedPitch - this.mc.thePlayer.rotationPitch;
            this.applyPending();
            this.pendingYaw = this.pendingPitch = 0.0F;
            if (this.mc instanceof IAccessorMinecraft iAccessorMinecraft) {
               iAccessorMinecraft.setLeftClickCounter(0);
            }

            int keyCode = this.mc.gameSettings.keyBindAttack.getKeyCode();
            if (keyCode != 0) {
               KeyBinding.onTick(keyCode);
            }

            this.active = false;
         }
      }

      this.packetPending = this.wasActive && this.owner.hidesRotation();
      if (!this.packetPending) {
         this.releaseBlink();
      }

      if (!this.wasActive && !this.active) {
         this.owner.slinkyIdle();
      }
   }

   void clear() {
      this.releaseBlink();
      if (this.active && Utils.nullCheck()) {
         setRotation(this.mc.thePlayer, this.retainedYaw, this.retainedPitch);
      }

      this.packetPending = this.active = this.wasActive = this.inputSeen = false;
      this.inputTicks = this.activationTicks = this.movementDirection = 0;
      this.retainedYaw = this.retainedPitch = this.pendingYaw = this.pendingPitch = 0.0F;
   }

   private void applyPending() {
      float value = this.mc.gameSettings.mouseSensitivity * 0.6F + 0.2F;
      float value2 = value * value * value * 8.0F * 0.15F;
      float value3 = quantize(this.pendingYaw, value2);
      float value4 = quantize(this.pendingPitch, value2);
      this.pendingYaw -= value3;
      this.pendingPitch -= value4;
      if (value3 != 0.0F || value4 != 0.0F) {
         setRotation(this.mc.thePlayer, this.mc.thePlayer.rotationYaw + value3, this.mc.thePlayer.rotationPitch + value4);
      }
   }

   static float quantize(float value, float value2) {
      if (value2 != 0.0F && (!(-value2 < value) || !(value < value2))) {
         float value3 = value / value2;
         return (float)(value3 < 0.0F ? Math.ceil(value3) : Math.floor(value3)) * value2;
      } else {
         return 0.0F;
      }
   }

   private static void setRotation(EntityPlayerSP entityPlayerSP, float value, float value2) {
      entityPlayerSP.rotationYaw = value;
      entityPlayerSP.rotationPitch = MathHelper.clamp_float(value2, -90.0F, 90.0F);
      entityPlayerSP.prevRotationYaw = value;
      entityPlayerSP.prevRotationPitch = entityPlayerSP.rotationPitch;
   }

   private void startBlink() {
      this.releaseBlink();
      this.blink = new LagRequest(EnumLagDirection.ONLY_OUTBOUND, new ModuleBackedTimeout(this.owner));
      Raven.lagHandler.requestLag(this.blink);
   }

   private void releaseBlink() {
      if (this.blink != null) {
         this.blink.getTimeout().forceTimeOut();
         this.blink = null;
      }
   }

   private boolean hostile(EntityPlayer entityPlayer) {
      return !Utils.isFriended(entityPlayer) && (!this.owner.ignoresTeammates() || !Utils.isTeammate(entityPlayer)) && !AntiBot.isBot(entityPlayer);
   }

   private static float serverYaw(Entity entity) {
      return !(entity instanceof EntityOtherPlayerMP) ? entity.rotationYaw : (float)((IAccessorEntityOtherPlayerMP)entity).getOtherPlayerMPYaw();
   }

   private boolean reducing(MovingObjectPosition movingObjectPosition) {
      EntityPlayerSP thePlayer2 = this.mc.thePlayer;
      if (movingObjectPosition.hitVec == null) {
         return true;
      }

      Vec3 vec3 = new Vec3(thePlayer2.posX, thePlayer2.posY + 1.62, thePlayer2.posZ);
      float value = thePlayer2.onGround ? thePlayer2.getAIMoveSpeed() : 0.026F;
      double[] amounts = movement(thePlayer2.rotationYaw, thePlayer2.moveForward, thePlayer2.moveStrafing, value);
      double amount = thePlayer2.motionX + amounts[0];
      double amount2 = thePlayer2.motionZ + amounts[1];
      double amount3 = thePlayer2.motionX * 0.6 + amounts[0];
      double amount4 = thePlayer2.motionZ * 0.6 + amounts[1];
      double amount5 = squared(vec3.xCoord + amount3, vec3.yCoord + thePlayer2.motionY, vec3.zCoord + amount4, movingObjectPosition.hitVec);
      double amount6 = squared(vec3.xCoord + amount, vec3.yCoord + thePlayer2.motionY, vec3.zCoord + amount2, movingObjectPosition.hitVec);
      return amount6 > amount5;
   }

   static double[] movement(float value, float value2, float value3, float value4) {
      float value5 = value2 * 0.98F;
      float value6 = value3 * 0.98F;
      float value7 = value6 * value6 + value5 * value5;
      if (1.0E-4F > value7) {
         return new double[]{0.0, 0.0};
      }

      float value8 = value4 * Float.intBitsToFloat(1065353213);
      float value9 = Math.max(1.0F, (float)Math.sqrt(value7));
      value8 /= value9;
      value6 *= value8;
      value5 *= value8;
      float value10 = (float)(value * Math.PI / 180.0);
      float value11 = MathHelper.sin(value10);
      float value12 = MathHelper.cos(value10);
      return new double[]{value6 * value12 - value5 * value11, value5 * value12 + value6 * value11};
   }

   private static double squared(double amount, double amount2, double amount3, Vec3 vec3) {
      amount -= vec3.xCoord;
      amount2 -= vec3.yCoord;
      amount3 -= vec3.zCoord;
      return amount3 * amount3 + (amount * amount + amount2 * amount2);
   }
}
