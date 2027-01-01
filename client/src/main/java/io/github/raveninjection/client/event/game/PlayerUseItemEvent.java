package io.github.raveninjection.client.event.game;

import io.github.raveninjection.client.event.Event;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

public class PlayerUseItemEvent extends Event {
   public final EntityPlayer entityPlayer;
   public final ItemStack item;
   public int duration;

   protected PlayerUseItemEvent(EntityPlayer player, ItemStack item, int duration) {
      this.entityPlayer = player;
      this.item = item;
      this.duration = duration;
   }

   public static final class Finish extends PlayerUseItemEvent {
      public ItemStack result;

      public Finish(EntityPlayer player, ItemStack item, int duration, ItemStack result) {
         super(player, item, duration);
         this.result = result;
      }
   }
}
