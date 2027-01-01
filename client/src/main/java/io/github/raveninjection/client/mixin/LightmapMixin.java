package io.github.raveninjection.client.mixin;

import io.github.raveninjection.client.platform.LightmapState;
import net.minecraft.client.renderer.OpenGlHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(OpenGlHelper.class)
public abstract class LightmapMixin {
   @Inject(method = "setLightmapTextureCoords", at = @At("HEAD"))
   private static void raveninjection$lightmap(int unit, float x, float y, CallbackInfo ci) {
      if (unit == OpenGlHelper.lightmapTexUnit) {
         LightmapState.x = x;
         LightmapState.y = y;
      }
   }
}
