package keystrokesmod.utility.scaffold;

import io.github.raveninjection.client.platform.NativeHooks;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.mixin.impl.accessor.IAccessorPlayerControllerMP;
import keystrokesmod.utility.IMinecraftInstance;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.BlockSlab.EnumBlockHalf;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;

public final class ScaffoldSupport implements IMinecraftInstance {
   private static volatile long lastSetback;
   private static EntityPlayerSP setbackPlayer;
   private static int setbackTick;
   private static EntityPlayerSP tickPlayer;

   private ScaffoldSupport() {
   }

   public static void recordSetback() {
      setbackPlayer = mc.thePlayer;
      setbackTick = mc.thePlayer == null ? 0 : mc.thePlayer.ticksExisted;
      lastSetback = System.currentTimeMillis();
   }

   public static boolean sinceSetbackTicks(int ticks) {
      return lastSetback != 0L
         && mc.thePlayer != null
         && mc.thePlayer == setbackPlayer
         && mc.thePlayer.ticksExisted - setbackTick >= 0
         && mc.thePlayer.ticksExisted - setbackTick <= ticks;
   }

   public static boolean sinceSetback(long duration) {
      return lastSetback != 0L && System.currentTimeMillis() - lastSetback < duration;
   }

   public static void resetTicks() {
      tickPlayer = null;
      ScaffoldSupport.PlayerUtils.groundTicks = 0L;
      ScaffoldSupport.PlayerUtils.airTicks = 0L;
   }

   public static void updateTicks() {
      if (mc.thePlayer == null) {
         resetTicks();
      } else {
         if (tickPlayer != mc.thePlayer) {
            resetTicks();
            tickPlayer = mc.thePlayer;
         }

         if (mc.thePlayer.onGround) {
            ScaffoldSupport.PlayerUtils.groundTicks++;
            ScaffoldSupport.PlayerUtils.airTicks = 0L;
         } else {
            ScaffoldSupport.PlayerUtils.groundTicks = 0L;
            ScaffoldSupport.PlayerUtils.airTicks++;
         }
      }
   }

   public static double randomBetween(double min, double max) {
      return min + Math.random() * (max - min);
   }

   public static final class BlockUtils {
      public static BlockPos below(double d) {
         return new BlockPos(IMinecraftInstance.mc.thePlayer.posX, IMinecraftInstance.mc.thePlayer.posY - d, IMinecraftInstance.mc.thePlayer.posZ);
      }

      public static boolean isReplaceable(BlockPos pos) {
         Block block = getBlock(pos);
         return block == Blocks.air || block == Blocks.fire || block instanceof BlockLiquid || block.getMaterial().isReplaceable();
      }

      public static boolean isPlaceable(Block block) {
         return block == Blocks.glass
            || block.isFullBlock()
               && block != Blocks.gravel
               && block != Blocks.sand
               && block != Blocks.soul_sand
               && block != Blocks.tnt
               && block != Blocks.crafting_table
               && block != Blocks.furnace
               && block != Blocks.dispenser
               && block != Blocks.dropper
               && block != Blocks.noteblock
               && block != Blocks.command_block;
      }

      public static boolean isBlockItem(ItemStack itemStack) {
         return itemStack != null && itemStack.getItem() instanceof ItemBlock;
      }

      public static boolean isContainer(Block block) {
         return block instanceof BlockContainer || block == Blocks.crafting_table || block == Blocks.anvil;
      }

      public static boolean isInteractable(Block block) {
         if (isContainer(block) || block == Blocks.bed || block == Blocks.lever) {
            return true;
         } else if (block instanceof BlockTrapDoor || block instanceof BlockFence || block instanceof BlockFenceGate) {
            return true;
         } else {
            return !(block instanceof BlockDoor) ? false : block != Blocks.iron_door;
         }
      }

      public static BlockPos placedPos(MovingObjectPosition hit) {
         return hit.getBlockPos().offset(hit.sideHit);
      }

