package keystrokesmod.mixin.impl.network;

import com.google.common.util.concurrent.ListenableFuture;
import java.io.File;
import net.minecraft.client.resources.ResourcePackRepository;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ResourcePackRepository.class)
public abstract class ServerResourcePackDirMixin {
   @Shadow
   @Final
   private File dirServerResourcepacks;

   @Inject(method = "<init>", at = @At("RETURN"))
   private void ensureOnInit(CallbackInfo ci) {
      this.ensureDir();
   }

   @Inject(method = "downloadResourcePack", at = @At("HEAD"))
   private void ensureOnDownload(String url, String hash, CallbackInfoReturnable<ListenableFuture<Object>> ci) {
      this.ensureDir();
   }

   private void ensureDir() {
      if (this.dirServerResourcepacks != null && !this.dirServerResourcepacks.isDirectory()) {
         if (this.dirServerResourcepacks.exists()) {
            this.dirServerResourcepacks.delete();
         }

         this.dirServerResourcepacks.mkdirs();
      }
   }
}
