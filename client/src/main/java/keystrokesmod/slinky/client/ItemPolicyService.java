package keystrokesmod.slinky.client;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;

public final class ItemPolicyService {
   public static int identifier(String name) {
      Item item = Item.getByNameOrId(name);
      return item == null ? -1 : Item.getIdFromItem(item);
   }

   public static int blockIdentifier(String name) {
      Object block = Block.blockRegistry.getObject(new ResourceLocation(name));
      return block instanceof Block ? Block.getIdFromBlock((Block)block) : -1;
   }

   private ItemPolicyService() {
   }
}
