package keystrokesmod.utility;

import io.github.raveninjection.client.runtime.GamePackets;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import keystrokesmod.Raven;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.ThreadQuickExitException;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C07PacketPlayerDigging.Action;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;

public class PacketUtils implements IMinecraftInstance {
   private static final Set<Packet<?>> skipSendEvent = Collections.newSetFromMap(Collections.synchronizedMap(new IdentityHashMap<>()));
   private static final Set<Packet<?>> skipReceiveEvent = Collections.newSetFromMap(Collections.synchronizedMap(new IdentityHashMap<>()));
   private static final ThreadLocal<Packet<?>> reprocessing = new ThreadLocal<>();

   public static Packet<?> beginReprocessing(Packet<?> packet) {
      Packet<?> previous = reprocessing.get();
      reprocessing.set(packet);
      return previous;
   }

   public static void endReprocessing(Packet<?> previous) {
      if (previous == null) {
         reprocessing.remove();
      } else {
         reprocessing.set(previous);
      }
   }

   public static boolean isReprocessing(Packet<?> packet) {
      return packet != null && reprocessing.get() == packet;
   }

   public static boolean consumeSendEventSkip(Packet<?> packet) {
      return skipSendEvent.remove(packet);
   }

   public static boolean consumeReceiveEventSkip(Packet<?> packet) {
      return skipReceiveEvent.remove(packet);
   }

   public static void sendPacketNoEvent(Packet packet) {
      NetHandlerPlayClient handler = Raven.mc.getNetHandler();
      if (handler != null && packet != null) {
         NetworkManager networkManager = handler.getNetworkManager();
         if (networkManager == null || networkManager.isChannelOpen()) {
            if (GamePackets.isPlay(packet, EnumPacketDirection.SERVERBOUND)) {
               skipSendEvent.add(packet);
               handler.addToSendQueue(packet);
            }
         }
      }
   }

   public static void clearEventSkips() {
      skipSendEvent.clear();
      skipReceiveEvent.clear();
   }

   public static void receivePacketNoEvent(Packet packet) {
      NetHandlerPlayClient netHandler = Raven.mc.getNetHandler();
      if (packet != null && netHandler != null) {
         try {
            packet.processPacket(netHandler);
         } catch (ThreadQuickExitException exception) {
         } catch (Exception e) {
            e.printStackTrace();
         }
      }
   }

   public static void sendReleasePacket() {
      mc.thePlayer.sendQueue.addToSendQueue(new C07PacketPlayerDigging(Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
   }
}
