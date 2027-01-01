package io.github.raveninjection.client.event.game;

import io.github.raveninjection.client.event.Cancelable;
import io.github.raveninjection.client.event.Event;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;

public class LivingEvent extends Event {
   public final Entity entity;
   public final EntityLivingBase entityLiving;

   protected LivingEvent(EntityLivingBase entity) {
      this.entity = this.entityLiving = entity;
   }

   public static final class LivingJumpEvent extends LivingEvent {
      public LivingJumpEvent(EntityLivingBase entity) {
         super(entity);
      }
   }

   @Cancelable
   public static final class LivingUpdateEvent extends LivingEvent {
      public LivingUpdateEvent(EntityLivingBase entity) {
         super(entity);
      }
   }
}