      public static Vec3 hitVec(BlockPos pos, EnumFacing facing) {
         double lo = 0.1;
         double hi = 0.9;
         double ylo = 0.05;
         double yhi = 0.95;
         double top = 1.0;
         double x = pos.getX() + ScaffoldSupport.randomBetween(lo, hi);
         double y = pos.getY() + ScaffoldSupport.randomBetween(ylo, yhi);
         double z = pos.getZ() + ScaffoldSupport.randomBetween(lo, hi);
         IBlockState state = getState(pos);
         Block block = state.getBlock();
         if (!block.isFullBlock() && block instanceof BlockSlab) {
            if (state.getValue(BlockSlab.HALF) == EnumBlockHalf.TOP) {
               ylo = 0.505;
            } else if (facing == EnumFacing.UP) {
               top = 0.5;
            } else {
               yhi = 0.495;
            }

            y = pos.getY() + ScaffoldSupport.randomBetween(ylo, yhi);
         }

         switch (facing) {
            case EAST:
               x = pos.getX() + 1;
               break;
            case WEST:
               x = pos.getX();
               break;
            case NORTH:
               z = pos.getZ();
               break;
            case SOUTH:
               z = pos.getZ() + 1;
               break;
            case UP:
               y = pos.getY() + top;
               break;
            case DOWN:
               y = pos.getY();
         }

         return new Vec3(x, y, z);
      }

      public static Block getBlock(BlockPos pos) {
         return IMinecraftInstance.mc.theWorld.getBlockState(pos).getBlock();
      }

      public static IBlockState getState(BlockPos pos) {
         return IMinecraftInstance.mc.theWorld.getBlockState(pos);
      }

      public static boolean samePos(BlockPos a, BlockPos b) {
         return a.equals(b);
      }
   }

   public enum FakeRotation {
      None,
      Smooth,
      Forward,
      Spin;
   }

   public static final class ItemUtils {
      public static boolean isScaffoldBlock(ItemStack itemStack) {
         if (ScaffoldSupport.BlockUtils.isBlockItem(itemStack) && itemStack.stackSize > 0) {
            Block block = ((ItemBlock)itemStack.getItem()).getBlock();
            return ScaffoldSupport.BlockUtils.isPlaceable(block) && block != Blocks.pumpkin;
         } else {
            return false;
         }
      }
   }

   public enum MoveDirection {
      NONE(false, false, false),
      FORWARD(true, false, false),
      FORWARD_LEFT(true, true, false),
      FORWARD_RIGHT(true, true, false),
      BACK(false, false, true),
      BACK_LEFT(false, true, true),
      BACK_RIGHT(false, true, true),
      LEFT(false, false, false),
      RIGHT(false, false, false);

      public final boolean forward;
      public final boolean diagonal;
      public final boolean backward;

      MoveDirection(boolean forward, boolean diagonal, boolean backward) {
         this.forward = forward;
         this.diagonal = diagonal;
         this.backward = backward;
      }
   }

   public static final class MoveUtils {
      public static float moveYaw(float yaw, float forward, float strafe) {
         float f4 = 1.0F;
         if (forward < 0.0F) {
            yaw += 180.0F;
            f4 = -0.5F;
         } else if (forward > 0.0F) {
            f4 = 0.5F;
         }

         if (strafe > 0.0F) {
            yaw -= 90.0F * f4;
         } else if (strafe < 0.0F) {
            yaw += 90.0F * f4;
         }

         return yaw;
      }

      public static float moveYaw(float yaw) {
         return moveYaw(yaw, IMinecraftInstance.mc.thePlayer.movementInput.moveForward, IMinecraftInstance.mc.thePlayer.movementInput.moveStrafe);
      }

      public static void setSpeed(double speed, float yaw) {
         if (speed == 0.0) {
            IMinecraftInstance.mc.thePlayer.motionZ = 0.0;
            IMinecraftInstance.mc.thePlayer.motionX = 0.0;
         } else {
            float value;
            IMinecraftInstance.mc.thePlayer.motionX = -Math.sin(value = yaw * (float) (Math.PI / 180.0)) * speed;
            IMinecraftInstance.mc.thePlayer.motionZ = Math.cos(value) * speed;
         }
      }

      public static void setSpeed(double speed) {
         float yaw = IMinecraftInstance.mc.thePlayer.rotationYaw;
         if (IMinecraftInstance.mc.thePlayer.movementInput.moveForward < 0.0F) {
            yaw += 180.0F;
         }

         setSpeed(speed, yaw);
      }

      public static void strafe(double speed) {
         setSpeed(
            speed,
            moveYaw(
               RotationHelper.get().fixMovement() && RotationHelper.get().getServerYaw() != null
                  ? RotationHelper.get().getServerYaw()
                  : IMinecraftInstance.mc.thePlayer.rotationYaw
            )
         );
      }

