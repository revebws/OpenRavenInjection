package keystrokesmod.event;

import io.github.raveninjection.client.event.Event;
import net.minecraft.block.Block;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;

public class CollisionEvent extends Event {
   public final BlockPos blockPos;
   public final Block block;
   public AxisAlignedBB boundingBox;

   public CollisionEvent(BlockPos position, Block block, AxisAlignedBB boundingBox) {
      this.blockPos = position;
      this.block = block;
      this.boundingBox = boundingBox;
   }

   public BlockPos getBlockPos() {
      return this.blockPos;
   }

   public Block getBlock() {
      return this.block;
   }

   public AxisAlignedBB getBoundingBox() {
      return this.boundingBox;
   }

   public void setBoundingBox(AxisAlignedBB boundingBox) {
      this.boundingBox = boundingBox;
   }
}
