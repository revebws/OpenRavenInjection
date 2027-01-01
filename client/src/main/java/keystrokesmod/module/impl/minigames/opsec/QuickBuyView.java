package keystrokesmod.module.impl.minigames.opsec;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.item.ItemStack;

public final class QuickBuyView {
   public final ContainerChest container;
   public final int windowId;
   public final List<Integer> liveSlots;
   public final List<String> desired;
   public final List<String> live;
   private final List<ItemStack> stacks;
   private long refreshedAt;

   public QuickBuyView(ContainerChest containerChest, List<Integer> list, List<String> list2, List<String> list3) {
      this.container = containerChest;
      this.windowId = containerChest.windowId;
      this.liveSlots = QuickBuyLayout.copySlots(list);
      this.desired = QuickBuyLayout.copy(list2);
      this.live = QuickBuyLayout.copy(list3);
      this.stacks = new ArrayList<>(Collections.nCopies(21, (ItemStack)null));
      this.refreshStacks();
      this.refreshedAt = System.currentTimeMillis();
   }

   public void refreshStacks() {
      for (int i = 0; i < this.desired.size(); i++) {
         int index = QuickBuyLayout.indexOf(this.live, this.desired.get(i));
         ItemStack itemStack = index < 0 ? null : this.container.getLowerChestInventory().getStackInSlot(this.liveSlots.get(index));
         this.stacks.set(i, itemStack == null ? null : itemStack.copy());
      }
   }

   public ItemStack stackAt(int index) {
      return index >= 0 && index < this.stacks.size() ? this.stacks.get(index) : null;
   }

   public long refreshedAt() {
      return this.refreshedAt;
   }

   public void markRefreshed(long time) {
      this.refreshedAt = time;
   }
}
