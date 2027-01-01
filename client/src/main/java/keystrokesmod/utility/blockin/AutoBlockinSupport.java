package keystrokesmod.utility.blockin;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import keystrokesmod.utility.IMinecraftInstance;
import keystrokesmod.utility.scaffold.ScaffoldSupport;
import keystrokesmod.utility.scaffold.ScaffoldSupport.PlayerUtils;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockSlab;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

public final class AutoBlockinSupport implements IMinecraftInstance {
   private static final EnumFacing[] ALL = EnumFacing.values();

   private AutoBlockinSupport() {
   }

   public static final class BlockUtils {
      public static Block getBlock(BlockPos pos) {
         return IMinecraftInstance.mc.theWorld.getBlockState(pos).getBlock();
      }

      public static BlockPos playerPos() {
         return new BlockPos(
            MathHelper.floor_double(IMinecraftInstance.mc.thePlayer.posX),
            MathHelper.floor_double(IMinecraftInstance.mc.thePlayer.posY),
            MathHelper.floor_double(IMinecraftInstance.mc.thePlayer.posZ)
         );
      }

      public static boolean isPlayerBlock(BlockPos pos) {
         BlockPos own = playerPos();
         return pos.equals(own) || pos.equals(own.up());
      }

      public static boolean isReplaceable(BlockPos pos) {
         return ScaffoldSupport.BlockUtils.isReplaceable(pos);
      }

      public static boolean isReplaceable(Block block, boolean flag) {
         return flag || block == Blocks.air || block == Blocks.fire || block instanceof BlockLiquid || block != null && block.getMaterial().isReplaceable();
      }

      public static boolean isBlockItem(ItemStack stack) {
         return ScaffoldSupport.BlockUtils.isBlockItem(stack);
      }

      public static Block blockOf(ItemStack stack) {
         return isBlockItem(stack) ? ((ItemBlock)stack.getItem()).getBlock() : null;
      }

      public static boolean isPlaceable(Block block) {
         return ScaffoldSupport.BlockUtils.isPlaceable(block);
      }

      public static boolean isSupport(Block block) {
         return block != null
            && block != Blocks.air
            && !(block instanceof BlockLiquid)
            && !block.getMaterial().isReplaceable()
            && !ScaffoldSupport.BlockUtils.isInteractable(block);
      }

      public static boolean isPassable(BlockPos pos) {
         if (isReplaceable(pos)) {
            return true;
         }

         Block block = getBlock(pos);
         return !block.isFullBlock() && (block instanceof BlockSlab || block == Blocks.snow_layer);
      }

      public static boolean hasSupport(BlockPos pos) {
         for (EnumFacing facing : AutoBlockinSupport.ALL) {
            if (isSupport(getBlock(pos.offset(facing.getOpposite())))) {
               return true;
            }
         }

         return false;
      }

      public static boolean bedAdjacent(BlockPos pos) {
         return getBlock(pos.east()) == Blocks.bed
            || getBlock(pos.west()) == Blocks.bed
            || getBlock(pos.south()) == Blocks.bed
            || getBlock(pos.north()) == Blocks.bed
            || getBlock(pos.down()) == Blocks.bed;
      }

      public static boolean canPlace(MovingObjectPosition hit, ItemStack stack) {
         return isBlockItem(stack)
            && ((ItemBlock)stack.getItem())
               .canPlaceBlockOnSide(IMinecraftInstance.mc.theWorld, hit.getBlockPos(), hit.sideHit, IMinecraftInstance.mc.thePlayer, stack);
      }

      public static float breakTicks(Block block) {
         float hardness = block.getBlockHardness(IMinecraftInstance.mc.theWorld, IMinecraftInstance.mc.thePlayer.getPosition());
         if (hardness < 0.0F) {
            return 0.0F;
         }

         float speed = 1.0F;
         if (IMinecraftInstance.mc.thePlayer.isPotionActive(Potion.digSpeed)) {
            speed *= 1.0F + (IMinecraftInstance.mc.thePlayer.getActivePotionEffect(Potion.digSpeed).getAmplifier() + 1) * 0.2F;
         }

         float damage = speed / hardness / (block.getMaterial().isToolNotRequired() ? 30.0F : 100.0F);
         return damage <= 0.0F ? 0.0F : 1.0F / damage;
      }

