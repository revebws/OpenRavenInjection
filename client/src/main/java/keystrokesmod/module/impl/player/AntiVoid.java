package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import io.github.raveninjection.client.platform.NativeHooks;
import io.github.raveninjection.client.platform.NativeSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import keystrokesmod.Raven;
import keystrokesmod.event.PostMotionEvent;
import keystrokesmod.event.PostPlayerInputEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.lag.api.EnumLagDirection;
import keystrokesmod.lag.api.LagRequest;
import keystrokesmod.lag.timeout.AbstractTimeout;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.BlockUtils;
import keystrokesmod.utility.PacketUtils;
import keystrokesmod.utility.SimulatedPlayer;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C03PacketPlayer.C04PacketPlayerPosition;
import net.minecraft.network.play.client.C03PacketPlayer.C05PacketPlayerLook;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.Vec3;

public class AntiVoid extends Module {
   private static final String[] MODES = new String[]{"Packet", "Position", "Rewound Jump", "Collision", "Watchdog", "Blink", "Bridge Egg"};
   private static final int PACKET = 0;
   private static final int POSITION = 1;
   private static final int REWOUND_JUMP = 2;
   private static final int COLLISION = 3;
   private static final int WATCHDOG = 4;
   private static final int BLINK = 5;
   private static final int BRIDGE_EGG = 6;
   private static final String[] BLINK_DIRECTIONS = new String[]{"Outgoing", "Both"};
   private static final int BLINK_COOLDOWN_MS = 2000;
   private static final int PREDICTION_TICKS = 200;
   private final SliderSetting mode;
   private final SliderSetting distance;
   private final ButtonSetting jumpToLastGround;
   private final SliderSetting motion;
   private final SliderSetting blinkDirection;
   private final SliderSetting minBlinkPackets;
   private final SliderSetting maxBlinkPackets;
   private final SliderSetting maxFallDistance;
   private final ButtonSetting onlyVoid;
   private final SliderSetting voidDepth;
   private final SliderSetting releaseDist;
   private final SliderSetting fallThresh;
   private final SliderSetting lookPitch;
   private final ButtonSetting auto;
   private final List<Packet<?>> held = new ArrayList<>();
   private boolean holding;
   private boolean setback;
   private boolean jumped;
   private volatile boolean receivedPosLook;
   private boolean blinking;
   private boolean wasOnGround;
   private int blinkedPackets;
   private int blinkLimit;
   private long blinkEnded;
   private AntiVoid.Hold inbound;
   private int voidTicks;
   private float fallDistance;
   private double lastGroundY;
   private Vec3 safePosition;
   private boolean bridgeActive;
   private boolean bridgeThrown;
   private int bridgeOriginalSlot = -1;
   private int bridgeEggSlot = -1;
   private int bridgeThrowDelay;
   private double bridgeSavedMotionX;
   private double bridgeSavedMotionY;
   private double bridgeSavedMotionZ;

   public AntiVoid() {
      super("AntiVoid", category.player);
      this.registerSetting(this.mode = new SliderSetting("Mode", 0, MODES));
      this.registerSetting(this.distance = new SliderSetting("Distance", 5.0, 0.0, 10.0, 0.1));
      this.registerSetting(this.jumpToLastGround = new ButtonSetting("Jump to last ground", false));
      this.registerSetting(this.motion = new SliderSetting("Motion", 1.0, 0.1, 5.0, 0.1));
      this.registerSetting(this.blinkDirection = new SliderSetting("Blink direction", 0, BLINK_DIRECTIONS));
      this.registerSetting(this.minBlinkPackets = new SliderSetting("Min blink packets", 16.0, 1.0, 20.0, 1.0));
      this.registerSetting(this.maxBlinkPackets = new SliderSetting("Max blink packets", 16.0, 1.0, 20.0, 1.0));
      this.registerSetting(this.maxFallDistance = new SliderSetting("Max fall distance", 15.0, 3.0, 30.0, 1.0));
      this.registerSetting(this.onlyVoid = new ButtonSetting("Only void", false));
      this.registerSetting(this.voidDepth = new SliderSetting("Void depth", " blocks", 8.0, 3.0, 30.0, 1.0));
      this.registerSetting(this.releaseDist = new SliderSetting("Release dist", " blocks", 5.0, 1.0, 16.0, 1.0));
      this.registerSetting(this.fallThresh = new SliderSetting("Fall thresh", " blocks", 1.0, 0.0, 10.0, 0.5));
      this.registerSetting(this.lookPitch = new SliderSetting("Look pitch", " deg", 90.0, 60.0, 90.0, 1.0));
      this.registerSetting(this.auto = new ButtonSetting("Auto", true));
   }

