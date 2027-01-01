package keystrokesmod.lag.handler;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import io.github.raveninjection.client.runtime.GamePackets;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import keystrokesmod.event.GameTickEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.lag.api.EnumLagDirection;
import keystrokesmod.lag.api.LagRequest;
import keystrokesmod.lag.queue.BiTrackLagNodeQueue;
import keystrokesmod.utility.PacketUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.util.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class UnifiedLagHandler extends AbstractFastTrackProvider {
   @NotNull
   private final BiTrackLagNodeQueue queue = new BiTrackLagNodeQueue(this);
   @NotNull
   private final Set<Packet<?>> packetFastTrack = Collections.newSetFromMap(Collections.synchronizedMap(new IdentityHashMap<>()));
   @Nullable
   private volatile Vec3 serverPosition;

   public void requestLag(@NotNull LagRequest request) {
      this.queue.requestLag(request);
   }

   public void sendThroughLag(@NotNull Packet<?> packet) {
      if (Minecraft.getMinecraft().getNetHandler() != null && GamePackets.isPlay(packet, EnumPacketDirection.SERVERBOUND)) {
         if (!this.queue.tick(packet, EnumLagDirection.OUTBOUND, true)) {
            PacketUtils.sendPacketNoEvent(packet);
         }
      }
   }

   public boolean isBuffering() {
      return this.queue.isBuffering();
   }

   public void releaseExpiredPackets(@NotNull EnumLagDirection direction, long maxAgeMs) {
      this.queue.releaseExpiredPackets(direction, maxAgeMs);
   }

   public void releaseNextPacket(@NotNull EnumLagDirection direction) {
      this.queue.releaseNextPacket(direction);
   }

   @Nullable
   public Vec3 getLastReleasedServerPosition() {
      return this.serverPosition;
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onSendPacket(@NotNull SendPacketEvent event) {
      if (Minecraft.getMinecraft().getNetHandler() == null) {
         this.queue.clear();
         this.clearServerPositions();
      } else {
         Packet<?> packet = event.getPacket();
         boolean fastTracked = this.consumeFastTrack(packet);
         if (!event.isCanceled()) {
            if (fastTracked) {
               this.updateServerPosition(packet);
            } else if (this.queue.tick(packet, EnumLagDirection.OUTBOUND)) {
               event.setCanceled(true);
            } else {
               this.updateServerPosition(packet);
            }
         }
      }
   }

   @SubscribeEvent
   public void onReceivePacket(@NotNull ReceivePacketEvent event) {
      if (Minecraft.getMinecraft().getNetHandler() == null) {
         this.queue.clear();
         this.clearServerPositions();
      } else {
         Packet<?> packet = event.getPacket();
         boolean fastTracked = this.consumeFastTrack(packet);
         if (!event.isCanceled()) {
            if (!fastTracked) {
               if (this.queue.tick(packet, EnumLagDirection.INBOUND)) {
                  event.setCanceled(true);
               }
            }
         }
      }
   }

   @SubscribeEvent
   public void onGameTick(@NotNull GameTickEvent event) {
      if (Minecraft.getMinecraft().getNetHandler() == null) {
         this.queue.clear();
         this.clearServerPositions();
      } else {
         this.queue.tick(null, null);
      }
   }

   @SubscribeEvent
   public void onWorldUnload(Unload event) {
      this.queue.clear();
      this.packetFastTrack.clear();
      this.clearServerPositions();
   }

   @Override
   public void forPacket(@NotNull Packet<?> packet) {
      this.packetFastTrack.add(packet);
   }

   private boolean consumeFastTrack(@NotNull Packet<?> packet) {
      return this.packetFastTrack.remove(packet);
   }

   private void updateServerPosition(@NotNull Packet<?> packet) {
      if (packet instanceof C03PacketPlayer movementPacket) {
         if (movementPacket.isMoving()) {
            this.serverPosition = new Vec3(movementPacket.getPositionX(), movementPacket.getPositionY(), movementPacket.getPositionZ());
         }
      }
   }

   private void clearServerPositions() {
      this.serverPosition = null;
   }
}
