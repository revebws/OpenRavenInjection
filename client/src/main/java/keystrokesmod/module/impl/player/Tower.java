package keystrokesmod.module.impl.player;

import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.scaffold.ScaffoldSupport;
import keystrokesmod.utility.scaffold.ScaffoldSupport.BlockUtils;
import keystrokesmod.utility.scaffold.ScaffoldSupport.MoveUtils;
import keystrokesmod.utility.scaffold.ScaffoldSupport.PlayerUtils;
import keystrokesmod.utility.scaffold.ScaffoldSupport.RotationUtils;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C03PacketPlayer.C05PacketPlayerLook;
import net.minecraft.util.BlockPos;
import org.lwjgl.input.Mouse;

public class Tower extends Module {
   public static SliderSetting modeSetting;
   public static SliderSetting speed;
   public static SliderSetting diagonalSpeed;
   public static SliderSetting speedBoost;
   public static SliderSetting slowedSpeed;
   public static SliderSetting slowedTicks;
   public static ButtonSetting disableInLiquid;
   public static ButtonSetting disableWhileCollided;
   public static ButtonSetting disableSafewalk;
   public static ButtonSetting disableWhileHurt;
   public static ButtonSetting onlyWhileRightClicking;
   public static ButtonSetting setbackRecovery;
   public static ButtonSetting skipSlowWithFastScaffold;
   public static Tower.Mode mode = Tower.Mode.Vanilla;
   public static boolean towering;
   public static boolean enabledByScaffold;
   private static int ticks;
   private static int diagonalTicks;
   private static int slowedLeft;
   private static boolean diagonal;
   private static int stage;
   private static volatile boolean dropPacketReady;

   public Tower() {
      super("Tower", category.player);
      this.canBeEnabled = false;
      this.registerSetting(new DescriptionSetting("Enable Tower in Scaffold."));
      this.registerSetting(
         modeSetting = new SliderSetting(
            "Mode", 0, new String[]{"Vanilla", "Normal", "Fly", "2 tick", "2.3 tick", "2.5 tick", "4 tick", "5 tick", "6 tick", "Drop", "Reduce"}
         )
      );
      this.registerSetting(speed = new SliderSetting("Speed", "", 1.2, 0.5, 7.0, 0.1));
      this.registerSetting(diagonalSpeed = new SliderSetting("Diagonal speed", "", 1.2, 0.4, 7.0, 0.1));
      this.registerSetting(speedBoost = new SliderSetting("Speed boost", "", 1.3, 0.0, 2.0, 0.05));
      this.registerSetting(slowedSpeed = new SliderSetting("Slowed speed", "", 1.0, 0.0, 1.0, 0.02));
      this.registerSetting(slowedTicks = new SliderSetting("Slowed ticks", "", 0.0, 0.0, 20.0, 1.0));
      diagonalSpeed.setMinString("§cDisabled");
      this.registerSetting(disableInLiquid = new ButtonSetting("Disable in liquid", true));
      this.registerSetting(disableWhileCollided = new ButtonSetting("Disable while collided", false));
      this.registerSetting(disableSafewalk = new ButtonSetting("Disable safewalk", false));
      this.registerSetting(disableWhileHurt = new ButtonSetting("Disable while hurt", false));
      this.registerSetting(onlyWhileRightClicking = new ButtonSetting("Only while right clicking", false));
      this.registerSetting(setbackRecovery = new ButtonSetting("Setback recovery", false));
      this.registerSetting(skipSlowWithFastScaffold = new ButtonSetting("Skip slow with fast scaffold", false));
   }

   @Override
   public void guiUpdate() {
      mode = Tower.Mode.values()[(int)modeSetting.getInput()];
   }

