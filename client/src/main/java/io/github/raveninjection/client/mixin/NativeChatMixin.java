package io.github.raveninjection.client.mixin;

import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.game.ClientChatReceivedEvent;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.play.server.S02PacketChat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetHandlerPlayClient.class)
public abstract class NativeChatMixin {
   @Inject(
      method = "handleChat",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/network/PacketThreadUtil;checkThreadAndEnqueue(Lnet/minecraft/network/Packet;Lnet/minecraft/network/INetHandler;Lnet/minecraft/util/IThreadListener;)V",
         shift = Shift.AFTER
      ),
      cancellable = true
   )
   private void raveninjection$chat(S02PacketChat packet, CallbackInfo ci) {
      if (NativeEvents.EVENT_BUS.listening(ClientChatReceivedEvent.class)) {
         ClientChatReceivedEvent event = new ClientChatReceivedEvent(packet.getType(), packet.getChatComponent());
         if (NativeEvents.EVENT_BUS.post(event)) {
            ci.cancel();
         } else {
            ((ChatPacketAccess)packet).raveninjection$message(event.message);
         }
      }
   }
}
