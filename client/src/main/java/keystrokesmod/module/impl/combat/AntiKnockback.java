package keystrokesmod.module.impl.combat;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import io.github.raveninjection.client.platform.NativeSymbols;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.TreeMap;
import java.util.Map.Entry;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorS12PacketEntityVelocity;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.movement.LongJump;
import keystrokesmod.module.impl.player.NoRotate;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.PacketUtils;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.scaffold.ScaffoldSupport.MoveUtils;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.monster.EntityGolem;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.network.Packet;
import net.minecraft.network.ThreadQuickExitException;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.server.S02PacketChat;
import net.minecraft.network.play.server.S06PacketUpdateHealth;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S14PacketEntity;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.network.play.server.S22PacketMultiBlockChange;
import net.minecraft.network.play.server.S23PacketBlockChange;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraft.network.play.server.S29PacketSoundEffect;
import net.minecraft.network.play.server.S2APacketParticles;
import net.minecraft.network.play.server.S3BPacketScoreboardObjective;
import net.minecraft.network.play.server.S3CPacketUpdateScore;
import net.minecraft.network.play.server.S3DPacketDisplayScoreboard;
import net.minecraft.network.play.server.S3EPacketTeams;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import org.lwjgl.input.Mouse;

public class AntiKnockback extends Module {
   public final SliderSetting horizontal;
   public final SliderSetting vertical;
   public final ButtonSetting disableInLobby;
   public final ButtonSetting onlyWhileMoving;
   public final ButtonSetting cancelBurning;
   public final ButtonSetting cancelExplosion;
   public final ButtonSetting cancelGround;
   public final ButtonSetting cancelOffGround;
   public final ButtonSetting cancelWhileFalling;
   public final SliderSetting cancelInterval;
   public final SliderSetting damageBoost;
   public final ButtonSetting boostWithLmb;
   public final SliderSetting delay;
   public final ButtonSetting delayIfLanding;
   public final ButtonSetting delayOnlyMidair;
   public final ButtonSetting delayOnlyTargeting;
   public final ButtonSetting delaySimultaneously;
   public final ButtonSetting delayUntilGround;
   public final ButtonSetting disableAttackWhileDelay;
   public boolean disable;
   private final TreeMap<Long, List<Packet<?>>> delayed = new TreeMap<>();
   private final Object lock = new Object();
   private final AtomicLong tick = new AtomicLong(1L);
   private final AtomicLong delayUntil = new AtomicLong();
   private final AtomicLong delayTicks = new AtomicLong();
   private final AtomicBoolean startedMidair = new AtomicBoolean();
   private final ThreadLocal<Packet<?>> processing = new ThreadLocal<>();
   private long boostStage;
   private long cancelCount;
   private long explosionAt;
   private long fireballStage;
   private long fireballAt;
   private volatile long lastExplosion;
   private volatile double cachedGroundHeight = -1.0;
   private volatile boolean cachedLmbDown;
   private volatile boolean cachedTargeting;

