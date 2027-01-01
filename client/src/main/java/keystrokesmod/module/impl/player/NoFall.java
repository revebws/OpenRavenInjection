package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import java.util.ArrayList;
import java.util.List;
import keystrokesmod.event.JumpEvent;
import keystrokesmod.event.PlayerTeleportEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.BlockUtils;
import keystrokesmod.utility.PacketUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C03PacketPlayer.C04PacketPlayerPosition;
import net.minecraft.network.play.client.C03PacketPlayer.C05PacketPlayerLook;
import net.minecraft.network.play.client.C03PacketPlayer.C06PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;

public class NoFall extends Module {
   public SliderSetting mode;
   private SliderSetting minFallDistance;
   private ButtonSetting disableAdventure;
   private ButtonSetting ignoreVoid;
   private ButtonSetting newestGrim;
   private ButtonSetting prediction;
   private String[] modes = new String[]{
      "Spoof",
      "NoGround",
      "Packet A",
      "Packet B",
      "Flag",
      "Round",
      "Vulcan",
      "Packet",
      "Grim 1.9+",
      "Chunk Load",
      "Heypixel",
      "Matrix",
      "Watchdog Prediction",
      "Watchdog Blink",
      "Watchdog Packet"
   };
   private static final int FLAG = 4;
   private static final int ROUND = 5;
   private static final int VULCAN = 6;
   private static final int PACKET = 7;
   private static final int GRIM = 8;
   private static final int CHUNK_LOAD = 9;
   private static final int HEYPIXEL = 10;
   private static final int MATRIX = 11;
   private static final int WATCHDOG_PREDICTION = 12;
   private static final int WATCHDOG_BLINK = 13;
   private static final int WATCHDOG_PACKET = 14;
   private double initialY;
   private double dynamic;
   private boolean isFalling;
   private float fallTracker;
   private boolean timerChanged;
   private boolean flagResponse;
   private boolean grimFalling;
   private boolean grimJump;
   private boolean cancelMovement;
   private boolean loadFreeze;
   private boolean forceJump;
   private boolean matrixPending;
   private boolean blinking;
   private int groundTicks;
   private int offGroundTicks;
   private int velocityTicks = Integer.MAX_VALUE;
   private int blinkTicks;
   private final List<Packet<?>> held = new ArrayList<>();

   public NoFall() {
      super("NoFall", category.player);
      this.registerSetting(this.mode = new SliderSetting("Mode", 2, this.modes));
      this.registerSetting(this.minFallDistance = new SliderSetting("Minimum fall distance", 3.0, 0.0, 10.0, 0.1));
      this.registerSetting(this.disableAdventure = new ButtonSetting("Disable adventure", false));
      this.registerSetting(this.ignoreVoid = new ButtonSetting("Ignore void", true));
      this.registerSetting(this.newestGrim = new ButtonSetting("Newest Grim", false));
      this.registerSetting(this.prediction = new ButtonSetting("Prediction", false));
   }

   @Override
   public void guiUpdate() {
      int selected = (int)this.mode.getInput();
      boolean raven = selected < 4;
      this.minFallDistance.setVisible(raven, this);
      this.disableAdventure.setVisible(raven, this);
      this.ignoreVoid.setVisible(raven, this);
      this.newestGrim.setVisible(selected == 8, this);
      this.prediction.setVisible(selected == 14, this);
   }

   @Override
   public void onEnable() {
      this.resetRise();
   }

   @Override
   public void onDisable() {
      Utils.resetTimer();
      if (this.forceJump) {
         this.releaseJump();
      }

      this.releaseHeld();
      this.resetRise();
   }

