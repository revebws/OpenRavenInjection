package io.github.raveninjection.client.stream.mixin;

import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.util.IChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GuiNewChat.class)
public interface StreamChatAccess {
   @Invoker("setChatLine")
   void ravenstream$setChatLine(IChatComponent iChatComponent, int index, int index2, boolean flag);
}
