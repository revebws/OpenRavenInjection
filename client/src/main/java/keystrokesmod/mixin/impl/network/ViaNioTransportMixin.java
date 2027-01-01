package keystrokesmod.mixin.impl.network;

import io.netty.channel.epoll.Epoll;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Epoll.class)
public abstract class ViaNioTransportMixin {
   @Inject(method = "isAvailable", at = @At("HEAD"), cancellable = true, require = 0)
   private static void viaUnavailable(CallbackInfoReturnable<Boolean> ci) {
      ci.setReturnValue(false);
   }
}
