package io.github.raveninjection.client.stream.mixin;

import io.github.raveninjection.client.stream.StreamRenderer;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.play.server.S1EPacketRemoveEntityEffect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetHandlerPlayClient.class)
public abstract class StreamPotionPacketsMixin {
   @Inject(method = "handleRemoveEntityEffect", at = @At("RETURN"))
   private void ravenstream$removed(S1EPacketRemoveEntityEffect packet, CallbackInfo callback) {
      StreamRenderer.potionRemovedByServer(packet.getEntityId(), packet.getEffectId());
   }
}
