package keystrokesmod.module.impl.combat.velocity;

import keystrokesmod.module.impl.combat.Velocity;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.IMinecraftInstance;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.astralis.IncomingPacketBuffer;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.network.play.server.S40PacketDisconnect;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import org.lwjgl.input.Mouse;

public final class HardResetVelocity implements IMinecraftInstance {
   private final Velocity owner;
   private final SliderSetting distance;
   private final SliderSetting maxDelay;
   private final SliderSetting delayChance;
   private final ButtonSetting delay;
   private final ButtonSetting inAir;
   private final ButtonSetting lookingAtPlayer;
   private final ButtonSetting requireLeftMouse;
   private final IncomingPacketBuffer<Packet<?>> incoming = new IncomingPacketBuffer<>();
   private HardResetVelocity.Context context;
   private boolean holding;
   private boolean delayApplied;
   private boolean resetPending;
   private boolean forwardHeld;
   private long holdUntil;
   private long resetAt;
   private long forwardUntil;
   private double knockbackSpeed;

   public HardResetVelocity(Velocity owner) {
      this.owner = owner;
      owner.registerSetting(this.distance = new SliderSetting("Distance to target", 5.3, 3.0, 12.0, 0.1));
      owner.registerSetting(this.delay = new ButtonSetting("Delay", true));
      owner.registerSetting(this.maxDelay = new SliderSetting("Maximum delay", "ms", 200.0, 50.0, 1000.0, 10.0));
      owner.registerSetting(this.delayChance = new SliderSetting("Delay chance", "%", 100.0, 0.0, 100.0, 1.0));
      owner.registerSetting(this.inAir = new ButtonSetting("In air", true));
      owner.registerSetting(this.lookingAtPlayer = new ButtonSetting("Looking at player", true));
      owner.registerSetting(this.requireLeftMouse = new ButtonSetting("Require left mouse", true));
   }

   public void guiUpdate(boolean visible) {
      boolean delayed = visible && this.delay.isToggled();
      this.distance.setVisible(visible, this.owner);
      this.delay.setVisible(visible, this.owner);
      this.maxDelay.setVisible(delayed, this.owner);
      this.delayChance.setVisible(delayed, this.owner);
      this.inAir.setVisible(delayed, this.owner);
      this.lookingAtPlayer.setVisible(delayed, this.owner);
      this.requireLeftMouse.setVisible(delayed, this.owner);
   }

   public boolean holding() {
      return this.holding;
   }

   public boolean delaySetting(ButtonSetting setting) {
      return setting == this.delay;
   }

   private boolean session() {
      if (this.context != null && !this.context.valid()) {
         this.discard();
      }

      if (this.context == null) {
         if (mc.thePlayer == null || mc.theWorld == null || mc.getNetHandler() == null || !mc.getNetHandler().getNetworkManager().isChannelOpen()) {
            return false;
         }

         this.context = new HardResetVelocity.Context(mc.thePlayer, mc.theWorld, mc.getNetHandler().getNetworkManager());
      }

      if (this.context.player().isDead) {
         this.release();
         this.resetPending = false;
         return false;
      } else {
         return true;
      }
   }

   public boolean receive(Packet<?> packet, Runnable apply) {
      if (packet instanceof S01PacketJoinGame || packet instanceof S07PacketRespawn || packet instanceof S40PacketDisconnect) {
         this.discard();
         return false;
      } else if (!this.session()) {
         return false;
      } else {
         HardResetVelocity.Context expected = this.context;
         Runnable guarded = () -> {
            if (expected.valid()) {
               apply.run();
            }
         };
         if (packet instanceof S08PacketPlayerPosLook) {
            this.resetPending = false;
            this.release();
            return false;
         } else if (this.incoming.offer(packet, guarded)) {
            return true;
         } else {
            EntityPlayerSP player = this.context.player();
            if (!(packet instanceof S12PacketEntityVelocity velocity && velocity.getEntityID() == player.getEntityId())) {
               return false;
            } else if (this.owner.hardResetConditionsMet() && this.target() != null) {
               double x = velocity.getMotionX() / 8000.0;
               double z = velocity.getMotionZ() / 8000.0;
               long now = System.currentTimeMillis();
               if (!this.delay.isToggled()) {
                  this.schedule(Math.sqrt(x * x + z * z), now);
                  return false;
               } else {
                  this.delayApplied = this.delayConditionsFailure() == null
                     && (this.delayChance.getInput() >= 100.0 || Math.random() * 100.0 < this.delayChance.getInput());
                  this.schedule(Math.sqrt(x * x + z * z), now + Math.max(0L, (long)this.maxDelay.getInput() - 50L));
                  this.incoming.request(this, 0, held -> !this.ownHurt(held));
                  this.holding = true;
                  this.holdUntil = now + (this.delayApplied ? (long)this.maxDelay.getInput() : 50L) + 50L;
                  return this.incoming.offer(packet, guarded);
               }
            } else {
               return false;
            }
         }
      }
   }

