package keystrokesmod.module.impl.movement;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.player.Scaffold;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.PacketUtils;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.rewound.RewoundMovement;
import net.minecraft.block.Block;
import net.minecraft.block.BlockAir;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.BlockStairs;
import net.minecraft.network.play.client.C03PacketPlayer.C04PacketPlayerPosition;
import net.minecraft.potion.Potion;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;

public class Step extends Module {
   private static final String[] MODES = new String[]{"Vanilla", "NCP", "New NCP", "NCP Packetless", "Matrix", "Jump", "Watchdog"};
   private static final int VANILLA = 0;
   private static final int NCP = 1;
   private static final int NEW_NCP = 2;
   private static final int NCP_PACKETLESS = 3;
   private static final int MATRIX = 4;
   private static final int JUMP = 5;
   private static final int WATCHDOG = 6;
   private final SliderSetting mode;
   private final SliderSetting height;
   private final SliderSetting timer;
   private final ButtonSetting reverse;
   private final ButtonSetting twoBlock;
   private final ButtonSetting instant;
   private boolean wasOnGround;
   private boolean timerChanged;
   private boolean packetlessJump;
   private boolean matrixClimb;
   private boolean speedPaused;
   private int offGroundTicks;
   private int matrixTicks;
   private int watchdogTicks;
   private double lastGroundY;
   private long speedResumeTime;

   public Step() {
      super("Step", category.movement);
      this.registerSetting(this.mode = new SliderSetting("Mode", 0, MODES));
      this.registerSetting(this.height = new SliderSetting("Height", 1.0, 1.0, 10.0, 0.1));
      this.registerSetting(this.timer = new SliderSetting("Timer", 0.5, 0.1, 1.0, 0.1));
      this.registerSetting(this.reverse = new ButtonSetting("Reverse", false));
      this.registerSetting(this.twoBlock = new ButtonSetting("2 Block", true));
      this.registerSetting(this.instant = new ButtonSetting("Instant", true));
   }

   @Override
   public void guiUpdate() {
      int selected = (int)this.mode.getInput();
      this.height.setVisible(selected == 0 || selected == 1 || selected == 2, this);
      this.timer.setVisible(selected == 0 || selected == 1 || selected == 2, this);
      this.reverse.setVisible(selected == 0 || selected == 1, this);
      this.twoBlock.setVisible(selected == 4, this);
      this.instant.setVisible(selected == 4 && this.twoBlock.isToggled(), this);
   }

   @Override
   public void onEnable() {
      this.reset();
   }

   @Override
   public void onDisable() {
      if (mc.thePlayer != null) {
         mc.thePlayer.stepHeight = 0.6F;
      }

      if (this.timerChanged) {
         this.setTimer(1.0F);
      }

      this.resumeSpeed();
      this.reset();
   }

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void onPreMotion(PreMotionEvent event) {
      if (this.timerChanged) {
         this.setTimer(1.0F);
         this.timerChanged = false;
      }

      int selected = (int)this.mode.getInput();
      double climbed = mc.thePlayer.posY - mc.thePlayer.lastTickPosY;
      if (this.wasOnGround && mc.thePlayer.onGround && climbed > 0.6 && climbed <= mc.thePlayer.stepHeight + 0.001) {
         this.onStep(selected, climbed);
      }

      this.offGroundTicks = mc.thePlayer.onGround ? 0 : this.offGroundTicks + 1;
      if (mc.thePlayer.onGround) {
         this.lastGroundY = mc.thePlayer.posY;
      }

      switch (selected) {
         case 0:
            this.vanilla();
            break;
         case 1:
            this.ncp();
            break;
         case 2:
            mc.thePlayer.stepHeight = mc.thePlayer.onGround && !this.inLiquid() ? (float)Math.min(this.height.getInput(), 1.5) : 0.6F;
            break;
         case 3:
            this.packetless();
            break;
         case 4:
            this.matrix(event);
            break;
         case 5:
            mc.thePlayer.stepHeight = 0.6F;
            if (mc.thePlayer.onGround && mc.thePlayer.isCollidedHorizontally) {
               mc.thePlayer.jump();
            }
            break;
         case 6:
            this.watchdog();
      }

      this.wasOnGround = mc.thePlayer.onGround;
   }

