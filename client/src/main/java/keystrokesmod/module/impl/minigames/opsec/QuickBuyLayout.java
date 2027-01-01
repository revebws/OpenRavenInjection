package keystrokesmod.module.impl.minigames.opsec;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

public final class QuickBuyLayout {
   public static final int SLOT_COUNT = 21;
   public static final List<String> DEFAULT_ITEMS = Collections.unmodifiableList(
      parse(
         "wool,stone_sword,wooden_pickaxe,wooden_axe,stick_(knockback_i),bridge_egg,ender_pearl,end_stone,iron_sword,fireball,chainmail_boots,shears,jump_v_potion_(45_seconds),water_bucket,golden_apple,ladder,bedbug,iron_boots,wood,speed_ii_potion_(45_seconds),magic_milk"
      )
   );

   private QuickBuyLayout() {
   }

   public static List<String> parse(String text) {
      ArrayList arrayList = new ArrayList();
      if (text != null && !text.trim().isEmpty()) {
         for (String text2 : text.split(",")) {
            String text3 = normalize(text2);
            if (!text3.isEmpty()) {
               arrayList.add(text3);
            }
         }

         return arrayList;
      } else {
         return arrayList;
      }
   }

   public static String normalize(String text) {
      return text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
   }

   public static List<String> build(List<String> list, List<String> list2, Collection<String> collection) {
      HashSet hashSet = collection == null ? null : new HashSet(collection);
      ArrayList arrayList = new ArrayList(21);
      HashSet hashSet2 = new HashSet();

      for (int i = 0; i < 21; i++) {
         String text = select(itemAt(list, i), hashSet2, hashSet);
         if (text.isEmpty()) {
            text = select(itemAt(list2, i), hashSet2, hashSet);
         }

         if (text.isEmpty()) {
            for (String text2 : DEFAULT_ITEMS) {
               text = select(text2, hashSet2, hashSet);
               if (!text.isEmpty()) {
                  break;
               }
            }
         }

         if (text.isEmpty()) {
            break;
         }

         arrayList.add(text);
         hashSet2.add(text);
      }

      return arrayList;
   }

   public static List<String> shuffle(List<String> list) {
      return shuffle(list, new SecureRandom());
   }

   public static List<String> shuffle(List<String> list, Random random) {
      if (!isValid(list)) {
         throw new IllegalArgumentException("Quick Buy layout must contain 21 unique items");
      }

      ArrayList arrayList = new ArrayList(list);

      do {
         Collections.shuffle(arrayList, random);
      } while (!isDerangement(list, arrayList));

      return arrayList;
   }

   public static boolean isValid(List<String> list) {
      return list != null && list.size() == 21 && new HashSet(list).size() == 21 && !list.contains("");
   }

   public static boolean isDerangement(List<String> list, List<String> list2) {
      if (!sameItems(list, list2)) {
         return false;
      }

      for (int i = 0; i < 21; i++) {
         if (((String)list.get(i)).equals(list2.get(i))) {
            return false;
         }
      }

      return true;
   }

   public static boolean sameItems(List<String> list, List<String> list2) {
      return isValid(list) && isValid(list2) && new HashSet(list).equals(new HashSet(list2));
   }

   public static int indexOf(List<String> list, String text) {
      return list == null ? -1 : list.indexOf(normalize(text));
   }

   public static List<String> copy(List<String> list) {
      return list == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(list));
   }

   public static List<Integer> copySlots(List<Integer> list) {
      return list == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(list));
   }

   private static String itemAt(List<String> list, int index) {
      return list != null && index >= 0 && index < list.size() ? normalize((String)list.get(index)) : "";
   }

   private static String select(String text, Set<String> set, Set<String> set2) {
      String text2 = normalize(text);
      return text2.isEmpty() || set.contains(text2) || set2 != null && !set2.contains(text2) ? "" : text2;
   }
}
