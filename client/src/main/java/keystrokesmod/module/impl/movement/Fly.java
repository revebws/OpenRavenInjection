package keystrokesmod.module.impl.movement;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import keystrokesmod.event.CollisionEvent;
import keystrokesmod.event.GameTickEvent;
import keystrokesmod.event.PlayerMoveEvent;
import keystrokesmod.event.PlayerTeleportEvent;
import keystrokesmod.event.PostUpdateEvent;
import keystrokesmod.event.PreAttackEvent;
import keystrokesmod.event.PreInputEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.RightClickMouseEvent;
import keystrokesmod.event.StrafeEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.impl.movement.archmc.ArchMcFly;
import keystrokesmod.module.impl.movement.augustus.AugustusFly;
import keystrokesmod.module.impl.movement.ncp.OldNcpFly;
import keystrokesmod.module.impl.movement.rewound.RewoundFly;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.util.AxisAlignedBB;
import org.apache.commons.lang3.RandomUtils;

public class Fly extends Module {
   private SliderSetting mode;
   public static SliderSetting horizontalSpeed;
   private SliderSetting verticalSpeed;
   private ButtonSetting showBPS;
   private ButtonSetting stopMotion;
   private ButtonSetting keepY;
   private String[] modes = new String[]{"Vanilla", "Fast", "Fast 2", "Walk", "Rewound", "Augustus", "ArchMC", "Old NCP"};
   private final RewoundFly rewound;
   private boolean rewoundActive;
   private final AugustusFly augustus;
   private boolean augustusActive;
   private final ArchMcFly archMc;
   private boolean archMcActive;
   private final OldNcpFly oldNcp;
   private boolean oldNcpActive;
   private boolean flightSnapshot;
   private EntityPlayerSP flightPlayer;
   private boolean canFly;
   private int maxY;
   private AxisAlignedBB FULL_ABB = new AxisAlignedBB(0.0, 0.0, 0.0, 1.0, 1.0, 1.0);

   public Fly() {
      super("Fly", Module.category.movement);
      this.registerSetting(this.mode = new SliderSetting("Fly", 0, this.modes));
      this.registerSetting(horizontalSpeed = new SliderSetting("Horizontal speed", 2.0, 1.0, 9.0, 0.1));
      this.registerSetting(this.verticalSpeed = new SliderSetting("Vertical speed", 2.0, 1.0, 9.0, 0.1));
      this.registerSetting(this.showBPS = new ButtonSetting("Show BPS", false));
      this.registerSetting(this.stopMotion = new ButtonSetting("Stop motion", false));
      this.registerSetting(this.keepY = new ButtonSetting("Keep-Y", false));
      this.rewound = new RewoundFly(this);
      this.augustus = new AugustusFly(this);
      this.archMc = new ArchMcFly(this);
      this.oldNcp = new OldNcpFly(this);
   }

   @Override
   public void guiUpdate() {
      horizontalSpeed.setVisible(this.mode.getInput() < 3.0, this);
      this.verticalSpeed.setVisible(this.mode.getInput() < 3.0, this);
      this.keepY.setVisible(this.mode.getInput() == 3.0, this);
      this.stopMotion.setVisible(this.mode.getInput() < 4.0, this);
      this.rewound.visible(this.mode.getInput() == 4.0);
      this.augustus.visible(this.mode.getInput() == 5.0);
      this.archMc.visible(this.mode.getInput() == 6.0);
      this.oldNcp.visible(this.mode.getInput() == 7.0);
   }

   @Override
   public void guiButtonToggled(ButtonSetting buttonSetting) {
      this.guiUpdate();
   }

   @Override
   public String getInfo() {
      if (this.mode.getInput() == 7.0) {
         return this.oldNcp.info();
      } else {
         return this.mode.getInput() == 5.0 ? this.augustus.name() : this.modes[(int)this.mode.getInput()];
      }
   }

   @Override
   public void onEnable() {
      this.flightSnapshot = false;
      this.rewoundActive = false;
      this.augustusActive = false;
      this.archMcActive = false;
      this.oldNcpActive = false;
      if (Utils.nullCheck()) {
         this.captureFlight();
         this.rewoundActive = this.mode.getInput() == 4.0;
         if (this.rewoundActive) {
            this.rewound.enable();
         }

         this.augustusActive = this.mode.getInput() == 5.0;
         if (this.augustusActive) {
            this.augustus.enable();
         }

         this.archMcActive = this.mode.getInput() == 6.0;
         if (this.archMcActive) {
            this.archMc.enable();
         }

         this.oldNcpActive = this.mode.getInput() == 7.0;
         if (this.oldNcpActive) {
            this.oldNcp.enable();
         }
      }
   }