      public static double speed() {
         return Math.sqrt(
            IMinecraftInstance.mc.thePlayer.motionX * IMinecraftInstance.mc.thePlayer.motionX
               + IMinecraftInstance.mc.thePlayer.motionZ * IMinecraftInstance.mc.thePlayer.motionZ
         );
      }
   }

   public static final class PlayerUtils {
      public static long groundTicks;
      public static long airTicks;

      public static boolean isAirBelow(double x, double y, double z) {
         BlockPos pos = new BlockPos(x, y - (y % 1.0 == 0.0 ? 1 : 0), z);
         return IMinecraftInstance.mc.theWorld.isAirBlock(pos);
      }

      public static boolean isAirBelow() {
         return isAirBelow(IMinecraftInstance.mc.thePlayer.posX, IMinecraftInstance.mc.thePlayer.posY, IMinecraftInstance.mc.thePlayer.posZ);
      }

      public static boolean nearEdge(double margin) {
         int x = MathHelper.floor_double(IMinecraftInstance.mc.thePlayer.posX);
         int y = MathHelper.floor_double(IMinecraftInstance.mc.thePlayer.posY - 0.01);
         int z = MathHelper.floor_double(IMinecraftInstance.mc.thePlayer.posZ);
         BlockPos pos = new BlockPos(x, y, z);
         if (IMinecraftInstance.mc.theWorld.isAirBlock(pos)) {
            return true;
         }

         double fx = IMinecraftInstance.mc.thePlayer.posX - x;
         double fz = IMinecraftInstance.mc.thePlayer.posZ - z;
         return fx < margin && IMinecraftInstance.mc.theWorld.isAirBlock(new BlockPos(x - 1, y, z))
            || fx > 1.0 - margin && IMinecraftInstance.mc.theWorld.isAirBlock(new BlockPos(x + 1, y, z))
            || fz < margin && IMinecraftInstance.mc.theWorld.isAirBlock(new BlockPos(x, y, z - 1))
            || fz > 1.0 - margin && IMinecraftInstance.mc.theWorld.isAirBlock(new BlockPos(x, y, z + 1));
      }

      public static boolean inLiquid() {
         return IMinecraftInstance.mc.thePlayer.isInWater() || IMinecraftInstance.mc.thePlayer.isInLava();
      }

      public static Vec3 eyes(double x, double y, double z) {
         return new Vec3(x, y + IMinecraftInstance.mc.thePlayer.getEyeHeight(), z);
      }

      public static int idOffset() {
         int id = Math.abs(IMinecraftInstance.mc.thePlayer.getEntityId());
         return id > 999 ? id + 213 : id * 99;
      }

      public static int decimals(double d) {
         return (int)Math.round(d % 1.0 * 10000.0);
      }

      public static int posYDecimals() {
         return decimals(IMinecraftInstance.mc.thePlayer.posY);
      }

      public static int motionYDecimals() {
         return (int)Math.round(IMinecraftInstance.mc.thePlayer.motionY % 10.0 * 10000.0);
      }

      public static float forwardInput() {
         float f = 0.0F;
         if (IMinecraftInstance.mc.gameSettings.keyBindForward.isKeyDown()) {
            f++;
         }

         if (IMinecraftInstance.mc.gameSettings.keyBindBack.isKeyDown()) {
            f--;
         }

         return f;
      }

      public static float strafeInput() {
         float f = 0.0F;
         if (IMinecraftInstance.mc.gameSettings.keyBindLeft.isKeyDown()) {
            f++;
         }

         if (IMinecraftInstance.mc.gameSettings.keyBindRight.isKeyDown()) {
            f--;
         }

         return f;
      }

      public static boolean isMoving() {
         return IMinecraftInstance.mc.thePlayer.movementInput.moveForward != 0.0F || IMinecraftInstance.mc.thePlayer.movementInput.moveStrafe != 0.0F;
      }

      public static boolean jumpKeyDown() {
         return GameSettings.isKeyDown(IMinecraftInstance.mc.gameSettings.keyBindJump);
      }

      public static void setJump(boolean jump) {
         IMinecraftInstance.mc.thePlayer.movementInput.jump = jump;
      }

