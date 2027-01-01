package io.github.raveninjection.client.mixin;

import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.game.TickEvent;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityPlayer.class)
public abstract class NativePlayerTickMixin {
   @Inject(method = "onUpdate", at = @At("HEAD"))
   private void raveninjection$beforePlayer(CallbackInfo ci) {
      if (NativeEvents.EVENT_BUS.listening(TickEvent.PlayerTickEvent.class)) {
         NativeEvents.EVENT_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.START, (EntityPlayer)(Object)this));
      }
   }

   @Inject(method = "onUpdate", at = @At("RETURN"))
   private void raveninjection$afterPlayer(CallbackInfo ci) {
      if (NativeEvents.EVENT_BUS.listening(TickEvent.PlayerTickEvent.class)) {
         NativeEvents.EVENT_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, (EntityPlayer)(Object)this));
      }
   }
}
