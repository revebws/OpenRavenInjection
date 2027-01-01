package keystrokesmod.mixin.impl.network;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.protocol.InClientVia;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.ServerResourceMode;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.play.server.S48PacketResourcePackSend;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(NetHandlerPlayClient.class)
public abstract class ViaResourcePackMixin {
   @WrapMethod(method = "handleResourcePack")
   private void viaAutoAccept(S48PacketResourcePackSend packet, Operation<Void> original) {
      if (!InClientVia.ready()) {
         original.call(new Object[]{packet});
      } else {
         ServerData server = Minecraft.getMinecraft().getCurrentServerData();
         if (server == null) {
            original.call(new Object[]{packet});
         } else {
            ServerResourceMode previous = server.getResourceMode();
            if (previous == ServerResourceMode.ENABLED) {
               original.call(new Object[]{packet});
            } else {
               server.setResourceMode(ServerResourceMode.ENABLED);

               try {
                  original.call(new Object[]{packet});
               } finally {
                  server.setResourceMode(previous);
               }
            }
         }
      }
   }
}
