package io.github.raveninjection.client.event.game;

import io.github.raveninjection.client.event.Cancelable;
import io.github.raveninjection.client.event.Event;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.entity.player.EntityPlayer;

public class RenderPlayerEvent extends Event {
   public final EntityPlayer entity;
   public final EntityPlayer entityPlayer;
   public final RenderPlayer renderer;
   public final float partialRenderTick;
   public final double x;
   public final double y;
   public final double z;

   protected RenderPlayerEvent(EntityPlayer entity, RenderPlayer renderer, float partial, double x, double y, double z) {
      this.entity = this.entityPlayer = entity;
      this.renderer = renderer;
      this.partialRenderTick = partial;
      this.x = x;
      this.y = y;
      this.z = z;
   }

   public static final class Post extends RenderPlayerEvent {
      public Post(EntityPlayer entity, RenderPlayer renderer, float partial, double x, double y, double z) {
         super(entity, renderer, partial, x, y, z);
      }
   }

   @Cancelable
   public static final class Pre extends RenderPlayerEvent {
      public Pre(EntityPlayer entity, RenderPlayer renderer, float partial, double x, double y, double z) {
         super(entity, renderer, partial, x, y, z);
      }
   }
}
