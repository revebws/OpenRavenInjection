package keystrokesmod.module.impl.combat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.function.LongSupplier;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.player.AutoBlockin;
import keystrokesmod.module.impl.player.Scaffold;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemFishingRod;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C02PacketUseEntity.Action;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S40PacketDisconnect;

final class ZestTap {
   private static final int IDLE = 0;
   private static final int TRACK = 1;
   private static final int HIT1 = 2;
   private static final int THIRD_ARMED = 3;
   private static final int RELEASE = 4;
   private static final int RECOVER = 5;
   private static final int TRADE_GUARD = 6;
   private static final String[] STATE_NAMES = new String[]{"IDLE", "TRACK", "H1", "ARM", "REL", "REC", "TRADE"};
   private static final String[] PROFILES = new String[]{"Legit", "Adaptive", "Custom"};
   private static final double[] LEARNED_WEIGHTS = new double[]{0.0, 0.2, 0.35, 0.5, 0.6, 0.7, 0.7, 0.8, 0.8, 0.8};
   private static final int ATTEMPT_CAP = 12;
   private final SprintReset owner;
   private final Minecraft mc = Minecraft.getMinecraft();
   private final LongSupplier clock;
   private final Random random;
   private final List<Setting> settings = new ArrayList<>();
   private final SliderSetting cps;
   private final SliderSetting profile;
   private final SliderSetting variation;
   private final SliderSetting releaseLeadAdjust;
   private final SliderSetting postHoldAdjust;
   private final SliderSetting comboResetAdjust;
   private final SliderSetting customReleaseLead;
   private final SliderSetting customPostHold;
   private final SliderSetting customHitGap;
   private final ButtonSetting autoCps;
   private final ButtonSetting confirmedSync;
   private final ButtonSetting robustFilter;
   private final ButtonSetting smoothTiming;
   private final SliderSetting closeDistance;
   private final SliderSetting farDistance;
   private final SliderSetting spacingHysteresis;
   private final ButtonSetting adaptiveSpacing;
   private final ButtonSetting motionSpacing;
   private final ButtonSetting adaptiveDeadband;
   private final SliderSetting confirmScore;
   private final SliderSetting confirmTimeout;
   private final SliderSetting maxTargetRange;
   private final SliderSetting comboReset;
   private final ButtonSetting comboGate;
   private final ButtonSetting resetWhenHurt;
   private final ButtonSetting requireWHeld;
   private final ButtonSetting legitInputGuard;
   private final ButtonSetting sprintAssist;
   private final ButtonSetting keepStrafe;
   private final ButtonSetting groundOnly;
   private final ButtonSetting ignoreTeammates;
   private final ButtonSetting resetOnCorrection;
   private final long[] attemptAt = new long[12];
   private final int[] attemptEpoch = new int[12];
   private final int[] attemptTargetId = new int[12];
   private final double[] attemptDistance = new double[12];
   private final boolean[] attemptForward = new boolean[12];
   private final boolean[] attemptMatched = new boolean[12];
   private int attemptWrite;
   private final ZestTap.Samples hitGaps = new ZestTap.Samples(true);
   private final ZestTap.Samples confirmDelays = new ZestTap.Samples(true);
   private final ZestTap.Samples motionNoise = new ZestTap.Samples(false);
   private int state = 0;
   private int epoch = 1;
   private int releaseEpoch;
   private int comboConfidence;
   private int targetId = -1;
   private int prevTargetHurtTime;
   private int prevPlayerHurtTime;
   private int spacingZone;
   private boolean forwardWasHeld;
   private boolean releaseOwned;
   private boolean sprintStopOwned;
   private boolean thirdConfirmed;
   private long lastAttackAttemptAt;
   private long lastConfirmedAttemptAt;
   private long lastConfirmedAt;
   private long releaseStartAt;
   private long releaseUntil;
   private long recoverUntil;
   private long tradeGuardUntil;
   private long stateDeadlineAt;
   private double smoothDrift;
   private long cycleDrift;
   private double motionDistance = -1.0;
   private double motionVelocity;
   private long motionLastAt;
   private volatile boolean pendingFullReset;
   private volatile boolean pendingCorrectionReset;

   ZestTap(SprintReset sprintReset) {
      this(sprintReset, System::currentTimeMillis, new Random());
   }

