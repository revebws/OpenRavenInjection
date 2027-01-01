package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import io.github.raveninjection.client.event.game.WorldEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.PacketUtils;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.block.Block;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityEnderPearl;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.init.Items;
import net.minecraft.item.ItemEnderPearl;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.network.play.client.C16PacketClientStatus.EnumState;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S37PacketStatistics;
import net.minecraft.network.play.server.S40PacketDisconnect;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import org.lwjgl.opengl.GL11;

public class AntiPearl extends Module {
   private static final double PEARL_GRAVITY = 0.03;
   private static final double PEARL_DRAG = 0.99;
   private static final double PEARL_ENGAGE_RANGE = 96.0;
   private static final double FIREBALL_CENTER = 0.5;
   private static final int SUB_STEPS = 4;
   private static final int PITCH_ITERATIONS = 10;
   private static final long SLOT_SETTLE_MS = 60L;
   private static final double SPAWN_DELAY_BASE = 1.5;
   private static final double OWN_PEARL_RADIUS = 2.5;
   private static final int OWN_PEARL_TICKS = 20;
   private static final long MAX_SPAWN_DELAY = 8L;
   private static final String[] TARGET_MODES = new String[]{"Any pearl", "Incoming only", "Outgoing only"};
   private final SliderSetting targetMode;
   private final SliderSetting maxTicks;
   private final SliderSetting minDistance;
   private final SliderSetting launchSpeed;
   private final SliderSetting acceleration;
   private final SliderSetting drag;
   private final SliderSetting gravity;
   private final SliderSetting maxMiss;
   private final SliderSetting shots;
   private final SliderSetting shotDelay;
   private final SliderSetting spawnHeight;
   private final SliderSetting selfLead;
   private final SliderSetting extraLead;
   private final SliderSetting latency;
   private final ButtonSetting autoSwitch;
   private final ButtonSetting requireHeldFireball;
   private final ButtonSetting renderPrediction;
   private final ButtonSetting messages;
   private EntityEnderPearl trackedPearl;
   private int trackedPearlId = -1;
   private int shotsFired;
   private long lastShotAt;
   private long slotSwitchAt;
   private boolean shotPending;
   private long shotPendingAt;
   private long lastReportAt;
   private boolean pendingFire;
   private volatile boolean pendingReset;
   private volatile boolean pendingCancelShot;
   private long preTicks;
   private final List<Long> pendingShotTicks = new ArrayList<>();
   private final HashSet<Integer> seenFireballs = new HashSet<>();
   private final List<Double> delaySamples = new ArrayList<>();
   private double measuredLatency = -1.0;
   private double lastSpawnDelay = -1.0;
   private volatile double statsSentMs = -1.0;
   private volatile double measuredPingMs = -1.0;
   private double nextProbeMs;
   private String lastServerIp = "";
   private final List<Vec3> recentEyes = new ArrayList<>();
   private long heldPearlTick = -100000L;
   private final HashSet<Integer> checkedPearls = new HashSet<>();
   private final HashSet<Integer> ownPearls = new HashSet<>();
   private Vec3 prevPearlStep;
   private boolean pearlCorrected;
   private int pearlGoodSteps;
   private double spawnLag = 1.0;
   private float aimYaw;
   private float aimPitch;
   private int solutionTick = -1;
   private double solutionDistance;
   private double solutionMiss;
   private double bestMissSeen;
   private double lastLatencyTicks;
   private Vec3 lastPearlPos;
   private Vec3 lastPearlMotion;
   private double closestFireball = -1.0;
   private int pearlTicks;
   private List<Vec3> pearlPathDebug = new ArrayList<>();
   private List<Vec3> firePathDebug = new ArrayList<>();
   private Vec3 aimPointDebug;
   private volatile List<Vec3> shownPearlPath = new ArrayList<>();
   private volatile List<Vec3> shownFirePath = new ArrayList<>();
   private volatile Vec3 shownAim;

   public AntiPearl() {
      super("AntiPearl", category.player);
      this.liteModule = true;
      this.closetModule = true;
      this.registerSetting(this.targetMode = new SliderSetting("Target", 0, TARGET_MODES));
      this.registerSetting(this.maxTicks = new SliderSetting("Max ticks", "t", 90.0, 5.0, 150.0, 5.0));
      this.registerSetting(this.minDistance = new SliderSetting("Min distance", "m", 1.0, 1.0, 12.0, 0.5));
      this.registerSetting(this.launchSpeed = new SliderSetting("Launch speed", 1.0, 0.0, 3.0, 0.1));
      this.registerSetting(this.acceleration = new SliderSetting("Acceleration", 0.1, 0.0, 0.3, 0.01));
      this.registerSetting(this.drag = new SliderSetting("Drag", 0.95, 0.8, 1.0, 0.01));
      this.registerSetting(this.gravity = new SliderSetting("Gravity", 0.0, 0.0, 0.05, 0.005));
      this.registerSetting(this.maxMiss = new SliderSetting("Max miss", "m", 1.2, 0.2, 5.0, 0.1));
      this.registerSetting(this.shots = new SliderSetting("Shots", 2.0, 1.0, 3.0, 1.0));
      this.registerSetting(this.shotDelay = new SliderSetting("Shot delay", "ms", 150.0, 100.0, 1000.0, 50.0));
      this.registerSetting(this.spawnHeight = new SliderSetting("Spawn height", "m", 1.6, 0.0, 1.8, 0.1));
      this.registerSetting(this.selfLead = new SliderSetting("Self lead", "%", 0.0, 0.0, 150.0, 10.0));
      this.registerSetting(this.extraLead = new SliderSetting("Extra lead", "t", 0.0, 0.0, 4.0, 0.5));
      this.registerSetting(this.latency = new SliderSetting("Latency", "ms", 0.0, 0.0, 600.0, 5.0));
      this.registerSetting(this.autoSwitch = new ButtonSetting("Auto switch", true));
      this.registerSetting(this.requireHeldFireball = new ButtonSetting("Require held fireball", false));
      this.registerSetting(this.renderPrediction = new ButtonSetting("Render prediction", false));
      this.registerSetting(this.messages = new ButtonSetting("Messages", true));
   }

   @Override
   public String getInfo() {
      return this.targetMode.getSelectedOption();
   }

   @Override
   public void onDisable() {
      this.resetState();
   }

