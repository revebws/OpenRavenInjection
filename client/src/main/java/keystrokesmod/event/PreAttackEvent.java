package keystrokesmod.event;

import io.github.raveninjection.client.event.Cancelable;
import io.github.raveninjection.client.event.Event;
import net.minecraft.util.MovingObjectPosition;

@Cancelable
public class PreAttackEvent extends Event {
   public final MovingObjectPosition objectMouseOver;

   public PreAttackEvent(MovingObjectPosition objectMouseOver) {
      this.objectMouseOver = objectMouseOver;
   }
}
