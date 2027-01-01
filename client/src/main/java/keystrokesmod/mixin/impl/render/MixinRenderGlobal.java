package keystrokesmod.mixin.impl.render;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.render.Freelook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = RenderGlobal.class, priority = 2000)
public abstract class MixinRenderGlobal {
   @Shadow
   private Minecraft mc;

   @WrapMethod(method = "setupTerrain(Lnet/minecraft/entity/Entity;DLnet/minecraft/client/renderer/culling/ICamera;IZ)V")
   private void raveninjection$terrainCamera(Entity entity, double partial, ICamera camera, int frame, boolean spectator, Operation<Void> original) {
      boolean freelook = ModuleManager.freelook != null && ModuleManager.freelook.isEnabled() && Freelook.perspectiveToggled;
      boolean detached = ModuleManager.aimAssist != null && ModuleManager.aimAssist.isDetachedCameraActive();
      if (entity == this.mc.getRenderViewEntity() && (freelook || detached)) {
         float yaw = entity.rotationYaw;
         float pitch = entity.rotationPitch;
         float previousYaw = entity.prevRotationYaw;
         float previousPitch = entity.prevRotationPitch;

         try {
            entity.rotationYaw = entity.prevRotationYaw = freelook ? Freelook.cameraYaw : ModuleManager.aimAssist.getCameraYaw();
            entity.rotationPitch = entity.prevRotationPitch = freelook ? Freelook.cameraPitch : ModuleManager.aimAssist.getCameraPitch();
            original.call(new Object[]{entity, partial, camera, frame, spectator});
         } finally {
            entity.rotationYaw = yaw;
            entity.rotationPitch = pitch;
            entity.prevRotationYaw = previousYaw;
            entity.prevRotationPitch = previousPitch;
         }
      } else {
         original.call(new Object[]{entity, partial, camera, frame, spectator});
      }
   }
}
