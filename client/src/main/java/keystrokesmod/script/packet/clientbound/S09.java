package keystrokesmod.script.packet.clientbound;

import net.minecraft.network.play.server.S09PacketHeldItemChange;

public class S09 extends SPacket {
   public int slot;

   public S09(S09PacketHeldItemChange s09PacketHeldItemChange) {
      super(s09PacketHeldItemChange);
      this.slot = s09PacketHeldItemChange.getHeldItemHotbarIndex();
   }
}
