package io.github.raveninjection.client.stream.mixin;

import io.github.raveninjection.client.stream.CleanChunkEvents;
import io.github.raveninjection.hook.StreamBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.impl.render.chunk.RenderSectionManager", remap = false)
public abstract class StreamArgentumSectionsMixin {
   @Inject(method = "onChunkAdded", at = @At("RETURN"), remap = false)
   private void ravenstream$loaded(int x, int z, CallbackInfo callback) {
      if (!StreamBridge.clean()) {
         CleanChunkEvents.change(this, x, z, true);
      }
   }

   @Inject(method = "onChunkRemoved", at = @At("RETURN"), remap = false)
   private void ravenstream$unloaded(int x, int z, CallbackInfo callback) {
      if (!StreamBridge.clean()) {
         CleanChunkEvents.change(this, x, z, false);
      }
   }
}