   private void onStep(int selected, double climbed) {
      switch (selected) {
         case 0:
            this.changeTimer(this.timer.getInput());
            break;
         case 1:
            if (this.inLiquid()) {
               return;
            }

            this.changeTimer(this.timer.getInput());

            for (double offset : ncpOffsets(climbed)) {
               this.sendPosition(climbed, offset + Math.random() / 2000.0, false);
            }
            break;
         case 2:
            if (this.inLiquid()) {
               return;
            }

            double[] offsets = climbed > 1.015
               ? new double[]{0.42F, 0.7532F, 1.0, 0.98F}
               : (climbed > 0.875 ? new double[]{0.42F, 0.7532F, 1.0} : new double[]{0.39F, 0.6938F});
            this.changeTimer(this.timer.getInput());

            for (double offset : offsets) {
               this.sendPosition(climbed, offset, false);
            }
         case 3:
         case 5:
         default:
            break;
         case 4:
            if (climbed > 1.0) {
               if (this.instant.isToggled()) {
                  offsets = new double[]{0.41999998688698, 0.7531999805212, 1.00133597911215, 1.42133596599913, 1.75453595963335, 2.0026719582243};

                  for (int i = 0; i < offsets.length; i++) {
                     this.sendPosition(climbed, offsets[i], i == 2);
                  }

                  this.changeTimer(0.14285715F);
               } else {
                  this.matrixClimb = true;
                  this.matrixTicks = 0;
               }
            } else {
               this.changeTimer(0.33333F);
               this.sendPosition(climbed, 0.42F, false);
               this.sendPosition(climbed, 0.42F, true);
            }
            break;
         case 6:
            this.watchdogStep(climbed);
      }
   }

   private void vanilla() {
      mc.thePlayer.stepHeight = (float)this.height.getInput();
      if (this.reverse.isToggled() && this.blockBelow(this.height.getInput() + mc.thePlayer.getEyeHeight()) && !this.inLiquid()) {
         if (mc.thePlayer.posY < this.lastGroundY && !mc.thePlayer.onGround && this.offGroundTicks <= 1) {
            mc.thePlayer.motionY = -this.height.getInput();
            if (this.offGroundTicks == 1) {
               this.changeTimer(this.timer.getInput());
            }
         }
      }
   }

   private void ncp() {
      float stepHeight = (float)Math.min(this.height.getInput(), 2.5);
      mc.thePlayer.stepHeight = mc.thePlayer.onGround && !this.inLiquid() ? stepHeight : 0.6F;
      int blocks = (int)stepHeight;
      if (this.reverse.isToggled()
         && !this.inLiquid()
         && !(this.blockAt(new BlockPos(mc.thePlayer.posX, mc.thePlayer.posY - (blocks + 1), mc.thePlayer.posZ)) instanceof BlockAir)) {
         for (int i = 1; i < blocks + 1; i++) {
            mc.thePlayer.motionY -= i;
         }
      }
   }

   private void packetless() {
      mc.thePlayer.stepHeight = 0.6F;
      if (mc.thePlayer.onGround && mc.thePlayer.isCollidedHorizontally && !mc.thePlayer.isPotionActive(Potion.jump)) {
         mc.thePlayer.jump();
         mc.thePlayer.motionX = 0.0;
         mc.thePlayer.motionZ = 0.0;
         this.packetlessJump = true;
      }

      if (this.offGroundTicks == 3 && this.packetlessJump) {
         mc.thePlayer.motionY = ((mc.thePlayer.motionY - 0.08) * 0.98 - 0.08) * 0.98;
         Utils.setSpeed(RewoundMovement.allowedDistance() * 0.6 - Math.random() / 100.0 - 0.05);
         this.packetlessJump = false;
      }
   }

   private void matrix(PreMotionEvent event) {
      mc.thePlayer.stepHeight = this.twoBlock.isToggled() ? 2.0F : 1.0F;
      if (this.matrixClimb) {
         if ((this.matrixTicks <= 0 || !mc.thePlayer.onGround) && this.matrixTicks <= 5) {
            if (this.matrixTicks % 3 == 0) {
               event.setOnGround(true);
               mc.thePlayer.jump();
            }

            this.matrixTicks++;
         } else {
            this.matrixTicks = 0;
            this.matrixClimb = false;
         }
      }
   }

