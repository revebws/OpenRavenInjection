package keystrokesmod.mixin.impl.entity;

import com.google.common.collect.Maps;
import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.platform.NativeHooks;
import java.util.Map;
import keystrokesmod.event.JumpEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.PrePlayerMovementInputEvent;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.client.Settings;
import keystrokesmod.utility.RotationUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = EntityLivingBase.class, priority = 900)
public abstract class MixinEntityLivingBase extends Entity {
   private final Map<Integer, PotionEffect> activePotionsMap = Maps.newHashMap();
   @Shadow
   public float rotationYawHead;
   @Shadow
   public float renderYawOffset;
   @Shadow
   public float swingProgress;

   public MixinEntityLivingBase(World worldIn) {
      super(worldIn);
   }

   @Shadow
   public PotionEffect getActivePotionEffect(Potion potionIn) {
      return this.activePotionsMap.get(potionIn.id);
   }

   @Shadow
   public boolean isPotionActive(Potion potionIn) {
      return this.activePotionsMap.containsKey(potionIn.id);
   }

   @Inject(method = "updateDistance", at = @At("HEAD"), cancellable = true)
   protected void injectUpdateDistance(float p_110146_1_, float p_110146_2_, CallbackInfoReturnable<Float> cir) {
      float rotationYaw = this.rotationYaw;
      if (Settings.fullBody != null
         && Settings.rotateBody != null
         && !Settings.fullBody.isToggled()
         && Settings.rotateBody.isToggled()
         && (EntityLivingBase)(Object)this instanceof EntityPlayerSP
         && PreMotionEvent.setRenderYaw()) {
         if (this.swingProgress > 0.0F) {
            p_110146_1_ = RotationUtils.renderYaw;
         }

         rotationYaw = RotationUtils.renderYaw;
         this.rotationYawHead = RotationUtils.renderYaw;
      }

      float f = MathHelper.wrapAngleTo180_float(p_110146_1_ - this.renderYawOffset);
      this.renderYawOffset += f * 0.3F;
      float f1 = MathHelper.wrapAngleTo180_float(rotationYaw - this.renderYawOffset);
      boolean flag = f1 < 90.0F || f1 >= 90.0F;
      if (f1 < -75.0F) {
         f1 = -75.0F;
      }

      if (f1 >= 75.0F) {
         f1 = 75.0F;
      }

      this.renderYawOffset = rotationYaw - f1;
      if (f1 * f1 > 2500.0F) {
         this.renderYawOffset += f1 * 0.2F;
      }

      if (flag) {
         p_110146_2_ *= -1.0F;
      }

      cir.setReturnValue(p_110146_2_);
   }

   @Shadow
   protected float getJumpUpwardsMotion() {
      return 0.42F;
   }

   @Overwrite
   public void jump() {
      JumpEvent jumpEvent = new JumpEvent((EntityLivingBase)(Object)this, this.getJumpUpwardsMotion(), this.rotationYaw, this.isSprinting());
      NativeEvents.EVENT_BUS.post(jumpEvent);
      if (!jumpEvent.isCanceled()) {
         this.motionY = jumpEvent.getMotionY();
         if (this.isPotionActive(Potion.jump)) {
            this.motionY = this.motionY + (this.getActivePotionEffect(Potion.jump).getAmplifier() + 1) * 0.1F;
         }

         if (jumpEvent.applySprint()) {
            float f = jumpEvent.getYaw() * (float) (Math.PI / 180.0);
            this.motionX = this.motionX - MathHelper.sin(f) * 0.2F;
            this.motionZ = this.motionZ + MathHelper.cos(f) * 0.2F;
         }

         this.isAirBorne = true;
         NativeHooks.onLivingJump((EntityLivingBase)(Object)this);
      }
   }

   @Inject(method = "isPotionActive(Lnet/minecraft/potion/Potion;)Z", at = @At("HEAD"), cancellable = true)
   private void isPotionActive(Potion p_isPotionActive_1_, CallbackInfoReturnable<Boolean> callbackInfoReturnable) {
      if ((Object)this == Minecraft.getMinecraft().thePlayer) {
         if (ModuleManager.antiDebuff != null
            && ModuleManager.antiDebuff.isEnabled()
            && (
               p_isPotionActive_1_ == Potion.confusion && ModuleManager.antiDebuff.removeNausea.isToggled()
                  || p_isPotionActive_1_ == Potion.blindness && ModuleManager.antiDebuff.removeBlindness.isToggled()
            )
            && ModuleManager.antiDebuff.removeSideEffects.isToggled()) {
            callbackInfoReturnable.setReturnValue(false);
         }
      }
   }

   @Redirect(method = "onLivingUpdate", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;moveEntityWithHeading(FF)V"))
   private void onMoveEntityWithHeadingRedirect(EntityLivingBase self, float originalStrafing, float originalForward) {
      if (self instanceof EntityPlayerSP) {
         PrePlayerMovementInputEvent event = new PrePlayerMovementInputEvent(originalForward, originalStrafing);
         NativeEvents.EVENT_BUS.post(event);
         self.moveEntityWithHeading(event.strafe, event.forward);
      } else {
         self.moveEntityWithHeading(originalStrafing, originalForward);
      }
   }
}
