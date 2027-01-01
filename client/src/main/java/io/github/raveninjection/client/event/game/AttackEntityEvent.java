package io.github.raveninjection.client.event.game;

import io.github.raveninjection.client.event.Cancelable;
import io.github.raveninjection.client.event.Event;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

@Cancelable
public final class AttackEntityEvent extends Event {
   public final EntityPlayer entityPlayer;
   public final Entity target;

   public AttackEntityEvent(EntityPlayer player, Entity target) {
      this.entityPlayer = player;
      this.target = target;
   }
}
