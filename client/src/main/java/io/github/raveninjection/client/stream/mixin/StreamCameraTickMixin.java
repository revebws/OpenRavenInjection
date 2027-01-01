package io.github.raveninjection.client.stream.mixin;

import io.github.raveninjection.client.stream.StreamRenderer;
import net.minecraft.client.renderer.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class StreamCameraTickMixin {
   @Inject(method = "updateRenderer", at = @At("HEAD"))
   private void ravenstream$beforeCamera(CallbackInfo callback) {
      StreamRenderer.beforeCameraRendererTick((EntityRenderer)(Object)this);
   }

   @Inject(method = "updateRenderer", at = @At("RETURN"))
   private void ravenstream$afterCamera(CallbackInfo callback) {
      StreamRenderer.afterCameraRendererTick((EntityRenderer)(Object)this);
   }
}
