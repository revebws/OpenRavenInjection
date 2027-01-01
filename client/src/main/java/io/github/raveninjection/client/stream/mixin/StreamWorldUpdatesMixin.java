package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.stream.CleanWorldView;
import io.github.raveninjection.client.stream.StreamRenderer;
import io.github.raveninjection.hook.StreamBridge;
import net.minecraft.client.renderer.RenderGlobal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderGlobal.class)
public abstract class StreamWorldUpdatesMixin {
   @WrapMethod(method = {"generateStars", "generateSky", "generateSky2"})
   private void ravenstream$immutableSky(Operation<Void> original) {
      if (!StreamBridge.clean() || !CleanWorldView.skipSky((RenderGlobal)(Object)this)) {
         original.call(new Object[0]);
      }
   }

   @Inject(method = "loadRenderers", at = @At("RETURN"))
   private void ravenstream$reloaded(CallbackInfo callback) {
      StreamRenderer.cleanWorldRendererReloaded((RenderGlobal)(Object)this);
   }

   @Inject(method = "markBlocksForUpdate", at = @At("RETURN"))
   private void ravenstream$blocks(int x, int y, int z, int endX, int endY, int endZ, CallbackInfo callback) {
      StreamRenderer.cleanWorldBlockChanged((RenderGlobal)(Object)this, x, y, z, endX, endY, endZ);
   }
}
