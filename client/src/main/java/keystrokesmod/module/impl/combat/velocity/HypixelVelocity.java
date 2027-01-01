package keystrokesmod.module.impl.combat.velocity;

import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Queue;
import java.util.Set;
import java.util.WeakHashMap;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorEntityPlayerSP;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.combat.KillAura;
import keystrokesmod.module.impl.combat.Velocity;
import keystrokesmod.module.impl.player.Scaffold;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.IMinecraftInstance;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.astralis.AstralisRotation;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemSword;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.client.C02PacketUseEntity.Action;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S02PacketChat;
import net.minecraft.network.play.server.S06PacketUpdateHealth;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S0BPacketAnimation;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.network.play.server.S29PacketSoundEffect;
import net.minecraft.network.play.server.S2EPacketCloseWindow;
import net.minecraft.network.play.server.S3EPacketTeams;
import net.minecraft.network.play.server.S40PacketDisconnect;
import net.minecraft.network.play.server.S42PacketCombatEvent;
import net.minecraft.network.play.server.S45PacketTitle;
import net.minecraft.network.play.server.S42PacketCombatEvent.Event;
import net.minecraft.network.play.server.S45PacketTitle.Type;
import net.minecraft.potion.Potion;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

public final class HypixelVelocity implements IMinecraftInstance {
   public static final int WINDOW_TICKS = 10;
   public static final int JUMP_TICKS = 2;
   public static final int INPUT_TICKS = 3;
   public static final int HOLD_LIMIT_TICKS = 20;
   private static final double MINIMUM_HORIZONTAL = 0.1;
   private static final int DEFAULT_DELAY_MS = 175;
   private static final int MAX_DELAY_MS = 400;
   private static final String LEGACY_DELAY_KEY = "hypixelb.Delay ticks";
   private static final int blockingHold = 3;
   private static final int blockingMemory = 10;
   private final Velocity owner;
   public final ButtonSetting hardReset;
   public final SliderSetting hardResetDelay;
   public final ButtonSetting notInWater;
   public final ButtonSetting notInLava;
   public final ButtonSetting notOnLadder;
   public final ButtonSetting onlyWhileTargeting;
   public final ButtonSetting lookingAtPlayer;
   public final ButtonSetting requireAim;
   public final ButtonSetting requireMouseDown;
   public final ButtonSetting requireMovingForward;
   public final ButtonSetting disableS;
   public final ButtonSetting attackOnPost;
   private final Queue<Runnable> held = new ArrayDeque<>();
   private HypixelVelocity.Context context;
   private EntityPlayerSP groundPlayer;
   private boolean sentGround;
   private final Set<Packet<?>> bufferedPackets = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
   private EntityPlayerSP actionPlayer;
   private boolean swordBlocked;
   private boolean inputSent;
   private int serverSlot = -1;
   private int blockingTicks;
   private boolean holding;
   private boolean reducing;
   private boolean inputWindow;
   private boolean forwardRequested;
   private boolean jumpForced;
   private boolean pendingRotation;
   private boolean attackedThisTick;
   private boolean reduceAttacked;
   private boolean forcingSlowdown;
   private int holdTicks = -1;
   private int knockbackTicks = -1;
   private int reduceTicks;
   private float originYaw;
   private float originPitch;

