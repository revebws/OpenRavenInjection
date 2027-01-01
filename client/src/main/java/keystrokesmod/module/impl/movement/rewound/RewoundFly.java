package keystrokesmod.module.impl.movement.rewound;

import keystrokesmod.event.PlayerMoveEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.movement.Fly;
import keystrokesmod.module.impl.movement.Speed;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.rewound.RewoundMovement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C03PacketPlayer.C04PacketPlayerPosition;
import net.minecraft.potion.Potion;

public final class RewoundFly {
   private static final long HOVER_WAIT_NANOS = 10000000000L;
   private static final long FREE_DURATION_NANOS = 4500000000L;
   private final Fly owner;
   private final SliderSetting speed = new SliderSetting("Rewound speed", 1.2, 0.8, 2.0, 0.05);
   private final SliderSetting liftOff = new SliderSetting("Lift-off", 2.14, 1.0, 3.0, 0.01);
   private final SliderSetting friction = new SliderSetting("Friction", 159.9, 20.0, 400.0, 0.1);
   private final SliderSetting dropSpeed = new SliderSetting("Drop speed", 4.0, 0.5, 8.0, 0.1);
   private final SliderSetting damageTimer = new SliderSetting("Damage timer", 1.0, 0.1, 3.0, 0.05);
   private final SliderSetting boostTimer = new SliderSetting("Boost timer", 1.2, 0.1, 3.0, 0.05);
   private final SliderSetting boostDuration = new SliderSetting("Boost timer duration", "ms", 1250.0, 50.0, 5000.0, 50.0);
   private final SliderSetting glideTimer = new SliderSetting("Glide timer", 1.0, 0.1, 3.0, 0.05);
   private final SliderSetting disablerSpeed = new SliderSetting("Disabler speed", 1.2, 0.2, 5.0, 0.05);
   private final ButtonSetting kickBypass = new ButtonSetting("Vanilla kick bypass", true);
   private final ButtonSetting alwaysBoost = new ButtonSetting("Always boost (test)", true);
   private final Setting[] settings = new Setting[]{
      this.speed,
      this.liftOff,
      this.friction,
      this.dropSpeed,
      this.damageTimer,
      this.boostTimer,
      this.boostDuration,
      this.glideTimer,
      this.disablerSpeed,
      this.kickBypass,
      this.alwaysBoost
   };
   private RewoundFly.State state = RewoundFly.State.FLY;
   private double horizontal;
   private int stage;
   private int ticks;
   private int boostStart;
   private long stateStartedAtNanos;
   private boolean boosted;
   private float movementYaw;
   private Module suspendedSpeed;

   public RewoundFly(Fly owner) {
      this.owner = owner;

      for (Setting setting : this.settings) {
         owner.registerSetting(setting);
      }
   }

   public void visible(boolean visible) {
      for (Setting setting : this.settings) {
         setting.setVisible(visible, this.owner);
      }
   }

   public void enable() {
      this.horizontal = 0.0;
      this.stage = this.ticks = 0;
      this.boosted = false;
      this.stateStartedAtNanos = System.nanoTime();
      EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
      if (player != null) {
         this.movementYaw = player.rotationYaw;
         if (!RewoundMovement.moving()) {
            this.state = player.onGround ? RewoundFly.State.HOVER_RISE : RewoundFly.State.HOVER;
            if (this.state == RewoundFly.State.HOVER_RISE) {
               player.jump();
            }

            notice("Hover disabler: stay still until you are set back");
         } else if (!player.onGround) {
            this.state = RewoundFly.State.WAIT_LAND;
            this.suspendSpeed();
         } else {
            this.beginFlight();
         }
      }
   }

   public void disable() {
      RewoundMovement.stop();
      RewoundMovement.timer(1.0F);
      if (this.suspendedSpeed != null) {
         Module previous = this.suspendedSpeed;
         this.suspendedSpeed = null;
         previous.enable();
      }
   }

   public void motion(PreMotionEvent event) {
      RewoundMovement.timer(
         this.state == RewoundFly.State.FLY ? this.timer() : (this.state == RewoundFly.State.DROP ? (float)this.glideTimer.getInput() : 1.0F)
      );
      if (this.state == RewoundFly.State.FLY) {
         event.setOnGround(true);
      }
   }

   public void teleport() {
      if (this.state == RewoundFly.State.HOVER || this.state == RewoundFly.State.HOVER_RISE) {
         this.state = RewoundFly.State.FREE;
         this.stateStartedAtNanos = System.nanoTime();
         notice("Hover disabler active for 4.5 seconds");
      }
   }

   public void strafe(float yaw) {
      this.movementYaw = yaw;
   }

