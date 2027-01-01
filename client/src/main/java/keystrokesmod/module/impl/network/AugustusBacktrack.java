package keystrokesmod.module.impl.network;

import io.github.raveninjection.client.mixin.NetworkManagerViaAccess;
import io.github.raveninjection.client.runtime.EntityRenderRuntime;
import io.github.raveninjection.client.runtime.GamePackets;
import io.netty.channel.Channel;
import io.netty.channel.EventLoop;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import keystrokesmod.event.PreAttackEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.combat.KillAura;
import keystrokesmod.module.impl.combat.Reach;
import keystrokesmod.module.impl.player.Scaffold;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.PacketUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.passive.EntityAnimal;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.INetHandler;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.network.play.client.C03PacketPlayer.C04PacketPlayerPosition;
import net.minecraft.network.play.client.C03PacketPlayer.C06PacketPlayerPosLook;
import net.minecraft.network.play.client.C07PacketPlayerDigging.Action;
import net.minecraft.network.play.client.C16PacketClientStatus.EnumState;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S06PacketUpdateHealth;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S14PacketEntity;
import net.minecraft.network.play.server.S18PacketEntityTeleport;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.network.play.server.S29PacketSoundEffect;
import net.minecraft.network.play.server.S40PacketDisconnect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

final class AugustusBacktrack {
   private final Minecraft mc = Minecraft.getMinecraft();
   private final Backtrack owner;
   private final LongSupplier clock;
   private final Supplier<EventLoop> loopProvider;
   private final List<Setting> settings = new ArrayList<>();
   private final List<AugustusBacktrack.DelayRange> ranges = new ArrayList<>();
   private final GroupSetting general;
   private final GroupSetting targets;
   private final GroupSetting targetESPs;
   private final GroupSetting playerESPs;
   final SliderSetting mode;
   final SliderSetting threshold;
   final SliderSetting delayBetweenLags;
   final SliderSetting countMode;
   final SliderSetting lagPackets;
   final SliderSetting delayBetweenBacktrackPing;
   final SliderSetting startDistance;
   final SliderSetting abortCriterion;
   final SliderSetting stopOnAttackRange;
   final SliderSetting stopOnAttackMaxHurtTime;
   final SliderSetting continueWithBackTrackAtHurtTime;
   final SliderSetting preAimRange;
   final SliderSetting targetESP;
   final SliderSetting playerESP;
   final SliderSetting lineWidthTarget;
   final SliderSetting lineWidthMe;
   final SliderSetting sorting;
   final ButtonSetting cancelHitsIfServerCancelsHit;
   final ButtonSetting onlyWhenNeed;
   final ButtonSetting dynamicClassic;
   final ButtonSetting calculateWithOwnPing;
   final ButtonSetting forceDelay;
   final ButtonSetting predict;
   final ButtonSetting dynamic;
   final ButtonSetting calculateWithOwnPingLagTrack;
   final ButtonSetting calculateWithOwnPingPing;
   final ButtonSetting dynamicPing;
   final ButtonSetting checkStartDistance;
   final ButtonSetting fixPacketOrder;
   final ButtonSetting stopBackTrackAtHurtTime;
   final ButtonSetting notWhileScaffold;
   final ButtonSetting improve;
   final ButtonSetting onlyKillAura;
   final ButtonSetting clickCheck;
   final ButtonSetting smoothRendering;
   final ButtonSetting onlyInThirdPerson;
   final ButtonSetting players;
   final ButtonSetting mobs;
   final ButtonSetting animals;
   final ButtonSetting villagers;
   final ButtonSetting armorStands;
   final ButtonSetting teammates;
   final ButtonSetting friends;
   final ButtonSetting invisible;
   final ButtonSetting switchOnlyInRange;
   final AugustusBacktrack.DelayRange maxHitRange;
   final AugustusBacktrack.DelayRange classicBackTrackDelay;
   final AugustusBacktrack.DelayRange backTrackTime;
   final AugustusBacktrack.DelayRange delayBetweenBacktrack;
   final AugustusBacktrack.DelayRange maxLagPackets;
   final AugustusBacktrack.DelayRange pingDelay;
   final ColorSetting classicColor;
   final ColorSetting classicColor2;
   private final AugustusBacktrack.ClockTimer backtrackDurationTimer;
   private final AugustusBacktrack.ClockTimer betweenBacktracksTimer;
   private final AugustusBacktrack.ClockTimer betweenLagsTimer;
   private final IdentityHashMap<EntityLivingBase, AugustusBacktrack.Tracked> tracked = new IdentityHashMap<>();
   private final Deque<AugustusBacktrack.Incoming> incoming = new ArrayDeque<>();
   private final Deque<Packet<?>> outgoing = new ArrayDeque<>();
   private final Deque<Packet<?>> released = new ArrayDeque<>();
   private final Deque<Packet<?>> outgoingReleased = new ArrayDeque<>();
   private final Object outgoingSendLock = new Object();
   private volatile boolean hasReleased;
   private WorldClient releasedWorld;
   private NetHandlerPlayClient releasedHandler;
   private boolean receivedOnEventLoop;
   private boolean scheduledEventLoopDrain;
   private long generation;
   private EntityLivingBase currentTarget;
   private WorldClient world;
   private Object connection;
   private Vec3 selfServer;
   private Vec3 previousSelf;
   private final double[] predictedTargetPos = new double[3];
   private String suffix = "";
   private String selectedMode = "BackTrack";
   private boolean wasDelayingIncoming;
   private boolean attackedTarget;
   private boolean backtracking;
   private boolean receivedVelocity;
   private boolean waitingForHurtTime;
   private boolean wasBacktracking;
   private boolean incomingReady = true;
   private boolean outgoingReady = true;
   private boolean attackSentInLag;
   private boolean movePacketSentAfterAttack;
   private boolean lagTrackActive;
   private boolean gommeDelaying;
   private boolean gommeAttacked;
   private boolean pingModeActive = true;
   private boolean classicBacktrackActive;
   private boolean incomingActive;
   private boolean rendering;
   private boolean skipRender;
   private int currentDelayMs;
   private int lagPacketCount;
   private int effectiveLagPackets;
   private int gommeLagTicks;
   private int elapsedTicks;

   AugustusBacktrack(Backtrack owner) {
      this(owner, System::currentTimeMillis, null);
   }

   AugustusBacktrack(Backtrack owner, LongSupplier clock) {
      this(owner, clock, null);
   }