   private static boolean canTower() {
      if (mc.thePlayer.capabilities.isFlying || mc.currentScreen != null) {
         return false;
      }

      if (Scaffold.instance == null || !Scaffold.instance.isEnabled() || !Scaffold.towerAllowed()) {
         return false;
      }

      if (onlyWhileRightClicking.isToggled() && !Mouse.isButtonDown(1)) {
         return false;
      }

      ItemStack itemStack = mc.thePlayer.getHeldItem();
      if (itemStack == null || !(itemStack.getItem() instanceof ItemBlock)) {
         return false;
      }

      if (mc.thePlayer.isSneaking()) {
         return false;
      }

      if (PlayerUtils.jumpKeyDown() || stage != 0 && Scaffold.legitTicks != 0) {
         if (disableInLiquid.isToggled() && PlayerUtils.inLiquid()) {
            return false;
         } else if (disableWhileCollided.isToggled() && mc.thePlayer.isCollidedHorizontally) {
            return false;
         } else if (disableWhileHurt.isToggled() && mc.thePlayer.hurtTime > 0) {
            return false;
         } else if (diagonalSpeed.getInput() == diagonalSpeed.getMin() && PlayerUtils.isDiagonal()) {
            return false;
         } else if (setbackRecovery.isToggled() && ScaffoldSupport.sinceSetback(2000L)) {
            PlayerUtils.setJump(false);
            return false;
         } else {
            return true;
         }
      } else {
         return false;
      }
   }

