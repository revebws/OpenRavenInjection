package io.github.raveninjection.client.mixin;

import net.minecraft.network.play.server.S02PacketChat;
import net.minecraft.util.IChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(S02PacketChat.class)
public interface ChatPacketAccess {
   @Accessor("chatComponent")
   void raveninjection$message(IChatComponent iChatComponent);
}