   AugustusBacktrack(Backtrack owner, LongSupplier clock, Supplier<EventLoop> loopProvider) {
      this.owner = owner;
      this.clock = clock;
      this.loopProvider = loopProvider;
      this.backtrackDurationTimer = new AugustusBacktrack.ClockTimer();
      this.betweenBacktracksTimer = new AugustusBacktrack.ClockTimer();
      this.betweenLagsTimer = new AugustusBacktrack.ClockTimer();
      this.general = this.add(new GroupSetting("Augustus"));
      this.general.setOpened(true);
      this.mode = this.choice("Mode", "BackTrack", "LagTrack", "Gomme", "Ping", "ClassicBackTrack");
      this.maxHitRange = new AugustusBacktrack.DelayRange("Max hit range", 6.0, 6.0, 3.0, 10.0, 0.01);
      this.threshold = this.number("Threshold", 0.125, 0.0, 0.2, 0.001);
      this.cancelHitsIfServerCancelsHit = this.toggle("Cancel hits if server cancels hit", true);
      this.classicBackTrackDelay = new AugustusBacktrack.DelayRange("Classic delay", 200.0, 250.0, 0.0, 5000.0, 1.0);
      this.onlyWhenNeed = this.toggle("Only when needed", false);
      this.dynamicClassic = this.toggle("Dynamic classic", false);
      this.backTrackTime = new AugustusBacktrack.DelayRange("Backtrack delay", 200.0, 250.0, 0.0, 5000.0, 1.0);
      this.delayBetweenBacktrack = new AugustusBacktrack.DelayRange("Delay between backtracks", 50.0, 150.0, 0.0, 5000.0, 1.0);
      this.calculateWithOwnPing = this.toggle("Subtract ping", false);
      this.forceDelay = this.toggle("Force delay", false);
      this.predict = this.toggle("Predict", true);
      this.dynamic = this.toggle("Dynamic", false);
      this.maxLagPackets = new AugustusBacktrack.DelayRange("Max lag packets", 2.0, 2.0, 0.0, 10.0, 1.0);
      this.delayBetweenLags = this.number("Delay between lags", 0.0, 0.0, 4000.0, 1.0);
      this.countMode = this.choice("Count mode", "Tick", "MovePacket");
      this.calculateWithOwnPingLagTrack = this.toggle("Subtract ping in LagTrack", false);
      this.lagPackets = this.number("Gomme lag packets", 10.0, 1.0, 10.0, 1.0);
      this.pingDelay = new AugustusBacktrack.DelayRange("Ping delay", 150.0, 150.0, 0.0, 2000.0, 1.0);
      this.delayBetweenBacktrackPing = this.number("Delay between ping backtracks", 1200.0, 0.0, 5000.0, 1.0);
      this.calculateWithOwnPingPing = this.toggle("Subtract ping in Ping", false);
      this.dynamicPing = this.toggle("Dynamic ping", false);
      this.checkStartDistance = this.toggle("Check start distance", false);
      this.startDistance = this.number("Start distance", 3.0, 0.0, 6.0, 0.01);
      this.abortCriterion = this.choice("Abort criterion", "None", "OnAttack", "OnRange");
      this.stopOnAttackRange = this.number("Stop on attack range", 2.95, 1.0, 6.0, 0.01);
      this.fixPacketOrder = this.toggle("Fix packet order", true);
      this.stopOnAttackMaxHurtTime = this.number("Stop on attack max hurt time", 3.0, 2.0, 10.0, 1.0);
      this.stopBackTrackAtHurtTime = this.toggle("Stop at hurt time", false);
      this.continueWithBackTrackAtHurtTime = this.number("Continue at hurt time", 0.0, 0.0, 10.0, 1.0);
      this.notWhileScaffold = this.toggle("Not while Scaffold", true);
      this.improve = this.toggle("Improve", false);
      this.onlyKillAura = this.toggle("Only KillAura", true);
      this.preAimRange = this.number("Pre aim range", 4.0, 0.0, 15.0, 0.1);
      this.clickCheck = this.toggle("Click check", false);
      this.targets = this.add(new GroupSetting("Augustus targets"));
      this.players = this.add(new ButtonSetting(this.targets, "Players", true));
      this.mobs = this.add(new ButtonSetting(this.targets, "Mobs", true));
      this.animals = this.add(new ButtonSetting(this.targets, "Animals", false));
      this.villagers = this.add(new ButtonSetting(this.targets, "Villagers", false));
      this.armorStands = this.add(new ButtonSetting(this.targets, "Armor stands", false));
      this.teammates = this.add(new ButtonSetting(this.targets, "Teammates", false));
      this.friends = this.add(new ButtonSetting(this.targets, "Friends", false));
      this.invisible = this.add(new ButtonSetting(this.targets, "Invisible", true));
      this.sorting = this.add(
         new SliderSetting(
            this.targets, "Target sorting", 0, new String[]{"Distance", "Health", "Fov", "ShortAim", "ShortAimSwitch", "UltimateTarget", "SingleTarget"}
         )
      );
      this.switchOnlyInRange = this.add(new ButtonSetting(this.targets, "Switch only to targets in range", false));
      this.targetESPs = this.add(new GroupSetting("Augustus target ESP"));
      this.targetESP = this.add(new SliderSetting(this.targetESPs, "Target ESP", 1, new String[]{"None", "Classic", "PlayerModel", "PlayerModelArmor"}));
      this.classicColor = this.add(new ColorSetting(this.targetESPs, "Target color", 0, 255, 0, 0));
      this.lineWidthTarget = this.add(new SliderSetting(this.targetESPs, "Target line width", 3.0, 0.0, 10.0, 1.0));
      this.smoothRendering = this.add(new ButtonSetting(this.targetESPs, "Smooth rendering", false));
      this.playerESPs = this.add(new GroupSetting("Augustus player ESP"));
      this.playerESP = this.add(new SliderSetting(this.playerESPs, "Player ESP", 1, new String[]{"None", "Classic", "PlayerModel", "PlayerModelArmor"}));
      this.onlyInThirdPerson = this.add(new ButtonSetting(this.playerESPs, "Only in third person", true));
      this.classicColor2 = this.add(new ColorSetting(this.playerESPs, "Player color", 0, 255, 0, 0));
      this.lineWidthMe = this.add(new SliderSetting(this.playerESPs, "Player line width", 3.0, 0.0, 10.0, 1.0));
   }

   private <T extends Setting> T add(T setting) {
      this.settings.add(setting);
      this.owner.registerSetting(setting);
      return setting;
   }

   private SliderSetting choice(String name, String... choices) {
      return this.add(new SliderSetting(this.general, name, 0, choices));
   }

   private SliderSetting number(String name, double value, double min, double max, double step) {
      return this.add(new SliderSetting(this.general, name, value, min, max, step));
   }

   private ButtonSetting toggle(String name, boolean value) {
      return this.add(new ButtonSetting(this.general, name, value));
   }

   private static int randomInt(double low, double high) {
      return ThreadLocalRandom.current().nextInt((int)low, (int)high + 1);
   }

   private EventLoop nettyLoop() {
      if (this.loopProvider != null) {
         return this.loopProvider.get();
      }

      NetHandlerPlayClient handler = this.mc.getNetHandler();
      if (handler == null) {
         return null;
      }

      NetworkManager manager = handler.getNetworkManager();
      if (!(manager instanceof NetworkManagerViaAccess)) {
         return null;
      }

      Channel channel = ((NetworkManagerViaAccess)manager).raveninjection$viaChannel();
      return channel != null && channel.isOpen() ? channel.eventLoop() : null;
   }

   private boolean ready() {
      if (this.mc.theWorld != null && this.mc.thePlayer != null && this.mc.getNetHandler() != null) {
         if (this.releasedWorld != null && (this.releasedWorld != this.mc.theWorld || this.releasedHandler != this.mc.getNetHandler())) {
            this.discardReleased();
         }

         if (this.world != this.mc.theWorld || this.connection != this.mc.getNetHandler()) {
            if (this.world != null || this.connection != null) {
               this.clearInternal(false);
            }

            this.world = this.mc.theWorld;
            this.connection = this.mc.getNetHandler();
            this.selfServer = this.previousSelf = new Vec3(this.mc.thePlayer.posX, this.mc.thePlayer.posY, this.mc.thePlayer.posZ);
         }

         if (!this.mode.getSelectedOption().equals(this.selectedMode)) {
            this.releaseInternal();
            this.enableInternal();
            this.selectedMode = this.mode.getSelectedOption();
         }

         return true;
      } else {
         this.clearInternal(false);
         return false;
      }
   }

   private AugustusBacktrack.Tracked track(EntityLivingBase entity) {
      return this.tracked.computeIfAbsent(entity, value -> new AugustusBacktrack.Tracked(this.getServerEntityPos(value)));
   }

   private EntityLivingBase record(Packet<?> packet) {
      Entity entity = null;
      Vec3 position = null;
      if (packet instanceof S14PacketEntity movement) {
         entity = movement.getEntity(this.mc.theWorld);
         if (entity instanceof EntityLivingBase) {
            Vec3 old = this.track((EntityLivingBase)entity).real;
            position = old.addVector(movement.func_149062_c() / 32.0, movement.func_149061_d() / 32.0, movement.func_149064_e() / 32.0);
         }
      } else if (packet instanceof S18PacketEntityTeleport movement) {
         entity = this.mc.theWorld.getEntityByID(movement.getEntityId());
         position = new Vec3(movement.getX() / 32.0, movement.getY() / 32.0, movement.getZ() / 32.0);
      }

      if (entity instanceof EntityLivingBase && position != null) {
         this.track((EntityLivingBase)entity).move(position);
         return (EntityLivingBase)entity;
      } else {
         return null;
      }
   }

   private synchronized AugustusBacktrack.Pending receiveLocked(ReceivePacketEvent event) {
      EventLoop loop = this.nettyLoop();
      this.receivedOnEventLoop = loop != null && loop.inEventLoop();
      if (!this.ready()) {
         return this.collectPending(true);
      }

      EntityLivingBase entity = this.record(event.getPacket());
      if (!event.isCanceled()) {
         this.receive(event.getPacket(), entity, event);
      }

      return this.collectPending(true);
   }

   private void receiveMarker() {
      this.receive(new AugustusBacktrack.Marker(), null, null);
   }

   private void receive(Packet<?> packet, EntityLivingBase entity, ReceivePacketEvent event) {
      boolean playable = packet instanceof AugustusBacktrack.Marker || GamePackets.isPlay(packet, EnumPacketDirection.CLIENTBOUND);
      if (playable) {
         if (packet instanceof S40PacketDisconnect || packet instanceof S01PacketJoinGame) {
            this.clearInternal(false);
         } else if (!(packet instanceof S19PacketEntityStatus) && !(packet instanceof S06PacketUpdateHealth) && !(packet instanceof S29PacketSoundEffect)) {
            AugustusBacktrack.DelayDecision decision = new AugustusBacktrack.DelayDecision(packet);
            this.onPacketDelay2(decision);
            this.incomingActive = decision.delayed || decision.delay > 0;
            if (decision.delayed || decision.delay > 0 && this.mc.thePlayer.ticksExisted > 5) {
               this.incoming.addLast(new AugustusBacktrack.Incoming(packet, this.clock.getAsLong(), entity, entity == null ? null : this.track(entity).real));
               if (event != null) {
                  event.setCanceled(true);
               }

               if (packet instanceof S07PacketRespawn) {
                  this.flushIncoming();
               }

               if (!decision.delayed && decision.delay > 0) {
                  this.expireIncoming(decision.delay);
               }

               this.flushToRange(decision.target, decision.range);
            } else {
               this.flushIncoming();
            }
         } else {
            this.flushIncoming();
         }
      }
   }

   private void expireIncoming(int delay) {
      while (!this.incoming.isEmpty() && Math.max(0L, this.clock.getAsLong() - this.incoming.peekFirst().received) >= delay) {
         this.replay(this.incoming.removeFirst().packet);
      }
   }

   private void flushToRange(EntityLivingBase entity, double range) {
      if (entity != null) {
         int count = 0;
         int release = 0;
         Vec3 eyes = this.mc.thePlayer.getPositionEyes(1.0F);

         for (AugustusBacktrack.Incoming entry : this.incoming) {
            count++;
            if (entry.entity == entity && entry.position != null) {
               if (eyes.distanceTo(nearest(eyes, box(entity, entry.position))) >= range) {
                  break;
               }

               release = count;
            }
         }

         while (release-- > 0) {
            this.replay(this.incoming.removeFirst().packet);
         }
      }
   }

