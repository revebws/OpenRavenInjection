package io.github.raveninjection.client.mixin;

import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.game.DrawBlockHighlightEvent;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MovingObjectPosition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderGlobal.class)
public abstract class NativeSelectionMixin {
   @Inject(
      method = "drawSelectionBox(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/util/MovingObjectPosition;IF)V",
      at = @At("HEAD"),
      cancellable = true
   )
   private void raveninjection$highlight(EntityPlayer player, MovingObjectPosition hit, int sub, float partial, CallbackInfo ci) {
      if (NativeEvents.EVENT_BUS.listening(DrawBlockHighlightEvent.class)
         && NativeEvents.EVENT_BUS.post(new DrawBlockHighlightEvent((RenderGlobal)(Object)this, player, hit, sub, player.getHeldItem(), partial))) {
         ci.cancel();
      }
   }
}
