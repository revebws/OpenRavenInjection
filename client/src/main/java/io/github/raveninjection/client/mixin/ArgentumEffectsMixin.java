package io.github.raveninjection.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import io.github.raveninjection.client.runtime.Lifecycle;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.render.ChestESP;
import keystrokesmod.module.impl.render.ItemPhysics;
import keystrokesmod.module.impl.render.MobESP;
import keystrokesmod.module.impl.render.PlayerESP;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "dev.rdh.argentum.impl.render.entity.instancing.EntityInstancing", remap = false)
public abstract class ArgentumEffectsMixin {
   @Inject(method = "beginEntity", at = @At("HEAD"), cancellable = true, remap = false)
   private void raveninjection$entity(CallbackInfoReturnable<Object> cir, @Local(argsOnly = true, ordinal = 0) boolean player) {
      if (Lifecycle.initialized()) {
         boolean customPass = PlayerESP.renderingOutlinePass || MobESP.renderingOutlinePass;
         boolean playerEffect = player
            && (ModuleManager.chams != null && ModuleManager.chams.isEnabled() || ModuleManager.ghostHand != null && ModuleManager.ghostHand.hasTransparency());
         boolean mobEffect = !player && ModuleManager.mobESP != null && ModuleManager.mobESP.isEnabled() && ModuleManager.mobESP.chams.isToggled();
         if (customPass || playerEffect || mobEffect) {
            cir.setReturnValue(null);
         }
      }
   }

   @Inject(method = "beginBlockEntity", at = @At("HEAD"), cancellable = true, remap = false)
   private void raveninjection$chest(CallbackInfoReturnable<Object> cir) {
      if (Lifecycle.initialized()) {
         if (ModuleManager.getModule(ChestESP.class) instanceof ChestESP chest && chest.isEnabled() && chest.hasChams()) {
            cir.setReturnValue(null);
         }
      }
   }

   @Inject(method = "beginItemEntity", at = @At("HEAD"), cancellable = true, remap = false)
   private void raveninjection$item(CallbackInfoReturnable<Object> cir) {
      if (Lifecycle.initialized() && ItemPhysics.instance != null) {
         cir.setReturnValue(null);
      }
   }
}
