package io.github.raveninjection.client.mixin;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiContainer.class)
public interface ContainerAccess {
   @Accessor("theSlot")
   Slot raveninjection$hoveredSlot();
}
