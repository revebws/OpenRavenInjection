package io.github.raveninjection.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.raveninjection.client.render.StreamSpoof;
import java.io.File;
import net.minecraft.client.Minecraft;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.util.IChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class StreamSpoofMixin {
   @WrapOperation(method = "runGameLoop", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/shader/Framebuffer;framebufferRender(II)V"), require = 0)
   private void raveninjection$present(Framebuffer framebuffer, int width, int height, Operation<Void> original) {
      int clean = StreamSpoof.present(framebuffer);
      if (clean == 0) {
         original.call(new Object[]{framebuffer, width, height});
      } else {
         int full = framebuffer.framebufferTexture;
         framebuffer.framebufferTexture = clean;

         try {
            original.call(new Object[]{framebuffer, width, height});
         } finally {
            framebuffer.framebufferTexture = full;
         }
      }
   }

   @Inject(method = "updateDisplay", at = @At("HEAD"), require = 0)
   private void raveninjection$display(CallbackInfo ci) {
      StreamSpoof.display();
   }

   @WrapOperation(
      method = "dispatchKeypresses",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/util/ScreenShotHelper;saveScreenshot(Ljava/io/File;IILnet/minecraft/client/shader/Framebuffer;)Lnet/minecraft/util/IChatComponent;"
      ),
      require = 0
   )
   private IChatComponent raveninjection$screenshot(File directory, int width, int height, Framebuffer framebuffer, Operation<IChatComponent> original) {
      int clean = StreamSpoof.screenshotTexture();
      if (clean != 0 && framebuffer != null) {
         int full = framebuffer.framebufferTexture;
         framebuffer.framebufferTexture = clean;

         try {
            return (IChatComponent)original.call(new Object[]{directory, width, height, framebuffer});
         } finally {
            framebuffer.framebufferTexture = full;
         }
      } else {
         return (IChatComponent)original.call(new Object[]{directory, width, height, framebuffer});
      }
   }
}
