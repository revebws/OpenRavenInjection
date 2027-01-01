package io.github.raveninjection.client.mixin;

import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.game.LivingSetAttackTargetEvent;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityLiving.class)
public abstract class NativeMobMixin {
   @Inject(method = "setAttackTarget", at = @At("RETURN"))
   private void raveninjection$target(EntityLivingBase target, CallbackInfo ci) {
      if (NativeEvents.EVENT_BUS.listening(LivingSetAttackTargetEvent.class)) {
         NativeEvents.EVENT_BUS.post(new LivingSetAttackTargetEvent((EntityLivingBase)(Object)this, target));
      }
   }
}
