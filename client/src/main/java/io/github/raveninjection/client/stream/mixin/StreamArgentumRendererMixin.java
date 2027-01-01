package io.github.raveninjection.client.stream.mixin;

import io.github.raveninjection.client.stream.ArgentumWorldView;
import io.github.raveninjection.hook.StreamBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.impl.render.terrain.SimpleWorldRenderer", remap = false)
public abstract class StreamArgentumRendererMixin {
   @Inject(method = "processChunkEvents", at = @At("HEAD"), cancellable = true, remap = false)
   private void ravenstream$events(CallbackInfo callback) {
      if (StreamBridge.clean()) {
         ArgentumWorldView.applyChunks(this);
         callback.cancel();
      }
   }

   @ModifyVariable(method = "setupTerrain", at = @At("HEAD"), argsOnly = true, ordinal = 1, remap = false)
   private boolean ravenstream$initialChunks(boolean immediate) {
      return immediate || StreamBridge.clean() && ArgentumWorldView.initialFrame(this);
   }

   @Inject(method = "setupTerrain", at = @At("RETURN"), remap = false)
   private void ravenstream$ready(CallbackInfo callback) {
      if (StreamBridge.clean()) {
         ArgentumWorldView.frameReady(this);
      }
   }
}
