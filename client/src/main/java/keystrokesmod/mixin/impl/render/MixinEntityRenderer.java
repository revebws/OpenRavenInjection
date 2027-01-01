package keystrokesmod.mixin.impl.render;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.runtime.MouseRotationScope;
import keystrokesmod.event.PostMouseSelectionEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.lazify.LazifyClient;
import keystrokesmod.mixin.interfaces.ISaturationRenderer;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.combat.AimAssist;
import keystrokesmod.module.impl.movement.Timer;
import keystrokesmod.module.impl.render.Freelook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.ShaderGroup;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public class MixinEntityRenderer implements ISaturationRenderer {
   @Shadow
   private ShaderGroup theShaderGroup;
   @Unique
   private ShaderGroup raven$saturationShader;

   @Inject(method = "isShaderActive", at = @At("HEAD"), cancellable = true)
   private void onIsShaderActive(CallbackInfoReturnable<Boolean> cir) {
      if (this.raven$saturationShader != null && OpenGlHelper.shadersSupported) {
         cir.setReturnValue(true);
      }
   }

   @Inject(method = "getShaderGroup", at = @At("HEAD"), cancellable = true)
   private void onGetShaderGroup(CallbackInfoReturnable<ShaderGroup> cir) {
      if (this.raven$saturationShader != null && OpenGlHelper.shadersSupported && this.theShaderGroup == null) {
         cir.setReturnValue(this.raven$saturationShader);
      }
   }

   @Inject(
      method = "updateShaderGroupSize",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/RenderGlobal;createBindEntityOutlineFbs(II)V")
   )
   private void onUpdateShaderGroupSize(int width, int height, CallbackInfo ci) {
      if (this.raven$saturationShader != null) {
         this.raven$saturationShader.createBindFramebuffers(width, height);
      }
   }

   @Inject(
      method = "updateCameraAndRender",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/RenderGlobal;renderEntityOutlineFramebuffer()V", shift = Shift.AFTER)
   )
   private void onRenderSaturation(float partialTicks, long nanoTime, CallbackInfo ci) {
      if (this.raven$saturationShader != null) {
         GlStateManager.matrixMode(5890);
         GlStateManager.pushMatrix();
         GlStateManager.loadIdentity();
         this.raven$saturationShader.loadShaderGroup(partialTicks);
         GlStateManager.popMatrix();
      }
   }

   @ModifyArg(
      method = "updateCameraAndRender",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;renderWorld(FJ)V"),
      index = 0
   )
   private float raven$timerWorldPartialTicks(float partialTicks) {
      return Timer.getWorldRenderPartialTicks(partialTicks);
   }

   @Override
   public ShaderGroup raven$getSaturationShader() {
      return this.raven$saturationShader;
   }

   @Override
   public void raven$setSaturationShader(ShaderGroup shader) {
      this.raven$saturationShader = shader;
   }

   @WrapOperation(method = "hurtCameraEffect", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;rotate(FFFF)V"))
   public void injectNoHurtCam(float angle, float x, float y, float z, Operation<Void> original) {
      if (LazifyClient.noHurtCamEnabled()) {
         angle = 0.0F;
      }

      if (ModuleManager.noHurtCam != null && ModuleManager.noHurtCam.isEnabled()) {
         angle = (float)(angle / 14.0F * ModuleManager.noHurtCam.multiplier.getInput());
      }

      original.call(new Object[]{angle, x, y, z});
   }

   @Inject(method = "getFOVModifier", at = @At("RETURN"), cancellable = true)
   private void lazify$slownessFov(float partial, boolean useSetting, CallbackInfoReturnable<Float> callback) {
      if (useSetting && LazifyClient.antiDebuffEnabled() && Minecraft.getMinecraft().thePlayer != null) {
         PotionEffect effect = Minecraft.getMinecraft().thePlayer.getActivePotionEffect(Potion.moveSlowdown);
         if (effect != null) {
            float multiplier = 1.0F - (effect.getAmplifier() + 1) * 0.075F;
            if (multiplier > 0.0F) {
               callback.setReturnValue((Float)callback.getReturnValue() / multiplier);
            }
         }
      }
   }

   @WrapOperation(method = "orientCamera", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Vec3;distanceTo(Lnet/minecraft/util/Vec3;)D"))
   public double injectNoCameraClip(Vec3 raytrace, Vec3 original, Operation<Double> operation) {
      if (ModuleManager.noCameraClip != null && ModuleManager.noCameraClip.isEnabled()) {
         return ModuleManager.extendCamera != null && ModuleManager.extendCamera.isEnabled() ? ModuleManager.extendCamera.distance.getInput() : 4.0;
      } else {
         return (Double)operation.call(new Object[]{raytrace, original});
      }
   }

   @ModifyExpressionValue(method = "orientCamera", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;rotationYaw:F"))
   private float freelookRotationYaw(float original) {
      if (ModuleManager.freelook != null && ModuleManager.freelook.isEnabled() && Freelook.perspectiveToggled) {
         return Freelook.cameraYaw;
      }

      AimAssist aimAssist = ModuleManager.aimAssist;
      return aimAssist != null && aimAssist.isDetachedCameraActive() ? aimAssist.getCameraYaw() : original;
   }

   @ModifyExpressionValue(method = "orientCamera", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;prevRotationYaw:F"))
   private float freelookPrevRotationYaw(float original) {
      if (ModuleManager.freelook != null && ModuleManager.freelook.isEnabled() && Freelook.perspectiveToggled) {
         return Freelook.cameraYaw;
      }

      AimAssist aimAssist = ModuleManager.aimAssist;
      return aimAssist != null && aimAssist.isDetachedCameraActive() ? aimAssist.getPrevCameraYaw() : original;
   }

   @ModifyExpressionValue(method = "orientCamera", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;rotationPitch:F"))
   private float freelookRotationPitch(float original) {
      if (ModuleManager.freelook != null && ModuleManager.freelook.isEnabled() && Freelook.perspectiveToggled) {
         return Freelook.cameraPitch;
      }

      AimAssist aimAssist = ModuleManager.aimAssist;
      return aimAssist != null && aimAssist.isDetachedCameraActive() ? aimAssist.getCameraPitch() : original;
   }

   @ModifyExpressionValue(method = "orientCamera", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;prevRotationPitch:F"))
   private float freelookPrevRotationPitch(float original) {
      if (ModuleManager.freelook != null && ModuleManager.freelook.isEnabled() && Freelook.perspectiveToggled) {
         return Freelook.cameraPitch;
      }

      AimAssist aimAssist = ModuleManager.aimAssist;
      return aimAssist != null && aimAssist.isDetachedCameraActive() ? aimAssist.getPrevCameraPitch() : original;
   }

   @ModifyExpressionValue(method = "updateCameraAndRender", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;inGameHasFocus:Z"))
   private boolean freelookOverrideMouse(boolean original) {
      return original && Freelook.overrideMouse(Minecraft.getMinecraft());
   }

   @Inject(method = "updateCameraAndRender", at = @At("HEAD"))
   private void raven$resetMouseScope(float partialTicks, long nanoTime, CallbackInfo ci) {
      MouseRotationScope.clear();
   }

   @Inject(method = "updateCameraAndRender", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/EntityPlayerSP;setAngles(FF)V"))
   private void raven$beginMouseScope(float partialTicks, long nanoTime, CallbackInfo ci) {
      MouseRotationScope.begin();
   }

   @Inject(
      method = "updateCameraAndRender",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/EntityPlayerSP;setAngles(FF)V", shift = Shift.AFTER)
   )
   private void raven$endMouseScope(float partialTicks, long nanoTime, CallbackInfo ci) {
      MouseRotationScope.clear();
   }

   @WrapOperation(
      method = "setupFog",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;isPotionActive(Lnet/minecraft/potion/Potion;)Z")
   )
   private boolean redirectSetupFog(EntityLivingBase entity, Potion potion, Operation<Boolean> original) {
      return entity == Minecraft.getMinecraft().thePlayer && ModuleManager.antiDebuff != null && ModuleManager.antiDebuff.canRemoveBlindness(potion)
         ? false
         : (Boolean)original.call(new Object[]{entity, potion});
   }

   @WrapOperation(
      method = "updateFogColor",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;isPotionActive(Lnet/minecraft/potion/Potion;)Z")
   )
   private boolean redirectFogColor(EntityLivingBase entity, Potion potion, Operation<Boolean> original) {
      return entity == Minecraft.getMinecraft().thePlayer && ModuleManager.antiDebuff != null && ModuleManager.antiDebuff.canRemoveBlindness(potion)
         ? false
         : (Boolean)original.call(new Object[]{entity, potion});
   }

   @WrapOperation(
      method = "setupCameraTransform",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/EntityPlayerSP;isPotionActive(Lnet/minecraft/potion/Potion;)Z")
   )
   private boolean redirectSetupCameraTransform(EntityPlayerSP entity, Potion potion, Operation<Boolean> original) {
      return entity == Minecraft.getMinecraft().thePlayer && ModuleManager.antiDebuff != null && ModuleManager.antiDebuff.canRemoveNausea(potion)
         ? false
         : (Boolean)original.call(new Object[]{entity, potion});
   }

   @Inject(method = "renderWorld", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;getMouseOver(F)V", shift = Shift.AFTER))
   private void onRenderWorld(float partialTicks, long finishTimeNano, CallbackInfo ci) {
      NativeEvents.EVENT_BUS.post(new PostMouseSelectionEvent());
   }

   @Inject(method = "getMouseOver", at = @At("HEAD"))
   private void onGetMouseOverHead(float partialTicks, CallbackInfo ci) {
      if (ModuleManager.timerRange != null && ModuleManager.timerRange.isEnabled()) {
         ModuleManager.timerRange.onMouseOver();
      }

      if (ModuleManager.fastPlace != null && ModuleManager.fastPlace.isEnabled()) {
         ModuleManager.fastPlace.onMouseOver();
      }

      if (ModuleManager.autoClicker != null && ModuleManager.autoClicker.isEnabled()) {
         ModuleManager.autoClicker.onMouseOver();
      }

      RotationHelper rh = RotationHelper.get();
      if (!rh.swappedForMouseOver) {
         Minecraft mc = Minecraft.getMinecraft();
         Entity view = mc.getRenderViewEntity();
         if (view != null && rh.isActive()) {
            Float yaw = rh.getServerYaw();
            Float pitch = rh.getServerPitch();
            if (yaw != null && !yaw.isNaN() && pitch != null && !pitch.isNaN()) {
               rh.beginSwap(view, yaw, pitch, true);
               rh.swappedForMouseOver = true;
            }
         }
      }
   }

   @Inject(method = "getMouseOver", at = @At(value = "INVOKE", target = "Lnet/minecraft/profiler/Profiler;endSection()V", shift = Shift.BEFORE))
   private void onGetMouseOverBeforeEndSection(float partialTicks, CallbackInfo ci) {
      if (ModuleManager.bedAura != null && ModuleManager.bedAura.shouldOverrideMouseOver()) {
         ModuleManager.bedAura.modifyMouseOverFromGetMouseOver(partialTicks);
      } else if (ModuleManager.killAura != null && ModuleManager.killAura.shouldOverrideMouseOver()) {
         ModuleManager.killAura.modifyMouseOverFromGetMouseOver(partialTicks);
      } else if (ModuleManager.ghostHand != null && ModuleManager.ghostHand.shouldOverrideMouseOver()) {
         ModuleManager.ghostHand.modifyMouseOverFromGetMouseOver(partialTicks);
      } else {
         if (ModuleManager.piercing != null && ModuleManager.piercing.shouldOverrideMouseOver()) {
            ModuleManager.piercing.modifyMouseOverFromGetMouseOver(partialTicks);
         }
      }
   }

   @Inject(method = "getMouseOver", at = @At("RETURN"))
   private void onGetMouseOverReturn(float partialTicks, CallbackInfo ci) {
      RotationHelper rh = RotationHelper.get();
      if (rh.swappedForMouseOver) {
         Entity view = Minecraft.getMinecraft().getRenderViewEntity();
         if (view != null) {
            rh.endSwap(view);
         }

         rh.swappedForMouseOver = false;
      }
   }
}