   @Override
   public void guiUpdate() {
      boolean rewound = (int)this.mode.getInput() == 2;
      this.jumpToLastGround.setVisible(rewound, this);
      this.motion.setVisible(rewound && !this.jumpToLastGround.isToggled(), this);
      boolean input = (int)this.mode.getInput() == 5;
      boolean input2 = (int)this.mode.getInput() == 6;
      this.distance.setVisible(!input && !input2, this);
      this.blinkDirection.setVisible(input, this);
      this.minBlinkPackets.setVisible(input, this);
      this.maxBlinkPackets.setVisible(input, this);
      this.maxFallDistance.setVisible(input, this);
      this.onlyVoid.setVisible(input, this);
      this.voidDepth.setVisible(input2, this);
      this.releaseDist.setVisible(input2, this);
      this.fallThresh.setVisible(input2, this);
      this.lookPitch.setVisible(input2, this);
      this.auto.setVisible(input2, this);
   }

   @Override
   public void onEnable() {
      this.reset();
      if (mc.thePlayer != null) {
         this.lastGroundY = mc.thePlayer.posY;
      }
   }

   @Override
   public void onDisable() {
      this.bridgeDeactivate();
      this.stopBlink();
      this.release();
      this.reset();
   }

   @SubscribeEvent
   public void onPreUpdate(PreUpdateEvent preUpdateEvent) {
      int input = (int)this.mode.getInput();
      if (input == 6) {
         if (this.blinking) {
            this.stopBlink();
         }

         if (this.holding) {
            this.release();
         }

         this.bridgeUpdate();
      } else {
         if (this.bridgeActive) {
            this.bridgeDeactivate();
         }

         if (input != 5) {
            if (this.blinking) {
               this.stopBlink();
            }
         } else {
            if (!this.blinking && this.holding) {
               this.release();
            }

            if (mc.thePlayer.ticksExisted > 50 && mc.playerController.gameIsSurvivalOrAdventure()) {
               boolean module = enabled(ModuleManager.getModule(Scaffold.class));
               if (this.wasOnGround && (System.currentTimeMillis() - this.blinkEnded >= 2000L || this.receivedPosLook) && !module) {
                  boolean flag = this.willFallIntoVoid();
                  this.blinkedPackets = 0;
                  if (flag) {
                     this.receivedPosLook = false;
                     this.blinkLimit = Math.max(this.randomPackets(), 1);
                     this.startBlink();
                  } else if (this.blinking) {
                     this.stopBlink();
                  }
               }

               if (this.blinking && this.blinkedPackets > this.blinkLimit) {
                  this.stopBlink();
                  this.blinkEnded = System.currentTimeMillis();
                  this.blinkedPackets = 0;
               }

               if (module) {
                  this.blinkedPackets = 0;
                  if (this.blinking) {
                     this.stopBlink();
                  }
               }
            }

            this.wasOnGround = mc.thePlayer.onGround;
         }
      }
   }

