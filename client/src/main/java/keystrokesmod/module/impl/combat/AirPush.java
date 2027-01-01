package keystrokesmod.module.impl.combat;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import io.github.raveninjection.client.protocol.InClientVia;
import io.github.raveninjection.client.protocol.backend.vialoadingbase.ViaLoadingBase;
import io.github.raveninjection.client.protocol.backend.viaversion.api.protocol.version.ProtocolVersion;
import java.util.ArrayList;
import java.util.List;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.event.GameTickEvent;
import keystrokesmod.event.PostMotionEvent;
import keystrokesmod.event.PrePlayerInteractEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.mixin.impl.accessor.IAccessorEntityPlayerSP;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.combat.velocity.HypixelVelocity;
import keystrokesmod.module.impl.movement.LongJump;
import keystrokesmod.module.impl.player.AutoBlockin;
import keystrokesmod.module.impl.player.Scaffold;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.PacketUtils;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemSword;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.client.C02PacketUseEntity.Action;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S40PacketDisconnect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

public class AirPush extends Module {
   private final SliderSetting reduceTicks;
   private final SliderSetting farTargetTicks;
   private final SliderSetting minFarDistance;
   private final SliderSetting fallbackRange;
   private final SliderSetting chance;
   private final SliderSetting delayTicks;
   private final SliderSetting delayRange;
   private final ButtonSetting closeFallback;
   private final ButtonSetting onlyWhileSprinting;
   private final ButtonSetting ignoreSetback;
   private final ButtonSetting ignoreLiquid;
   private final ButtonSetting requireTarget;
   private final ButtonSetting ignoreTeammates;
   private final ButtonSetting delay;
   private final ButtonSetting delayUntilGround;
   private final List<Packet<?>> delayedPackets = new ArrayList<>();
   private volatile boolean delaying;
   private volatile boolean replayingDelayed;
   private volatile boolean pendingSetback;
   private volatile boolean pendingReset;
   private volatile boolean cachedTriggerSuppressed;
   private volatile boolean cachedShouldDelay;
   private volatile int reduceTick = -1;
   private int delayTickCount;
   private int lastAttackTick = -1;
   private int serverSlot = -1;
   private boolean swordBlocked;
   private boolean sentActionThisTick;
   private boolean suppressDig;
   private boolean forcingSlowdown;
   private EntityPlayer pendingTarget;
   private EntityPlayer armedCloseTarget;

   public AirPush() {
      super("Air Push", category.combat);
      this.liteModule = true;
      this.closetModule = true;
      this.registerSetting(this.reduceTicks = new SliderSetting("Reduce ticks", 2.0, 1.0, 5.0, 1.0));
      this.registerSetting(this.farTargetTicks = new SliderSetting("Far target ticks", 2.0, 1.0, 5.0, 1.0));
      this.registerSetting(this.minFarDistance = new SliderSetting("Min far distance", " blocks", 11.0, 8.0, 20.0, 0.5));
      this.registerSetting(this.fallbackRange = new SliderSetting("Fallback range", " blocks", 3.0, 2.0, 4.0, 0.1));
      this.registerSetting(this.chance = new SliderSetting("Chance", "%", 100.0, 0.0, 100.0, 5.0));
      this.registerSetting(this.delayTicks = new SliderSetting("Delay ticks", 4.0, 1.0, 15.0, 1.0));
      this.registerSetting(this.delayRange = new SliderSetting("Delay range", " blocks", 3.0, 1.0, 4.0, 0.5));
      this.registerSetting(this.closeFallback = new ButtonSetting("Close fallback", true));
      this.registerSetting(this.onlyWhileSprinting = new ButtonSetting("Only while sprinting", true));
      this.registerSetting(this.ignoreSetback = new ButtonSetting("Ignore setback (S08)", true));
      this.registerSetting(this.ignoreLiquid = new ButtonSetting("Ignore liquid", true));
      this.registerSetting(this.requireTarget = new ButtonSetting("Require target", false));
      this.registerSetting(this.ignoreTeammates = new ButtonSetting("Ignore teammates", true));
      this.registerSetting(this.delay = new ButtonSetting("Delay", false));
      this.registerSetting(this.delayUntilGround = new ButtonSetting("Delay until ground", false));
      this.guiUpdate();
   }