   ZestTap(SprintReset sprintReset, LongSupplier longSupplier, Random random) {
      this.owner = sprintReset;
      this.clock = longSupplier;
      this.random = random;
      GroupSetting groupSetting = this.add(new GroupSetting("ZestTap Timing"));
      groupSetting.setOpened(true);
      this.cps = this.add(new SliderSetting(groupSetting, "CPS", " clicks/s", 16.0, 6.0, 20.0, 1.0));
      this.profile = this.add(new SliderSetting(groupSetting, "Timing profile", 0, PROFILES));
      this.variation = this.add(new SliderSetting(groupSetting, "Timing variation", " ms", 4.0, 0.0, 12.0, 1.0));
      this.releaseLeadAdjust = this.add(new SliderSetting(groupSetting, "Release lead adjust", " ms", 0.0, -20.0, 20.0, 1.0));
      this.postHoldAdjust = this.add(new SliderSetting(groupSetting, "Post hold adjust", " ms", 0.0, -20.0, 20.0, 1.0));
      this.comboResetAdjust = this.add(new SliderSetting(groupSetting, "Combo reset adjust", " ms", 0.0, -150.0, 150.0, 10.0));
      this.customReleaseLead = this.add(new SliderSetting(groupSetting, "Custom release lead", " ms", 38.0, 20.0, 90.0, 1.0));
      this.customPostHold = this.add(new SliderSetting(groupSetting, "Custom post hold", " ms", 34.0, 20.0, 90.0, 1.0));
      this.customHitGap = this.add(new SliderSetting(groupSetting, "Custom hit gap", " ms", 100.0, 60.0, 220.0, 5.0));
      this.autoCps = this.add(new ButtonSetting(groupSetting, "Auto CPS tuning", true));
      this.confirmedSync = this.add(new ButtonSetting(groupSetting, "Confirmed hit sync", true));
      this.robustFilter = this.add(new ButtonSetting(groupSetting, "Robust timing filter", true));
      this.smoothTiming = this.add(new ButtonSetting(groupSetting, "Smooth timing drift", true));
      GroupSetting groupSetting2 = this.add(new GroupSetting("ZestTap Spacing"));
      this.closeDistance = this.add(new SliderSetting(groupSetting2, "Close distance", " blocks", 2.55, 2.0, 3.2, 0.05));
      this.farDistance = this.add(new SliderSetting(groupSetting2, "Far distance", " blocks", 3.3, 2.6, 4.2, 0.05));
      this.spacingHysteresis = this.add(new SliderSetting(groupSetting2, "Spacing hysteresis", " blocks", 0.15, 0.05, 0.35, 0.05));
      this.adaptiveSpacing = this.add(new ButtonSetting(groupSetting2, "Adaptive spacing", true));
      this.motionSpacing = this.add(new ButtonSetting(groupSetting2, "Motion aware spacing", true));
      this.adaptiveDeadband = this.add(new ButtonSetting(groupSetting2, "Adaptive motion deadband", true));
      GroupSetting groupSetting3 = this.add(new GroupSetting("ZestTap Conditions"));
      this.confirmScore = this.add(new SliderSetting(groupSetting3, "Confirm score", "%", 70.0, 55.0, 90.0, 1.0));
      this.confirmTimeout = this.add(new SliderSetting(groupSetting3, "Confirm timeout", " ms", 0.0, 0.0, 500.0, 10.0));
      this.maxTargetRange = this.add(new SliderSetting(groupSetting3, "Max target range", " blocks", 4.25, 2.5, 6.0, 0.05));
      this.comboReset = this.add(new SliderSetting(groupSetting3, "Combo reset", " ms", 0.0, 0.0, 1500.0, 25.0));
      this.comboGate = this.add(new ButtonSetting(groupSetting3, "Combo gate", true));
      this.resetWhenHurt = this.add(new ButtonSetting(groupSetting3, "Reset when hurt", true));
      this.requireWHeld = this.add(new ButtonSetting(groupSetting3, "Require W held", true));
      this.legitInputGuard = this.add(new ButtonSetting(groupSetting3, "Legit input guard", true));
      this.sprintAssist = this.add(new ButtonSetting(groupSetting3, "Sprint assist", true));
      this.keepStrafe = this.add(new ButtonSetting(groupSetting3, "Keep strafe", true));
      this.groundOnly = this.add(new ButtonSetting(groupSetting3, "Ground only", false));
      this.ignoreTeammates = this.add(new ButtonSetting(groupSetting3, "Ignore teammates", true));
      this.resetOnCorrection = this.add(new ButtonSetting(groupSetting3, "Reset on correction", true));
   }

   private <T extends Setting> T add(T setting) {
      this.settings.add(setting);
      this.owner.registerSetting(setting);
      return (T)setting;
   }

   void visibility(boolean flag) {
      for (Setting setting : this.settings) {
         setting.setVisible(flag, this.owner);
      }

      if (flag) {
         boolean input = (int)this.profile.getInput() == 2 || !this.autoCps.isToggled();
         this.customReleaseLead.setVisible(input, this.owner);
         this.customPostHold.setVisible(input, this.owner);
         this.customHitGap.setVisible(input, this.owner);
         Utils.correctValue(this.closeDistance, this.farDistance);
      }
   }

   boolean owns(Setting setting) {
      return this.settings.contains(setting);
   }

