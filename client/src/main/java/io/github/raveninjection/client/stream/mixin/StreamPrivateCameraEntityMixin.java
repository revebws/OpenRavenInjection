package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.stream.StreamRenderer;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(EntityOtherPlayerMP.class)
public abstract class StreamPrivateCameraEntityMixin {
   @WrapMethod(method = "onUpdate")
   private void ravenstream$privateCameraEntity(Operation<Void> original) {
      boolean tracked = StreamRenderer.beginPrivateCameraEntity((EntityOtherPlayerMP)(Object)this);

      try {
         original.call(new Object[0]);
      } finally {
         if (tracked) {
            StreamRenderer.endPrivateCameraEntity();
         }
      }
   }
}
