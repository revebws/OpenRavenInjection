package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.stream.StreamRenderer;
import io.github.raveninjection.hook.StreamBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.play.server.S02PacketChat;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(NetHandlerPlayClient.class)
public abstract class StreamChatPacketsMixin {
   @WrapMethod(method = "handleChat")
   private void ravenstream$packet(S02PacketChat packet, Operation<Void> original) {
      boolean observe = !StreamBridge.clean() && Minecraft.getMinecraft().isCallingFromMinecraftThread();
      boolean entered = observe && StreamRenderer.beforeServerChat(packet);

      try {
         original.call(new Object[]{packet});
      } finally {
         if (entered) {
            StreamRenderer.afterServerChat();
         }
      }
   }
}
