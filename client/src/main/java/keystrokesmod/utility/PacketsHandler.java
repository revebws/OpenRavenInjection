package keystrokesmod.utility;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import java.util.concurrent.atomic.AtomicInteger;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.SendPacketEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.server.S09PacketHeldItemChange;
import net.minecraft.network.play.server.S0CPacketSpawnPlayer;

public class PacketsHandler implements IMinecraftInstance {
   public AtomicInteger playerSlot = new AtomicInteger(-1);
   public AtomicInteger serverSlot = new AtomicInteger(-1);
   private final boolean handleSlots = true;

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void onSendPacket(SendPacketEvent e) {
      if (!e.isCanceled()) {
         if (e.getPacket() instanceof C09PacketHeldItemChange slotPacket) {
            int slotId = slotPacket.getSlotId();
            this.playerSlot.set(slotId);
            this.serverSlot.set(slotId);
         }
      }
   }

   @SubscribeEvent
   public void onReceivePacket(ReceivePacketEvent e) {
      if (e.getPacket() instanceof S09PacketHeldItemChange) {
         S09PacketHeldItemChange packet = (S09PacketHeldItemChange)e.getPacket();
         int index = packet.getHeldItemHotbarIndex();
         if (index >= 0 && index < InventoryPlayer.getHotbarSize()) {
            this.serverSlot.set(index);
         }
      } else if (e.getPacket() instanceof S0CPacketSpawnPlayer && Minecraft.getMinecraft().thePlayer != null) {
         S0CPacketSpawnPlayer packet = (S0CPacketSpawnPlayer)e.getPacket();
         if (packet.getEntityID() != Minecraft.getMinecraft().thePlayer.getEntityId()) {
            return;
         }

         this.playerSlot.set(-1);
      }
   }
}
