package keystrokesmod.module.impl.movement.augustus;

import keystrokesmod.event.CollisionEvent;
import keystrokesmod.event.PlayerMoveEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.utility.PacketUtils;
import keystrokesmod.utility.rewound.RewoundMovement;
import keystrokesmod.utility.scaffold.ScaffoldSupport.ItemUtils;
import net.minecraft.block.Block;
import net.minecraft.block.BlockAir;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockWeb;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S1BPacketEntityAttach;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Vec3;
import org.lwjgl.input.Mouse;

final class AugustusFlyModes {
   static void verusGlide(AugustusFly fly) {
      Minecraft mc = fly.mc;
      EntityPlayerSP player = mc.thePlayer;
      double speed = fly.speed();
      if (mc.gameSettings.keyBindJump.isKeyDown() && !player.isCollidedVertically && player.ticksExisted % 2 == 0) {
         player.jump();
      }

      if (!mc.gameSettings.keyBindJump.isKeyDown() && player.motionY < -0.07840000152) {
         player.motionY = -0.07840000152;
      }

      if (fly.moving()) {
         double yaw = Math.toRadians(player.rotationYaw);
         player.motionX = -Math.sin(yaw) * speed;
         player.motionZ = Math.cos(yaw) * speed;
         fly.addMotion(0.01);
      }
   }

