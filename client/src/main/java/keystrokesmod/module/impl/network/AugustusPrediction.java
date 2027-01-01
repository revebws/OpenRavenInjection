package keystrokesmod.module.impl.network;

import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockSlime;
import net.minecraft.block.BlockWall;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;

final class AugustusPrediction {
   private AugustusPrediction() {
   }

   static double[] predict(Minecraft mc, EntityLivingBase entity, AugustusBacktrack.Tracked data) {
      int n = 0;
      if (data == null) {
         return new double[]{
            entity.posX,
            entity.posY,
            entity.posZ,
            entity.lastTickPosX,
            entity.lastTickPosY,
            entity.lastTickPosZ,
            entity.motionX,
            entity.motionY,
            entity.motionZ,
            entity.onGround ? 1.0 : 0.0
         };
      }

      double d = MathHelper.clamp_double(data.real.xCoord - data.previous.xCoord, -20.0, 20.0);
      double d2 = MathHelper.clamp_double(data.real.yCoord - data.previous.yCoord, -20.0, 20.0);
      double d3 = MathHelper.clamp_double(data.real.zCoord - data.previous.zCoord, -20.0, 20.0);
      double realPosX = data.real.xCoord;
      double realPosY = data.real.yCoord;
      double realPosZ = data.real.zCoord;
      double predictedPosX = data.previous.xCoord;
      double predictedPosY = data.previous.yCoord;
      double predictedPosZ = data.previous.zCoord;
      float f = entity.width / 2.0F;
      AxisAlignedBB box = new AxisAlignedBB(realPosX - f, realPosY, realPosZ - f, realPosX + f, realPosY + entity.height, realPosZ + f);
      boolean onGround = entity.onGround;
      boolean isCollidedHorizontally = entity.isCollidedHorizontally;
      boolean isCollidedVertically = entity.isCollidedVertically;
      if (entity.ticksExisted < 20) {
         return new double[]{realPosX, realPosY, realPosZ, predictedPosX, predictedPosY, predictedPosZ, d, d3, d2, onGround ? 1.0 : 0.0};
      }

      for (int i = 0; i <= n; i++) {
         predictedPosX = realPosX;
         predictedPosY = realPosY;
         predictedPosZ = realPosZ;
         d = data.real.xCoord - data.previous.xCoord;
         d2 = data.real.yCoord - data.previous.yCoord;
         double d4 = d;
         double d5 = entity.rotationPitch < 75.0F
               && entity instanceof EntityPlayer
               && ((EntityPlayer)entity).getCurrentEquippedItem() != null
               && ((EntityPlayer)entity).getCurrentEquippedItem().getItem() instanceof ItemBlock
            ? 0.0
            : d3;
         double d6 = d2;
         double d7 = d5;
         List<AxisAlignedBB> list = mc.theWorld.getCollidingBoundingBoxes(entity, box.addCoord(d, d5, d2));
         AxisAlignedBB box2 = box;

         for (AxisAlignedBB box3 : (Iterable<AxisAlignedBB>) list) {
            d5 = box3.calculateYOffset(box, d5);
         }

         box = box.offset(0.0, d5, 0.0);
         boolean flag = onGround || d7 != d5 && d7 < 0.0;

         for (AxisAlignedBB box4 : (Iterable<AxisAlignedBB>) list) {
            d4 = box4.calculateXOffset(box, d4);
         }

         box = box.offset(d4, 0.0, 0.0);

         for (AxisAlignedBB box5 : list) {
            d6 = box5.calculateZOffset(box, d6);
         }

         box = box.offset(0.0, 0.0, d6);
         if (entity.stepHeight > 0.0F && flag && (d != d4 || d2 != d6)) {
            double d8 = d4;
            double d9 = d5;
            double d10 = d6;
            AxisAlignedBB box6 = box;
            d5 = entity.stepHeight;
            List<AxisAlignedBB> list2 = mc.theWorld.getCollidingBoundingBoxes(entity, box2.addCoord(d, d5, d2));
            AxisAlignedBB box7 = box2.addCoord(d, 0.0, d2);
            double d11 = d5;

            for (AxisAlignedBB box8 : (Iterable<AxisAlignedBB>) list2) {
               d11 = box8.calculateYOffset(box7, d11);
            }

            AxisAlignedBB box9 = box2.offset(0.0, d11, 0.0);
            double d12 = d;

            for (AxisAlignedBB box10 : (Iterable<AxisAlignedBB>) list2) {
               d12 = box10.calculateXOffset(box9, d12);
            }

            box9 = box9.offset(d12, 0.0, 0.0);
            double d13 = d2;

            for (AxisAlignedBB box11 : (Iterable<AxisAlignedBB>) list2) {
               d13 = box11.calculateZOffset(box9, d13);
            }

            box9 = box9.offset(0.0, 0.0, d13);
            AxisAlignedBB box12 = box2;
            double d14 = d5;

            for (AxisAlignedBB box13 : (Iterable<AxisAlignedBB>) list2) {
               d14 = box13.calculateYOffset(box12, d14);
            }

            box12 = box12.offset(0.0, d14, 0.0);
            double d15 = d;

            for (AxisAlignedBB box14 : (Iterable<AxisAlignedBB>) list2) {
               d15 = box14.calculateXOffset(box12, d15);
            }

            box12 = box12.offset(d15, 0.0, 0.0);
            double d16 = d2;

            for (AxisAlignedBB box15 : (Iterable<AxisAlignedBB>) list2) {
               d16 = box15.calculateZOffset(box12, d16);
            }

            box12 = box12.offset(0.0, 0.0, d16);
            if (d12 * d12 + d13 * d13 > d15 * d15 + d16 * d16) {
               d4 = d12;
               d6 = d13;
               d5 = -d11;
               box = box9;
            } else {
               d4 = d15;
               d6 = d16;
               d5 = -d14;
               box = box12;
            }

            for (AxisAlignedBB box16 : list2) {
               d5 = box16.calculateYOffset(box, d5);
            }

            box = box.offset(0.0, d5, 0.0);
            if (d8 * d8 + d10 * d10 >= d4 * d4 + d6 * d6) {
               d4 = d8;
               d5 = d9;
               d6 = d10;
               box = box6;
            }
         }

         realPosX = (box.minX + box.maxX) / 2.0;
         realPosY = box.minY;
         realPosZ = (box.minZ + box.maxZ) / 2.0;
         isCollidedHorizontally = d != d4 || d2 != d6;
         isCollidedVertically = d7 != d5;
         onGround = isCollidedVertically && d7 < 0.0;
         if (!isCollidedHorizontally && !isCollidedVertically) {
            boolean flag2 = false;
         } else {
            boolean flag3 = true;
         }

         int n2 = MathHelper.floor_double(realPosX);
         int n3 = MathHelper.floor_double(realPosY - 0.2F);
         int n4 = MathHelper.floor_double(realPosZ);
         BlockPos pos = new BlockPos(n2, n3, n4);
         Block block = mc.theWorld.getBlockState(pos).getBlock();
         if (block.getMaterial() == Material.air) {
            Block block2 = mc.theWorld.getBlockState(pos.down()).getBlock();
            if (block2 instanceof BlockFence || block2 instanceof BlockWall || block2 instanceof BlockFenceGate) {
               block = block2;
               pos = pos.down();
            }
         }

         if (d != d4) {
            d = 0.0;
         }

         if (d2 != d6) {
            d2 = 0.0;
         }

         if (d7 != d5) {
            if (block instanceof BlockSlime) {
               if (entity.isSneaking()) {
                  d3 = 0.0;
               } else if (d3 < 0.0) {
                  d3 = -d3;
               }
            } else {
               d3 = 0.0;
            }
         }

         if (mc.theWorld.isRemote
            && (
               !mc.theWorld.isBlockLoaded(new BlockPos((int)realPosX, 0, (int)realPosZ))
                  || !mc.theWorld.getChunkFromBlockCoords(new BlockPos((int)realPosX, 0, (int)realPosZ)).isLoaded()
            )) {
            if (realPosY > 0.0) {
               d3 = -0.1;
            } else {
               d3 = 0.0;
            }
         } else {
            d3 -= 0.08;
         }

         d3 *= 0.98F;
      }

      return new double[]{realPosX, realPosY, realPosZ, predictedPosX, predictedPosY, predictedPosZ, d, d3, d2, onGround ? 1.0 : 0.0};
   }
}
