package keystrokesmod.module.impl.combat;

import java.util.ArrayList;
import java.util.List;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.utility.PacketUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.client.C02PacketUseEntity.Action;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;

public final class WatchdogAutoBlock {
   private static final long FLUSH_TIMEOUT_MS = 329L;
   private static final int HURT_PAUSE_TICKS = 2;
   private final List<Packet<?>> queuedPackets = new ArrayList<>();
   private WatchdogAutoBlock.Stage stage = WatchdogAutoBlock.Stage.UNBLOCK;
   private boolean blinking;
   private boolean blinkActive;
   private boolean flushing;
   private boolean cycleActive;
   private boolean serverBlocking;
   private boolean visualBlocking;
   private boolean controllingThisTick;
   private volatile boolean shouldBlock;
   private volatile boolean sentC03LastTick = true;
   private boolean missedC03Tick;
   private volatile int hurtPauseTicks;
   private long lastFlushMs = System.currentTimeMillis();
   private boolean sentUseEntity;
   private boolean sentInteractOrPlace;
   private boolean sentDigOrSlotSwitch;
   private boolean sentSwing;

   public void beginTick() {
      this.missedC03Tick = !this.sentC03LastTick;
      this.sentC03LastTick = false;
      this.controllingThisTick = false;
   }

   public void onPlayerHurt() {
      this.hurtPauseTicks = 2;
   }

   public void setShouldBlock(boolean flag) {
      this.shouldBlock = flag;
   }

   public boolean isShouldBlock() {
      return this.shouldBlock;
   }

   public void onSendPacket(SendPacketEvent sendPacketEvent) {
      if (!this.flushing && !sendPacketEvent.isCanceled() && sendPacketEvent.getPacket() != null) {
         Minecraft minecraft = Minecraft.getMinecraft();
         if (minecraft.isCallingFromMinecraftThread()) {
            Packet packet = sendPacketEvent.getPacket();
            this.recordPacket(minecraft, packet);
            if (this.blinking) {
               this.queuedPackets.add(packet);
               sendPacketEvent.setCanceled(true);
            }
         }
      }
   }

   private void recordPacket(Minecraft minecraft, Packet<?> packet) {
      if (packet instanceof C02PacketUseEntity c02PacketUseEntity) {
         this.sentUseEntity = true;
         if (c02PacketUseEntity.getAction() != Action.ATTACK || c02PacketUseEntity.getHitVec() != null) {
            this.sentInteractOrPlace = true;
         }
      }

      if (packet instanceof C07PacketPlayerDigging) {
         this.sentDigOrSlotSwitch = true;
      }

      if (packet instanceof C08PacketPlayerBlockPlacement) {
         this.sentInteractOrPlace = true;
      }

      if (packet instanceof C09PacketHeldItemChange c09PacketHeldItemChange && minecraft.thePlayer != null && c09PacketHeldItemChange.getSlotId() != minecraft.thePlayer.inventory.currentItem) {
         this.sentDigOrSlotSwitch = true;
      }

      if (packet instanceof C0APacketAnimation) {
         this.sentSwing = true;
      }

      if (packet instanceof C03PacketPlayer) {
         this.sentC03LastTick = true;
         this.clearTickFlags();
      }
   }

   private void clearTickFlags() {
      this.sentUseEntity = false;
      this.sentInteractOrPlace = false;
      this.sentDigOrSlotSwitch = false;
      this.sentSwing = false;
   }

   private void flushPackets() {
      this.lastFlushMs = System.currentTimeMillis();
      this.clearTickFlags();
      if (!this.queuedPackets.isEmpty()) {
         ArrayList<Packet> arrayList = new ArrayList<>(this.queuedPackets);
         this.queuedPackets.clear();
         Minecraft minecraft = Minecraft.getMinecraft();
         if (minecraft.getNetHandler() != null && minecraft.getNetHandler().getNetworkManager().isChannelOpen()) {
            this.flushing = true;

            try {
               for (Packet packet : arrayList) {
                  PacketUtils.sendPacketNoEvent(packet);
               }
            } finally {
               this.flushing = false;
            }
         }
      }
   }

   private boolean isServerBlocking(Minecraft minecraft) {
      return this.cycleActive ? this.serverBlocking : minecraft.thePlayer != null && minecraft.thePlayer.isUsingItem();
   }

   private boolean holdingSword(Minecraft minecraft) {
      return minecraft.thePlayer != null && minecraft.thePlayer.getHeldItem() != null && minecraft.thePlayer.getHeldItem().getItem() instanceof ItemSword;
   }