   String info() {
      int input = (int)this.profile.getInput();
      return "ZestTap " + (input >= 0 && input < PROFILES.length ? PROFILES[input] : PROFILES[0]);
   }

   void enable() {
      this.fullReset(true);
   }

   void disable() {
      this.fullReset(true);
   }

   void onWorldUnload() {
      this.fullReset(true);
   }

   void onPreUpdate() {
      long asLong = this.clock.getAsLong();
      this.drainPendingResets(asLong);
      if (!this.contextAllows()) {
         this.fullReset(false);
      } else {
         Entity entity = this.targetId >= 0 ? this.mc.theWorld.getEntityByID(this.targetId) : null;
         EntityPlayer entityPlayer = entity instanceof EntityPlayer && this.isValidTarget((EntityPlayer)entity) ? (EntityPlayer)entity : null;
         double amount = entityPlayer != null ? this.mc.thePlayer.getDistanceToEntity(entityPlayer) : 0.0;
         this.tickTiming(asLong, entityPlayer != null ? entityPlayer.getEntityId() : -1, entityPlayer != null, entityPlayer != null ? entityPlayer.hurtTime : 0, this.mc.thePlayer.hurtTime, amount);
      }
   }

   void onSendPacket(SendPacketEvent sendPacketEvent) {
      if (!sendPacketEvent.isCanceled() && sendPacketEvent.getPacket() instanceof C02PacketUseEntity) {
         C02PacketUseEntity packet = (C02PacketUseEntity)sendPacketEvent.getPacket();
         if (packet.getAction() == Action.ATTACK && this.contextAllows()) {
            Entity entityFromWorld = packet.getEntityFromWorld(this.mc.theWorld);
            if (entityFromWorld instanceof EntityPlayer && this.isValidTarget((EntityPlayer)entityFromWorld)) {
               boolean flag = this.mc.gameSettings != null && this.mc.gameSettings.keyBindForward.isKeyDown() && !this.mc.gameSettings.keyBindBack.isKeyDown();
               if (!this.requireWHeld.isToggled() || flag) {
                  long asLong = this.clock.getAsLong();
                  double distanceToEntity = this.mc.thePlayer.getDistanceToEntity(entityFromWorld);
                  this.tickTiming(asLong, entityFromWorld.getEntityId(), true, ((EntityPlayer)entityFromWorld).hurtTime, this.mc.thePlayer.hurtTime, distanceToEntity);
                  this.recordAttempt(entityFromWorld.getEntityId(), asLong, distanceToEntity, flag || !this.requireWHeld.isToggled(), ((EntityPlayer)entityFromWorld).hurtTime);
               }
            }
         }
      }
   }

   void onReceivePacket(ReceivePacketEvent receivePacketEvent) {
      Packet packet = receivePacketEvent.getPacket();
      if (!(packet instanceof S01PacketJoinGame) && !(packet instanceof S07PacketRespawn) && !(packet instanceof S40PacketDisconnect)) {
         if (this.resetOnCorrection.isToggled() && packet instanceof S08PacketPlayerPosLook) {
            this.pendingCorrectionReset = true;
         }
      } else {
         this.pendingFullReset = true;
      }
   }

   private void drainPendingResets(long time) {
      if (this.pendingFullReset) {
         this.pendingFullReset = false;
         this.pendingCorrectionReset = false;
         this.fullReset(true);
      } else if (this.pendingCorrectionReset) {
         this.pendingCorrectionReset = false;
         this.resetCycleKeepTarget(time);
      }
   }

   void onPrePlayerInput(PrePlayerInputEvent prePlayerInputEvent) {
      long asLong = this.clock.getAsLong();
      this.drainPendingResets(asLong);
      float forward = prePlayerInputEvent.getForward();
      this.forwardWasHeld = forward > 0.05F && prePlayerInputEvent.isForwardPressed();
      if (!this.contextAllows()) {
         if (this.releaseOwned || this.state == 3 || this.state == 4) {
            this.cancelRelease();
         }
      } else if (this.requireWHeld.isToggled() && !this.forwardWasHeld) {
         if (this.releaseOwned || this.state == 3 || this.state == 4) {
            this.resetCycleKeepTarget(asLong);
         }
      } else if (!this.shouldRelease(asLong, this.forwardWasHeld, forward)) {
         this.releaseOwned = false;
         this.sprintStopOwned = false;
      } else {
         prePlayerInputEvent.setForwardPressed(false);
         prePlayerInputEvent.setForward(0.0F);
         if (!this.keepStrafe.isToggled()) {
            prePlayerInputEvent.setStrafe(0.0F);
         }

         if (this.sprintAssist.isToggled()) {
            prePlayerInputEvent.setSprintPressed(false);
            if (!this.sprintStopOwned && this.mc.thePlayer != null && this.mc.thePlayer.isSprinting()) {
               this.mc.thePlayer.setSprinting(false);
               this.sprintStopOwned = true;
            }
         }
      }
   }