   @SubscribeEvent
   public void onPreUpdate(PreUpdateEvent e) {
      int selected = (int)this.mode.getInput();
      if (selected >= 4) {
         this.risePreUpdate(selected);
      } else if (this.reset()) {
         Utils.resetTimer();
         this.initialY = mc.thePlayer.posY;
         this.isFalling = false;
      } else {
         if (mc.thePlayer.fallDistance >= this.minFallDistance.getInput()) {
            this.isFalling = true;
         }

         double predictedY = mc.thePlayer.posY + mc.thePlayer.motionY;
         double distanceFallen = this.initialY - predictedY;
         if (mc.thePlayer.motionY >= -1.0) {
            this.dynamic = 3.0;
         }

         if (mc.thePlayer.motionY < -1.0) {
            this.dynamic = 4.0;
         }

         if (mc.thePlayer.motionY < -2.0) {
            this.dynamic = 5.0;
         }

         if (this.isFalling && this.mode.getInput() == 2.0 && distanceFallen >= this.dynamic) {
            ((IAccessorMinecraft)mc).getTimer().timerSpeed = 0.7399789F + (float)Utils.randomizeDouble(-0.012, 0.012);
            mc.getNetHandler().addToSendQueue(new C03PacketPlayer(true));
            this.initialY = mc.thePlayer.posY;
         }

         if (this.isFalling && this.mode.getInput() == 3.0) {
            if (mc.thePlayer.ticksExisted % 2 == 0) {
               ((IAccessorMinecraft)mc).getTimer().timerSpeed = (float)Utils.randomizeDouble(0.5, 0.50201);
            } else {
               ((IAccessorMinecraft)mc).getTimer().timerSpeed = 1.0F;
            }

            if (distanceFallen >= 3.0) {
               mc.getNetHandler().addToSendQueue(new C03PacketPlayer(true));
               this.initialY = mc.thePlayer.posY;
            }
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onPreMotion(PreMotionEvent e) {
      int selected = (int)this.mode.getInput();
      if (selected >= 4) {
         this.risePreMotion(e, selected);
      } else {
         switch (selected) {
            case 0:
               e.setOnGround(true);
               break;
            case 1:
               e.setOnGround(false);
         }
      }
   }

   private void risePreUpdate(int selected) {
      if (this.timerChanged) {
         Utils.resetTimer();
         this.timerChanged = false;
      }

      this.groundTicks = mc.thePlayer.onGround ? this.groundTicks + 1 : 0;
      this.offGroundTicks = mc.thePlayer.onGround ? 0 : this.offGroundTicks + 1;
      if (this.velocityTicks < Integer.MAX_VALUE) {
         this.velocityTicks++;
      }

      if (selected != 13 && !this.held.isEmpty()) {
         this.releaseHeld();
      }

      if (selected == 11) {
         if (Math.round(mc.thePlayer.fallDistance) - mc.thePlayer.motionY > 3.0) {
            mc.thePlayer.motionY = 0.0;
            mc.thePlayer.fallDistance = 0.0F;
            mc.thePlayer.motionX *= 0.1;
            mc.thePlayer.motionZ *= 0.1;
            this.matrixPending = true;
         }
      } else if (selected == 12) {
         if (enabled(ModuleManager.fly)) {
            return;
         }

         if (mc.thePlayer.fallDistance > 3.0F && !this.overVoid200()) {
            this.setTimer(0.5F);
            Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
            MovingObjectPosition hit = mc.theWorld.rayTraceBlocks(eyes, new Vec3(eyes.xCoord, 0.0, eyes.zCoord), false, false, false);
            if (hit != null && hit.typeOfHit == MovingObjectType.BLOCK && hit.hitVec != null) {
               mc.getNetHandler().addToSendQueue(new C04PacketPlayerPosition(mc.thePlayer.posX, hit.hitVec.yCoord, mc.thePlayer.posZ, true));
               mc.thePlayer.fallDistance = 0.0F;
            }
         }
      }
   }

   private void risePreMotion(PreMotionEvent e, int selected) {
      double drop = mc.thePlayer.lastTickPosY - mc.thePlayer.posY;
      if (drop > 0.0) {
         this.fallTracker += (float)drop;
      }

      switch (selected) {
         case 4:
            if (this.fallTracker > 3.0F) {
               this.fallTracker = -999.0F;
               e.setPosY(e.getPosY() + Math.random());
            }
            break;
         case 5:
            double rounded = Math.round(e.getPosY() / 0.015625) * 0.015625;
            if (this.fallTracker > 3.0F && Math.abs(rounded - e.getPosY()) < 0.005) {
               mc.thePlayer.setPosition(mc.thePlayer.posX, rounded, mc.thePlayer.posZ);
               e.setOnGround(true);
               e.setPosY(rounded);
            }
            break;
         case 6:
            if (this.fallTracker > 3.0F) {
               e.setOnGround(true);
               mc.thePlayer.onGround = true;
               mc.thePlayer.motionY = -0.09800000190735147;
               this.fallTracker = 0.0F;
            }
            break;
         case 7:
            if (this.fallTracker > 3.1 + mc.thePlayer.motionY) {
               mc.getNetHandler().addToSendQueue(new C03PacketPlayer(true));
               this.fallTracker = 0.0F;
            }
            break;
         case 8:
            this.grim();
            break;
         case 9:
         case 10:
            this.chunkLoad(e, selected == 10);
         case 11:
         case 12:
         default:
            break;
         case 13:
            this.watchdogBlink(e);
            break;
         case 14:
            this.watchdogPacket(e);
      }

      if (e.isOnGround()) {
         this.fallTracker = 0.0F;
      }
   }

   private void grim() {
      if (!mc.thePlayer.isCollidedHorizontally) {
         if (mc.thePlayer.motionY > 0.1) {
            this.grimFalling = false;
         }

         if (this.fallTracker > 3.0F) {
            this.grimFalling = true;
         }

         if (this.grimFalling && mc.thePlayer.onGround) {
            if (this.newestGrim.isToggled()) {
               mc.getNetHandler().addToSendQueue(new C04PacketPlayerPosition(mc.thePlayer.posX, mc.thePlayer.posY + 0.01, mc.thePlayer.posZ, true));
            }

            mc.getNetHandler().addToSendQueue(new C03PacketPlayer(true));
            this.cancelMovement = true;
            this.fallTracker = 0.0F;
         }

         if (this.grimFalling) {
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(), false);
         }
      }
   }

   private void chunkLoad(PreMotionEvent e, boolean heypixel) {
      if (heypixel && this.forceJump) {
         KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(), true);
      }

      if (this.loadFreeze) {
         mc.thePlayer.motionY = 0.0;
         e.setOnGround(false);
         e.setPosY(e.getPosY() - 0.098F);
         mc.thePlayer.setPosition(mc.thePlayer.posX, e.getPosY(), mc.thePlayer.posZ);
      } else if (!(mc.thePlayer.motionY > 0.0) && !(this.fallTracker <= 3.0F)) {
         BlockPos below = new BlockPos(e.getPosX(), e.getPosY() + mc.thePlayer.motionY, e.getPosZ());
         if (mc.theWorld.getBlockState(below).getBlock().getMaterial().isSolid()) {
            this.fallTracker = 0.0F;
            this.loadFreeze = true;
            if (heypixel) {
               this.forceJump = true;
               KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(), true);
            }
         }
      }
   }

