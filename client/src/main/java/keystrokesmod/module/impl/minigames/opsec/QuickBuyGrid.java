package keystrokesmod.module.impl.minigames.opsec;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

public final class QuickBuyGrid {
   private static final int ROWS = 3;
   private static final int COLUMNS = 7;

   private QuickBuyGrid() {
   }

   public static List<Integer> findEditorSlots(ContainerChest containerChest) {
      ArrayList arrayList = new ArrayList();
      if (containerChest == null) {
         return arrayList;
      }

      IInventory lowerChestInventory = containerChest.getLowerChestInventory();

      for (int i = 0; i < lowerChestInventory.getSizeInventory(); i++) {
         if (QuickBuyItems.tooltipContains(lowerChestInventory.getStackInSlot(i), "this is a quick buy slot")) {
            arrayList.add(i);
         }
      }

      return isGrid(arrayList) ? arrayList : new ArrayList<>();
   }

   public static List<Integer> shopSlots(ContainerChest containerChest) {
      ArrayList arrayList = new ArrayList(21);
      if (containerChest != null && containerChest.getLowerChestInventory().getSizeInventory() > 43) {
         for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 7; j++) {
               arrayList.add(19 + i * 9 + j);
            }
         }

         return arrayList;
      } else {
         return arrayList;
      }
   }

   public static List<String> readItems(ContainerChest containerChest, List<Integer> list) {
      ArrayList arrayList = new ArrayList();
      if (containerChest != null && list != null && list.size() == 21) {
         IInventory lowerChestInventory = containerChest.getLowerChestInventory();

         for (Integer integer : list) {
            if (integer == null || integer < 0 || integer >= lowerChestInventory.getSizeInventory()) {
               return new ArrayList<>();
            }

            arrayList.add(QuickBuyItems.itemId(lowerChestInventory.getStackInSlot(integer)));
         }

         return arrayList;
      } else {
         return arrayList;
      }
   }

   public static List<String> readItems(ContainerChest containerChest, List<Integer> list, List<String> list2) {
      ArrayList arrayList = new ArrayList();
      if (containerChest != null && list != null && list2 != null && list.size() == list2.size()) {
         IInventory lowerChestInventory = containerChest.getLowerChestInventory();

         for (int i = 0; i < list.size(); i++) {
            Integer integer = (Integer)list.get(i);
            if (integer == null || integer < 0 || integer >= lowerChestInventory.getSizeInventory()) {
               return new ArrayList<>();
            }

            ItemStack stackInSlot = lowerChestInventory.getStackInSlot(integer);
            String text = QuickBuyItems.itemId(stackInSlot);
            String text2 = QuickBuyLayout.normalize((String)list2.get(i));
            if (!text2.equals(text) && QuickBuyItems.matchesToolName(stackInSlot, text2)) {
               text = text2;
            }

            if (text.isEmpty()) {
               return new ArrayList<>();
            }

            arrayList.add(text);
         }

         return arrayList;
      } else {
         return arrayList;
      }
   }

   public static boolean itemAt(List<String> list, int index, String text) {
      return list != null && index >= 0 && index < list.size() && QuickBuyLayout.normalize(text).equals(QuickBuyLayout.normalize((String)list.get(index)));
   }

   private static boolean isGrid(List<Integer> list) {
      if (list.size() != 21) {
         return false;
      }

      for (int i = 0; i < 3; i++) {
         int index = (Integer)list.get(i * 7);

         for (int j = 0; j < 7; j++) {
            if ((Integer)list.get(i * 7 + j) != index + j) {
               return false;
            }
         }

         if (i > 0 && index != (Integer)list.get((i - 1) * 7) + 9) {
            return false;
         }
      }

      return true;
   }
}