   public HypixelVelocity(Velocity owner) {
      this.owner = owner;
      this.hardReset = new ButtonSetting("Hard Reset", true) {
         @Override
         public String getProfileKey() {
            return "hypixelb.Hard Reset";
         }

         @Override
         public void loadProfile(JsonObject data) {
            this.setEnabled(true);
            if (data.has(this.getProfileKey())) {
               super.loadProfile(data);
            } else if (data.has("hypixelb.Delay ticks")) {
               this.setEnabled(HypixelVelocity.legacyDelayTicks(data) > 0);
            }
         }
      };
      this.hardResetDelay = new SliderSetting("Hard Reset Delay", "ms", 175.0, 0.0, 400.0, 1.0) {
         @Override
         public String getProfileKey() {
            return "hypixelb.Hard Reset Delay";
         }

         @Override
         public void loadProfile(JsonObject data) {
            this.setValue(175.0);
            if (data.has(this.getProfileKey())) {
               super.loadProfile(data);
            } else if (data.has("hypixelb.Delay ticks") && HypixelVelocity.legacyDelayTicks(data) > 0) {
               this.setValue(Math.min(400, HypixelVelocity.legacyDelayTicks(data) * 50));
            }
         }
      };
      this.notInWater = option("Not in Water", true);
      this.notInLava = option("Not in Lava", true);
      this.notOnLadder = option("Not on Ladder", true);
      this.onlyWhileTargeting = option("Only while targeting", false);
      this.lookingAtPlayer = option("Looking at player", false);
      this.requireAim = option("Require aim", false);
      this.requireMouseDown = option("Require mouse down", false);
      this.requireMovingForward = option("Require moving forward", false);
      this.disableS = option("Disable while holding S", false);
      this.attackOnPost = option("Attack on post", false);
      if (owner != null) {
         owner.registerSetting(this.hardReset);
         owner.registerSetting(this.hardResetDelay);
         owner.registerSetting(this.notInWater);
         owner.registerSetting(this.notInLava);
         owner.registerSetting(this.notOnLadder);
         owner.registerSetting(this.onlyWhileTargeting);
         owner.registerSetting(this.lookingAtPlayer);
         owner.registerSetting(this.requireAim);
         owner.registerSetting(this.requireMouseDown);
         owner.registerSetting(this.requireMovingForward);
         owner.registerSetting(this.disableS);
         owner.registerSetting(this.attackOnPost);
      }
   }

   public void guiUpdate(boolean visible) {
      if (this.owner != null) {
         this.hardReset.setVisible(visible, this.owner);
         this.hardResetDelay.setVisible(visible && this.hardReset.isToggled(), this.owner);
         this.notInWater.setVisible(visible, this.owner);
         this.notInLava.setVisible(visible, this.owner);
         this.notOnLadder.setVisible(visible, this.owner);
         this.onlyWhileTargeting.setVisible(visible, this.owner);
         this.lookingAtPlayer.setVisible(visible, this.owner);
         this.requireAim.setVisible(visible, this.owner);
         this.requireMouseDown.setVisible(visible, this.owner);
         this.requireMovingForward.setVisible(visible, this.owner);
         this.disableS.setVisible(visible, this.owner);
         this.attackOnPost.setVisible(visible, this.owner);
      }
   }

   private static ButtonSetting option(final String name, final boolean value) {
      return new ButtonSetting(name, value) {
         @Override
         public String getProfileKey() {
            return "hypixelb." + name;
         }

         @Override
         public void loadProfile(JsonObject data) {
            this.setEnabled(value);
            if (data.has(this.getProfileKey())) {
               super.loadProfile(data);
            }
         }
      };
   }

   public static boolean environmentAllows(boolean inWater, boolean inLava, boolean onLadder, boolean waterCheck, boolean lavaCheck, boolean ladderCheck) {
      return (!waterCheck || !inWater) && (!lavaCheck || !inLava) && (!ladderCheck || !onLadder);
   }

   public static boolean conditionsAllow(
      boolean onlyTargeting,
      boolean targeting,
      boolean requireLooking,
      boolean lookingAtPlayer,
      boolean requireAim,
      boolean aimedAtPlayer,
      boolean requireMouse,
      boolean mouseDown,
      boolean requireForward,
      boolean movingForward,
      boolean disableBack,
      boolean holdingBack
   ) {
      return (!onlyTargeting || targeting)
         && (!requireLooking || lookingAtPlayer)
         && (!requireAim || aimedAtPlayer)
         && (!requireMouse || mouseDown)
         && (!requireForward || movingForward)
         && (!disableBack || !holdingBack);
   }

   public boolean usesAttackOnPost() {
      return this.attackOnPost.isToggled();
   }

   public boolean isAttackOnPostSetting(ButtonSetting setting) {
      return setting == this.attackOnPost;
   }

