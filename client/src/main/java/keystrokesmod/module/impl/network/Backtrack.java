package keystrokesmod.module.impl.network;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import io.github.raveninjection.client.platform.NativeSymbols;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.TreeMap;
import java.util.Map.Entry;
import keystrokesmod.clickgui.ClickGui;
import keystrokesmod.event.GameTickEvent;
import keystrokesmod.event.PostEntityUpdateStepEvent;
import keystrokesmod.event.PreAttackEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.client.Settings;
import keystrokesmod.module.impl.combat.KillAura;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.PacketUtils;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.Packet;
import net.minecraft.network.ThreadQuickExitException;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S02PacketChat;
import net.minecraft.network.play.server.S06PacketUpdateHealth;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S14PacketEntity;
import net.minecraft.network.play.server.S18PacketEntityTeleport;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.network.play.server.S22PacketMultiBlockChange;
import net.minecraft.network.play.server.S23PacketBlockChange;
import net.minecraft.network.play.server.S29PacketSoundEffect;
import net.minecraft.network.play.server.S2APacketParticles;
import net.minecraft.network.play.server.S3BPacketScoreboardObjective;
import net.minecraft.network.play.server.S3CPacketUpdateScore;
import net.minecraft.network.play.server.S3DPacketDisplayScoreboard;
import net.minecraft.network.play.server.S3EPacketTeams;
import net.minecraft.network.play.server.S40PacketDisconnect;
import net.minecraft.network.play.server.S14PacketEntity.S15PacketEntityRelMove;
import net.minecraft.network.play.server.S14PacketEntity.S16PacketEntityLook;
import net.minecraft.network.play.server.S14PacketEntity.S17PacketEntityLookMove;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import org.lwjgl.opengl.GL11;

public class Backtrack extends Module {
   private final SliderSetting mode;
   private final AugustusBacktrack augustus;
   private final SlinkyBacktrack slinky;
   private final BacktrackPlus plus;
   private volatile int activeMode;
   private final SliderSetting delay;
   private final SliderSetting distanceMin;
   private final SliderSetting distanceMax;
   private final SliderSetting cooldown;
   private final SliderSetting fov;
   private final ButtonSetting disableAdventure;
   private final ButtonSetting disableWhileChasing;
   private final ButtonSetting flushOnDamage;
   private final ButtonSetting ignoreTeammates;
   private final ButtonSetting showServerPosition;
   private final ButtonSetting onlyHittable;
   private final ButtonSetting onlyMovement;
   private final ButtonSetting weaponOnly;
   private final ColorSetting positionColor;
   private final TreeMap<Integer, List<Packet<?>>> held = new TreeMap<>();
   private final Object packetLock = new Object();
   private int tick;
   private volatile int delayTicks;
   private volatile boolean holding;
   private volatile boolean ready;
   private volatile EntityLivingBase target;
   private volatile Vec3 serverPos;
   private volatile EntityOtherPlayerMP ghost;
   private final ThreadLocal<Packet<?>> processing = new ThreadLocal<>();
   private volatile long lastFlush;
   private double minRange;
   private double maxRange;
   private double maxRangeSq;
   private double scanRangeSq;

