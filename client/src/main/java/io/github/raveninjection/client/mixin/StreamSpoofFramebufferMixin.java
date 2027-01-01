package io.github.raveninjection.client.mixin;

import io.github.raveninjection.client.render.StreamSpoof;
import net.minecraft.client.shader.Framebuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Framebuffer.class)
public abstract class StreamSpoofFramebufferMixin {
   @Inject(method = "createFramebuffer", at = @At("RETURN"), require = 0)
   private void raveninjection$created(int width, int height, CallbackInfo ci) {
      StreamSpoof.framebufferCreated();
   }
}
