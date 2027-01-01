package io.github.raveninjection.client.stream.mixin;

import io.github.raveninjection.client.stream.StreamRenderer;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.play.server.S03PacketTimeUpdate;
import net.minecraft.network.play.server.S2BPacketChangeGameState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetHandlerPlayClient.class)
public abstract class StreamWeatherPacketsMixin {
   @Inject(method = "handleTimeUpdate", at = @At("RETURN"))
   private void ravenstream$time(S03PacketTimeUpdate packet, CallbackInfo callback) {
      StreamRenderer.weatherTimeApplied(packet);
   }

   @Inject(method = "handleChangeGameState", at = @At("RETURN"))
   private void ravenstream$rain(S2BPacketChangeGameState packet, CallbackInfo callback) {
      StreamRenderer.weatherRainApplied(packet);
   }
}
