package io.github.raveninjection.client.stream.mixin;

import io.github.raveninjection.client.stream.StreamRenderer;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(World.class)
public abstract class StreamWeatherWorldMixin {
   @Inject(method = "setLastLightningBolt", at = @At("HEAD"))
   private void ravenstream$flash(int value, CallbackInfo callback) {
      StreamRenderer.weatherFlash((World)(Object)this, value);
   }
}