   private static void preMotion(PreMotionEvent e) {
      if (!towering) {
         ticks = 0;
      } else {
         ticks++;
         diagonal = PlayerUtils.isDiagonal();
         if (diagonal) {
            diagonalTicks = 1;
         } else if (diagonalTicks > 0 && ++diagonalTicks < 8) {
            diagonal = true;
         }

         if (mode == Tower.Mode.Vanilla) {
            if (Scaffold.jumpFacingForward.isToggled()) {
               if (stage == 0) {
                  if (mc.thePlayer.onGround) {
                     if (Scaffold.legitTicks == 0) {
                        stage = 1;
                        Scaffold.legitTicks = Scaffold.legitMotion.isToggled() ? 5 : 1;
                     } else {
                        stage = 2;
                     }
                  }
               } else if (stage == 1) {
                  Scaffold.delay = Scaffold.legitTicks;
                  stage = 2;
               }
            }
         } else {
            boolean faceBack;
            faceBack = false;
            mc.thePlayer.setSprinting(false);
            label160:
            switch (mode) {
               case Normal:
                  if (mc.thePlayer.onGround) {
                     double d = speed(diagonal);
                     PlayerUtils.jump(d);
                     if (d > 0.17) {
                        faceBack = true;
                     }
                  }
                  break;
               case Fly:
                  if (mc.thePlayer.ticksExisted % 2 == 0) {
                     mc.thePlayer.motionY = 0.21 + speed.getInput() * 0.0525;
                     double d = Math.min(0.17 + speed.getInput() * 0.015, 0.27) + speedBonus() + 1.0E-4 * Math.random();
                     MoveUtils.strafe(d);
                  }
                  break;
               case _2_tick:
               case _2__3_tick:
               case _2__5_tick:
                  switch (PlayerUtils.posYDecimals()) {
                     case 0:
                        if (stage <= 2) {
                           double d;
                           if (ticks == 1) {
                              d = 0.124;
                           } else if (mode == Tower.Mode._2__5_tick) {
                              if (stage == 0) {
                                 d = speed(diagonal);
                                 if (d > 0.17) {
                                    faceBack = true;
                                 }
                              } else {
                                 d = ticks == 4 ? 0.14 : MoveUtils.speed();
                              }
                           } else {
                              d = 0.14;
                           }

                           if (d != MoveUtils.speed()) {
                              mc.thePlayer.onGround = true;
                           }

                           e.setOnGround(true);
                           PlayerUtils.jump(d);
                           if (mode == Tower.Mode._2__3_tick) {
                              stage++;
                           } else if (mode == Tower.Mode._2__5_tick) {
                              stage += 2;
                           }
                        } else {
                           if (Utils.isHypixel()) {
                              e.posY = e.posY + Double.parseDouble("0.0003" + PlayerUtils.idOffset());
                           } else {
                              e.setOnGround(true);
                           }

                           mc.thePlayer.motionY = 0.0;
                           stage = 0;
                        }
                        break label160;
                     case 4200:
                        mc.thePlayer.motionY = 0.33F;
                        if (mode != Tower.Mode._2__5_tick) {
                           MoveUtils.strafe(speed(diagonal));
                        } else if (ticks == 2 || ticks == 5) {
                           MoveUtils.strafe(0.28 + speedBonus());
                        }
                        break label160;
                     case 7500:
                        mc.thePlayer.motionY = 1.0 - mc.thePlayer.posY % 1.0;
                     default:
                        break label160;
                  }
               case _4_tick:
               case _5_tick:
                  switch (PlayerUtils.posYDecimals()) {
                     case 0:
                        PlayerUtils.jump(speed(diagonal));
                        break label160;
                     case 13:
                     case 1661:
                     case 2492:
                        e.posY = Math.floor(e.posY);
                        if (Utils.isHypixel()) {
                           e.posY = e.posY + Double.parseDouble("0.0003" + PlayerUtils.idOffset());
                        } else {
                           e.setOnGround(true);
                        }

                        if (PlayerUtils.posYDecimals() == (mode == Tower.Mode._4_tick ? 1661 : 2492)) {
                           mc.thePlayer.motionY--;
                        }
                     default:
                        break label160;
                  }
               case _6_tick:
                  if (mc.thePlayer.onGround) {
                     double d = speed(diagonal);
                     PlayerUtils.jump(d);
                     if (d > 0.17) {
                        faceBack = true;
                     }

                     if (Utils.isHypixel()) {
                        mc.thePlayer.motionY = mc.thePlayer.motionY - (9.0E-4 - Double.parseDouble("0.00000" + PlayerUtils.idOffset()));
                     }

                     stage = 1;
                  } else if (stage == 1) {
                     int n = PlayerUtils.posYDecimals();
                     if (n == 4191) {
                        mc.thePlayer.motionY = 0.3275;
                     } else if (n > 2200 && n < 2500) {
                        stage = 2;
                     }
                  } else if (stage == 2) {
                     mc.thePlayer.motionY--;
                     stage = 0;
                  }
                  break;
               case Drop:
                  if (mc.thePlayer.onGround) {
                     PlayerUtils.jump();
                  }
                  break;
               case Reduce:
                  mc.thePlayer.motionX = 0.0;
                  mc.thePlayer.motionZ = 0.0;
                  if (mc.thePlayer.onGround) {
                     mc.thePlayer.motionY = 0.37;
                  }
            }

            if (faceBack && Scaffold.jumpFacingForward.isToggled()) {
               e.setYaw(PlayerUtils.movementAngle() - 180.0F + RotationUtils.randomOffset());
               Scaffold.delay = 2;
            }
         }
      }
   }

   public static void reset() {
      diagonal = false;
      towering = false;
      enabledByScaffold = false;
      stage = 0;
      slowedLeft = 0;
      diagonalTicks = 0;
      ticks = 0;
      dropPacketReady = false;
   }

   private static double speed(boolean diagonal, double d) {
      double d2 = ((diagonal ? diagonalSpeed.getInput() : speed.getInput()) + d) / 10.0 + 1.0E-4 * Math.random();
      double amount;
      return (amount = d2 + speedBonus()) > 0.0 ? amount : 0.0;
   }

   private static double speed(boolean diagonal) {
      return speed(diagonal, 0.0);
   }