   public Backtrack() {
      super("Backtrack", category.network);
      this.liteModule = true;
      this.registerSetting(new DescriptionSetting("Attack previous positions."));
      this.registerSetting(this.mode = new SliderSetting("Mode", 0, new String[]{"Raven", "Augustus", "Slinky", "Watchdog"}));
      this.registerSetting(this.delay = new SliderSetting("Delay", "ms", 150.0, 50.0, 1500.0, 50.0));
      this.registerSetting(this.distanceMin = new SliderSetting("Distance (min)", 2.7, 0.0, 8.0, 0.1));
      this.registerSetting(this.distanceMax = new SliderSetting("Distance (max)", 5.0, 2.0, 8.0, 0.1));
      this.registerSetting(this.cooldown = new SliderSetting("Cooldown", "s", "&cDisabled", 0.0, 0.0, 8.0, 0.1));
      this.registerSetting(this.fov = new SliderSetting("FOV", 360.0, 20.0, 360.0, 5.0));
      this.registerSetting(this.disableAdventure = new ButtonSetting("Disable adventure", true));
      this.registerSetting(this.disableWhileChasing = new ButtonSetting("Disable while chasing", false));
      this.registerSetting(this.flushOnDamage = new ButtonSetting("Flush on damage", true));
      this.registerSetting(this.ignoreTeammates = new ButtonSetting("Ignore teammates", true));
      this.registerSetting(this.showServerPosition = new ButtonSetting("Show server position", false));
      this.registerSetting(this.onlyHittable = new ButtonSetting("Only hittable", false));
      this.registerSetting(this.onlyMovement = new ButtonSetting("Only movement", false));
      this.registerSetting(this.weaponOnly = new ButtonSetting("Weapon only", false));
      this.registerSetting(this.positionColor = new ColorSetting("Position color", 0, 0, 250, 100));
      this.augustus = new AugustusBacktrack(this);
      this.slinky = new SlinkyBacktrack(this);
      this.plus = new BacktrackPlus(this);
      this.guiUpdate();
   }

   boolean canStartExternal() {
      return (ModuleManager.freeze == null || !ModuleManager.freeze.isFrozen())
         && (ModuleManager.knockbackDelay == null || !ModuleManager.knockbackDelay.isDelayingPackets())
         && (ModuleManager.antiKnockback == null || !ModuleManager.antiKnockback.isDelaying());
   }

   private boolean canStart() {
      return (ModuleManager.freeze == null || !ModuleManager.freeze.isFrozen())
            && (ModuleManager.knockbackDelay == null || !ModuleManager.knockbackDelay.isDelayingPackets())
            && (ModuleManager.antiKnockback == null || !ModuleManager.antiKnockback.isDelaying())
         ? this.cooldown.getInput() == 0.0 || Math.abs(System.currentTimeMillis() - this.lastFlush) > this.cooldown.getInput() * 1000.0 - 20.0
         : false;
   }

   private void start() {
      this.delayTicks = Math.max(1, (int)this.delay.getInput() / 50);
      this.updateServerPos();
      this.holding = true;
      if (this.showServerPosition.isToggled()) {
         this.makeGhost(this.target);
      }
   }

   @Override
   public void onEnable() {
      this.guiUpdate();
      if (this.augustusMode()) {
         this.augustus.enable();
      }
   }

   @Override
   public void onDisable() {
      this.augustus.clear(true);
      this.slinky.clear(true);
      this.plus.clear(true);
      this.flushRaven();
   }

   @Override
   public String getInfo() {
      if (this.mode.getInput() == 1.0) {
         return this.augustus.info();
      } else if (this.mode.getInput() == 2.0) {
         return this.slinky.info();
      } else {
         return this.mode.getInput() == 3.0 ? this.plus.info() : (int)this.delay.getInput() + "ms";
      }
   }

   private boolean passesThrough(Packet<?> packet) {
      return packet instanceof S02PacketChat
         || packet instanceof S06PacketUpdateHealth
         || packet instanceof S16PacketEntityLook
         || packet instanceof S19PacketEntityStatus
         || packet instanceof S22PacketMultiBlockChange
         || packet instanceof S23PacketBlockChange
         || packet instanceof S29PacketSoundEffect
         || packet instanceof S2APacketParticles
         || packet instanceof S3BPacketScoreboardObjective
         || packet instanceof S3CPacketUpdateScore
         || packet instanceof S3DPacketDisplayScoreboard
         || packet instanceof S3EPacketTeams;
   }

   public void flush() {
      if (this.augustus != null) {
         this.augustus.release();
      }

      if (this.slinky != null) {
         this.slinky.release();
      }

      if (this.plus != null) {
         this.plus.release();
      }

      this.flushRaven();
   }

   public boolean isHolding() {
      return this.holding
         || this.mode.getInput() == 1.0 && this.augustus != null && this.augustus.target() != null
         || this.mode.getInput() == 2.0 && this.slinky != null && this.slinky.holding()
         || this.mode.getInput() == 3.0 && this.plus != null && this.plus.holding();
   }

