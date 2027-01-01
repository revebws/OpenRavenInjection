package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.stream.StreamRenderer;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EffectRenderer.class)
public abstract class StreamParticleMixin {
   @Inject(method = "clearEffects", at = @At("RETURN"))
   private void ravenstream$cleared(World world, CallbackInfo callback) {
      StreamRenderer.particlesCleared((EffectRenderer)(Object)this);
   }

   @Inject(method = "addEffect", at = @At("RETURN"))
   private void ravenstream$added(EntityFX particle, CallbackInfo callback) {
      StreamRenderer.particleAdded((EffectRenderer)(Object)this, particle);
   }

   @Inject(method = "moveToLayer", at = @At("RETURN"))
   private void ravenstream$moved(EntityFX particle, int from, int to, CallbackInfo callback) {
      StreamRenderer.particleMoved((EffectRenderer)(Object)this, particle, from, to);
   }

   @WrapMethod(method = "tickParticle")
   private void ravenstream$ticked(EntityFX particle, Operation<Void> original) {
      boolean tracked = StreamRenderer.particleTicked((EffectRenderer)(Object)this, particle);

      try {
         original.call(new Object[]{particle});
      } finally {
         if (tracked) {
            StreamRenderer.endPrivateParticles();
         }
      }
   }

   @WrapMethod(method = "updateEffects")
   private void ravenstream$updated(Operation<Void> original) {
      EffectRenderer renderer = (EffectRenderer)(Object)this;
      boolean tracked = StreamRenderer.beforeParticleUpdate(renderer);
      boolean completed = false;

      try {
         original.call(new Object[0]);
         completed = true;
      } finally {
         if (tracked) {
            StreamRenderer.afterParticleUpdate(renderer, completed);
         }
      }
   }
}
