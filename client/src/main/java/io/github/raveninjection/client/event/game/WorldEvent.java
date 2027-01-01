package io.github.raveninjection.client.event.game;

import io.github.raveninjection.client.event.Event;
import net.minecraft.world.World;

public class WorldEvent extends Event {
   public final World world;

   protected WorldEvent(World world) {
      this.world = world;
   }

   public static final class Load extends WorldEvent {
      public Load(World world) {
         super(world);
      }
   }

   public static final class Unload extends WorldEvent {
      public Unload(World world) {
         super(world);
      }
   }
}
