package io.github.raveninjection.client.event.game;

import io.github.raveninjection.client.event.Event;
import net.minecraft.entity.player.EntityPlayer;

public class TickEvent extends Event {
   public final TickEvent.Phase phase;

   protected TickEvent(TickEvent.Phase phase) {
      this.phase = phase;
   }

   public static final class ClientTickEvent extends TickEvent {
      public ClientTickEvent(TickEvent.Phase phase) {
         super(phase);
      }
   }

   public enum Phase {
      START,
      END;
   }

   public static final class PlayerTickEvent extends TickEvent {
      public final EntityPlayer player;

      public PlayerTickEvent(TickEvent.Phase phase, EntityPlayer player) {
         super(phase);
         this.player = player;
      }
   }

   public static final class RenderTickEvent extends TickEvent {
      public final float renderTickTime;

      public RenderTickEvent(TickEvent.Phase phase, float partial) {
         super(phase);
         this.renderTickTime = partial;
      }
   }
}
