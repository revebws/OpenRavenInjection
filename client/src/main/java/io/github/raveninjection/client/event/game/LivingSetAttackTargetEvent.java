package io.github.raveninjection.client.event.game;

import net.minecraft.entity.EntityLivingBase;

public final class LivingSetAttackTargetEvent extends LivingEvent {
   public final EntityLivingBase target;

   public LivingSetAttackTargetEvent(EntityLivingBase entity, EntityLivingBase target) {
      super(entity);
      this.target = target;
   }
}
