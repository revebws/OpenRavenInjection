package keystrokesmod.event;

import io.github.raveninjection.client.event.Cancelable;
import io.github.raveninjection.client.event.Event;

@Cancelable
public class SlotUpdateEvent extends Event {
   public int slot;

   public SlotUpdateEvent(int slot) {
      this.slot = slot;
   }
}