   @SubscribeEvent
   public void onPrePlayerInput(PrePlayerInputEvent prePlayerInputEvent) {
      if (this.bridgeActive) {
         prePlayerInputEvent.setForward(0.0F);
         prePlayerInputEvent.setStrafe(0.0F);
         prePlayerInputEvent.setJump(false);
         prePlayerInputEvent.setSneak(false);
         this.bridgeFreeze();
      } else {
         if (this.blinking && (int)this.mode.getInput() == 5) {
            prePlayerInputEvent.setForward(1.0F);
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onPostPlayerInput(PostPlayerInputEvent postPlayerInputEvent) {
      if (this.bridgeActive) {
         this.bridgeFreeze();
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onPostMotion(PostMotionEvent postMotionEvent) {
      if (this.bridgeActive) {
         this.bridgeFreeze();
      }
   }

   private int randomPackets() {
      int input = (int)Math.min(this.minBlinkPackets.getInput(), this.maxBlinkPackets.getInput());
      int input2 = (int)Math.max(this.minBlinkPackets.getInput(), this.maxBlinkPackets.getInput());
      return ThreadLocalRandom.current().nextInt(input, input2 + 1);
   }

   private boolean willFallIntoVoid() {
      SimulatedPlayer simulatedPlayer = SimulatedPlayer.fromClientPlayer(mc.thePlayer.movementInput);
      double posY2 = mc.thePlayer.posY;

      for (int i = 0; i <= 200; i++) {
         simulatedPlayer.tick();
         if (simulatedPlayer.onGround) {
            return false;
         }

         double pos = simulatedPlayer.getPos().yCoord;
         if (!this.onlyVoid.isToggled() && Math.abs(posY2 - pos) > this.maxFallDistance.getInput() || pos < 0.0) {
            break;
         }
      }

      return true;
   }

   private void startBlink() {
      this.blinking = true;
      this.holding = true;
      boolean input = (int)this.blinkDirection.getInput() == 1;
      if (input && this.inbound == null) {
         this.inbound = new AntiVoid.Hold();
         Raven.lagHandler.requestLag(new LagRequest(EnumLagDirection.ONLY_INBOUND, this.inbound));
      } else if (!input) {
         this.releaseInbound();
      }
   }

   private void stopBlink() {
      this.blinking = false;
      this.releaseInbound();
      this.release();
   }

   private void releaseInbound() {
      AntiVoid.Hold inbound2 = this.inbound;
      this.inbound = null;
      if (inbound2 != null) {
         inbound2.forceTimeOut();
      }
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onPreMotion(PreMotionEvent event) {
      double drop = mc.thePlayer.lastTickPosY - mc.thePlayer.posY;
      if (drop > 0.0) {
         this.fallDistance += (float)drop;
      }

      if (mc.thePlayer.onGround) {
         this.lastGroundY = mc.thePlayer.posY;
      }

      int selected = (int)this.mode.getInput();
      if (selected != 4 && selected != 5 && this.holding) {
         this.release();
      }

      switch (selected) {
         case 0:
            if (mc.thePlayer.fallDistance > this.distance.getInput() && this.overVoid()) {
               PacketUtils.sendPacketNoEvent(new C03PacketPlayer());
            }
            break;
         case 1:
            if (mc.thePlayer.fallDistance > this.distance.getInput() && this.overVoid()) {
               event.setPosY(event.getPosY() + mc.thePlayer.fallDistance);
            }
            break;
         case 2:
            this.rewoundJump();
            break;
         case 3:
            this.collision(event);
            break;
         case 4:
            this.watchdog();
      }

      if (event.isOnGround()) {
         this.fallDistance = 0.0F;
      }
   }

   private void rewoundJump() {
      double fallen = this.lastGroundY - mc.thePlayer.posY;
      if (mc.thePlayer.onGround || fallen <= this.distance.getInput() || !this.overVoid()) {
         this.jumped = false;
      } else if (!this.jumped) {
         PacketUtils.sendPacketNoEvent(new C03PacketPlayer(true));
         mc.thePlayer.motionY = this.jumpToLastGround.isToggled() ? motionForHeight(fallen + 0.25) : this.motion.getInput();
         this.jumped = true;
      }
   }

   private void collision(PreMotionEvent event) {
      double floor = Math.floor(mc.thePlayer.posY);
      if (this.fallDistance > (int)this.distance.getInput() && this.overVoid() && mc.thePlayer.posY + mc.thePlayer.motionY < floor) {
         mc.thePlayer.motionY = floor - mc.thePlayer.posY;
         if (mc.thePlayer.motionY == 0.0) {
            mc.thePlayer.onGround = true;
            event.setOnGround(true);
         }
      }
   }

   private void watchdog() {
      if (mc.thePlayer.ticksExisted > 75 && !enabled(ModuleManager.fly)) {
         boolean overVoid = !mc.thePlayer.onGround && this.overVoid();
         if (overVoid) {
            this.voidTicks++;
         } else if (mc.thePlayer.onGround) {
            this.voidTicks = 0;
         }

         Module scaffold = ModuleManager.getModule(Scaffold.class);
         boolean blocked = enabled(ModuleManager.longJump) || enabled(scaffold);
         if (!overVoid || this.safePosition == null || !(this.voidTicks < 30.0 + this.distance.getInput() * 30.0) || blocked) {
            this.setback = false;
            this.release();
            this.safePosition = new Vec3(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ);
         } else if (!this.setback) {
            this.holding = true;
            if (this.fallDistance > this.distance.getInput()) {
               PacketUtils.sendPacketNoEvent(
                  new C04PacketPlayerPosition(this.safePosition.xCoord, this.safePosition.yCoord + 0.09800000190735147, this.safePosition.zCoord, false)
               );
               this.held.removeIf(packet -> packet instanceof C03PacketPlayer);
               this.fallDistance = 0.0F;
               this.setback = true;
            }
         } else {
            this.release();
         }
      }
   }

   @SubscribeEvent
   public void onReceivePacket(ReceivePacketEvent receivePacketEvent) {
      if (receivePacketEvent.getPacket() instanceof S08PacketPlayerPosLook) {
         this.receivedPosLook = true;
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onSendPacket(SendPacketEvent event) {
      if (this.bridgeActive) {
         if (event.getPacket() instanceof C03PacketPlayer && !(event.getPacket() instanceof C05PacketPlayerLook)) {
            event.setCanceled(true);
         }
      } else {
         if (this.blinking && event.getPacket() instanceof C03PacketPlayer) {
            this.blinkedPackets++;
         }

         if (this.holding && !(event.getPacket() instanceof C00PacketKeepAlive)) {
            this.held.add(event.getPacket());
            event.setCanceled(true);
         }
      }
   }

   @SubscribeEvent
   public void onEntityJoinWorld(EntityJoinWorldEvent event) {
      if (event.entity == mc.thePlayer) {
         this.held.clear();
         this.releaseInbound();
         this.reset();
      }
   }

   private void release() {
      this.holding = false;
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

   private boolean overVoid() {
      AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox();
      if (box.minY <= 0.0) {
         return true;
      }

      AxisAlignedBB column = new AxisAlignedBB(box.minX + 0.001, 0.0, box.minZ + 0.001, box.maxX - 0.001, box.minY - 0.001, box.maxZ - 0.001);
      return mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, column).isEmpty();
   }

   private static double motionForHeight(double height) {
      double low = 0.0;
      double high = 10.0;

      for (int i = 0; i < 40; i++) {
         double middle = (low + high) / 2.0;
         if (apex(middle) >= height) {
            high = middle;
         } else {
            low = middle;
         }
      }

      return high;
   }

   private static double apex(double motionY) {
      double height = 0.0;

      while (motionY > 0.0) {
         height += motionY;
         motionY = (motionY - 0.08) * 0.98;
      }

      return height;
   }

   private static boolean enabled(Module module) {
      return module != null && module.isEnabled();
   }

   private void bridgeUpdate() {
      if (mc.thePlayer != null) {
         if (this.bridgeActive) {
            if (this.bridgeShouldRelease()) {
               this.bridgeDeactivate();
            } else {
               RotationHelper.get().setRotations(mc.thePlayer.rotationYaw, (float)this.lookPitch.getInput());
               if (this.bridgeEggSlot != -1) {
                  mc.thePlayer.inventory.currentItem = this.bridgeEggSlot;
               }

               this.bridgeDoThrow();
               this.bridgeFreeze();
            }
         } else {
            if (this.bridgeShouldEngage()) {
               this.bridgeActivate();
            }
         }
      }
   }

   private boolean bridgeShouldEngage() {
      if (!this.auto.isToggled()) {
         return false;
      } else if (this.bridgeFindEgg() == -1) {
         return false;
      } else if (mc.thePlayer.onGround) {
         return false;
      } else if (mc.thePlayer.fallDistance < (float)this.fallThresh.getInput()) {
         return false;
      } else {
         return mc.thePlayer.motionY >= 0.0
            ? false
            : !this.bridgeHasSolidBelow(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ, (int)this.voidDepth.getInput());
      }
   }

   private boolean bridgeShouldRelease() {
      return mc.thePlayer.onGround ? true : this.bridgeHasSolidBelow(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ, (int)this.releaseDist.getInput());
   }

   private void bridgeActivate() {
      this.bridgeOriginalSlot = mc.thePlayer.inventory.currentItem;
      this.bridgeEggSlot = this.bridgeFindEgg();
      this.bridgeSavedMotionX = mc.thePlayer.motionX;
      this.bridgeSavedMotionY = mc.thePlayer.motionY;
      this.bridgeSavedMotionZ = mc.thePlayer.motionZ;
      this.bridgeActive = true;
      this.bridgeThrown = false;
      this.bridgeThrowDelay = 1;
      if (this.bridgeEggSlot != -1) {
         mc.thePlayer.inventory.currentItem = this.bridgeEggSlot;
      }
   }

   private void bridgeDeactivate() {
      if (this.bridgeActive) {
         this.bridgeActive = false;
         this.bridgeThrown = false;
         if (mc.thePlayer != null) {
            mc.thePlayer.motionX = this.bridgeSavedMotionX;
            mc.thePlayer.motionY = this.bridgeSavedMotionY;
            mc.thePlayer.motionZ = this.bridgeSavedMotionZ;
            if (this.bridgeOriginalSlot != -1) {
               mc.thePlayer.inventory.currentItem = this.bridgeOriginalSlot;
            }
         }

         this.bridgeOriginalSlot = -1;
         this.bridgeEggSlot = -1;
      }
   }

   private void bridgeDoThrow() {
      if (this.bridgeEggSlot != -1 && !this.bridgeThrown) {
         if (this.bridgeThrowDelay > 0) {
            this.bridgeThrowDelay--;
         } else {
            mc.thePlayer.inventory.currentItem = this.bridgeEggSlot;
            mc.thePlayer.swingItem();
            ((IAccessorMinecraft)mc).callRightClickMouse();
            this.bridgeThrown = true;
         }
      }
   }

   private void bridgeFreeze() {
      if (mc.thePlayer != null) {
         mc.thePlayer.motionX = 0.0;
         mc.thePlayer.motionY = 0.0;
         mc.thePlayer.motionZ = 0.0;
         mc.thePlayer.movementInput.moveForward = 0.0F;
         mc.thePlayer.movementInput.moveStrafe = 0.0F;
         mc.thePlayer.movementInput.jump = false;
         mc.thePlayer.movementInput.sneak = false;
         mc.thePlayer.setSprinting(false);
      }
   }

   private int bridgeFindEgg() {
      for (int i = 0; i < 9; i++) {
         ItemStack stackInSlot = mc.thePlayer.inventory.getStackInSlot(i);
         if (stackInSlot != null && stackInSlot.getItem() == Items.egg) {
            return i;
         }
      }

      return -1;
   }

   private boolean bridgeHasSolidBelow(double amount, double amount2, double amount3, int index) {
      int index2 = (int)Math.floor(amount);
      int index3 = (int)Math.floor(amount3);
      int index4 = (int)Math.floor(amount2) - 1;
      int index5 = 0;

      while (index5 < index) {
         int index6 = index4 - index5;
         if (index6 >= 1) {
            if (!this.bridgeSolidAt(index2, index6, index3)
               && !this.bridgeSolidAt(index2 + 1, index6, index3)
               && !this.bridgeSolidAt(index2 - 1, index6, index3)
               && !this.bridgeSolidAt(index2, index6, index3 + 1)
               && !this.bridgeSolidAt(index2, index6, index3 - 1)) {
               index5++;
               continue;
            }

            return true;
         }
         break;
      }

      return false;
   }

   private boolean bridgeSolidAt(int index, int index2, int index3) {
      IBlockState blockState = BlockUtils.getBlockState(new BlockPos(index, index2, index3));
      if (blockState == null) {
         return false;
      }

      Block block = blockState.getBlock();
      if (block == null) {
         return false;
      }

      if ("BlockAir".equals(NativeSymbols.simpleName(block.getClass()))) {
         return false;
      }

      if (block.getBlockBoundsMaxY() - block.getBlockBoundsMinY() <= 0.0) {
         return false;
      }

      String text = NativeHooks.registryName(block).replace("minecraft:", "");
      return !text.contains("water") && !text.contains("lava");
   }

   private void reset() {
      this.holding = false;
      this.setback = false;
      this.jumped = false;
      this.receivedPosLook = false;
      this.blinking = false;
      this.wasOnGround = false;
      this.blinkedPackets = 0;
      this.blinkEnded = 0L;
      this.voidTicks = 0;
      this.fallDistance = 0.0F;
      this.safePosition = null;
      this.bridgeActive = false;
      this.bridgeThrown = false;
      this.bridgeOriginalSlot = -1;
      this.bridgeEggSlot = -1;
      this.bridgeThrowDelay = 0;
      this.bridgeSavedMotionX = 0.0;
      this.bridgeSavedMotionY = 0.0;
      this.bridgeSavedMotionZ = 0.0;
   }

   private final class Hold extends AbstractTimeout {
      Hold() {
      }

      @Override
      protected boolean shouldHaveTimedOut() {
         return AntiVoid.this.inbound != this || !AntiVoid.this.isEnabled();
      }
   }
}
