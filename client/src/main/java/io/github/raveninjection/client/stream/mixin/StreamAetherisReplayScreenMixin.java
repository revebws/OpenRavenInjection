package io.github.raveninjection.client.stream.mixin;

import io.github.raveninjection.client.stream.StreamRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "dev.aetheris.mc189.replay.Replay", remap = false)
public abstract class StreamAetherisReplayScreenMixin {
   @Inject(method = "interceptScreen", at = @At("HEAD"), cancellable = true, remap = false)
   private static void ravenstream$replayGui(Minecraft mc, GuiScreen screen, CallbackInfoReturnable<Boolean> result) {
      if (StreamRenderer.privateReplayScreen(screen)) {
         result.setReturnValue(false);
      } else {
         if (screen == null) {
            GuiScreen previous = StreamRenderer.replayReturnScreen();
            if (previous != null) {
               mc.displayGuiScreen(previous);
               result.setReturnValue(true);
            }
         }
      }
   }
}
