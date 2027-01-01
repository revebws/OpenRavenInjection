package keystrokesmod.module.impl.movement.ncp;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import keystrokesmod.event.PlayerMoveEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.StrafeEvent;
import keystrokesmod.module.impl.movement.Fly;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.KeySetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.PacketUtils;
import keystrokesmod.utility.rewound.RewoundDamage;
import keystrokesmod.utility.rewound.RewoundMovement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.network.Packet;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

public final class OldNcpFly {
   private static final int DAMAGE_TIMEOUT = 20;
   private final Minecraft mc = Minecraft.getMinecraft();
   private final Fly owner;
   private final Consumer<Packet<?>> sender;
   private final BooleanSupplier boostInput;
   private final ButtonSetting boost = new ButtonSetting("Damage boost", true, "Old NCP boost");
   private final SliderSetting boostSpeed = new SliderSetting("Boost speed", " BPS", 20.0, 5.0, 40.0, 1.0);
   private final SliderSetting boostDuration = new SliderSetting("Boost duration", " ticks", 10.0, 1.0, 20.0, 1.0);
   private final KeySetting boostKey = new KeySetting("Boost key", 34);
   private final ButtonSetting autoReboost = new ButtonSetting("Auto reboost", false);
   private final SliderSetting boostCooldown = new SliderSetting("Boost cooldown", " ticks", 20.0, 10.0, 100.0, 1.0);
   private EntityPlayerSP player;
   private WorldClient world;
   private OldNcpFly.Phase phase = OldNcpFly.Phase.HOVER;
   private boolean boostEnabled;
   private boolean boostStarted;
   private boolean keyHeld;
   private boolean queued;
   private boolean failed;
   private int started;
   private int lastTick;
   private int lastHurt;
   private int lastRequest;
   private float lastHealth;
   private volatile boolean corrected;

   public OldNcpFly(Fly fly) {
      this(fly, PacketUtils::sendPacketNoEvent, null);
   }

   public OldNcpFly(Fly fly, Consumer<Packet<?>> consumer, BooleanSupplier booleanSupplier) {
      this.owner = fly;
      this.sender = consumer;
      this.boostInput = booleanSupplier == null ? this::hardwareBoostKey : booleanSupplier;
      fly.registerSetting(this.boost);
      fly.registerSetting(this.boostSpeed);
      fly.registerSetting(this.boostDuration);
      fly.registerSetting(this.boostKey);
      fly.registerSetting(this.autoReboost);
      fly.registerSetting(this.boostCooldown);
   }

   public void visible(boolean flag) {
      this.boost.setVisible(flag, this.owner);
      boolean flag2 = flag && this.boost.isToggled();
      this.boostSpeed.setVisible(flag2, this.owner);
      this.boostDuration.setVisible(flag2, this.owner);
      this.boostKey.setVisible(flag2, this.owner);
      this.autoReboost.setVisible(flag2, this.owner);
      this.boostCooldown.setVisible(flag2, this.owner);
   }

   public String info() {
      if (!this.boost.isToggled()) {
         return "Old NCP";
      } else if (this.phase == OldNcpFly.Phase.DAMAGE) {
         return "Old NCP (damage)";
      } else if (this.phase == OldNcpFly.Phase.BOOST) {
         return "Old NCP (boost)";
      } else if (this.player != null && this.player.getHealth() <= 1.0F) {
         return "Old NCP (low health)";
      } else if (this.failed) {
         return "Old NCP (no damage)";
      } else {
         return this.queued ? "Old NCP (cooldown)" : "Old NCP";
      }
   }

   public void enable() {
      this.player = this.mc.thePlayer;
      this.world = this.mc.theWorld;
      this.corrected = false;
      this.keyHeld = this.boostInput.getAsBoolean();
      if (this.player != null) {
         this.resetBoost();
      }
   }

   private void resetBoost() {
      this.boostEnabled = this.boost.isToggled();
      this.boostStarted = this.failed = false;
      this.phase = OldNcpFly.Phase.HOVER;
      this.queued = this.boostEnabled;
      this.started = this.lastTick = this.player.ticksExisted;
      this.lastRequest = this.player.ticksExisted - (int)this.boostCooldown.getInput();
      this.lastHurt = this.player.hurtTime;
      this.lastHealth = this.player.getHealth();
   }

   public void disable() {
      if (this.player != null && this.player == this.mc.thePlayer && this.world == this.mc.theWorld) {
         this.player.motionX = this.player.motionZ = 0.0;
      }

      this.player = null;
      this.world = null;
      this.phase = OldNcpFly.Phase.HOVER;
      this.boostStarted = this.queued = this.failed = this.keyHeld = this.corrected = false;
   }

