package io.github.raveninjection.client.event.game;

import io.github.raveninjection.client.event.Event;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

public final class PlayerDestroyItemEvent extends Event {
   public final EntityPlayer entityPlayer;
   public final ItemStack original;

   public PlayerDestroyItemEvent(EntityPlayer player, ItemStack original) {
      this.entityPlayer = player;
      this.original = original;
   }
}
