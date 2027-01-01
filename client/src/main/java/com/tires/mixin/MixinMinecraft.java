package com.tires.mixin;

import com.tires.EngineManager;
import com.tires.logging.TiresLog;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MixinMinecraft {
   @Inject(method = "updateDisplay", at = @At("HEAD"))
   private void onUpdateDisplayHead(CallbackInfo ci) {
      Minecraft minecraft = (Minecraft)(Object)this;
      TiresLog.flush(minecraft);
      EngineManager manager = EngineManager.getInstance();
      manager.syncSize(minecraft.displayWidth, minecraft.displayHeight);
      manager.tryAttachSurface();
      if (manager.isInitialized() && manager.getEngine() != null) {
         manager.beginFrame();
      }
   }

   @Inject(method = "shutdown", at = @At("RETURN"))
   private void onShutdownReturn(CallbackInfo ci) {
      EngineManager.getInstance().shutdown();
   }

   @Inject(method = "updateDisplay", at = @At("RETURN"))
   private void onUpdateDisplayReturn(CallbackInfo ci) {
      EngineManager manager = EngineManager.getInstance();
      if (manager.isInitialized() && manager.getEngine() != null) {
         manager.endFrame();
         manager.present();
      }
   }
}