   @SubscribeEvent
   public void onWorldUnload(WorldEvent.Unload unload) {
      if (unload.world == mc.theWorld) {
         this.resetState();
      }
   }

   @SubscribeEvent
   public void onReceivePacket(ReceivePacketEvent receivePacketEvent) {
      Packet packet = receivePacketEvent.getPacket();
      if (packet instanceof S01PacketJoinGame || packet instanceof S07PacketRespawn || packet instanceof S40PacketDisconnect) {
         this.pendingReset = true;
      } else if (packet instanceof S08PacketPlayerPosLook) {
         this.pendingCancelShot = true;
      } else if (packet instanceof S37PacketStatistics) {
         double statsSentMs2 = this.statsSentMs;
         if (statsSentMs2 >= 0.0) {
            double amount = Math.max(0.0, nowMs() - statsSentMs2 - 20.0);
            this.statsSentMs = -1.0;
            this.measuredPingMs = this.measuredPingMs < 0.0 ? amount : this.measuredPingMs * 0.6 + amount * 0.4;
         }
      }
   }

   @SubscribeEvent
   public void onSendPacket(SendPacketEvent sendPacketEvent) {
      if (!sendPacketEvent.isCanceled() && mc.isCallingFromMinecraftThread() && sendPacketEvent.getPacket() instanceof C08PacketPlayerBlockPlacement) {
         C08PacketPlayerBlockPlacement packet = (C08PacketPlayerBlockPlacement)sendPacketEvent.getPacket();
         if (isFireballStack(packet.getStack())) {
            this.pendingShotTicks.add(this.preTicks);
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void onPreUpdate(PreUpdateEvent preUpdateEvent) {
      this.preTicks++;
      if (this.pendingReset) {
         this.pendingReset = false;
         this.pendingCancelShot = false;
         this.resetState();
      } else if (this.pendingCancelShot) {
         this.pendingCancelShot = false;
         this.pendingFire = false;
         RotationHelper.get().releaseRotations(this);
      }

      if (Utils.nullCheck() && mc.playerController != null) {
         EntityPlayerSP thePlayer2 = mc.thePlayer;
         if (mc.currentScreen == null && !thePlayer2.isDead && !Scaffold.active) {
            this.probePing();
            this.trackOwnThrows(thePlayer2);
            this.measureSpawnDelay(thePlayer2);
            this.updateTrackedPearl(thePlayer2);
            this.updateShownPearlPath();
            long time = System.currentTimeMillis();
            if (this.shotPending) {
               if (this.isFireballNearby(thePlayer2)) {
                  this.shotPending = false;
                  if (this.messages.isToggled()) {
                     String text = this.lastSpawnDelay < 0.0
                        ? ""
                        : " &8(spawn delay " + (int)this.lastSpawnDelay + "t, lead " + Utils.round(this.latencyTicks(), 1) + "t)";
                     Utils.sendMessage("&8» &7fireball &b#" + this.shotsFired + " &7confirmed" + text);
                  }
               } else if (time - this.shotPendingAt > 500L) {
                  this.shotPending = false;
               }
            }

            if (this.pendingFire) {
               this.pendingFire = false;
               if (this.trackedPearl != null
                  && !this.trackedPearl.isDead
                  && this.shotsFired < (int)this.shots.getInput()
                  && !thePlayer2.isUsingItem()
                  && isFireballStack(thePlayer2.getHeldItem())
                  && Math.abs(MathHelper.wrapAngleTo180_float(RotationUtils.serverRotations[0] - this.aimYaw)) <= 2.0F
                  && Math.abs(RotationUtils.serverRotations[1] - this.aimPitch) <= 2.0F) {
                  RotationHelper.get().claimRotations(this, this.aimYaw, this.aimPitch, false);
                  RotationHelper.get().forceMovementFix = true;
                  mc.playerController.sendUseItem(thePlayer2, mc.theWorld, thePlayer2.getHeldItem());
                  this.shotsFired++;
                  this.lastShotAt = time;
                  this.shotPending = true;
                  this.shotPendingAt = time;
                  this.shownFirePath = this.firePathDebug;
                  this.shownAim = this.aimPointDebug;
                  if (this.messages.isToggled()) {
                     Utils.sendMessage(
                        "&8» &7shooting &b#"
                           + this.shotsFired
                           + " &7at &f"
                           + Utils.round(this.solutionDistance, 1)
                           + "m &7eta &f"
                           + this.solutionTick
                           + "t &7miss &f"
                           + Utils.round(this.solutionMiss, 2)
                           + " &7lead &f"
                           + Utils.round(this.lastLatencyTicks, 1)
                           + "t"
                     );
                  }

                  return;
               }

               RotationHelper.get().releaseRotations(this);
            }

            if (this.trackedPearl == null || this.trackedPearl.isDead || this.shotsFired >= (int)this.shots.getInput()) {
               RotationHelper.get().releaseRotations(this);
            } else if (this.requireHeldFireball.isToggled() && !isFireballStack(thePlayer2.getHeldItem())) {
               RotationHelper.get().releaseRotations(this);
            } else {
               int fireballSlot = this.findFireballSlot(thePlayer2);
               if (fireballSlot == -1) {
                  RotationHelper.get().releaseRotations(this);
                  if (this.messages.isToggled() && time - this.lastReportAt > 1000L) {
                     this.lastReportAt = time;
                     String fireballInInventory = this.findFireballInInventory(thePlayer2) >= 0 ? " &7(fireball is not in the hotbar)" : "";
                     Utils.sendMessage("&8» &7no fireball in hotbar" + fireballInInventory);
                  }
               } else if (!this.solveIntercept(thePlayer2)) {
                  RotationHelper.get().releaseRotations(this);
                  if (this.messages.isToggled() && time - this.lastReportAt > 1500L) {
                     this.lastReportAt = time;
                     double amount = this.bestMissSeen == Double.MAX_VALUE ? 0.0 : this.bestMissSeen;
                     Utils.sendMessage(
                        "&8» &7no solution &8| &7best miss &f" + Utils.round(amount, 2) + "m &8| &7lead &f" + Utils.round(this.lastLatencyTicks, 1) + "t"
                     );
                  }
               } else if (thePlayer2.inventory.currentItem != fireballSlot) {
                  RotationHelper.get().releaseRotations(this);
                  if (this.autoSwitch.isToggled() && time - this.slotSwitchAt >= 60L) {
                     Utils.switchSlot(fireballSlot, true);
                     this.slotSwitchAt = time;
                  }
               } else if (this.shotsFired > 0 && time - this.lastShotAt < (long)this.shotDelay.getInput()) {
                  RotationHelper.get().releaseRotations(this);
               } else {
                  float value = RotationUtils.serverRotations[0];
                  float value2 = RotationUtils.serverRotations[1];
                  float value3 = value + MathHelper.wrapAngleTo180_float(this.aimYaw - value);
                  float value4 = MathHelper.clamp_float(this.aimPitch, -90.0F, 90.0F);
                  float[] values = RotationUtils.fixRotation(value3, value4, value, value2);
                  this.aimYaw = values[0];
                  this.aimPitch = values[1];
                  RotationHelper.get().claimRotations(this, this.aimYaw, this.aimPitch, false);
                  RotationHelper.get().forceMovementFix = true;
                  this.pendingFire = true;
               }
            }
         } else {
            this.pendingFire = false;
            RotationHelper.get().releaseRotations(this);
         }
      } else {
         this.resetState();
      }
   }

   @SubscribeEvent
   public void onRenderWorld(RenderWorldLastEvent renderWorldLastEvent) {
      if (this.renderPrediction.isToggled() && Utils.nullCheck()) {
         List shownPearlPath2 = this.shownPearlPath;
         EntityEnderPearl trackedPearl2 = this.trackedPearl;
         if (trackedPearl2 != null && !trackedPearl2.isDead && shownPearlPath2 != null && !shownPearlPath2.isEmpty()) {
            Vec3 vec3 = interpolated(trackedPearl2, renderWorldLastEvent.partialTicks);
            ArrayList arrayList = new ArrayList(shownPearlPath2.size() + 1);
            arrayList.add(vec3);
            arrayList.addAll(shownPearlPath2);
            shownPearlPath2 = arrayList;
         }

         List shownFirePath2 = this.shownFirePath;
         Vec3 shownAim2 = this.shownAim;
         if (shownPearlPath2 != null && shownPearlPath2.size() >= 2 || shownFirePath2 != null && shownFirePath2.size() >= 2 || shownAim2 != null) {
            RenderManager renderManager = mc.getRenderManager();
            double viewerPosX2 = renderManager.viewerPosX;
            double viewerPosY2 = renderManager.viewerPosY;
            double viewerPosZ2 = renderManager.viewerPosZ;
            GL11.glPushAttrib(24581);
            GL11.glPushMatrix();

            try {
               GL11.glDisable(3553);
               GL11.glDisable(2896);
               GL11.glDisable(2929);
               GL11.glDepthMask(false);
               GL11.glEnable(3042);
               GL11.glBlendFunc(770, 771);
               GL11.glLineWidth(2.0F);
               this.drawPath(shownPearlPath2, -10496, viewerPosX2, viewerPosY2, viewerPosZ2);
               this.drawPath(shownFirePath2, -50384, viewerPosX2, viewerPosY2, viewerPosZ2);
               if (shownAim2 != null) {
                  this.drawLine(shownAim2.addVector(-0.35, 0.0, 0.0), shownAim2.addVector(0.35, 0.0, 0.0), -16711800, viewerPosX2, viewerPosY2, viewerPosZ2);
                  this.drawLine(shownAim2.addVector(0.0, -0.35, 0.0), shownAim2.addVector(0.0, 0.35, 0.0), -16711800, viewerPosX2, viewerPosY2, viewerPosZ2);
                  this.drawLine(shownAim2.addVector(0.0, 0.0, -0.35), shownAim2.addVector(0.0, 0.0, 0.35), -16711800, viewerPosX2, viewerPosY2, viewerPosZ2);
               }
            } finally {
               GL11.glPopMatrix();
               GL11.glPopAttrib();
            }
         }
      }
   }

   private void drawPath(List<Vec3> list, int index, double amount, double amount2, double amount3) {
      if (list != null && list.size() >= 2) {
         float value = (index >> 24 & 0xFF) / 255.0F;
         float value2 = (index >> 16 & 0xFF) / 255.0F;
         float value3 = (index >> 8 & 0xFF) / 255.0F;
         float value4 = (index & 0xFF) / 255.0F;
         Tessellator tessellator = Tessellator.getInstance();
         WorldRenderer worldRenderer = tessellator.getWorldRenderer();
         worldRenderer.begin(3, DefaultVertexFormats.POSITION_COLOR);

         for (Vec3 vec3 : list) {
            worldRenderer.pos(vec3.xCoord - amount, vec3.yCoord - amount2, vec3.zCoord - amount3).color(value2, value3, value4, value).endVertex();
         }

         tessellator.draw();
      }
   }

   private void drawLine(Vec3 vec3, Vec3 vec32, int index, double amount, double amount2, double amount3) {
      float value = (index >> 24 & 0xFF) / 255.0F;
      float value2 = (index >> 16 & 0xFF) / 255.0F;
      float value3 = (index >> 8 & 0xFF) / 255.0F;
      float value4 = (index & 0xFF) / 255.0F;
      Tessellator tessellator = Tessellator.getInstance();
      WorldRenderer worldRenderer = tessellator.getWorldRenderer();
      worldRenderer.begin(1, DefaultVertexFormats.POSITION_COLOR);
      worldRenderer.pos(vec3.xCoord - amount, vec3.yCoord - amount2, vec3.zCoord - amount3).color(value2, value3, value4, value).endVertex();
      worldRenderer.pos(vec32.xCoord - amount, vec32.yCoord - amount2, vec32.zCoord - amount3).color(value2, value3, value4, value).endVertex();
      tessellator.draw();
   }

   private static Vec3 interpolated(Entity entity, float value) {
      double amount = entity.lastTickPosX + (entity.posX - entity.lastTickPosX) * value;
      double amount2 = entity.lastTickPosY + (entity.posY - entity.lastTickPosY) * value;
      double amount3 = entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ) * value;
      return new Vec3(amount, amount2, amount3);
   }

   private void clearShown() {
      this.shownPearlPath = new ArrayList<>();
      this.shownFirePath = new ArrayList<>();
      this.shownAim = null;
   }

   private void resetState() {
      this.clearShown();
      this.pendingFire = false;
      this.pendingReset = false;
      this.pendingCancelShot = false;
      RotationHelper.get().releaseRotations(this);
      this.trackedPearl = null;
      this.trackedPearlId = -1;
      this.lastPearlPos = null;
      this.lastPearlMotion = null;
      this.closestFireball = -1.0;
      this.pearlTicks = 0;
      this.shotsFired = 0;
      this.lastShotAt = 0L;
      this.slotSwitchAt = 0L;
      this.shotPending = false;
      this.shotPendingAt = 0L;
      this.lastReportAt = 0L;
      this.solutionTick = -1;
      this.pearlPathDebug = new ArrayList<>();
      this.firePathDebug = new ArrayList<>();
      this.aimPointDebug = null;
      this.pendingShotTicks.clear();
      this.recentEyes.clear();
      this.prevPearlStep = null;
      this.pearlCorrected = false;
      this.pearlGoodSteps = 0;
      this.statsSentMs = -1.0;
      this.measuredPingMs = -1.0;
      this.nextProbeMs = 0.0;
   }

   private void updateShownPearlPath() {
      EntityEnderPearl trackedPearl2 = this.trackedPearl;
      if (trackedPearl2 != null && !trackedPearl2.isDead) {
         Vec3 vec3 = positionOf(trackedPearl2);
         Vec3 vec32 = motionOf(trackedPearl2);
         if (vec32.xCoord * vec32.xCoord + vec32.yCoord * vec32.yCoord + vec32.zCoord * vec32.zCoord < 0.01) {
            this.shownPearlPath = new ArrayList<>();
         } else {
            Vec3 vec33 = !this.pearlCorrected && this.pearlTicks < 12 && this.spawnLag >= 0.5 ? vec32 : pearlMotionOf(trackedPearl2);
            this.shownPearlPath = predictPearlPath(vec3, vec33, (int)this.maxTicks.getInput(), this::isPassable);
         }
      }
   }

   private void updateTrackedPearl(EntityPlayerSP entityPlayerSP) {
      if (this.trackedPearl != null) {
         Entity entityByID = mc.theWorld.getEntityByID(this.trackedPearlId);
         if (entityByID instanceof EntityEnderPearl && !entityByID.isDead) {
            this.trackedPearl = (EntityEnderPearl)entityByID;
            Vec3 vec3 = positionOf(this.trackedPearl);
            this.lastPearlPos = vec3;
            this.lastPearlMotion = pearlMotionOf(this.trackedPearl);
            this.learnSpawnLag(this.trackedPearl);
            double amount = this.nearestFireball(vec3);
            if (amount >= 0.0 && (this.closestFireball < 0.0 || amount < this.closestFireball)) {
               this.closestFireball = amount;
            }

            this.pearlTicks++;
         } else {
            this.reportResult(entityPlayerSP);
            this.trackedPearl = null;
            this.trackedPearlId = -1;
            this.clearShown();
         }
      } else {
         Vec3 vec32 = positionOf(entityPlayerSP);
         int input = (int)this.targetMode.getInput();
         boolean flag = input == 1;
         boolean flag2 = input == 2;
         EntityEnderPearl entityEnderPearl = null;
         EntityEnderPearl entityEnderPearl2 = null;

         for (Entity entity : mc.theWorld.loadedEntityList) {
            if (entity instanceof EntityEnderPearl && !entity.isDead) {
               EntityEnderPearl entityEnderPearl3 = (EntityEnderPearl)entity;
               Vec3 vec33 = positionOf(entityEnderPearl3);
               if (!this.isOwnPearl(entityEnderPearl3, vec33) && !(vec33.distanceTo(vec32) > 96.0)) {
                  boolean flag3 = this.isApproaching(vec32, vec33, pearlMotionOf(entityEnderPearl3));
                  if ((!flag || flag3) && (!flag2 || !flag3)) {
                     if (entityEnderPearl == null || entityEnderPearl3.getEntityId() > entityEnderPearl.getEntityId()) {
                        entityEnderPearl = entityEnderPearl3;
                     }

                     if (flag3 && (entityEnderPearl2 == null || entityEnderPearl3.getEntityId() > entityEnderPearl2.getEntityId())) {
                        entityEnderPearl2 = entityEnderPearl3;
                     }
                  }
               }
            }
         }

         EntityEnderPearl entityEnderPearl4 = entityEnderPearl2 != null ? entityEnderPearl2 : entityEnderPearl;
         if (entityEnderPearl4 != null) {
            this.trackedPearl = entityEnderPearl4;
            this.trackedPearlId = entityEnderPearl4.getEntityId();
            this.lastPearlPos = positionOf(entityEnderPearl4);
            this.lastPearlMotion = pearlMotionOf(entityEnderPearl4);
            this.prevPearlStep = motionOf(entityEnderPearl4);
            this.pearlCorrected = false;
            this.pearlGoodSteps = 0;
            this.closestFireball = -1.0;
            this.pearlTicks = 0;
            this.shotsFired = 0;
            this.shotPending = false;
            if (this.messages.isToggled()) {
               boolean flag4 = this.isApproaching(vec32, this.lastPearlPos, this.lastPearlMotion);
               Utils.sendMessage(
                  "&8» &7tracking pearl &b#"
                     + entityEnderPearl4.getEntityId()
                     + " &7("
                     + (flag4 ? "incoming" : "outgoing")
                     + ", &f"
                     + Utils.round(this.lastPearlPos.distanceTo(vec32), 1)
                     + "m&7)"
               );
            }
         }
      }
   }

   private boolean isApproaching(Vec3 vec3, Vec3 vec32, Vec3 vec33) {
      double amount = vec3.xCoord - vec32.xCoord;
      double amount2 = vec3.yCoord - vec32.yCoord;
      double amount3 = vec3.zCoord - vec32.zCoord;
      return amount * vec33.xCoord + amount2 * vec33.yCoord + amount3 * vec33.zCoord > 0.0;
   }

   private void reportResult(EntityPlayerSP entityPlayerSP) {
      if (this.messages.isToggled()) {
         double amount = this.lastPearlPos == null ? -1.0 : this.nearestFireball(this.lastPearlPos);
         double closestFireball2 = this.closestFireball;
         if (amount >= 0.0 && (closestFireball2 < 0.0 || amount < closestFireball2)) {
            closestFireball2 = amount;
         }

         Vec3 vec3 = positionOf(entityPlayerSP);
         double amount2 = this.lastPearlPos == null ? -1.0 : this.lastPearlPos.distanceTo(vec3.addVector(0.0, 0.9, 0.0));
         boolean flag = this.diedInAir();
         boolean flag2 = amount2 >= 0.0 && amount2 < 2.0;
         String text = "&b#" + this.trackedPearlId;
         String text2 = " &8(" + this.pearlTicks + "t)";
         if (flag && !flag2 && closestFireball2 >= 0.0 && closestFireball2 < 4.5) {
            Utils.sendMessage("&8» &a✔ intercepted &7pearl " + text + " &7closest fireball &f" + Utils.round(closestFireball2, 2) + "m" + text2);
         } else {
            String text3 = this.lastPearlPos == null
               ? ""
               : (flag2 ? " &7reached you" : (flag ? " &7vanished in the air" : " &7landed &f" + Utils.round(amount2, 1) + "m &7from you"));
            if (this.shotsFired == 0) {
               Utils.sendMessage("&8» &c✘ not intercepted &7pearl " + text + " &7(no shot fired)" + text3 + text2);
            } else {
               Utils.sendMessage(
                  "&8» &c✘ missed &7pearl "
                     + text
                     + " &7after &f"
                     + this.shotsFired
                     + " &7shot"
                     + (this.shotsFired == 1 ? "" : "s")
                     + " &7closest fireball &f"
                     + (closestFireball2 < 0.0 ? "-" : Utils.round(closestFireball2, 2) + "m")
                     + text3
                     + text2
               );
            }
         }
      }
   }

   private boolean diedInAir() {
      if (this.lastPearlPos == null) {
         return false;
      }

      Vec3 vec3 = this.lastPearlMotion == null ? new Vec3(0.0, 0.0, 0.0) : this.lastPearlMotion;

      for (int i = 0; i <= 6; i++) {
         double amount = i * 0.25;
         if (!this.isPassable(
            new Vec3(
               this.lastPearlPos.xCoord + vec3.xCoord * amount, this.lastPearlPos.yCoord + vec3.yCoord * amount, this.lastPearlPos.zCoord + vec3.zCoord * amount
            )
         )) {
            return false;
         }
      }

      return true;
   }

   private double nearestFireball(Vec3 vec3) {
      double amount = -1.0;

      for (Entity entity : mc.theWorld.loadedEntityList) {
         if (entity instanceof EntityFireball && !entity.isDead) {
            double amount2 = positionOf(entity).distanceTo(vec3);
            if (amount < 0.0 || amount2 < amount) {
               amount = amount2;
            }
         }
      }

      return amount;
   }

   private boolean isFireballNearby(EntityPlayerSP entityPlayerSP) {
      Vec3 vec3 = positionOf(entityPlayerSP);

      for (Entity entity : mc.theWorld.loadedEntityList) {
         if (entity instanceof EntityFireball && positionOf(entity).distanceTo(vec3) < 24.0) {
            return true;
         }
      }

      return false;
   }

   private int findFireballSlot(EntityPlayerSP entityPlayerSP) {
      for (int i = 0; i <= 8; i++) {
         if (isFireballStack(entityPlayerSP.inventory.getStackInSlot(i))) {
            return i;
         }
      }

      return -1;
   }

   private int findFireballInInventory(EntityPlayerSP entityPlayerSP) {
      for (int i = 9; i <= 35; i++) {
         if (isFireballStack(entityPlayerSP.inventory.getStackInSlot(i))) {
            return i;
         }
      }

      return -1;
   }

   private static boolean isFireballStack(ItemStack itemStack) {
      if (itemStack != null && itemStack.stackSize > 0 && itemStack.getItem() != null) {
         if (itemStack.getItem() == Items.fire_charge) {
            return true;
         }

         String unlocalizedName = itemStack.getUnlocalizedName();
         if (unlocalizedName != null) {
            String text = unlocalizedName.toLowerCase(Locale.ROOT);
            if (text.contains("fire_charge") || text.contains("fireball") || text.contains("fire_ball")) {
               return true;
            }
         }

         String displayName = itemStack.getDisplayName();
         if (displayName == null) {
            return false;
         }

         String text2 = Utils.stripColor(displayName).toLowerCase(Locale.ROOT);
         return text2.contains("fireball") || text2.contains("fire charge");
      } else {
         return false;
      }
   }

   private boolean solveIntercept(EntityPlayerSP entityPlayerSP) {
      int input = (int)this.maxTicks.getInput();
      double input2 = this.minDistance.getInput();
      double input3 = this.launchSpeed.getInput();
      double input4 = this.acceleration.getInput();
      double input5 = this.drag.getInput();
      double input6 = this.gravity.getInput();
      double input7 = this.spawnHeight.getInput();
      double input8 = this.maxMiss.getInput();
      Vec3 vec3 = positionOf(this.trackedPearl);
      Vec3 vec32 = motionOf(this.trackedPearl);
      if (vec32.xCoord * vec32.xCoord + vec32.yCoord * vec32.yCoord + vec32.zCoord * vec32.zCoord < 0.01) {
         return false;
      }

      Vec3 vec33 = !this.pearlCorrected && this.pearlTicks < 12 && this.spawnLag >= 0.5 ? vec32 : pearlMotionOf(this.trackedPearl);
      List list = predictPearlPath(vec3, vec33, input, this::isPassable);
      this.pearlPathDebug = list;
      this.firePathDebug = new ArrayList<>();
      this.aimPointDebug = null;
      this.bestMissSeen = Double.MAX_VALUE;
      if (list.isEmpty()) {
         return false;
      }

      double amount = this.latencyTicks() + 1.0 + this.extraLead.getInput();
      this.lastLatencyTicks = amount;
      Vec3 vec34 = positionOf(entityPlayerSP);
      Vec3 vec35 = predictSpawn(vec34, motionOf(entityPlayerSP), entityPlayerSP.onGround, input7, amount, this.selfLead.getInput()).addVector(0.0, 0.5, 0.0);
      Vec3 vec36 = null;
      List list2 = null;
      float value = 0.0F;
      float value2 = 0.0F;
      double amount2 = 0.0;
      int index = -1;
      double amount3 = input8;
      double amount4 = Double.MAX_VALUE;

      for (int i = 1; i <= list.size(); i++) {
         Vec3 vec37 = (Vec3)list.get(i - 1);
         double amount5 = vec35.distanceTo(vec37);
         if (!(amount5 < input2)) {
            float value3 = yawTowards(vec35, vec37);
            float value4 = flightPitch(vec35, value3, vec37, input, input3, input4, input5, input6);
            List list3 = simulateFlight(vec35, value3, value4, input, input3, input4, input5, input6);
            double amount6 = timeAlignedMiss(list3, vec35, list, vec3, amount);
            if (amount6 < this.bestMissSeen) {
               this.bestMissSeen = amount6;
            }

            if (!(amount6 > input8 + 0.3)) {
               double amount7 = timeAlignedMiss(list3, vec35, list, vec3, Math.max(1.0, amount - 1.0));
               double amount8 = timeAlignedMiss(list3, vec35, list, vec3, amount + 1.0);
               double amount9 = timeAlignedMiss(list3, vec35, list, vec3, amount + 2.0);
               double amount10 = Math.max(amount8, amount9) * 2.0;
               double amount11 = Math.max(amount6, Math.max(amount7, amount10));
               if (!(amount6 > input8) && amount11 < amount4 - 0.05) {
                  amount4 = amount11;
                  amount3 = amount6;
                  vec36 = vec37;
                  list2 = list3;
                  value = value3;
                  value2 = value4;
                  amount2 = amount5;
                  index = i;
               }
            }
         }
      }

      if (vec36 != null && !(amount3 > input8) && !this.isRayBlocked(vec35, vec36)) {
         this.aimYaw = value;
         this.aimPitch = value2;
         this.aimPointDebug = vec36;
         this.firePathDebug = list2;
         this.solutionTick = index;
         this.solutionDistance = amount2;
         this.solutionMiss = amount3;
         return true;
      } else {
         return false;
      }
   }

   private void measureSpawnDelay(EntityPlayerSP entityPlayerSP) {
      long time = this.maxSpawnDelay();

      while (!this.pendingShotTicks.isEmpty() && this.preTicks - this.pendingShotTicks.get(0) > time) {
         this.pendingShotTicks.remove(0);
      }

      if (this.seenFireballs.size() > 512) {
         this.seenFireballs.clear();
      }

      Vec3 vec3 = positionOf(entityPlayerSP);

      for (Entity entity : mc.theWorld.loadedEntityList) {
         if (entity instanceof EntityFireball
            && this.seenFireballs.add(entity.getEntityId())
            && !this.pendingShotTicks.isEmpty()
            && !(positionOf(entity).distanceTo(vec3) > 6.0)) {
            long time2 = this.preTicks - this.pendingShotTicks.remove(0);
            if (time2 <= time) {
               this.lastSpawnDelay = time2;
               this.delaySamples.add((double)time2);
               if (this.delaySamples.size() > 7) {
                  this.delaySamples.remove(0);
               }

               ArrayList arrayList = new ArrayList<>(this.delaySamples);
               Collections.sort(arrayList);
               this.measuredLatency = Math.max(0.0, (Double)arrayList.get(arrayList.size() / 2) - 1.5);
            }
         }
      }
   }

   private long maxSpawnDelay() {
      int index = this.playerPingMs();
      return index < 0 ? 8L : Math.max(8L, index / 50L + 6L);
   }

   private void trackOwnThrows(EntityPlayerSP entityPlayerSP) {
      this.recentEyes.add(new Vec3(entityPlayerSP.posX, entityPlayerSP.posY + entityPlayerSP.getEyeHeight(), entityPlayerSP.posZ));
      int index = this.ownPearlWindow();

      while (this.recentEyes.size() > index) {
         this.recentEyes.remove(0);
      }

      ItemStack heldItem = entityPlayerSP.getHeldItem();
      if (heldItem != null && heldItem.getItem() instanceof ItemEnderPearl) {
         this.heldPearlTick = this.preTicks;
      }
   }

   private int ownPearlWindow() {
      int index = this.playerPingMs();
      return 20 + (index < 0 ? 0 : index / 50);
   }

   private boolean isOwnPearl(EntityEnderPearl entityEnderPearl, Vec3 vec3) {
      Integer entityId = entityEnderPearl.getEntityId();
      if (this.checkedPearls.add(entityId)) {
         if (this.checkedPearls.size() > 512) {
            this.checkedPearls.clear();
            this.ownPearls.clear();
            this.checkedPearls.add(entityId);
         }

         if (this.preTicks - this.heldPearlTick <= this.ownPearlWindow()) {
            for (Vec3 vec32 : this.recentEyes) {
               if (vec32.distanceTo(vec3) < 2.5) {
                  this.ownPearls.add(entityId);
                  break;
               }
            }
         }
      }

      return this.ownPearls.contains(entityId);
   }

   private void learnSpawnLag(EntityEnderPearl entityEnderPearl) {
      Vec3 vec3 = motionOf(entityEnderPearl);
      Vec3 prevPearlStep2 = this.prevPearlStep;
      this.prevPearlStep = vec3;
      if (prevPearlStep2 != null && !this.pearlCorrected && !(prevPearlStep2.xCoord * prevPearlStep2.xCoord + prevPearlStep2.yCoord * prevPearlStep2.yCoord + prevPearlStep2.zCoord * prevPearlStep2.zCoord > 25.0)) {
         double amount = prevPearlStep2.xCoord * 0.99;
         double amount2 = prevPearlStep2.yCoord * 0.99 - 0.03;
         double amount3 = prevPearlStep2.zCoord * 0.99;
         double amount4 = vec3.xCoord - amount;
         double amount5 = vec3.yCoord - amount2;
         double amount6 = vec3.zCoord - amount3;
         if (amount4 * amount4 + amount5 * amount5 + amount6 * amount6 < 0.01) {
            this.pearlGoodSteps++;
         } else if (this.pearlGoodSteps < 2) {
            this.pearlGoodSteps = 0;
         } else {
            this.pearlCorrected = true;
            double amount7 = Math.sqrt(amount * amount + amount3 * amount3);
            if (this.pearlTicks <= 15 && !(amount7 < 0.3)) {
               double amount8 = (amount4 * amount + amount6 * amount3) / (amount7 * amount7);
               double amount9 = amount5 - amount8 * (amount2 * 0.99 - 0.03);
               this.spawnLag = this.spawnLag * 0.6 + (amount9 > 0.12 ? 0.4 : 0.0);
            }
         }
      }
   }

   private void probePing() {
      if (!(this.latency.getInput() > 0.0) && !mc.isSingleplayer() && mc.getNetHandler() != null) {
         double amount = nowMs();
         if (!(amount < this.nextProbeMs)) {
            this.nextProbeMs = amount + (this.measuredPingMs < 0.0 ? 1000.0 : 5000.0);
            this.statsSentMs = amount;
            PacketUtils.sendPacketNoEvent(new C16PacketClientStatus(EnumState.REQUEST_STATS));
         }
      }
   }

   private static double nowMs() {
      return System.nanoTime() / 1000000.0;
   }

   private double latencyTicks() {
      double input = this.latency.getInput();
      if (input > 0.0) {
         return Math.min(input / 50.0, 20.0);
      }

      ServerData currentServerData = mc.getCurrentServerData();
      String text = currentServerData != null && currentServerData.serverIP != null ? currentServerData.serverIP : "";
      if (!text.equals(this.lastServerIp)) {
         this.lastServerIp = text;
         this.delaySamples.clear();
         this.measuredLatency = -1.0;
         this.measuredPingMs = -1.0;
         this.statsSentMs = -1.0;
         this.nextProbeMs = 0.0;
      }

      double measuredPingMs2 = this.measuredPingMs;
      if (this.measuredLatency >= 0.0 && measuredPingMs2 >= 0.0 && Math.abs(this.measuredLatency + 1.5 - (measuredPingMs2 / 50.0 + 2.0)) > 3.0) {
         this.delaySamples.clear();
         this.measuredLatency = -1.0;
      }

      if (this.measuredLatency >= 0.0) {
         return Math.min(this.measuredLatency, 20.0);
      }

      if (measuredPingMs2 >= 0.0) {
         return Math.min(measuredPingMs2 / 50.0 + 0.5, 20.0);
      }

      int index = this.playerPingMs();
      return index > 1 ? Math.max(1.5, Math.min(index / 50.0, 12.0)) : 1.5;
   }

   private int playerPingMs() {
      double measuredPingMs2 = this.measuredPingMs;
      if (measuredPingMs2 >= 0.0) {
         return (int)Math.round(measuredPingMs2);
      }

      if (mc.thePlayer != null && mc.getNetHandler() != null) {
         NetworkPlayerInfo uniqueID = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
         if (uniqueID == null) {
            return -1;
         }

         int responseTime = uniqueID.getResponseTime();
         return responseTime > 1 ? responseTime : -1;
      } else {
         return -1;
      }
   }

   private boolean isRayBlocked(Vec3 vec3, Vec3 vec32) {
      double amount = vec3.distanceTo(vec32);
      MovingObjectPosition movingObjectPosition = mc.theWorld.rayTraceBlocks(vec3, vec32, false, false, false);
      return movingObjectPosition != null && movingObjectPosition.hitVec != null ? vec3.distanceTo(movingObjectPosition.hitVec) < amount - 0.3 : false;
   }

   private boolean isPassable(Vec3 vec3) {
      BlockPos blockPos = new BlockPos(MathHelper.floor_double(vec3.xCoord), MathHelper.floor_double(vec3.yCoord), MathHelper.floor_double(vec3.zCoord));
      if (!mc.theWorld.isBlockLoaded(blockPos)) {
         return true;
      }

      Block block = mc.theWorld.getBlockState(blockPos).getBlock();
      if (block == null) {
         return true;
      }

      ResourceLocation nameForObject = Block.blockRegistry.getNameForObject(block);
      String text = nameForObject == null ? "" : nameForObject.getResourcePath();
      return "air".equals(text)
         || "water".equals(text)
         || "flowing_water".equals(text)
         || "lava".equals(text)
         || "flowing_lava".equals(text)
         || "fire".equals(text)
         || "tallgrass".equals(text)
         || "double_plant".equals(text)
         || "yellow_flower".equals(text)
         || "red_flower".equals(text)
         || "reeds".equals(text)
         || "deadbush".equals(text)
         || "snow_layer".equals(text)
         || "vine".equals(text);
   }

   private static Vec3 positionOf(Entity entity) {
      return new Vec3(entity.posX, entity.posY, entity.posZ);
   }

   private static Vec3 motionOf(Entity entity) {
      return new Vec3(entity.posX - entity.lastTickPosX, entity.posY - entity.lastTickPosY, entity.posZ - entity.lastTickPosZ);
   }

   private static Vec3 pearlMotionOf(Entity entity) {
      Vec3 vec3 = motionOf(entity);
      return new Vec3(vec3.xCoord * 0.99, vec3.yCoord * 0.99 - 0.03, vec3.zCoord * 0.99);
   }

   static Vec3 predictSpawn(Vec3 vec3, Vec3 vec32, boolean flag, double amount, double amount2, double amount3) {
      Vec3 vec33 = vec3.addVector(0.0, amount, 0.0);
      double amount4 = Math.max(0.0, amount2 * (amount3 / 100.0));
      if (!(amount4 <= 0.0) && vec32 != null) {
         boolean flag2 = !flag;
         double xCoord2 = vec32.xCoord;
         double yCoord2 = vec32.yCoord;
         double zCoord2 = vec32.zCoord;
         double amount5 = 0.0;
         double amount6 = 0.0;
         double amount7 = 0.0;
         int index = (int)Math.ceil(amount4);

         for (int i = 0; i < index; i++) {
            double amount8 = Math.min(1.0, amount4 - i);
            amount5 += xCoord2 * amount8;
            amount7 += zCoord2 * amount8;
            if (flag2) {
               amount6 += yCoord2 * amount8;
               yCoord2 = (yCoord2 - 0.08) * 0.98;
            }

            xCoord2 *= 0.91;
            zCoord2 *= 0.91;
         }

         return vec33.addVector(amount5, amount6, amount7);
      } else {
         return vec33;
      }
   }

   static List<Vec3> predictPearlPath(Vec3 vec3, Vec3 vec32, int index, Predicate<Vec3> predicate) {
      ArrayList arrayList = new ArrayList();
      double xCoord2 = vec3.xCoord;
      double yCoord2 = vec3.yCoord;
      double zCoord2 = vec3.zCoord;
      double xCoord3 = vec32.xCoord;
      double yCoord3 = vec32.yCoord;
      double zCoord3 = vec32.zCoord;

      for (int i = 0; i < index; i++) {
         xCoord2 += xCoord3;
         yCoord2 += yCoord3;
         zCoord2 += zCoord3;
         Vec3 vec33 = new Vec3(xCoord2, yCoord2, zCoord2);
         if (!predicate.test(vec33)) {
            break;
         }

         arrayList.add(vec33);
         xCoord3 *= 0.99;
         yCoord3 *= 0.99;
         zCoord3 *= 0.99;
         yCoord3 -= 0.03;
      }

      return arrayList;
   }

   static List<Vec3> simulateFlight(Vec3 vec3, float value, float value2, int index, double amount, double amount2, double amount3, double amount4) {
      ArrayList arrayList = new ArrayList();
      double amount5 = Math.toRadians(value);
      double amount6 = Math.toRadians(value2);
      double amount7 = -Math.sin(amount5) * Math.cos(amount6);
      double amount8 = -Math.sin(amount6);
      double amount9 = Math.cos(amount5) * Math.cos(amount6);
      double xCoord2 = vec3.xCoord;
      double yCoord2 = vec3.yCoord;
      double zCoord2 = vec3.zCoord;
      double amount10 = amount7 * amount;
      double amount11 = amount8 * amount;
      double amount12 = amount9 * amount;
      arrayList.add(new Vec3(xCoord2, yCoord2, zCoord2));

      for (int i = 0; i < index; i++) {
         xCoord2 += amount10;
         yCoord2 += amount11;
         zCoord2 += amount12;
         amount10 += amount7 * amount2;
         amount11 += amount8 * amount2;
         amount12 += amount9 * amount2;
         amount10 *= amount3;
         amount11 *= amount3;
         amount12 *= amount3;
         amount11 -= amount4;
         arrayList.add(new Vec3(xCoord2, yCoord2, zCoord2));
      }

      return arrayList;
   }

   static float flightPitch(Vec3 vec3, float value, Vec3 vec32, int index, double amount, double amount2, double amount3, double amount4) {
      if (amount4 <= 1.0E-4) {
         double amount5 = horizontalDistance(vec3, vec32);
         double amount6 = vec32.yCoord - vec3.yCoord;
         return (float)(-Math.toDegrees(Math.atan2(amount6, amount5)));
      } else {
         return solvePitch(vec3, value, vec32, index, amount, amount2, amount3, amount4);
      }
   }

   static float solvePitch(Vec3 vec3, float value, Vec3 vec32, int index, double amount, double amount2, double amount3, double amount4) {
      double amount5 = horizontalDistance(vec3, vec32);
      double amount6 = -89.0;
      double amount7 = 89.0;

      for (int i = 0; i < 10; i++) {
         double amount8 = (amount6 + amount7) / 2.0;
         double amount9 = heightAtHorizontal(vec3, value, amount8, amount5, index, amount, amount2, amount3, amount4);
         if (Double.isNaN(amount9)) {
            if (amount8 < 0.0) {
               amount6 = amount8;
            } else {
               amount7 = amount8;
            }
         } else if (amount9 < vec32.yCoord) {
            amount7 = amount8;
         } else {
            amount6 = amount8;
         }
      }

      return (float)((amount6 + amount7) / 2.0);
   }

   static double heightAtHorizontal(
      Vec3 vec3, float value, double amount, double amount2, int index, double amount3, double amount4, double amount5, double amount6
   ) {
      List list = simulateFlight(vec3, value, (float)amount, index, amount3, amount4, amount5, amount6);
      if (list.size() < 2) {
         return Double.NaN;
      }

      for (int i = 1; i < list.size(); i++) {
         Vec3 vec32 = (Vec3)list.get(i - 1);
         Vec3 vec33 = (Vec3)list.get(i);
         double amount7 = horizontalDistance(vec3, vec32);
         double amount8 = horizontalDistance(vec3, vec33);
         if (amount7 >= amount2) {
            return vec32.yCoord;
         }

         if (amount8 >= amount2) {
            double amount9 = amount8 - amount7;
            if (amount9 <= 0.0) {
               return vec33.yCoord;
            }

            double amount10 = (amount2 - amount7) / amount9;
            return vec32.yCoord + (vec33.yCoord - vec32.yCoord) * amount10;
         }
      }

      return Double.NaN;
   }

   static double horizontalDistance(Vec3 vec3, Vec3 vec32) {
      double amount = vec32.xCoord - vec3.xCoord;
      double amount2 = vec32.zCoord - vec3.zCoord;
      return Math.sqrt(amount * amount + amount2 * amount2);
   }

   static double timeAlignedMiss(List<Vec3> list, Vec3 vec3, List<Vec3> list2, Vec3 vec32, double amount) {
      int index = list2.size() * 4;
      double amount2 = Double.MAX_VALUE;

      for (int i = 1; i <= index; i++) {
         double amount3 = i / 4.0;
         double amount4 = amount3 - amount;
         if (!(amount4 < 1.0) && !(amount4 > list.size() - 1)) {
            Vec3 vec33 = pathPoint(list, vec3, amount4);
            Vec3 vec34 = pathPoint(list2, vec32, amount3);
            double amount5 = vec33.distanceTo(vec34);
            if (amount5 < amount2) {
               amount2 = amount5;
            }

            if (amount2 < 0.15) {
               return amount2;
            }
         }
      }

      return amount2;
   }

   static Vec3 pathPoint(List<Vec3> list, Vec3 vec3, double amount) {
      if (!(amount <= 0.0) && !list.isEmpty()) {
         int index = (int)Math.floor(amount);
         double amount2 = amount - index;
         if (index >= list.size()) {
            return (Vec3)list.get(list.size() - 1);
         }

         Vec3 vec32 = index <= 0 ? vec3 : (Vec3)list.get(index - 1);
         Vec3 vec33 = (Vec3)list.get(index);
         return vec32.addVector((vec33.xCoord - vec32.xCoord) * amount2, (vec33.yCoord - vec32.yCoord) * amount2, (vec33.zCoord - vec32.zCoord) * amount2);
      } else {
         return vec3;
      }
   }

   static float yawTowards(Vec3 vec3, Vec3 vec32) {
      double amount = vec32.xCoord - vec3.xCoord;
      double amount2 = vec32.zCoord - vec3.zCoord;
      return (float)(Math.toDegrees(Math.atan2(amount2, amount)) - 90.0);
   }
}
