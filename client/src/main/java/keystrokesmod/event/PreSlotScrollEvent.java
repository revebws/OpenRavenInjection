package keystrokesmod.event;

import io.github.raveninjection.client.event.Cancelable;
import io.github.raveninjection.client.event.Event;

@Cancelable
public class PreSlotScrollEvent extends Event {
   public int slot;
   public int previousSlot;

   public PreSlotScrollEvent(int slot, int previousSlot) {
      this.slot = slot;
      this.previousSlot = previousSlot;
   }
}
