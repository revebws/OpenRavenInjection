package keystrokesmod.module.impl.network;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import io.netty.buffer.Unpooled;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import keystrokesmod.event.PlayerTeleportEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.event.StrafeEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.PacketUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.block.BlockStairs;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.client.C0CPacketInput;
import net.minecraft.network.play.client.C0DPacketCloseWindow;
import net.minecraft.network.play.client.C0EPacketClickWindow;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import net.minecraft.network.play.client.C13PacketPlayerAbilities;
import net.minecraft.network.play.client.C17PacketCustomPayload;
import net.minecraft.network.play.client.C18PacketSpectate;
import net.minecraft.network.play.client.C03PacketPlayer.C04PacketPlayerPosition;
import net.minecraft.network.play.client.C03PacketPlayer.C06PacketPlayerPosLook;
import net.minecraft.network.play.client.C0BPacketEntityAction.Action;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S32PacketConfirmTransaction;
import net.minecraft.util.BlockPos;

public class Disabler extends Module {
   private static final String[] DIRECTIONS = new String[]{"Up", "Down", "Horizontal"};
   private final ButtonSetting mineLand;
   private final ButtonSetting verus;
   private final ButtonSetting verusSprint;
   private final ButtonSetting verus2;
   private final ButtonSetting verus2Movement;
   private final ButtonSetting verus2Sprint;
   private final ButtonSetting vehicle;
   private final ButtonSetting forceTeleport;
   private final SliderSetting teleportDirection;
   private final SliderSetting teleportDelay;
   private final ButtonSetting mathGround;
   private final ButtonSetting groundState;
   private final ButtonSetting convertMoving;
   private final ButtonSetting cancelSprint;
   private final ButtonSetting watchdogFly;
   private final ButtonSetting omniSprint;
   private final ButtonSetting universoCraft;
   private final ButtonSetting cancelTransactions;
   private final ButtonSetting abilities;
   private final ButtonSetting input;
   private final ButtonSetting spectate;
   private final ButtonSetting cancelKeepAlive;
   private final ButtonSetting noRules;
   private final ButtonSetting grimInventory;
   private final ButtonSetting grimSpectate;
   private final ButtonSetting deprecated;
   private final ButtonSetting experimental;
   private final ButtonSetting test;
   private final ButtonSetting hypixelSlime;
   private final ButtonSetting mmcReach;
   private final ButtonSetting mmcKeepSprint;
   private final ButtonSetting dynamicPvp;
   private final List<Setting> deprecatedOptions = new ArrayList<>();
   private boolean mineLandActive;
   private final ArrayDeque<Packet<?>> verusTransactions = new ArrayDeque<>();
   private final ArrayDeque<Packet<?>> verusKeepAlives = new ArrayDeque<>();
   private long verusTransactionTime;
   private boolean verusCancelTeleport;
   private float inputForward;
   private float inputStrafe;
   private boolean universoFlag;
   private boolean noRulesStarted;
   private boolean noRulesAwaiting;
   private boolean grimSprintKnown;
   private boolean grimSprinting;
   private boolean grimResending;
   private boolean grimSpectateFlagged;
   private final List<Packet<?>> grimHeld = new ArrayList<>();

