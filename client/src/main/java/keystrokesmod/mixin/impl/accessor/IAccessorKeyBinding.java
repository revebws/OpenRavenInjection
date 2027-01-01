package keystrokesmod.mixin.impl.accessor;

import net.minecraft.client.settings.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(KeyBinding.class)
public interface IAccessorKeyBinding {
   @Accessor("pressed")
   void setPressedState(boolean flag);

   @Accessor("pressTime")
   int getPressTime();

   @Accessor("pressTime")
   void setPressTime(int index);
}