   void recordAttemptForTest(int index, long time, double amount, boolean flag, int index2) {
      this.recordAttempt(index, time, amount, flag, index2);
   }

   void tickTimingForTest(long time, int index, boolean flag, int index2, int index3, double amount) {
      this.tickTiming(time, index, flag, index2, index3, amount);
   }

   boolean shouldReleaseForTest(long time, boolean flag) {
      return this.shouldRelease(time, flag, flag ? 1.0F : 0.0F);
   }

   boolean suppressesSprint() {
      return this.releaseOwned && this.sprintAssist.isToggled();
   }

   long releaseStartForTest() {
      return this.releaseStartAt;
   }

   long releaseUntilForTest() {
      return this.releaseUntil;
   }

   String stateName() {
      return STATE_NAMES[this.state];
   }

   void setComboGateForTest(boolean flag) {
      this.comboGate.setEnabled(flag);
   }

   void setResetWhenHurtForTest(boolean flag) {
      this.resetWhenHurt.setEnabled(flag);
   }

   void setResetOnCorrectionForTest(boolean flag) {
      this.resetOnCorrection.setEnabled(flag);
   }

   void triggerCorrectionForTest(long time) {
      if (this.resetOnCorrection.isToggled()) {
         this.resetCycleKeepTarget(time);
      }
   }

   private void recordAttempt(int index, long time, double amount, boolean flag, int index2) {
      if (index >= 0 && !(amount > this.maxTargetRange.getInput())) {
         if (index != this.targetId) {
            this.switchTarget(index, time, index2, amount);
         }

         if (this.lastAttackAttemptAt <= 0L || time < this.lastAttackAttemptAt || time - this.lastAttackAttemptAt >= 12L) {
            this.lastAttackAttemptAt = time;
            int attemptWrite2 = this.attemptWrite;
            this.attemptAt[attemptWrite2] = time;
            this.attemptEpoch[attemptWrite2] = this.epoch;
            this.attemptTargetId[attemptWrite2] = index;
            this.attemptDistance[attemptWrite2] = amount;
            this.attemptForward[attemptWrite2] = flag;
            this.attemptMatched[attemptWrite2] = false;
            this.attemptWrite = (this.attemptWrite + 1) % 12;
         }
      }
   }

   private void tickTiming(long time, int index, boolean flag, int index2, int index3, double amount) {
      boolean flag2 = index3 > this.prevPlayerHurtTime && index3 > 0;
      this.prevPlayerHurtTime = index3;
      if (flag2 && (this.resetWhenHurt.isToggled() || this.comboGate.isToggled())) {
         this.enterTradeGuard(time);
      }

      if (index >= 0 && flag && amount <= this.maxTargetRange.getInput()) {
         if (index != this.targetId) {
            this.switchTarget(index, time, index2, amount);
         }

         this.updateMotion(time, amount);
      } else if (this.targetId >= 0) {
         this.fullReset(false);
         return;
      }

      this.expireAttempts(time);
      if (this.state == 6 && time >= this.tradeGuardUntil) {
         this.tradeGuardUntil = 0L;
         this.follow(time);
      }

      if (this.targetId >= 0) {
         if (!flag2 && this.state != 6 && index2 > this.prevTargetHurtTime && index2 >= 8) {
            int bestAttempt = this.findBestAttempt(time);
            if (bestAttempt >= 0) {
               this.confirmHit(bestAttempt, time);
            }
         }

         this.prevTargetHurtTime = index2;
      }

      if (this.state == 5 && time >= this.recoverUntil) {
         this.finishRecovery(time);
      }

      if ((this.state == 3 || this.state == 4) && this.releaseUntil > 0L && time >= this.releaseUntil) {
         this.finishReleaseWindow(time);
      }

      if (this.lastConfirmedAt > 0L && time - this.lastConfirmedAt > this.comboResetMs() && this.state != 6 && this.state != 0) {
         this.resetCycleKeepTarget(time);
      }

      if (this.state != 0 && this.stateDeadlineAt > 0L && time > this.stateDeadlineAt) {
         this.resetCycleKeepTarget(time);
      }
   }