   public void clientTick() {
      if (this.session()) {
         if (this.holding) {
            if (this.target() == null) {
               this.resetPending = false;
               this.release();
            } else if (this.delayApplied && this.delayConditionsFailure() != null) {
               this.resetPending = false;
               this.release();
            } else if (System.currentTimeMillis() >= this.holdUntil) {
               this.release();
            }
         }
      }
   }

   public void preUpdate() {
      EntityPlayerSP player = mc.thePlayer;
      if (player != null) {
         long now = System.currentTimeMillis();
         if (this.resetPending && now >= this.resetAt) {
            this.resetPending = false;
            if (this.target() != null && this.owner.hardResetBodyClear(player)) {
               this.owner.pressHardResetJump();
               this.holdForward(now + forwardHoldMillis(this.knockbackSpeed));
            }
         }
      }
   }

   public void postMotion() {
      KeyBinding forward = mc.gameSettings.keyBindForward;
      if (this.forwardHeld && System.currentTimeMillis() >= this.forwardUntil) {
         KeyBinding.setKeyBindState(forward.getKeyCode(), Utils.isBindDown(forward.getKeyCode()));
         this.forwardHeld = false;
      }
   }

   private void schedule(double speed, long at) {
      this.resetPending = true;
      this.resetAt = at;
      this.knockbackSpeed = speed;
   }

   private void holdForward(long until) {
      KeyBinding forward = mc.gameSettings.keyBindForward;
      this.forwardUntil = Math.max(this.forwardUntil, until);
      if (forward.getKeyCode() != 0 && !forward.isKeyDown()) {
         KeyBinding.setKeyBindState(forward.getKeyCode(), true);
         this.forwardHeld = true;
      }
   }

   private boolean ownHurt(Packet<?> packet) {
      return packet instanceof S19PacketEntityStatus status
         && status.getOpCode() == 2
         && this.context != null
         && status.getEntity(this.context.world()) == this.context.player();
   }

   private static long forwardHoldMillis(double speed) {
      if (speed <= 0.45) {
         return 180L;
      } else {
         return speed >= 0.75 ? 360L : 180L + Math.round(180.0 * (speed - 0.45) / 0.3);
      }
   }

   private EntityPlayer target() {
      EntityPlayerSP player = mc.thePlayer;
      if (player != null && mc.theWorld != null) {
         double range = this.distance.getInput() * this.distance.getInput();
         EntityPlayer best = null;
         double bestDistance = range;

         for (EntityPlayer other : mc.theWorld.playerEntities) {
            if (other != player && !other.isDead && !(other.getHealth() <= 0.0F) && !AntiBot.isBot(other) && !Utils.isFriended(other)) {
               double squared = player.getDistanceSqToEntity(other);
               if (squared <= bestDistance) {
                  best = other;
                  bestDistance = squared;
               }
            }
         }

         return best;
      } else {
         return null;
      }
   }

   private String delayConditionsFailure() {
      if (this.inAir.isToggled() && mc.thePlayer.onGround) {
         return "not in air";
      }

      if (this.lookingAtPlayer.isToggled()) {
         MovingObjectPosition hit = mc.objectMouseOver;
         if (hit == null
            || hit.typeOfHit != MovingObjectType.ENTITY
            || !(hit.entityHit instanceof EntityPlayer)
            || mc.thePlayer.getDistanceSqToEntity(hit.entityHit) > this.distance.getInput() * this.distance.getInput()) {
            return "not looking at player";
         }
      }

      return this.requireLeftMouse.isToggled() && !Mouse.isButtonDown(0) ? "left mouse not held" : null;
   }

   private void release() {
      this.holding = false;
      this.delayApplied = false;
      this.incoming.release(this);
   }

   private void discard() {
      this.holding = this.delayApplied = this.resetPending = false;
      this.context = null;
      this.incoming.discard();
   }

   public void disable() {
      if (this.context != null && this.context.valid()) {
         this.release();
      }

      this.discard();
      if (this.forwardHeld) {
         KeyBinding forward = mc.gameSettings.keyBindForward;
         KeyBinding.setKeyBindState(forward.getKeyCode(), Utils.isBindDown(forward.getKeyCode()));
         this.forwardHeld = false;
      }

      this.forwardUntil = 0L;
   }

   private record Context(EntityPlayerSP player, WorldClient world, NetworkManager connection) {
      boolean valid() {
         return IMinecraftInstance.mc.thePlayer == this.player
            && IMinecraftInstance.mc.theWorld == this.world
            && IMinecraftInstance.mc.getNetHandler() != null
            && IMinecraftInstance.mc.getNetHandler().getNetworkManager() == this.connection
            && this.connection.isChannelOpen();
      }
   }
}
