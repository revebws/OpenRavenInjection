package keystrokesmod.module.impl.combat;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import java.util.ArrayDeque;
import keystrokesmod.event.RunGameLoopEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorEntityOtherPlayerMP;
import keystrokesmod.mixin.impl.accessor.IAccessorKeyBinding;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.PacketUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemSword;
import net.minecraft.network.Packet;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Timer;
import net.minecraft.util.Vec3;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import net.minecraft.world.World;
import org.lwjgl.input.Mouse;

public class TimerRange extends Module {
   private static final String[] MODES = new String[]{"Regular", "Legit"};
   private final SliderSetting mode;
   private final SliderSetting minDistance;
   private final SliderSetting duration;
   private final SliderSetting durationLegit;
   private final SliderSetting cooldownSetting;
   private final ButtonSetting blockWhileFrozen;
   private final ButtonSetting requireMousePressed;
   private final ButtonSetting requireWeapon;
   private final ButtonSetting requireNotUsingItem;
   private final ArrayDeque<Packet<?>> held = new ArrayDeque<>();
   private EntityPlayer target;
   private double targetDistanceSquared;
   private World world;
   private int remaining;
   private boolean frozen;
   private boolean eligible;
   private boolean packetHold;
   private boolean useOwned;
   private float forward;
   private float lateral;
   private double freezeRemaining;
   private double cooldown;
   private double previousFrame;

   public TimerRange() {
      super("TimerRange", category.combat);
      this.registerSetting(this.mode = new SliderSetting("Mode", 0, MODES));
      this.registerSetting(this.minDistance = new SliderSetting("Minimum distance", " blocks", 2.7, 2.0, 2.9, 0.05));
      this.registerSetting(this.duration = new SliderSetting("Duration", "ms", 150.0, 50.0, 500.0, 50.0));
      this.registerSetting(this.durationLegit = new SliderSetting("Legit duration", "ms", 100.0, 50.0, 200.0, 50.0));
      this.registerSetting(this.cooldownSetting = new SliderSetting("Cooldown", "s", 2.0, 0.1, 5.0, 0.1));
      this.registerSetting(this.blockWhileFrozen = new ButtonSetting("Block while frozen", false));
      this.registerSetting(this.requireMousePressed = new ButtonSetting("Mouse pressed", false));
      this.registerSetting(this.requireWeapon = new ButtonSetting("Holding weapon", false));
      this.registerSetting(this.requireNotUsingItem = new ButtonSetting("Not using item", false));
   }

   @Override
   public void guiUpdate() {
      boolean regular = this.mode.getInput() == 0.0;
      this.duration.setVisible(regular, this);
      this.blockWhileFrozen.setVisible(regular, this);
      this.durationLegit.setVisible(!regular, this);
   }

   @Override
   public String getInfo() {
      return MODES[(int)this.mode.getInput()];
   }

   @Override
   public void onEnable() {
      this.previousFrame = 0.0;
      this.world = mc.theWorld;
   }

   @Override
   public void onDisable() {
      synchronized (this) {
         this.reset();
      }

      this.release();
   }