   public AntiKnockback() {
      super("AntiKnockback", category.combat);
      this.registerSetting(new DescriptionSetting("Overrides Velocity."));
      this.registerSetting(this.horizontal = new SliderSetting("Horizontal", "%", 100.0, 0.0, 100.0, 1.0));
      this.registerSetting(this.vertical = new SliderSetting("Vertical", "%", 100.0, 0.0, 100.0, 1.0));
      this.registerSetting(this.disableInLobby = new ButtonSetting("Disable in lobby", true));
      this.registerSetting(this.onlyWhileMoving = new ButtonSetting("Only while moving", false));
      this.registerSetting(this.cancelBurning = new ButtonSetting("Cancel burning", false));
      this.registerSetting(this.cancelExplosion = new ButtonSetting("Cancel explosion", false));
      this.registerSetting(this.cancelGround = new ButtonSetting("Cancel ground", false));
      this.registerSetting(this.cancelOffGround = new ButtonSetting("Cancel off ground", false));
      this.registerSetting(this.cancelWhileFalling = new ButtonSetting("Cancel while falling", false));
      this.registerSetting(this.cancelInterval = new SliderSetting("Cancel interval", "", "§cDisabled", 1.0, 1.0, 5.0, 1.0));
      this.registerSetting(this.damageBoost = new SliderSetting("Damage boost", "x", "§cDisabled", 0.8, 0.8, 1.6, 0.01));
      this.registerSetting(this.boostWithLmb = new ButtonSetting("Boost with LMB", false));
      this.registerSetting(this.delay = new SliderSetting("Delay", "ms", "§cDisabled", 0.0, 0.0, 2000.0, 50.0));
      this.registerSetting(this.delayIfLanding = new ButtonSetting("Delay if landing", false));
      this.registerSetting(this.delayOnlyMidair = new ButtonSetting("Delay only midair", false));
      this.registerSetting(this.delayOnlyTargeting = new ButtonSetting("Delay only targeting", false));
      this.registerSetting(this.delaySimultaneously = new ButtonSetting("Delay simultaneously", false));
      this.registerSetting(this.delayUntilGround = new ButtonSetting("Delay until ground", false));
      this.registerSetting(this.disableAttackWhileDelay = new ButtonSetting("Disable attack while delay", false));
      this.liteModule = true;
   }

   public boolean isDelaying() {
      return this.isEnabled() && this.delayUntil.get() != 0L;
   }

   public boolean shouldDisableAttack() {
      return this.isEnabled() && this.disableAttackWhileDelay.isToggled() && this.delayUntil.get() != 0L;
   }

   public void resetDelay() {
      this.release(true);
      this.delayUntil.set(0L);
      this.startedMidair.set(false);
   }

   public static boolean delayable(Packet<?> packet) {
      return !passesThrough(packet);
   }

