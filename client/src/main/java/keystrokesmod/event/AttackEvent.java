package keystrokesmod.event;

import io.github.raveninjection.client.event.Cancelable;
import io.github.raveninjection.client.event.Event;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

@Cancelable
public class AttackEvent extends Event {
   public Entity target;
   public EntityPlayer attacker;
   public boolean swing;

   public AttackEvent(Entity target, EntityPlayer attacker, boolean swing) {
      this.target = target;
      this.attacker = attacker;
      this.swing = swing;
   }
}
