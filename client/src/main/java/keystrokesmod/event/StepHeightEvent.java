package keystrokesmod.event;

import io.github.raveninjection.client.event.Event;
import net.minecraft.entity.Entity;

public class StepHeightEvent extends Event {
   public Entity entity;
   public float stepHeight;

   public StepHeightEvent(Entity entity, float stepHeight) {
      this.entity = entity;
      this.stepHeight = stepHeight;
   }
}