   private void replay(Packet<?> packet) {
      if (!(packet instanceof AugustusBacktrack.Marker)) {
         if (this.released.isEmpty()) {
            this.releasedWorld = this.mc.theWorld;
            this.releasedHandler = this.mc.getNetHandler();
         }

         this.released.addLast(packet);
         this.hasReleased = true;
      }
   }

   private void discardReleased() {
      this.released.clear();
      this.hasReleased = false;
      this.scheduledEventLoopDrain = false;
      this.releasedWorld = null;
      this.releasedHandler = null;
      this.generation++;
   }

   private AugustusBacktrack.Pending collectPending(boolean receiverCall) {
      List<Packet<?>> outgoingBatch = null;
      if (!this.outgoingReleased.isEmpty()) {
         outgoingBatch = new ArrayList<>(this.outgoingReleased);
         this.outgoingReleased.clear();
      }

      if (this.released.isEmpty()) {
         this.hasReleased = false;
         this.releasedWorld = null;
         this.releasedHandler = null;
         return outgoingBatch == null ? null : new AugustusBacktrack.Pending(null, outgoingBatch, null, null, null, this.generation);
      }

      if (this.releasedWorld == null || this.releasedWorld == this.mc.theWorld && this.releasedHandler == this.mc.getNetHandler()) {
         EventLoop loop = this.nettyLoop();
         if (!receiverCall && this.receivedOnEventLoop && loop != null && !loop.inEventLoop()) {
            EventLoop dispatchLoop = null;
            if (!this.scheduledEventLoopDrain) {
               this.scheduledEventLoopDrain = true;
               dispatchLoop = loop;
            }

            return outgoingBatch == null && dispatchLoop == null
               ? null
               : new AugustusBacktrack.Pending(null, outgoingBatch, dispatchLoop, this.releasedWorld, this.releasedHandler, this.generation);
         } else {
            List<Packet<?>> incomingBatch = new ArrayList<>(this.released);
            WorldClient expectedWorld = this.releasedWorld;
            NetHandlerPlayClient expectedHandler = this.releasedHandler;
            this.released.clear();
            this.hasReleased = false;
            this.scheduledEventLoopDrain = false;
            this.releasedWorld = null;
            this.releasedHandler = null;
            return new AugustusBacktrack.Pending(incomingBatch, outgoingBatch, null, expectedWorld, expectedHandler, this.generation);
         }
      } else {
         this.discardReleased();
         return outgoingBatch == null ? null : new AugustusBacktrack.Pending(null, outgoingBatch, null, null, null, this.generation);
      }
   }

   private synchronized boolean matchesContext(WorldClient expectedWorld, NetHandlerPlayClient expectedHandler, long expectedGen) {
      return this.generation == expectedGen
         && this.mc.theWorld == expectedWorld
         && this.mc.getNetHandler() == expectedHandler
         && expectedWorld != null
         && expectedHandler != null;
   }

   private void dispatch(AugustusBacktrack.Pending pending) {
      if (pending != null) {
         if (pending.incoming != null && this.matchesContext(pending.world, pending.handler, pending.generation)) {
            this.owner.process(pending.incoming);
         }

         if (pending.loop != null) {
            try {
               pending.loop.execute(() -> this.drainEventLoop(pending.world, pending.handler, pending.generation));
            } catch (Throwable ignored) {
               synchronized (this) {
                  this.scheduledEventLoopDrain = false;
                  if (this.mc.theWorld != pending.world || this.mc.getNetHandler() != pending.handler) {
                     this.discardReleased();
                  }
               }
            }
         }

         if (pending.outgoing != null) {
            synchronized (this.outgoingSendLock) {
               for (Packet<?> packet : pending.outgoing) {
                  if (this.mc.getNetHandler() == null) {
                     break;
                  }

                  PacketUtils.sendPacketNoEvent(packet);
               }
            }
         }
      }
   }

   private void drainEventLoop(WorldClient expectedWorld, NetHandlerPlayClient expectedHandler, long expectedGen) {
      List<Packet<?>> batch;
      synchronized (this) {
         this.scheduledEventLoopDrain = false;
         if (this.released.isEmpty()) {
            this.hasReleased = false;
            this.releasedWorld = null;
            this.releasedHandler = null;
            return;
         }

         if (this.generation != expectedGen || this.mc.theWorld != expectedWorld || this.mc.getNetHandler() != expectedHandler) {
            if (this.mc.theWorld != expectedWorld || this.mc.getNetHandler() != expectedHandler) {
               this.discardReleased();
            }

            return;
         }

         batch = new ArrayList<>(this.released);
         this.released.clear();
         this.hasReleased = false;
         this.releasedWorld = null;
         this.releasedHandler = null;
      }

      this.owner.process(batch);
   }

   void drainPendingIncoming() {
      if (this.hasReleased) {
         List<Packet<?>> batch;
         WorldClient expectedWorld;
         NetHandlerPlayClient expectedHandler;
         long expectedGen;
         synchronized (this) {
            if (this.released.isEmpty()) {
               this.hasReleased = false;
               this.releasedWorld = null;
               this.releasedHandler = null;
               return;
            }

            if (this.releasedWorld != null && (this.releasedWorld != this.mc.theWorld || this.releasedHandler != this.mc.getNetHandler())) {
               this.discardReleased();
               return;
            }

            EventLoop loop = this.nettyLoop();
            if (loop != null && !loop.inEventLoop()) {
               return;
            }

            batch = new ArrayList<>(this.released);
            this.released.clear();
            this.hasReleased = false;
            this.scheduledEventLoopDrain = false;
            expectedWorld = this.mc.theWorld;
            expectedHandler = this.mc.getNetHandler();
            this.releasedWorld = null;
            this.releasedHandler = null;
            expectedGen = this.generation;
         }

         if (this.matchesContext(expectedWorld, expectedHandler, expectedGen)) {
            this.owner.process(batch);
         }
      }
   }

   void receive(ReceivePacketEvent event) {
      this.dispatch(this.receiveLocked(event));
   }

   void send(SendPacketEvent event) {
      this.dispatch(this.sendLocked(event));
   }

   void release() {
      this.dispatch(this.releaseLocked());
   }

   void clear(boolean flush) {
      this.dispatch(this.clearLocked(flush));
   }

   void tickStart() {
      this.dispatch(this.tickStartLocked());
   }

   void tickEnd() {
      this.dispatch(this.tickEndLocked());
   }

   void frame(int ticks) {
      this.dispatch(this.frameLocked(ticks));
   }

   void attack(PreAttackEvent event) {
      this.dispatch(this.attackLocked(event));
   }

   void settingChanged(SliderSetting setting) {
      this.dispatch(this.settingChangedLocked(setting));
   }

   void render(float partial) {
      this.dispatch(this.renderLocked(partial));
   }

   void enable() {
      this.enableLocked();
   }

   private void flushIncoming() {
      while (!this.incoming.isEmpty()) {
         this.replay(this.incoming.removeFirst().packet);
      }
   }

   private synchronized AugustusBacktrack.Pending sendLocked(SendPacketEvent event) {
      if (!event.isCanceled() && this.ready()) {
         this.send(event.getPacket(), event);
         return this.collectPending(false);
      } else {
         return this.collectPending(false);
      }
   }

   private void sendMarker() {
      this.send(new AugustusBacktrack.Marker(), null);
   }

   private void send(Packet<?> packet, SendPacketEvent event) {
      if (packet instanceof AugustusBacktrack.Marker || GamePackets.isPlay(packet, EnumPacketDirection.SERVERBOUND)) {
         AugustusBacktrack.DelayDecision decision = new AugustusBacktrack.DelayDecision(packet);
         this.onPacketDelay(decision);
         if (decision.delayed) {
            this.outgoing.addLast(packet);
            if (event != null) {
               event.setCanceled(true);
            }
         } else {
            this.flushOutgoing();
            this.sentPosition(packet);
         }
      }
   }

   private void sentPosition(Packet<?> packet) {
      if (packet instanceof C04PacketPlayerPosition || packet instanceof C06PacketPlayerPosLook) {
         C03PacketPlayer movement = (C03PacketPlayer)packet;
         this.previousSelf = this.selfServer;
         this.selfServer = new Vec3(movement.getPositionX(), movement.getPositionY(), movement.getPositionZ());
      }
   }

   private void flushOutgoing() {
      while (!this.outgoing.isEmpty()) {
         Packet<?> packet = this.outgoing.removeFirst();
         if (!(packet instanceof AugustusBacktrack.Marker) && this.mc.getNetHandler() != null) {
            this.sentPosition(packet);
            this.outgoingReleased.addLast(packet);
         }
      }
   }

   private void releaseInternal() {
      this.flushIncoming();
      this.flushOutgoing();
      this.incomingActive = false;
      this.backtracking = false;
   }

   private void clearInternal(boolean flush) {
      if (flush) {
         this.releaseInternal();
      } else {
         this.incoming.clear();
         this.outgoing.clear();
         this.outgoingReleased.clear();
         this.receivedOnEventLoop = false;
         this.discardReleased();
      }

      this.tracked.clear();
      this.currentTarget = null;
      this.world = null;
      this.connection = null;
      this.incomingActive = this.backtracking = this.lagTrackActive = this.gommeDelaying = this.skipRender = false;
   }

