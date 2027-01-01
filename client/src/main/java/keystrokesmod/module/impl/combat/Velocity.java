package keystrokesmod.module.impl.combat;

import com.google.gson.JsonObject;
import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.LivingEvent.LivingUpdateEvent;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.FutureTask;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.event.JumpEvent;
import keystrokesmod.event.PostMotionEvent;
import keystrokesmod.event.PostSetSliderEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.PrePlayerInteractEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.combat.velocity.HardResetVelocity;
import keystrokesmod.module.impl.combat.velocity.HypixelVelocity;
import keystrokesmod.module.impl.movement.LongJump;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C02PacketUseEntity.Action;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.potion.Potion;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Util;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.input.Keyboard;

public class Velocity extends Module {
   private static final Logger logger = LogManager.getLogger(Velocity.class);
   private static final int NORMAL = 0;
   private static final int HYPIXEL = 1;
   private static final int JUMP = 2;
   private static final int HARD_RESET = 3;
   private static final int[] LEGACY_MODES = new int[]{0, 1, 2, 1, 3, 1, 1, 1, 1};
   private static final String[] LEGACY_HYPIXEL_NAMES = new String[]{
      "Hypixel B", "Hypixel A", "HypixelA", "Watchdog A", "Watchdog 2", "Watchdog2", "watchdogtest5", "watchdogtest", "Delayed Jump"
   };
   private final SliderSetting mode;
   private final HypixelVelocity hypixel;
   private final HardResetVelocity hardReset;
   private int previousMode;
   public static SliderSetting horizontal;
   public static SliderSetting vertical;
   private SliderSetting chance;
   private ButtonSetting attackOnPost;
   private ButtonSetting onlyWhileTargeting;
   private ButtonSetting disableS;
   private final SliderSetting jumpChance;
   private final ButtonSetting requireMouseDown;
   private final ButtonSetting requireMovingForward;
   private final ButtonSetting requireAim;
   private final ButtonSetting followSilentRotation;
   private EntityPlayerSP jumpPlayer;
   private WorldClient jumpWorld;
   private int pressedJumpKey;
   private int lastJumpHurtTime;
   private float lastJumpFallDistance;
   private boolean ignoreNextJump;
   private boolean jumpDirectionPending;
   private final Queue<Runnable> postAttackActions = new ArrayDeque<>();
   private NetworkManager postAttackConnection;
   private WorldClient postAttackWorld;
   private EntityPlayerSP postAttackPlayer;
   private double postAttackMultiplierX = 1.0;
   private double postAttackMultiplierZ = 1.0;
   private boolean inClientTick;
   private boolean finishingPostAttacks;
   private boolean replayingPostAttacks;
   public boolean disable;

   public Velocity() {
      super("Velocity", category.combat, 0);
      this.registerSetting(this.mode = new SliderSetting("Mode", 0, new String[]{"Normal", "Hypixel", "Jump", "Hard Reset"}) {
         @Override
         public boolean setSelectedOption(String option) {
            for (String legacy : Velocity.LEGACY_HYPIXEL_NAMES) {
               if (legacy.equalsIgnoreCase(option)) {
                  option = "Hypixel";
               }
            }

            return super.setSelectedOption(option);
         }

         @Override
         public void loadProfile(JsonObject data) {
            this.setValue(0.0);
            super.loadProfile(data);
            if (data.has("Mode") && data.get("Mode").isJsonPrimitive() && data.getAsJsonPrimitive("Mode").isNumber()) {
               int saved = (int)data.getAsJsonPrimitive("Mode").getAsDouble();
               this.setValue(saved >= 0 && saved < Velocity.LEGACY_MODES.length ? Velocity.LEGACY_MODES[saved] : 0.0);
            }
         }
      });
      this.registerSetting(horizontal = new SliderSetting("Horizontal", "%", 90.0, 0.0, 100.0, 1.0));
      this.registerSetting(vertical = new SliderSetting("Vertical", "%", 100.0, 0.0, 100.0, 1.0));
      this.registerSetting(this.chance = new SliderSetting("Chance", "%", 100.0, 0.0, 100.0, 1.0));
      this.registerSetting(this.attackOnPost = new ButtonSetting("Attack on post", false));
      this.registerSetting(this.onlyWhileTargeting = new ButtonSetting("Only while targeting", false));
      this.registerSetting(this.disableS = new ButtonSetting("Disable while holding S", false));
      this.registerSetting(this.jumpChance = new SliderSetting("Jump chance", "%", 80.0, 0.0, 100.0, 1.0));
      this.registerSetting(this.requireMouseDown = new ButtonSetting("Require mouse down", false));
      this.registerSetting(this.requireMovingForward = new ButtonSetting("Require moving forward", true));
      this.registerSetting(this.requireAim = new ButtonSetting("Require aim", true));
      this.registerSetting(this.followSilentRotation = new ButtonSetting("Follow silent rotation", false) {
         @Override
         public void loadProfile(JsonObject data) {
            this.setEnabled(false);
            super.loadProfile(data);
         }
      });
      this.hypixel = new HypixelVelocity(this);
      this.hardReset = new HardResetVelocity(this);
      this.liteModule = true;
      this.closetModule = true;
      this.guiUpdate();
   }