   public boolean canAttackOnPost() {
      return mc.thePlayer != null && !lagGuarding() && this.eligible(mc.thePlayer);
   }

   public static int delayTicks(boolean enabled, double delayMs) {
      return enabled && delayMs > 0.0 ? (int)Math.ceil(delayMs / 50.0) : 0;
   }

   public int delayTicks() {
      return delayTicks(this.hardReset.isToggled(), this.hardResetDelay.getInput());
   }

   private static int legacyDelayTicks(JsonObject data) {
      try {
         return Math.max(0, (int)Math.round(data.get("hypixelb.Delay ticks").getAsDouble()));
      } catch (RuntimeException invalid) {
         return 0;
      }
   }

   public static int holdLimit(int index, boolean flag) {
      return flag ? Math.min(index, 3) : index;
   }

   private static boolean autoblocking() {
      return ModuleManager.autoblock != null && ModuleManager.autoblock.isActive();
   }

   private static boolean lagGuarding() {
      return ModuleManager.autoblock != null && ModuleManager.autoblock.isLagGuarding();
   }

   public static boolean isKnockback(int motionX, int motionY, int motionZ) {
      return motionY > 0 && Math.hypot(motionX, motionZ) / 8000.0 >= 0.1;
   }

   public static int reduceDuration(int motionX, int motionZ) {
      long ticks = Math.round(6.43153527E-4 * Math.hypot(motionX, motionZ) + 2.9419087136);
      return (int)Math.max(1L, Math.min(10L, ticks));
   }

   public static float originYaw(int motionX, int motionZ) {
      return (float)Math.toDegrees(Math.atan2(motionX, -motionZ));
   }

   public static boolean canAttackReduce(boolean reducing, boolean sprinting, boolean serverSprinting, boolean attackedThisTick) {
      return reducing && sprinting && serverSprinting && !attackedThisTick;
   }

   public static boolean shouldBypassDelay(Packet<?> packet, int localPlayerId) {
      return packet instanceof S06PacketUpdateHealth
         || packet instanceof S29PacketSoundEffect
         || packet instanceof S02PacketChat
         || packet instanceof S2EPacketCloseWindow
         || packet instanceof S3EPacketTeams
         || packet instanceof S42PacketCombatEvent && ((S42PacketCombatEvent)packet).eventType == Event.ENTITY_DIED
         || packet instanceof S45PacketTitle && (((S45PacketTitle)packet).getType() == Type.TITLE || ((S45PacketTitle)packet).getType() == Type.SUBTITLE)
         || packet instanceof S19PacketEntityStatus && ((S19PacketEntityStatus)packet).getOpCode() == 2
         || packet instanceof S0BPacketAnimation && ((S0BPacketAnimation)packet).getEntityID() != localPlayerId;
   }

   public boolean isHolding() {
      return this.holding;
   }

   public boolean isReducing() {
      return this.reducing;
   }

   public boolean isInputWindow() {
      return this.inputWindow;
   }

   public boolean isForwardRequested() {
      return this.forwardRequested;
   }

   public boolean isJumpForced() {
      return this.jumpForced;
   }

   public boolean hasPendingRotation() {
      return this.pendingRotation;
   }

   public int getKnockbackTicks() {
      return this.knockbackTicks;
   }

   public int getHoldTicks() {
      return this.holdTicks;
   }

   public int getReduceTicks() {
      return this.reduceTicks;
   }

   public int getHeldPackets() {
      return this.held.size();
   }

   public float getOriginYaw() {
      return this.originYaw;
   }

   public boolean forcesAttackSlowdown() {
      return this.forcingSlowdown;
   }

   private boolean session() {
      if (this.context != null && !this.context.valid()) {
         this.held.clear();
         this.reset();
         this.context = null;
      }

      if (this.context == null) {
         if (mc.thePlayer == null || mc.theWorld == null || mc.getNetHandler() == null || !mc.getNetHandler().getNetworkManager().isChannelOpen()) {
            return false;
         }

         this.context = new HypixelVelocity.Context(mc.thePlayer, mc.theWorld, mc.getNetHandler().getNetworkManager());
         this.groundPlayer = null;
      }

      if (this.context.player().isDead) {
         this.replayHeld();
         this.reset();
         return false;
      } else {
         return true;
      }
   }

