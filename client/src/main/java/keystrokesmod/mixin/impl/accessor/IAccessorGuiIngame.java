package keystrokesmod.mixin.impl.accessor;

import net.minecraft.client.gui.GuiIngame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiIngame.class)
public interface IAccessorGuiIngame {
   @Accessor("recordPlaying")
   String getRecordPlaying();

   @Accessor("displayedTitle")
   String getDisplayedTitle();

   @Accessor("displayedSubTitle")
   String getDisplayedSubTitle();
}