   public Disabler() {
      super("Disabler", category.network);
      this.registerSetting(this.mineLand = new ButtonSetting("Mine Land Kick Checks", false));
      this.registerSetting(this.verus = new ButtonSetting("Verus Checks", false));
      this.registerSetting(this.verusSprint = new ButtonSetting("Verus sprint", false));
      this.registerSetting(this.verus2 = new ButtonSetting("Verus Checks 2", false));
      this.registerSetting(this.verus2Movement = new ButtonSetting("Verus 2 movement", false));
      this.registerSetting(this.verus2Sprint = new ButtonSetting("Verus 2 sprint", false));
      this.registerSetting(this.vehicle = new ButtonSetting("Vehicle Packets", false));
      this.registerSetting(this.forceTeleport = new ButtonSetting("Force Server Teleport", false));
      this.registerSetting(this.teleportDirection = new SliderSetting("Teleport direction", 0, DIRECTIONS));
      this.registerSetting(this.teleportDelay = new SliderSetting("Teleport delay", 20.0, 2.0, 100.0, 1.0));
      this.registerSetting(this.mathGround = new ButtonSetting("Math Ground", false));
      this.registerSetting(this.groundState = new ButtonSetting("Ground State", false));
      this.registerSetting(this.convertMoving = new ButtonSetting("Convert Moving Packets", false));
      this.registerSetting(this.cancelSprint = new ButtonSetting("Cancel Sprint Packet", false));
      this.registerSetting(this.watchdogFly = new ButtonSetting("Watchdog Fly", false));
      this.registerSetting(this.omniSprint = new ButtonSetting("OmniSprint", false));
      this.registerSetting(this.universoCraft = new ButtonSetting("UniversoCraft", false));
      this.registerSetting(this.cancelTransactions = new ButtonSetting("Cancel Transactions", false));
      this.registerSetting(this.abilities = new ButtonSetting("Abilities", false));
      this.registerSetting(this.input = new ButtonSetting("Input", false));
      this.registerSetting(this.spectate = new ButtonSetting("Spectate", false));
      this.registerSetting(this.cancelKeepAlive = new ButtonSetting("Cancel Keep Alive", false));
      this.registerSetting(this.noRules = new ButtonSetting("No Rules", false));
      this.registerSetting(this.grimInventory = new ButtonSetting("Grim Inventory Move", false));
      this.registerSetting(this.grimSpectate = new ButtonSetting("Grim Spectate", false));
      this.registerSetting(this.deprecated = new ButtonSetting("Deprecated", false));
      this.registerSetting(this.experimental = new ButtonSetting("Experimental (Used for testing)", false));
      this.registerSetting(this.test = new ButtonSetting("Test", false));
      this.registerSetting(this.hypixelSlime = new ButtonSetting("Hypixel Slime (Deprecated)", false));
      this.registerSetting(this.mmcReach = new ButtonSetting("MMC Partial Reach (Deprecated)", false));
      this.registerSetting(this.mmcKeepSprint = new ButtonSetting("MMC Keep Sprint (Deprecated)", false));
      this.registerSetting(this.dynamicPvp = new ButtonSetting("Dynamic PVP (Deprecated)", false));
      this.deprecatedOptions.add(this.experimental);
      this.deprecatedOptions.add(this.test);
      this.deprecatedOptions.add(this.hypixelSlime);
      this.deprecatedOptions.add(this.mmcReach);
      this.deprecatedOptions.add(this.mmcKeepSprint);
      this.deprecatedOptions.add(this.dynamicPvp);
   }

   @Override
   public void guiUpdate() {
      this.verusSprint.setVisible(this.verus.isToggled(), this);
      this.verus2Movement.setVisible(this.verus2.isToggled(), this);
      this.verus2Sprint.setVisible(this.verus2.isToggled(), this);
      this.teleportDirection.setVisible(this.forceTeleport.isToggled(), this);
      this.teleportDelay.setVisible(this.forceTeleport.isToggled(), this);
      this.mathGround.setVisible(this.forceTeleport.isToggled(), this);
      this.groundState.setVisible(this.forceTeleport.isToggled(), this);

      for (Setting setting : this.deprecatedOptions) {
         setting.setVisible(this.deprecated.isToggled(), this);
      }
   }

   @Override
   public void onEnable() {
      this.resetState();
      if (mc.thePlayer != null && (this.watchdogFly.isToggled() || this.experimental.isToggled())) {
         this.enableWatchdogFly();
      }
   }

   @Override
   public void onDisable() {
      this.releaseGrimSpectate();
      this.resetState();
   }

   @Override
   public void guiButtonToggled(ButtonSetting button) {
      this.guiUpdate();
      if (this.isEnabled() && mc.thePlayer != null && button.isToggled()) {
         if (button == this.watchdogFly || button == this.experimental) {
            this.enableWatchdogFly();
         }

         if (button == this.noRules) {
            this.noRulesStarted = false;
            this.noRulesAwaiting = false;
         }
      } else {
         if (button == this.grimSpectate && !button.isToggled()) {
            this.releaseGrimSpectate();
         }
      }
   }

