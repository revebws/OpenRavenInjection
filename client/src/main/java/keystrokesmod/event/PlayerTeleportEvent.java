package keystrokesmod.event;

import io.github.raveninjection.client.event.Cancelable;
import io.github.raveninjection.client.event.Event;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;

@Cancelable
public class PlayerTeleportEvent extends Event {
   public S08PacketPlayerPosLook packet;

   public PlayerTeleportEvent(S08PacketPlayerPosLook packetIn) {
      this.packet = packetIn;
   }
}
