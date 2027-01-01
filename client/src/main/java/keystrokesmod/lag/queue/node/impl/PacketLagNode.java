package keystrokesmod.lag.queue.node.impl;

import io.github.raveninjection.client.runtime.GamePackets;
import keystrokesmod.lag.api.EnumLagDirection;
import keystrokesmod.lag.handler.AbstractFastTrackProvider;
import keystrokesmod.lag.queue.node.api.AbstractLagNode;
import keystrokesmod.utility.PacketUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.Packet;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;

public final class PacketLagNode extends AbstractLagNode {
   @NotNull
   private final Packet<?> packet;
   @NotNull
   private final EnumLagDirection direction;
   private final boolean sendWithoutEvent;
   private final long queuedAtMs;
   private final NetHandlerPlayClient handler;
   private final EntityPlayerSP player;
   private final World world;
   private final long generation;

   public PacketLagNode(@NotNull Packet<?> packet, @NotNull EnumLagDirection direction) {
      this(packet, direction, false);
   }

   public PacketLagNode(@NotNull Packet<?> packet, @NotNull EnumLagDirection direction, boolean sendWithoutEvent) {
      this.packet = packet;
      this.direction = direction;
      this.sendWithoutEvent = sendWithoutEvent;
      this.queuedAtMs = System.currentTimeMillis();
      Minecraft mc = Minecraft.getMinecraft();
      this.handler = mc.getNetHandler();
      this.player = mc.thePlayer;
      this.world = mc.theWorld;
      this.generation = GamePackets.generation();
   }

   public long getQueuedAtMs() {
      return this.queuedAtMs;
   }

   public void goThrough(@NotNull AbstractFastTrackProvider fastTrack) {
      Minecraft mc = Minecraft.getMinecraft();
      if (this.handler != null
         && mc.getNetHandler() == this.handler
         && mc.thePlayer == this.player
         && mc.theWorld == this.world
         && this.generation == GamePackets.generation()) {
         if (this.direction == EnumLagDirection.OUTBOUND) {
            if (this.sendWithoutEvent) {
               PacketUtils.sendPacketNoEvent(this.packet);
               return;
            }

            fastTrack.forPacket(this.packet);
         }

         this.direction.passThroughChannel(this.packet);
      }
   }
}