   private boolean shouldRelease(long time, boolean flag, float value) {
      if (!flag) {
         if (this.state == 3 || this.state == 4) {
            this.resetCycleKeepTarget(time);
         }

         return false;
      } else if (this.state == 5) {
         if (time >= this.recoverUntil) {
            this.finishRecovery(time);
         }

         return false;
      } else {
         if (this.state == 6) {
            return false;
         }

         if (this.releaseEpoch != this.epoch) {
            if (this.releaseStartAt > 0L || this.releaseUntil > 0L) {
               this.cancelRelease();
            }

            return false;
         } else {
            boolean flag2 = (this.state == 3 || this.state == 4) && this.releaseStartAt > 0L && time >= this.releaseStartAt && time < this.releaseUntil;
            if (flag2) {
               if (this.legitInputGuard.isToggled() && value <= 0.05F) {
                  this.releaseOwned = false;
                  this.sprintStopOwned = false;
                  return false;
               } else {
                  this.state = 4;
                  this.releaseOwned = true;
                  return true;
               }
            } else {
               if ((this.state == 3 || this.state == 4) && this.releaseUntil > 0L && time >= this.releaseUntil) {
                  this.finishReleaseWindow(time);
               }

               return false;
            }
         }
      }
   }

   private void confirmHit(int index, long time) {
      long time2 = this.attemptAt[index];
      if (time2 > 0L) {
         this.attemptMatched[index] = true;
         long time3 = time - time2;
         if (!this.robustFilter.isToggled() || this.confirmDelays.fits(time3, 45.0)) {
            this.confirmDelays.add(time3);
         }

         long time4 = 0L;
         if (this.lastConfirmedAttemptAt > 0L) {
            time4 = time2 - this.lastConfirmedAttemptAt;
            if (time4 > 0L && time4 <= this.comboResetMs() && (!this.robustFilter.isToggled() || this.hitGaps.fits(time4, 28.0))) {
               this.hitGaps.add(time4);
            }
         }

         this.lastConfirmedAttemptAt = time2;
         this.lastConfirmedAt = time;
         if (this.state != 6) {
            this.comboConfidence = Math.min(3, this.comboConfidence + 1);
            if (this.state != 0 && this.state != 1) {
               if (this.state == 2) {
                  if (this.comboGate.isToggled() && this.comboConfidence < 2) {
                     this.state = 1;
                     this.stateDeadlineAt = time + this.comboResetMs();
                  } else {
                     this.scheduleThirdRelease(time2, time);
                  }
               } else if (this.state == 3 || this.state == 4) {
                  this.thirdConfirmed = true;
                  long time5 = Math.max(22L, this.postHoldMs(this.predictedGap()) + Math.round(this.cycleDrift * 0.25));
                  if (this.releaseStartAt <= 0L || this.releaseStartAt > time) {
                     this.releaseStartAt = time;
                  }

                  this.releaseUntil = Math.max(this.releaseUntil, time + time5);
                  this.state = 4;
                  this.stateDeadlineAt = this.releaseUntil + 120L;
               }
            } else if (this.comboGate.isToggled() && (this.comboConfidence < 2 || time4 < 350L)) {
               this.state = 2;
               this.stateDeadlineAt = time + this.comboResetMs();
            } else {
               this.scheduleThirdRelease(time2, time);
            }
         }
      }
   }

   private void scheduleThirdRelease(long time, long time2) {
      double amount = this.predictedGap();
      long time3 = this.releaseLeadMs(amount);
      long time4 = this.postHoldMs(amount);
      long time5 = this.nextCycleDrift();
      if ((int)this.profile.getInput() == 0) {
         long time6 = Math.max(1L, Math.round(amount * 0.045));
         time5 = Math.max(-time6, Math.min(time6, time5));
         this.cycleDrift = time5;
      }

      long time7 = time + Math.round(amount);
      if (time2 > time7 + 35L) {
         if (time2 - time > this.confirmTimeoutMs()) {
            this.cancelRelease();
            this.follow(time2);
            return;
         }

         long time8 = Math.max(22L, time4);
         this.releaseStartAt = time2;
         this.releaseUntil = Math.max(time2 + time8, time2 + time8 + Math.round(time5 * 0.45));
      } else {
         this.releaseStartAt = Math.max(time2, time7 - time3 + time5);
         this.releaseUntil = time7 + time4 + Math.round(time5 * 0.45);
         if (this.releaseUntil <= this.releaseStartAt + 16L) {
            this.releaseUntil = this.releaseStartAt + Math.max(22L, time4);
         }

         if (this.releaseStartAt > time2 && this.releaseUntil - this.releaseStartAt < 52L) {
            this.releaseUntil = this.releaseStartAt + 52L;
         }
      }

      this.releaseEpoch = this.epoch;
      this.thirdConfirmed = false;
      this.state = 3;
      this.stateDeadlineAt = this.releaseUntil + Math.max(120L, this.confirmTimeoutMs());
   }