   private void enableWatchdogFly() {
      mc.thePlayer.setPosition(mc.thePlayer.posX, mc.thePlayer.posY + 0.001, mc.thePlayer.posZ);
   }

   @SubscribeEvent
   public void onPreUpdate(PreUpdateEvent event) {
      int ticks = mc.thePlayer.ticksExisted;
      if (this.omniSprint.isToggled()
         && ticks >= 50
         && (Math.abs(this.inputForward) >= 0.8F || Math.abs(this.inputStrafe) >= 0.8F)
         && !mc.gameSettings.keyBindForward.isKeyDown()) {
         float yaw = (float)Math.toDegrees(Utils.getCustomDirection(mc.thePlayer.rotationYaw, this.inputForward, this.inputStrafe));
         RotationHelper.get().setRotations(yaw, mc.thePlayer.rotationPitch);
      }

      if ((this.watchdogFly.isToggled() || this.experimental.isToggled()) && ticks < 2) {
         Utils.sendMessage(
            "Watchdog Fly Disabler: once you're in the game kill yourself and land on the ground while spectating, then you'll be able to highjump and speed"
         );
      }
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onPrePlayerInput(PrePlayerInputEvent event) {
      this.inputForward = event.getForward();
      this.inputStrafe = event.getStrafe();
      if (this.mineLand.isToggled() && this.mineLandActive) {
         event.setForward(0.0F);
         event.setStrafe(0.0F);
         event.setJump(false);
      }
   }

   @SubscribeEvent
   public void onPreMotion(PreMotionEvent event) {
      int ticks = mc.thePlayer.ticksExisted;
      if (this.mineLand.isToggled()) {
         this.mineLand(event, ticks);
      }

      if (this.verus.isToggled() && this.verusSprint.isToggled() && Utils.isMoving() && ticks > 50 && ticks % 5 == 0) {
         PacketUtils.sendPacketNoEvent(new C0BPacketEntityAction(mc.thePlayer, ticks % 10 == 0 ? Action.START_SPRINTING : Action.STOP_SPRINTING));
      }

      if (this.verus2.isToggled()) {
         this.verus2(ticks);
      }

      if (this.vehicle.isToggled()) {
         mc.getNetHandler().addToSendQueue(new C0CPacketInput());
      }

      if (this.forceTeleport.isToggled() && ticks % (int)this.teleportDelay.getInput() == 0) {
         this.forceTeleport(event);
      }

      if (this.deprecated.isToggled() && (this.cancelSprint.isToggled() || this.mmcKeepSprint.isToggled() || this.dynamicPvp.isToggled())) {
         event.setSprinting(false);
      }

      if (this.watchdogFly.isToggled() || this.experimental.isToggled()) {
         this.watchdogFly(event);
      }

      if (this.noRules.isToggled()) {
         this.noRules();
      }
   }

   private void mineLand(PreMotionEvent event, int ticks) {
      if (ticks > 20 && ticks <= 40 && mc.thePlayer.onGround) {
         this.mineLandActive = true;
      } else if (ticks == 100) {
         this.mineLandActive = false;
      }

      if (this.mineLandActive) {
         double offset = 0.1 * (ticks % 2 == 0 ? 1 : -1);
         event.setOnGround(true);
         event.setPosX(mc.thePlayer.posX - offset);
         event.setPosZ(mc.thePlayer.posZ - offset);
         event.setPosY(roundToGround(mc.thePlayer.posY + 1.0));
      }
   }

   private void verus2(int ticks) {
      long now = System.currentTimeMillis();
      if (this.verus2Movement.isToggled()) {
         if (ticks % 100 == 0) {
            PacketUtils.sendPacketNoEvent(new C04PacketPlayerPosition(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ, mc.thePlayer.onGround));
            PacketUtils.sendPacketNoEvent(new C04PacketPlayerPosition(mc.thePlayer.posX, -0.015625, mc.thePlayer.posZ, false));
            PacketUtils.sendPacketNoEvent(new C04PacketPlayerPosition(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ, mc.thePlayer.onGround));
            this.verusCancelTeleport = true;
         }

         if (now - this.verusTransactionTime >= 500L && !this.verusTransactions.isEmpty()) {
            PacketUtils.sendPacketNoEvent(this.verusTransactions.poll());
            this.verusTransactionTime = now;
         }
      }

      if (now - this.verusTransactionTime >= 400L && !this.verusKeepAlives.isEmpty()) {
         PacketUtils.sendPacketNoEvent(this.verusKeepAlives.poll());
         this.verusTransactionTime = now;
      }

      if (this.verus2Sprint.isToggled() && Utils.isMoving()) {
         PacketUtils.sendPacketNoEvent(new C0BPacketEntityAction(mc.thePlayer, ticks % 2 == 0 ? Action.STOP_SPRINTING : Action.START_SPRINTING));
      }
   }

   private void forceTeleport(PreMotionEvent event) {
      double x = event.getPosX();
      double y = event.getPosY();
      double z = event.getPosZ();
      switch ((int)this.teleportDirection.getInput()) {
         case 0:
            y += randomBetween(1024.0, 2048.0);
            break;
         case 1:
            y -= randomBetween(1024.0, 2048.0);
            break;
         default:
            x += randomBetween(1024.0, 2048.0);
            z -= randomBetween(1024.0, 2048.0);
      }

      if (this.mathGround.isToggled()) {
         y = roundToGround(y);
      }

      mc.getNetHandler().addToSendQueue(new C04PacketPlayerPosition(x, y, z, this.groundState.isToggled()));
   }

   private void watchdogFly(PreMotionEvent event) {
      double y = mc.thePlayer.posY;
      if (Math.abs(y - Math.round(y)) > 0.03
         && mc.thePlayer.onGround
         && !(mc.theWorld.getBlockState(new BlockPos(mc.thePlayer.posX, y - 0.5, mc.thePlayer.posZ)).getBlock() instanceof BlockStairs)) {
         mc.thePlayer.jump();
      }

      if (event.isOnGround()
         || mc.thePlayer.onGround
         || enabled(ModuleManager.fly)
         || enabled(ModuleManager.longJump)
         || mc.thePlayer.motionY == -0.0784000015258789 && Math.abs(y - Math.floor(y)) < 1.0E-6) {
         event.setPosY(event.getPosY() + 0.001);
      }
   }

   private void noRules() {
      if (this.noRulesStarted) {
         mc.thePlayer.motionY += 0.025;
      }

      if (!this.noRulesStarted && mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, mc.thePlayer.getEntityBoundingBox().offset(0.0, 1.0, 0.0)).isEmpty()) {
         this.noRulesStarted = true;
         mc.thePlayer.jump();
         mc.getNetHandler()
            .addToSendQueue(
               new C06PacketPlayerPosLook(
                  mc.thePlayer.posX, mc.thePlayer.posY - 0.1, mc.thePlayer.posZ, mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch, false
               )
            );
         this.noRulesAwaiting = true;
      }
   }

