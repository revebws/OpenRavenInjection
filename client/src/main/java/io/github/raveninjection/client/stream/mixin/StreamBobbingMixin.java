package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import io.github.raveninjection.client.stream.StreamRenderer;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityPlayer.class)
public abstract class StreamBobbingMixin {
   @Inject(method = "onLivingUpdate", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/player/EntityPlayer;cameraYaw:F", opcode = 181))
   private void ravenstream$target(CallbackInfo callback, @Local(ordinal = 0) float amount) {
      StreamRenderer.bobbingTarget((EntityPlayer)(Object)this, amount);
   }

   @Inject(method = "updateRidden", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/player/EntityPlayer;cameraYaw:F", opcode = 181))
   private void ravenstream$ridden(CallbackInfo callback) {
      StreamRenderer.bobbingRidden((EntityPlayer)(Object)this);
   }
}