   @SubscribeEvent
   public void onCollision(CollisionEvent e) {
      if (Utils.nullCheck()) {
         if (!this.syncOldNcp()) {
            if (this.syncArchMc()) {
               this.collideWalk(e);
            } else if (this.syncAugustus()) {
               this.augustus.collision(e);
            } else if (!this.syncRewound()) {
               if (this.mode.getInput() == 3.0) {
                  this.collideWalk(e);
               } else {
                  this.maxY = mc.thePlayer.getPosition().getY();
               }
            }
         }
      }
   }

   private void collideWalk(CollisionEvent collisionEvent) {
      if (Utils.isBindDown(mc.gameSettings.keyBindSneak)) {
         this.maxY = mc.thePlayer.getPosition().getY();
      } else {
         if (collisionEvent.blockPos.getY() < (!this.archMcActive && !this.keepY.isToggled() ? mc.thePlayer.posY : this.maxY)) {
            collisionEvent.boundingBox = this.FULL_ABB.offset(collisionEvent.blockPos.getX(), collisionEvent.blockPos.getY(), collisionEvent.blockPos.getZ());
         }
      }
   }

   @Override
   public void onUpdate() {
      if (this.oldNcpActive && !Utils.nullCheck()) {
         this.disable();
      } else if (Utils.nullCheck()) {
         if (this.syncOldNcp()) {
            this.oldNcp.update();
         } else if (this.syncArchMc()) {
            if (this.archMc.manualJump() && mc.thePlayer.getPosition().getY() > this.maxY) {
               this.maxY = mc.thePlayer.getPosition().getY();
            }

            this.archMc.preUpdate();
         } else if (!this.syncAugustus()) {
            if (!this.syncRewound()) {
               if (this.mode.getInput() != 3.0) {
                  switch ((int)this.mode.getInput()) {
                     case 0:
                        mc.thePlayer.motionY = 0.0;
                        mc.thePlayer.capabilities.setFlySpeed((float)(0.05F * horizontalSpeed.getInput()));
                        mc.thePlayer.capabilities.isFlying = true;
                        break;
                     case 1:
                        mc.thePlayer.onGround = true;
                        if (mc.currentScreen == null) {
                           if (Utils.jumpDown()) {
                              mc.thePlayer.motionY = 0.3 * this.verticalSpeed.getInput();
                           } else if (Utils.isBindDown(mc.gameSettings.keyBindSneak)) {
                              mc.thePlayer.motionY = -0.3 * this.verticalSpeed.getInput();
                           } else {
                              mc.thePlayer.motionY = 0.0;
                           }
                        } else {
                           mc.thePlayer.motionY = 0.0;
                        }

                        mc.thePlayer.capabilities.setFlySpeed(0.2F);
                        mc.thePlayer.capabilities.isFlying = true;
                        this.setSpeed(0.85 * horizontalSpeed.getInput());
                        break;
                     case 2:
                        double nextDouble = RandomUtils.nextDouble(1.0E-7, 1.2E-7);
                        if (mc.thePlayer.ticksExisted % 2 == 0) {
                           nextDouble = -nextDouble;
                        }

                        if (!mc.thePlayer.onGround) {
                           mc.thePlayer.setPosition(mc.thePlayer.posX, mc.thePlayer.posY + nextDouble, mc.thePlayer.posZ);
                        }

                        mc.thePlayer.motionY = 0.0;
                        this.setSpeed(0.4 * horizontalSpeed.getInput());
                  }
               }
            }
         }
      }
   }