   public boolean receive(Packet<?> packet, Runnable apply) {
      if (packet instanceof S40PacketDisconnect) {
         this.held.clear();
         this.reset();
         this.context = null;
         return false;
      }

      if (!this.session()) {
         return false;
      }

      HypixelVelocity.Context expected = this.context;
      EntityPlayerSP player = expected.player();
      if (packet instanceof S12PacketEntityVelocity velocity
         && velocity.getEntityID() == player.getEntityId()
         && this.eligible(player)
         && isKnockback(velocity.getMotionX(), velocity.getMotionY(), velocity.getMotionZ())) {
         this.originPitch = sentPitch(player);
         this.knockback(velocity.getMotionX(), velocity.getMotionZ(), this.hasTarget(), sprinting(player), this.grounded(), scaffolding());
         if (this.pendingRotation) {
            this.originPitch = this.aimPitch(player);
         }
      }

      return this.route(packet, player.getEntityId(), () -> {
         if (expected.valid()) {
            apply.run();
         }
      });
   }

   private boolean eligible(EntityPlayerSP player) {
      return (ModuleManager.fly == null || !ModuleManager.fly.isEnabled())
         && environmentAllows(
            player.isInWater(), player.isInLava(), player.isOnLadder(), this.notInWater.isToggled(), this.notInLava.isToggled(), this.notOnLadder.isToggled()
         )
         && conditionsAllow(
            this.onlyWhileTargeting.isToggled(),
            this.isTargeting(),
            this.lookingAtPlayer.isToggled(),
            this.isLookingAtPlayer(),
            this.requireAim.isToggled(),
            this.isAimingAtPlayer(),
            this.requireMouseDown.isToggled(),
            mc.gameSettings.keyBindAttack.isKeyDown(),
            this.requireMovingForward.isToggled(),
            Velocity.isMovingForward(player, Velocity.activeRotationAura()),
            this.disableS.isToggled(),
            this.isHoldingBack()
         );
   }

   private boolean isTargeting() {
      MovingObjectPosition hit = mc.objectMouseOver;
      if (hit != null && hit.entityHit != null && !hit.entityHit.isDead && !AntiBot.isBot(hit.entityHit)) {
         return true;
      }

      KillAura aura = ModuleManager.killAura;
      return aura != null && aura.isEnabled() && KillAura.target != null && !KillAura.target.isDead && !AntiBot.isBot(KillAura.target);
   }

   private boolean isLookingAtPlayer() {
      MovingObjectPosition hit = mc.objectMouseOver;
      return Velocity.isLookingAtPlayer(hit) && !hit.entityHit.isDead && !AntiBot.isBot(hit.entityHit);
   }

   private boolean isAimingAtPlayer() {
      return this.isLookingAtPlayer() || Velocity.isAimingAtPlayer(null, Velocity.activeRotationAura());
   }

   private boolean isHoldingBack() {
      return Utils.isBindDown(mc.gameSettings.keyBindBack);
   }

   public void knockback(int motionX, int motionZ, boolean target, boolean sprinting, boolean grounded, boolean scaffolding) {
      this.reduceTicks = reduceDuration(motionX, motionZ);
      this.originYaw = originYaw(motionX, motionZ);
      if (!this.holding) {
         if (this.delayTicks() > 0 && target && !sprinting && !lagGuarding()) {
            this.holding = true;
            this.holdTicks = 0;
         } else {
            this.startReduction(grounded, scaffolding);
         }
      }
   }

   public boolean route(Packet<?> packet, int localPlayerId, Runnable apply) {
      boolean worldChange = packet instanceof S01PacketJoinGame || packet instanceof S07PacketRespawn;
      if (!worldChange && !(packet instanceof S08PacketPlayerPosLook)) {
         if (this.holding && !shouldBypassDelay(packet, localPlayerId)) {
            this.held.add(apply);
            return true;
         } else {
            return false;
         }
      } else {
         if (this.holding) {
            this.replayHeld();
            this.holding = false;
            this.holdTicks = -1;
         }

         if (worldChange) {
            this.reset();
         }

         return false;
      }
   }