   private synchronized AugustusBacktrack.Pending releaseLocked() {
      this.releaseInternal();
      return this.collectPending(false);
   }

   private synchronized AugustusBacktrack.Pending clearLocked(boolean flush) {
      this.clearInternal(flush);
      return this.collectPending(false);
   }

   private synchronized AugustusBacktrack.Pending tickStartLocked() {
      if (this.ready()) {
         this.onTick();
      }

      return this.collectPending(false);
   }

   private synchronized AugustusBacktrack.Pending tickEndLocked() {
      if (!this.ready()) {
         return this.collectPending(false);
      }

      for (AugustusBacktrack.Tracked data : this.tracked.values()) {
         data.tick();
      }

      this.tracked.keySet().removeIf(entity -> entity.isDead || !this.mc.theWorld.loadedEntityList.contains(entity));
      this.onTick3();
      return this.collectPending(false);
   }

   private synchronized AugustusBacktrack.Pending frameLocked(int ticks) {
      this.elapsedTicks = ticks;
      if (!this.ready()) {
         this.skipRender = false;
         return this.collectPending(false);
      } else {
         AugustusBacktrack.LoopDecision decision = new AugustusBacktrack.LoopDecision();
         this.onGameLoop(decision);
         this.skipRender = decision.skip;
         return this.collectPending(false);
      }
   }

   synchronized boolean skipRender() {
      return this.skipRender;
   }

   private synchronized AugustusBacktrack.Pending attackLocked(PreAttackEvent event) {
      if (this.ready() && this.currentTarget != null && this.cancelHitsIfServerCancelsHit.isToggled()) {
         if (!this.isWithinServerHitRange(this.currentTarget)) {
            event.setCanceled(true);
         }

         return this.collectPending(false);
      } else {
         return this.collectPending(false);
      }
   }

   private void setSuffix(String text) {
      this.suffix = text;
   }

   synchronized String info() {
      return "Augustus " + this.mode.getSelectedOption() + (this.suffix.isEmpty() ? "" : " " + this.suffix);
   }

   synchronized EntityLivingBase target() {
      return this.currentTarget == null || this.currentTarget.isDead || !this.incomingActive && this.outgoing.isEmpty() ? null : this.currentTarget;
   }

   synchronized Vec3 position() {
      return this.target() == null ? null : this.track(this.currentTarget).real;
   }

   synchronized boolean isRendering(EntityLivingBase entity) {
      return entity != null && entity == this.target() && this.targetESP.getInput() != 0.0;
   }

   private int ownPing() {
      NetworkPlayerInfo info = this.mc.getNetHandler().getPlayerInfo(this.mc.thePlayer.getUniqueID());
      return info == null ? 0 : Math.max(0, info.getResponseTime());
   }

   private static AxisAlignedBB box(EntityLivingBase entity, Vec3 position) {
      float border = entity.getCollisionBorderSize();
      float half = entity.width / 2.0F + border;
      return new AxisAlignedBB(
         position.xCoord - half,
         position.yCoord - border,
         position.zCoord - half,
         position.xCoord + half,
         position.yCoord + entity.height + border,
         position.zCoord + half
      );
   }

   private static AxisAlignedBB box(EntityLivingBase entity, double x, double y, double z) {
      return box(entity, new Vec3(x, y, z));
   }

   private static Vec3 nearest(Vec3 eyes, AxisAlignedBB box) {
      return new Vec3(
         MathHelper.clamp_double(eyes.xCoord, box.minX, box.maxX),
         MathHelper.clamp_double(eyes.yCoord, box.minY, box.maxY),
         MathHelper.clamp_double(eyes.zCoord, box.minZ, box.maxZ)
      );
   }

   private Vec3 nearest(AxisAlignedBB box) {
      return nearest(this.mc.thePlayer.getPositionEyes(1.0F), box);
   }

   private Vec3 nearest(EntityPlayerSP player, AxisAlignedBB box) {
      return nearest(player.getPositionEyes(1.0F), box);
   }

   private Vec3 nearest(EntityPlayerSP player, EntityLivingBase entity) {
      return nearest(player.getPositionEyes(1.0F), box(entity, new Vec3(entity.posX, entity.posY, entity.posZ)));
   }

   private Vec3 getServerEntityPos(EntityLivingBase entity) {
      return new Vec3(entity.serverPosX / 32.0, entity.serverPosY / 32.0, entity.serverPosZ / 32.0);
   }

   private double getEffectiveReach() {
      if (ModuleManager.killAura != null && ModuleManager.killAura.isEnabled()) {
         return ModuleManager.killAura.getAttackRangeSetting().getInput();
      } else {
         return ModuleManager.reach != null && ModuleManager.reach.isEnabled() ? Reach.max.getInput() : 3.0;
      }
   }

   private EntityLivingBase findTarget() {
      if (this.mc.thePlayer != null
         && this.mc.theWorld != null
         && (!this.notWhileScaffold.isToggled() || ModuleManager.getModule(Scaffold.class) == null || !ModuleManager.getModule(Scaffold.class).isEnabled())) {
         if (ModuleManager.killAura != null && ModuleManager.killAura.isEnabled() && KillAura.target != null) {
            return KillAura.target;
         }

         if (ModuleManager.aimAssist != null && ModuleManager.aimAssist.isEnabled() && ModuleManager.aimAssist.getAimAssistTarget() instanceof EntityLivingBase
            )
          {
            return (EntityLivingBase)ModuleManager.aimAssist.getAimAssistTarget();
         }

         if (this.onlyKillAura.isToggled()) {
            return null;
         }

         EntityLivingBase best = null;
         double score = Double.POSITIVE_INFINITY;

         for (Entity entity : this.mc.theWorld.loadedEntityList) {
            if (entity instanceof EntityLivingBase
               && entity != this.mc.thePlayer
               && !(entity.getDistanceToEntity(this.mc.thePlayer) >= this.preAimRange.getInput())) {
               EntityLivingBase living = (EntityLivingBase)entity;
               boolean type = entity instanceof EntityPlayer
                  ? this.players.isToggled()
                  : (
                     entity instanceof EntityVillager
                        ? this.villagers.isToggled()
                        : (
                           entity instanceof EntityArmorStand
                              ? this.armorStands.isToggled()
                              : (entity instanceof IMob ? this.mobs.isToggled() : entity instanceof EntityAnimal && this.animals.isToggled())
                        )
                  );
               if (type
                  && !entity.isDead
                  && (this.invisible.isToggled() || !entity.isInvisible())
                  && (
                     !(entity instanceof EntityPlayer)
                        || !AntiBot.isBot(entity)
                           && (this.teammates.isToggled() || !Utils.isTeammate(entity))
                           && (this.friends.isToggled() || !Utils.isFriended((EntityPlayer)entity))
                  )) {
                  double candidate = this.targetScore(living);
                  if (candidate < score) {
                     score = candidate;
                     best = living;
                  }
               }
            }
         }

         return best;
      } else {
         return null;
      }
   }

   private double targetScore(EntityLivingBase entity) {
      double yaw = Math.abs(
         MathHelper.wrapAngleTo180_double(
            Math.toDegrees(Math.atan2(entity.posZ - this.mc.thePlayer.posZ, entity.posX - this.mc.thePlayer.posX)) - 90.0 - this.mc.thePlayer.rotationYaw
         )
      );
      switch (this.sorting.getSelectedOption()) {
         case "Health":
            return entity.getHealth();
         case "Fov":
            return yaw;
         case "SingleTarget":
            return entity == this.currentTarget ? -1.0 : yaw;
         case "ShortAim":
         case "ShortAimSwitch":
         case "UltimateTarget":
            Vec3 point = this.nearest(this.mc.thePlayer, entity);
            Vec3 eyes = this.mc.thePlayer.getPositionEyes(1.0F);
            RotationHelper rotation = RotationHelper.get();
            float previousYaw = rotation.isActive() && rotation.getServerYaw() != null ? rotation.getServerYaw() : this.mc.thePlayer.rotationYaw;
            float previousPitch = rotation.isActive() && rotation.getServerPitch() != null ? rotation.getServerPitch() : this.mc.thePlayer.rotationPitch;
            double pointYaw = MathHelper.wrapAngleTo180_double(
               Math.toDegrees(MathHelper.atan2(point.zCoord - eyes.zCoord, point.xCoord - eyes.xCoord)) - 90.0 - previousYaw
            );
            double pitch = Math.toDegrees(-MathHelper.atan2(point.yCoord - eyes.yCoord, Math.hypot(point.xCoord - eyes.xCoord, point.zCoord - eyes.zCoord)))
               - previousPitch;
            boolean reachable = this.targetReachable(entity, eyes, point);
            if (!this.sorting.getSelectedOption().equals("UltimateTarget")) {
               return Math.hypot(pointYaw, pitch)
                  + (!reachable ? 11000 : (this.sorting.getSelectedOption().equals("ShortAimSwitch") ? entity.hurtTime * 1000 : 0));
            } else {
               return reachable
                  ? entity.hurtTime * 6 + this.mc.thePlayer.getDistanceToEntity(entity)
                  : (this.switchOnlyInRange.isToggled() && entity == this.currentTarget ? 1000.0 : 1000000.0);
            }
         default:
            return this.mc.thePlayer.getDistanceToEntity(entity);
      }
   }

