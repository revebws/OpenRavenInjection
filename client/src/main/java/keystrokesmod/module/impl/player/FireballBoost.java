package keystrokesmod.module.impl.player;

import java.util.Locale;
import keystrokesmod.Raven;
import keystrokesmod.event.PreEntityVelocityEvent;
import keystrokesmod.event.PreExplosionPacketEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.lag.api.EnumLagDirection;
import keystrokesmod.lag.api.LagRequest;
import keystrokesmod.lag.timeout.AbstractTimeout;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C03PacketPlayer.C05PacketPlayerLook;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

final class FireballBoost {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static final int THROW_TIMEOUT_TICKS = 20;
   private static final int THROW_HOLD_TICKS = 3;
   private static final int FLIGHT_MAX_TICKS = 200;
   private static final double NORMAL_SPEED = 0.29;
   private final Scaffold owner;
   private final RiseTellyScaffold riseTelly;
   private volatile FireballBoost.Phase phase = FireballBoost.Phase.IDLE;
   private volatile boolean knockback;
   private volatile boolean stasis;
   private EntityPlayerSP player;
   private FireballBoost.Lag lag;
   private boolean bypassing;
   private volatile boolean spent;
   private double stasisX;
   private double stasisY;
   private double stasisZ;
   private int stasisStart;
   private int phaseStart;
   private int stasisReadyAt;
   private int stasisCount;
   private int placedCount;
   private int stasisPlaced;

   FireballBoost(Scaffold owner, RiseTellyScaffold riseTelly) {
      this.owner = owner;
      this.riseTelly = riseTelly;
   }

   private boolean usable() {
      return Utils.nullCheck() && this.owner.isEnabled() && this.owner.mode.getInput() == 1.0 && this.riseTelly.fireballBoost.isToggled();
   }

   boolean suspends() {
      if (Utils.nullCheck() && this.owner.isEnabled() && this.owner.mode.getInput() == 1.0) {
         ItemStack held = mc.thePlayer.getHeldItem();
         if (held == null || held.getItem() != Items.fire_charge) {
            this.spent = false;
            return false;
         }

         if (this.phase == FireballBoost.Phase.IDLE) {
            return !this.spent || Utils.isBindDown(mc.gameSettings.keyBindUseItem);
         }

         EntityPlayerSP current = this.player;
         return this.phase == FireballBoost.Phase.THROWN && current != null && current.ticksExisted - this.phaseStart < 3;
      } else {
         return false;
      }
   }

   boolean active() {
      return this.phase != FireballBoost.Phase.IDLE;
   }

   boolean boosting() {
      return this.phase == FireballBoost.Phase.FLIGHT;
   }

   void placed() {
      this.placedCount++;
   }

   void sent(SendPacketEvent event) {
      if (!event.isCanceled() && Utils.nullCheck()) {
         if (event.getPacket() instanceof C08PacketPlayerBlockPlacement placement) {
            if (this.phase == FireballBoost.Phase.IDLE && placement.getStack() != null && placement.getStack().getItem() == Items.fire_charge && this.usable()) {
               this.player = mc.thePlayer;
               this.phaseStart = this.player.ticksExisted;
               this.knockback = false;
               this.phase = FireballBoost.Phase.THROWN;
               this.setVelocityBypass(true);
               this.stasisCount = 0;
               this.placedCount = 0;
               if (this.riseTelly.fireballDelay.getInput() > 0.0) {
                  this.lag = new FireballBoost.Lag();
                  Raven.lagHandler.requestLag(new LagRequest(EnumLagDirection.ONLY_OUTBOUND, this.lag));
               }

               this.debug("Thrown, delaying outbound by " + this.delayMs() + " ms");
            }
         } else if (this.stasis && Utils.isHypixel() && event.getPacket() instanceof C03PacketPlayer packet && !(packet instanceof C05PacketPlayerLook)) {
            float yaw = packet.getRotating() ? packet.getYaw() : RotationUtils.serverRotations[0];
            float pitch = packet.getRotating() ? packet.getPitch() : RotationUtils.serverRotations[1];
            event.setCanceled(true);
            mc.thePlayer.sendQueue.addToSendQueue(new C05PacketPlayerLook(yaw, pitch, packet.isOnGround()));
         }
      }
   }

