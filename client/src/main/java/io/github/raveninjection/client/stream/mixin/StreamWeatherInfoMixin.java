package io.github.raveninjection.client.stream.mixin;

import io.github.raveninjection.client.stream.StreamRenderer;
import net.minecraft.world.storage.WorldInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldInfo.class)
public abstract class StreamWeatherInfoMixin {
   @Inject(method = "setRaining", at = @At("RETURN"))
   private void ravenstream$rainFlag(CallbackInfo callback) {
      StreamRenderer.serverWeatherCommand((WorldInfo)(Object)this, 1);
   }

   @Inject(method = "setThundering", at = @At("RETURN"))
   private void ravenstream$thunderFlag(CallbackInfo callback) {
      StreamRenderer.serverWeatherCommand((WorldInfo)(Object)this, 2);
   }

   @Inject(method = "setRainTime", at = @At("RETURN"))
   private void ravenstream$rainTime(CallbackInfo callback) {
      StreamRenderer.serverWeatherCommand((WorldInfo)(Object)this, 3);
   }

   @Inject(method = "setThunderTime", at = @At("RETURN"))
   private void ravenstream$thunderTime(CallbackInfo callback) {
      StreamRenderer.serverWeatherCommand((WorldInfo)(Object)this, 4);
   }

   @Inject(method = "setCleanWeatherTime", at = @At("RETURN"))
   private void ravenstream$clearTime(CallbackInfo callback) {
      StreamRenderer.serverWeatherCommand((WorldInfo)(Object)this, 5);
   }
}