   private boolean targetReachable(EntityLivingBase entity, Vec3 eyes, Vec3 point) {
      double distance = eyes.distanceTo(point);
      double reach = Math.min(6.0, this.getEffectiveReach());
      if (distance > reach) {
         return false;
      }

      MovingObjectPosition block = this.mc.theWorld.rayTraceBlocks(eyes, point, false, false, true);
      if (block != null && block.typeOfHit == MovingObjectType.BLOCK && eyes.distanceTo(block.hitVec) < distance) {
         return false;
      }

      for (Entity other : this.mc.theWorld.loadedEntityList) {
         if (other != entity && other != this.mc.thePlayer && other.canBeCollidedWith()) {
            float border = other.getCollisionBorderSize();
            AxisAlignedBB bounds = other.getEntityBoundingBox().expand(border, border, border);
            MovingObjectPosition hit = bounds.calculateIntercept(eyes, point);
            if (bounds.isVecInside(eyes) || hit != null && eyes.distanceTo(hit.hitVec) < distance) {
               return false;
            }
         }
      }

      return true;
   }

   private synchronized AugustusBacktrack.Pending settingChangedLocked(SliderSetting setting) {
      for (AugustusBacktrack.DelayRange range : this.ranges) {
         if (range.min == setting || range.max == setting) {
            range.nextValue();
         }
      }

      if (setting == this.mode) {
         this.clearInternal(true);
         this.selectedMode = this.mode.getSelectedOption();
         this.enableInternal();
      }

      return this.collectPending(false);
   }

   void visibility(boolean enabled) {
      for (Setting setting : this.settings) {
         setting.setVisible(enabled, this.owner);
      }

      if (enabled) {
         String selected = this.mode.getSelectedOption();
         this.show(this.classicBackTrackDelay, selected.equals("ClassicBackTrack"));
         this.show(this.onlyWhenNeed, selected.equals("ClassicBackTrack"));
         this.show(this.dynamicClassic, selected.equals("ClassicBackTrack"));
         boolean back = selected.equals("BackTrack");
         boolean lag = selected.equals("LagTrack");
         boolean ping = selected.equals("Ping");
         boolean classic = selected.equals("ClassicBackTrack");
         this.show(this.backTrackTime, back);
         this.show(this.delayBetweenBacktrack, back);
         this.show(this.calculateWithOwnPing, back);
         this.show(this.forceDelay, back);
         this.show(this.predict, back);
         this.show(this.dynamic, back);
         this.show(this.maxLagPackets, lag);
         this.show(this.delayBetweenLags, lag);
         this.show(this.countMode, lag);
         this.show(this.calculateWithOwnPingLagTrack, lag);
         this.show(this.lagPackets, selected.equals("Gomme"));
         this.show(this.pingDelay, ping);
         this.show(this.delayBetweenBacktrackPing, ping);
         this.show(this.calculateWithOwnPingPing, ping);
         this.show(this.dynamicPing, ping);
         this.show(this.checkStartDistance, !classic);
         this.show(this.startDistance, !classic && this.checkStartDistance.isToggled());
         this.show(this.abortCriterion, !classic);
         this.show(this.stopOnAttackRange, !classic && this.abortCriterion.getSelectedOption().equals("OnRange"));
         this.show(this.fixPacketOrder, !classic && this.abortCriterion.getSelectedOption().equals("OnAttack"));
         this.show(this.stopOnAttackMaxHurtTime, !classic && this.abortCriterion.getInput() != 0.0);
         this.show(this.stopBackTrackAtHurtTime, !classic);
         this.show(this.continueWithBackTrackAtHurtTime, !classic && this.stopBackTrackAtHurtTime.isToggled());
         this.show(this.preAimRange, !this.onlyKillAura.isToggled());
         this.show(this.targets, !this.onlyKillAura.isToggled());

         for (Setting setting : new Setting[]{
            this.players, this.mobs, this.animals, this.villagers, this.armorStands, this.teammates, this.friends, this.invisible, this.sorting
         }) {
            this.show(setting, !this.onlyKillAura.isToggled());
         }

         this.show(this.switchOnlyInRange, !this.onlyKillAura.isToggled() && this.sorting.getSelectedOption().equals("UltimateTarget"));
         this.show(this.classicColor, this.targetESP.getInput() == 1.0);
         this.show(this.lineWidthTarget, this.targetESP.getInput() == 1.0);
         this.show(this.smoothRendering, this.targetESP.getInput() != 0.0);
         this.show(this.playerESPs, !back);
         this.show(this.playerESP, !back);
         this.show(this.onlyInThirdPerson, !back && this.playerESP.getInput() != 0.0);
         this.show(this.classicColor2, !back && this.playerESP.getInput() == 1.0);
         this.show(this.lineWidthMe, !back && this.playerESP.getInput() == 1.0);
      }
   }

   private void show(Setting setting, boolean visible) {
      setting.setVisible(visible, this.owner);
   }

   private void show(AugustusBacktrack.DelayRange range, boolean visible) {
      this.show(range.min, visible);
      this.show(range.max, visible);
   }

   private synchronized AugustusBacktrack.Pending renderLocked(float partial) {
      if (this.ready() && this.currentTarget != null && !this.rendering) {
         boolean in = this.incomingActive && (this.mode.getInput() == 0.0 || this.mode.getInput() == 3.0 || this.mode.getInput() == 4.0);
         boolean out = !this.outgoing.isEmpty() && (this.mode.getInput() == 1.0 || this.mode.getInput() == 2.0);
         if (!in && !out) {
            return this.collectPending(false);
         }

         this.rendering = true;

         try {
            AugustusBacktrack.Tracked data = this.track(this.currentTarget);
            Vec3 previous = this.smoothRendering.isToggled() ? data.previousSmooth : data.previousRaw;
            Vec3 now = this.smoothRendering.isToggled() ? data.smooth : data.raw;
            Vec3 position = previous.addVector(
               (now.xCoord - previous.xCoord) * partial, (now.yCoord - previous.yCoord) * partial, (now.zCoord - previous.zCoord) * partial
            );
            this.renderEsp(this.currentTarget, position, this.targetESP, this.classicColor, this.lineWidthTarget, partial);
            if (out && (!this.onlyInThirdPerson.isToggled() || this.mc.gameSettings.thirdPersonView != 0)) {
               this.renderEsp(this.mc.thePlayer, this.selfServer, this.playerESP, this.classicColor2, this.lineWidthMe, partial);
            }
         } finally {
            this.rendering = false;
         }

         return this.collectPending(false);
      } else {
         return this.collectPending(false);
      }
   }

   private void renderEsp(EntityLivingBase entity, Vec3 position, SliderSetting style, ColorSetting color, SliderSetting width, float partial) {
      if (style.getInput() != 0.0 && position != null) {
         RenderManager renderer = this.mc.getRenderManager();
         if (renderer != null) {
            GL11.glPushAttrib(1048575);
            GL11.glPushMatrix();
            ItemStack[] equipment = new ItemStack[5];

            try {
               GL11.glDisable(2929);
               GL11.glEnable(3042);
               GL11.glBlendFunc(770, 771);
               double x = position.xCoord - renderer.viewerPosX;
               double y = position.yCoord - renderer.viewerPosY;
               double z = position.zCoord - renderer.viewerPosZ;
               if (style.getInput() == 1.0) {
                  GL11.glDisable(3553);
                  GL11.glLineWidth(Math.max(1.0F, (float)width.getInput()));
                  GL11.glColor4f(color.getRed() / 255.0F, color.getGreen() / 255.0F, color.getBlue() / 255.0F, 1.0F);
                  AxisAlignedBB bounds = entity.getEntityBoundingBox()
                     .offset(
                        position.xCoord - entity.posX - renderer.viewerPosX,
                        position.yCoord - entity.posY - renderer.viewerPosY,
                        position.zCoord - entity.posZ - renderer.viewerPosZ
                     );
                  RenderGlobal.drawSelectionBoundingBox(bounds);
               } else {
                  if (style.getInput() == 2.0) {
                     for (int i = 0; i < equipment.length; i++) {
                        equipment[i] = entity.getEquipmentInSlot(i);
                        entity.setCurrentItemOrArmor(i, null);
                     }
                  }

                  EntityRenderRuntime.renderWithPosition(renderer, entity, x, y, z, entity.rotationYaw, partial);
               }
            } finally {
               if (style.getInput() == 2.0) {
                  for (int i = 0; i < equipment.length; i++) {
                     entity.setCurrentItemOrArmor(i, equipment[i]);
                  }
               }

               GL11.glPopMatrix();
               GL11.glPopAttrib();
            }
         }
      }
   }

   private synchronized void enableLocked() {
      this.enableInternal();
   }

   private void enableInternal() {
      this.attackedTarget = false;
      this.backtracking = false;
      this.delayBetweenBacktrack.nextValue();
      this.incomingReady = true;
      this.outgoingReady = true;
      this.lagTrackActive = false;
      this.gommeLagTicks = 0;
      this.gommeDelaying = false;
      this.currentDelayMs = randomInt(this.backTrackTime.getMinValue(), this.backTrackTime.getMaxValue());
      this.maxHitRange.nextValue();
      this.maxLagPackets.nextValue();
      this.pingDelay.nextValue();
      this.pingModeActive = true;
   }

