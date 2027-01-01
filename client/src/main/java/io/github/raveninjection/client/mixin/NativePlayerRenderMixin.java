package io.github.raveninjection.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.game.RenderPlayerEvent.Post;
import io.github.raveninjection.client.event.game.RenderPlayerEvent.Pre;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.RenderPlayer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(RenderPlayer.class)
public abstract class NativePlayerRenderMixin {
   @WrapMethod(method = "doRender(Lnet/minecraft/client/entity/AbstractClientPlayer;DDDFF)V")
   private void raveninjection$render(AbstractClientPlayer entity, double x, double y, double z, float yaw, float partial, Operation<Void> original) {
      RenderPlayer renderer = (RenderPlayer)(Object)this;
      if (!NativeEvents.EVENT_BUS.listening(Pre.class) || !NativeEvents.EVENT_BUS.post(new Pre(entity, renderer, partial, x, y, z))) {
         original.call(new Object[]{entity, x, y, z, yaw, partial});
         if (NativeEvents.EVENT_BUS.listening(Post.class)) {
            NativeEvents.EVENT_BUS.post(new Post(entity, renderer, partial, x, y, z));
         }
      }
   }
}