   @Override
   public void onDisable() {
      if (this.rewoundActive) {
         this.rewoundActive = false;
         this.rewound.disable();
      }

      if (this.augustusActive) {
         this.augustusActive = false;
         this.augustus.disable();
      }

      if (this.archMcActive) {
         this.archMcActive = false;
         this.archMc.disable();
      }

      if (this.oldNcpActive) {
         this.oldNcpActive = false;
         this.oldNcp.disable();
      }

      if (mc.thePlayer != null && mc.thePlayer == this.flightPlayer && this.flightSnapshot) {
         this.flightSnapshot = false;
         this.flightPlayer = null;
         if (mc.thePlayer.capabilities.allowFlying) {
            mc.thePlayer.capabilities.isFlying = this.canFly;
         } else {
            mc.thePlayer.capabilities.isFlying = false;
         }

         this.canFly = false;
         switch ((int)this.mode.getInput()) {
            case 0:
            case 1:
               mc.thePlayer.capabilities.setFlySpeed(0.05F);
            default:
               if (this.stopMotion.isToggled()) {
                  mc.thePlayer.motionZ = 0.0;
                  mc.thePlayer.motionY = 0.0;
                  mc.thePlayer.motionX = 0.0;
               }
         }
      } else {
         this.canFly = false;
         this.flightSnapshot = false;
         this.flightPlayer = null;
      }
   }

   @SubscribeEvent
   public void onRenderTick(RenderTickEvent e) {
      if (this.showBPS.isToggled() && e.phase == io.github.raveninjection.client.event.game.TickEvent.Phase.END && Utils.nullCheck()) {
         if (!Utils.hudScreenOpen() && !mc.gameSettings.showDebugInfo) {
            RenderUtils.renderBPS(true, false);
         }
      }
   }

   private void setSpeed(double speed) {
      if (speed == 0.0) {
         mc.thePlayer.motionZ = 0.0;
         mc.thePlayer.motionX = 0.0;
      } else {
         double moveForward = mc.thePlayer.movementInput.moveForward;
         double moveStrafe = mc.thePlayer.movementInput.moveStrafe;
         float yaw = mc.thePlayer.rotationYaw;
         if (moveForward == 0.0 && moveStrafe == 0.0) {
            mc.thePlayer.motionZ = 0.0;
            mc.thePlayer.motionX = 0.0;
         } else {
            if (moveForward != 0.0) {
               if (moveStrafe > 0.0) {
                  yaw += moveForward > 0.0 ? -45 : 45;
               } else if (moveStrafe < 0.0) {
                  yaw += moveForward > 0.0 ? 45 : -45;
               }

               moveStrafe = 0.0;
               if (moveForward > 0.0) {
                  moveForward = 1.0;
               } else if (moveForward < 0.0) {
                  moveForward = -1.0;
               }
            }

            double radians = Math.toRadians(yaw + 90.0F);
            double sin = Math.sin(radians);
            double cos = Math.cos(radians);
            mc.thePlayer.motionX = moveForward * speed * cos + moveStrafe * speed * sin;
            mc.thePlayer.motionZ = moveForward * speed * sin - moveStrafe * speed * cos;
         }
      }
   }

   private boolean syncOldNcp() {
      boolean input = this.mode.getInput() == 7.0;
      if (input == this.oldNcpActive) {
         return input;
      }

      if (input) {
         if (this.rewoundActive) {
            this.rewoundActive = false;
            this.rewound.disable();
         }

         if (this.augustusActive) {
            this.augustusActive = false;
            this.augustus.disable();
         }

         if (this.archMcActive) {
            this.archMcActive = false;
            this.archMc.disable();
         }

         this.captureFlight();
         mc.thePlayer.capabilities.isFlying = mc.thePlayer.capabilities.allowFlying && this.canFly;
         mc.thePlayer.capabilities.setFlySpeed(0.05F);
         this.oldNcpActive = true;
         this.oldNcp.enable();
      } else {
         this.oldNcpActive = false;
         this.oldNcp.disable();
         this.maxY = mc.thePlayer.getPosition().getY();
      }

      return input;
   }

   private boolean syncRewound() {
      if (!Utils.nullCheck()) {
         return this.mode.getInput() == 4.0;
      }

      this.captureFlight();
      boolean selected = this.mode.getInput() == 4.0;
      if (selected != this.rewoundActive) {
         if (selected) {
            mc.thePlayer.capabilities.isFlying = mc.thePlayer.capabilities.allowFlying && this.canFly;
            mc.thePlayer.capabilities.setFlySpeed(0.05F);
            this.rewoundActive = true;
            this.rewound.enable();
         } else {
            this.rewoundActive = false;
            this.rewound.disable();
            this.maxY = mc.thePlayer.getPosition().getY();
         }
      }

      return selected;
   }

