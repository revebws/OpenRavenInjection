package io.github.raveninjection.client.mixin;

import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.game.NetworkEvent.ClientDisconnectionFromServerEvent;
import io.github.raveninjection.client.runtime.Lifecycle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.NetworkManager;
import net.minecraft.util.IChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetworkManager.class)
public abstract class NativeDisconnectMixin {
   @Inject(method = "closeChannel", at = @At("HEAD"))
   private void raveninjection$disconnect(IChatComponent reason, CallbackInfo ci) {
      if (Lifecycle.initialized() && NativeEvents.EVENT_BUS.listening(ClientDisconnectionFromServerEvent.class)) {
         NetworkManager manager = (NetworkManager)(Object)this;
         if (manager.getNetHandler() instanceof NetHandlerPlayClient) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.isCallingFromMinecraftThread()) {
               NativeEvents.EVENT_BUS.post(new ClientDisconnectionFromServerEvent(manager));
            } else {
               mc.addScheduledTask(() -> NativeEvents.EVENT_BUS.post(new ClientDisconnectionFromServerEvent(manager)));
            }
         }
      }
   }
}
