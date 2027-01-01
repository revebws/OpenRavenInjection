package io.github.raveninjection.client.mixin;

import io.github.raveninjection.client.runtime.Lifecycle;
import keystrokesmod.module.ModuleManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "dev.rdh.argentum.impl.render.terrain.ArgentumWorldRenderer", remap = false)
public abstract class ArgentumVisibilityMixin {
   @Inject(method = "isEntityVisible", at = @At("HEAD"), cancellable = true, remap = false)
   private void raveninjection$chams(Entity entity, CallbackInfoReturnable<Boolean> cir) {
      if (Lifecycle.initialized()) {
         if (entity instanceof EntityPlayer) {
            if (ModuleManager.chams != null && ModuleManager.chams.isEnabled()) {
               cir.setReturnValue(true);
            }
         } else if (entity instanceof EntityLivingBase living
            && ModuleManager.mobESP != null
            && ModuleManager.mobESP.isEnabled()
            && ModuleManager.mobESP.shouldApplyChamsTo(living)) {
            cir.setReturnValue(true);
         }
      }
   }
}
