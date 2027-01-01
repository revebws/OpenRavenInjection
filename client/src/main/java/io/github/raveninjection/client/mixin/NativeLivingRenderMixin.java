package io.github.raveninjection.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.game.RenderLivingEvent.Post;
import io.github.raveninjection.client.event.game.RenderLivingEvent.Pre;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(RendererLivingEntity.class)
public abstract class NativeLivingRenderMixin {
   @WrapMethod(method = "doRender(Lnet/minecraft/entity/EntityLivingBase;DDDFF)V")
   private void raveninjection$render(EntityLivingBase entity, double x, double y, double z, float yaw, float partial, Operation<Void> original) {
      RendererLivingEntity<?> renderer = (RendererLivingEntity<?>)(Object)this;
      if (!NativeEvents.EVENT_BUS.listening(Pre.class) || !NativeEvents.EVENT_BUS.post(new Pre(entity, renderer, x, y, z))) {
         original.call(new Object[]{entity, x, y, z, yaw, partial});
         if (NativeEvents.EVENT_BUS.listening(Post.class)) {
            NativeEvents.EVENT_BUS.post(new Post(entity, renderer, x, y, z));
         }
      }
   }

   @WrapMethod(method = "renderName(Lnet/minecraft/entity/EntityLivingBase;DDD)V")
   private void raveninjection$name(EntityLivingBase entity, double x, double y, double z, Operation<Void> original) {
      RendererLivingEntity<?> renderer = (RendererLivingEntity<?>)(Object)this;
      if (!NativeEvents.EVENT_BUS.listening(io.github.raveninjection.client.event.game.RenderLivingEvent.Specials.Pre.class)
         || !NativeEvents.EVENT_BUS.post(new io.github.raveninjection.client.event.game.RenderLivingEvent.Specials.Pre(entity, renderer, x, y, z))) {
         original.call(new Object[]{entity, x, y, z});
         if (NativeEvents.EVENT_BUS.listening(io.github.raveninjection.client.event.game.RenderLivingEvent.Specials.Post.class)) {
            NativeEvents.EVENT_BUS.post(new io.github.raveninjection.client.event.game.RenderLivingEvent.Specials.Post(entity, renderer, x, y, z));
         }
      }
   }
}
