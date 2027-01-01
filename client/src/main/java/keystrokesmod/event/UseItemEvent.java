package keystrokesmod.event;

import io.github.raveninjection.client.event.Cancelable;
import io.github.raveninjection.client.event.Event;
import net.minecraft.item.ItemStack;

@Cancelable
public class UseItemEvent extends Event {
   public ItemStack usedItemStack;

   public UseItemEvent(ItemStack usedItemStack) {
      this.usedItemStack = usedItemStack;
   }
}
