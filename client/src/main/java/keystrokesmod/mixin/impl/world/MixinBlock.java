package keystrokesmod.mixin.impl.world;

import io.github.raveninjection.client.event.NativeEvents;
import java.util.List;
import keystrokesmod.event.CollisionEvent;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = Block.class, priority = 900)
public abstract class MixinBlock {
   @Shadow
   public abstract AxisAlignedBB getCollisionBoundingBox(World world, BlockPos blockPos, IBlockState iBlockState);

   @Overwrite
   public void addCollisionBoxesToList(World worldIn, BlockPos pos, IBlockState state, AxisAlignedBB mask, List<AxisAlignedBB> list, Entity collidingEntity) {
      AxisAlignedBB axisalignedbb = this.getCollisionBoundingBox(worldIn, pos, state);
      if (NativeEvents.EVENT_BUS.listening(CollisionEvent.class)) {
         CollisionEvent event = new CollisionEvent(pos, (Block)(Object)this, axisalignedbb);
         NativeEvents.EVENT_BUS.post(event);
         axisalignedbb = event.boundingBox;
      }

      if (axisalignedbb != null && mask.intersectsWith(axisalignedbb)) {
         list.add(axisalignedbb);
      }
   }
}
