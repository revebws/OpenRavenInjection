package keystrokesmod.mixin.impl.render;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.nio.FloatBuffer;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.combat.AimAssist;
import keystrokesmod.module.impl.render.Freelook;
import keystrokesmod.utility.CameraFrustum;
import net.minecraft.client.renderer.ActiveRenderInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ActiveRenderInfo.class)
public class MixinActiveRenderInfo {
   @Shadow
   @Final
   private static FloatBuffer MODELVIEW;
   @Shadow
   @Final
   private static FloatBuffer PROJECTION;

   @Inject(method = "updateRenderInfo", at = @At("RETURN"))
   private static void captureCameraMatrices(CallbackInfo ci) {
      CameraFrustum.captureMatrix(2982, MODELVIEW);
      CameraFrustum.captureMatrix(2983, PROJECTION);
   }

   @ModifyExpressionValue(method = "updateRenderInfo", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/player/EntityPlayer;rotationYaw:F"))
   private static float redirectRotationYaw(float original) {
      if (ModuleManager.freelook != null && ModuleManager.freelook.isEnabled() && Freelook.perspectiveToggled) {
         return Freelook.cameraYaw;
      }

      AimAssist aimAssist = ModuleManager.aimAssist;
      return aimAssist != null && aimAssist.isDetachedCameraActive() ? aimAssist.getCameraYaw() : original;
   }

   @ModifyExpressionValue(method = "updateRenderInfo", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/player/EntityPlayer;rotationPitch:F"))
   private static float redirectRotationPitch(float original) {
      if (ModuleManager.freelook != null && ModuleManager.freelook.isEnabled() && Freelook.perspectiveToggled) {
         return Freelook.cameraPitch;
      }

      AimAssist aimAssist = ModuleManager.aimAssist;
      return aimAssist != null && aimAssist.isDetachedCameraActive() ? aimAssist.getCameraPitch() : original;
   }
}
