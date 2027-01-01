package keystrokesmod.mixin.impl.network;

import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.runtime.GamePackets;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.concurrent.Future;
import io.netty.util.concurrent.GenericFutureListener;
import keystrokesmod.event.DispatchPacketEvent;
import keystrokesmod.event.NoEventPacketEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.combat.velocity.VelocityPackets;
import keystrokesmod.module.impl.player.Scaffold;
import keystrokesmod.utility.PacketUtils;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetworkManager.class)
public class MixinNetworkManager {
   @Shadow
   @Final
   private EnumPacketDirection direction;

   @Shadow
   private void dispatchPacket(Packet inPacket, GenericFutureListener<? extends Future<? super Void>>[] futureListeners) {
      throw new AssertionError();
   }

   @Inject(method = "sendPacket(Lnet/minecraft/network/Packet;)V", at = @At("HEAD"), cancellable = true)
   public void sendPacket(Packet p_sendPacket_1_, CallbackInfo ci) {
      if (this.direction == EnumPacketDirection.CLIENTBOUND) {
         boolean skipEvent = PacketUtils.consumeSendEventSkip(p_sendPacket_1_);
         if (GamePackets.isMainConnection((NetworkManager)(Object)this) && GamePackets.isPlay(p_sendPacket_1_, EnumPacketDirection.SERVERBOUND)) {
            Scaffold.retainBlockSlot(p_sendPacket_1_);
            if (skipEvent) {
               NativeEvents.EVENT_BUS.post(new NoEventPacketEvent(p_sendPacket_1_));
               if (ModuleManager.velocity != null) {
                  ModuleManager.velocity.recordMovementPacket(p_sendPacket_1_, false);
               }
            } else {
               SendPacketEvent sendPacketEvent = new SendPacketEvent(p_sendPacket_1_);
               NativeEvents.EVENT_BUS.post(sendPacketEvent);
               if (ModuleManager.velocity != null) {
                  ModuleManager.velocity.recordMovementPacket(p_sendPacket_1_, sendPacketEvent.isCanceled());
               }

               if (sendPacketEvent.isCanceled()) {
                  ci.cancel();
               }
            }
         }
      }
   }

   @Inject(method = "dispatchPacket", at = @At("HEAD"), cancellable = true)
   public void dispatchPacket(Packet inPacket, GenericFutureListener<? extends Future<? super Void>>[] futureListeners, CallbackInfo ci) {
      if (this.direction == EnumPacketDirection.CLIENTBOUND
         && GamePackets.isMainConnection((NetworkManager)(Object)this)
         && GamePackets.isPlay(inPacket, EnumPacketDirection.SERVERBOUND)) {
         Scaffold.retainBlockSlot(inPacket);
         if (ModuleManager.velocity != null
            && ModuleManager.velocity.deferOutgoingPacket((NetworkManager)(Object)this, inPacket, () -> this.dispatchPacket(inPacket, futureListeners))) {
            ci.cancel();
         } else {
            DispatchPacketEvent dispatchPacketEvent = new DispatchPacketEvent((NetworkManager)(Object)this, inPacket);
            NativeEvents.EVENT_BUS.post(dispatchPacketEvent);
         }
      }
   }

   @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/Packet;)V", at = @At("HEAD"), cancellable = true)
   public void receivePacket(ChannelHandlerContext p_channelRead0_1_, Packet p_channelRead0_2_, CallbackInfo ci) {
      if (this.direction == EnumPacketDirection.CLIENTBOUND) {
         boolean skipEvent = PacketUtils.consumeReceiveEventSkip(p_channelRead0_2_);
         if (!skipEvent && GamePackets.isMainConnection((NetworkManager)(Object)this) && GamePackets.isPlay(p_channelRead0_2_, EnumPacketDirection.CLIENTBOUND)) {
            if (ModuleManager.backtrack != null) {
               ModuleManager.backtrack.drainAugustusIfPending();
            }

            if (VelocityPackets.schedule(p_channelRead0_2_)) {
               ci.cancel();
            } else {
               ReceivePacketEvent receivePacketEvent = new ReceivePacketEvent(p_channelRead0_2_);
               NativeEvents.EVENT_BUS.post(receivePacketEvent);
               if (receivePacketEvent.isCanceled()) {
                  ci.cancel();
               }
            }
         }
      }
   }
}