   private void applyVisualBlock(Minecraft minecraft) {
      if (minecraft.thePlayer != null) {
         ItemStack heldItem = minecraft.thePlayer.getHeldItem();
         if (heldItem != null) {
            minecraft.thePlayer.setItemInUse(heldItem, heldItem.getMaxItemUseDuration());
            this.visualBlocking = true;
         }
      }
   }

   private void clearVisualBlock(Minecraft minecraft) {
      if (this.visualBlocking) {
         this.visualBlocking = false;
         if (minecraft.thePlayer != null
            && minecraft.thePlayer.isUsingItem()
            && (minecraft.thePlayer.getItemInUse() == null || minecraft.thePlayer.getItemInUse().getItem() instanceof ItemSword)) {
            minecraft.thePlayer.stopUsingItem();
         }
      }
   }

   private boolean sendUnblock(Minecraft minecraft) {
      if (!this.isServerBlocking(minecraft)) {
         return true;
      }

      if (this.holdingSword(minecraft) && !this.sentInteractOrPlace && !this.sentDigOrSlotSwitch && !this.sentUseEntity) {
         if (minecraft.getNetHandler() != null) {
            minecraft.getNetHandler()
               .addToSendQueue(
                  new C07PacketPlayerDigging(net.minecraft.network.play.client.C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN)
               );
         }

         this.serverBlocking = false;
         return true;
      } else {
         return false;
      }
   }

   private void sendBlock(Minecraft minecraft) {
      if (!this.isServerBlocking(minecraft) && this.holdingSword(minecraft) && minecraft.getNetHandler() != null) {
         ItemStack heldItem = minecraft.thePlayer.getHeldItem();
         minecraft.getNetHandler().addToSendQueue(new C08PacketPlayerBlockPlacement(heldItem));
         this.applyVisualBlock(minecraft);
         this.serverBlocking = true;
      }
   }

   private boolean tryAttack(Minecraft minecraft, Runnable runnable) {
      if (!this.isServerBlocking(minecraft) && !this.sentSwing && !this.sentDigOrSlotSwitch && !this.sentInteractOrPlace) {
         runnable.run();
         return true;
      } else {
         return false;
      }
   }

   private void startBlink() {
      this.blinking = true;
      this.blinkActive = true;
   }

   public boolean tick(Runnable runnable) {
      Minecraft minecraft = Minecraft.getMinecraft();
      if (this.missedC03Tick) {
         this.clearTickFlags();
         this.stop(true);
         this.controllingThisTick = true;
         return true;
      }

      if (this.visualBlocking && (minecraft.thePlayer == null || !minecraft.thePlayer.isUsingItem())) {
         this.visualBlocking = false;
      }

      if (this.hurtPauseTicks > 0) {
         this.hurtPauseTicks--;
         if (this.hurtPauseTicks > 0) {
            this.stop(false);
            this.controllingThisTick = false;
            return false;
         }
      }

      if (!this.cycleActive) {
         this.serverBlocking = !this.visualBlocking && minecraft.thePlayer != null && minecraft.thePlayer.isUsingItem();
         this.stage = this.serverBlocking ? WatchdogAutoBlock.Stage.UNBLOCK : WatchdogAutoBlock.Stage.START_UNBLOCKED;
         this.cycleActive = true;
         this.applyVisualBlock(minecraft);
      }

      if (this.stage == WatchdogAutoBlock.Stage.UNBLOCK) {
         this.startBlink();
         if (this.sendUnblock(minecraft)) {
            this.stage = WatchdogAutoBlock.Stage.PRE_ATTACK_1;
         }
      } else if (this.stage == WatchdogAutoBlock.Stage.PRE_ATTACK_1) {
         this.startBlink();
         this.stage = WatchdogAutoBlock.Stage.ATTACK_1;
      } else if (this.stage == WatchdogAutoBlock.Stage.START_UNBLOCKED || this.stage == WatchdogAutoBlock.Stage.ATTACK_1) {
         this.stage = WatchdogAutoBlock.Stage.ATTACK_2;
      }

      if (this.stage == WatchdogAutoBlock.Stage.HOLD_BLOCK) {
         this.stage = WatchdogAutoBlock.Stage.FLUSH_CYCLE;
      } else if (this.stage == WatchdogAutoBlock.Stage.FLUSH_COOLDOWN) {
         this.stage = WatchdogAutoBlock.Stage.UNBLOCK;
      } else {
         boolean flag = System.currentTimeMillis() - this.lastFlushMs >= 329L;
         if (this.stage == WatchdogAutoBlock.Stage.ATTACK_1) {
            this.tryAttack(minecraft, runnable);
            if (flag) {
               this.stage = WatchdogAutoBlock.Stage.POST_ATTACK_BLOCK_FLUSH;
            }
         } else if (this.stage == WatchdogAutoBlock.Stage.ATTACK_2 || flag) {
            boolean flag2 = this.tryAttack(minecraft, runnable);
            if (flag2 || flag) {
               this.stage = flag ? WatchdogAutoBlock.Stage.POST_ATTACK_BLOCK_FLUSH : WatchdogAutoBlock.Stage.POST_ATTACK_BLOCK;
            }
         }
      }

      this.controllingThisTick = true;
      return true;
   }