   public static boolean passesThrough(Packet<?> packet) {
      return packet instanceof S02PacketChat
         || packet instanceof S06PacketUpdateHealth
         || packet instanceof S14PacketEntity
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

   public static boolean landsWithinHeight(double height, double motionY, int ticks) {
      if (height < 0.0) {
         return false;
      }

      double fallen = 0.0;

      for (int i = 0; i < ticks; i++) {
         if (motionY < 0.0 && (fallen -= motionY) >= height) {
            return true;
         }

         motionY = (motionY - 0.08) * 0.98;
      }

      return false;
   }

   private boolean isOwnVelocity(S12PacketEntityVelocity p) {
      return mc.thePlayer != null
         && p.getEntityID() == mc.thePlayer.getEntityId()
         && p.getMotionY() != -627
         && p.getMotionY() < 4500
         && Math.abs(System.currentTimeMillis() - this.lastExplosion) >= 10L;
   }

   private boolean hasVelocity(List<Packet<?>> list) {
      for (Packet<?> packet : list) {
         if (packet instanceof S12PacketEntityVelocity && this.isOwnVelocity((S12PacketEntityVelocity)packet)) {
            return true;
         }
      }

      return false;
   }

   private boolean anyVelocityDelayed() {
      for (List<Packet<?>> list : this.delayed.values()) {
         if (!list.isEmpty() && this.hasVelocity(list)) {
            return true;
         }
      }

      return false;
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onReceivePacket(ReceivePacketEvent e) {
      if (!e.isCanceled()) {
         Packet<?> packet = e.getPacket();
         if (packet != null && this.processing.get() != packet) {
            if (Utils.nullCheck()
               && packet instanceof S27PacketExplosion explosion
               && mc.thePlayer.getDistanceSq(explosion.getX(), explosion.getY(), explosion.getZ()) <= 25.0) {
               this.lastExplosion = System.currentTimeMillis();
            }

            if (PacketUtils.isReprocessing(packet)) {
               if (!this.filter(packet)) {
                  e.setCanceled(true);
               }
            } else {
               if (this.delayTicks.get() != 0L) {
                  if (mc.getNetHandler() != null && !mc.isSingleplayer() && this.active()) {
                     boolean flushBacktrack = false;
                     List<Packet<?>> list = null;
                     boolean cancelEvent = false;
                     synchronized (this.lock) {
                        if (this.delayUntil.get() == 0L && packet instanceof S12PacketEntityVelocity && this.isOwnVelocity((S12PacketEntityVelocity)packet)) {
                           boolean start = (!this.delayOnlyMidair.isToggled() || !mc.thePlayer.onGround)
                              && (!this.delayOnlyTargeting.isToggled() || this.cachedTargeting)
                              && (!this.delayIfLanding.isToggled() || this.landsWithinCached(this.delayTicks.intValue()));
                           if (start) {
                              flushBacktrack = true;
                              this.delayUntil.set(this.tick.get());
                              this.startedMidair.set(!mc.thePlayer.onGround);
                           }
                        }

                        if (this.delayUntil.get() != 0L && !passesThrough(packet)) {
                           boolean hold = true;
                           if (!this.delaySimultaneously.isToggled()
                              && packet instanceof S12PacketEntityVelocity
                              && this.isOwnVelocity((S12PacketEntityVelocity)packet)
                              && this.anyVelocityDelayed()) {
                              list = this.drain();
                              this.delayUntil.set(0L);
                              this.startedMidair.set(false);
                              hold = false;
                           }

                           if (hold) {
                              this.delayPacket(packet);
                              cancelEvent = true;
                           }
                        }
                     }

                     if (flushBacktrack && ModuleManager.backtrack != null && ModuleManager.backtrack.isHolding()) {
                        ModuleManager.backtrack.flush();
                     }

                     if (cancelEvent) {
                        e.setCanceled(true);
                        return;
                     }

                     if (list != null) {
                        this.process(list);
                     }
                  } else if (this.delayUntil.get() != 0L) {
                     synchronized (this.lock) {
                        this.delayed.clear();
                        this.delayUntil.set(0L);
                        this.startedMidair.set(false);
                     }
                  }
               }

               if (!this.filter(packet)) {
                  e.setCanceled(true);
               }
            }
         }
      }
   }

   private boolean process(List<Packet<?>> list) {
      NetHandlerPlayClient handler = mc.getNetHandler();
      if (!list.isEmpty() && Utils.nullCheck() && handler != null) {
         boolean velocity = false;
         Packet<?> previousProcessing = this.processing.get();

         try {
            for (Packet<?> packet : list) {
               if (!Utils.nullCheck() || mc.getNetHandler() != handler) {
                  break;
               }

               if (!velocity && packet instanceof S12PacketEntityVelocity && this.isOwnVelocity((S12PacketEntityVelocity)packet)) {
                  velocity = true;
               }

               if (this.filter(packet)) {
                  this.processing.set(packet);
                  Packet<?> previousReprocessing = PacketUtils.beginReprocessing(packet);

                  try {
                     ReceivePacketEvent replay = new ReceivePacketEvent(packet);
                     NativeEvents.EVENT_BUS.post(replay);
                     if (!replay.isCanceled()) {
                        ((Packet<NetHandlerPlayClient>)packet).processPacket(handler);
                     }
                  } catch (ThreadQuickExitException exception) {
                  } catch (Throwable throwable) {
                     Utils.sendMessage(
                        System.currentTimeMillis() % 10000L
                           + " &cdelay kb e4 "
                           + NativeSymbols.simpleName(packet.getClass())
                           + " "
                           + NativeSymbols.simpleName(throwable.getClass())
                     );
                  } finally {
                     PacketUtils.endReprocessing(previousReprocessing);
                  }
               }
            }
         } finally {
            if (previousProcessing == null) {
               this.processing.remove();
            } else {
               this.processing.set(previousProcessing);
            }
         }

         return velocity;
      } else {
         return false;
      }
   }

   public void release(boolean all) {
      List<Packet<?>> list = null;
      synchronized (this.lock) {
         if (this.delayed.isEmpty()) {
            return;
         }

         if (!Utils.nullCheck()) {
            this.delayed.clear();
            this.delayUntil.set(0L);
            this.startedMidair.set(false);
            return;
         }

         if (all) {
            list = this.drain();
            this.delayUntil.set(0L);
            this.startedMidair.set(false);
         } else {
            boolean velocity = false;

            Entry<Long, List<Packet<?>>> entry;
            for (Iterator<Entry<Long, List<Packet<?>>>> it = this.delayed.entrySet().iterator();
               it.hasNext() && (entry = it.next()).getKey() <= this.tick.get();
               it.remove()
            ) {
               List<Packet<?>> packets = entry.getValue();
               if (!packets.isEmpty()) {
                  if (!velocity && this.hasVelocity(packets)) {
                     velocity = true;
                  }

                  if (list == null) {
                     list = new ArrayList<>();
                  }

                  list.addAll(packets);
                  packets.clear();
               }
            }

            if (velocity && !this.anyVelocityDelayed()) {
               List<Packet<?>> rest = this.drain();
               this.delayUntil.set(0L);
               this.startedMidair.set(false);
               if (rest != null && !rest.isEmpty()) {
                  if (list == null) {
                     list = new ArrayList<>();
                  }

                  list.addAll(rest);
               }
            }
         }
      }

      if (list != null) {
         this.process(list);
      }
   }

   private List<Packet<?>> drain() {
      ArrayList<Packet<?>> list = null;
      if (!this.delayed.isEmpty()) {
         for (List<Packet<?>> packets : this.delayed.values()) {
            if (!packets.isEmpty()) {
               if (list == null) {
                  list = new ArrayList<>();
               }

               list.addAll(packets);
               packets.clear();
            }
         }

         this.delayed.clear();
      }

      return list;
   }

   private void delayPacket(Packet<?> packet) {
      long releaseAt = this.tick.get() + this.delayTicks.get();
      List<Packet<?>> list = this.delayed.computeIfAbsent(releaseAt, k -> new ArrayList<>());
      list.add(packet);
   }

   @Override
   public void onEnable() {
      this.delayTicks.set((int)this.delay.getInput() / 50);
   }

   @Override
   public void onDisable() {
      this.boostStage = 0L;
      this.cancelCount = 0L;
      this.explosionAt = 0L;
      this.resetFireball();
      this.resetDelay();
   }

   @SubscribeEvent
   public void onJoin(EntityJoinWorldEvent e) {
      if (e.entity == mc.thePlayer) {
         this.tick.set(1L);
         this.boostStage = 0L;
      }
   }

   @SubscribeEvent
   public void onWorldUnload(Unload e) {
      if (e.world == mc.theWorld) {
         synchronized (this.lock) {
            this.delayed.clear();
         }

         this.delayUntil.set(0L);
         this.startedMidair.set(false);
         this.tick.set(1L);
         this.boostStage = 0L;
         this.cancelCount = 0L;
         this.explosionAt = 0L;
         this.cachedGroundHeight = -1.0;
         this.cachedLmbDown = false;
         this.cachedTargeting = false;
         this.resetFireball();
      }
   }

   @SubscribeEvent
   public void onSendPacket(SendPacketEvent e) {
      if (e.getPacket() instanceof C08PacketPlayerBlockPlacement) {
         C08PacketPlayerBlockPlacement p = (C08PacketPlayerBlockPlacement)e.getPacket();
         if (p.getPlacedBlockDirection() != 255) {
            if (p.getStack() != null && p.getStack().getItem() == Items.fire_charge) {
               if (ModuleManager.longJump == null || !ModuleManager.longJump.isEnabled() || !LongJump.function && !LongJump.stopVelocity) {
                  this.fireballAt = System.currentTimeMillis();
                  this.fireballStage = 1L;
               }
            }
         }
      }
   }

   @Override
   public void onUpdate() {
      if (!Utils.nullCheck()) {
         this.cachedGroundHeight = -1.0;
         this.cachedLmbDown = false;
         this.cachedTargeting = false;
      } else {
         this.cachedLmbDown = Mouse.isCreated() && Mouse.isButtonDown(0);
         this.cachedTargeting = this.delayOnlyTargeting.isToggled() && this.isTargeting();
         this.cachedGroundHeight = (this.delayIfLanding.isToggled() || this.cancelWhileFalling.isToggled()) && !mc.thePlayer.onGround
            ? this.heightAboveGround()
            : 0.0;
         int n = (int)this.delay.getInput() / 50;
         if (this.delayTicks.get() != n && this.delayUntil.get() != 0L) {
            this.release(true);
         }

         this.delayTicks.set(n);
         if (this.fireballStage > 0L && Math.abs(System.currentTimeMillis() - this.fireballAt) > 750L) {
            this.resetFireball();
         }

         if (this.boostStage > 0L) {
            double speed = MoveUtils.speed();
            if (this.boostStage == 1L) {
               double boosted = Math.max(speed * this.damageBoost.getInput(), 0.35) - 0.001 * Math.random();
               MoveUtils.strafe(boosted);
            } else if (this.boostStage == 2L) {
               MoveUtils.strafe(0.35 - 0.001 * Math.random());
            }

            this.boostStage = 0L;
         }

         if (this.delayUntil.get() != 0L) {
            if (this.delayUntilGround.isToggled() && this.startedMidair.get() && mc.thePlayer.onGround) {
               this.release(true);
            } else {
               this.release(false);
            }
         }

         this.tick.incrementAndGet();
      }
   }

   @Override
   public String getInfo() {
      return this.delay.getInput() > 0.0 && this.horizontal.getInput() == 100.0 && this.vertical.getInput() == 100.0
         ? Utils.asWholeNum(this.delay.getInput()) + "ms"
         : Utils.asWholeNum(this.horizontal.getInput()) + "% " + Utils.asWholeNum(this.vertical.getInput()) + "%";
   }

   private void resetFireball() {
      this.fireballStage = 0L;
      this.fireballAt = 0L;
   }

   private boolean canBoost() {
      return !mc.thePlayer.onGround
         && Utils.isMoving()
         && !mc.thePlayer.isBurning()
         && !mc.thePlayer.isInWater()
         && !mc.thePlayer.isInLava()
         && mc.currentScreen == null
         && !NoRotate.sinceSetback(3000L);
   }

   private boolean isTargeting() {
      Entity aura = KillAura.target;
      Entity assist = ModuleManager.aimAssist != null && ModuleManager.aimAssist.isEnabled() ? ModuleManager.aimAssist.getAimAssistTarget() : null;
      Entity hovered = mc.objectMouseOver != null ? mc.objectMouseOver.entityHit : null;
      return isCombatTarget(aura) || isCombatTarget(assist) || isCombatTarget(hovered);
   }

   private static boolean isCombatTarget(Entity entity) {
      return entity instanceof EntityPlayer || entity instanceof EntityMob || entity instanceof EntityGolem || entity instanceof EntitySlime;
   }

   private double heightAboveGround() {
      Vec3 from = new Vec3(mc.thePlayer.posX, mc.thePlayer.posY + mc.thePlayer.getEyeHeight(), mc.thePlayer.posZ);
      Vec3 dir = RotationUtils.getVectorForRotation(90.0F, 0.0F);
      Vec3 to = from.addVector(dir.xCoord * 100.0, dir.yCoord * 100.0, dir.zCoord * 100.0);
      MovingObjectPosition hit = mc.theWorld.rayTraceBlocks(from, to, false, false, false);
      if (hit != null && hit.typeOfHit == MovingObjectType.BLOCK) {
         double y = mc.thePlayer.posY;
         IBlockState state = mc.theWorld.getBlockState(hit.getBlockPos());
         Block block = state == null ? null : state.getBlock();
         if (block != null && (block.getMaterial().isSolid() || block == Blocks.carpet || block == Blocks.waterlily)) {
            y -= block.getBlockBoundsMaxY();
         }

         return Math.max(y - hit.getBlockPos().getY(), 0.0);
      } else {
         return -1.0;
      }
   }

   private boolean landsWithinCached(int index) {
      return mc.thePlayer.onGround ? false : landsWithinHeight(this.cachedGroundHeight, mc.thePlayer.motionY, index);
   }

   private boolean scale(S12PacketEntityVelocity p) {
      double h = this.horizontal.getInput();
      double v = this.vertical.getInput();
      if (h == 0.0 && v == 0.0) {
         return false;
      }

      if (h == 0.0) {
         double motionY2 = p.getMotionY() / 8000.0 * (v / 100.0);
         if (mc.isCallingFromMinecraftThread()) {
            if (mc.thePlayer != null) {
               mc.thePlayer.motionY = motionY2;
            }
         } else {
            mc.addScheduledTask(() -> {
               if (mc.thePlayer != null) {
                  mc.thePlayer.motionY = motionY2;
               }
            });
         }

         return false;
      } else {
         if (h == 100.0 && v == 100.0) {
            return true;
         }

         int x = h == 100.0 ? p.getMotionX() : (int)(p.getMotionX() * (h / 100.0));
         int y = v == 100.0 ? p.getMotionY() : (int)(p.getMotionY() * (v / 100.0));
         int z = h == 100.0 ? p.getMotionZ() : (int)(p.getMotionZ() * (h / 100.0));
         if (p instanceof IAccessorS12PacketEntityVelocity accessor) {
            if (h != 100.0) {
               accessor.setMotionX(x);
               accessor.setMotionZ(z);
            }

            if (v != 100.0) {
               accessor.setMotionY(y);
            }

            return true;
         } else {
            mc.thePlayer.motionX = x / 8000.0;
            mc.thePlayer.motionY = y / 8000.0;
            mc.thePlayer.motionZ = z / 8000.0;
            return false;
         }
      }
   }

   private boolean filter(Packet<?> packet) {
      if (this.active()) {
         if (packet instanceof S12PacketEntityVelocity p) {
            if (p.getEntityID() != mc.thePlayer.getEntityId()) {
               return true;
            }

            if (this.fireballStage == 2L) {
               this.resetFireball();
               return true;
            }

            if (!this.disable && !LongJump.stopVelocity) {
               if (this.explosionAt > 0L) {
                  if (Math.abs(System.currentTimeMillis() - this.explosionAt) < 10L) {
                     this.explosionAt = 0L;
                     return false;
                  }

                  this.explosionAt = 0L;
               }

               if (!mc.thePlayer.onGround) {
                  if (this.damageBoost.getInput() > 0.8 && (!this.boostWithLmb.isToggled() || this.cachedLmbDown) && this.canBoost()) {
                     this.boostStage = 1L;
                     return true;
                  }

                  if (this.cancelOffGround.isToggled()) {
                     return false;
                  }

                  if (this.cancelWhileFalling.isToggled() && (mc.thePlayer.motionY < -0.55 || mc.thePlayer.motionY < -0.08 && this.cachedGroundHeight > 5.0)) {
                     return false;
                  }
               } else if (this.cancelGround.isToggled()) {
                  return false;
               }

               if (this.cancelBurning.isToggled() && mc.thePlayer.isBurning() && Math.abs(p.getMotionX()) < 2010 && Math.abs(p.getMotionZ()) < 2010) {
                  return false;
               }

               if (this.cancelInterval.getInput() > 1.0 && ++this.cancelCount >= this.cancelInterval.getInput() && !mc.thePlayer.onGround) {
                  this.cancelCount = 0L;
                  return false;
               }

               return this.scale(p);
            }

            return true;
         }

         if (packet instanceof S27PacketExplosion) {
            if (this.disable || LongJump.stopVelocity) {
               return true;
            }

            S27PacketExplosion p = (S27PacketExplosion)packet;
            double d = mc.thePlayer.getDistanceSq(p.getX(), p.getY(), p.getZ());
            if (this.fireballStage == 1L && d <= 6.0) {
               this.fireballAt = System.currentTimeMillis();
               this.fireballStage = 2L;
               return true;
            }

            if (this.cancelExplosion.isToggled() && d <= 25.0) {
               this.explosionAt = System.currentTimeMillis();
               return false;
            }
         }
      }

      return true;
   }

   private boolean active() {
      if (!Utils.nullCheck()) {
         return false;
      } else {
         return this.onlyWhileMoving.isToggled() && !Utils.isMoving() ? false : !this.disableInLobby.isToggled() || !Utils.isLobby();
      }
   }
}
