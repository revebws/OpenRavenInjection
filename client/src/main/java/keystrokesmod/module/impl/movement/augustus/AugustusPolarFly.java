package keystrokesmod.module.impl.movement.augustus;

import java.util.function.BiConsumer;
import keystrokesmod.event.CollisionEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.ReceivePacketEvent;
import net.minecraft.block.Block;
import net.minecraft.block.BlockAir;
import net.minecraft.block.BlockDynamicLiquid;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockStaticLiquid;
import net.minecraft.block.BlockWeb;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S22PacketMultiBlockChange;
import net.minecraft.network.play.server.S23PacketBlockChange;
import net.minecraft.network.play.server.S22PacketMultiBlockChange.BlockUpdateData;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;

final class AugustusPolarFly {
   private AugustusPolarFly() {
   }

   private abstract static class Bucket extends AugustusFlyMode {
      int bucketSlot = -1;
      boolean initialized;
      double startY;
      long initializedAt;

      Bucket(AugustusFly fly) {
         super(fly);
      }

      @Override
      void enable() {
         this.bucketSlot = -1;
         this.initialized = false;
      }

      boolean holdsBucket() {
         return true;
      }

      boolean looksDown() {
         return this.bucketSlot >= 0;
      }

      @Override
      boolean lookDown() {
         return this.looksDown();
      }

      @Override
      int slot() {
         if (this.bucketSlot == -1 && this.initialized) {
            this.bucketSlot = -2;

            for (int slot = 0; slot < 9; slot++) {
               ItemStack stack = this.mc.thePlayer.inventory.getStackInSlot(slot);
               if (stack != null && stack.getItem() == Items.water_bucket) {
                  this.bucketSlot = slot;
                  break;
               }
            }

            if (this.bucketSlot < 0) {
               this.fly.message("&cYou need a water bucket in your hotbar. Fly disabled.");
               this.fly.owner.disable();
               return -1;
            }

            this.found();
         }

         return this.bucketSlot >= 0 && this.holdsBucket() ? this.bucketSlot : -1;
      }

      void found() {
      }

      long since(long time) {
         return System.currentTimeMillis() - time;
      }

      void cover(CollisionEvent event, boolean webs) {
         Block block = event.getBlock();
         if ((block instanceof BlockAir || block instanceof BlockLiquid || webs && block instanceof BlockWeb) && event.getBlockPos().getY() < this.startY) {
            event.setBoundingBox(AugustusFlyModes.box(event.getBlockPos(), 1.0));
         }
      }

      static void changes(Packet<?> packet, BiConsumer<BlockPos, IBlockState> change) {
         if (packet instanceof S23PacketBlockChange single) {
            change.accept(single.getBlockPosition(), single.getBlockState());
         }

         if (packet instanceof S22PacketMultiBlockChange multi) {
            for (BlockUpdateData data : multi.getChangedBlocks()) {
               change.accept(data.getPos(), data.getBlockState());
            }
         }
      }
   }

   static final class Polar1 extends AugustusPolarFly.Bucket {
      private volatile boolean blinkRequested;
      private volatile boolean flying;
      private boolean firstClick;
      private boolean secondClick;
      private boolean waitStopBlink;
      private boolean waitStartFly;
      private boolean waitStartBlink;
      private long firstClickAt;
      private long secondClickAt;
      private long flyStartAt;
      private BlockPos origin = BlockPos.ORIGIN;
      private volatile boolean northFlowed;
      private volatile boolean southFlowed;
      private volatile boolean eastFlowed;
      private volatile boolean westFlowed;

      Polar1(AugustusFly fly) {
         super(fly);
      }

      @Override
      void enable() {
         super.enable();
         this.blinkRequested = this.flying = false;
         this.firstClick = this.secondClick = true;
         this.waitStopBlink = this.waitStartFly = this.waitStartBlink = false;
         this.northFlowed = this.solid(this.origin, EnumFacing.NORTH);
         this.southFlowed = this.solid(this.origin, EnumFacing.SOUTH);
         this.eastFlowed = this.solid(this.origin, EnumFacing.EAST);
         this.westFlowed = this.solid(this.origin, EnumFacing.WEST);
      }

      @Override
      boolean holdsBucket() {
         return this.secondClick;
      }

      @Override
      void earlyTick() {
         if (!this.initialized && this.mc.thePlayer.onGround) {
            if (this.clearAround()) {
               this.initialized = true;
               this.origin = new BlockPos(this.mc.thePlayer.posX, this.fly.lastGroundY, this.mc.thePlayer.posZ);
               this.startY = this.fly.lastGroundY;
               this.initializedAt = System.currentTimeMillis();
            } else {
               this.fly.message("&cInvalid starting pos for PolarFly. Please build two blocks up with air to all sites.");
               this.fly.owner.disable();
            }
         }
      }