   void received(ReceivePacketEvent event) {
      if (this.phase != FireballBoost.Phase.IDLE && Utils.nullCheck()) {
         if (event.getPacket() instanceof S08PacketPlayerPosLook) {
            this.releaseStasis(false);
            this.finish("setback");
         }
      }
   }

   void velocity(PreEntityVelocityEvent event) {
      if (!event.isCanceled() && Utils.nullCheck() && event.packet.getEntityID() == mc.thePlayer.getEntityId()) {
         this.knockbackApplied();
      }
   }

   void explosion(PreExplosionPacketEvent event) {
      if (!event.isCanceled() && Utils.nullCheck()) {
         this.knockbackApplied();
      }
   }

   private void knockbackApplied() {
      if (this.phase == FireballBoost.Phase.THROWN) {
         this.knockback = true;
         this.debug("Knockback received");
      } else if (this.phase == FireballBoost.Phase.FLIGHT) {
         this.debug("Extra knockback, stasis released");
         this.releaseStasis(true);
         EntityPlayerSP current = this.player;
         if (current != null) {
            this.stasisReadyAt = current.ticksExisted + this.stasisDelay();
         }
      }
   }

   void capture() {
      if (this.phase == FireballBoost.Phase.THROWN && this.player != null && this.player == mc.thePlayer) {
         if (this.knockback || !(this.player.motionY <= 0.5) || !(Math.hypot(this.player.motionX, this.player.motionZ) <= 0.6)) {
            if (this.lag != null) {
               this.releaseLag();
               this.debug("Outbound delay flushed");
            }

            this.debug((this.knockback ? "Boost start" : "Boost start (detected by speed)") + this.motion());
            this.knockback = false;
            this.phase = FireballBoost.Phase.FLIGHT;
            this.phaseStart = this.player.ticksExisted;
            this.stasisReadyAt = this.player.ticksExisted + this.stasisDelay();
            this.setVelocityBypass(false);
         }
      }
   }

   void update() {
      if (this.phase != FireballBoost.Phase.IDLE) {
         if (this.usable() && this.player == mc.thePlayer) {
            int elapsed = this.player.ticksExisted - this.phaseStart;
            if (this.stasis && this.stasisExpired()) {
               this.releaseStasis(true);
            } else if (this.phase == FireballBoost.Phase.THROWN) {
               if (this.lag != null) {
                  Raven.lagHandler.releaseExpiredPackets(EnumLagDirection.OUTBOUND, this.delayMs());
               }

               if (elapsed < 0 || elapsed >= this.delayMs() / 50L + 20L) {
                  this.finish("no knockback received");
               }
            } else if (elapsed < 0 || elapsed > 200) {
               this.finish("time limit");
            } else if (this.player.onGround && elapsed > 2 && !this.stasis) {
               this.finish("landed");
            } else if (!this.stasis) {
               if (this.player.ticksExisted >= this.stasisReadyAt
                  && this.player.motionY <= 0.0
                  && Math.hypot(this.player.motionX, this.player.motionZ) <= this.normalSpeed()) {
                  this.finish("back to normal speed");
               } else {
                  if (this.player.ticksExisted >= this.stasisReadyAt && (!this.player.onGround || this.player.motionY > 0.0)) {
                     this.startStasis();
                  }
               }
            }
         } else {
            this.finish("scaffold or setting turned off");
         }
      }
   }

   private long delayMs() {
      return (long)this.riseTelly.fireballDelay.getInput();
   }

   private int stasisDelay() {
      return (int)this.riseTelly.fireballStasisDelay.getInput();
   }

