package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.stream.StreamRenderer;
import io.github.raveninjection.hook.StreamBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Minecraft.class)
public abstract class StreamCameraMixin {
   @WrapMethod(method = "getRenderViewEntity")
   private Entity ravenstream$camera(Operation<Entity> original) {
      Entity projected = StreamBridge.clean() ? StreamRenderer.projectedCamera() : null;
      return projected == null ? (Entity)original.call(new Object[0]) : projected;
   }
}