   public void update() {
      if (this.ready() && !this.player.isDead && !(this.player.getHealth() <= 0.0F) && !this.player.isRiding() && this.player.ticksExisted >= this.lastTick) {
         this.lastTick = this.player.ticksExisted;
         if (this.boostEnabled != this.boost.isToggled()) {
            this.resetBoost();
         }

         boolean asBoolean = this.boostInput.getAsBoolean();
         boolean flag = asBoolean && !this.keyHeld;
         this.keyHeld = asBoolean;
         if (this.boost.isToggled()) {
            if (flag && this.mc.currentScreen == null) {
               this.queued = true;
               this.failed = false;
            }

            if (this.phase == OldNcpFly.Phase.DAMAGE) {
               boolean flag2 = this.player.hurtTime > this.lastHurt || this.player.getHealth() < this.lastHealth;
               this.lastHurt = this.player.hurtTime;
               this.lastHealth = this.player.getHealth();
               if (flag2) {
                  this.phase = OldNcpFly.Phase.BOOST;
                  this.boostStarted = false;
                  this.started = this.player.ticksExisted;
               } else if (this.player.ticksExisted - this.started >= 20) {
                  this.phase = OldNcpFly.Phase.HOVER;
                  this.failed = true;
               }
            } else if (this.phase == OldNcpFly.Phase.BOOST && this.boostStarted && this.player.ticksExisted - this.started >= this.boostDuration.getInput()) {
               this.phase = OldNcpFly.Phase.HOVER;
            }

            if (this.autoReboost.isToggled() && !this.failed && this.phase == OldNcpFly.Phase.HOVER && this.player.getHealth() > 1.0F) {
               this.queued = true;
            }

            if (this.queued
               && this.phase == OldNcpFly.Phase.HOVER
               && this.player.hurtTime == 0
               && this.player.ticksExisted - this.lastRequest >= this.boostCooldown.getInput()) {
               this.prepareDamage();
            }
         }
      } else {
         this.owner.disable();
      }
   }

   private void prepareDamage() {
      this.queued = false;
      if (!(this.player.getHealth() <= 1.0F)) {
         this.lastRequest = this.started = this.player.ticksExisted;
         this.lastHurt = this.player.hurtTime;
         this.lastHealth = this.player.getHealth();
         this.boostStarted = this.failed = false;
         this.phase = OldNcpFly.Phase.DAMAGE;
         if (!RewoundDamage.prepare(this.player, this.sender)) {
            this.phase = OldNcpFly.Phase.HOVER;
            this.failed = true;
         }
      }
   }

   private boolean hardwareBoostKey() {
      int key = this.boostKey.getKey();
      if (key == 0) {
         return false;
      } else {
         return key >= 1000 ? Mouse.isCreated() && this.boostKey.isPressed() : key > 0 && key < 256 && Keyboard.isCreated() && this.boostKey.isPressed();
      }
   }

   private boolean hovering() {
      return !this.boost.isToggled() || this.phase != OldNcpFly.Phase.DAMAGE;
   }

   private boolean boosting() {
      return this.boost.isToggled() && this.phase == OldNcpFly.Phase.BOOST;
   }

   private double boostVelocity() {
      if (!this.boostStarted) {
         this.started = this.player.ticksExisted;
         this.boostStarted = true;
      }

      double amount = RewoundMovement.allowedDistance();
      double amount2 = Math.max(0.0, 1.0 - (this.player.ticksExisted - this.started) / this.boostDuration.getInput());
      return amount + (this.boostSpeed.getInput() / 20.0 - amount) * amount2 * amount2;
   }

   public void move(PlayerMoveEvent playerMoveEvent) {
      if (this.ready() && this.hovering()) {
         this.player.motionY = playerMoveEvent.y = 0.0;
         if (this.boosting()) {
            double amount = Math.hypot(playerMoveEvent.x, playerMoveEvent.z);
            if (RewoundMovement.moving() && Double.isFinite(amount) && amount > 1.0E-8) {
               double amount2 = this.boostVelocity();
               playerMoveEvent.x = playerMoveEvent.x / amount * amount2;
               playerMoveEvent.z = playerMoveEvent.z / amount * amount2;
            } else {
               playerMoveEvent.x = playerMoveEvent.z = 0.0;
            }

            this.player.motionX = playerMoveEvent.x;
            this.player.motionZ = playerMoveEvent.z;
         }
      }
   }

   public void motion(PreMotionEvent preMotionEvent) {
      if (this.ready() && this.hovering()) {
         double amount = ThreadLocalRandom.current().nextDouble(1.0E-10, 1.0E-5);
         preMotionEvent.setPosY(preMotionEvent.getPosY() + 1.0E-5 + ((this.player.ticksExisted & 1) == 0 ? amount : -amount));
         this.player.motionY = 0.0;
      }
   }

   public void strafe(StrafeEvent strafeEvent) {
      if (this.ready() && this.hovering()) {
         if (this.boosting()) {
            RewoundMovement.strafe(strafeEvent, this.boostVelocity(), 0.0);
         } else {
            RewoundMovement.strafe(strafeEvent, RewoundMovement.allowedDistance(), ThreadLocalRandom.current().nextDouble() / 2000.0);
         }
      }
   }

   public void teleport() {
      this.corrected = true;
   }

   private boolean ready() {
      return this.player != null && this.world != null && this.player == this.mc.thePlayer && this.world == this.mc.theWorld && !this.corrected;
   }

   private enum Phase {
      DAMAGE,
      BOOST,
      HOVER;
   }
}