      public static void scan(Set<BlockPos> solids, Set<BlockPos> open, Set<BlockPos> exclude, BlockPos center, int radius, int minY, int maxY) {
         for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
               for (int y = minY - 1; y <= maxY + 1; y++) {
                  BlockPos pos = center.add(x, y, z);
                  if (!isPlayerBlock(pos)) {
                     if (isSupport(getBlock(pos))) {
                        solids.add(pos);
                     } else if (y >= minY && y <= maxY && isPassable(pos) && !exclude.contains(pos)) {
                        open.add(pos);
                     }
                  }
               }
            }
         }
      }

      public static void touching(List<BlockPos> out, Set<BlockPos> solids, Set<BlockPos> candidates, BlockPos center) {
         for (BlockPos pos : candidates) {
            if (Math.max(Math.abs(pos.getX() - center.getX()), Math.abs(pos.getZ() - center.getZ())) <= 3) {
               for (EnumFacing facing : AutoBlockinSupport.ALL) {
                  if (solids.contains(pos.offset(facing))) {
                     out.add(pos);
                     break;
                  }
               }
            }
         }
      }

      public static int nearestDistance(BlockPos pos, Set<BlockPos> set) {
         int nearest = Integer.MAX_VALUE;

         for (BlockPos other : set) {
            int distance = Math.max(Math.abs(pos.getX() - other.getX()), Math.abs(pos.getZ() - other.getZ())) + Math.abs(pos.getY() - other.getY()) * 2;
            nearest = Math.min(nearest, distance);
         }

         return nearest == Integer.MAX_VALUE ? 0 : nearest;
      }
   }

   public static final class RotationUtils {
      public static float[] fixSensitivity(float yaw, float pitch, float previousYaw, float previousPitch) {
         return ScaffoldSupport.RotationUtils.fixSensitivity(yaw, pitch, previousYaw, previousPitch, true);
      }

      public static AutoBlockinSupport.RotationUtils.AimPoint aimAtFace(BlockPos pos, EnumFacing facing) {
         double reach = IMinecraftInstance.mc.playerController.getBlockReachDistance();

         for (Vec3 point : facePoints(pos, facing)) {
            double x = point.xCoord - IMinecraftInstance.mc.thePlayer.posX;
            double y = point.yCoord - (IMinecraftInstance.mc.thePlayer.posY + IMinecraftInstance.mc.thePlayer.getEyeHeight());
            double z = point.zCoord - IMinecraftInstance.mc.thePlayer.posZ;
            float yaw = (float)(Math.atan2(z, x) * (float) (180.0 / Math.PI)) - 90.0F;
            float pitch = (float)(-Math.atan2(y, Math.sqrt(x * x + z * z)) * (float) (180.0 / Math.PI));
            yaw = IMinecraftInstance.mc.thePlayer.rotationYaw + MathHelper.wrapAngleTo180_float(yaw - IMinecraftInstance.mc.thePlayer.rotationYaw);
            pitch = MathHelper.clamp_float(
               IMinecraftInstance.mc.thePlayer.rotationPitch + MathHelper.wrapAngleTo180_float(pitch - IMinecraftInstance.mc.thePlayer.rotationPitch),
               -90.0F,
               90.0F
            );
            if (PlayerUtils.rayTraceBlock(pos, facing, reach, yaw, pitch) != null) {
               return new AutoBlockinSupport.RotationUtils.AimPoint(yaw, pitch, point);
            }
         }

         return null;
      }

      public static List<Vec3> facePoints(BlockPos pos, EnumFacing facing) {
         AutoBlockinSupport.RotationUtils.Axis a = Math.abs(facing.getFrontOffsetX()) == 1
            ? AutoBlockinSupport.RotationUtils.Axis.Z
            : AutoBlockinSupport.RotationUtils.Axis.X;
         AutoBlockinSupport.RotationUtils.Axis b = Math.abs(facing.getFrontOffsetY()) == 1
            ? AutoBlockinSupport.RotationUtils.Axis.Z
            : AutoBlockinSupport.RotationUtils.Axis.Y;
         List<Vec3> points = new ArrayList<>(33);
         double x = pos.getX() + 0.5 + 0.5 * facing.getFrontOffsetX();
         double y = pos.getY() + 0.5 + 0.5 * facing.getFrontOffsetY();
         double z = pos.getZ() + 0.5 + 0.5 * facing.getFrontOffsetZ();
         points.add(jitter(x, y, z));
         double step = 0.245;

         for (int radius = 1; radius <= 2; radius++) {
            points.add(offset(x, y, z, a, radius * step, b, 0.0));
            points.add(offset(x, y, z, a, -radius * step, b, 0.0));
            points.add(offset(x, y, z, a, 0.0, b, radius * step));
            points.add(offset(x, y, z, a, 0.0, b, -radius * step));

            for (int first = -radius; first <= radius; first++) {
               for (int second = -radius; second <= radius; second++) {
                  if (Math.max(Math.abs(first), Math.abs(second)) == radius
                     && (first != 0 || Math.abs(second) != radius)
                     && (second != 0 || Math.abs(first) != radius)) {
                     points.add(offset(x, y, z, a, first * step, b, second * step));
                  }
               }
            }
         }

         return points;
      }

      private static Vec3 offset(
         double x, double y, double z, AutoBlockinSupport.RotationUtils.Axis a, double first, AutoBlockinSupport.RotationUtils.Axis b, double second
      ) {
         if (a == AutoBlockinSupport.RotationUtils.Axis.X) {
            x += first;
         } else if (a == AutoBlockinSupport.RotationUtils.Axis.Y) {
            y += first;
         } else {
            z += first;
         }

         if (b == AutoBlockinSupport.RotationUtils.Axis.X) {
            x += second;
         } else if (b == AutoBlockinSupport.RotationUtils.Axis.Y) {
            y += second;
         } else {
            z += second;
         }

         return jitter(x, y, z);
      }

      private static Vec3 jitter(double x, double y, double z) {
         return new Vec3(jitter(x), jitter(y), jitter(z));
      }

      private static double jitter(double value) {
         if (value % 1.0 == 0.0) {
            return value;
         }

         value += (Math.random() * 2.0 - 1.0) * 0.04;
         return Math.max(Math.floor(value) + 0.01, Math.min(Math.ceil(value) - 0.01, value));
      }

      public static final class AimPoint {
         public final float yaw;
         public final float pitch;
         public final Vec3 point;

         public AimPoint(float yaw, float pitch, Vec3 point) {
            this.yaw = yaw;
            this.pitch = pitch;
            this.point = point;
         }
      }

      private enum Axis {
         X,
         Y,
         Z;
      }
   }
}
