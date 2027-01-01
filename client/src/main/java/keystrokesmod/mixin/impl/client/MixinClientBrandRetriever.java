package keystrokesmod.mixin.impl.client;

import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.other.ClientSpoofer;
import net.minecraft.client.ClientBrandRetriever;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ClientBrandRetriever.class, priority = 900)
public class MixinClientBrandRetriever {
   @Inject(method = "getClientModName", at = @At("HEAD"), cancellable = true)
   private static void raveninjection$spoofBrand(CallbackInfoReturnable<String> ci) {
      ClientSpoofer spoofer = ModuleManager.clientSpoofer;
      if (spoofer != null && spoofer.isEnabled()) {
         String brand = spoofer.getBrand();
         if (brand != null && !brand.isEmpty()) {
            ci.setReturnValue(brand);
         }
      }
   }
}
