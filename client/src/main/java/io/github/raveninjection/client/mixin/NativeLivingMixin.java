package io.github.raveninjection.client.mixin;

import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.game.LivingEvent.LivingUpdateEvent;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityLivingBase.class)
public abstract class NativeLivingMixin {
   @Inject(method = "onLivingUpdate", at = @At("HEAD"), cancellable = true)
   private void raveninjection$living(CallbackInfo ci) {
      if (NativeEvents.EVENT_BUS.listening(LivingUpdateEvent.class) && NativeEvents.EVENT_BUS.post(new LivingUpdateEvent((EntityLivingBase)(Object)this))) {
         ci.cancel();
      }
   }
}
