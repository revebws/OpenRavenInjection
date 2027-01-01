package keystrokesmod.utility.astralis;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.netty.buffer.Unpooled;
import java.nio.charset.StandardCharsets;
import keystrokesmod.event.GameTickEvent;
import keystrokesmod.utility.IMinecraftInstance;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.C17PacketCustomPayload;
import net.minecraft.network.play.server.S3FPacketCustomPayload;

public final class HypixelServerContext implements IMinecraftInstance {
   public static final HypixelServerContext INSTANCE = new HypixelServerContext();
   private volatile NetworkManager connection;
   private volatile HypixelServerContext.Location location;
   private boolean advertised;

   public HypixelServerContext.Location location() {
      return mc.getNetHandler() != null && mc.getNetHandler().getNetworkManager() == this.connection ? this.location : null;
   }

   @SubscribeEvent
   public void tick(GameTickEvent event) {
      if (mc.thePlayer != null && mc.getNetHandler() != null) {
         NetworkManager current = mc.getNetHandler().getNetworkManager();
         this.selectConnection(current);
         this.advertise();
      } else {
         this.connection = null;
         this.location = null;
         this.advertised = false;
      }
   }

   private void selectConnection(NetworkManager current) {
      if (this.connection != current) {
         this.connection = current;
         this.location = null;
         this.advertised = false;
      }
   }

   private void advertise() {
      if (!this.advertised) {
         this.advertised = true;
         byte[] channels = "hypixel:hello\u0000hypixel:register\u0000hyevent:location".getBytes(StandardCharsets.UTF_8);
         mc.getNetHandler().addToSendQueue(new C17PacketCustomPayload("REGISTER", new PacketBuffer(Unpooled.wrappedBuffer(channels))));
      }
   }

   public void payload(S3FPacketCustomPayload packet) {
      if (mc.getNetHandler() != null) {
         String channel = packet.getChannelName();
         if (channel.equals("hypixel:hello") || channel.equals("hyevent:location")) {
            NetworkManager current = mc.getNetHandler().getNetworkManager();
            this.selectConnection(current);

            try {
               PacketBuffer payload = new PacketBuffer(packet.getBufferData().duplicate());
               if (!payload.readBoolean()) {
                  return;
               }

               if (channel.equals("hypixel:hello")) {
                  this.advertise();
                  PacketBuffer subscription = new PacketBuffer(Unpooled.buffer());
                  subscription.writeVarIntToBuffer(1);
                  subscription.writeVarIntToBuffer(1);
                  subscription.writeString("hyevent:location");
                  subscription.writeVarIntToBuffer(1);
                  mc.getNetHandler().addToSendQueue(new C17PacketCustomPayload("hypixel:register", subscription));
               } else if (payload.readVarIntFromBuffer() == 1) {
                  this.location = new HypixelServerContext.Location(
                     payload.readStringFromBuffer(32767), optional(payload), optional(payload), optional(payload), optional(payload)
                  );
               }
            } catch (RuntimeException exception) {
            }
         }
      }
   }

   private static String optional(PacketBuffer payload) {
      return payload.readBoolean() ? payload.readStringFromBuffer(32767) : null;
   }

   public record Location(String serverName, String serverType, String lobbyName, String mode, String map) {
      public boolean isLobby() {
         return this.lobbyName != null && !this.lobbyName.isBlank() || "lobby".equalsIgnoreCase(this.mode);
      }
   }
}