   public synchronized boolean frozenOrAdvancing() {
      return this.isEnabled() && (this.remaining > 0 || this.frozen);
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onSendPacket(SendPacketEvent event) {
      if (!event.isCanceled()) {
         synchronized (this) {
            if (!this.packetHold) {
               return;
            }

            this.held.add(event.getPacket());
         }

         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   public void onGameLoop(RunGameLoopEvent event) {
      double now = System.nanoTime() / 1.0E9;
      if (this.previousFrame == 0.0) {
         this.previousFrame = now;
      }

      if (Utils.nullCheck() && mc.theWorld == this.world) {
         double elapsed = now - this.previousFrame;
         if (!(elapsed < 0.002)) {
            boolean released;
            synchronized (this) {
               released = this.frame(elapsed);
            }

            if (released) {
               this.release();
            }

            this.previousFrame = now;
         }
      } else {
         synchronized (this) {
            this.reset();
            this.held.clear();
         }

         this.world = mc.theWorld;
         this.previousFrame = now;
      }
   }

   public void onMouseOver() {
      if (Utils.nullCheck()) {
         this.selectTarget();
         synchronized (this) {
            this.tick();
         }
      }
   }

   private boolean inputReady() {
      return Utils.nullCheck() && mc.inGameHasFocus && mc.currentScreen == null;
   }

   private boolean sword() {
      return mc.thePlayer != null && mc.thePlayer.getHeldItem() != null && mc.thePlayer.getHeldItem().getItem() instanceof ItemSword;
   }

   private Timer timer() {
      return ((IAccessorMinecraft)mc).getTimer();
   }

   private void beginFreeze() {
      this.timer().timerSpeed = 0.0F;
      this.frozen = true;
      if (this.mode.getInput() == 1.0) {
         this.packetHold = true;
      } else if (this.blockWhileFrozen.isToggled() && this.sword()) {
         KeyBinding key = mc.gameSettings.keyBindUseItem;
         ((IAccessorKeyBinding)key).setPressedState(true);
         KeyBinding.onTick(key.getKeyCode());
         this.useOwned = true;
      }
   }

   private boolean frame(double elapsed) {
      Timer timer = this.timer();
      boolean released = false;
      int selected = (int)this.mode.getInput();
      if (this.frozen) {
         this.freezeRemaining -= elapsed;
         if (this.freezeRemaining > 0.0) {
            timer.timerSpeed = 0.0F;
            return false;
         }

         timer.timerSpeed = 1.0F;
         released = this.packetHold;
         this.frozen = this.packetHold = false;
         if (selected != 1 && this.blockWhileFrozen.isToggled() && this.sword()) {
            ((IAccessorKeyBinding)mc.gameSettings.keyBindUseItem).setPressedState(false);
            this.useOwned = false;
         }

         if (selected == 1) {
            timer.elapsedPartialTicks = this.remaining;
         }
      }

      if (this.cooldown > 0.0) {
         this.cooldown -= elapsed;
         return released;
      }

      EntityPlayer current = this.target;
      if (this.eligible && this.inputReady() && current != null) {
         Vec3 velocity = new Vec3(mc.thePlayer.motionX, mc.thePlayer.motionY, mc.thePlayer.motionZ);
         Vec3 self = position(mc.thePlayer).addVector(0.0, 1.62, 0.0);
         Vec3 position = position(current);
         Vec3 desired = server(current);
         int targetTicks = interpolationTicks(current);
         float yaw = (float)(-Math.PI - mc.thePlayer.rotationYaw * (Math.PI / 180.0));
         float pitch = (float)(-mc.thePlayer.rotationPitch * (Math.PI / 180.0));
         float cosine = (float)Math.cos(yaw);
         float sine = (float)Math.sin(yaw);
         float pitchCos = (float)(-Math.cos(pitch));
         Vec3 direction = new Vec3(sine * pitchCos, (float)Math.sin(pitch), cosine * pitchCos);
         int steps = (int)((selected == 0 ? this.duration : this.durationLegit).getInput() / 50.0);

         for (int step = 1; step <= steps; step++) {
            double[] box = new double[]{
               position.xCoord - 0.4, position.yCoord - 0.1, position.zCoord - 0.4, position.xCoord + 0.4, position.yCoord + 1.9, position.zCoord + 0.4
            };
            if (ray(box, self, scale(direction, 3.0))) {
               double distance = squared(self, clamp(box, self));
               if (distance > 0.0) {
                  float radius = (float)this.minDistance.getInput();
                  if (radius * radius > distance) {
                     return released;
                  }

                  if (selected == 1) {
                     this.beginFreeze();
                  } else {
                     timer.elapsedPartialTicks = step;
                  }

                  this.remaining = step;
                  this.freezeRemaining = (step - timer.renderPartialTicks) * 0.05;
                  this.cooldown = this.cooldownSetting.getInput();
                  return released;
               }
            }

            velocity = velocity.add(movement(mc.thePlayer.rotationYaw, this.forward, this.lateral, mc.thePlayer.getAIMoveSpeed()));
            self = self.add(velocity);
            velocity = scale(velocity, 0.546);
            if (selected == 1) {
               double length = Math.hypot(velocity.xCoord, velocity.zCoord);
               Vec3 difference = self.subtract(desired);
               Vec3 change = scale(difference, length / Math.hypot(difference.xCoord, difference.zCoord));
               desired = desired.addVector(change.xCoord, 0.0, change.zCoord);
            }

            if (targetTicks > 0) {
               position = position.add(scale(desired.subtract(position), 1.0 / targetTicks));
               targetTicks--;
            }
         }

         return released;
      } else {
         return released;
      }
   }

   private void tick() {
      GameSettings keys = mc.gameSettings;
      EntityPlayer current = this.target;
      int selected = (int)this.mode.getInput();
      if (this.remaining > 0) {
         if ((--this.remaining | selected) == 0) {
            this.beginFreeze();
         }

         if (this.inputReady() && current != null) {
            MovingObjectPosition hit = mc.objectMouseOver;
            if (hit != null && hit.typeOfHit == MovingObjectType.ENTITY) {
               ((IAccessorMinecraft)mc).setLeftClickCounter(0);
               KeyBinding.onTick(keys.keyBindAttack.getKeyCode());
            }
         }
      } else {
         this.eligible = false;
         if (this.inputReady() && current != null && !(this.targetDistanceSquared < 3.0) && mc.thePlayer.onGround && current.hurtTime <= 1) {
            if (!this.requireMousePressed.isToggled() || Mouse.isButtonDown(keys.keyBindAttack.getKeyCode() == -99 ? 1 : 0)) {
               if (!this.requireWeapon.isToggled() || Utils.holdingWeapon()) {
                  if (!this.requireNotUsingItem.isToggled() || !mc.thePlayer.isUsingItem()) {
                     if (!(mc.thePlayer.motionY > 0.0) && !keys.keyBindJump.isKeyDown()) {
                        Vec3 self = position(mc.thePlayer).addVector(0.0, 1.62, 0.0);
                        Vec3 remote = server(current).addVector(0.0, 1.62, 0.0);
                        if (mc.theWorld.rayTraceBlocks(self, remote, false, true, true) == null) {
                           this.forward = keys.keyBindForward.isKeyDown() ? 1.0F : 0.0F;
                           if (keys.keyBindBack.isKeyDown()) {
                              this.forward--;
                           }

                           this.lateral = keys.keyBindLeft.isKeyDown() ? 1.0F : 0.0F;
                           if (keys.keyBindRight.isKeyDown()) {
                              this.lateral--;
                           }

                           this.eligible = this.forward > 0.0F;
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void selectTarget() {
      Vec3 eye = new Vec3(mc.thePlayer.posX, mc.thePlayer.posY + 1.62, mc.thePlayer.posZ);
      EntityPlayer chosen = null;
      MovingObjectPosition hit = mc.objectMouseOver;
      if (hit != null
         && hit.typeOfHit == MovingObjectType.ENTITY
         && hit.entityHit instanceof EntityOtherPlayerMP
         && hostile((EntityPlayer)hit.entityHit)
         && ((EntityPlayer)hit.entityHit).getHealth() > 0.0F) {
         chosen = (EntityPlayer)hit.entityHit;
      }

      if (chosen != null) {
         this.target = chosen;
         this.targetDistanceSquared = boxDistance(eye, chosen);
      } else {
         double best = 225.0;

         for (EntityPlayer player : mc.theWorld.playerEntities) {
            if (player != mc.thePlayer && hostile(player) && !(player.getHealth() <= 0.0F) && !player.isPlayerSleeping()) {
               double distance = boxDistance(eye, player);
               if (!(distance > best)) {
                  double x = player.posX - eye.xCoord;
                  double y = player.posY - eye.yCoord;
                  double z = player.posZ - eye.zCoord;
                  float angleYaw = (float)(Math.atan2(z, x) * 180.0 / Math.PI - 90.0);
                  float anglePitch = (float)(Math.atan2(y, Math.sqrt(x * x + z * z)) * -180.0 / Math.PI);
                  float yawDelta = wrap(angleYaw - mc.thePlayer.rotationYaw);
                  float pitchDelta = anglePitch - mc.thePlayer.rotationPitch;
                  if (!(yawDelta * yawDelta + pitchDelta + pitchDelta > 4900.0F)) {
                     best = distance;
                     chosen = player;
                  }
               }
            }
         }

         this.target = chosen;
         if (chosen != null) {
            this.targetDistanceSquared = best;
         }
      }
   }

   private static boolean hostile(EntityPlayer player) {
      return !Utils.isFriended(player) && !Utils.isTeammate(player) && !AntiBot.isBot(player);
   }

   private void release() {
      while (true) {
         Packet<?> packet;
         synchronized (this) {
            if (this.packetHold) {
               return;
            }

            packet = this.held.poll();
         }

         if (packet == null) {
            return;
         }

         PacketUtils.sendPacketNoEvent(packet);
      }
   }

   private void reset() {
      if (mc.thePlayer != null) {
         this.timer().timerSpeed = 1.0F;
      }

      if (this.useOwned && mc.gameSettings != null) {
         SprintReset.restore(mc.gameSettings.keyBindUseItem);
      }

      this.frozen = this.packetHold = this.eligible = this.useOwned = false;
      this.remaining = 0;
      this.forward = this.lateral = 0.0F;
      this.freezeRemaining = this.cooldown = 0.0;
      this.target = null;
   }

   private static Vec3 position(Entity entity) {
      return new Vec3(entity.posX, entity.posY, entity.posZ);
   }

   private static Vec3 server(Entity entity) {
      if (!(entity instanceof EntityOtherPlayerMP)) {
         return position(entity);
      }

      IAccessorEntityOtherPlayerMP other = (IAccessorEntityOtherPlayerMP)entity;
      return new Vec3(other.getOtherPlayerMPX(), other.getOtherPlayerMPY(), other.getOtherPlayerMPZ());
   }

   private static int interpolationTicks(Entity entity) {
      return entity instanceof EntityOtherPlayerMP ? ((IAccessorEntityOtherPlayerMP)entity).getOtherPlayerMPPosRotationIncrements() : 0;
   }

   private static double boxDistance(Vec3 eye, Entity entity) {
      AxisAlignedBB box = entity.getEntityBoundingBox().expand(0.1, 0.1, 0.1);
      double x = clamp(box.minX, box.maxX, eye.xCoord) - eye.xCoord;
      double y = clamp(box.minY, box.maxY, eye.yCoord) - eye.yCoord;
      double z = clamp(box.minZ, box.maxZ, eye.zCoord) - eye.zCoord;
      return z * z + (x * x + y * y);
   }

   private static float wrap(float angle) {
      float result = angle % 360.0F;
      if (result >= 180.0F) {
         result -= 360.0F;
      } else if (result < -180.0F) {
         result += 360.0F;
      }

      return result;
   }

   private static double clamp(double low, double high, double value) {
      return value < low ? low : Math.min(high, value);
   }

   private static Vec3 clamp(double[] box, Vec3 point) {
      return new Vec3(clamp(box[0], box[3], point.xCoord), clamp(box[1], box[4], point.yCoord), clamp(box[2], box[5], point.zCoord));
   }

   private static double squared(Vec3 a, Vec3 b) {
      double x = a.xCoord - b.xCoord;
      double y = a.yCoord - b.yCoord;
      double z = a.zCoord - b.zCoord;
      return z * z + (x * x + y * y);
   }

   private static Vec3 scale(Vec3 value, double factor) {
      return new Vec3(value.xCoord * factor, value.yCoord * factor, value.zCoord * factor);
   }

   private static Vec3 movement(float yaw, float forward, float sideways, float speed) {
      float f = forward * 0.98F;
      float s = sideways * 0.98F;
      float squared = s * s + f * f;
      if (squared < 1.0E-4F) {
         return new Vec3(0.0, 0.0, 0.0);
      }

      float length = Math.max(1.0F, (float)Math.sqrt(squared));
      float factor = speed * Float.intBitsToFloat(1065353213) / length;
      s *= factor;
      f *= factor;
      float angle = (float)(yaw * Math.PI / 180.0);
      float sin = (float)Math.sin(angle);
      float cos = (float)Math.cos(angle);
      return new Vec3(s * cos - f * sin, 0.0, f * cos + s * sin);
   }

   private static double f(double x) {
      return (float)x;
   }

   private static double min(double x, double y) {
      return x < y ? x : y;
   }

   private static double max(double x, double y) {
      return x > y ? x : y;
   }

   private static double minRight(double x, double y) {
      return Double.isNaN(y) ? x : min(x, y);
   }

   private static double maxRight(double x, double y) {
      return Double.isNaN(y) ? x : max(x, y);
   }

   private static boolean ray(double[] box, Vec3 origin, Vec3 ray) {
      double x0 = f((box[0] - origin.xCoord) * (1.0 / ray.xCoord));
      double x1 = f((box[3] - origin.xCoord) * (1.0 / ray.xCoord));
      double enterX = f(min(max(x0, 0.0), max(x1, 0.0)));
      double exitX = f(max(min(x0, Double.POSITIVE_INFINITY), min(x1, Double.POSITIVE_INFINITY)));
      double y0 = f((box[1] - origin.yCoord) * (1.0 / ray.yCoord));
      double y1 = f((box[4] - origin.yCoord) * (1.0 / ray.yCoord));
      double enterY = f(min(max(y0, enterX), max(y1, enterX)));
      double exitY = f(max(min(y0, exitX), min(y1, exitX)));
      double z0 = f((box[2] - origin.zCoord) * (1.0 / ray.zCoord));
      double z1 = f((box[5] - origin.zCoord) * (1.0 / ray.zCoord));
      float entry = (float)minRight(maxRight(enterY, z1), maxRight(enterY, z0));
      float exit = (float)maxRight(minRight(exitY, z1), minRight(exitY, z0));
      return entry < exit && entry <= 1.0F;
   }
}
