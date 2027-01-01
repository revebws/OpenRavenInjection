package io.github.raveninjection.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.raveninjection.client.platform.NativeSymbols;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.EnumConnectionState;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.util.MessageSerializer;
import org.apache.logging.log4j.LogManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MessageSerializer.class)
public abstract class PacketEncoderDiagnosticsMixin {
   @Shadow
   @Final
   private EnumPacketDirection direction;

   @ModifyExpressionValue(
      method = "encode(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/Packet;Lio/netty/buffer/ByteBuf;)V",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/network/EnumConnectionState;getPacketId(Lnet/minecraft/network/EnumPacketDirection;Lnet/minecraft/network/Packet;)Ljava/lang/Integer;"
      )
   )
   private Integer raveninjection$packetId(Integer id, ChannelHandlerContext context, Packet<?> packet, ByteBuf buffer) {
      if (id == null) {
         LogManager.getLogger("RavenInjection")
            .error(
               "Unregistered outbound packet: type={}, connectionState={}, packetState={}, direction={}",
               new Object[]{
                  NativeSymbols.className(packet.getClass()),
                  context.channel().attr(NetworkManager.attrKeyConnectionState).get(),
                  EnumConnectionState.getFromPacket(packet),
                  this.direction
               }
            );
      }

      return id;
   }
}
