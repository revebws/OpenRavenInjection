package io.github.raveninjection.client.stream.mixin;

import java.util.List;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.particle.EntityParticleEmitter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(EffectRenderer.class)
public interface StreamParticleAccess {
   @Accessor("fxLayers")
   List<EntityFX>[][] ravenstream$getLayers();

   @Accessor("fxLayers")
   void ravenstream$setLayers(List<EntityFX>[][] lists);

   @Accessor("particleEmitters")
   List<EntityParticleEmitter> ravenstream$getEmitters();

   @Invoker("tickParticle")
   void ravenstream$tickParticle(EntityFX entityFX);

   @Invoker("moveToLayer")
   void ravenstream$moveParticle(EntityFX entityFX, int index, int index2);
}