      public static void setSneak(boolean sneak) {
         boolean was = IMinecraftInstance.mc.thePlayer.movementInput.sneak;
         IMinecraftInstance.mc.thePlayer.movementInput.sneak = sneak;
         if (!was && sneak) {
            setForward((float)(getForward() * 0.3));
            setStrafe((float)(getStrafe() * 0.3));
         }
      }

      public static float getForward() {
         return IMinecraftInstance.mc.thePlayer.movementInput.moveForward;
      }

      public static float getStrafe() {
         return IMinecraftInstance.mc.thePlayer.movementInput.moveStrafe;
      }

      public static void setForward(float f) {
         IMinecraftInstance.mc.thePlayer.movementInput.moveForward = f;
      }

      public static void setStrafe(float f) {
         IMinecraftInstance.mc.thePlayer.movementInput.moveStrafe = f;
      }

      public static ScaffoldSupport.MoveDirection direction(double forward, double strafe) {
         ScaffoldSupport.MoveDirection d = null;
         if (forward == 0.0) {
            if (strafe == 0.0) {
               d = ScaffoldSupport.MoveDirection.NONE;
            } else if (strafe > 0.0) {
               d = ScaffoldSupport.MoveDirection.LEFT;
            } else if (strafe < 0.0) {
               d = ScaffoldSupport.MoveDirection.RIGHT;
            }
         } else if (forward > 0.0) {
            if (strafe == 0.0) {
               d = ScaffoldSupport.MoveDirection.FORWARD;
            } else if (strafe > 0.0) {
               d = ScaffoldSupport.MoveDirection.FORWARD_LEFT;
            } else if (strafe < 0.0) {
               d = ScaffoldSupport.MoveDirection.FORWARD_RIGHT;
            }
         } else if (forward < 0.0) {
            if (strafe == 0.0) {
               d = ScaffoldSupport.MoveDirection.BACK;
            } else if (strafe > 0.0) {
               d = ScaffoldSupport.MoveDirection.BACK_LEFT;
            } else if (strafe < 0.0) {
               d = ScaffoldSupport.MoveDirection.BACK_RIGHT;
            }
         }

         return d;
      }

      public static ScaffoldSupport.MoveDirection direction() {
         return direction(forwardInput(), strafeInput());
      }

      public static boolean diagonalYaw() {
         float f = Math.abs(IMinecraftInstance.mc.thePlayer.rotationYaw % 90.0F);
         return f > 10.0F && f < 80.0F;
      }

      public static boolean isDiagonal() {
         return diagonalYaw() || direction().diagonal;
      }

      public static float movementAngle() {
         return IMinecraftInstance.mc.thePlayer.rotationYaw + (float)ScaffoldSupport.RotationUtils.inputAngle();
      }

      public static void jump() {
         IMinecraftInstance.mc.thePlayer.jump();
      }

      public static void jump(double speed) {
         ScaffoldSupport.MoveUtils.strafe(speed);
         jump();
      }

      public static void multiplyMotion(double d) {
         IMinecraftInstance.mc.thePlayer.motionX *= d;
         IMinecraftInstance.mc.thePlayer.motionZ *= d;
      }

      public static int potionLevel(Potion potion) {
         PotionEffect effect = IMinecraftInstance.mc.thePlayer.getActivePotionEffect(potion);
         return effect == null ? 0 : effect.getAmplifier() + 1;
      }

      public static int speedLevel() {
         return potionLevel(Potion.moveSpeed);
      }

      public static double perSpeedLevel(double d) {
         return speedLevel() * d;
      }

      public static void syncCurrentPlayItem() {
         ((IAccessorPlayerControllerMP)IMinecraftInstance.mc.playerController).callSyncCurrentPlayItem();
      }

      public static void swing(boolean packetOnly, boolean resetEquip) {
         if (packetOnly) {
            IMinecraftInstance.mc.thePlayer.sendQueue.addToSendQueue(new C0APacketAnimation());
         } else {
            IMinecraftInstance.mc.thePlayer.swingItem();
            if (resetEquip) {
               IMinecraftInstance.mc.getItemRenderer().resetEquippedProgress();
            }
         }
      }

