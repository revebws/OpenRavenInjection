package keystrokesmod.event;

import io.github.raveninjection.client.event.Event;
import net.minecraft.network.Packet;

public class NoEventPacketEvent extends Event {
   private Packet<?> packet;

   public NoEventPacketEvent(Packet<?> packet) {
      this.packet = packet;
   }

   public Packet<?> getPacket() {
      return this.packet;
   }
}
