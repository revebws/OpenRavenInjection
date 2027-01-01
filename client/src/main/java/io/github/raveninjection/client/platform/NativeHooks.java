package io.github.raveninjection.client.platform;

import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.game.AttackEntityEvent;
import io.github.raveninjection.client.event.game.PlayerDestroyItemEvent;
import io.github.raveninjection.client.event.game.LivingEvent.LivingJumpEvent;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

public final class NativeHooks {
   private NativeHooks() {
   }

   public static String registryName(Item item) {
      return Item.itemRegistry.getNameForObject(item).toString();
   }

   public static String registryName(Block block) {
      return Block.blockRegistry.getNameForObject(block).toString();
   }

   public static String spawnEggName(ItemStack stack) {
      if (stack.hasTagCompound() && stack.getTagCompound().hasKey("EntityTag", 10)) {
         String name = stack.getTagCompound().getCompoundTag("EntityTag").getString("id");
         if (!name.isEmpty()) {
            return name;
         }
      }

      return EntityList.getStringFromID(stack.getMetadata());
   }

   public static IBakedModel handleCameraTransforms(IBakedModel model, TransformType type) {
      model.getItemCameraTransforms().applyTransform(type);
      return model;
   }

   public static boolean onPlayerAttackTarget(EntityPlayer player, Entity target) {
      return !NativeEvents.EVENT_BUS.listening(AttackEntityEvent.class) || !NativeEvents.EVENT_BUS.post(new AttackEntityEvent(player, target));
   }

   public static void onLivingJump(EntityLivingBase entity) {
      if (NativeEvents.EVENT_BUS.listening(LivingJumpEvent.class)) {
         NativeEvents.EVENT_BUS.post(new LivingJumpEvent(entity));
      }
   }

   public static void onPlayerDestroyItem(EntityPlayer player, ItemStack item) {
      if (NativeEvents.EVENT_BUS.listening(PlayerDestroyItemEvent.class)) {
         NativeEvents.EVENT_BUS.post(new PlayerDestroyItemEvent(player, item));
      }
   }
}
