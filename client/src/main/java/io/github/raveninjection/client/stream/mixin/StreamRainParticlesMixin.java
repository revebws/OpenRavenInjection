package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.stream.StreamRenderer;
import net.minecraft.client.renderer.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(EntityRenderer.class)
public abstract class StreamRainParticlesMixin {
   @WrapMethod(method = "addRainParticles")
   private void ravenstream$rainParticles(Operation<Void> original) {
      EntityRenderer renderer = (EntityRenderer)(Object)this;
      boolean tracked = StreamRenderer.beforeRainParticles(renderer);

      try {
         original.call(new Object[0]);
      } finally {
         if (tracked) {
            StreamRenderer.endPrivateRainParticles();
         }
      }

      if (tracked) {
         StreamRenderer.replayRainParticles(renderer, original);
      }
   }
}
