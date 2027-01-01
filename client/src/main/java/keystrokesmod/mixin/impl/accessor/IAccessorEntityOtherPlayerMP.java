package keystrokesmod.mixin.impl.accessor;

import net.minecraft.client.entity.EntityOtherPlayerMP;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EntityOtherPlayerMP.class)
public interface IAccessorEntityOtherPlayerMP {
   @Accessor("otherPlayerMPX")
   double getOtherPlayerMPX();

   @Accessor("otherPlayerMPY")
   double getOtherPlayerMPY();

   @Accessor("otherPlayerMPZ")
   double getOtherPlayerMPZ();

   @Accessor("otherPlayerMPYaw")
   double getOtherPlayerMPYaw();

   @Accessor("otherPlayerMPPosRotationIncrements")
   int getOtherPlayerMPPosRotationIncrements();
}