   @Override
   public void guiUpdate() {
      this.fallbackRange.setVisible(this.closeFallback.isToggled(), this);
      boolean flag = this.delay.isToggled();
      this.delayTicks.setVisible(flag, this);
      this.delayRange.setVisible(flag, this);
      this.delayUntilGround.setVisible(flag, this);
   }

   @Override
   public void guiButtonToggled(ButtonSetting buttonSetting) {
      if (buttonSetting == this.delay && !this.delay.isToggled()) {
         this.scheduleFlushDelayed();
      }

      if (buttonSetting == this.delay || buttonSetting == this.closeFallback) {
         this.guiUpdate();
      }
   }

   @Override
   public String getInfo() {
      return this.chance.getInput() < 100.0
         ? (int)this.reduceTicks.getInput() + "t " + (int)this.chance.getInput() + "%"
         : (int)this.reduceTicks.getInput() + "t";
   }

   public boolean forcesAttackSlowdown() {
      return this.forcingSlowdown;
   }

   public boolean isDelaying() {
      return this.isEnabled() && this.delaying;
   }

   @Override
   public void onDisable() {
      this.scheduleFlushDelayed();
      this.resetCombatState();
      RotationHelper.get().releaseRotations(this);
   }

   @SubscribeEvent
   public void onWorldUnload(Unload unload) {
      this.clearDelayed();
      this.resetCombatState();
      RotationHelper.get().releaseRotations(this);
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onReceivePacket(ReceivePacketEvent receivePacketEvent) {
      if (Utils.nullCheck() && !receivePacketEvent.isCanceled() && !this.replayingDelayed) {
         Packet packet = receivePacketEvent.getPacket();
         if (packet instanceof S01PacketJoinGame || packet instanceof S07PacketRespawn || packet instanceof S40PacketDisconnect) {
            this.clearDelayed();
            this.pendingReset = true;
         } else if (packet instanceof S08PacketPlayerPosLook) {
            if (this.delaying) {
               this.scheduleFlushDelayed();
            } else if (this.ignoreSetback.isToggled()) {
               this.pendingSetback = true;
            }
         } else if (!(packet instanceof S12PacketEntityVelocity s12PacketEntityVelocity)) {
            if (this.delaying && !HypixelVelocity.shouldBypassDelay(packet, mc.thePlayer.getEntityId())) {
               synchronized (this.delayedPackets) {
                  this.delayedPackets.add(packet);
               }

               receivePacketEvent.setCanceled(true);
            }
         } else if (s12PacketEntityVelocity.getEntityID() == mc.thePlayer.getEntityId() && HypixelVelocity.isKnockback(s12PacketEntityVelocity.getMotionX(), s12PacketEntityVelocity.getMotionY(), s12PacketEntityVelocity.getMotionZ())) {
            if (this.ignoreSetback.isToggled() && this.pendingSetback) {
               this.pendingSetback = false;
            } else if (!this.cachedTriggerSuppressed) {
               double input = this.chance.getInput();
               if (!(input <= 0.0) && (!(input < 100.0) || !(Math.random() * 100.0 >= input))) {
                  this.reduceTick = 0;
                  if (this.delay.isToggled() && !this.delaying && !this.otherInboundBufferActive() && this.cachedShouldDelay) {
                     synchronized (this.delayedPackets) {
                        this.delayedPackets.add(packet);
                     }

                     this.delaying = true;
                     this.delayTickCount = 0;
                     receivePacketEvent.setCanceled(true);
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onSendPacket(SendPacketEvent sendPacketEvent) {
      Packet packet = sendPacketEvent.getPacket();
      if (this.suppressDig && packet instanceof C07PacketPlayerDigging) {
         sendPacketEvent.setCanceled(true);
      } else if (mc.thePlayer != null) {
         if (packet instanceof C03PacketPlayer) {
            this.sentActionThisTick = false;
         } else if (packet instanceof C02PacketUseEntity c02PacketUseEntity) {
            if (c02PacketUseEntity.getAction() == Action.ATTACK) {
               this.lastAttackTick = mc.thePlayer.ticksExisted;
            } else {
               this.sentActionThisTick = true;
            }
         } else if (packet instanceof C07PacketPlayerDigging c07PacketPlayerDigging) {
            this.sentActionThisTick = true;
            if (c07PacketPlayerDigging.getStatus() == net.minecraft.network.play.client.C07PacketPlayerDigging.Action.RELEASE_USE_ITEM) {
               this.swordBlocked = false;
            }
         } else if (packet instanceof C08PacketPlayerBlockPlacement c08PacketPlayerBlockPlacement) {
            this.sentActionThisTick = true;
            if (c08PacketPlayerBlockPlacement.getPlacedBlockDirection() == 255 && c08PacketPlayerBlockPlacement.getStack() != null && c08PacketPlayerBlockPlacement.getStack().getItem() instanceof ItemSword) {
               this.swordBlocked = true;
            }
         } else if (packet instanceof C09PacketHeldItemChange c09PacketHeldItemChange) {
            if (c09PacketHeldItemChange.getSlotId() != this.serverSlot) {
               this.swordBlocked = false;
            }

            this.serverSlot = c09PacketHeldItemChange.getSlotId();
         }
      }
   }

   @SubscribeEvent
   public void onGameTick(GameTickEvent gameTickEvent) {
      if (this.pendingReset) {
         this.pendingReset = false;
         this.resetCombatState();
         RotationHelper.get().releaseRotations(this);
      }

      this.pendingTarget = null;
      if (Utils.nullCheck() && !mc.thePlayer.isDead) {
         this.cachedTriggerSuppressed = this.isTriggerSuppressed();
         this.cachedShouldDelay = this.delay.isToggled() && this.shouldDelay();
      } else {
         this.cachedTriggerSuppressed = true;
         this.cachedShouldDelay = false;
         this.armedCloseTarget = null;
         if (this.delaying) {
            if (mc.theWorld == null) {
               this.clearDelayed();
            } else {
               this.flushDelayed();
            }
         }

         this.reduceTick = -1;
      }
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onClientRotation(ClientRotationEvent clientRotationEvent) {
      if (this.pendingReset) {
         this.pendingReset = false;
         this.resetCombatState();
      } else {
         this.pendingTarget = null;
         if (Utils.nullCheck() && !this.delaying) {
            if (this.armedCloseTarget != null) {
               EntityPlayer armedCloseTarget2 = this.armedCloseTarget;
               this.armedCloseTarget = null;
               if (mc.currentScreen == null
                  && !this.isAttackBlocked()
                  && this.canSprintReduce()
                  && this.lastAttackTick != mc.thePlayer.ticksExisted
                  && this.isValidTarget(armedCloseTarget2)
                  && RotationUtils.distanceFromEyeToClosestOnAABB(armedCloseTarget2) <= this.fallbackRange.getInput()) {
                  float value = RotationUtils.serverRotations[0];
                  float value2 = RotationUtils.serverRotations[1];
                  float[] aim = this.computeAim(armedCloseTarget2);
                  float value3 = value + MathHelper.wrapAngleTo180_float(aim[0] - value);
                  float[] values = RotationUtils.fixRotation(value3, MathHelper.clamp_float(aim[1], -90.0F, 90.0F), value, value2);
                  clientRotationEvent.claimExactRotations(values[0], MathHelper.clamp_float(values[1], -90.0F, 90.0F), false, this);
                  RotationHelper.get().forceMovementFix = true;
                  if (Math.hypot(MathHelper.wrapAngleTo180_float(values[0] - value), values[1] - value2) <= 4.0) {
                     this.pendingTarget = armedCloseTarget2;
                     return;
                  }
               }
            }

            if (this.reduceTick >= 0) {
               if (this.reduceTick >= (int)this.reduceTicks.getInput()) {
                  this.reduceTick = -1;
               } else {
                  int index = this.reduceTick++;
                  if (mc.currentScreen == null && !this.isAttackBlocked() && this.canSprintReduce() && this.lastAttackTick != mc.thePlayer.ticksExisted) {
                     if (index < (int)this.farTargetTicks.getInput()) {
                        EntityPlayer input = this.findFarTarget(this.minFarDistance.getInput());
                        if (input != null) {
                           this.pendingTarget = input;
                           return;
                        }
                     }

                     if (this.closeFallback.isToggled()) {
                        EntityPlayer input2 = this.findCloseTarget(this.fallbackRange.getInput());
                        if (input2 != null) {
                           float value4 = RotationUtils.serverRotations[0];
                           float value5 = RotationUtils.serverRotations[1];
                           float[] aim2 = this.computeAim(input2);
                           float value6 = value4 + MathHelper.wrapAngleTo180_float(aim2[0] - value4);
                           float[] values2 = RotationUtils.fixRotation(value6, MathHelper.clamp_float(aim2[1], -90.0F, 90.0F), value4, value5);
                           clientRotationEvent.claimExactRotations(values2[0], MathHelper.clamp_float(values2[1], -90.0F, 90.0F), false, this);
                           RotationHelper.get().forceMovementFix = true;
                           if (Math.hypot(MathHelper.wrapAngleTo180_float(values2[0] - value4), values2[1] - value5) <= 2.5) {
                              this.pendingTarget = input2;
                           } else {
                              this.armedCloseTarget = input2;
                           }
                        }
                     }
                  }
               }
            }
         } else {
            this.armedCloseTarget = null;
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void onPrePlayerInteract(PrePlayerInteractEvent prePlayerInteractEvent) {
      EntityPlayer pendingTarget2 = this.pendingTarget;
      this.pendingTarget = null;
      if (pendingTarget2 != null && Utils.nullCheck() && !this.delaying && mc.currentScreen == null) {
         if (pendingTarget2.isEntityAlive() && !pendingTarget2.isDead && !this.isAttackBlocked() && this.canSprintReduce() && this.lastAttackTick != mc.thePlayer.ticksExisted) {
            this.performAttack(pendingTarget2);
         }
      }
   }

   @SubscribeEvent
   public void onPostMotion(PostMotionEvent postMotionEvent) {
      this.pendingSetback = false;
      if (this.delaying) {
         if (!Utils.nullCheck()
            || mc.thePlayer.isDead
            || this.otherInboundBufferActive()
            || ++this.delayTickCount > (int)this.delayTicks.getInput()
            || this.delayUntilGround.isToggled() && mc.thePlayer.onGround) {
            this.flushDelayed();
         }
      }
   }

   private void performAttack(EntityPlayer entityPlayer) {
      if (mc.playerController != null && mc.getNetHandler() != null) {
         boolean flag = InClientVia.ready() && !ViaLoadingBase.getInstance().getTargetVersion().olderThanOrEqualTo(ProtocolVersion.v1_8);
         this.suppressDig = true;
         this.forcingSlowdown = true;

         try {
            if (!flag) {
               mc.getNetHandler().addToSendQueue(new C0APacketAnimation());
               mc.playerController.attackEntity(mc.thePlayer, entityPlayer);
            } else {
               mc.playerController.attackEntity(mc.thePlayer, entityPlayer);
               mc.getNetHandler().addToSendQueue(new C0APacketAnimation());
            }
         } finally {
            this.forcingSlowdown = false;
            this.suppressDig = false;
         }

         this.lastAttackTick = mc.thePlayer.ticksExisted;
      }
   }

   private float[] computeAim(EntityPlayer entityPlayer) {
      Vec3 positionEyes = mc.thePlayer.getPositionEyes(1.0F);
      AxisAlignedBB entityBoundingBox = entityPlayer.getEntityBoundingBox();
      double amount;
      double amount2;
      double amount3;
      if (entityBoundingBox != null) {
         amount = MathHelper.clamp_double(positionEyes.xCoord, entityBoundingBox.minX, entityBoundingBox.maxX);
         amount2 = MathHelper.clamp_double(positionEyes.yCoord, entityBoundingBox.minY, entityBoundingBox.maxY);
         amount3 = MathHelper.clamp_double(positionEyes.zCoord, entityBoundingBox.minZ, entityBoundingBox.maxZ);
      } else {
         amount = entityPlayer.posX;
         amount2 = entityPlayer.posY + entityPlayer.getEyeHeight();
         amount3 = entityPlayer.posZ;
      }

      double amount4 = amount - positionEyes.xCoord;
      double amount5 = amount2 - positionEyes.yCoord;
      double amount6 = amount3 - positionEyes.zCoord;
      float value = (float)(Math.toDegrees(Math.atan2(amount6, amount4)) - 90.0);
      float value2 = (float)(-Math.toDegrees(Math.atan2(amount5, Math.hypot(amount4, amount6))));
      return new float[]{value, value2};
   }

   private boolean isTriggerSuppressed() {
      if (LongJump.stopVelocity) {
         return true;
      } else if (ModuleManager.fly != null && ModuleManager.fly.isEnabled()) {
         return true;
      } else if (ModuleManager.antiKnockback != null && ModuleManager.antiKnockback.isEnabled()) {
         return true;
      } else {
         return !this.ignoreLiquid.isToggled() || !mc.thePlayer.isInWater() && !mc.thePlayer.isInLava()
            ? this.requireTarget.isToggled() && !this.hasAnyCombatTarget()
            : true;
      }
   }

   private boolean hasAnyCombatTarget() {
      return this.findFarTarget(this.minFarDistance.getInput()) != null
         || this.closeFallback.isToggled() && this.findCloseTarget(this.fallbackRange.getInput()) != null;
   }

   private boolean shouldDelay() {
      if (this.delayUntilGround.isToggled() && mc.thePlayer.onGround) {
         return false;
      }

      EntityPlayer closeTarget = this.findCloseTarget(6.0);
      return closeTarget != null && RotationUtils.distanceFromEyeToClosestOnAABB(closeTarget) <= this.delayRange.getInput()
         ? false
         : !this.canSprintReduce() && this.findFarTarget(this.minFarDistance.getInput()) == null;
   }

   private boolean canSprintReduce() {
      return !this.onlyWhileSprinting.isToggled()
         ? true
         : mc.thePlayer.isSprinting() && ((IAccessorEntityPlayerSP)mc.thePlayer).getServerSprintState()
            || EnchantmentHelper.getKnockbackModifier(mc.thePlayer) > 0;
   }

   private boolean isAttackBlocked() {
      return this.swordBlocked
         || this.sentActionThisTick
         || AutoBlockin.active
         || ModuleManager.autoblock != null && (ModuleManager.autoblock.isActive() || ModuleManager.autoblock.isLagGuarding())
         || ModuleManager.bedAura != null && ModuleManager.bedAura.isActivelyMining()
         || this.isScaffoldEnabled()
         || ModuleManager.velocity != null && ModuleManager.velocity.reduceAttackedThisTick()
         || LongJump.stopVelocity;
   }

   private boolean isScaffoldEnabled() {
      Module module = ModuleManager.getModule(Scaffold.class);
      return Scaffold.active || module != null && module.isEnabled();
   }

   private boolean otherInboundBufferActive() {
      return ModuleManager.velocity != null && (ModuleManager.velocity.usesHypixelMode() || ModuleManager.velocity.usesHardResetMode())
         || ModuleManager.antiKnockback != null && ModuleManager.antiKnockback.isEnabled()
         || ModuleManager.knockbackDelay != null && ModuleManager.knockbackDelay.isDelayingPackets()
         || ModuleManager.velocityBuffer != null && ModuleManager.velocityBuffer.delaying
         || ModuleManager.blink != null && ModuleManager.blink.isEnabled() && ModuleManager.blink.delaysInboundPackets()
         || ModuleManager.freeze != null && ModuleManager.freeze.isFrozen();
   }

   private boolean isValidTarget(EntityPlayer entityPlayer) {
      return entityPlayer != null
         && entityPlayer != mc.thePlayer
         && entityPlayer.isEntityAlive()
         && !entityPlayer.isDead
         && entityPlayer.deathTime <= 0
         && !entityPlayer.isSpectator()
         && !AntiBot.isBot(entityPlayer)
         && !Utils.isFriended(entityPlayer)
         && (!this.ignoreTeammates.isToggled() || !Utils.isTeammate(entityPlayer));
   }

   private EntityPlayer findFarTarget(double amount) {
      if (mc.theWorld != null && mc.thePlayer != null) {
         EntityPlayer entityPlayer = null;
         double amount2 = -1.0;

         for (EntityPlayer entityPlayer2 : mc.theWorld.playerEntities) {
            if (this.isValidTarget(entityPlayer2)) {
               double distanceToEntity = mc.thePlayer.getDistanceToEntity(entityPlayer2);
               if (distanceToEntity >= amount && distanceToEntity > amount2) {
                  amount2 = distanceToEntity;
                  entityPlayer = entityPlayer2;
               }
            }
         }

         return entityPlayer;
      } else {
         return null;
      }
   }

   private EntityPlayer findCloseTarget(double amount) {
      if (mc.theWorld != null && mc.thePlayer != null) {
         EntityPlayer entityPlayer = null;
         double amount2 = Double.MAX_VALUE;

         for (EntityPlayer entityPlayer2 : mc.theWorld.playerEntities) {
            if (this.isValidTarget(entityPlayer2)) {
               double amount3 = RotationUtils.distanceFromEyeToClosestOnAABB(entityPlayer2);
               if (amount3 <= amount && amount3 < amount2) {
                  amount2 = amount3;
                  entityPlayer = entityPlayer2;
               }
            }
         }

         return entityPlayer;
      } else {
         return null;
      }
   }

   private void scheduleFlushDelayed() {
      if (this.delaying) {
         if (mc.isCallingFromMinecraftThread()) {
            this.flushDelayed();
         } else {
            mc.addScheduledTask(this::flushDelayed);
         }
      }
   }

   private void flushDelayed() {
      ArrayList<Packet> arrayList;
      synchronized (this.delayedPackets) {
         arrayList = new ArrayList<>(this.delayedPackets);
         this.delayedPackets.clear();
      }

      this.delaying = false;
      this.delayTickCount = 0;
      if (!arrayList.isEmpty() && mc.getNetHandler() != null) {
         this.replayingDelayed = true;

         try {
            for (Packet packet : arrayList) {
               PacketUtils.receivePacketNoEvent(packet);
            }
         } finally {
            this.replayingDelayed = false;
         }
      }
   }

   private void clearDelayed() {
      synchronized (this.delayedPackets) {
         this.delayedPackets.clear();
      }

      this.delaying = false;
      this.delayTickCount = 0;
   }

   private void resetCombatState() {
      this.reduceTick = -1;
      this.pendingTarget = null;
      this.armedCloseTarget = null;
      this.pendingSetback = false;
      this.pendingReset = false;
      this.cachedTriggerSuppressed = false;
      this.cachedShouldDelay = false;
      this.swordBlocked = false;
      this.sentActionThisTick = false;
      this.serverSlot = -1;
      this.lastAttackTick = -1;
      this.suppressDig = false;
      this.forcingSlowdown = false;
   }
}