   static AxisAlignedBB box(BlockPos pos, double height) {
      return new AxisAlignedBB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + height, pos.getZ() + 1);
   }

   private AugustusFlyModes() {
   }

   static final class AirJump extends AugustusFlyMode {
      AirJump(AugustusFly fly) {
         super(fly);
      }

      @Override
      void preUpdate() {
         EntityPlayerSP player = this.mc.thePlayer;
         if (this.mc.gameSettings.keyBindJump.isKeyDown()) {
            if (!player.onGround) {
               player.onGround = true;
               if (this.fly.onGroundPacket.isToggled()) {
                  PacketUtils.sendPacketNoEvent(new C03PacketPlayer(true));
               }
            }
         } else if (this.fly.autoJump.isToggled() && player.motionY < -0.44 && !player.onGround) {
            player.jump();
            if (this.fly.onGroundPacket.isToggled()) {
               PacketUtils.sendPacketNoEvent(new C03PacketPlayer(true));
            }
         }
      }
   }

   static final class AirPlace extends AugustusFlyMode {
      private int targetY;
      private int step;

      AirPlace(AugustusFly fly) {
         super(fly);
      }

      @Override
      void enable() {
         this.targetY = (int)this.fly.lastGroundY;
         this.step = 0;
      }

      @Override
      boolean lookDown() {
         return true;
      }

      @Override
      boolean blocksClicks() {
         return true;
      }

      @Override
      int slot() {
         for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = this.mc.thePlayer.inventory.getStackInSlot(slot);
            if (stack != null && stack.stackSize > 0 && ItemUtils.isScaffoldBlock(stack)) {
               return slot;
            }
         }

         return -1;
      }

      @Override
      void input(PrePlayerInputEvent event) {
         if (this.fly.airTicks == 1) {
            this.targetY = this.targetY + this.step;
         }

         this.step = 0;
         if (event.isJump()) {
            this.step = 1;
         } else if (event.isSneak()) {
            event.setSneak(false);
            this.step = -1;
         }

         event.setJump(true);
      }

      @Override
      int clicks() {
         EntityPlayerSP player = this.mc.thePlayer;
         if (player.posY - 0.5 < this.targetY && !player.onGround && player.motionY < 0.0) {
            double x = player.posX + player.motionX * 2.0;
            double z = player.posZ + player.motionZ * 2.0;
            BlockPos pos = new BlockPos(x, this.targetY - 1, z);
            ItemStack held = player.getCurrentEquippedItem();
            if (this.mc.theWorld.getBlockState(pos).getBlock().getMaterial() == Material.air
               && held != null
               && held.getItem() instanceof ItemBlock
               && this.mc.playerController.onPlayerRightClick(player, this.mc.theWorld, held, pos, EnumFacing.UP, new Vec3(x, pos.getY(), z))) {
               player.swingItem();
            }

            return 0;
         } else {
            return 0;
         }
      }
   }

   static final class BedwarsPractice extends AugustusFlyMode {
      BedwarsPractice(AugustusFly fly) {
         super(fly);
      }

      @Override
      void motion(PreMotionEvent event) {
         this.mc.thePlayer.motionY = 0.0;
         this.fly.setSpeed(0.3F);
      }
   }

   static final class CubeCraft extends AugustusFlyMode {
      private int ticks;
      private double baseY;

      CubeCraft(AugustusFly fly) {
         super(fly);
      }

      @Override
      void enable() {
         this.baseY = this.mc.thePlayer.posY;
      }

      @Override
      void disable() {
         this.mc.thePlayer.motionX = this.mc.thePlayer.motionZ = 0.0;
      }

      private boolean step() {
         return this.ticks % this.fly.cubeCraftStopDuration.getInput() == 0.0;
      }

      @Override
      void preUpdate() {
         if (this.fly.moving()) {
            if (this.step()) {
               this.fly.setSpeed((float)this.fly.cubeCraftSpeed.getInput());
               if (this.mc.thePlayer.posY < this.baseY) {
                  this.mc.thePlayer.motionY = 0.2;
               }
            } else {
               this.fly.setSpeed(0.0);
            }
         }
      }

      @Override
      void move(PlayerMoveEvent event) {
         if (this.mc.gameSettings.keyBindJump.isKeyDown()) {
            if (this.step()) {
               event.y += 2.0;
               this.baseY += 2.0;
            }
         } else if (this.mc.gameSettings.keyBindSneak.isKeyDown()) {
            if (this.step()) {
               event.y -= 2.0;
               this.baseY -= 2.0;
            }
         } else if (!this.fly.moving()) {
            event.y = 0.0;
         }

         if (!this.fly.moving()) {
            event.x = event.z = 0.0;
         }

         this.ticks++;
      }
   }

   static final class Grim extends AugustusFlyMode {
      private volatile boolean velocity;

      Grim(AugustusFly fly) {
         super(fly);
      }

      @Override
      void enable() {
         this.velocity = false;
      }

      @Override
      void disable() {
         this.velocity = false;
      }

      @Override
      void motion(PreMotionEvent event) {
         if (this.velocity) {
            float yaw = (float)Math.toRadians(this.mc.thePlayer.rotationYaw);
            float pitch = (float)Math.toRadians(this.mc.thePlayer.rotationPitch);
            event.setYaw(yaw + 20.0F);
            event.setYaw(pitch);
            event.setPosX(Math.sin(yaw) * 10000.0);
         }
      }

      @Override
      void receive(ReceivePacketEvent event) {
         Packet<?> packet = event.getPacket();
         if (packet instanceof S12PacketEntityVelocity velocityPacket && velocityPacket.getEntityID() == this.mc.thePlayer.getEntityId()) {
            this.velocity = true;
         }

         if (packet instanceof S27PacketExplosion explosion && this.mc.thePlayer.getDistance(explosion.getX(), explosion.getY(), explosion.getZ()) < 5.0) {
            this.velocity = true;
         }
      }
   }

   static class GroundCollision extends AugustusFlyMode {
      double floorY;

      GroundCollision(AugustusFly fly) {
         super(fly);
      }

      @Override
      void enable() {
         this.floorY = this.mc.thePlayer.posY - 0.5;
      }

      @Override
      void collision(CollisionEvent event) {
         Block block = event.getBlock();
         if ((
               block instanceof BlockAir
                  || block instanceof BlockLiquid && this.fly.onWater.isToggled()
                  || block instanceof BlockWeb && this.fly.onWeb.isToggled()
            )
            && event.getBlockPos().getY() < this.floorY) {
            event.setBoundingBox(AugustusFlyModes.box(event.getBlockPos(), this.fly.collisionY.getInput()));
         }
      }
   }

   static final class IntaveBoat extends AugustusFlyMode {
      private volatile boolean blinking;
      private volatile boolean attached;
      private volatile boolean justAttached;
      private volatile int verticalSetbacks;
      private int blinkTicks;
      private volatile double lastX;
      private volatile double lastY;
      private volatile double lastZ;

      IntaveBoat(AugustusFly fly) {
         super(fly);
      }

      @Override
      void enable() {
         this.blinking = this.attached = this.justAttached = false;
         this.lastX = this.lastY = this.lastZ = 0.0;
         this.verticalSetbacks = this.blinkTicks = 0;
         if (this.fly.helpMessage.isToggled()) {
            this.fly.message("1. Toggle Fly");
            this.fly.message("2. Right click boat");
            this.fly.message("3. Enjoy flying (if you fail, press Sneak to tp back)");
         }
      }

      @Override
      boolean delayInbound() {
         return this.blinking;
      }

      @Override
      void motion(PreMotionEvent event) {
         if (this.attached && !this.blinking) {
            this.mc.thePlayer.motionY = this.justAttached ? 0.2 : 0.0;
            this.mc.thePlayer.motionX = this.mc.thePlayer.motionZ = 0.0;
            this.blinkTicks = 0;
         }

         this.justAttached = false;
         if (Mouse.isButtonDown(0)) {
            this.blinking = true;
         }

         if (this.blinking) {
            this.blinkTicks++;
         }
      }

      @Override
      void input(PrePlayerInputEvent event) {
         if (this.blinking && this.blinkTicks > 20) {
            this.fly.owner.disable();
         }
      }

      @Override
      void receive(ReceivePacketEvent event) {
         Packet<?> packet = event.getPacket();
         if (packet instanceof S1BPacketEntityAttach attach && attach.getEntityId() == this.mc.thePlayer.getEntityId()) {
            this.attached = true;
            event.setCanceled(true);
            this.justAttached = true;
         }

         if (packet instanceof S08PacketPlayerPosLook setback) {
            if (this.verticalSetbacks > 3) {
               this.blinking = true;
            }

            if (this.lastX == setback.getX() && this.lastY != setback.getY() && this.lastZ == setback.getZ() && this.attached) {
               this.verticalSetbacks++;
            } else {
               this.verticalSetbacks = 0;
            }

            this.lastX = setback.getX();
            this.lastY = setback.getY();
            this.lastZ = setback.getZ();
         }
      }
   }

   static final class Minemora1 extends AugustusFlyMode {
      Minemora1(AugustusFly fly) {
         super(fly);
      }

      @Override
      void enable() {
         if (this.mc.thePlayer.onGround) {
            this.mc.thePlayer.jump();
         }
      }

      @Override
      void preUpdate() {
         this.mc.thePlayer.motionY += 0.02F;
         if (this.mc.thePlayer.motionY < -0.16) {
            this.mc.thePlayer.motionY = 0.0;
         }
      }
   }

   static final class Minemora2 extends AugustusFlyMode {
      Minemora2(AugustusFly fly) {
         super(fly);
      }

      @Override
      void enable() {
         if (this.mc.thePlayer.onGround) {
            this.mc.thePlayer.jump();
         }
      }

      @Override
      void preUpdate() {
         if (this.mc.thePlayer.motionY > 0.0) {
            this.mc.thePlayer.motionY += 0.02F;
         }

         if (this.mc.thePlayer.ticksExisted % 4 == 0 && this.mc.thePlayer.motionY < 0.0) {
            this.mc.thePlayer.motionY = 0.02;
            RewoundMovement.timer(0.6F);
         } else {
            RewoundMovement.timer(0.8F);
         }
      }
   }

   static final class OldGomme extends AugustusFlyMode {
      private volatile boolean boosting;

      OldGomme(AugustusFly fly) {
         super(fly);
      }

      @Override
      void enable() {
         this.boosting = false;
         RewoundMovement.timer(1.0F);
      }

      @Override
      void disable() {
         this.boosting = false;
         RewoundMovement.timer(1.0F);
      }

      @Override
      void preUpdate() {
         if (this.boosting) {
            double direction = this.fly.direction();
            this.mc.thePlayer.motionX = -Math.sin(direction) * this.fly.boost.getInput();
            this.mc.thePlayer.motionY = this.fly.height.getInput();
            this.mc.thePlayer.motionZ = Math.cos(direction) * this.fly.boost.getInput();
         }
      }

      @Override
      void receive(ReceivePacketEvent event) {
         if (event.getPacket() instanceof S08PacketPlayerPosLook && this.mc.thePlayer.isRiding()) {
            this.boosting = true;
            RewoundMovement.timer(0.2F);
         }
      }
   }

   static final class OldVerus extends AugustusFlyMode {
      private boolean damaged;
      private boolean selfDamaged;

      OldVerus(AugustusFly fly) {
         super(fly);
      }

      @Override
      void enable() {
         this.damaged = this.selfDamaged = false;
      }

      @Override
      void disable() {
         this.fly.setSpeed(0.0);
      }

      @Override
      void preUpdate() {
         EntityPlayerSP player = this.mc.thePlayer;
         if (!this.selfDamaged && (player.onGround || !this.fly.onlyOnGround.isToggled())) {
            this.fly.damageSelf();
            this.selfDamaged = true;
         }

         if (player.hurtTime != 0) {
            this.damaged = true;
         }

         if (!this.damaged && this.selfDamaged) {
            player.motionX = player.motionZ = 0.0;
            KeyBinding.setKeyBindState(this.mc.gameSettings.keyBindJump.getKeyCode(), false);
         }

         if (this.damaged) {
            RewoundMovement.timer(0.3F);
            player.motionY = this.mc.gameSettings.keyBindJump.isKeyDown() ? 1.5 : (this.mc.gameSettings.keyBindSneak.isKeyDown() ? -1.5 : 0.0);
            player.onGround = true;
            this.fly.setSpeed((float)this.fly.verusSpeed.getInput());
         }
      }
   }

   static final class UniversoCraft extends AugustusFlyMode {
      private double floorY;

      UniversoCraft(AugustusFly fly) {
         super(fly);
      }

      @Override
      void enable() {
         this.floorY = this.mc.thePlayer.posY - 0.9;
      }

      @Override
      void motion(PreMotionEvent event) {
         BlockPos below = new BlockPos(this.mc.thePlayer.posX, this.mc.thePlayer.posY - 0.9, this.mc.thePlayer.posZ);
         if (!this.mc.theWorld.getBlockState(below).getBlock().isFullBlock()) {
            event.setOnGround(false);
         }
      }

      @Override
      void collision(CollisionEvent event) {
         if (event.getBlock() instanceof BlockAir && event.getBlockPos().getY() < this.floorY) {
            event.setBoundingBox(AugustusFlyModes.box(event.getBlockPos(), 1.0));
         }
      }
   }

   static final class Vanilla1 extends AugustusFlyMode {
      private float savedFlySpeed;
      private boolean damaged;

      Vanilla1(AugustusFly fly) {
         super(fly);
      }

      @Override
      void enable() {
         this.savedFlySpeed = this.mc.thePlayer.capabilities.getFlySpeed();
         this.damaged = false;
      }

      @Override
      void disable() {
         this.mc.thePlayer.motionX = this.mc.thePlayer.motionZ = 0.0;
         this.mc.thePlayer.capabilities.setFlySpeed(this.savedFlySpeed);
         this.mc.thePlayer.capabilities.isFlying = false;
      }

      @Override
      void preUpdate() {
         if (this.mc.thePlayer.hurtTime != 0) {
            this.damaged = true;
         }

         if (this.damaged || !this.fly.waitForDamage.isToggled()) {
            this.mc.thePlayer.capabilities.isFlying = true;
            this.mc.thePlayer.capabilities.setFlySpeed((float)this.fly.vanillaSpeed.getInput() / 4.0F);
         }
      }
   }

   static final class Vanilla2 extends AugustusFlyMode {
      private boolean damaged;

      Vanilla2(AugustusFly fly) {
         super(fly);
      }

      @Override
      void enable() {
         this.mc.thePlayer.capabilities.isFlying = false;
         this.damaged = false;
      }

      @Override
      void disable() {
         this.mc.thePlayer.motionX = this.mc.thePlayer.motionY = this.mc.thePlayer.motionZ = 0.0;
         this.mc.thePlayer.capabilities.isFlying = false;
      }

      @Override
      void motion(PreMotionEvent event) {
         if (this.mc.thePlayer.hurtTime != 0) {
            this.damaged = true;
         }

         if (this.damaged || !this.fly.waitForDamage.isToggled()) {
            this.fly.setSpeed(this.fly.moving() ? (float)(0.2 * this.fly.vanillaSpeedHorizontal.getInput()) : 0.0);
            boolean jump = this.mc.gameSettings.keyBindJump.isKeyDown();
            boolean sneak = this.mc.gameSettings.keyBindSneak.isKeyDown();
            double vertical = 0.2 * this.fly.vanillaSpeedVertical.getInput();
            this.mc.thePlayer.motionY = !jump && !sneak ? 0.0 : (sneak ? -vertical : vertical);
         }
      }
   }

   static final class Verus1 extends AugustusFlyMode {
      private double lastJumpY;

      Verus1(AugustusFly fly) {
         super(fly);
      }

      @Override
      void preUpdate() {
         EntityPlayerSP player = this.mc.thePlayer;
         if (player.onGround) {
            this.lastJumpY = player.posY;
            player.jump();
         }

         if (player.posY > this.lastJumpY + 0.76F) {
            if (player.movementInput.moveForward > 0.0F) {
               this.fly.motionWithOffset(0.35, 45.0, player.rotationYaw);
            }

            player.motionY = 0.42F;
            this.lastJumpY = player.posY;
         }
      }
   }

   static final class Verus2 extends AugustusFlyMode {
      Verus2(AugustusFly fly) {
         super(fly);
      }

      @Override
      void motion(PreMotionEvent event) {
         AugustusFlyModes.verusGlide(this.fly);
      }
   }

   static final class Verus3 extends AugustusFlyModes.GroundCollision {
      Verus3(AugustusFly fly) {
         super(fly);
      }

      @Override
      void motion(PreMotionEvent event) {
         if (this.fly.moving() && !this.mc.thePlayer.onGround) {
            this.fly.addMotion(0.0083);
         }

         this.fly.strafe();
      }
   }

   static final class VerusCombined extends AugustusFlyMode {
      private boolean damaged;
      private boolean selfDamaged;

      VerusCombined(AugustusFly fly) {
         super(fly);
      }

      @Override
      void enable() {
         this.damaged = this.selfDamaged = false;
      }

      @Override
      void disable() {
         this.fly.setSpeed(0.0);
      }

      @Override
      void preUpdate() {
         EntityPlayerSP player = this.mc.thePlayer;
         if (!this.selfDamaged && player.onGround && (player.motionX != 0.0 || player.motionZ != 0.0)) {
            this.fly.damageSelf();
            this.selfDamaged = true;
         }

         if (player.hurtTime != 0) {
            this.damaged = true;
         }

         if (!this.damaged) {
            AugustusFlyModes.verusGlide(this.fly);
         } else {
            player.motionY = this.mc.gameSettings.keyBindJump.isKeyDown() ? 1.5 : (this.mc.gameSettings.keyBindSneak.isKeyDown() ? -1.5 : 0.0);
         }
      }

      @Override
      void motion(PreMotionEvent event) {
         if (this.damaged) {
            RewoundMovement.timer(0.3F);
            this.fly.setSpeed((float)this.fly.verusSpeedCombined.getInput());
         }
      }
   }

   static final class Vulcan extends AugustusFlyMode {
      private double floorY;
      private float timerSpeed = 1.0F;
      private long lastReset;
      private volatile int setbacks;

      Vulcan(AugustusFly fly) {
         super(fly);
      }

      @Override
      void enable() {
         this.floorY = this.mc.thePlayer.posY - 0.5;
         this.lastReset = System.currentTimeMillis();
         this.setbacks = 0;
         this.timerSpeed = (float)this.fly.timerSpeed.getInput();
      }

      @Override
      void input(PrePlayerInputEvent event) {
         if (this.setbacks <= 3) {
            this.lastReset = System.currentTimeMillis();
         } else {
            if (this.fly.timer.isToggled()) {
               RewoundMovement.timer(this.timerSpeed);
            }

            if (this.mc
               .theWorld
               .getBlockState(new BlockPos(this.mc.thePlayer.posX, this.mc.thePlayer.posY, this.mc.thePlayer.posZ).down())
               .getBlock()
               .isFullBlock()) {
               if (System.currentTimeMillis() - this.lastReset < 500L) {
                  this.timerSpeed = (float)this.fly.timerSpeedEnd.getInput();
               }

               event.setSneak(true);
            } else {
               this.lastReset = System.currentTimeMillis();
               this.setbacks = 4;
            }
         }
      }

      @Override
      void collision(CollisionEvent event) {
         if (event.getBlock() instanceof BlockAir && event.getBlockPos().getY() < this.floorY) {
            event.setBoundingBox(AugustusFlyModes.box(event.getBlockPos(), this.fly.vulcanCollisionY.getInput()));
         }
      }

      @Override
      void receive(ReceivePacketEvent event) {
         if (event.getPacket() instanceof S08PacketPlayerPosLook) {
            event.setCanceled(true);
            this.setbacks++;
         }
      }
   }
}
