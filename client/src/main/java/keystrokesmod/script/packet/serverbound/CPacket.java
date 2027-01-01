package keystrokesmod.script.packet.serverbound;

import io.github.raveninjection.client.platform.NativeSymbols;
import net.minecraft.network.Packet;

public class CPacket {
   public String name;
   public Packet packet;

   public CPacket(Packet packet) {
      if (packet != null) {
         this.packet = packet;
         this.name = NativeSymbols.simpleName(packet.getClass());
      }
   }

   public Packet convert() {
      return this.packet;
   }
}