   public void onPacketDelay2(AugustusBacktrack.DelayDecision event) {
      Packet packet = event.getPacket();
      EntityPlayerSP thePlayer = this.mc.thePlayer;
      WorldClient theWorld = this.mc.theWorld;
      if (thePlayer != null && packet instanceof S12PacketEntityVelocity && ((S12PacketEntityVelocity)packet).getEntityID() == thePlayer.getEntityId()) {
         this.setReceivedVelocity(true);
         this.setWaitingForHurtTime(true);
      }

      if (this.wasDelayingIncoming && !this.incomingActive) {
         this.maxHitRange.nextValue();
      }

      this.wasDelayingIncoming = this.incomingActive;
      switch (this.mode.getSelectedOption()) {
         case "ClassicBackTrack":
            if (this.dynamicClassic.isToggled() && this.classicBacktrackActive) {
               double d = 3.0;
               event.setDelayedWithTarget(true, this.currentTarget, d);
            } else {
               event.setDelayed(this.classicBacktrackActive);
            }
            break;
         case "BackTrack":
            EntityLivingBase currentTarget3 = this.currentTarget;
            this.setSuffix(Math.max(0, this.currentDelayMs) + " ms");
            if (theWorld == null || thePlayer == null || thePlayer.ticksExisted < 10 || theWorld.loadedEntityList == null) {
               return;
            }

            if (currentTarget3 != null) {
               Vec3 serverEntityPos = this.getServerEntityPos(currentTarget3);
               double[] doubles;
               if (this.predict.isToggled()
                  && (
                     this.track(currentTarget3).real.xCoord != serverEntityPos.xCoord
                        || this.track(currentTarget3).real.yCoord != serverEntityPos.yCoord
                        || this.track(currentTarget3).real.zCoord != serverEntityPos.zCoord
                  )) {
                  synchronized (this.predictedTargetPos) {
                     doubles = this.predictedTargetPos;
                  }
               } else {
                  doubles = new double[]{
                     this.track(currentTarget3).real.xCoord, this.track(currentTarget3).real.yCoord, this.track(currentTarget3).real.zCoord
                  };
               }

               AxisAlignedBB box = box(currentTarget3, serverEntityPos);
               double d2 = doubles[0];
               double d3 = doubles[1];
               AxisAlignedBB box2 = box(currentTarget3, d2, d3, doubles[2]);
               Vec3 nearestPointInBox = this.nearest(thePlayer, box);
               Vec3 nearestPointInBox2 = this.nearest(thePlayer, box2);
               Vec3 positionEyes = thePlayer.getPositionEyes(1.0F);
               if (this.passesClickCheck()
                  && this.checkHurtTimeCondition(thePlayer)
                  && this.betweenBacktracksTimer.reached2(this.delayBetweenBacktrack.getLastIntValue())
                  && this.checkAbortAndStartDistance(thePlayer, this.incomingActive, currentTarget3)) {
                  d3 = positionEyes.distanceTo(nearestPointInBox2);
                  if (this.exceedsDistanceThreshold(d3, positionEyes.distanceTo(nearestPointInBox)) && this.isWithinMaxHitRange(thePlayer, currentTarget3)) {
                     long currentDelayMs2 = this.currentDelayMs;
                     if (!this.backtrackDurationTimer.reached2(currentDelayMs2)) {
                        if (this.dynamic.isToggled()) {
                           if (this.incomingActive || positionEyes.distanceTo(nearestPointInBox2) > 3.0) {
                              event.setDelayedWithTarget(true, currentTarget3, 3.0);
                           }
                        } else {
                           event.setDelayed(true);
                        }
                     }
                  }
               }
            }

            this.backtracking = event.isDelayed();
            if (event.isDelayed() && !this.wasBacktracking) {
               this.delayBetweenBacktrack.nextValue();
            }

            if (!event.isDelayed()) {
               this.attackedTarget = false;
               if (this.wasBacktracking || this.currentDelayMs <= 0) {
                  if (this.calculateWithOwnPing.isToggled()) {
                     this.currentDelayMs = Math.max(0, randomInt(this.backTrackTime.getMinValue(), this.backTrackTime.getMaxValue()) - this.ownPing());
                  } else {
                     this.currentDelayMs = randomInt(this.backTrackTime.getMinValue(), this.backTrackTime.getMaxValue());
                  }

                  this.betweenBacktracksTimer.reset();
               }

               this.backtrackDurationTimer.reset();
            }

            this.wasBacktracking = event.isDelayed();
            break;
         case "LagTrack":
            if (theWorld == null || thePlayer == null || thePlayer.ticksExisted < 10 || theWorld.loadedEntityList == null) {
               return;
            }

            this.updateLagTrackState();
            event.setDelayed(this.lagTrackActive);
            this.backtracking = this.lagTrackActive;
            this.incomingReady = !event.isDelayed();
            break;
         case "Ping":
            EntityLivingBase currentTarget4 = this.currentTarget;
            this.setSuffix(this.pingDelay.getLastIntValue() + " ms");
            if (currentTarget4 != null
               && theWorld != null
               && thePlayer != null
               && thePlayer.ticksExisted >= 10
               && theWorld.loadedEntityList != null
               && this.track(currentTarget4).smooth != null) {
               Vec3 positionEyes2 = thePlayer.getPositionEyes(1.0F);
               Vec3 vec = nearest(positionEyes2, box(currentTarget4, this.getServerEntityPos(currentTarget4)));
               double realPosZ = this.track(currentTarget4).real.zCoord;
               double realPosY = this.track(currentTarget4).real.yCoord;
               Vec3 vec2 = nearest(positionEyes2, box(currentTarget4, this.track(currentTarget4).real.xCoord, realPosY, realPosZ));
               if (this.exceedsDistanceThreshold(positionEyes2.distanceTo(vec2), positionEyes2.distanceTo(vec))
                  && this.betweenBacktracksTimer.reached(this.delayBetweenBacktrackPing.getInput())
                  && this.checkHurtTimeCondition(thePlayer)
                  && this.checkAbortAndStartDistance(thePlayer, this.incomingActive, currentTarget4)
                  && this.isWithinMaxHitRange(thePlayer, currentTarget4)) {
                  if (this.dynamicPing.isToggled()) {
                     if (this.incomingActive || positionEyes2.distanceTo(vec2) > 3.0) {
                        event.setIncomingDelayWithTarget(this.pingDelay.getLastIntValue(), currentTarget4, 3.0);
                     }
                  } else {
                     event.setIncomingDelayMs(this.pingDelay.getLastIntValue());
                  }

                  this.pingModeActive = true;
                  this.backtracking = true;
                  return;
               }

               this.attackedTarget = false;
               if (this.pingModeActive) {
                  this.betweenBacktracksTimer.reset();
                  this.pingDelay.nextValue();
                  if (this.calculateWithOwnPingPing.isToggled()) {
                     this.pingDelay.setLastValue(Math.max(0, this.pingDelay.getLastIntValue() - this.ownPing()));
                  }
               }

               this.pingModeActive = false;
               this.backtracking = false;
            }
      }
   }

   private boolean checkAbortAndStartDistance(EntityPlayerSP player2, boolean flag, EntityLivingBase entity) {
      Vec3 positionEyes = player2.getPositionEyes(1.0F);
      if (flag) {
         if (this.abortCriterion.getSelectedOption().equals("None")) {
            return true;
         } else if (this.abortCriterion.getSelectedOption().equals("OnAttack") && !this.attackedTarget) {
            return true;
         } else {
            return !this.abortCriterion.getSelectedOption().equals("OnRange")
               ? false
               : positionEyes.distanceTo(this.nearest(player2, entity)) > this.stopOnAttackRange.getInput()
                  || entity.hurtTime > this.stopOnAttackMaxHurtTime.getInput();
         }
      } else {
         boolean flag2 = true;
         if (this.abortCriterion.getSelectedOption().equals("OnRange")) {
            flag2 = positionEyes.distanceTo(this.nearest(player2, entity)) > this.stopOnAttackRange.getInput()
               || entity.hurtTime > this.stopOnAttackMaxHurtTime.getInput();
         }

         double realPosZ = this.track(entity).real.zCoord;
         double realPosY = this.track(entity).real.yCoord;
         Vec3 vec = nearest(positionEyes, box(entity, this.track(entity).real.xCoord, realPosY, realPosZ));
         return (!this.checkStartDistance.isToggled() || positionEyes.distanceTo(vec) > this.startDistance.getInput()) && flag2;
      }
   }

   private boolean isWithinMaxHitRange(EntityPlayerSP player2, EntityLivingBase entity) {
      return this.selfServer.distanceTo(this.track(entity).real) < this.maxHitRange.getLastValue();
   }

   public boolean isWithinServerHitRange(EntityLivingBase entity) {
      double d = this.mc.thePlayer.canEntityBeSeen(entity) ? 6.0 : Math.min(6.0, this.getEffectiveReach());
      return this.selfServer.distanceTo(this.track(entity).real) < d;
   }

