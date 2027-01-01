package io.github.raveninjection.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.protocol.ViaProxyConnect;
import net.minecraft.client.multiplayer.GuiConnecting;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(GuiConnecting.class)
public class ProtocolConnectMixin {
   @WrapMethod(method = "connect")
   private void raveninjection$connect(String ip, int port, Operation<Void> original) {
      if (ViaProxyConnect.routes(ip, port)) {
         ViaProxyConnect.connect((GuiConnecting)(Object)this, ip, port, original);
      } else {
         original.call(new Object[]{ip, port});
      }
   }
}