   @Override
   public String getInfo() {
      if (this.mode.getInput() == 1.0) {
         return "Hypixel";
      } else if (this.mode.getInput() == 2.0) {
         return "Jump";
      } else {
         return this.mode.getInput() == 3.0 ? "Hard" : (int)horizontal.getInput() + "% " + (int)vertical.getInput() + "%";
      }
   }

   @Override
   public void guiUpdate() {
      int selected = (int)this.mode.getInput();
      boolean normal = selected == 0;
      boolean jump = selected == 2;
      horizontal.setVisible(normal, this);
      vertical.setVisible(normal, this);
      this.chance.setVisible(normal, this);
      this.attackOnPost.setVisible(normal, this);
      this.onlyWhileTargeting.setVisible(normal, this);
      this.disableS.setVisible(normal, this);
      this.hypixel.guiUpdate(selected == 1);
      boolean reset = selected == 3;
      this.hardReset.guiUpdate(reset);
      this.jumpChance.setVisible(jump || reset, this);
      this.requireMouseDown.setVisible(jump || reset, this);
      this.requireMovingForward.setVisible(jump, this);
      this.requireAim.setVisible(jump || reset, this);
      this.followSilentRotation.setVisible(jump, this);
   }

   public boolean deferIncomingPacket(Packet<?> packet, Runnable apply) {
      if (!mc.isCallingFromMinecraftThread()) {
         return false;
      }

      this.syncMode();
      return this.usesHardResetMode() ? this.hardReset.receive(packet, apply) : this.usesHypixelMode() && this.hypixel.receive(packet, apply);
   }

   public boolean usesHypixelMode() {
      return this.isEnabled() && this.mode.getInput() == 1.0;
   }

   public boolean usesHardResetMode() {
      return this.isEnabled() && this.mode.getInput() == 3.0;
   }

   public boolean isHardResetHolding() {
      return this.usesHardResetMode() && this.hardReset.holding();
   }

   public boolean forcesAttackSlowdown() {
      return this.hypixel.forcesAttackSlowdown();
   }

   public boolean reduceAttackedThisTick() {
      return this.usesHypixelMode() && this.hypixel.reduceAttackedThisTick();
   }

