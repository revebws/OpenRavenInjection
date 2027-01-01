package keystrokesmod.mixin.impl.accessor;

import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EntityPlayer.class)
public interface IAccessorEntityPlayer {
   @Accessor("itemInUseCount")
   void setItemInUseCount(int index);
}
