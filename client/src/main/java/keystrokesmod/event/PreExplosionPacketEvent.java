package keystrokesmod.event;

import io.github.raveninjection.client.event.Cancelable;
import io.github.raveninjection.client.event.Event;
import net.minecraft.network.play.server.S27PacketExplosion;

@Cancelable
public class PreExplosionPacketEvent extends Event {
   public S27PacketExplosion packet;

   public PreExplosionPacketEvent(S27PacketExplosion packet) {
      this.packet = packet;
   }
}
