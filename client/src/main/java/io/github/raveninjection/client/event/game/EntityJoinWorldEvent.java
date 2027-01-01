package io.github.raveninjection.client.event.game;

import io.github.raveninjection.client.event.Cancelable;
import io.github.raveninjection.client.event.Event;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

@Cancelable
public final class EntityJoinWorldEvent extends Event {
   public final Entity entity;
   public final World world;

   public EntityJoinWorldEvent(Entity entity, World world) {
      this.entity = entity;
      this.world = world;
   }
}