   private int findBestAttempt(long time) {
      double amount = this.confirmDelays.count > 0 ? this.confirmDelays.median() : 95.0;
      long time2 = this.confirmTimeoutMs();
      double input = this.confirmScore.getInput() / 100.0;
      double amount2 = this.confirmDelays.count >= 3 ? Math.max(45.0, this.confirmDelays.spread(this.confirmDelays.median()) * 3.0) : 90.0;
      int index = -1;
      double amount3 = -1.0;
      long time3 = Long.MAX_VALUE;

      for (int i = 0; i < 12; i++) {
         if (this.attemptAt[i] > 0L
            && !this.attemptMatched[i]
            && this.attemptEpoch[i] == this.epoch
            && this.attemptTargetId[i] == this.targetId) {
            long time4 = time - this.attemptAt[i];
            if (time4 >= 12L && time4 <= time2) {
               long time5 = Math.abs(Math.round(time4 - amount));
               double amount4 = 0.65
                  + (time5 <= amount2 ? 0.15 : (time5 <= amount2 * 1.8 ? 0.08 : 0.03))
                  + (this.attemptDistance[i] <= this.maxTargetRange.getInput() + 0.25 ? 0.1 : 0.0)
                  + (this.attemptForward[i] ? 0.05 : 0.0);
               if (!(amount4 < input) && (amount4 > amount3 || Math.abs(amount4 - amount3) < 1.0E-4 && time5 < time3)) {
                  index = i;
                  amount3 = amount4;
                  time3 = time5;
               }
            }
         }
      }

      return index;
   }

   private void expireAttempts(long time) {
      long time2 = this.confirmTimeoutMs();

      for (int i = 0; i < 12; i++) {
         if (this.attemptAt[i] > 0L && (this.attemptEpoch[i] != this.epoch || this.attemptMatched[i] || time - this.attemptAt[i] > time2)) {
            this.attemptAt[i] = 0L;
            this.attemptTargetId[i] = -1;
            this.attemptMatched[i] = false;
         }
      }
   }

   private void enterTradeGuard(long time) {
      this.epoch++;
      this.comboConfidence = 0;
      this.resetCombo();
      this.state = 6;
      this.tradeGuardUntil = time + Math.round(clamp(this.predictedGap() * 1.25, 140.0, 260.0));
      this.stateDeadlineAt = this.tradeGuardUntil + 120L;
   }

   private void finishReleaseWindow(long time) {
      this.releaseOwned = false;
      this.sprintStopOwned = false;
      if (this.thirdConfirmed) {
         this.state = 5;
         double amount = this.predictedGap() * 0.34 * ((int)this.profile.getInput() == 1 ? 0.9 : 1.0);
         this.recoverUntil = time + Math.round(clamp(amount, 30.0, 55.0));
         this.stateDeadlineAt = this.recoverUntil + 100L;
      } else {
         this.cancelRelease();
         this.follow(time);
      }
   }

   private void finishRecovery(long time) {
      this.cancelRelease();
      this.follow(time);
   }

   private void follow(long time) {
      if (this.targetId >= 0) {
         this.state = 1;
         this.stateDeadlineAt = time + this.comboResetMs();
      } else {
         this.state = 0;
         this.stateDeadlineAt = 0L;
      }
   }

   private void resetCycleKeepTarget(long time) {
      this.epoch++;
      this.comboConfidence = 0;
      this.resetCombo();
      this.follow(time);
   }

   private void switchTarget(int index, long time, int index2, double amount) {
      this.epoch++;
      this.targetId = index;
      this.prevTargetHurtTime = index2;
      this.comboConfidence = 0;
      this.resetCombo();
      this.resetMotion();
      this.updateMotion(time, amount);
      if (this.state != 6) {
         this.state = 1;
         this.stateDeadlineAt = time + this.comboResetMs();
      }
   }

   private void resetCombo() {
      this.lastAttackAttemptAt = 0L;
      this.lastConfirmedAttemptAt = 0L;
      this.lastConfirmedAt = 0L;
      this.cancelRelease();
      Arrays.fill(this.attemptAt, 0L);
      Arrays.fill(this.attemptTargetId, -1);
      Arrays.fill(this.attemptMatched, false);
      this.attemptWrite = 0;
   }

   private void cancelRelease() {
      this.releaseStartAt = 0L;
      this.releaseUntil = 0L;
      this.recoverUntil = 0L;
      this.releaseEpoch = 0;
      this.thirdConfirmed = false;
      this.releaseOwned = false;
      this.sprintStopOwned = false;
   }

   private void fullReset(boolean flag) {
      this.pendingFullReset = false;
      this.pendingCorrectionReset = false;
      this.epoch++;
      this.comboConfidence = 0;
      this.targetId = -1;
      this.prevTargetHurtTime = 0;
      this.prevPlayerHurtTime = 0;
      this.tradeGuardUntil = 0L;
      this.state = 0;
      this.stateDeadlineAt = 0L;
      this.forwardWasHeld = false;
      this.resetCombo();
      this.resetMotion();
      if (flag) {
         this.hitGaps.clear();
         this.confirmDelays.clear();
         this.smoothDrift = 0.0;
         this.cycleDrift = 0L;
      }
   }

