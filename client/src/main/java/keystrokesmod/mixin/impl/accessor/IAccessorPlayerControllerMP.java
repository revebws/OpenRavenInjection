package keystrokesmod.mixin.impl.accessor;

import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.util.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PlayerControllerMP.class)
public interface IAccessorPlayerControllerMP {
   @Accessor
   float getCurBlockDamageMP();

   @Accessor
   BlockPos getCurrentBlock();

   @Accessor
   void setCurBlockDamageMP(float value);

   @Accessor("isHittingBlock")
   void setIsHittingBlock(boolean flag);

   @Accessor
   int getBlockHitDelay();

   @Accessor
   void setBlockHitDelay(int index);

   @Invoker("syncCurrentPlayItem")
   void callSyncCurrentPlayItem();
}