   public void drainAugustusIfPending() {
      if (this.augustus != null) {
         this.augustus.drainPendingIncoming();
      }
   }

   private void flushRaven() {
      List<Packet<?>> packets = new ArrayList<>();
      synchronized (this.packetLock) {
         for (List<Packet<?>> list : this.held.values()) {
            packets.addAll(list);
         }

         this.held.clear();
         this.reset();
      }

      this.process(packets);
   }

   private boolean valid(EntityLivingBase entity) {
      if (this.onlyHittable.isToggled() && entity.hurtTime > Settings.hittableHurtTime.getInput()) {
         return false;
      } else if (this.disableWhileChasing.isToggled() && !(mc.thePlayer.getDistanceSqToEntity(entity) <= 1.0)) {
         float yaw = (float)(-Math.atan2(mc.thePlayer.posX - entity.posX, mc.thePlayer.posZ - entity.posZ) * (float) (180.0 / Math.PI));
         return Math.abs(MathHelper.wrapAngleTo180_double(yaw - entity.rotationYaw)) <= 90.0;
      } else {
         return true;
      }
   }

   @Override
   public void guiUpdate() {
      boolean alternate = this.augustusMode() || this.slinkyMode() || this.plusMode();

      for (Setting setting : new Setting[]{
         this.delay,
         this.distanceMin,
         this.distanceMax,
         this.cooldown,
         this.fov,
         this.disableAdventure,
         this.disableWhileChasing,
         this.flushOnDamage,
         this.ignoreTeammates,
         this.showServerPosition,
         this.onlyHittable,
         this.onlyMovement,
         this.weaponOnly,
         this.positionColor
      }) {
         setting.setVisible(!alternate, this);
      }

      if (this.augustus != null) {
         this.augustus.visibility(this.mode.getInput() == 1.0);
      }

      if (this.slinky != null) {
         this.slinky.visibility(this.mode.getInput() == 2.0);
      }

      if (this.plus != null) {
         this.plus.visibility(this.mode.getInput() == 3.0);
      }

      Utils.correctValue(this.distanceMin, this.distanceMax);
      this.minRange = this.distanceMin.getInput();
      this.maxRange = this.distanceMax.getInput();
      double range = this.maxRange + 1.2;
      double scanRange = this.maxRange + 2.5;
      this.maxRangeSq = range * range;
      this.scanRangeSq = scanRange * scanRange;
   }

   private boolean augustusMode() {
      int selected = (int)this.mode.getInput();
      if (selected != this.activeMode) {
         this.flushRaven();
         if (this.augustus != null) {
            this.augustus.clear(true);
            if (selected == 1) {
               this.augustus.enable();
            }
         }

         if (this.slinky != null) {
            this.slinky.clear(true);
         }

         if (this.plus != null) {
            this.plus.clear(true);
         }

         this.activeMode = selected;
      }

      return selected == 1;
   }

   private boolean slinkyMode() {
      this.augustusMode();
      return this.mode.getInput() == 2.0;
   }

   private boolean plusMode() {
      this.augustusMode();
      return this.mode.getInput() == 3.0;
   }