      @Override
      int clicks() {
         int clicks = 0;
         if (this.since(this.initializedAt) >= 500L && this.bucketSlot >= 0 && this.initialized) {
            if (this.firstClick) {
               clicks++;
               this.firstClick = false;
               this.firstClickAt = System.currentTimeMillis();
               this.waitStartBlink = true;
            } else if (this.secondClick && this.northFlowed && this.southFlowed && this.westFlowed && this.eastFlowed) {
               clicks++;
               this.secondClickAt = System.currentTimeMillis();
               this.secondClick = false;
               this.waitStopBlink = true;
            }
         }

         if (this.waitStartBlink && this.since(this.firstClickAt) >= 25L) {
            this.blinkRequested = true;
            this.waitStartBlink = false;
         }

         if (this.waitStopBlink && this.since(this.secondClickAt) >= 725L) {
            this.blinkRequested = false;
            this.waitStopBlink = false;
            this.flyStartAt = System.currentTimeMillis();
            this.waitStartFly = true;
         }

         if (this.waitStartFly && this.since(this.flyStartAt) >= 475L) {
            this.blinkRequested = true;
            this.flying = true;
            this.waitStartFly = false;
         }

         return clicks;
      }

      @Override
      boolean delayInbound() {
         return this.blinkRequested;
      }

      @Override
      void receive(ReceivePacketEvent event) {
         Packet<?> packet = event.getPacket();
         changes(packet, (pos, state) -> {
            if (this.nearOrigin(pos)) {
               this.flowed(pos, state.getBlock());
            }
         });
         if (packet instanceof S08PacketPlayerPosLook) {
            this.fly.stop();
         }
      }

      @Override
      void input(PrePlayerInputEvent event) {
         if (this.flying) {
            event.setForward(1.0F);
         } else if (!this.firstClick && this.secondClick) {
            event.setForward(0.0F);
            event.setStrafe(0.0F);
         }
      }

      @Override
      void collision(CollisionEvent event) {
         if (this.flying) {
            this.cover(event, false);
         }
      }

      private void flowed(BlockPos pos, Block block) {
         if (block instanceof BlockStaticLiquid) {
            if (this.origin.north().equals(pos)) {
               this.northFlowed = true;
            }

            if (this.origin.south().equals(pos)) {
               this.southFlowed = true;
            }

            if (this.origin.west().equals(pos)) {
               this.westFlowed = true;
            }

            if (this.origin.east().equals(pos)) {
               this.eastFlowed = true;
            }
         }
      }

      private boolean nearOrigin(BlockPos pos) {
         if (this.flying) {
            return false;
         }

         int dx = pos.getX() - this.origin.getX();
         int dy = pos.getY() - this.origin.getY();
         int dz = pos.getZ() - this.origin.getZ();
         return dx >= -1 && dx <= 1 && dy >= -2 && dy <= 0 && dz >= -1 && dz <= 1;
      }

      private boolean solid(BlockPos pos, EnumFacing facing) {
         return this.mc.theWorld.getBlockState(pos.offset(facing)).getBlock().getMaterial() != Material.air;
      }

      private boolean clearAround() {
         for (int y = -1; y <= 1; y++) {
            for (EnumFacing facing : EnumFacing.HORIZONTALS) {
               BlockPos pos = new BlockPos(
                  this.mc.thePlayer.posX + facing.getFrontOffsetX(), this.mc.thePlayer.posY + y, this.mc.thePlayer.posZ + facing.getFrontOffsetZ()
               );
               if (this.mc.theWorld.getBlockState(pos).getBlock().getMaterial() != Material.air) {
                  return false;
               }
            }
         }

         return true;
      }
   }

   static final class Polar2 extends AugustusPolarFly.Bucket {
      private volatile boolean waitingPickup;
      private volatile boolean jumpAfterPickup;
      private volatile boolean placed;
      private volatile boolean delaying;
      private volatile boolean flying;
      private boolean firstClick;
      private boolean secondClick;
      private boolean jumped;
      private boolean landed;
      private long secondClickAt;
      private long landedAt;
      private volatile BlockPos waterPos = new BlockPos(0, 0, 0);

      Polar2(AugustusFly fly) {
         super(fly);
      }

      @Override
      void enable() {
         super.enable();
         this.secondClick = this.jumpAfterPickup = this.jumped = this.flying = this.delaying = this.landed = this.waitingPickup = false;
         this.firstClick = this.placed = true;
      }

      @Override
      boolean holdsBucket() {
         return !this.flying;
      }

      @Override
      void found() {
         this.initializedAt = System.currentTimeMillis();
      }

      @Override
      void earlyTick() {
         if (!this.initialized && this.mc.thePlayer.onGround) {
            this.startY = this.mc.thePlayer.posY;
            this.initialized = true;
            this.initializedAt = System.currentTimeMillis();
            this.waterPos = new BlockPos(this.mc.thePlayer.posX, this.mc.thePlayer.posY, this.mc.thePlayer.posZ);
         }
      }

