package io.github.raveninjection.client.stream.mixin;

import io.github.raveninjection.client.stream.StreamRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class StreamFrameMixin {
   @Inject(method = "displayGuiScreen", at = @At("HEAD"))
   private void ravenstream$screen(GuiScreen next, CallbackInfo callback) {
      StreamRenderer.screenChanging(next);
   }

   @Inject(method = "updateDisplay", at = @At("HEAD"))
   private void ravenstream$beforeSwap(CallbackInfo callback) {
      StreamRenderer.beforeSwap();
   }
}
