package io.github.raveninjection.client.stream.mixin;

import io.github.raveninjection.client.stream.StreamRenderer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.PotionEffect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityLivingBase.class)
public abstract class StreamPotionMixin {
   @Inject(method = "addPotionEffect", at = @At("RETURN"))
   private void ravenstream$added(PotionEffect effect, CallbackInfo callback) {
      StreamRenderer.potionAdded((EntityLivingBase)(Object)this, effect);
   }
}
