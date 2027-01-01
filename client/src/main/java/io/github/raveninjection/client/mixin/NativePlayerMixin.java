package io.github.raveninjection.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.game.PlayerUseItemEvent.Finish;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityPlayer.class)
public abstract class NativePlayerMixin {
   @WrapOperation(
      method = "onItemUseFinish",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/item/ItemStack;onItemUseFinish(Lnet/minecraft/world/World;Lnet/minecraft/entity/player/EntityPlayer;)Lnet/minecraft/item/ItemStack;"
      )
   )
   private ItemStack raveninjection$finish(ItemStack stack, World world, EntityPlayer player, Operation<ItemStack> original) {
      ItemStack result = (ItemStack)original.call(new Object[]{stack, world, player});
      if (world.isRemote && NativeEvents.EVENT_BUS.listening(Finish.class)) {
         Finish event = new Finish(player, stack, 0, result);
         NativeEvents.EVENT_BUS.post(event);
         return event.result;
      } else {
         return result;
      }
   }
}