   public void recordMovementPacket(Packet<?> packet, boolean flag) {
      this.hypixel.recordOutgoing(packet, flag);
   }

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void onHypixelInteract(PrePlayerInteractEvent event) {
      if (this.usesHypixelMode()) {
         this.hypixel.beforeInteract();
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onHypixelRotation(ClientRotationEvent event) {
      if (this.usesHypixelMode()) {
         this.hypixel.rotation(event);
      }
   }

   @SubscribeEvent
   public void onModeChange(PostSetSliderEvent event) {
      this.syncMode();
   }

   private void syncMode() {
      int current = (int)this.mode.getInput();
      if (current != this.previousMode) {
         this.onDisable();
         this.previousMode = current;
      }
   }

   @Override
   public void onEnable() {
      this.previousMode = (int)this.mode.getInput();
   }

   @SubscribeEvent
   public void onPostMotion(PostMotionEvent event) {
      this.releaseJumpInput();
      if (this.usesHypixelMode()) {
         this.hypixel.afterMotion();
      }

      this.hardReset.postMotion();
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onInput(PrePlayerInputEvent event) {
      if (this.mode.getInput() == 1.0) {
         this.hypixel.input(event);
      }
   }

   public void beginClientTick() {
      this.syncMode();
      if (this.usesHypixelMode()) {
         this.hypixel.beginClientTick();
      }

      if (this.usesHardResetMode()) {
         this.hardReset.clientTick();
      }

      if (this.inClientTick) {
         this.finishClientTick();
      }

      this.inClientTick = true;
   }

   public boolean deferOutgoingPacket(NetworkManager connection, Packet<?> packet, Runnable dispatch) {
      if (!this.replayingPostAttacks && mc.isCallingFromMinecraftThread() && mc.getNetHandler() != null && connection == mc.getNetHandler().getNetworkManager()
         )
       {
         if (!this.postAttackActions.isEmpty()) {
            if (this.isPostAttackContextValid() && this.postAttackConnection == connection) {
               this.postAttackActions.add(dispatch);
               return true;
            }

            this.clearPostAttacks();
         }

         if (this.inClientTick
            && !this.finishingPostAttacks
            && this.isEnabled()
            && (ModuleManager.autoblock == null || !ModuleManager.autoblock.isWatchdogActive() && !ModuleManager.autoblock.isSlinkyPacketActive())
            && packet instanceof C02PacketUseEntity
            && ((C02PacketUseEntity)packet).getAction() == Action.ATTACK
            && this.canAttackOnPost()
            && mc.thePlayer != null
            && !mc.thePlayer.isDead) {
            this.postAttackConnection = connection;
            this.postAttackWorld = mc.theWorld;
            this.postAttackPlayer = mc.thePlayer;
            this.postAttackActions.add(dispatch);
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static void applyAttackSlowdown(EntityPlayer player, double multiplierX, double multiplierZ) {
      Velocity velocity = ModuleManager.velocity;
      if (velocity != null) {
         velocity.recordAttackSlowdown(player, multiplierX, multiplierZ);
      }

      player.motionX *= multiplierX;
      player.motionZ *= multiplierZ;
   }

   private void recordAttackSlowdown(EntityPlayer player, double multiplierX, double multiplierZ) {
      if (mc.isCallingFromMinecraftThread()
         && !this.replayingPostAttacks
         && !this.postAttackActions.isEmpty()
         && player == this.postAttackPlayer
         && this.isPostAttackContextValid()) {
         this.postAttackMultiplierX *= multiplierX;
         this.postAttackMultiplierZ *= multiplierZ;
      }
   }

   public void onEntityVelocityApplied(S12PacketEntityVelocity packet) {
      if (mc.isCallingFromMinecraftThread()
         && !this.replayingPostAttacks
         && !this.postAttackActions.isEmpty()
         && this.isPostAttackContextValid()
         && packet.getEntityID() == this.postAttackPlayer.getEntityId()) {
         this.postAttackPlayer.motionX = this.postAttackPlayer.motionX * this.postAttackMultiplierX;
         this.postAttackPlayer.motionZ = this.postAttackPlayer.motionZ * this.postAttackMultiplierZ;
      }
   }

   public void finishClientTick() {
      this.inClientTick = false;
      this.releaseJumpInput();
      if (!this.finishingPostAttacks && !this.postAttackActions.isEmpty()) {
         this.finishingPostAttacks = true;

         try {
            Queue<FutureTask<?>> scheduledTasks = ((IAccessorMinecraft)mc).getScheduledTasks();
            FutureTask<?> task;
            synchronized (scheduledTasks) {
               while ((task = scheduledTasks.poll()) != null) {
                  Util.runTask(task, logger);
               }
            }

            this.replayingPostAttacks = true;

            Runnable dispatch;
            while (this.isPostAttackContextValid() && (dispatch = this.postAttackActions.poll()) != null) {
               dispatch.run();
            }
         } finally {
            this.clearPostAttacks();
            this.replayingPostAttacks = false;
            this.finishingPostAttacks = false;
         }
      }
   }

   @Override
   public void onDisable() {
      if (mc.isCallingFromMinecraftThread()) {
         this.finishMode();
      } else {
         mc.addScheduledTask(this::finishMode);
      }
   }

   private void finishMode() {
      this.finishClientTick();
      this.hypixel.disable();
      this.hardReset.disable();
      this.resetJumpState();
   }

   @Override
   public void guiButtonToggled(ButtonSetting setting) {
      if ((setting == this.attackOnPost || this.hypixel.isAttackOnPostSetting(setting)) && !setting.isToggled()) {
         this.finishClientTick();
      }

      if (this.hardReset.delaySetting(setting)) {
         if (!setting.isToggled()) {
            this.hardReset.disable();
         }

         this.guiUpdate();
      }
   }

   private boolean isPostAttackContextValid() {
      return this.postAttackPlayer != null
         && mc.theWorld == this.postAttackWorld
         && mc.thePlayer == this.postAttackPlayer
         && mc.getNetHandler() != null
         && mc.getNetHandler().getNetworkManager() == this.postAttackConnection
         && this.postAttackConnection.isChannelOpen()
         && !this.postAttackPlayer.isDead;
   }

   private void clearPostAttacks() {
      this.postAttackActions.clear();
      this.postAttackConnection = null;
      this.postAttackWorld = null;
      this.postAttackPlayer = null;
      this.postAttackMultiplierX = 1.0;
      this.postAttackMultiplierZ = 1.0;
   }

   public boolean allowsVelocityControl() {
      return Utils.nullCheck() && !LongJump.stopVelocity && !this.disable && (ModuleManager.antiKnockback == null || !ModuleManager.antiKnockback.isEnabled());
   }

   private boolean canAttackOnPost() {
      return this.mode.getInput() == 1.0
         ? this.hypixel.usesAttackOnPost() && this.allowsVelocityControl() && this.hypixel.canAttackOnPost()
         : this.attackOnPost.isToggled() && this.canModifyVelocity();
   }

   private boolean canModifyVelocity() {
      return this.mode.getInput() == 0.0
         && this.allowsVelocityControl()
         && (!this.onlyWhileTargeting.isToggled() || mc.objectMouseOver != null && mc.objectMouseOver.entityHit != null)
         && (!this.disableS.isToggled() || !Keyboard.isKeyDown(mc.gameSettings.keyBindBack.getKeyCode()));
   }

   @SubscribeEvent
   public void onLivingUpdate(LivingUpdateEvent ev) {
      if (this.canModifyVelocity()) {
         if (ev.entity != mc.thePlayer) {
            return;
         }

         if (mc.thePlayer.maxHurtTime <= 0 || mc.thePlayer.hurtTime != mc.thePlayer.maxHurtTime) {
            return;
         }

         if (this.chance.getInput() == 0.0) {
            return;
         }

         if (this.chance.getInput() != 100.0) {
            double ch = Math.random();
            if (ch >= this.chance.getInput() / 100.0) {
               return;
            }
         }

         if (horizontal.getInput() != 100.0) {
            mc.thePlayer.motionX = mc.thePlayer.motionX * (horizontal.getInput() / 100.0);
            mc.thePlayer.motionZ = mc.thePlayer.motionZ * (horizontal.getInput() / 100.0);
         }

         if (vertical.getInput() != 100.0) {
            mc.thePlayer.motionY = mc.thePlayer.motionY * (vertical.getInput() / 100.0);
         }
      }
   }

   @SubscribeEvent
   public void onPreUpdate(PreUpdateEvent event) {
      EntityPlayerSP player = mc.thePlayer;
      int selected = (int)this.mode.getInput();
      if (selected == 3 && player != null && mc.theWorld != null) {
         this.hardReset.preUpdate();
      } else if (selected == 2 && player != null && mc.theWorld != null) {
         if (this.jumpPlayer != player || this.jumpWorld != mc.theWorld) {
            this.resetJumpState();
            this.jumpPlayer = player;
            this.jumpWorld = mc.theWorld;
         }

         if (player.onGround && this.lastJumpFallDistance > 3.0F && !player.capabilities.allowFlying) {
            this.ignoreNextJump = true;
         }

         if (player.hurtTime > this.lastJumpHurtTime) {
            if (!this.ignoreNextJump && this.pressedJumpKey == 0 && player.onGround && this.jumpConditionsMet() && this.rollJumpChance()) {
               this.pressJumpInput();
            }

            this.ignoreNextJump = false;
         }

         this.lastJumpHurtTime = player.hurtTime;
         this.lastJumpFallDistance = player.fallDistance;
      }
   }

   private boolean rollJumpChance() {
      double probability = this.jumpChance.getInput();
      return probability == 100.0 || Utils.randomizeDouble(0.0, 100.0) < probability;
   }

   public boolean jumpConditionsMet() {
      return mc.thePlayer != null && this.canJump(mc.thePlayer);
   }

   private boolean canJump(EntityPlayerSP player) {
      if (!player.isBurning() && !player.isDead) {
         KillAura aura = activeRotationAura();
         MovingObjectPosition hit = mc.objectMouseOver;
         return (!this.requireMouseDown.isToggled() || mc.gameSettings.keyBindAttack.isKeyDown())
               && (!this.requireMovingForward.isToggled() || isMovingForward(player, aura))
               && (!this.requireAim.isToggled() || isAimingAtPlayer(hit, aura))
            ? !player.isPotionActive(Potion.jump)
               && !player.isPotionActive(Potion.poison)
               && !player.isPotionActive(Potion.wither)
               && (aura != null || Utils.inFov(Utils.getDirection(), 330.0F, RotationUtils.deltaAngle(player.motionX, player.motionZ)))
            : false;
      } else {
         return false;
      }
   }

   public boolean hardResetConditionsMet() {
      EntityPlayerSP player = mc.thePlayer;
      if (player == null || player.isDead || !this.hardResetBodyClear(player)) {
         return false;
      }

      if (this.requireMouseDown.isToggled() && !mc.gameSettings.keyBindAttack.isKeyDown()) {
         return false;
      }

      if (this.requireAim.isToggled()) {
         MovingObjectPosition hit = mc.objectMouseOver;
         if (!isLookingAtPlayer(hit)) {
            return false;
         }

         if (!Utils.inFov(Utils.getDirection(), 330.0F, RotationUtils.deltaAngle(player.motionX, player.motionZ))) {
            return false;
         }
      }

      double probability = this.jumpChance.getInput();
      return probability == 100.0 || Utils.randomizeDouble(0.0, 100.0) < probability;
   }

   public boolean hardResetBodyClear(EntityPlayerSP player) {
      return !player.isBurning() && !player.isPotionActive(Potion.jump) && !player.isPotionActive(Potion.poison) && !player.isPotionActive(Potion.wither);
   }

   public void pressHardResetJump() {
      this.pressJumpInput();
   }

   public static KillAura activeRotationAura() {
      KillAura aura = ModuleManager.killAura;
      return aura != null && aura.getRotationTarget() != null ? aura : null;
   }

   public static boolean isLookingAtPlayer(MovingObjectPosition hit) {
      return hit != null && hit.typeOfHit == MovingObjectType.ENTITY && hit.entityHit instanceof EntityPlayer;
   }

   public static boolean isAimingAtPlayer(MovingObjectPosition hit, KillAura aura) {
      return isLookingAtPlayer(hit) || aura != null && aura.isAimingAtRotationTarget();
   }

   public static boolean isMovingForward(EntityPlayerSP player, KillAura aura) {
      if (aura == null) {
         return mc.gameSettings.keyBindForward.isKeyDown();
      }

      float forward = (mc.gameSettings.keyBindForward.isKeyDown() ? 1 : 0) - (mc.gameSettings.keyBindBack.isKeyDown() ? 1 : 0);
      float strafe = (mc.gameSettings.keyBindLeft.isKeyDown() ? 1 : 0) - (mc.gameSettings.keyBindRight.isKeyDown() ? 1 : 0);
      if (forward == 0.0F && strafe == 0.0F) {
         return false;
      }

      float direction = (float)Math.toDegrees(RotationHelper.getDirection(player.rotationYaw, forward, strafe));
      return Math.abs(MathHelper.wrapAngleTo180_float(direction - aura.getRotationYaw())) < 89.9999F;
   }

   private void pressJumpInput() {
      KeyBinding jump = mc.gameSettings.keyBindJump;
      int key = jump.getKeyCode();
      if (key != 0 && !jump.isKeyDown()) {
         KeyBinding.setKeyBindState(key, true);
         this.pressedJumpKey = key;
         this.jumpDirectionPending = true;
      }
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onJump(JumpEvent event) {
      if (this.jumpDirectionPending && event.entity == mc.thePlayer && this.mode.getInput() == 2.0) {
         this.jumpDirectionPending = false;
         KillAura aura = activeRotationAura();
         if (aura != null) {
            event.setYaw(aura.getRotationYaw());
         } else if (this.followSilentRotation.isToggled() && event.applySprint()) {
            RotationHelper rotations = RotationHelper.get();
            Float yaw = rotations.getServerYaw();
            if (rotations.isActive() && yaw != null && Float.isFinite(yaw) && event.getYaw() != yaw) {
               event.setYaw(yaw);
            }
         }
      }
   }

   private void releaseJumpInput() {
      if (this.pressedJumpKey != 0) {
         KeyBinding.setKeyBindState(this.pressedJumpKey, Utils.isBindDown(this.pressedJumpKey));
         this.pressedJumpKey = 0;
      }

      this.jumpDirectionPending = false;
   }

   private void resetJumpState() {
      this.releaseJumpInput();
      this.jumpPlayer = null;
      this.jumpWorld = null;
      this.lastJumpHurtTime = 0;
      this.lastJumpFallDistance = 0.0F;
      this.ignoreNextJump = false;
   }
}
