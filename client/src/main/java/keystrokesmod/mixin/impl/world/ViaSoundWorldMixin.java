package keystrokesmod.mixin.impl.world;

import io.github.raveninjection.client.protocol.InClientVia;
import io.github.raveninjection.client.protocol.backend.viamcp.fixes.FixedSoundEngine;
import net.minecraft.util.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(World.class)
public abstract class ViaSoundWorldMixin {
   @Inject(method = "destroyBlock", at = @At("HEAD"), cancellable = true)
   private void viaDestroyBlock(BlockPos pos, boolean dropBlock, CallbackInfoReturnable<Boolean> callback) {
      if (InClientVia.ready()) {
         callback.setReturnValue(FixedSoundEngine.destroyBlock((World)(Object)this, pos, dropBlock));
         callback.cancel();
      }
   }
}
