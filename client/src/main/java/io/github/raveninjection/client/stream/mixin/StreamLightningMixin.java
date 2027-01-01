package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.stream.StreamRenderer;
import net.minecraft.entity.effect.EntityLightningBolt;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(EntityLightningBolt.class)
public abstract class StreamLightningMixin {
   @WrapMethod(method = "onUpdate")
   private void ravenstream$lightning(Operation<Void> original) {
      EntityLightningBolt bolt = (EntityLightningBolt)(Object)this;
      if (!StreamRenderer.weatherClientWorld(bolt.worldObj)) {
         original.call(new Object[0]);
      } else {
         EntityLightningBolt previous = StreamRenderer.weatherLightningTick(bolt);

         try {
            original.call(new Object[0]);
         } finally {
            StreamRenderer.weatherLightningTick(previous);
         }
      }
   }
}
