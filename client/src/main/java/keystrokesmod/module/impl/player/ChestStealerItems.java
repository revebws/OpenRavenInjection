package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.platform.NativeSymbols;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Set;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

final class ChestStealerItems {
   static final int GEAR_TYPES = 9;
   private static final String[] SLOTS = new String[]{"helmet", "chestplate", "leggings", "boots", "sword", "pickaxe", "shovel", "hoe", "axe"};
   private static final String[] BLOCKS = new String[]{"tnt", "slime", "sand", "gravel", "anvil"};
   private static final String[] FOODS = new String[]{
      "apple",
      "bread",
      "beef",
      "porkchop",
      "chicken",
      "mutton",
      "rabbit",
      "fish",
      "carrot",
      "potato",
      "cookie",
      "cake",
      "pumpkin_pie",
      "melon",
      "stew",
      "mushroom",
      "fruit",
      "grain",
      "food"
   };
   private static final Set<String> ITEMS = Set.of(
      "ender_pearl",
      "iron_ingot",
      "snowball",
      "gold_ingot",
      "redstone",
      "diamond",
      "emerald",
      "quartz",
      "bow",
      "arrow",
      "fishing_rod",
      "egg",
      "water_bucket",
      "lava_bucket"
   );
   private final IdentityHashMap<Item, ChestStealerItems.Descriptor> descriptors = new IdentityHashMap<>();

   private ChestStealerItems.Descriptor descriptor(Item item) {
      ChestStealerItems.Descriptor existing = this.descriptors.get(item);
      if (existing != null) {
         return existing;
      }

      ResourceLocation location = Item.itemRegistry.getNameForObject(item);
      String id = location == null ? "" : location.getResourcePath();
      boolean block = item instanceof ItemBlock;
      String type = NativeSymbols.simpleName(block ? ((ItemBlock)item).getBlock().getClass() : item.getClass()).toLowerCase(Locale.ROOT);
      ChestStealerItems.Descriptor descriptor = new ChestStealerItems.Descriptor(
         id, type + " " + id, block, type.contains("potion"), type.contains("skull") || type.contains("head")
      );
      this.descriptors.put(item, descriptor);
      return descriptor;
   }

   static boolean sameFingerprint(ItemStack a, ItemStack b) {
      return a != null && b != null && a.getItem() == b.getItem() && a.getMetadata() == b.getMetadata() && a.stackSize == b.stackSize;
   }

   static int gearSlot(String key) {
      for (int i = 0; i < SLOTS.length; i++) {
         if (key.contains(SLOTS[i])) {
            return i;
         }
      }

      return -1;
   }

   static int tier(String key) {
      if (key.contains("diamond")) {
         return 5;
      } else if (key.contains("iron")) {
         return 4;
      } else if (key.contains("chain") || key.contains("stone")) {
         return 3;
      } else if (key.contains("gold")) {
         return 2;
      } else {
         return !key.contains("wood") && !key.contains("leather") ? 0 : 1;
      }
   }

   private static boolean potion(int id) {
      return id == 6 || id == 1 || id == 5 || id == 8 || id == 14 || id == 12 || id == 10 || id == 16;
   }

   private static boolean contains(String value, String[] fragments) {
      for (String fragment : fragments) {
         if (value.contains(fragment)) {
            return true;
         }
      }

      return false;
   }

   static final class CachedStack {
      ItemStack snapshot;
      int gear = -1;
      int score;
      int rule;

      void update(ItemStack stack, ChestStealerItems items) {
         if (stack != null && stack.stackSize <= 0) {
            stack = null;
         }

         if (!ItemStack.areItemStacksEqual(this.snapshot, stack)) {
            this.snapshot = stack == null ? null : stack.copy();
            this.gear = -1;
            this.score = this.rule = 0;
            if (stack != null) {
               ChestStealerItems.Descriptor descriptor = items.descriptor(stack.getItem());
               String display = stack.getDisplayName();
               String lowerDisplay = display.toLowerCase(Locale.ROOT);
               String key = descriptor.key + " " + lowerDisplay;
               this.gear = ChestStealerItems.gearSlot(key);
               this.score = ChestStealerItems.tier(key) * 100;
               if (this.gear >= 0) {
                  int enchantment;
                  if (this.gear == 4) {
                     enchantment = EnchantmentHelper.getEnchantmentLevel(16, stack);
                  } else if (this.gear >= 5) {
                     enchantment = EnchantmentHelper.getEnchantmentLevel(32, stack);
                  } else {
                     enchantment = Math.max(
                        Math.max(EnchantmentHelper.getEnchantmentLevel(0, stack), EnchantmentHelper.getEnchantmentLevel(1, stack)),
                        Math.max(EnchantmentHelper.getEnchantmentLevel(3, stack), EnchantmentHelper.getEnchantmentLevel(4, stack))
                     );
                  }

                  this.score += enchantment * 10;
               }

               if (display.contains("Right Click") || display.contains("Click to Use") || display.contains("Players Finder")) {
                  this.rule = 1;
               } else if (descriptor.potion) {
                  this.rule = ChestStealerItems.potion(stack.getMetadata() & 15) ? 1 : 0;
               } else if (descriptor.block) {
                  this.rule = ChestStealerItems.contains(descriptor.id + " " + lowerDisplay, ChestStealerItems.BLOCKS) ? 0 : 1;
               } else if (descriptor.head) {
                  this.rule = 1;
               } else if (this.gear >= 0 || key.contains("armor")) {
                  this.rule = 2;
               } else if (ChestStealerItems.contains(descriptor.id, ChestStealerItems.FOODS)
                  || ChestStealerItems.ITEMS.contains(descriptor.id)
                  || display.indexOf(167) >= 0) {
                  this.rule = 1;
               }
            }
         }
      }

      boolean allowed(boolean upgrades, int ownedScore) {
         return this.rule == 1 || this.rule == 2 && (!upgrades || this.gear >= 0 && this.score > ownedScore);
      }
   }

   private record Descriptor(String id, String key, boolean block, boolean potion, boolean head) {
   }
}
