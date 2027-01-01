package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.raveninjection.client.stream.StreamRenderer;
import io.github.raveninjection.hook.StreamBridge;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(World.class)
public abstract class StreamEntityParticlesMixin {
   @WrapOperation(method = "updateEntityWithOptionalForce", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;onUpdate()V"))
   private void ravenstream$update(Entity entity, Operation<Void> original) {
      boolean tracked = !StreamBridge.clean() && StreamRenderer.beginPrivateEntityParticles(entity);

      try {
         original.call(new Object[]{entity});
      } finally {
         if (tracked) {
            StreamRenderer.endPrivateParticles();
         }
      }
   }

   @WrapOperation(method = "updateEntityWithOptionalForce", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;updateRidden()V"))
   private void ravenstream$ridden(Entity entity, Operation<Void> original) {
      boolean tracked = !StreamBridge.clean() && StreamRenderer.beginPrivateEntityParticles(entity);

      try {
         original.call(new Object[]{entity});
      } finally {
         if (tracked) {
            StreamRenderer.endPrivateParticles();
         }
      }
   }
}