   private double normalSpeed() {
      PotionEffect speed = this.player.getActivePotionEffect(Potion.moveSpeed);
      return 0.29 * (speed == null ? 1.0 : 1.0 + 0.2 * (speed.getAmplifier() + 1));
   }

   void freeze() {
      if (this.stasis && this.player != null && this.player == mc.thePlayer) {
         this.player.motionX = 0.0;
         this.player.motionY = 0.0;
         this.player.motionZ = 0.0;
      }
   }

   void input() {
      if (this.stasis && this.player != null && this.player == mc.thePlayer) {
         this.player.movementInput.moveForward = 0.0F;
         this.player.movementInput.moveStrafe = 0.0F;
         this.player.movementInput.jump = false;
      }
   }

   void finish(String reason) {
      if (this.phase != FireballBoost.Phase.IDLE) {
         this.spent = true;
         this.releaseLag();
         this.releaseStasis(true);
         this.setVelocityBypass(false);
         this.knockback = false;
         this.phase = FireballBoost.Phase.IDLE;
         this.player = null;
         this.debug("Finished: " + reason + ", stasis " + this.stasisCount + " times, placed " + this.placedCount + " blocks");
      }
   }

   private void releaseLag() {
      FireballBoost.Lag current = this.lag;
      this.lag = null;
      if (current != null) {
         current.forceTimeOut();
      }
   }

   private void startStasis() {
      this.stasisX = this.player.motionX;
      this.stasisY = this.player.motionY;
      this.stasisZ = this.player.motionZ;
      this.stasisStart = this.player.ticksExisted;
      this.stasis = true;
      this.stasisCount++;
      this.stasisPlaced = this.placedCount;
      this.debug("Stasis #" + this.stasisCount + " start" + this.motion() + (this.player.onGround ? " on ground" : ""));
      this.freeze();
   }

   private void releaseStasis(boolean restore) {
      if (this.stasis) {
         this.stasis = false;
         String state = this.owner.fireballPlacementState();
         this.debug(
            "Stasis #"
               + this.stasisCount
               + " released, placed "
               + (this.placedCount - this.stasisPlaced)
               + " this time, "
               + this.placedCount
               + " total"
               + (state != null && !state.isEmpty() ? ", last state: " + state : "")
         );
         EntityPlayerSP current = this.player;
         if (restore && current != null && current == mc.thePlayer) {
            current.motionX = this.stasisX;
            current.motionY = this.stasisY;
            current.motionZ = this.stasisZ;
         }
      }
   }

   private boolean stasisExpired() {
      int held = this.player.ticksExisted - this.stasisStart;
      return held < 0 || held >= (int)this.riseTelly.fireballStasisTicks.getInput();
   }

   private void setVelocityBypass(boolean bypass) {
      if (this.bypassing != bypass) {
         this.bypassing = bypass;
         if (ModuleManager.velocity != null) {
            ModuleManager.velocity.disable = bypass;
         }

         if (ModuleManager.antiKnockback != null) {
            ModuleManager.antiKnockback.disable = bypass;
         }
      }
   }

   private String motion() {
      return String.format(Locale.ROOT, " (horizontal %.2f, vertical %.2f)", Math.hypot(this.player.motionX, this.player.motionZ), this.player.motionY);
   }

   private void debug(String message) {
      if (this.riseTelly.fireballDebug.isToggled()) {
         String text = "&eFireball&7: " + message;
         if (mc.isCallingFromMinecraftThread()) {
            Utils.sendMessage(text);
         } else {
            mc.addScheduledTask(() -> Utils.sendMessage(text));
         }
      }
   }

   private final class Lag extends AbstractTimeout {
      Lag() {
      }

      @Override
      protected boolean shouldHaveTimedOut() {
         return FireballBoost.this.lag != this || FireballBoost.this.phase != FireballBoost.Phase.THROWN || !Utils.nullCheck();
      }
   }

   private enum Phase {
      IDLE,
      THROWN,
      FLIGHT;
   }
}
