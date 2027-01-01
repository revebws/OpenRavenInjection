package io.github.raveninjection.client.stream.mixin;

import io.github.raveninjection.client.stream.StreamRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "dev.aetheris.mc189.arc.ArcFrame", remap = false)
public abstract class StreamArcFrameMixin {
   @Inject(method = "endFrame()V", at = @At("HEAD"), remap = false)
   private static void ravenstream$arcBefore(CallbackInfo callback) {
      StreamRenderer.beforeArcSwap();
   }

   @Inject(method = "endFrame()V", at = @At("RETURN"), remap = false)
   private static void ravenstream$arcAfter(CallbackInfo callback) {
      StreamRenderer.afterArcSwap();
   }

   @Inject(method = "frameSink(Ldev/aetheris/mc189/arc/ArcFrame$FrameSink;)V", at = @At("HEAD"), remap = false)
   private static void ravenstream$arcExport(@Coerce Object sink, CallbackInfo callback) {
      StreamRenderer.checkArcExport(sink);
   }
}
