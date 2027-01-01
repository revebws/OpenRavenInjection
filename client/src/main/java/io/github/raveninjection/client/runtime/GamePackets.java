package io.github.raveninjection.client.runtime;

import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.EnumConnectionState;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;

public final class GamePackets {
   private static volatile long generation;

   private GamePackets() {
   }

   public static boolean isMainConnection(NetworkManager connection) {
      Minecraft mc = Minecraft.getMinecraft();
      NetHandlerPlayClient handler = mc.getNetHandler();
      return mc.theWorld != null && handler != null && handler.getNetworkManager() == connection;
   }

   public static boolean isPlay(Packet<?> packet, EnumPacketDirection direction) {
      return packet != null && EnumConnectionState.PLAY.getPacketId(direction, packet) != null;
   }

   public static long generation() {
      return generation;
   }

   public static void invalidate() {
      generation++;
   }
}