   @SubscribeEvent
   public void onStrafe(StrafeEvent event) {
      int ticks = mc.thePlayer.ticksExisted;
      if (this.deprecated.isToggled() && (this.abilities.isToggled() || this.hypixelSlime.isToggled()) && ticks % 5 == 0) {
         PlayerCapabilities capabilities = new PlayerCapabilities();
         capabilities.isFlying = true;
         mc.getNetHandler().addToSendQueue(new C13PacketPlayerAbilities(capabilities));
      }

      if (this.input.isToggled()) {
         mc.getNetHandler().addToSendQueue(new C0CPacketInput(0.98F, 0.0F, true, true));
      }

      if (this.spectate.isToggled()) {
         PacketUtils.sendPacketNoEvent(new C18PacketSpectate(mc.thePlayer.getUniqueID()));
      }
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onSendPacket(SendPacketEvent event) {
      if (mc.thePlayer != null) {
         Packet<?> packet = event.getPacket();
         int ticks = mc.thePlayer.ticksExisted;
         if (!(
            packet instanceof C0BPacketEntityAction action
               && (action.getAction() == Action.START_SPRINTING || action.getAction() == Action.STOP_SPRINTING)
               && (this.verus.isToggled() && this.verusSprint.isToggled() || this.verus2.isToggled() && this.verus2Sprint.isToggled())
         )) {
            if (this.verus2.isToggled() && this.verus2Movement.isToggled()) {
               if (packet instanceof C0FPacketConfirmTransaction) {
                  this.verusTransactions.add(packet);
                  event.setCanceled(true);
                  if (this.verusTransactions.size() > 300) {
                     PacketUtils.sendPacketNoEvent(this.verusTransactions.poll());
                  }

                  return;
               }

               if (packet instanceof C00PacketKeepAlive keepAlive) {
                  this.verusKeepAlives.add(new C00PacketKeepAlive(keepAlive.getKey() - 30));
                  event.setCanceled(true);
                  return;
               }
            }

            if (this.convertMoving.isToggled() && packet instanceof C06PacketPlayerPosLook look) {
               event.setCanceled(true);
               PacketUtils.sendPacketNoEvent(new C04PacketPlayerPosition(look.getPositionX(), look.getPositionY(), look.getPositionZ(), look.isOnGround()));
            } else if (!this.universoCraft.isToggled() || !this.universo(event, packet, ticks)) {
               if ((this.cancelTransactions.isToggled() || this.mmcReach.isToggled()) && packet instanceof C0FPacketConfirmTransaction) {
                  event.setCanceled(true);
               } else if (this.cancelKeepAlive.isToggled() && packet instanceof C00PacketKeepAlive) {
                  event.setCanceled(true);
               } else if (!this.deprecated.isToggled() || !this.dynamicPvp.isToggled() || !this.dynamicPvp(event, packet, ticks)) {
                  if (!this.grimInventory.isToggled() || !this.grimInventory(event, packet)) {
                     if (this.test.isToggled() && packet instanceof C17PacketCustomPayload payload) {
                        event.setCanceled(true);
                        PacketUtils.sendPacketNoEvent(
                           new C17PacketCustomPayload(payload.getChannelName(), new PacketBuffer(Unpooled.wrappedBuffer("eyser".getBytes())))
                        );
                     }
                  }
               }
            }
         } else {
            event.setCanceled(true);
         }
      }
   }

   private boolean universo(SendPacketEvent event, Packet<?> packet, int ticks) {
      if (packet instanceof C06PacketPlayerPosLook) {
         this.universoFlag = true;
      } else if (packet instanceof C02PacketUseEntity) {
         this.universoFlag = false;
      } else if (packet instanceof C03PacketPlayer && ticks <= 10) {
         this.universoFlag = true;
      } else if (packet instanceof C0FPacketConfirmTransaction transaction && this.universoFlag && ticks < 350) {
         event.setCanceled(true);
         PacketUtils.sendPacketNoEvent(new C0FPacketConfirmTransaction(transaction.getWindowId(), (short)(ticks % 2 == 0 ? -32768 : 32767), true));
         return true;
      }

      return false;
   }

   private boolean dynamicPvp(SendPacketEvent event, Packet<?> packet, int ticks) {
      if (packet instanceof C03PacketPlayer movement) {
         event.setCanceled(true);
         if (ticks % 3 == 0) {
            return true;
         }

         double x = mc.thePlayer.posX;
         double y = mc.thePlayer.posY;
         double z = mc.thePlayer.posZ;
         if (movement.isMoving()) {
            x = movement.getPositionX();
            y = movement.getPositionY();
            z = movement.getPositionZ();
         }

         if (ticks % 20 == 0) {
            PacketUtils.sendPacketNoEvent(new C04PacketPlayerPosition(x, y, z, movement.isOnGround()));
         }

         PacketUtils.sendPacketNoEvent(new C06PacketPlayerPosLook(x, y, z, mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch, movement.isOnGround()));
         return true;
      } else {
         if (!(packet instanceof C0FPacketConfirmTransaction) && !(packet instanceof C00PacketKeepAlive)) {
            return false;
         }

         event.setCanceled(true);
         return true;
      }
   }

   private boolean grimInventory(SendPacketEvent event, Packet<?> packet) {
      if (packet instanceof C0BPacketEntityAction action) {
         if (action.getAction() == Action.START_SPRINTING) {
            if (this.grimSprintKnown && this.grimSprinting) {
               event.setCanceled(true);
               return true;
            }

            this.grimSprinting = true;
            this.grimSprintKnown = true;
         } else if (action.getAction() == Action.STOP_SPRINTING) {
            if (this.grimSprintKnown && !this.grimSprinting) {
               event.setCanceled(true);
               return true;
            }

            this.grimSprinting = false;
            this.grimSprintKnown = true;
         }

         return false;
      } else if (!this.grimResending
         && (packet instanceof C0EPacketClickWindow || packet instanceof C0DPacketCloseWindow)
         && this.grimSprintKnown
         && this.grimSprinting) {
         event.setCanceled(true);
         PacketUtils.sendPacketNoEvent(new C0BPacketEntityAction(mc.thePlayer, Action.STOP_SPRINTING));
         this.grimSprinting = false;
         this.grimResending = true;

         try {
            mc.getNetHandler().addToSendQueue(packet);
         } finally {
            this.grimResending = false;
         }

         if (mc.thePlayer.isSprinting()) {
            PacketUtils.sendPacketNoEvent(new C0BPacketEntityAction(mc.thePlayer, Action.START_SPRINTING));
            this.grimSprinting = true;
         }

         return true;
      } else {
         return false;
      }
   }

   @SubscribeEvent
   public void onReceivePacket(ReceivePacketEvent event) {
      if (this.grimSpectate.isToggled() && mc.thePlayer != null) {
         Packet<?> packet = event.getPacket();
         if (mc.thePlayer.ticksExisted < 20) {
            this.grimHeld.clear();
         } else {
            if (packet instanceof S08PacketPlayerPosLook) {
               if (mc.thePlayer.capabilities.isFlying && !this.grimSpectateFlagged) {
                  this.grimSpectateFlagged = true;
               } else if (this.grimSpectateFlagged) {
                  this.grimHeld.add(packet);
                  event.setCanceled(true);
                  Utils.sendMessage("Grim Spectate: flagged, re-enable to release.");
               }
            }

            if (this.grimSpectateFlagged && packet instanceof S32PacketConfirmTransaction) {
               this.grimHeld.add(packet);
               event.setCanceled(true);
               PacketUtils.sendPacketNoEvent(new C0FPacketConfirmTransaction(0, (short)0, true));
            }
         }
      }
   }

   @SubscribeEvent
   public void onTeleport(PlayerTeleportEvent event) {
      this.mineLandActive = false;
      if (this.verus2.isToggled() && this.verus2Movement.isToggled()) {
         if (this.verusCancelTeleport) {
            event.setCanceled(true);
         }

         this.verusCancelTeleport = false;
      }

      if (this.noRules.isToggled() && this.noRulesAwaiting) {
         event.setCanceled(true);
         this.noRulesAwaiting = false;
         Utils.sendMessage("Turn off disabler module once this message shows up");
      }
   }

   @SubscribeEvent
   public void onEntityJoinWorld(EntityJoinWorldEvent event) {
      if (event.entity == mc.thePlayer) {
         this.verusTransactions.clear();
         this.verusKeepAlives.clear();
         this.verusCancelTeleport = false;
         if (this.watchdogFly.isToggled() || this.experimental.isToggled()) {
            Utils.sendMessage("once you're in the game kill yourself and land on the ground while spectating, then you'll be able to highjump and speed");
         }
      }
   }

   private void releaseGrimSpectate() {
      if (mc.thePlayer != null) {
         for (Packet<?> packet : new ArrayList<>(this.grimHeld)) {
            PacketUtils.receivePacketNoEvent(packet);
         }
      }

      this.grimHeld.clear();
      this.grimSpectateFlagged = false;
   }

   private void resetState() {
      this.mineLandActive = false;
      this.verusTransactions.clear();
      this.verusKeepAlives.clear();
      this.verusTransactionTime = 0L;
      this.verusCancelTeleport = false;
      this.universoFlag = false;
      this.noRulesStarted = this.noRulesAwaiting = false;
      this.grimSprintKnown = this.grimSprinting = this.grimResending = false;
   }

   private static double roundToGround(double y) {
      return Math.round(y / 0.015625) * 0.015625;
   }

   private static double randomBetween(double min, double max) {
      return min + Math.random() * (max - min);
   }

   private static boolean enabled(Module module) {
      return module != null && module.isEnabled();
   }
}
