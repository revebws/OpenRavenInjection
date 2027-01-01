package keystrokesmod.module.impl.combat.velocity;

import io.github.raveninjection.client.event.NativeEvents;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.utility.IMinecraftInstance;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.Packet;

public final class VelocityPackets implements IMinecraftInstance {
   private VelocityPackets() {
   }

   public static boolean schedule(Packet<?> packet) {
      if (ModuleManager.velocity != null
         && (ModuleManager.velocity.usesHypixelMode() || ModuleManager.velocity.usesHardResetMode())
         && mc.getNetHandler() != null) {
         NetHandlerPlayClient handler = mc.getNetHandler();
         mc.addScheduledTask(() -> {
            if (mc.getNetHandler() == handler && handler.getNetworkManager().isChannelOpen()) {
               ReceivePacketEvent event = new ReceivePacketEvent(packet);
               if (!NativeEvents.EVENT_BUS.post(event)) {
                  Runnable apply = () -> apply(packet, handler);
                  if (!ModuleManager.velocity.deferIncomingPacket(packet, apply)) {
                     apply.run();
                  }
               }
            }
         });
         return true;
      } else {
         return false;
      }
   }

   private static void apply(Packet<?> packet, NetHandlerPlayClient handler) {
      if (mc.getNetHandler() == handler && handler.getNetworkManager().isChannelOpen()) {
         ((Packet<NetHandlerPlayClient>)packet).processPacket(handler);
      }
   }
}
