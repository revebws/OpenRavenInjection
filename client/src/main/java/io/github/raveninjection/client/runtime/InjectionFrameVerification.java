package io.github.raveninjection.client.runtime;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;

public final class InjectionFrameVerification implements AutoCloseable {
   private int remaining;
   private Runnable completed;

   private InjectionFrameVerification(int frames, Runnable completed) {
      this.remaining = frames;
      this.completed = completed;
   }

   public static AutoCloseable start(int frames, Runnable completed) {
      if (frames > 0 && completed != null) {
         InjectionFrameVerification observer = new InjectionFrameVerification(frames, completed);
         NativeEvents.EVENT_BUS.register(observer);
         return observer;
      } else {
         throw new IllegalArgumentException("Invalid frame verification");
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
   public void frame(RenderTickEvent event) {
      if (event.phase == Phase.END) {
         Runnable notify;
         synchronized (this) {
            if (this.completed == null || --this.remaining > 0) {
               return;
            }

            notify = this.completed;
            this.completed = null;
         }

         NativeEvents.EVENT_BUS.unregister(this);
         notify.run();
      }
   }

   @Override
   public void close() {
      synchronized (this) {
         this.completed = null;
      }

      NativeEvents.EVENT_BUS.unregister(this);
   }
}
