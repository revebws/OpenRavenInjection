package keystrokesmod.mixin.impl.accessor;

import net.minecraft.network.play.client.C09PacketHeldItemChange;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(C09PacketHeldItemChange.class)
public interface IAccessorHeldItemChange {
   @Accessor("slotId")
   void setSlotId(int index);
}
