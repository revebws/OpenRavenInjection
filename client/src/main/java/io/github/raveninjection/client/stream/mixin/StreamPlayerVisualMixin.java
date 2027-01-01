package io.github.raveninjection.client.stream.mixin;

import io.github.raveninjection.client.stream.StreamRenderer;
import net.minecraft.client.entity.EntityPlayerSP;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = EntityPlayerSP.class, priority = 800)
public abstract class StreamPlayerVisualMixin {
   @Inject(method = "updateEntityActionState", at = @At("HEAD"))
   private void ravenstream$beforeArms(CallbackInfo callback) {
      StreamRenderer.beforeCameraPlayerTick((EntityPlayerSP)(Object)this);
   }

   @Inject(method = "updateEntityActionState", at = @At("RETURN"))
   private void ravenstream$afterArms(CallbackInfo callback) {
      StreamRenderer.afterCameraPlayerTick((EntityPlayerSP)(Object)this);
   }

   @Inject(method = "onLivingUpdate", at = @At("HEAD"))
   private void ravenstream$before(CallbackInfo callback) {
      StreamRenderer.beforePlayerVisualTick((EntityPlayerSP)(Object)this);
   }

   @Inject(method = "onLivingUpdate", at = @At("RETURN"))
   private void ravenstream$after(CallbackInfo callback) {
      StreamRenderer.afterPlayerVisualTick((EntityPlayerSP)(Object)this);
   }
}
