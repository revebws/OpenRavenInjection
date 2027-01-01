package keystrokesmod.script.packet.clientbound;

import io.github.raveninjection.client.platform.NativeSymbols;
import net.minecraft.network.Packet;

public class SPacket {
   public String name;
   public Packet packet;

   public SPacket(Packet packet) {
      this.packet = packet;
      this.name = NativeSymbols.simpleName(packet.getClass());
   }
}
