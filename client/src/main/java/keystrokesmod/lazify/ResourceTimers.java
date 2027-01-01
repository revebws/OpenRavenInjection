package keystrokesmod.lazify;

import java.util.List;
import java.util.Locale;
import java.util.function.IntUnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ResourceTimers {
   private static final String[] STAGE_NAMES = new String[]{
      "emerald iii", "diamond iii", "sudden death", "more dragons", "emerald ii", "diamond ii", "game end", "bed gone"
   };
   private static final int[] STAGE_TIMES = new int[]{1440, 1080, 2400, 2400, 720, 360, 3000, 1800};
   private static final int[] DIAMOND_UPGRADES = new int[]{360, 1080};
   private static final int[] EMERALD_UPGRADES = new int[]{720, 1440};
   private static final int FIRST_DIAMOND = 1;
   private static final int FIRST_EMERALD = 31;
   private static final Pattern COUNTED = Pattern.compile("\\((\\d+)\\)\\s*:\\s*(\\d+)");
   private static final Pattern PLAIN = Pattern.compile(":\\s*(\\d+)");
   private static final Pattern CLOCK = Pattern.compile("(\\d{1,2})\\s*:\\s*(\\d{1,2})");
   private static final Pattern SECONDS = Pattern.compile("in\\s*(\\d+)\\s*s");
   private static final Pattern DIGITS = Pattern.compile("\\d+");
   private ResourceTimers.Resources current = ResourceTimers.Resources.NONE;

   public ResourceTimers.Resources current() {
      return this.current;
   }

   public void clear() {
      this.current = ResourceTimers.Resources.NONE;
   }

   public void update(List<String> list, String text) {
      boolean flag = false;

      for (String text2 : list) {
         if (plainLower(text2).contains("bed gone")) {
            flag = true;
            break;
         }
      }

      ResourceTimers.Resources resources = parse(list, text);
      if (resources.known()) {
         this.current = resources;
      } else if (flag && untimedBedGone(list)) {
         this.current = ResourceTimers.Resources.NONE;
      }
   }

   public static ResourceTimers.Resources parse(List<String> list, String text) {
      int[] indexs = new int[4];
      String text2 = plainLower(text);
      int[] indexs2 = footerEntry(text2, "emerald");
      int[] indexs3 = footerEntry(text2, "diamond");
      if (indexs2 != null) {
         indexs[3] = indexs2[0];
         indexs[2] = indexs2[1];
      }

      if (indexs3 != null) {
         indexs[1] = indexs3[0];
         indexs[0] = indexs3[1];
      }

      boolean flag = false;
      int index = -1;

      for (String text3 : list) {
         String text4 = plainLower(text3);
         if (text4.contains("pink:")) {
            flag = true;
         }

         if (indexs[2] <= 0) {
            indexs[2] = Math.max(0, sidebarSeconds(text4, "emerald"));
         }

         if (indexs[0] <= 0) {
            indexs[0] = Math.max(0, sidebarSeconds(text4, "diamond"));
         }

         index = Math.max(index, stageElapsed(text4));
      }

      if (index >= 0) {
         boolean flag2 = flag;
         int[] indexs4 = spawns(index + 1, 1, DIAMOND_UPGRADES, ResourceTimers::diamondInterval);
         int[] indexs5 = spawns(index + 1, 31, EMERALD_UPGRADES, value -> emeraldInterval(flag2, value));
         return new ResourceTimers.Resources(indexs4[1], indexs4[0], indexs5[1], indexs5[0]);
      } else {
         return new ResourceTimers.Resources(indexs[0], indexs[1], indexs[2], indexs[3]);
      }
   }

   public static String line(ResourceTimers.Resources resources, boolean flag, boolean flag2, boolean flag3) {
      if (!flag && !flag2) {
         return "";
      }

      boolean flag4 = flag3 && flag && flag2;
      StringBuilder stringBuilder = new StringBuilder();
      if (flag) {
         stringBuilder.append("§b")
            .append(flag4 ? "D" : "Diamonds")
            .append(" (§f")
            .append(resources.diamondCount())
            .append("§b): §7")
            .append(resources.diamondNext() > 0 ? Integer.toString(resources.diamondNext()) : "-");
      }

      if (flag2) {
         if (stringBuilder.length() > 0) {
            stringBuilder.append("  ");
         }

         stringBuilder.append("§a")
            .append(flag4 ? "E" : "Emeralds")
            .append(" (§f")
            .append(resources.emeraldCount())
            .append("§a): §7")
            .append(resources.emeraldNext() > 0 ? Integer.toString(resources.emeraldNext()) : "-");
      }

      return stringBuilder.toString();
   }

   public static int[] spawns(int index, int index2, int[] indexs, IntUnaryOperator intUnaryOperator) {
      if (index < index2) {
         return new int[]{0, index2 - index};
      }

      int index3 = 1;
      int index4 = index2;
      int index5 = 0;

      while (true) {
         int index6 = index4 + intUnaryOperator.applyAsInt(tier(index4, indexs));
         int index7 = index5 < indexs.length ? indexs[index5] : Integer.MAX_VALUE;
         if (index7 <= index && index7 <= index6) {
            index3++;
            index4 = index7;
            index5++;
         } else {
            if (index6 > index) {
               return new int[]{index3, Math.max(1, Math.min(index6, index7) - index)};
            }

            index3++;
            index4 = index6;
         }
      }
   }

   static int diamondInterval(int index) {
      return index == 3 ? 12 : (index == 2 ? 23 : 30);
   }

   static int emeraldInterval(boolean flag, int index) {
      if (flag) {
         return index == 3 ? 35 : (index == 2 ? 50 : 65);
      } else {
         return index == 3 ? 27 : (index == 2 ? 40 : 55);
      }
   }

   private static int tier(int index, int[] indexs) {
      if (indexs.length > 1 && index >= indexs[1]) {
         return 3;
      } else {
         return indexs.length > 0 && index >= indexs[0] ? 2 : 1;
      }
   }

   static int stageElapsed(String text) {
      int index = -1;
      int index2 = Integer.MAX_VALUE;
      int index3 = 0;

      for (int i = 0; i < STAGE_NAMES.length; i++) {
         int index4 = text.indexOf(STAGE_NAMES[i]);
         if (index4 >= 0 && (index < 0 || index4 < index2 || index4 == index2 && STAGE_NAMES[i].length() > index3)) {
            index = i;
            index2 = index4;
            index3 = STAGE_NAMES[i].length();
         }
      }

      if (index < 0) {
         return -1;
      }

      int index5 = remaining(text.substring(index2 + index3));
      return index5 < 0 ? -1 : Math.max(0, STAGE_TIMES[index] - index5);
   }

   private static boolean untimedBedGone(List<String> list) {
      for (String text : list) {
         String text2 = plainLower(text);
         int index = text2.indexOf("bed gone");
         if (index >= 0 && remaining(text2.substring(index + 8)) < 0) {
            return true;
         }
      }

      return false;
   }

   private static int remaining(String text) {
      Matcher matcher2 = CLOCK.matcher(text);
      if (matcher2.find()) {
         int index = Integer.parseInt(matcher2.group(2));
         if (index <= 59) {
            return Integer.parseInt(matcher2.group(1)) * 60 + index;
         }
      }

      Matcher matcher3 = DIGITS.matcher(text);
      int index2 = -1;
      int index3 = -1;

      int index4;
      for (index4 = 0; matcher3.find(); index4++) {
         index2 = index3;
         index3 = Integer.parseInt(matcher3.group());
      }

      if (index4 >= 2 && index3 <= 59) {
         return index2 * 60 + index3;
      } else {
         return index4 == 1 && index3 <= 59 ? index3 : -1;
      }
   }

   private static int[] footerEntry(String text, String text2) {
      int index = text.indexOf(text2);
      if (index < 0) {
         return null;
      }

      String text3 = text.substring(index, Math.min(text.length(), index + 96));
      Matcher matcher2 = COUNTED.matcher(text3);
      if (matcher2.find()) {
         return new int[]{Integer.parseInt(matcher2.group(1)), Integer.parseInt(matcher2.group(2))};
      }

      Matcher matcher3 = PLAIN.matcher(text3);
      return matcher3.find() ? new int[]{0, Integer.parseInt(matcher3.group(1))} : null;
   }

   private static int sidebarSeconds(String text, String text2) {
      int index = text.indexOf(text2);
      if (index < 0) {
         return -1;
      }

      String text3 = text.substring(index, Math.min(text.length(), index + 96));
      Matcher matcher2 = Pattern.compile("(\\d+):(\\d{2})").matcher(text3);
      if (matcher2.find()) {
         return Integer.parseInt(matcher2.group(1)) * 60 + Integer.parseInt(matcher2.group(2));
      }

      Matcher matcher3 = SECONDS.matcher(text3);
      return matcher3.find() ? Integer.parseInt(matcher3.group(1)) : -1;
   }

   static String plainLower(String text) {
      if (text != null && !text.isEmpty()) {
         StringBuilder stringBuilder = new StringBuilder(text.length());

         for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            if (character == 167 && i + 1 < text.length()) {
               i++;
            } else {
               stringBuilder.append(character);
            }
         }

         return stringBuilder.toString().toLowerCase(Locale.ROOT);
      } else {
         return "";
      }
   }

   public record Resources(int diamondNext, int diamondCount, int emeraldNext, int emeraldCount) {
      public static final ResourceTimers.Resources NONE = new ResourceTimers.Resources(0, 0, 0, 0);

      public boolean known() {
         return this.diamondNext > 0 || this.diamondCount > 0 || this.emeraldNext > 0 || this.emeraldCount > 0;
      }
   }
}