   public void move(PlayerMoveEvent event) {
      Minecraft mc = Minecraft.getMinecraft();
      EntityPlayerSP player = mc.thePlayer;
      if (player != null) {
         this.ticks++;
         switch (this.state) {
            case FLY:
               this.fly(event);
               break;
            case WAIT_LAND:
               if (player.onGround) {
                  this.beginFlight();
                  this.fly(event);
               } else if (player.posY < player.prevPosY - 3.0) {
                  this.state = RewoundFly.State.DROP;
                  notice("Drop Fly is activated");
               }
               break;
            case DROP:
               player.motionY = event.y = 0.0;
               RewoundMovement.horizontal(event, RewoundMovement.moving() ? this.dropSpeed.getInput() : 0.0, this.movementYaw);
               break;
            case HOVER_RISE:
               if (player.motionY <= 0.0) {
                  this.state = RewoundFly.State.HOVER;
                  this.stateStartedAtNanos = System.nanoTime();
                  freeze(event);
               }
               break;
            case HOVER:
               freeze(event);
               if (System.nanoTime() - this.stateStartedAtNanos >= 10000000000L) {
                  notice("Hover disabler failed: no set-back");
                  this.owner.disable();
               }
               break;
            case FREE:
               double rate = this.disablerSpeed.getInput();
               player.motionY = event.y = GameSettings.isKeyDown(mc.gameSettings.keyBindJump)
                  ? rate / 2.0
                  : (GameSettings.isKeyDown(mc.gameSettings.keyBindSneak) ? -rate / 2.0 : 0.0);
               RewoundMovement.horizontal(event, RewoundMovement.moving() ? rate : 0.0, this.movementYaw);
               if (System.nanoTime() - this.stateStartedAtNanos >= 4500000000L) {
                  notice("Hover disabler ended");
                  this.owner.disable();
               }
         }
      }
   }

   private void beginFlight() {
      EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
      this.state = RewoundFly.State.FLY;
      this.stage = 0;
      this.suspendSpeed();
      if (player.onGround && player.sendQueue != null) {
         float distance = 3.0F;
         if (player.isPotionActive(Potion.jump)) {
            distance += player.getActivePotionEffect(Potion.jump).getAmplifier() + 1;
         }

         float offset = 0.42F;
         int count = (int)Math.ceil(distance / offset);

         for (int i = 0; i < count; i++) {
            player.sendQueue.addToSendQueue(new C04PacketPlayerPosition(player.posX, player.posY + offset, player.posZ, false));
            player.sendQueue.addToSendQueue(new C04PacketPlayerPosition(player.posX, player.posY, player.posZ, false));
         }

         player.sendQueue.addToSendQueue(new C03PacketPlayer(true));
      }
   }

   private void fly(PlayerMoveEvent event) {
      EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
      double allowed = RewoundMovement.allowedDistance();
      switch (this.stage) {
         case 0:
            this.horizontal = allowed;
            if (player.onGround && player.motionY > 0.0) {
               player.motionY = event.y = -0.0784000015258789;
            }
            break;
         case 1:
            if (player.onGround) {
               player.motionY = event.y = 0.3999;
               this.horizontal = allowed * this.liftOff.getInput();
               this.boosted = true;
               this.boostStart = this.ticks;
            } else {
               this.glide(event);
            }
            break;
         case 2:
            if (this.boosted || this.alwaysBoost.isToggled()) {
               this.horizontal = this.speed.getInput();
            }

            this.glide(event);
            break;
         default:
            this.glide(event);
      }

      this.stage++;
      if (!this.alwaysBoost.isToggled() && (!RewoundMovement.moving() || player.isCollidedHorizontally)) {
         this.horizontal = Math.min(this.horizontal, allowed);
      }

      if (this.kickBypass.isToggled() && this.stage > 2 && this.ticks % 40 == 0) {
         player.motionY = 0.0;
         event.y = -0.04;
      }

      RewoundMovement.horizontal(event, RewoundMovement.moving() ? Math.max(this.horizontal, allowed) : 0.0, this.movementYaw);
   }

   private void suspendSpeed() {
      Module speed = ModuleManager.getModule(Speed.class);
      if (this.suspendedSpeed == null && speed != null && speed.isEnabled()) {
         speed.disable();
         this.suspendedSpeed = speed;
      }
   }

   private float timer() {
      return !this.boosted
         ? (float)(this.stage < 2 ? this.damageTimer.getInput() : this.glideTimer.getInput())
         : (float)((this.ticks - this.boostStart) * 50L < (long)this.boostDuration.getInput() ? this.boostTimer.getInput() : this.glideTimer.getInput());
   }

   private void glide(PlayerMoveEvent event) {
      if (this.alwaysBoost.isToggled()) {
         if (this.stage >= 2) {
            this.horizontal = this.speed.getInput();
         }
      } else {
         this.horizontal = this.horizontal - this.horizontal / this.friction.getInput();
      }

      Minecraft.getMinecraft().thePlayer.motionY = 0.0;
      event.y = -1.0E-6;
   }

   private static void freeze(PlayerMoveEvent event) {
      EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
      player.motionX = player.motionY = player.motionZ = 0.0;
      event.x = event.y = event.z = 0.0;
   }

   private static void notice(String text) {
      Utils.sendMessage("&bRewound Fly &7" + text);
   }

   private enum State {
      FLY,
      WAIT_LAND,
      DROP,
      HOVER_RISE,
      HOVER,
      FREE;
   }
}
