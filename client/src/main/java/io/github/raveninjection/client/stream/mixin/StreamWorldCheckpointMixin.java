package io.github.raveninjection.client.stream.mixin;

import io.github.raveninjection.client.stream.StreamRenderer;
import net.minecraft.client.renderer.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class StreamWorldCheckpointMixin {
   @Inject(method = "updateCameraAndRender", at = @At("HEAD"))
   private void ravenstream$begin(float partial, long finish, CallbackInfo callback) {
      StreamRenderer.frameBegin();
   }

   @Inject(
      method = "updateCameraAndRender",
      at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/EntityRenderer;renderEndNanoTime:J", opcode = 181, ordinal = 0)
   )
   private void ravenstream$world(float partial, long finish, CallbackInfo callback) {
      StreamRenderer.captureWorld();
   }
}
