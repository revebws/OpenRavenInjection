package keystrokesmod.event;

import io.github.raveninjection.client.event.Event;
import net.minecraft.entity.Entity;

public class AntiCheatFlagEvent extends Event {
   public String flag;
   public Entity entity;

   public AntiCheatFlagEvent(String flag, Entity entity) {
      this.flag = flag;
      this.entity = entity;
   }
}