   private long nextCycleDrift() {
      double input = this.variation.getInput();
      if (input <= 0.0) {
         this.smoothDrift = 0.0;
         this.cycleDrift = 0L;
         return 0L;
      } else if (!this.smoothTiming.isToggled()) {
         this.cycleDrift = Math.round((this.random.nextDouble() * 2.0 - 1.0) * input);
         return this.cycleDrift;
      } else {
         double amount = (this.random.nextDouble() + this.random.nextDouble() - 1.0) * input;
         this.smoothDrift = clamp(this.smoothDrift * 0.82 + amount * 0.18, -input, input);
         this.cycleDrift = Math.round(this.smoothDrift);
         return this.cycleDrift;
      }
   }

   private double predictedGap() {
      int input = (int)this.profile.getInput();
      double amount = input != 2 && this.autoCps.isToggled()
         ? clamp(Math.max(95.0, 1050.0 / clamp(this.cps.getInput(), 6.0, 20.0)) * (input == 1 ? 0.96 : 1.0), 85.0, 190.0)
         : this.customHitGap.getInput();
      if (this.confirmedSync.isToggled() && this.hitGaps.count != 0) {
         double amount2 = LEARNED_WEIGHTS[this.hitGaps.count];
         return amount * (1.0 - amount2) + clamp(this.hitGaps.median(), 70.0, 260.0) * amount2;
      } else {
         return amount;
      }
   }

   private long confirmTimeoutMs() {
      double input = this.confirmTimeout.getInput();
      if (input > 0.0) {
         return Math.round(input);
      }

      if (this.confirmDelays.count < 3) {
         return Math.round(clamp(3500.0 / clamp(this.cps.getInput(), 6.0, 20.0), 300.0, 400.0));
      }

      double amount = this.confirmDelays.median();
      return Math.round(clamp(amount + Math.max(70.0, this.confirmDelays.spread(amount) * 3.0), 120.0, 450.0));
   }

   private long comboResetMs() {
      double input = this.comboReset.getInput() > 0.0 ? this.comboReset.getInput() : Math.max(1000.0, this.predictedGap() * 4.2);
      return Math.round(clamp(input + this.comboResetAdjust.getInput(), 350.0, 1500.0));
   }

   private long releaseLeadMs(double amount) {
      int input = (int)this.profile.getInput();
      int input2 = (int)Math.round(this.releaseLeadAdjust.getInput());
      if (input != 2 && this.autoCps.isToggled()) {
         double amount2 = this.adaptiveSpacing.isToggled() ? (this.spacingZone == 1 ? 4.0 : (this.spacingZone == 2 ? -5.0 : 0.0)) : 0.0;
         amount2 = clamp(amount2 + clamp(this.approachSpeed() * 0.85, -5.0, 5.0), -8.0, 8.0);
         return Math.round(shifted(clamp(amount * (input == 1 ? 0.4 : 0.36), 30.0, input == 1 ? 50.0 : 45.0) + amount2, input2));
      } else {
         return Math.round(clamp(this.customReleaseLead.getInput() + input2, 20.0, 90.0));
      }
   }

   private long postHoldMs(double amount) {
      int input = (int)this.profile.getInput();
      int input2 = (int)Math.round(this.postHoldAdjust.getInput());
      if (input != 2 && this.autoCps.isToggled()) {
         double amount2 = this.adaptiveSpacing.isToggled() ? (this.spacingZone == 1 ? 4.0 : (this.spacingZone == 2 ? -4.0 : 0.0)) : 0.0;
         amount2 += clamp(this.approachSpeed() * 0.45, -3.0, 3.0);
         return Math.round(shifted(clamp(amount * (input == 1 ? 0.36 : 0.32), 28.0, input == 1 ? 55.0 : 50.0) + amount2, input2));
      } else {
         return Math.round(clamp(this.customPostHold.getInput() + input2, 20.0, 90.0));
      }
   }

   private static double shifted(double amount, int index) {
      int index2 = index > 20 ? index - 20 : (index < -20 ? index + 20 : 0);
      return clamp(amount + index, Math.max(0.0, 22.0 + Math.min(0, index2)), 70.0 + Math.max(0, index2));
   }

   private double approachSpeed() {
      if (!this.motionSpacing.isToggled()) {
         return 0.0;
      } else {
         double amount = this.adaptiveDeadband.isToggled() && this.motionNoise.count >= 3 ? clamp(this.motionNoise.median() * 2.5, 0.25, 0.65) : 0.35;
         double amount2 = -this.motionVelocity;
         if (Math.abs(amount2) <= amount) {
            return 0.0;
         } else {
            return amount2 > 0.0 ? amount2 - amount : amount2 + amount;
         }
      }
   }

   private void resetMotion() {
      this.motionDistance = -1.0;
      this.motionVelocity = 0.0;
      this.motionLastAt = 0L;
      this.motionNoise.clear();
      this.spacingZone = 0;
   }

