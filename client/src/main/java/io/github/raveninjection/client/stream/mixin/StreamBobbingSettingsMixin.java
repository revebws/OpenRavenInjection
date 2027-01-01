package io.github.raveninjection.client.stream.mixin;

import io.github.raveninjection.client.stream.StreamRenderer;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.GameSettings.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameSettings.class)
public abstract class StreamBobbingSettingsMixin {
   @Inject(method = "setOptionFloatValue", at = @At("RETURN"))
   private void ravenstream$fov(Options option, float value, CallbackInfo callback) {
      if (option == Options.FOV) {
         StreamRenderer.manualFov(((GameSettings)(Object)this).fovSetting);
      }
   }

   @Inject(method = "setOptionValue", at = @At("RETURN"))
   private void ravenstream$option(Options option, int value, CallbackInfo callback) {
      if (option == Options.VIEW_BOBBING) {
         StreamRenderer.bobbingOption((GameSettings)(Object)this);
      }
   }
}
