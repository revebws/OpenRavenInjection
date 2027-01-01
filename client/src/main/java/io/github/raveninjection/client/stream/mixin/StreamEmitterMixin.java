package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.stream.StreamRenderer;
import io.github.raveninjection.hook.StreamBridge;
import net.minecraft.client.particle.EntityParticleEmitter;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(EntityParticleEmitter.class)
public abstract class StreamEmitterMixin {
   @Shadow
   private Entity attachedEntity;

   @WrapMethod(method = "onUpdate")
   private void ravenstream$emit(Operation<Void> original) {
      boolean tracked = !StreamBridge.clean() && StreamRenderer.beginEmitterParticles((EntityParticleEmitter)(Object)this, this.attachedEntity);

      try {
         original.call(new Object[0]);
      } finally {
         if (tracked) {
            StreamRenderer.endPrivateParticles();
         }
      }
   }
}