   public void tickEnd() {
      if (this.cycleActive) {
         Minecraft minecraft = Minecraft.getMinecraft();
         switch (this.stage) {
            case POST_ATTACK_BLOCK:
               this.sendBlock(minecraft);
               this.stage = WatchdogAutoBlock.Stage.HOLD_BLOCK;
               break;
            case POST_ATTACK_BLOCK_FLUSH:
               this.sendBlock(minecraft);
               this.flushPackets();
               this.startBlink();
               this.stage = WatchdogAutoBlock.Stage.FLUSH_COOLDOWN;
            case HOLD_BLOCK:
            default:
               break;
            case FLUSH_CYCLE:
               this.flushPackets();
               this.startBlink();
               this.stage = WatchdogAutoBlock.Stage.UNBLOCK;
         }
      }
   }

   public void stop(boolean flag) {
      Minecraft minecraft = Minecraft.getMinecraft();
      if (flag) {
         this.hurtPauseTicks = 0;
      }

      if (this.blinkActive) {
         this.flushPackets();
         this.blinking = false;
         this.blinkActive = false;
      }

      if (minecraft.thePlayer == null) {
         this.hardReset();
      } else if (!this.holdingSword(minecraft)) {
         this.clearVisualBlock(minecraft);
         this.cycleActive = false;
         this.serverBlocking = false;
         this.controllingThisTick = false;
      } else {
         if (this.missedC03Tick) {
            this.clearTickFlags();
         }

         if (!this.cycleActive || !this.isServerBlocking(minecraft) || this.sendUnblock(minecraft)) {
            if (this.hurtPauseTicks <= 0) {
               this.clearVisualBlock(minecraft);
            }

            this.cycleActive = false;
            this.serverBlocking = false;
            this.controllingThisTick = false;
         }
      }
   }

   public void disable() {
      this.shouldBlock = false;
      this.stop(true);
      this.clearVisualBlock(Minecraft.getMinecraft());
      this.hardReset();
   }

   public void hardReset() {
      this.queuedPackets.clear();
      this.blinking = false;
      this.blinkActive = false;
      this.flushing = false;
      this.cycleActive = false;
      this.serverBlocking = false;
      this.visualBlocking = false;
      this.controllingThisTick = false;
      this.shouldBlock = false;
      this.stage = WatchdogAutoBlock.Stage.UNBLOCK;
      this.hurtPauseTicks = 0;
      this.sentC03LastTick = true;
      this.missedC03Tick = false;
      this.clearTickFlags();
      this.lastFlushMs = System.currentTimeMillis();
   }

   public boolean isActive() {
      return this.cycleActive || this.blinking;
   }

   public boolean isVisualBlocking() {
      return this.visualBlocking;
   }

   public boolean isClientVisualOnly() {
      return (this.cycleActive || this.visualBlocking) && !this.serverBlocking;
   }

   public boolean isControllingAttacks() {
      return this.controllingThisTick || this.cycleActive || this.blinking;
   }

   public boolean shouldForceUseDown() {
      Minecraft minecraft = Minecraft.getMinecraft();
      return this.visualBlocking && minecraft.thePlayer != null && minecraft.thePlayer.isUsingItem() && this.holdingSword(minecraft);
   }

   public boolean canAttackNow() {
      Minecraft minecraft = Minecraft.getMinecraft();
      return minecraft.thePlayer != null && !this.isServerBlocking(minecraft) && !this.sentSwing && !this.sentDigOrSlotSwitch && !this.sentInteractOrPlace;
   }

   public boolean shouldCancelAttackClick() {
      return this.cycleActive || this.blinking || !this.canAttackNow();
   }

   private enum Stage {
      UNBLOCK,
      START_UNBLOCKED,
      PRE_ATTACK_1,
      ATTACK_1,
      ATTACK_2,
      POST_ATTACK_BLOCK,
      POST_ATTACK_BLOCK_FLUSH,
      HOLD_BLOCK,
      FLUSH_CYCLE,
      FLUSH_COOLDOWN;
   }
}