   private boolean syncAugustus() {
      if (!Utils.nullCheck()) {
         return this.mode.getInput() == 5.0;
      }

      this.captureFlight();
      boolean selected = this.mode.getInput() == 5.0;
      if (selected != this.augustusActive) {
         this.augustusActive = selected;
         if (selected) {
            if (this.rewoundActive) {
               this.rewoundActive = false;
               this.rewound.disable();
            }

            if (this.archMcActive) {
               this.archMcActive = false;
               this.archMc.disable();
            }

            this.augustus.enable();
         } else {
            this.augustus.disable();
            this.maxY = mc.thePlayer.getPosition().getY();
         }
      }

      return selected;
   }

   private boolean syncArchMc() {
      if (!Utils.nullCheck()) {
         return this.mode.getInput() == 6.0;
      }

      this.captureFlight();
      boolean input = this.mode.getInput() == 6.0;
      if (input != this.archMcActive) {
         this.archMcActive = input;
         if (input) {
            if (this.rewoundActive) {
               this.rewoundActive = false;
               this.rewound.disable();
            }

            if (this.augustusActive) {
               this.augustusActive = false;
               this.augustus.disable();
            }

            this.archMc.enable();
         } else {
            this.archMc.disable();
            this.maxY = mc.thePlayer.getPosition().getY();
         }
      }

      return input;
   }

   private void captureFlight() {
      if (!this.flightSnapshot) {
         this.canFly = mc.thePlayer.capabilities.isFlying;
         this.flightPlayer = mc.thePlayer;
         this.maxY = mc.thePlayer.getPosition().getY();
         this.flightSnapshot = true;
      }
   }

   @SubscribeEvent
   public void onRewoundMove(PlayerMoveEvent event) {
      if (Utils.nullCheck()) {
         if (this.syncOldNcp()) {
            this.oldNcp.move(event);
         } else {
            if (this.syncAugustus()) {
               this.augustus.move(event);
            } else if (this.syncRewound()) {
               this.rewound.move(event);
            }
         }
      }
   }

   @SubscribeEvent
   public void onRewoundMotion(PreMotionEvent event) {
      if (Utils.nullCheck()) {
         if (this.syncOldNcp()) {
            this.oldNcp.motion(event);
         } else if (!this.syncArchMc()) {
            if (this.syncAugustus()) {
               this.augustus.motion(event);
            } else if (this.syncRewound()) {
               this.rewound.motion(event);
            }
         }
      }
   }

   @SubscribeEvent
   public void onAugustusPreUpdate(PreUpdateEvent event) {
      if (Utils.nullCheck() && this.syncAugustus()) {
         this.augustus.preUpdate();
      }
   }

   @SubscribeEvent
   public void onAugustusPostUpdate(PostUpdateEvent event) {
      if (Utils.nullCheck() && this.syncAugustus()) {
         this.augustus.postUpdate();
      }
   }

   @SubscribeEvent
   public void onAugustusTick(GameTickEvent event) {
      if (Utils.nullCheck() && this.syncAugustus()) {
         this.augustus.earlyTick();
      }
   }

   @SubscribeEvent
   public void onAugustusClicks(PreInputEvent event) {
      if (Utils.nullCheck() && this.syncAugustus()) {
         this.augustus.clicks();
      }
   }

   @SubscribeEvent
   public void onAugustusInput(PrePlayerInputEvent event) {
      if (Utils.nullCheck() && this.syncAugustus()) {
         this.augustus.input(event);
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void onAugustusPacket(ReceivePacketEvent event) {
      if (this.augustusActive) {
         this.augustus.receive(event);
      }
   }

   @SubscribeEvent
   public void onAugustusRightClick(RightClickMouseEvent event) {
      if (this.augustusActive && this.augustus.blocksClicks()) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   public void onAugustusAttack(PreAttackEvent event) {
      if (this.augustusActive && this.augustus.blocksClicks()) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   public void onRewoundTeleport(PlayerTeleportEvent event) {
      if (this.oldNcpActive) {
         this.oldNcp.teleport();
      } else {
         if (Utils.nullCheck() && this.syncRewound()) {
            this.rewound.teleport();
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onRewoundStrafe(StrafeEvent event) {
      if (Utils.nullCheck()) {
         if (this.syncOldNcp()) {
            this.oldNcp.strafe(event);
         } else if (this.syncRewound()) {
            this.rewound.strafe(event.getYaw());
         }
      }
   }
}