   public static void stop() {
      towering = false;
      if (ticks > 1 && (mode == Tower.Mode._2__3_tick || mode == Tower.Mode._2__5_tick) && stage >= 2 && mc.thePlayer.motionY == 0.42F) {
         mc.thePlayer.motionY = 0.16659951058455766;
      }

      diagonalTicks = 0;
      stage = 0;
   }

   public static boolean vanillaTowering() {
      return towering && mode == Tower.Mode.Vanilla;
   }

   private static double speedBonus() {
      int n = PlayerUtils.speedLevel();
      switch (n) {
         case 0:
            return 0.0;
         case 1:
            return 0.05;
         case 2:
            return speedBoost.getInput() / 10.0;
         default:
            return 0.06 * n;
      }
   }

   public static void setFromScaffold(ButtonSetting tower) {
      if (tower.isToggled()) {
         if (!enabledByScaffold) {
            enabledByScaffold = true;
         }
      } else if (enabledByScaffold) {
         reset();
      }
   }

   private static void postPlayerInput() {
      if (canTower()) {
         towering = true;
         slowedLeft = 0;
         if (mode == Tower.Mode.Vanilla) {
            if (Scaffold.jumpFacingForward.isToggled()) {
               PlayerUtils.setJump(true);
               if (stage == 2) {
                  stage = 0;
                  PlayerUtils.setJump(true);
               } else {
                  PlayerUtils.setJump(false);
               }

               if (Scaffold.legitMotion.isToggled() && diagonal && PlayerUtils.airTicks == 1L) {
                  PlayerUtils.setForward(0.0F);
                  PlayerUtils.setStrafe(0.0F);
               }
            }
         } else {
            PlayerUtils.setJump(false);
         }
      } else if (towering) {
         towering = false;
         if (slowedLeft == 0) {
            slowedLeft = (int)slowedTicks.getInput();
         }

         stage = 0;
         Scaffold.resetKeepY();
      }

      if (slowedLeft > 0) {
         slowedLeft--;
         if (PlayerUtils.isMoving()) {
            boolean slow = false;
            if (Scaffold.fastScaffold.jump) {
               if (PlayerUtils.perSpeedLevel(1.0) == 0.0 && Scaffold.fastScaffold.canFastScaffold()) {
                  PlayerUtils.multiplyMotion(0.4);
               } else {
                  slow = true;
               }
            } else if (!skipSlowWithFastScaffold.isToggled() || !Scaffold.fastScaffold.canFastScaffold()) {
               slow = true;
            }

            if (slow) {
               MoveUtils.setSpeed(slowedSpeed.getInput() / 10.0);
            }
         }
      }
   }

   public static void handleInput() {
      if (enabledByScaffold) {
         mode = Tower.Mode.values()[(int)modeSetting.getInput()];
         postPlayerInput();
      }
   }

   public static void handleMotion(PreMotionEvent event) {
      if (enabledByScaffold) {
         mode = Tower.Mode.values()[(int)modeSetting.getInput()];
         preMotion(event);
      }
   }

   public static void handleMovementPacket(C03PacketPlayer packet) {
      dropPacketReady = packet.getClass() == C03PacketPlayer.class || packet instanceof C05PacketPlayerLook;
   }

   public static void handleMoveFlying() {
      boolean canDrop = dropPacketReady;
      dropPacketReady = false;
      if (enabledByScaffold && towering && mode == Tower.Mode.Drop && Utils.nullCheck() && !mc.thePlayer.onGround && PlayerUtils.airTicks == 6L && canDrop) {
         BlockPos under = BlockUtils.below(2.0);
         if (!BlockUtils.isReplaceable(under)) {
            mc.thePlayer.motionY = mc.thePlayer.motionY - (0.25 - Math.random() * 0.001);
         }
      }
   }

   public enum Mode {
      Vanilla,
      Normal,
      Fly,
      _2_tick,
      _2__3_tick,
      _2__5_tick,
      _4_tick,
      _5_tick,
      _6_tick,
      Drop,
      Reduce;
   }
}
