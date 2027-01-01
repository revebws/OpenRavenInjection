package io.github.raveninjection.client.mixin;

import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldClient.class)
public abstract class NativeWorldMixin {
   @Inject(method = "spawnEntityInWorld", at = @At("HEAD"), cancellable = true)
   private void raveninjection$join(Entity entity, CallbackInfoReturnable<Boolean> cir) {
      if (NativeEvents.EVENT_BUS.listening(EntityJoinWorldEvent.class) && NativeEvents.EVENT_BUS.post(new EntityJoinWorldEvent(entity, (WorldClient)(Object)this))) {
         cir.setReturnValue(false);
      }
   }
}