   private void startReduction(boolean grounded, boolean scaffolding) {
      this.reducing = true;
      this.knockbackTicks = 0;
      if (grounded && !scaffolding) {
         this.pendingRotation = true;
         this.forwardRequested = true;
      }
   }

   public void release(boolean grounded, boolean scaffolding) {
      this.replayHeld();
      this.holding = false;
      this.holdTicks = -1;
      this.startReduction(grounded, scaffolding);
   }

   private void replayHeld() {
      Runnable packet;
      while ((packet = this.held.poll()) != null) {
         packet.run();
      }
   }

   public void beginClientTick() {
      this.attackedThisTick = this.reduceAttacked = false;
      if (this.session()) {
         if (autoblocking()) {
            this.blockingTicks = 10;
         } else if (this.blockingTicks > 0) {
            this.blockingTicks--;
         }

         boolean grounded = this.grounded();
         boolean scaffolding = scaffolding();
         this.advance(grounded, scaffolding, mc.currentScreen instanceof GuiContainer);
         if (this.holding && (this.holdTicks > this.delayTicks() + 20 || lagGuarding())) {
            this.release(grounded, scaffolding);
            if (this.pendingRotation) {
               this.originPitch = this.aimPitch(this.context.player());
            }
         }
      }
   }

   public void advance(boolean grounded, boolean scaffolding, boolean inContainer) {
      if (this.knockbackTicks >= 0) {
         this.knockbackTicks++;
      }

      if (this.holdTicks >= 0) {
         this.holdTicks++;
      }

      if (this.knockbackTicks >= 10) {
         this.reducing = this.forwardRequested = false;
         this.knockbackTicks = -1;
      }

      if (this.knockbackTicks >= this.reduceTicks && this.reducing) {
         this.reducing = this.forwardRequested = false;
      }

      if (this.knockbackTicks < 0) {
         this.inputWindow = this.jumpForced = false;
      } else if (!inContainer) {
         if (!scaffolding) {
            this.inputWindow = true;
            if (this.knockbackTicks <= 2 && grounded) {
               this.jumpForced = true;
            }
         }

         if (this.knockbackTicks > 3) {
            this.inputWindow = this.jumpForced = false;
         }
      }

      if (this.holding || this.inputWindow) {
         this.forwardRequested = true;
      }
   }

   public void beforeInteract() {
      if (this.session()) {
         EntityPlayerSP player = this.context.player();
         if (environmentAllows(
               player.isInWater(),
               player.isInLava(),
               player.isOnLadder(),
               this.notInWater.isToggled(),
               this.notInLava.isToggled(),
               this.notOnLadder.isToggled()
            )
            && (!this.disableS.isToggled() || !this.isHoldingBack())
            && (!this.requireMouseDown.isToggled() || mc.gameSettings.keyBindAttack.isKeyDown())) {
            EntityPlayer target = this.attackTarget(player);
            if (this.reducing && target != null) {
               this.forwardRequested = true;
            }

            if (canAttackReduce(this.reducing, player.isSprinting(), ((IAccessorEntityPlayerSP)player).getServerSprintState(), this.attackedThisTick)
               && this.attackOrderAllows()) {
               if (target != null && !lagGuarding() && this.eligible(player)) {
                  this.attack(player, target);
               }
            }
         }
      }
   }

   private void attack(EntityPlayerSP player, EntityPlayer victim) {
      player.swingItem();
      this.forcingSlowdown = true;

      try {
         mc.playerController.attackEntity(player, victim);
      } finally {
         this.forcingSlowdown = false;
      }

      this.recordReduceAttack();
   }

   public void recordReduceAttack() {
      this.attackedThisTick = this.reduceAttacked = true;
   }

   public boolean reduceAttackedThisTick() {
      return this.reduceAttacked;
   }

