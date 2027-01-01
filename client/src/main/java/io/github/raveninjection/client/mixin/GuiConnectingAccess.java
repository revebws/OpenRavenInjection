package io.github.raveninjection.client.mixin;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.multiplayer.GuiConnecting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiConnecting.class)
public interface GuiConnectingAccess {
   @Accessor("cancel")
   boolean raveninjection$cancelled();

   @Accessor("previousGuiScreen")
   GuiScreen raveninjection$previous();
}