      public static void place(MovingObjectPosition hit, ItemStack itemStack) {
         float fx = (float)(hit.hitVec.xCoord - hit.getBlockPos().getX());
         float fy = (float)(hit.hitVec.yCoord - hit.getBlockPos().getY());
         float fz = (float)(hit.hitVec.zCoord - hit.getBlockPos().getZ());
         IMinecraftInstance.mc
            .thePlayer
            .sendQueue
            .addToSendQueue(new C08PacketPlayerBlockPlacement(hit.getBlockPos(), hit.sideHit.getIndex(), itemStack, fx, fy, fz));
         if (!isCreative()) {
            itemStack.onItemUse(IMinecraftInstance.mc.thePlayer, IMinecraftInstance.mc.theWorld, hit.getBlockPos(), hit.sideHit, fx, fy, fz);
            if (itemStack.stackSize <= 0) {
               NativeHooks.onPlayerDestroyItem(IMinecraftInstance.mc.thePlayer, itemStack);
            }
         }
      }

      public static boolean isCreative() {
         return IMinecraftInstance.mc.thePlayer.capabilities.isCreativeMode;
      }

      public static boolean isAdventure() {
         return !IMinecraftInstance.mc.thePlayer.capabilities.allowEdit;
      }

      public static EnumFacing facing() {
         return IMinecraftInstance.mc.thePlayer.getHorizontalFacing();
      }

      public static MovingObjectPosition rayTraceFrom(double range, double x, double y, double z, float yaw, float pitch) {
         Vec3 from = eyes(x, y, z);
         Vec3 dir = ScaffoldSupport.RotationUtils.getVectorForRotation(yaw, pitch);
         Vec3 to = from.addVector(dir.xCoord * range, dir.yCoord * range, dir.zCoord * range);
         return IMinecraftInstance.mc.theWorld.rayTraceBlocks(from, to, false, false, false);
      }

      public static MovingObjectPosition rayTraceBlocks(double range, float yaw, float pitch) {
         return rayTraceFrom(
            range, IMinecraftInstance.mc.thePlayer.posX, IMinecraftInstance.mc.thePlayer.posY, IMinecraftInstance.mc.thePlayer.posZ, yaw, pitch
         );
      }

      public static MovingObjectPosition rayTraceBlock(BlockPos pos, EnumFacing facing, double range, float yaw, float pitch) {
         MovingObjectPosition hit = rayTraceBlocks(range, yaw, pitch);
         if (hit != null && hit.typeOfHit == MovingObjectType.BLOCK) {
            return ScaffoldSupport.BlockUtils.samePos(hit.getBlockPos(), pos) && (facing == null || hit.sideHit == facing) ? hit : null;
         } else {
            return null;
         }
      }
   }

   public static final class RotationUtils {
      public static float clampPitch(float pitch) {
         return MathHelper.clamp_float(pitch, -90.0F, 90.0F);
      }

      public static float[] fixSensitivity(float yaw, float pitch, float lastYaw, float lastPitch, boolean jitter) {
         float f5 = yaw - lastYaw;
         float f7 = pitch - lastPitch;
         float f8 = IMinecraftInstance.mc.gameSettings.mouseSensitivity * 0.6F + 0.2F;
         double d = f8 * f8 * f8 * 1.2;
         float f9 = (float)(Math.round(f5 / d) * d);
         float f10 = (float)(Math.round(f7 / d) * d);
         yaw = lastYaw + f9;
         pitch = lastPitch + f10;
         return new float[]{yaw, clampPitch(pitch)};
      }

      public static float randomOffset() {
         return (float)(Math.random() - 0.5);
      }

      public static double inputAngle() {
         double d = Math.toDegrees(Math.atan2(ScaffoldSupport.PlayerUtils.strafeInput(), -ScaffoldSupport.PlayerUtils.forwardInput()));
         return (d + 360.0) % 360.0;
      }

      public static double inputAngleSigned() {
         double d = Math.toDegrees(Math.atan2(-ScaffoldSupport.PlayerUtils.strafeInput(), ScaffoldSupport.PlayerUtils.forwardInput()));
         return d == 0.0 ? 0.0 : d;
      }

      public static Vec3 getVectorForRotation(float yaw, float pitch) {
         float value;
         float f3 = MathHelper.cos((value = yaw * (float) (-Math.PI / 180.0)) - (float) Math.PI);
         float f4 = MathHelper.sin(value - (float) Math.PI);
         float value2;
         float f5 = -MathHelper.cos(value2 = pitch * (float) (-Math.PI / 180.0));
         float f6 = MathHelper.sin(value2);
         return new Vec3(f4 * f5, f6, f3 * f5);
      }

