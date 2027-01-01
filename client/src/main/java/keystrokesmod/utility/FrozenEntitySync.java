package keystrokesmod.utility;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.Entity;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S04PacketEntityEquipment;
import net.minecraft.network.play.server.S0APacketUseBed;
import net.minecraft.network.play.server.S0BPacketAnimation;
import net.minecraft.network.play.server.S0CPacketSpawnPlayer;
import net.minecraft.network.play.server.S0DPacketCollectItem;
import net.minecraft.network.play.server.S0EPacketSpawnObject;
import net.minecraft.network.play.server.S0FPacketSpawnMob;
import net.minecraft.network.play.server.S10PacketSpawnPainting;
import net.minecraft.network.play.server.S11PacketSpawnExperienceOrb;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S13PacketDestroyEntities;
import net.minecraft.network.play.server.S14PacketEntity;
import net.minecraft.network.play.server.S18PacketEntityTeleport;
import net.minecraft.network.play.server.S19PacketEntityHeadLook;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.network.play.server.S1BPacketEntityAttach;
import net.minecraft.network.play.server.S1CPacketEntityMetadata;
import net.minecraft.network.play.server.S1DPacketEntityEffect;
import net.minecraft.network.play.server.S1EPacketRemoveEntityEffect;
import net.minecraft.network.play.server.S2CPacketSpawnGlobalEntity;

public class FrozenEntitySync {
   private static final FrozenEntitySync INSTANCE = new FrozenEntitySync();
   private final Queue<Packet<?>> liveEntityQueue = new ConcurrentLinkedQueue<>();
   private final Queue<Packet<?>> deferredQueue = new ConcurrentLinkedQueue<>();
   private boolean active;
   private long lastFrozenTickNano;
   private double frozenTickAccumulator;
   private static final long TICK_NANOS = 50000000L;
   private static final int MAX_STEPS_PER_FRAME = 10;

   public static FrozenEntitySync get() {
      return INSTANCE;
   }

   public boolean isActive() {
      return this.active;
   }

   public void start() {
      if (!this.active) {
         this.active = true;
         this.lastFrozenTickNano = System.nanoTime();
         this.frozenTickAccumulator = 0.0;
      }
   }

   public void stop() {
      if (this.active) {
         this.active = false;
         this.flush();
      }
   }

   public void clearAll() {
      this.active = false;
      this.liveEntityQueue.clear();
      this.deferredQueue.clear();
      this.frozenTickAccumulator = 0.0;
   }

   public boolean intercept(Packet<?> packet) {
      if (!this.active) {
         return false;
      }

      if (isEntityPacket(packet)) {
         this.liveEntityQueue.add(packet);
      } else {
         this.deferredQueue.add(packet);
      }

      return true;
   }

   public void pumpFrame() {
      if (this.active) {
         Minecraft mc = Minecraft.getMinecraft();
         if (mc.theWorld != null && mc.thePlayer != null) {
            this.drainLiveQueue();
            long now = System.nanoTime();
            long elapsed = now - this.lastFrozenTickNano;
            this.lastFrozenTickNano = now;
            this.frozenTickAccumulator += elapsed;
            int steps = 0;

            while (this.frozenTickAccumulator >= 5.0E7 && steps < 10) {
               this.frozenTickAccumulator -= 5.0E7;
               steps++;
               this.tickNonLocalEntities(mc);
            }

            if (steps >= 10) {
               this.frozenTickAccumulator = 0.0;
            }

            float frozenPartial = (float)(this.frozenTickAccumulator / 5.0E7);
            net.minecraft.util.Timer timer = ((IAccessorMinecraft)mc).getTimer();
            timer.renderPartialTicks = frozenPartial;
            this.snapLocalPlayerInterpolation(mc.thePlayer);
         }
      }
   }

   private void snapLocalPlayerInterpolation(EntityPlayerSP player) {
      player.lastTickPosX = player.posX;
      player.lastTickPosY = player.posY;
      player.lastTickPosZ = player.posZ;
      player.prevRotationYaw = player.rotationYaw;
      player.prevRotationPitch = player.rotationPitch;
      player.prevRotationYawHead = player.rotationYawHead;
      player.prevRenderYawOffset = player.renderYawOffset;
      player.prevLimbSwingAmount = player.limbSwingAmount;
      player.prevSwingProgress = player.swingProgress;
      player.prevCameraPitch = player.cameraPitch;
   }

   public void flush() {
      this.drainLiveQueue();

      Packet<?> p;
      while ((p = this.deferredQueue.poll()) != null) {
         PacketUtils.receivePacketNoEvent(p);
      }

      this.frozenTickAccumulator = 0.0;
   }

   private void drainLiveQueue() {
      Packet<?> p;
      while ((p = this.liveEntityQueue.poll()) != null) {
         PacketUtils.receivePacketNoEvent(p);
      }
   }

   private void tickNonLocalEntities(Minecraft mc) {
      EntityPlayerSP local = mc.thePlayer;

      for (int i = 0; i < mc.theWorld.weatherEffects.size(); i++) {
         Entity entity = mc.theWorld.weatherEffects.get(i);

         try {
            entity.ticksExisted++;
            entity.onUpdate();
         } catch (Throwable exception) {
         }

         if (entity.isDead) {
            mc.theWorld.weatherEffects.remove(i--);
         }
      }

      for (Entity entity : mc.theWorld.loadedEntityList) {
         if (entity != null && !entity.isDead && entity != local) {
            if (entity.ridingEntity != null) {
               if (!entity.ridingEntity.isDead && entity.ridingEntity.riddenByEntity == entity) {
                  continue;
               }

               entity.ridingEntity.riddenByEntity = null;
               entity.ridingEntity = null;
            }

            try {
               mc.theWorld.updateEntityWithOptionalForce(entity, true);
            } catch (Throwable exception2) {
            }
         }
      }
   }

   private static boolean isEntityPacket(Packet<?> packet) {
      return packet instanceof S0CPacketSpawnPlayer
         || packet instanceof S0FPacketSpawnMob
         || packet instanceof S0EPacketSpawnObject
         || packet instanceof S10PacketSpawnPainting
         || packet instanceof S11PacketSpawnExperienceOrb
         || packet instanceof S2CPacketSpawnGlobalEntity
         || packet instanceof S12PacketEntityVelocity
         || packet instanceof S13PacketDestroyEntities
         || packet instanceof S14PacketEntity
         || packet instanceof S18PacketEntityTeleport
         || packet instanceof S19PacketEntityHeadLook
         || packet instanceof S0BPacketAnimation
         || packet instanceof S0APacketUseBed
         || packet instanceof S1BPacketEntityAttach
         || packet instanceof S1CPacketEntityMetadata
         || packet instanceof S04PacketEntityEquipment
         || packet instanceof S1DPacketEntityEffect
         || packet instanceof S1EPacketRemoveEntityEffect
         || packet instanceof S19PacketEntityStatus
         || packet instanceof S0DPacketCollectItem;
   }
}