   private void watchdogBlink(PreMotionEvent e) {
      if (this.blockBelow(256.0) && !this.scaffolding()) {
         if (this.offGroundTicks == 1 && mc.thePlayer.motionY < 0.0 && !this.blockBelow(3.0)) {
            this.blinking = true;
         }

         if (this.blinking) {
            e.setOnGround(true);
            this.blinkTicks++;
         }

         if (this.blinking && mc.thePlayer.onGround) {
            this.releaseHeld();
            this.blinking = false;
            this.blinkTicks = 0;
         }

         if (this.blinkTicks <= 0 && this.fallTracker > 2.9 && !this.scaffolding()) {
            e.setPosY(e.getPosY() + 1.0E-13);
            mc.getNetHandler()
               .addToSendQueue(new C08PacketPlayerBlockPlacement(new BlockPos(0, 0, 0), 0, new ItemStack(Items.water_bucket, 1), 0.5F, 0.5F, 0.5F));
            this.setTimer(0.5F);
            mc.getNetHandler().addToSendQueue(new C03PacketPlayer(true));
            this.fallTracker = 0.0F;
         }
      }
   }

   private void watchdogPacket(PreMotionEvent e) {
      if (this.fallTracker > 3.1 + mc.thePlayer.motionY
         && !this.overVoid200()
         && !this.scaffolding()
         && (!this.prediction.isToggled() || !enabled(ModuleManager.fly))) {
         if (!this.disablerWatchdogFly()) {
            e.setPosY(e.getPosY() + 1.0E-13);
         }

         mc.getNetHandler().addToSendQueue(new C03PacketPlayer(true));
         this.setTimer(0.5F);
         this.fallTracker = 0.0F;
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onPrePlayerInput(PrePlayerInputEvent e) {
      int selected = (int)this.mode.getInput();
      if (selected == 8 && !mc.thePlayer.isCollidedHorizontally && this.grimJump && this.grimFalling) {
         e.setJump(true);
         this.grimJump = false;
      } else if (selected == 10 && this.forceJump) {
         e.setJump(true);
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onJump(JumpEvent e) {
      if ((int)this.mode.getInput() == 10 && e.entity == mc.thePlayer && this.forceJump && !this.loadFreeze && !e.isCanceled()) {
         this.releaseJump();
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onSendPacket(SendPacketEvent e) {
      Packet<?> packet = e.getPacket();
      int selected = (int)this.mode.getInput();
      if (this.cancelMovement && packet instanceof C03PacketPlayer) {
         this.cancelMovement = false;
         e.setCanceled(true);
      } else if (selected == 4 && this.flagResponse && packet instanceof C06PacketPlayerPosLook look) {
         this.flagResponse = false;
         e.setCanceled(true);
         PacketUtils.sendPacketNoEvent(
            new C06PacketPlayerPosLook(look.getPositionX(), look.getPositionY(), look.getPositionZ(), look.getYaw(), look.getPitch(), true)
         );
      } else if (selected == 11 && this.matrixPending && packet instanceof C03PacketPlayer movement) {
         this.matrixPending = false;
         this.setTimer(0.5F);
         e.setCanceled(true);
         PacketUtils.sendPacketNoEvent(withGround(movement, false));
         PacketUtils.sendPacketNoEvent(new C03PacketPlayer(true));
      } else {
         if (selected == 13 && this.blinking && !(packet instanceof C00PacketKeepAlive)) {
            this.held.add(packet);
            e.setCanceled(true);
         }
      }
   }

   @SubscribeEvent
   public void onReceivePacket(ReceivePacketEvent e) {
      if (mc.thePlayer != null && e.getPacket() instanceof S12PacketEntityVelocity velocity && velocity.getEntityID() == mc.thePlayer.getEntityId()) {
         if ((int)this.mode.getInput() == 8 && (velocity.getMotionY() > 0 || this.velocityTicks <= 14 || this.groundTicks <= 1)) {
            this.grimJump = true;
         }

         this.velocityTicks = 0;
      }
   }

   @SubscribeEvent
   public void onTeleport(PlayerTeleportEvent e) {
      int selected = (int)this.mode.getInput();
      if (selected == 4) {
         this.fallTracker = 0.0F;
         this.flagResponse = true;
      }

      this.loadFreeze = false;
   }

   private static C03PacketPlayer withGround(C03PacketPlayer packet, boolean onGround) {
      if (packet.isMoving() && packet.getRotating()) {
         return new C06PacketPlayerPosLook(packet.getPositionX(), packet.getPositionY(), packet.getPositionZ(), packet.getYaw(), packet.getPitch(), onGround);
      } else if (packet.isMoving()) {
         return new C04PacketPlayerPosition(packet.getPositionX(), packet.getPositionY(), packet.getPositionZ(), onGround);
      } else {
         return packet.getRotating() ? new C05PacketPlayerLook(packet.getYaw(), packet.getPitch(), onGround) : new C03PacketPlayer(onGround);
      }
   }

   private boolean overVoid200() {
      if (mc.thePlayer.onGround) {
         return false;
      }

      for (int i = 0; i <= 200; i++) {
         if (mc.theWorld.getBlockState(new BlockPos(mc.thePlayer.posX, mc.thePlayer.posY - i, mc.thePlayer.posZ)).getBlock() != Blocks.air) {
            return false;
         }
      }

      return true;
   }

   private boolean blockBelow(double depth) {
      AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox();
      return !mc.theWorld
         .getCollidingBoundingBoxes(mc.thePlayer, new AxisAlignedBB(box.minX, box.minY - depth, box.minZ, box.maxX, box.minY, box.maxZ))
         .isEmpty();
   }

   private boolean scaffolding() {
      return enabled(ModuleManager.getModule(Scaffold.class));
   }

   private boolean disablerWatchdogFly() {
      Module disabler = ModuleManager.getModule("Disabler");
      if (!enabled(disabler)) {
         return false;
      }

      for (Setting setting : disabler.getSettings()) {
         if (setting instanceof ButtonSetting button && "Watchdog Fly".equals(setting.getName())) {
            return button.isToggled();
         }
      }

      return false;
   }

   private static boolean enabled(Module module) {
      return module != null && module.isEnabled();
   }

   private void setTimer(float speed) {
      ((IAccessorMinecraft)mc).getTimer().timerSpeed = speed;
      this.timerChanged = true;
   }

   private void releaseJump() {
      this.forceJump = false;
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(), Utils.isBindDown(mc.gameSettings.keyBindJump));
   }

   private void releaseHeld() {
      this.blinking = false;
      this.blinkTicks = 0;
      if (!this.held.isEmpty()) {
         List<Packet<?>> packets = new ArrayList<>(this.held);
         this.held.clear();
         if (mc.getNetHandler() != null) {
            for (Packet<?> packet : packets) {
               PacketUtils.sendPacketNoEvent(packet);
            }
         }
      }
   }

   private void resetRise() {
      this.fallTracker = 0.0F;
      this.timerChanged = this.flagResponse = this.grimFalling = this.grimJump = this.cancelMovement = this.loadFreeze = this.matrixPending = this.blinking = false;
      this.groundTicks = this.offGroundTicks = this.blinkTicks = 0;
      this.velocityTicks = Integer.MAX_VALUE;
      this.held.clear();
   }

   @Override
   public String getInfo() {
      return this.modes[(int)this.mode.getInput()];
   }

   private boolean isVoid() {
      return Utils.overVoid(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ);
   }

   private boolean reset() {
      if (this.disableAdventure.isToggled() && mc.playerController.getCurrentGameType().isAdventure()) {
         return true;
      } else if (this.ignoreVoid.isToggled() && this.isVoid()) {
         return true;
      } else if (Utils.isBedwarsPracticeOrReplay()) {
         return true;
      } else if (Utils.spectatorCheck()) {
         return true;
      } else if (mc.thePlayer.onGround) {
         return true;
      } else if (BlockUtils.getBlock(new BlockPos(mc.thePlayer.posX, mc.thePlayer.posY - 1.0, mc.thePlayer.posZ)) != Blocks.air) {
         return true;
      } else if (mc.thePlayer.motionY > -0.0784) {
         return true;
      } else if (mc.thePlayer.capabilities.isCreativeMode) {
         return true;
      } else {
         return this.isVoid() && mc.thePlayer.posY <= 41.0 ? true : mc.thePlayer.capabilities.isFlying;
      }
   }
}