   private void watchdog() {
      if (++this.watchdogTicks == 1) {
         this.changeTimer(1.0);
      }

      if (this.speedPaused && System.currentTimeMillis() > this.speedResumeTime) {
         this.resumeSpeed();
      }

      if (!enabled(ModuleManager.getModule(Scaffold.class))) {
         mc.thePlayer.stepHeight = mc.thePlayer.onGround && !this.inLiquid() && !mc.gameSettings.keyBindJump.isKeyDown() ? 1.0F : 0.6F;
      }
   }

   private void watchdogStep(double climbed) {
      Module speed = ModuleManager.getModule(Speed.class);
      if (enabled(speed)) {
         speed.disable();
         this.speedPaused = true;
      }

      if (!enabled(ModuleManager.getModule(Scaffold.class)) && !this.inLiquid()) {
         Block block = this.blockAt(new BlockPos(mc.thePlayer.posX, mc.thePlayer.lastTickPosY, mc.thePlayer.posZ));
         if (!(block instanceof BlockSlab) && !(block instanceof BlockStairs)) {
            this.speedResumeTime = System.currentTimeMillis() + 300L;
            if (!(Math.abs(climbed - 1.0) > 1.0E-6)) {
               for (double offset : new double[]{0.42F, 0.75, 1.0}) {
                  this.changeTimer(0.25);
                  this.sendPosition(climbed, offset, false);
               }

               this.watchdogTicks = 0;
            }
         }
      }
   }

   private static double[] ncpOffsets(double climbed) {
      if (climbed > 2.019) {
         return new double[]{0.425, 0.821, 0.699, 0.599, 1.022, 1.372, 1.652, 1.869, 2.019, 1.919};
      } else if (climbed > 1.869) {
         return new double[]{0.425, 0.821, 0.699, 0.599, 1.022, 1.372, 1.652, 1.869};
      } else if (climbed > 1.5) {
         return new double[]{0.425, 0.821, 0.699, 0.599, 1.022, 1.372, 1.652};
      } else if (climbed > 1.015) {
         return new double[]{0.42, 0.7532, 1.01, 1.093, 1.015};
      } else {
         return climbed > 0.875 ? new double[]{0.42, 0.7532} : new double[]{0.39, 0.6938};
      }
   }

   private void sendPosition(double climbed, double offset, boolean onGround) {
      double baseY = mc.thePlayer.posY - climbed;
      PacketUtils.sendPacketNoEvent(new C04PacketPlayerPosition(mc.thePlayer.posX, baseY + offset, mc.thePlayer.posZ, onGround));
   }

   private void changeTimer(double speed) {
      this.setTimer((float)speed);
      this.timerChanged = speed != 1.0;
   }

   private void setTimer(float speed) {
      ((IAccessorMinecraft)mc).getTimer().timerSpeed = speed;
   }

   private void resumeSpeed() {
      if (this.speedPaused) {
         Module speed = ModuleManager.getModule(Speed.class);
         if (speed != null && !speed.isEnabled()) {
            speed.enable();
         }

         this.speedPaused = false;
         this.speedResumeTime = 0L;
      }
   }

   private boolean inLiquid() {
      return mc.thePlayer.isInWater() || mc.thePlayer.isInLava();
   }

   private Block blockAt(BlockPos pos) {
      return mc.theWorld.getBlockState(pos).getBlock();
   }

   private boolean blockBelow(double depth) {
      AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox();
      return !mc.theWorld
         .getCollidingBoundingBoxes(mc.thePlayer, new AxisAlignedBB(box.minX, box.minY - depth, box.minZ, box.maxX, box.minY, box.maxZ))
         .isEmpty();
   }

   private static boolean enabled(Module module) {
      return module != null && module.isEnabled();
   }

   @SubscribeEvent
   public void onEntityJoinWorld(EntityJoinWorldEvent event) {
      if (event.entity == mc.thePlayer) {
         this.reset();
      }
   }

   private void reset() {
      this.wasOnGround = false;
      this.packetlessJump = false;
      this.matrixClimb = false;
      this.offGroundTicks = 0;
      this.matrixTicks = 0;
      this.watchdogTicks = 0;
      this.lastGroundY = mc.thePlayer == null ? 0.0 : mc.thePlayer.posY;
   }
}
