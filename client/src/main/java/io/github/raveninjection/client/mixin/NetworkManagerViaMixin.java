package io.github.raveninjection.client.mixin;

import io.github.raveninjection.client.protocol.InClientVia;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetworkManager;
import net.minecraft.util.IChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetworkManager.class)
public abstract class NetworkManagerViaMixin {
   @Inject(method = "channelActive", at = @At("HEAD"))
   private void raveninjection$viaActive(ChannelHandlerContext context, CallbackInfo ci) {
      InClientVia.inject(context.channel(), ((NetworkManagerViaAccess)(Object)this).raveninjection$viaDirection() == EnumPacketDirection.CLIENTBOUND);
   }

   @Inject(method = "closeChannel", at = @At("HEAD"))
   private void raveninjection$viaClose(IChatComponent message, CallbackInfo ci) {
      InClientVia.closed(((NetworkManagerViaAccess)(Object)this).raveninjection$viaChannel(), message == null ? null : message.getUnformattedText(), null);
   }

   @Inject(method = "exceptionCaught", at = @At("HEAD"))
   private void raveninjection$viaException(ChannelHandlerContext context, Throwable cause, CallbackInfo ci) {
      InClientVia.closed(context.channel(), null, cause);
   }

   @Inject(method = "channelInactive", at = @At("HEAD"))
   private void raveninjection$viaInactive(ChannelHandlerContext context, CallbackInfo ci) {
      InClientVia.closed(context.channel(), "inactive", null);
   }

   @Inject(method = "setCompressionTreshold", at = @At("RETURN"))
   private void raveninjection$viaCompression(int threshold, CallbackInfo ci) {
      InClientVia.reorder(((NetworkManagerViaAccess)(Object)this).raveninjection$viaChannel());
   }
}