   public void onTick() {
      if (this.stopBackTrackAtHurtTime.isToggled()) {
         if (this.mc.thePlayer.hurtTime == 10) {
            this.setWaitingForHurtTime(false);
         } else if (this.mc.thePlayer.hurtTime == 0) {
            this.setReceivedVelocity(false);
         }
      }

      if (this.mode.getSelectedOption().equals("ClassicBackTrack") && this.currentTarget != null) {
         this.setSuffix(Math.max(0, this.classicBackTrackDelay.getLastIntValue()) + " ms");
         double posZ = this.currentTarget.posZ;
         double posY = this.currentTarget.posY;
         double posX = this.currentTarget.posX;
         AxisAlignedBB box = box(this.currentTarget, posX, posY, posZ);
         double realPosZ = this.track(this.currentTarget).real.zCoord;
         double realPosY = this.track(this.currentTarget).real.yCoord;
         double realPosX = this.track(this.currentTarget).real.xCoord;
         AxisAlignedBB box2 = box(this.currentTarget, realPosX, realPosY, realPosZ);
         Vec3 nearestPointInBox = this.nearest(box);
         Vec3 nearestPointInBox2 = this.nearest(box2);
         Vec3 positionEyes = this.mc.thePlayer.getPositionEyes(1.0F);
         double d = this.previousSelf.xCoord + (this.selfServer.xCoord - this.previousSelf.xCoord) / 3.0;
         double d2 = this.previousSelf.yCoord + (this.selfServer.yCoord - this.previousSelf.yCoord) / 3.0;
         double d3 = this.previousSelf.zCoord + (this.selfServer.zCoord - this.previousSelf.zCoord) / 3.0;
         AxisAlignedBB box3 = box(this.mc.thePlayer, d, d2, d3);
         Vec3 positionEyes2 = this.currentTarget.getPositionEyes(1.0F);
         Vec3 vec = nearest(positionEyes2, box3);
         if ((!this.onlyWhenNeed.isToggled() || positionEyes2.distanceTo(vec) > 3.0 || this.mc.thePlayer.hurtTime < 8 && this.mc.thePlayer.hurtTime > 3)
            && this.passesClickCheck()
            && this.exceedsDistanceThreshold(positionEyes.distanceTo(nearestPointInBox2), positionEyes.distanceTo(nearestPointInBox))) {
            EntityLivingBase currentTarget2 = this.currentTarget;
            if (this.isWithinMaxHitRange(this.mc.thePlayer, currentTarget2)
               && !this.backtrackDurationTimer.reached2(this.classicBackTrackDelay.getLastIntValue())) {
               if (!this.dynamicClassic.isToggled() || this.incomingActive || positionEyes.distanceTo(nearestPointInBox2) > 3.0) {
                  this.classicBacktrackActive = true;
               }

               return;
            }
         }

         if (this.incomingActive) {
            this.receiveMarker();
         }

         this.classicBacktrackActive = false;
         this.backtrackDurationTimer.reset();
         this.classicBackTrackDelay.nextValue();
      } else {
         this.classicBacktrackActive = false;
      }
   }

   public void onTick3() {
      EntityLivingBase currentTarget2 = this.currentTarget;
      this.currentTarget = this.findTarget();
      switch (this.mode.getSelectedOption()) {
         case "BackTrack":
            if (this.currentTarget != null) {
               synchronized (this.predictedTargetPos) {
                  this.setPredictedTargetPos(AugustusPrediction.predict(this.mc, this.currentTarget, this.track(this.currentTarget)));
               }
            }
            break;
         case "Gomme":
            this.setSuffix(this.lagPackets.getInput() + "");
            if (this.elapsedTicks >= 1 && this.mc.theWorld != null) {
               this.gommeLagTicks = this.gommeLagTicks + this.elapsedTicks;
               boolean flag = false;
               if (this.currentTarget != null && this.mc.thePlayer != null && this.mc.theWorld != null) {
                  double posZ = this.currentTarget.posZ;
                  double posY = this.currentTarget.posY;
                  double posX = this.currentTarget.posX;
                  Vec3 nearestPointInBox = this.nearest(box(this.currentTarget, posX, posY, posZ));
                  double realPosZ = this.track(this.currentTarget).real.zCoord;
                  double realPosY = this.track(this.currentTarget).real.yCoord;
                  double realPosX = this.track(this.currentTarget).real.xCoord;
                  Vec3 nearestPointInBox2 = this.nearest(box(this.currentTarget, realPosX, realPosY, realPosZ));
                  Vec3 positionEyes = this.mc.thePlayer.getPositionEyes(1.0F);
                  EntityLivingBase currentTarget3 = this.currentTarget;
                  boolean gommeDelaying2 = this.gommeDelaying;
                  boolean flag2 = this.checkAbortAndStartDistance(this.mc.thePlayer, gommeDelaying2, currentTarget3);
                  if (this.passesClickCheck()
                     && this.checkHurtTimeCondition(this.mc.thePlayer)
                     && this.exceedsDistanceThreshold(positionEyes.distanceTo(nearestPointInBox2), positionEyes.distanceTo(nearestPointInBox))
                     && flag2) {
                     EntityLivingBase currentTarget4 = this.currentTarget;
                     if (this.isWithinMaxHitRange(this.mc.thePlayer, currentTarget4)
                        && this.mc.thePlayer.getDistanceToEntity(this.currentTarget)
                           < new Vec3(this.mc.thePlayer.prevPosX, this.mc.thePlayer.prevPosY, this.mc.thePlayer.prevPosZ)
                              .distanceTo(new Vec3(this.currentTarget.posX, this.currentTarget.posY, this.currentTarget.posZ))) {
                        flag = true;
                     }
                  }
               }

               if (flag && !this.gommeAttacked && !(this.gommeLagTicks > this.lagPackets.getInput())) {
                  this.backtracking = false;
                  this.gommeDelaying = true;
               } else {
                  this.attackedTarget = false;
                  if (this.mc.getNetHandler() != null && this.mc.getNetHandler().getNetworkManager() != null) {
                     this.sendMarker();
                  }

                  this.backtracking = true;
                  this.gommeDelaying = false;
                  this.gommeLagTicks = 0;
                  this.gommeAttacked = false;
               }
            }
      }
   }

   public void onPacketDelay(AugustusBacktrack.DelayDecision event) {
      Packet packet = event.getPacket();
      EntityLivingBase currentTarget2 = this.currentTarget;
      if (this.abortCriterion.getSelectedOption().equals("OnAttack") && currentTarget2 != null) {
         if (this.fixPacketOrder.isToggled()
            && (
               packet instanceof C07PacketPlayerDigging
                     && (
                        ((C07PacketPlayerDigging)packet).getStatus() == Action.DROP_ALL_ITEMS
                           || ((C07PacketPlayerDigging)packet).getStatus() == Action.DROP_ITEM
                           || ((C07PacketPlayerDigging)packet).getStatus() == Action.RELEASE_USE_ITEM
                     )
                  || packet instanceof C16PacketClientStatus && ((C16PacketClientStatus)packet).getStatus() == EnumState.OPEN_INVENTORY_ACHIEVEMENT
                  || packet instanceof C0BPacketEntityAction
                     && ((C0BPacketEntityAction)packet).getAction() == net.minecraft.network.play.client.C0BPacketEntityAction.Action.OPEN_INVENTORY
                  || packet instanceof C08PacketPlayerBlockPlacement
                     && ((C08PacketPlayerBlockPlacement)packet).getPlacedBlockDirection() == 255
                     && ((C08PacketPlayerBlockPlacement)packet).getPlacedBlockOffsetX() == 0.0F
                     && ((C08PacketPlayerBlockPlacement)packet).getPlacedBlockOffsetY() == 0.0F
                     && ((C08PacketPlayerBlockPlacement)packet).getPlacedBlockOffsetZ() == 0.0F
                  || packet instanceof C0APacketAnimation
            )) {
            event.setDelayed(true);
         }

         if (packet instanceof C02PacketUseEntity
            && ((C02PacketUseEntity)packet).getAction() == net.minecraft.network.play.client.C02PacketUseEntity.Action.ATTACK
            && this.stopOnAttackMaxHurtTime.getInput() >= currentTarget2.hurtTime) {
            this.attackedTarget = true;
         }
      }

      switch (this.mode.getSelectedOption()) {
         case "LagTrack":
            this.setSuffix(this.maxLagPackets.getLastIntValue() + "");
            EntityPlayerSP thePlayer = this.mc.thePlayer;
            WorldClient theWorld = this.mc.theWorld;
            if (theWorld == null || thePlayer == null || thePlayer.ticksExisted < 10 || theWorld.loadedEntityList == null) {
               return;
            }

            if (packet instanceof C02PacketUseEntity) {
               this.attackSentInLag = true;
            }

            if (packet instanceof C03PacketPlayer && this.attackSentInLag) {
               this.movePacketSentAfterAttack = true;
            }

            if (this.lagTrackActive && this.countMode.getSelectedOption().equals("MovePacket") && packet instanceof C03PacketPlayer) {
               this.lagPacketCount++;
            }

            event.setDelayed(this.lagTrackActive);
            this.outgoingReady = !event.isDelayed();
            break;
         case "Gomme":
            if (packet instanceof C02PacketUseEntity) {
               this.gommeAttacked = true;
            }

            if (this.gommeDelaying) {
               event.setDelayed(true);
            }
      }
   }

   public void onGameLoop(AugustusBacktrack.LoopDecision event) {
      switch (this.mode.getSelectedOption()) {
         case "BackTrack":
            long currentDelayMs2 = this.currentDelayMs;
            if (this.backtrackDurationTimer.reached2(currentDelayMs2) && this.forceDelay.isToggled() && this.incomingActive) {
               this.receiveMarker();
            }
            break;
         case "LagTrack":
            if (this.mc.theWorld == null || this.mc.thePlayer == null || this.mc.thePlayer.ticksExisted < 10 || this.mc.theWorld.loadedEntityList == null) {
               return;
            }

            if (this.countMode.getSelectedOption().equals("Tick")) {
               if (this.elapsedTicks >= 1 && this.effectiveLagPackets > this.maxLagPackets.getLastIntValue()) {
                  this.receiveMarker();
               }

               this.lagPacketCount = this.lagPacketCount + this.elapsedTicks;
            }
            break;
         case "Gomme":
            event.setAllowSkipRender(true);
            if (this.gommeDelaying) {
               event.setSkipRender(true);
            }
      }
   }

