package keystrokesmod.event;

import io.github.raveninjection.client.event.Cancelable;
import io.github.raveninjection.client.event.Event;
import net.minecraft.network.play.server.S12PacketEntityVelocity;

@Cancelable
public class PreEntityVelocityEvent extends Event {
   public S12PacketEntityVelocity packet;

   public PreEntityVelocityEvent(S12PacketEntityVelocity packet) {
      this.packet = packet;
   }
}
