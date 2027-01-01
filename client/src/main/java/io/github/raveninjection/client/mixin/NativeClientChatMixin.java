package io.github.raveninjection.client.mixin;

import io.github.raveninjection.client.command.ClientCommands;
import net.minecraft.client.entity.EntityPlayerSP;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityPlayerSP.class)
public abstract class NativeClientChatMixin {
   @Inject(method = "sendChatMessage", at = @At("HEAD"), cancellable = true)
   private void raveninjection$command(String message, CallbackInfo ci) {
      if (ClientCommands.instance.executeLocal((EntityPlayerSP)(Object)this, message)) {
         ci.cancel();
      }
   }
}
