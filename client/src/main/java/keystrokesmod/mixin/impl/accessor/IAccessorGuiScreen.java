package keystrokesmod.mixin.impl.accessor;

import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GuiScreen.class)
public interface IAccessorGuiScreen {
   @Invoker("mouseClicked")
   void callMouseClicked(int index, int index2, int index3);
}
