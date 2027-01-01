package keystrokesmod.utility;

import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockBed.EnumPartType;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.BlockPos;

public final class BedFootHighlightMatcher implements BlockHighlightMatcher {
   @Override
   public boolean matchesBlock(IBlockState state) {
      return state != null && state.getBlock() instanceof BlockBed;
   }

   @Override
   public boolean shouldIndexAt(BlockPos pos, IBlockState state) {
      return !this.matchesBlock(state) ? false : state.getValue(BlockBed.PART) == EnumPartType.FOOT;
   }
}
