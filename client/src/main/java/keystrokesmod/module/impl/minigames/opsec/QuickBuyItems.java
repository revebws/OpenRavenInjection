package keystrokesmod.module.impl.minigames.opsec;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumChatFormatting;

public final class QuickBuyItems {
   private static final Map<String, String> NAMES = new HashMap<>();
   private static final Map<String, Supplier<ItemStack>> STACKS = new HashMap<>();
   private static final String[] AXE_TIERS = new String[]{"wooden", "stone", "iron", "diamond"};
   private static final String[] PICKAXE_TIERS = new String[]{"wooden", "iron", "gold", "golden", "diamond"};

   private QuickBuyItems() {
   }

   public static String displayName(String text) {
      String text2 = QuickBuyLayout.normalize(text);
      String text3 = NAMES.get(text2);
      if (text3 != null) {
         return text3;
      }

      String text4 = text2.replace('_', ' ');
      StringBuilder stringBuilder = new StringBuilder(text4.length());
      boolean flag = true;

      for (int i = 0; i < text4.length(); i++) {
         char character = text4.charAt(i);
         stringBuilder.append(flag && Character.isLetter(character) ? Character.toUpperCase(character) : character);
         flag = character == ' ' || character == '(';
      }

      return stringBuilder.toString();
   }

   public static ItemStack createStack(String text) {
      String text2 = QuickBuyLayout.normalize(text);
      Supplier supplier = STACKS.get(text2);
      ItemStack itemStack = supplier == null ? new ItemStack(Blocks.barrier) : (ItemStack)supplier.get();
      itemStack.setStackDisplayName(displayName(text2));
      return itemStack;
   }

   public static String itemId(ItemStack itemStack) {
      if (itemStack != null && itemStack.hasTagCompound()) {
         NBTTagCompound subCompound = itemStack.getSubCompound("ExtraAttributes", false);
         return subCompound != null && subCompound.hasKey("databaseName", 8) ? QuickBuyLayout.normalize(subCompound.getString("databaseName")) : "";
      } else {
         return "";
      }
   }

   public static String cleanName(ItemStack itemStack) {
      return itemStack != null && itemStack.hasDisplayName() ? strip(itemStack.getDisplayName()).trim() : "";
   }

   public static boolean tooltipContains(ItemStack itemStack, String text) {
      if (itemStack != null && text != null && !text.isEmpty()) {
         String text2 = text.toLowerCase(Locale.ROOT);

         try {
            for (String text3 : itemStack.getTooltip(Minecraft.getMinecraft().thePlayer, false)) {
               if (strip(text3).toLowerCase(Locale.ROOT).contains(text2)) {
                  return true;
               }
            }
         } catch (Exception exception) {
         }

         return false;
      } else {
         return false;
      }
   }

   public static boolean matchesToolName(ItemStack itemStack, String text) {
      if (itemStack == null) {
         return false;
      }

      String text2 = QuickBuyLayout.normalize(text);
      int index = text2.indexOf("_(");
      if (index >= 0) {
         text2 = text2.substring(0, index);
      }

      text2 = slug(text2);
      String displayName = slug(itemStack.getDisplayName());
      if (text2.isEmpty() || displayName.isEmpty()) {
         return false;
      }

      if (variant(displayName, text2)) {
         return true;
      }

      if ("wooden_axe".equals(text2) && tiered(displayName, "axe", AXE_TIERS)) {
         return true;
      }

      if ("wooden_pickaxe".equals(text2) && tiered(displayName, "pickaxe", PICKAXE_TIERS)) {
         return true;
      }

      if (text2.endsWith("_boots") && variant(displayName, text2.substring(0, text2.length() - 6) + "_armor")) {
         return true;
      }

      if (!text2.endsWith("_potion")) {
         return false;
      }

      String text3 = text2.substring(0, text2.length() - 7);
      return displayName.equals(text3) || displayName.startsWith(text3 + "_");
   }

   public static String strip(String text) {
      String textWithoutFormattingCodes = EnumChatFormatting.getTextWithoutFormattingCodes(text);
      return textWithoutFormattingCodes == null ? "" : textWithoutFormattingCodes;
   }

   private static boolean tiered(String text, String text2, String[] texts) {
      for (String text3 : texts) {
         String text4 = text3 + "_" + text2;
         if (text.equals(text4) || text.startsWith(text4 + "_")) {
            return true;
         }
      }

      return false;
   }

   private static boolean variant(String text, String text2) {
      return text.equals(text2) || text.startsWith(text2 + "_") || text.endsWith("_" + text2) || text.contains("_" + text2 + "_");
   }

   private static String slug(String text) {
      return text == null ? "" : text.toLowerCase(Locale.ROOT).replaceAll("§.", "").replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
   }

   private static void item(String text, String text2, Supplier<ItemStack> supplier) {
      NAMES.put(text, text2);
      STACKS.put(text, supplier);
   }

