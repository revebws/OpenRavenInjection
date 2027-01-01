package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.raveninjection.client.stream.StreamRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "dev.aetheris.mc189.replay.ReplaySession", remap = false)
public abstract class StreamAetherisPlaybackMixin {
   @ModifyExpressionValue(
      method = "prepareFrame()F",
      at = @At(value = "INVOKE", target = "Ldev/aetheris/replay/ReplayIndex;flags(I)I", remap = false),
      remap = false
   )
   private int ravenstream$recordedFlags(int flags) {
      StreamRenderer.replayFrame(flags);
      return flags;
   }
}