   public void input(PrePlayerInputEvent event) {
      if (this.session() && !(mc.currentScreen instanceof GuiContainer)) {
         if (!this.disableS.isToggled() || !this.isHoldingBack()) {
            this.applyInput(event);
         }
      }
   }

   public void applyInput(PrePlayerInputEvent event) {
      if (this.inputWindow || this.holding || this.forwardRequested) {
         event.setForwardPressed(true);
      }

      if (this.jumpForced) {
         event.setJump(true);
      }
   }

   public void rotation(ClientRotationEvent event) {
      if (this.pendingRotation && this.session()) {
         this.pendingRotation = false;
         float[] fixed = AstralisRotation.quantize(
            this.originYaw, this.originPitch, RotationUtils.serverRotations[0], RotationUtils.serverRotations[1], mc.gameSettings.mouseSensitivity
         );
         event.claimExactRotations(fixed[0], MathHelper.clamp_float(fixed[1], -90.0F, 90.0F), true, this);
      }
   }

   public void afterMotion() {
      if (this.holding && this.session()) {
         EntityPlayerSP player = this.context.player();
         if (this.disableS.isToggled() && this.isHoldingBack()) {
            this.replayHeld();
            this.holding = false;
            this.holdTicks = -1;
         } else {
            boolean grounded = this.grounded();
            if (this.holdTicks >= holdLimit(this.delayTicks(), this.blockingTicks > 0 || autoblocking())
               || sprinting(player)
               || player.isPotionActive(Potion.moveSlowdown)
               || grounded
               || !this.hasTarget()) {
               this.release(grounded, scaffolding());
               if (this.pendingRotation) {
                  this.originPitch = this.aimPitch(player);
               }
            }
         }
      }
   }

   public void recordOutgoing(Packet<?> packet, boolean flag) {
      if (mc != null && mc.thePlayer != null && this.firstSend(packet, flag)) {
         if (this.actionPlayer != mc.thePlayer) {
            this.actionPlayer = mc.thePlayer;
            this.swordBlocked = this.inputSent = false;
            this.serverSlot = mc.thePlayer.inventory.currentItem;
         }

         this.trackAction(packet);
         if (packet instanceof C03PacketPlayer) {
            this.groundPlayer = mc.thePlayer;
            this.sentGround = ((C03PacketPlayer)packet).isOnGround();
         } else if (packet instanceof C02PacketUseEntity && ((C02PacketUseEntity)packet).getAction() == Action.ATTACK) {
            this.attackedThisTick = true;
         }
      }
   }

   public boolean firstSend(Packet<?> packet, boolean flag) {
      if (!(packet instanceof C02PacketUseEntity)
         && !(packet instanceof C03PacketPlayer)
         && !(packet instanceof C07PacketPlayerDigging)
         && !(packet instanceof C08PacketPlayerBlockPlacement)
         && !(packet instanceof C09PacketHeldItemChange)) {
         return false;
      }

      boolean flag2 = this.bufferedPackets.remove(packet);
      if (flag) {
         this.bufferedPackets.add(packet);
      }

      return !flag2;
   }

   public void trackAction(Packet<?> packet) {
      if (packet instanceof C03PacketPlayer) {
         this.inputSent = false;
      } else if (packet instanceof C07PacketPlayerDigging c07PacketPlayerDigging) {
         this.inputSent = true;
         if (c07PacketPlayerDigging.getStatus() == net.minecraft.network.play.client.C07PacketPlayerDigging.Action.RELEASE_USE_ITEM) {
            this.swordBlocked = false;
         }
      } else if (packet instanceof C08PacketPlayerBlockPlacement c08PacketPlayerBlockPlacement) {
         this.inputSent = true;
         if (c08PacketPlayerBlockPlacement.getPlacedBlockDirection() == 255 && c08PacketPlayerBlockPlacement.getStack() != null && c08PacketPlayerBlockPlacement.getStack().getItem() instanceof ItemSword) {
            this.swordBlocked = true;
         }
      } else if (packet instanceof C09PacketHeldItemChange c09PacketHeldItemChange) {
         if (c09PacketHeldItemChange.getSlotId() != this.serverSlot) {
            this.swordBlocked = false;
         }

         this.serverSlot = c09PacketHeldItemChange.getSlotId();
      } else if (packet instanceof C02PacketUseEntity c02PacketUseEntity && c02PacketUseEntity.getAction() != Action.ATTACK) {
         this.inputSent = true;
      }
   }