   private boolean passesClickCheck() {
      return Mouse.isCreated() && Mouse.isButtonDown(0) || !this.clickCheck.isToggled();
   }

   private boolean checkHurtTimeCondition(EntityPlayerSP player2) {
      if (!this.stopBackTrackAtHurtTime.isToggled()) {
         this.setWaitingForHurtTime(false);
         this.setReceivedVelocity(false);
         return true;
      }

      if (this.isReceivedVelocity() && this.isWaitingForHurtTime()) {
         return false;
      }

      if (!this.isReceivedVelocity()) {
         return true;
      }

      boolean flag3 = player2.hurtTime <= this.continueWithBackTrackAtHurtTime.getInput();
      if (flag3) {
         this.setReceivedVelocity(false);
      }

      return flag3;
   }

   private void updateLagTrackState() {
      boolean lagTrackActive2 = this.lagTrackActive;
      this.lagTrackActive = this.shouldContinueLagTrack();
      if (this.movePacketSentAfterAttack && this.attackSentInLag) {
         this.attackSentInLag = false;
         this.movePacketSentAfterAttack = false;
         this.lagTrackActive = false;
      }

      if (!this.lagTrackActive && lagTrackActive2) {
         this.betweenLagsTimer.reset();
      }

      if (!this.lagTrackActive) {
         this.lagPacketCount = 0;
      }
   }

   private boolean shouldContinueLagTrack() {
      EntityLivingBase currentTarget2 = this.currentTarget;
      EntityPlayerSP thePlayer = this.mc.thePlayer;
      if (currentTarget2 != null && thePlayer != null && this.mc.theWorld != null) {
         double realPosX = this.track(currentTarget2).real.xCoord;
         double realPosY = this.track(currentTarget2).real.yCoord;
         double realPosZ = this.track(currentTarget2).real.zCoord;
         AxisAlignedBB box = box(currentTarget2, this.getServerEntityPos(currentTarget2));
         AxisAlignedBB box2 = box(currentTarget2, realPosX, realPosY, realPosZ);
         Vec3 nearestPointInBox = this.nearest(box);
         Vec3 nearestPointInBox2 = this.nearest(box2);
         Vec3 positionEyes = thePlayer.getPositionEyes(1.0F);
         boolean flag = this.checkAbortAndStartDistance(thePlayer, this.lagTrackActive, currentTarget2);
         if (this.calculateWithOwnPingLagTrack.isToggled()) {
            this.effectiveLagPackets = (int)(Math.max(0, this.lagPacketCount * 50 - this.ownPing()) / 50.0);
         } else {
            this.effectiveLagPackets = this.lagPacketCount;
         }

         if (this.passesClickCheck()
            && this.checkHurtTimeCondition(thePlayer)
            && this.betweenLagsTimer.reached(this.delayBetweenLags.getInput())
            && (this.outgoingReady && this.incomingReady || this.lagTrackActive)
            && flag
            && this.exceedsDistanceThreshold(positionEyes.distanceTo(nearestPointInBox2), positionEyes.distanceTo(nearestPointInBox))
            && this.isWithinMaxHitRange(thePlayer, currentTarget2)
            && this.effectiveLagPackets <= this.maxLagPackets.getLastIntValue()) {
            this.maxLagPackets.nextValue();
            if (this.outgoingReady && this.incomingReady) {
               this.lagPacketCount = 0;
            }

            return true;
         }
      }

      this.attackedTarget = false;
      return false;
   }

   public void setPredictedTargetPos(double[] doubles) {
      this.predictedTargetPos[0] = doubles[0];
      this.predictedTargetPos[1] = doubles[1];
      this.predictedTargetPos[2] = doubles[2];
   }

   private synchronized boolean isReceivedVelocity() {
      return this.receivedVelocity;
   }

   private synchronized void setReceivedVelocity(boolean flag) {
      this.receivedVelocity = flag;
   }

   private synchronized boolean isWaitingForHurtTime() {
      return this.waitingForHurtTime;
   }

   private synchronized void setWaitingForHurtTime(boolean flag) {
      this.waitingForHurtTime = flag;
   }

   private boolean exceedsDistanceThreshold(double d, double d2) {
      return d > d2 + this.threshold.getInput();
   }

   private final class ClockTimer {
      private long last = AugustusBacktrack.this.clock.getAsLong();

      ClockTimer() {
      }

      boolean reached(double value) {
         return Math.max(0L, AugustusBacktrack.this.clock.getAsLong() - this.last) >= value;
      }

      boolean reached2(long value) {
         return this.reached(value);
      }

      void reset() {
         this.last = AugustusBacktrack.this.clock.getAsLong();
      }
   }

   private static final class DelayDecision {
      final Packet<?> packet;
      boolean delayed;
      int delay = -1;
      EntityLivingBase target;
      double range;

      DelayDecision(Packet<?> packet) {
         this.packet = packet;
      }

      Packet<?> getPacket() {
         return this.packet;
      }

      void setDelayed(boolean value) {
         this.delayed |= value;
      }

      boolean isDelayed() {
         return this.delayed;
      }

      void setDelayedWithTarget(boolean value, EntityLivingBase entity, double distance) {
         if (value) {
            this.delayed = true;
            this.target = entity;
            this.range = distance;
         }
      }

      void setIncomingDelayWithTarget(int delay, EntityLivingBase entity, double distance) {
         this.delay = delay;
         this.target = entity;
         this.range = distance;
      }

      void setIncomingDelayMs(int delay) {
         this.delay = delay;
      }
   }

   final class DelayRange {
      final SliderSetting min;
      final SliderSetting max;
      private final double step;
      private double last;

      DelayRange(String name, double low, double high, double minimum, double maximum, double step) {
         this.step = step;
         this.min = AugustusBacktrack.this.number(name + " min", low, minimum, maximum, step);
         this.max = AugustusBacktrack.this.number(name + " max", high, minimum, maximum, step);
         AugustusBacktrack.this.ranges.add(this);
         this.nextValue();
      }

      double getMinValue() {
         return Math.min(this.min.getInput(), this.max.getInput());
      }

      double getMaxValue() {
         return Math.max(this.min.getInput(), this.max.getInput());
      }

      double nextValue() {
         double low = this.getMinValue();
         double high = this.getMaxValue();
         this.last = low == high ? low : (this.step == 1.0 ? AugustusBacktrack.randomInt(low, high) : ThreadLocalRandom.current().nextDouble(low, high));
         return this.last;
      }

      double getLastValue() {
         return this.last;
      }

      int getLastIntValue() {
         return (int)this.last;
      }

      void setLastValue(double value) {
         this.last = value;
      }
   }

   private static final class Incoming {
      final Packet<?> packet;
      final long received;
      final EntityLivingBase entity;
      final Vec3 position;

      Incoming(Packet<?> packet, long received, EntityLivingBase entity, Vec3 position) {
         this.packet = packet;
         this.received = received;
         this.entity = entity;
         this.position = position;
      }
   }

   private static final class LoopDecision {
      boolean skip;

      LoopDecision() {
      }

      void setAllowSkipRender(boolean value) {
      }

      void setSkipRender(boolean value) {
         this.skip = value;
      }
   }

   private static final class Marker implements Packet<INetHandler> {
      Marker() {
      }

      @Override
      public void readPacketData(PacketBuffer data) {
      }

      @Override
      public void writePacketData(PacketBuffer data) {
      }

      @Override
      public void processPacket(INetHandler handler) {
      }
   }

   private static final class Pending {
      final List<Packet<?>> incoming;
      final List<Packet<?>> outgoing;
      final EventLoop loop;
      final WorldClient world;
      final NetHandlerPlayClient handler;
      final long generation;

      Pending(List<Packet<?>> incoming, List<Packet<?>> outgoing, EventLoop loop, WorldClient world, NetHandlerPlayClient handler, long generation) {
         this.incoming = incoming;
         this.outgoing = outgoing;
         this.loop = loop;
         this.world = world;
         this.handler = handler;
         this.generation = generation;
      }
   }

   static final class Tracked {
      Vec3 real;
      Vec3 previous;
      Vec3 older;
      Vec3 raw;
      Vec3 previousRaw;
      Vec3 smooth;
      Vec3 previousSmooth;
      int increments;

      Tracked(Vec3 position) {
         this.real = this.previous = this.older = this.raw = this.previousRaw = this.smooth = this.previousSmooth = position;
      }

      void move(Vec3 position) {
         this.older = this.previous;
         this.previous = this.real;
         this.real = position;
         this.increments = 3;
      }

      void tick() {
         this.previousRaw = this.raw;
         this.raw = this.real;
         this.previousSmooth = this.smooth;
         if (this.increments > 0) {
            this.smooth = this.smooth
               .addVector(
                  (this.real.xCoord - this.smooth.xCoord) / this.increments,
                  (this.real.yCoord - this.smooth.yCoord) / this.increments,
                  (this.real.zCoord - this.smooth.zCoord) / this.increments
               );
            this.increments--;
         }
      }
   }
}