      @Override
      boolean delayInbound() {
         return this.delaying;
      }

      @Override
      void receive(ReceivePacketEvent event) {
         changes(event.getPacket(), (pos, state) -> {
            if (pos.equals(this.waterPos) && state.getBlock() instanceof BlockDynamicLiquid) {
               this.placed = true;
            }

            if (this.waitingPickup && pos.equals(this.waterPos) && state.getBlock() instanceof BlockAir) {
               this.jumpAfterPickup = true;
            }
         });
      }

      @Override
      void input(PrePlayerInputEvent event) {
         if (this.flying && this.since(this.landedAt) >= 325L) {
            event.setForward(1.0F);
            event.setJump(this.since(this.landedAt) >= 425L);
         } else {
            event.setForward(0.0F);
            event.setJump(false);
         }

         if (this.jumpAfterPickup) {
            this.jumpAfterPickup = false;
            event.setJump(true);
            this.jumped = true;
         }
      }

      @Override
      int clicks() {
         int clicks = 0;
         if (this.since(this.initializedAt) >= 525L && this.initialized && this.bucketSlot >= 0) {
            if (this.firstClick) {
               this.firstClick = false;
               clicks++;
               this.secondClickAt = System.currentTimeMillis();
               this.secondClick = true;
            } else if (this.secondClick && this.since(this.secondClickAt) >= 575L) {
               this.secondClick = false;
               clicks++;
               this.waitingPickup = true;
            }
         }

         if (this.secondClick && this.placed && !this.delaying) {
            this.delaying = true;
         }

         if (this.jumped && this.mc.thePlayer.onGround && this.fly.groundTicks > 5) {
            this.jumped = false;
            this.delaying = false;
            this.landed = true;
            this.landedAt = System.currentTimeMillis();
         }

         if (this.landed && this.since(this.landedAt) >= 325L) {
            this.delaying = true;
            if (this.since(this.landedAt) >= 375L) {
               this.flying = true;
            }
         }

         return clicks;
      }

      @Override
      void collision(CollisionEvent event) {
         if (this.flying) {
            this.cover(event, true);
         }
      }
   }

   static final class Polar3 extends AugustusPolarFly.Bucket {
      private boolean jumpPhase;
      private boolean clicking;
      private boolean flying;
      private boolean pendingBlink;
      private volatile boolean delaying;
      private long blinkAt;
      private int jumpCycles;
      private int uses;

      Polar3(AugustusFly fly) {
         super(fly);
      }

      @Override
      void enable() {
         super.enable();
         this.jumpPhase = true;
         this.clicking = this.flying = this.delaying = this.pendingBlink = false;
         this.jumpCycles = this.uses = 0;
      }

      @Override
      boolean holdsBucket() {
         return !this.flying;
      }

      @Override
      boolean looksDown() {
         return this.bucketSlot >= 0 && !this.flying;
      }

      @Override
      void found() {
         this.initializedAt = System.currentTimeMillis();
      }

      @Override
      void earlyTick() {
         if (!this.initialized && this.mc.thePlayer.onGround) {
            this.startY = this.mc.thePlayer.posY;
            this.initialized = true;
            this.initializedAt = System.currentTimeMillis();
         }
      }

      @Override
      boolean delayInbound() {
         return this.delaying;
      }

      @Override
      void input(PrePlayerInputEvent event) {
         if (this.flying) {
            event.setForward(1.0F);
            event.setJump(true);
         } else {
            event.setForward(0.0F);
            event.setStrafe(0.0F);
            event.setJump(false);
         }

         if (this.jumpPhase && this.since(this.initializedAt) >= 500L && this.bucketSlot >= 0 && this.jumpCycles < 4) {
            event.setJump(true);
            this.clicking = true;
         }
      }

      @Override
      int clicks() {
         int clicks = 0;
         if (this.fly.airTicks == 8) {
            this.jumpCycles++;
         }

         if (this.clicking && (this.jumpCycles < 4 || this.uses % 2 != 0)) {
            clicks++;
            this.uses++;
            if (this.mc.thePlayer.ticksExisted % 4 == 0 && this.jumpCycles < 4) {
               clicks++;
               this.uses++;
            }
         }

         if (this.jumpCycles >= 4 && this.mc.thePlayer.onGround && !this.flying) {
            this.flying = true;
            this.blinkAt = System.currentTimeMillis();
            this.pendingBlink = true;
         }

         if (this.pendingBlink && this.since(this.blinkAt) >= 500L) {
            this.delaying = true;
            this.pendingBlink = false;
         }

         return clicks;
      }

      @Override
      void collision(CollisionEvent event) {
         if (this.flying) {
            this.cover(event, true);
         }
      }
   }
}