   private static ItemStack enchanted(ItemStack itemStack, Enchantment enchantment) {
      itemStack.addEnchantment(enchantment, 1);
      return itemStack;
   }

   private static ItemStack potion(int index, int index2, int index3, int index4) {
      ItemStack itemStack = new ItemStack(Items.potionitem, 1, index);
      NBTTagCompound nbtTagCompound = new NBTTagCompound();
      nbtTagCompound.setByte("Ambient", (byte)1);
      nbtTagCompound.setInteger("Duration", index4);
      nbtTagCompound.setByte("Id", (byte)index2);
      nbtTagCompound.setByte("Amplifier", (byte)index3);
      NBTTagList nbtTagList = new NBTTagList();
      nbtTagList.appendTag(nbtTagCompound);
      itemStack.setTagInfo("CustomPotionEffects", nbtTagList);
      return itemStack;
   }

   static {
      item("wool", "Wool", () -> new ItemStack(Blocks.wool, 16));
      item("hardened_clay", "Hardened Clay", () -> new ItemStack(Blocks.hardened_clay, 16));
      item("blast-proof_glass", "Blast-Proof Glass", () -> new ItemStack(Blocks.glass, 4));
      item("end_stone", "End Stone", () -> new ItemStack(Blocks.end_stone, 12));
      item("ladder", "Ladder", () -> new ItemStack(Blocks.ladder, 8));
      item("wood", "Oak Wood Planks", () -> new ItemStack(Blocks.planks, 16));
      item("obsidian", "Obsidian", () -> new ItemStack(Blocks.obsidian, 4));
      item("packed_ice", "Packed Ice", () -> new ItemStack(Blocks.packed_ice, 8));
      item("sponge", "Sponge", () -> new ItemStack(Blocks.sponge, 4));
      item("compact_pop-up_tower", "Compact Pop-up Tower", () -> new ItemStack(Blocks.chest, 1));
      item("tnt", "TNT", () -> new ItemStack(Blocks.tnt, 1));
      item("stone_sword", "Stone Sword", () -> new ItemStack(Items.stone_sword));
      item("iron_sword", "Iron Sword", () -> new ItemStack(Items.iron_sword));
      item("diamond_sword", "Diamond Sword", () -> new ItemStack(Items.diamond_sword));
      item("chainmail_boots", "Permanent Chainmail Armor", () -> new ItemStack(Items.chainmail_boots));
      item("iron_boots", "Permanent Iron Armor", () -> new ItemStack(Items.iron_boots));
      item("diamond_boots", "Permanent Diamond Armor", () -> new ItemStack(Items.diamond_boots));
      item("shears", "Permanent Shears", () -> new ItemStack(Items.shears));
      item("arrow", "Arrow", () -> new ItemStack(Items.arrow, 6, 0));
      item("bow", "Bow", () -> new ItemStack(Items.bow));
      item("bow_(power_i__punch_i)", "Bow (Power I, Punch I)", () -> {
         ItemStack itemStack = enchanted(new ItemStack(Items.bow), Enchantment.power);
         itemStack.addEnchantment(Enchantment.punch, 1);
         return itemStack;
      });
      item("golden_apple", "Golden Apple", () -> new ItemStack(Items.golden_apple));
      item("bedbug", "Bed Bug", () -> new ItemStack(Items.snowball));
      item("dream_defender", "Dream Defender", () -> new ItemStack(Items.spawn_egg, 1, 99));
      item("fireball", "Fireball", () -> new ItemStack(Items.fire_charge));
      item("ender_pearl", "Ender Pearl", () -> new ItemStack(Items.ender_pearl));
      item("water_bucket", "Water Bucket", () -> new ItemStack(Items.water_bucket));
      item("bridge_egg", "Bridge Egg", () -> new ItemStack(Items.egg));
      item("magic_milk", "Magic Milk", () -> new ItemStack(Items.milk_bucket));
      item("wooden_pickaxe", "Wooden Pickaxe (Efficiency I)", () -> enchanted(new ItemStack(Items.wooden_pickaxe), Enchantment.efficiency));
      item("wooden_axe", "Wooden Axe (Efficiency I)", () -> enchanted(new ItemStack(Items.wooden_axe), Enchantment.efficiency));
      item("stick_(knockback_i)", "Knockback Stick", () -> enchanted(new ItemStack(Items.stick), Enchantment.knockback));
      item("speed_ii_potion_(45_seconds)", "Speed II Potion (45 seconds)", () -> potion(8195, 1, 1, 900));
      item("jump_v_potion_(45_seconds)", "Jump V Potion (45 seconds)", () -> potion(8203, 8, 4, 900));
      item("invisibility_potion_(30_seconds)", "Invisibility Potion (30 seconds)", () -> potion(8206, 14, 0, 600));
   }
}