   @Override
   public void onSlide(SliderSetting setting) {
      if (setting != this.mode && setting != this.distanceMin && setting != this.distanceMax && !this.slinky.owns(setting) && !this.plus.owns(setting)) {
         this.augustus.settingChanged(setting);
      } else {
         this.guiUpdate();
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void onAugustusSend(SendPacketEvent event) {
      if (this.augustusMode()) {
         this.augustus.send(event);
      }
   }

   @SubscribeEvent
   public void onAugustusTick(GameTickEvent event) {
      if (this.augustusMode()) {
         this.augustus.tickStart();
      } else if (this.slinkyMode()) {
         this.slinky.selectTarget();
      }
   }

   @SubscribeEvent
   public void onSlinkyEntityUpdate(PostEntityUpdateStepEvent postEntityUpdateStepEvent) {
      if (this.slinkyMode()) {
         this.slinky.tick();
         this.slinky.poll();
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void onAugustusAttack(PreAttackEvent event) {
      if (this.augustusMode()) {
         this.augustus.attack(event);
      }
   }

   public void onAugustusFrame(int elapsedTicks) {
      if (this.isEnabled()) {
         if (this.augustusMode()) {
            this.augustus.frame(elapsedTicks);
         } else if (this.slinkyMode()) {
            this.slinky.poll();
         } else if (this.plusMode()) {
            this.plus.poll();
         }
      }
   }

   public boolean skipsAugustusRender() {
      return this.isEnabled() && this.mode.getInput() == 1.0 && this.augustus.skipRender();
   }

   private void reset() {
      this.ready = false;
      this.holding = false;
      this.ghost = null;
      this.target = null;
      this.tick = 0;
      this.lastFlush = System.currentTimeMillis();
   }

   private boolean targetValid() {
      if (Utils.nullCheck() && !mc.isSingleplayer()) {
         if (this.target == null || mc.theWorld.getEntityByID(this.target.getEntityId()) == null || this.target.deathTime != 0) {
            return false;
         } else if (mc.currentScreen != null && !(mc.currentScreen instanceof ClickGui)) {
            return false;
         } else {
            return !mc.thePlayer.capabilities.allowFlying && (!this.disableAdventure.isToggled() || !mc.playerController.getCurrentGameType().isAdventure())
               ? !this.weaponOnly.isToggled() || Utils.holdingWeapon()
               : false;
         }
      } else {
         return false;
      }
   }

   private void updateServerPos() {
      this.serverPos = new Vec3(this.target.serverPosX / 32.0, this.target.serverPosY / 32.0, this.target.serverPosZ / 32.0);
   }

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void onReceivePacket(ReceivePacketEvent event) {
      if (this.processing.get() != event.getPacket()) {
         if (this.augustusMode()) {
            this.augustus.receive(event);
         } else if (this.slinkyMode()) {
            this.slinky.receive(event);
         } else if (this.plusMode()) {
            this.plus.receive(event);
         } else {
            try {
               this.handlePacket(event);
            } catch (Throwable exception) {
               this.sendErrorFromAnyThread("&cBacktrack could not handle packet: " + NativeSymbols.simpleName(exception.getClass()));
            }
         }
      }
   }

   private void sendErrorFromAnyThread(String text) {
      if (mc.isCallingFromMinecraftThread()) {
         if (Utils.nullCheck()) {
            Utils.sendMessage(text);
         }
      } else {
         mc.addScheduledTask(() -> {
            if (Utils.nullCheck()) {
               Utils.sendMessage(text);
            }
         });
      }
   }

   private void handlePacket(ReceivePacketEvent event) {
      Packet<?> packet = event.getPacket();
      if (!event.isCanceled() && packet != this.processing.get()) {
         if (Utils.nullCheck() && mc.getNetHandler() != null) {
            if (!(packet instanceof S40PacketDisconnect) && !(packet instanceof S01PacketJoinGame) && !(packet instanceof S07PacketRespawn)) {
               if (this.holding) {
                  if (packet instanceof S08PacketPlayerPosLook
                     || this.flushOnDamage.isToggled()
                        && packet instanceof S12PacketEntityVelocity
                        && ((S12PacketEntityVelocity)packet).getEntityID() == mc.thePlayer.getEntityId()) {
                     this.flushRaven();
                     return;
                  }
               } else if (!this.ready) {
                  return;
               }

               Vec3 position = this.serverPos;
               if (position != null) {
                  double x = position.xCoord;
                  double y = position.yCoord;
                  double z = position.zCoord;
                  boolean moves = false;
                  boolean teleport = false;
                  if (packet instanceof S15PacketEntityRelMove || packet instanceof S17PacketEntityLookMove) {
                     S14PacketEntity movement = (S14PacketEntity)packet;
                     Entity entity = movement.getEntity(mc.theWorld);
                     if (entity != null && this.target != null && entity.getEntityId() == this.target.getEntityId()) {
                        moves = true;
                        x += movement.func_149062_c() / 32.0;
                        y += movement.func_149061_d() / 32.0;
                        z += movement.func_149064_e() / 32.0;
                     }
                  } else if (packet instanceof S18PacketEntityTeleport movement && this.target != null && movement.getEntityId() == this.target.getEntityId()) {
                     teleport = true;
                     moves = true;
                     x = movement.getX() / 32.0;
                     y = movement.getY() / 32.0;
                     z = movement.getZ() / 32.0;
                  }

                  if (moves) {
                     boolean flush = true;
                     double distanceSq = mc.thePlayer.getDistanceSq(x, y, z);
                     AxisAlignedBB box = this.target.getEntityBoundingBox();
                     AxisAlignedBB newBox = box.offset(x - this.target.posX, y - this.target.posY, z - this.target.posZ);
                     float[] rotations = this.toBox(this.target, newBox);
                     if (distanceSq <= this.maxRangeSq
                        && !this.rayHits(this.target, newBox, rotations, this.minRange)
                        && this.rayHits(this.target, newBox, rotations, this.maxRange)) {
                        AxisAlignedBB oldBox = box.offset(
                           position.xCoord - this.target.posX, position.yCoord - this.target.posY, position.zCoord - this.target.posZ
                        );
                        float[] oldRotations = this.toBox(this.target, oldBox);
                        double newDistance = this.rayDistanceSq(this.target, newBox, rotations, this.maxRange);
                        double oldDistance = this.rayDistanceSq(this.target, oldBox, oldRotations, this.maxRange + 2.0);
                        if (oldDistance >= 0.0 && newDistance > oldDistance && (!teleport || newDistance - oldDistance < 64.0)) {
                           if (!this.holding && this.canStart()) {
                              this.start();
                           }

                           this.serverPos = new Vec3(x, y, z);
                           EntityOtherPlayerMP copy = this.ghost;
                           if (copy != null) {
                              copy.setPositionAndRotation2(x, y, z, 0.0F, 0.0F, 3, teleport);
                           }

                           flush = false;
                        }
                     }

                     if (this.holding && flush) {
                        this.flushRaven();
                        return;
                     }
                  }

                  if (this.holding && (this.onlyMovement.isToggled() ? moves : !this.passesThrough(packet))) {
                     this.hold(packet);
                     event.setCanceled(true);
                  }
               }
            } else {
               if (this.holding || this.ready) {
                  this.discardPackets();
               }
            }
         } else {
            if (this.holding) {
               this.discardPackets();
            }
         }
      }
   }

   private float[] toBox(Entity entity, AxisAlignedBB box) {
      float border = entity.getCollisionBorderSize();
      box = box.expand(border, border, border);
      Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
      if (box.isVecInside(eyes)) {
         return new float[]{mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch};
      }

      double amount = Settings.aimClosestPoint.getInput() / 100.0;
      double centerX = (box.minX + box.maxX) / 2.0;
      double centerY = box.minY + (box.maxY - box.minY) * 0.825;
      double centerZ = (box.minZ + box.maxZ) / 2.0;
      double closestX = MathHelper.clamp_double(eyes.xCoord, box.minX + 0.03, box.maxX - 0.03);
      double closestY = MathHelper.clamp_double(eyes.yCoord, box.minY + 0.03, box.maxY - 0.03);
      double closestZ = MathHelper.clamp_double(eyes.zCoord, box.minZ + 0.03, box.maxZ - 0.03);
      double dx = centerX + (closestX - centerX) * amount - eyes.xCoord;
      double dy = centerY + (closestY - centerY) * amount - eyes.yCoord;
      double dz = centerZ + (closestZ - centerZ) * amount - eyes.zCoord;
      double horizontal = Math.sqrt(dx * dx + dz * dz);
      float yaw = (float)(Math.atan2(dz, dx) * (float) (180.0 / Math.PI)) - 90.0F;
      float pitch = (float)(-Math.atan2(dy, horizontal) * (float) (180.0 / Math.PI));
      RotationHelper helper = RotationHelper.get();
      float currentYaw = helper.isActive() && helper.getServerYaw() != null ? helper.getServerYaw() : mc.thePlayer.rotationYaw;
      float currentPitch = helper.isActive() && helper.getServerPitch() != null ? helper.getServerPitch() : mc.thePlayer.rotationPitch;
      return new float[]{
         currentYaw + MathHelper.wrapAngleTo180_float(yaw - currentYaw),
         RotationUtils.clampPitch(currentPitch + MathHelper.wrapAngleTo180_float(pitch - currentPitch))
      };
   }

   private MovingObjectPosition rayHit(Entity entity, AxisAlignedBB box, float[] rotations, double range) {
      if (!entity.canBeCollidedWith()) {
         return null;
      }

      Vec3 from = mc.thePlayer.getPositionEyes(1.0F);
      Vec3 direction = RotationUtils.getVectorForRotation(rotations[1], rotations[0]);
      Vec3 to = from.addVector(direction.xCoord * range, direction.yCoord * range, direction.zCoord * range);
      float border = entity.getCollisionBorderSize();
      return box.expand(border, border, border).calculateIntercept(from, to);
   }

   private boolean rayHits(Entity entity, AxisAlignedBB box, float[] rotations, double range) {
      return this.rayHit(entity, box, rotations, range) != null;
   }

   private double rayDistanceSq(Entity entity, AxisAlignedBB box, float[] rotations, double range) {
      MovingObjectPosition hit = this.rayHit(entity, box, rotations, range);
      return hit == null ? -1.0 : mc.thePlayer.getPositionEyes(1.0F).squareDistanceTo(hit.hitVec);
   }

   private void hold(Packet<?> packet) {
      synchronized (this.packetLock) {
         this.held.computeIfAbsent(this.tick + this.delayTicks, key -> new ArrayList<>()).add(packet);
      }
   }

   void process(List<Packet<?>> packets) {
      NetHandlerPlayClient handler = mc.getNetHandler();
      if (!packets.isEmpty() && Utils.nullCheck() && handler != null) {
         Packet<?> previous = this.processing.get();

         try {
            for (Packet<?> packet : packets) {
               if (mc.getNetHandler() != handler || mc.theWorld == null) {
                  break;
               }

               try {
                  this.processing.set(packet);
                  Packet<?> previousReprocessing = PacketUtils.beginReprocessing(packet);

                  try {
                     ReceivePacketEvent replay = new ReceivePacketEvent(packet);
                     NativeEvents.EVENT_BUS.post(replay);
                     if (!replay.isCanceled()) {
                        ((Packet<NetHandlerPlayClient>)packet).processPacket(handler);
                     }
                  } finally {
                     PacketUtils.endReprocessing(previousReprocessing);
                  }
               } catch (ThreadQuickExitException exception2) {
               } catch (Throwable exception) {
                  this.sendErrorFromAnyThread(
                     "&cBacktrack could not process " + NativeSymbols.simpleName(packet.getClass()) + ": " + NativeSymbols.simpleName(exception.getClass())
                  );
               }
            }
         } finally {
            if (previous == null) {
               this.processing.remove();
            } else {
               this.processing.set(previous);
            }
         }
      }
   }

   private void releaseDue() {
      List<Packet<?>> packets = new ArrayList<>();
      synchronized (this.packetLock) {
         Iterator<Entry<Integer, List<Packet<?>>>> iterator = this.held.entrySet().iterator();

         while (iterator.hasNext()) {
            Entry<Integer, List<Packet<?>>> entry = iterator.next();
            if (this.tick < entry.getKey()) {
               break;
            }

            packets.addAll(entry.getValue());
            iterator.remove();
         }

         this.tick++;
      }

      this.process(packets);
   }

   @Override
   public void guiButtonToggled(ButtonSetting setting) {
      if (!this.slinky.owns(setting) && !this.plus.owns(setting)) {
         if (setting == this.onlyMovement) {
            this.flush();
         } else if (setting == this.showServerPosition) {
            if (!setting.isToggled()) {
               this.ghost = null;
            } else if (this.holding) {
               this.makeGhost(this.target);
            }
         }
      } else {
         this.guiUpdate();
      }
   }

   private EntityLivingBase findTarget() {
      if (ModuleManager.killAura != null && ModuleManager.killAura.isEnabled() && KillAura.target != null && this.valid(KillAura.target)) {
         return KillAura.target;
      }

      if (ModuleManager.aimAssist != null && ModuleManager.aimAssist.isEnabled()) {
         Entity aimed = ModuleManager.aimAssist.getAimAssistTarget();
         if (aimed instanceof EntityLivingBase && this.valid((EntityLivingBase)aimed)) {
            return (EntityLivingBase)aimed;
         }
      }

      double halfFov = this.fov.getInput() / 2.0;
      double best = 999.0;
      EntityPlayer found = null;

      for (EntityPlayer player : mc.theWorld.playerEntities) {
         if (player != mc.thePlayer
            && player.deathTime == 0
            && this.valid(player)
            && !AntiBot.isBot(player)
            && !(mc.thePlayer.getDistanceSqToEntity(player) > this.scanRangeSq)) {
            double yaw = RotationUtils.distanceFromYaw(player, false);
            if (!(yaw > halfFov) && !Utils.isFriended(player) && (!this.ignoreTeammates.isToggled() || !Utils.isTeammate(player)) && yaw < best) {
               best = yaw;
               found = player;
            }
         }
      }

      return found;
   }

   private void makeGhost(EntityLivingBase entity) {
      EntityOtherPlayerMP copy = new EntityOtherPlayerMP(mc.theWorld, mc.thePlayer.getGameProfile());
      copy.copyLocationAndAnglesFrom(entity);
      Vec3 position = this.serverPos;
      copy.setPosition(position.xCoord, position.yCoord, position.zCoord);
      copy.setPositionAndRotation2(position.xCoord, position.yCoord, position.zCoord, entity.rotationYaw, entity.rotationPitch, 0, false);
      this.ghost = copy;
   }

   @Override
   public void onUpdate() {
      if (this.augustusMode()) {
         this.augustus.tickEnd();
      } else if (!this.slinkyMode()) {
         if (this.plusMode()) {
            this.plus.tick();
         } else if (Utils.nullCheck() && !mc.isSingleplayer()) {
            this.guiUpdate();
            EntityLivingBase entity = this.findTarget();
            if (this.holding) {
               if (entity != this.target || !this.targetValid()) {
                  this.flushRaven();
                  return;
               }

               EntityOtherPlayerMP copy = this.ghost;
               if (copy != null) {
                  copy.prevPosX = copy.lastTickPosX = copy.posX;
                  copy.prevPosY = copy.lastTickPosY = copy.posY;
                  copy.prevPosZ = copy.lastTickPosZ = copy.posZ;
                  copy.onLivingUpdate();
               }

               this.releaseDue();
            } else {
               if (entity != null) {
                  this.target = entity;
                  this.updateServerPos();
               }

               this.ready = this.target != null && this.targetValid();
            }
         } else {
            this.discardPackets();
         }
      }
   }

   private void discardPackets() {
      synchronized (this.packetLock) {
         this.held.clear();
         this.reset();
         this.serverPos = null;
      }
   }

   @SubscribeEvent
   public void onWorldUnload(Unload event) {
      if (event.world == mc.theWorld) {
         this.discardPackets();
         this.augustus.clear(false);
         this.slinky.clear(false);
         this.plus.clear(false);
      }
   }

   @SubscribeEvent
   public void onRenderWorld(RenderWorldLastEvent event) {
      if (this.augustusMode()) {
         this.augustus.render(event.partialTicks);
      } else if (this.slinkyMode()) {
         this.slinky.render(event.partialTicks);
      } else if (this.plusMode()) {
         this.plus.render(event.partialTicks);
      } else if (Utils.nullCheck()) {
         EntityOtherPlayerMP copy = this.ghost;
         if (copy != null) {
            RenderManager renderManager = mc.getRenderManager();
            double x = copy.lastTickPosX + (copy.posX - copy.lastTickPosX) * event.partialTicks - renderManager.viewerPosX;
            double y = copy.lastTickPosY + (copy.posY - copy.lastTickPosY) * event.partialTicks - renderManager.viewerPosY;
            double z = copy.lastTickPosZ + (copy.posZ - copy.lastTickPosZ) * event.partialTicks - renderManager.viewerPosZ;
            AxisAlignedBB bounds = copy.getEntityBoundingBox().expand(0.1, 0.1, 0.1);
            AxisAlignedBB box = new AxisAlignedBB(
               bounds.minX - copy.posX + x,
               bounds.minY - copy.posY + y,
               bounds.minZ - copy.posZ + z,
               bounds.maxX - copy.posX + x,
               bounds.maxY - copy.posY + y,
               bounds.maxZ - copy.posZ + z
            );
            GL11.glBlendFunc(770, 771);
            GL11.glEnable(3042);
            GL11.glDisable(3553);
            this.filledBox(
               box,
               this.positionColor.getRed() / 255.0F,
               this.positionColor.getGreen() / 255.0F,
               this.positionColor.getBlue() / 255.0F,
               this.positionColor.getAlpha() / 255.0F
            );
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glEnable(3553);
            GL11.glDisable(3042);
         }
      }
   }

   private void filledBox(AxisAlignedBB box, float red, float green, float blue, float alpha) {
      Tessellator tessellator = Tessellator.getInstance();
      WorldRenderer renderer = tessellator.getWorldRenderer();
      renderer.begin(7, DefaultVertexFormats.POSITION_COLOR);
      double[][] vertices = new double[][]{
         {box.minX, box.minY, box.minZ},
         {box.minX, box.maxY, box.minZ},
         {box.maxX, box.maxY, box.minZ},
         {box.maxX, box.minY, box.minZ},
         {box.minX, box.minY, box.maxZ},
         {box.maxX, box.minY, box.maxZ},
         {box.maxX, box.maxY, box.maxZ},
         {box.minX, box.maxY, box.maxZ},
         {box.minX, box.minY, box.minZ},
         {box.minX, box.minY, box.maxZ},
         {box.minX, box.maxY, box.maxZ},
         {box.minX, box.maxY, box.minZ},
         {box.maxX, box.minY, box.minZ},
         {box.maxX, box.maxY, box.minZ},
         {box.maxX, box.maxY, box.maxZ},
         {box.maxX, box.minY, box.maxZ},
         {box.minX, box.minY, box.minZ},
         {box.maxX, box.minY, box.minZ},
         {box.maxX, box.minY, box.maxZ},
         {box.minX, box.minY, box.maxZ},
         {box.minX, box.maxY, box.minZ},
         {box.minX, box.maxY, box.maxZ},
         {box.maxX, box.maxY, box.maxZ},
         {box.maxX, box.maxY, box.minZ}
      };

      for (double[] vertex : vertices) {
         renderer.pos(vertex[0], vertex[1], vertex[2]).color(red, green, blue, alpha).endVertex();
      }

      tessellator.draw();
   }

   public boolean isRenderingServerPositionFor(EntityLivingBase entity) {
      if (this.mode.getInput() == 1.0) {
         return this.augustus.isRendering(entity);
      } else if (this.mode.getInput() == 2.0) {
         return this.isEnabled() && this.slinky.isRendering(entity);
      } else {
         return this.mode.getInput() == 3.0
            ? this.isEnabled() && this.plus.isRendering(entity)
            : this.isEnabled() && this.holding && this.showServerPosition.isToggled() && this.target == entity && this.ghost != null;
      }
   }

   public Vec3 getBacktrackPosition() {
      if (this.mode.getInput() == 1.0) {
         return this.augustus.position();
      } else if (this.mode.getInput() == 2.0) {
         return this.slinky.realPosition();
      } else if (this.mode.getInput() == 3.0) {
         return this.plus.realPosition();
      } else {
         return this.holding && this.target != null && !this.target.isDead ? this.serverPos : null;
      }
   }

   public EntityLivingBase getBacktrackTarget() {
      if (this.mode.getInput() == 1.0) {
         return this.augustus.target();
      } else if (this.mode.getInput() == 2.0) {
         return this.slinky.activeTarget();
      } else if (this.mode.getInput() == 3.0) {
         return this.plus.activeTarget();
      } else {
         return this.holding && this.target != null && !this.target.isDead ? this.target : null;
      }
   }
}