   public boolean attackOrderAllows() {
      return !this.swordBlocked && !this.inputSent;
   }

   private boolean grounded() {
      EntityPlayerSP player = this.context.player();
      return player.onGround && this.groundPlayer == player && this.sentGround;
   }

   private static boolean sprinting(EntityPlayerSP player) {
      return player.isSprinting() || ((IAccessorEntityPlayerSP)player).getServerSprintState();
   }

   private static boolean scaffolding() {
      Module scaffold = ModuleManager.getModule(Scaffold.class);
      return scaffold != null && scaffold.isEnabled();
   }

   private static double attackRange() {
      return ModuleManager.killAura == null ? 3.0 : ModuleManager.killAura.getAttackRangeSetting().getInput();
   }

   private boolean hasTarget() {
      EntityPlayerSP player = this.context.player();
      KillAura aura = ModuleManager.killAura;
      return aura != null && aura.isEnabled() ? valid(player, KillAura.target, attackRange()) : this.attackTarget(player) != null;
   }

   private EntityPlayer attackTarget(EntityPlayerSP player) {
      double range = attackRange();
      Entity crosshair = mc.objectMouseOver == null ? null : mc.objectMouseOver.entityHit;
      KillAura aura = ModuleManager.killAura;
      if (aura != null && aura.isEnabled()) {
         EntityLivingBase target = KillAura.target;
         return valid(player, target, range) && target == KillAura.attackingEntity && (aura.isAimingAtRotationTarget() || crosshair == target)
            ? (EntityPlayer)target
            : null;
      } else {
         return valid(player, crosshair, range) ? (EntityPlayer)crosshair : null;
      }
   }

   private static boolean valid(EntityPlayerSP player, Entity entity, double range) {
      return entity instanceof EntityPlayer
         && entity != player
         && !entity.isDead
         && !AntiBot.isBot(entity)
         && RotationUtils.distanceFromEyeToClosestOnAABB(entity) <= range;
   }

   private static float sentPitch(EntityPlayerSP player) {
      return ((IAccessorEntityPlayerSP)player).getLastReportedPitch();
   }

   private float aimPitch(EntityPlayerSP player) {
      EntityPlayer nearest = null;
      double range = attackRange();

      for (EntityPlayer candidate : this.context.world().playerEntities) {
         if (valid(player, candidate, range)) {
            range = RotationUtils.distanceFromEyeToClosestOnAABB(candidate);
            nearest = candidate;
         }
      }

      if (nearest == null) {
         return this.originPitch;
      }

      Vec3 eye = player.getPositionEyes(1.0F);
      AxisAlignedBB box = nearest.getEntityBoundingBox();
      double x = MathHelper.clamp_double(eye.xCoord, box.minX, box.maxX) - eye.xCoord;
      double y = MathHelper.clamp_double(eye.yCoord, box.minY, box.maxY) - eye.yCoord;
      double z = MathHelper.clamp_double(eye.zCoord, box.minZ, box.maxZ) - eye.zCoord;
      return (float)(-Math.toDegrees(Math.atan2(y, Math.hypot(x, z))));
   }

   private void reset() {
      this.holding = this.reducing = this.inputWindow = this.forwardRequested = this.jumpForced = this.pendingRotation = false;
      this.attackedThisTick = this.reduceAttacked = this.forcingSlowdown = false;
      this.holdTicks = this.knockbackTicks = -1;
      this.blockingTicks = 0;
      this.held.clear();
   }

   public void disable() {
      if (this.context != null && this.context.valid()) {
         this.replayHeld();
      }

      this.reset();
      this.context = null;
      this.groundPlayer = null;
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