   private void updateMotion(long time, double amount) {
      if (this.motionDistance < 0.0) {
         this.motionDistance = amount;
         this.motionVelocity = 0.0;
         this.motionLastAt = time;
      } else {
         long time2 = time - this.motionLastAt;
         if (time2 < 15L) {
            return;
         }

         double amount2 = time2 / 1000.0;
         double amount3 = this.motionDistance + this.motionVelocity * amount2;
         double amount4 = amount - amount3;
         this.motionDistance = amount3 + 0.55 * amount4;
         this.motionVelocity = clamp(this.motionVelocity + 0.08 / amount2 * amount4, -7.0, 7.0);
         this.motionNoise.add(Math.min(3.0, Math.abs(amount4) / Math.max(0.05, amount2)));
         this.motionLastAt = time;
      }

      double input = this.closeDistance.getInput();
      double amount5 = Math.max(input + 0.05, this.farDistance.getInput());
      double input2 = this.spacingHysteresis.getInput();
      if ((this.spacingZone != 1 || !(this.motionDistance > input + input2)) && (this.spacingZone != 2 || !(this.motionDistance < amount5 - input2))) {
         if (this.spacingZone == 0 && this.motionDistance <= input) {
            this.spacingZone = 1;
         } else if (this.spacingZone == 0 && this.motionDistance >= amount5) {
            this.spacingZone = 2;
         }
      } else {
         this.spacingZone = 0;
      }
   }

   private boolean contextAllows() {
      if (Utils.nullCheck()
         && this.mc.inGameHasFocus
         && this.mc.currentScreen == null
         && !this.mc.thePlayer.isDead
         && !this.mc.thePlayer.isRiding()
         && !this.mc.thePlayer.capabilities.isFlying
         && !this.mc.thePlayer.isInWater()
         && !this.mc.thePlayer.isInLava()
         && !this.mc.thePlayer.isOnLadder()
         && !this.isYielding()
         && (!this.groundOnly.isToggled() || this.mc.thePlayer.onGround)) {
         ItemStack heldItem = this.mc.thePlayer.getHeldItem();
         return heldItem == null || !(heldItem.getItem() instanceof ItemBow) && !(heldItem.getItem() instanceof ItemFishingRod);
      } else {
         return false;
      }
   }

   private boolean isYielding() {
      Scaffold module = (Scaffold)ModuleManager.getModule(Scaffold.class);
      if (!Scaffold.active && (module == null || !module.isEnabled())) {
         return AutoBlockin.active ? true : ModuleManager.bedAura != null && ModuleManager.bedAura.isActivelyMining();
      } else {
         return true;
      }
   }

   private boolean isValidTarget(EntityPlayer entityPlayer) {
      return entityPlayer != null
            && entityPlayer != this.mc.thePlayer
            && !entityPlayer.isDead
            && entityPlayer.deathTime <= 0
            && this.mc.theWorld.getEntityByID(entityPlayer.getEntityId()) != null
            && !AntiBot.isBot(entityPlayer)
            && !Utils.isFriended(entityPlayer)
            && (!this.ignoreTeammates.isToggled() || !Utils.isTeammate(entityPlayer))
         ? this.mc.thePlayer.getDistanceToEntity(entityPlayer) <= this.maxTargetRange.getInput()
         : false;
   }

   private static double clamp(double amount, double amount2, double amount3) {
      return Math.max(amount2, Math.min(amount3, amount));
   }

   private static final class Samples {
      private final double[] values = new double[9];
      private final boolean whole;
      private int count;
      private int next;

      Samples(boolean flag) {
         this.whole = flag;
      }

      private void clear() {
         this.count = 0;
         this.next = 0;
      }

      private void add(double amount) {
         this.values[this.next] = amount;
         this.next = (this.next + 1) % this.values.length;
         this.count = Math.min(this.values.length, this.count + 1);
      }

      private boolean fits(double amount, double amount2) {
         if (this.count < 3) {
            return true;
         }

         double amount3 = this.median();
         return Math.abs(amount - amount3) <= Math.max(amount2, this.spread(amount3) * 3.0);
      }

      private double median() {
         return this.middle(Arrays.copyOf(this.values, this.count));
      }

      private double spread(double amount) {
         double[] amounts2 = new double[this.count];

         for (int i = 0; i < this.count; i++) {
            amounts2[i] = Math.abs(this.values[i] - amount);
         }

         return this.middle(amounts2);
      }

      private double middle(double[] amounts) {
         if (amounts.length == 0) {
            return 0.0;
         }

         Arrays.sort(amounts);
         int index = amounts.length / 2;
         double amounts2 = amounts.length % 2 == 1 ? amounts[index] : (amounts[index - 1] + amounts[index]) * 0.5;
         return this.whole ? Math.round(amounts2) : amounts2;
      }
   }
}
