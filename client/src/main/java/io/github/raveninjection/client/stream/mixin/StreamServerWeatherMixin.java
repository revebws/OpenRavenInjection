package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.stream.StreamRenderer;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(World.class)
public abstract class StreamServerWeatherMixin {
   @WrapMethod(method = "updateWeather")
   private void ravenstream$serverWeather(Operation<Void> original) {
      Object token = StreamRenderer.beginServerWeather((World)(Object)this);

      try {
         original.call(new Object[0]);
      } finally {
         StreamRenderer.endServerWeather(token);
      }
   }
}
