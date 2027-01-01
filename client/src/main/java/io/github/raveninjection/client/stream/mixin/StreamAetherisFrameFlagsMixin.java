package io.github.raveninjection.client.stream.mixin;

import io.github.raveninjection.client.runtime.StreamSpoofRuntime;
import io.github.raveninjection.client.stream.ReplayFramePolicy;
import io.github.raveninjection.hook.StreamBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = "dev.aetheris.replay.RecStream", remap = false)
public abstract class StreamAetherisFrameFlagsMixin {
   @ModifyVariable(method = "frame(JFFFFIIIZIII)V", at = @At("HEAD"), argsOnly = true, ordinal = 0, remap = false)
   private int ravenstream$recordFlags(int flags) {
      return ReplayFramePolicy.record(flags, StreamBridge.clean() || StreamSpoofRuntime.requested());
   }
}
