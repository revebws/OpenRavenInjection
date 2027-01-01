package io.github.raveninjection.client.event.game;

import io.github.raveninjection.client.event.Cancelable;
import io.github.raveninjection.client.event.Event;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.EntityLivingBase;

public class RenderLivingEvent extends Event {
   public final EntityLivingBase entity;
   public final RendererLivingEntity<?> renderer;
   public final double x;
   public final double y;
   public final double z;

   protected RenderLivingEvent(EntityLivingBase entity, RendererLivingEntity<?> renderer, double x, double y, double z) {
      this.entity = entity;
      this.renderer = renderer;
      this.x = x;
      this.y = y;
      this.z = z;
   }

   public static final class Post extends RenderLivingEvent {
      public Post(EntityLivingBase entity, RendererLivingEntity<?> renderer, double x, double y, double z) {
         super(entity, renderer, x, y, z);
      }
   }

   @Cancelable
   public static final class Pre extends RenderLivingEvent {
      public Pre(EntityLivingBase entity, RendererLivingEntity<?> renderer, double x, double y, double z) {
         super(entity, renderer, x, y, z);
      }
   }

   public static class Specials extends RenderLivingEvent {
      protected Specials(EntityLivingBase entity, RendererLivingEntity<?> renderer, double x, double y, double z) {
         super(entity, renderer, x, y, z);
      }

      public static final class Post extends RenderLivingEvent.Specials {
         public Post(EntityLivingBase entity, RendererLivingEntity<?> renderer, double x, double y, double z) {
            super(entity, renderer, x, y, z);
         }
      }

      @Cancelable
      public static final class Pre extends RenderLivingEvent.Specials {
         public Pre(EntityLivingBase entity, RendererLivingEntity<?> renderer, double x, double y, double z) {
            super(entity, renderer, x, y, z);
         }
      }
   }
}
