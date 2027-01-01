package keystrokesmod.mixin.impl.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.combat.AimAssist;
import keystrokesmod.module.impl.render.Freelook;
import keystrokesmod.utility.RotationUtils;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderManager.class)
public class MixinRenderManager {
   @Shadow
   private float playerViewX;
   @Shadow
   private float playerViewY;
   @Unique
   private float cachedPrevRotationPitch;
   @Unique
   private float cachedRotationPitch;

   @Inject(method = "renderEntityStatic", at = @At("HEAD"))
   public void renderEntityStaticPre(Entity entity, float n, boolean b, CallbackInfoReturnable<Boolean> callbackInfoReturnable) {
      if (entity instanceof EntityPlayerSP && PreMotionEvent.setRenderYaw()) {
         EntityPlayerSP player = (EntityPlayerSP)entity;
         this.cachedRotationPitch = player.rotationPitch;
         this.cachedPrevRotationPitch = player.prevRotationPitch;
         player.prevRotationPitch = RotationUtils.prevRenderPitch;
         player.rotationPitch = RotationUtils.renderPitch;
      }
   }

   @Inject(method = "renderEntityStatic", at = @At("RETURN"))
   public void renderEntityStaticPost(Entity entity, float n, boolean b, CallbackInfoReturnable<Boolean> callbackInfoReturnable) {
      if (entity instanceof EntityPlayerSP && PreMotionEvent.setRenderYaw()) {
         EntityPlayerSP player = (EntityPlayerSP)entity;
         player.prevRotationPitch = this.cachedPrevRotationPitch;
         player.rotationPitch = this.cachedRotationPitch;
      }
   }

   @WrapOperation(
      method = "cacheActiveRenderInfo",
      at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/entity/RenderManager;playerViewX:F", opcode = 181)
   )
   private void freelookRedirectPlayerViewX(RenderManager rm, float value, Operation<Void> original) {
      if (ModuleManager.freelook != null && ModuleManager.freelook.isEnabled() && Freelook.perspectiveToggled) {
         original.call(new Object[]{rm, Freelook.cameraPitch});
      } else {
         AimAssist aimAssist = ModuleManager.aimAssist;
         original.call(new Object[]{rm, aimAssist != null && aimAssist.isDetachedCameraActive() ? aimAssist.getCameraPitch() : value});
      }
   }

   @WrapOperation(
      method = "cacheActiveRenderInfo",
      at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/entity/RenderManager;playerViewY:F", opcode = 181)
   )
   private void freelookRedirectPlayerViewY(RenderManager rm, float value, Operation<Void> original) {
      if (ModuleManager.freelook != null && ModuleManager.freelook.isEnabled() && Freelook.perspectiveToggled) {
         original.call(new Object[]{rm, Freelook.cameraYaw});
      } else {
         AimAssist aimAssist = ModuleManager.aimAssist;
         original.call(new Object[]{rm, aimAssist != null && aimAssist.isDetachedCameraActive() ? aimAssist.getCameraYaw() : value});
      }
   }
}