      public static float[] searchBlockRotation(
         BlockPos pos, EnumFacing facing, float offset, ScaffoldSupport.RotationUtils.Precision precision, float airYaw, boolean playerYaw
      ) {
         float bestYaw = 0.0F;
         float bestPitch = 0.0F;
         float base = playerYaw
            ? IMinecraftInstance.mc.thePlayer.rotationYaw
            : (IMinecraftInstance.mc.thePlayer.onGround ? ScaffoldSupport.PlayerUtils.movementAngle() : airYaw);
         float from = base + offset;
         float to = base + 170.0F;
         float reach = IMinecraftInstance.mc.playerController.getBlockReachDistance();
         float best = 360.0F;
         float yaw = from;

         while (yaw <= to) {
            float y = (float)(yaw + (Math.random() - 0.5));

            for (float pitch = 90.0F; pitch > 30.0F; pitch -= precision.getOffsetPitch(pitch)) {
               float p = MathHelper.clamp_float((float)(pitch + (Math.random() - 0.5)), -90.0F, 90.0F);
               MovingObjectPosition hit = ScaffoldSupport.WorldUtils.rayTraceBlocks(reach, y, p);
               float diff;
               BlockPos hitPos;
               if (hit != null
                  && hit.typeOfHit == MovingObjectType.BLOCK
                  && (facing == null || hit.sideHit == facing)
                  && ScaffoldSupport.BlockUtils.samePos(hitPos = hit.getBlockPos(), pos)
                  && awayFromEdge((float)(hit.hitVec.yCoord - hitPos.getY()))
                  && awayFromEdge((float)(hit.hitVec.xCoord - hitPos.getX()))
                  && awayFromEdge((float)(hit.hitVec.zCoord - hitPos.getZ()))
                  && (diff = Math.abs(base - y)) < best) {
                  best = diff;
                  bestYaw = y;
                  bestPitch = p;
               }
            }

            yaw += precision.getOffsetYaw();
         }

         if (best == 360.0F) {
            return null;
         } else {
            return playerYaw && best > 70.0F ? null : new float[]{bestYaw, bestPitch};
         }
      }

      public static boolean awayFromEdge(float f) {
         return f == 0.0F || f == 1.0F || f > 0.06 && f < 0.94;
      }

      public enum Precision {
         Low(40.0F),
         Medium(20.0F),
         High(5.0F),
         Very_high(1.5F);

         public final float offsetYaw;

         Precision(float offsetYaw) {
            this.offsetYaw = offsetYaw;
         }

         public float getOffsetYaw() {
            return this.offsetYaw;
         }

         public float getOffsetPitch(float pitch) {
            if (pitch > 75.0F) {
               return 1.0F;
            } else {
               return pitch > 60.0F ? 2.0F : 5.0F;
            }
         }
      }
   }

   public static final class WorldUtils {
      public static MovingObjectPosition rayTraceBlocks(double range, float yaw, float pitch) {
         Vec3 eyes = new Vec3(
            IMinecraftInstance.mc.thePlayer.posX,
            IMinecraftInstance.mc.thePlayer.posY + IMinecraftInstance.mc.thePlayer.getEyeHeight(),
            IMinecraftInstance.mc.thePlayer.posZ
         );
         float value;
         float f3 = MathHelper.cos((value = yaw * (float) (-Math.PI / 180.0)) - (float) Math.PI);
         float f4 = MathHelper.sin(value - (float) Math.PI);
         float value2;
         float f5 = -MathHelper.cos(value2 = pitch * (float) (-Math.PI / 180.0));
         float f6 = MathHelper.sin(value2);
         Vec3 dir = new Vec3(f4 * f5, f6, f3 * f5);
         Vec3 end = eyes.addVector(dir.xCoord * range, dir.yCoord * range, dir.zCoord * range);
         return IMinecraftInstance.mc.theWorld.rayTraceBlocks(eyes, end, false, false, false);
      }

      public static double distanceSq(double x, double y, double z, Vec3 p) {
         double d4 = x - p.xCoord;
         double d5 = y - p.yCoord;
         double d6 = z - p.zCoord;
         return d4 * d4 + d5 * d5 + d6 * d6;
      }

      public static double behind(double x, double z, double dirX, double dirZ, Vec3 p) {
         double d5 = p.xCoord - x;
         double d6 = p.zCoord - z;
         return -(d5 * dirX + d6 * dirZ);
      }
   }
}
