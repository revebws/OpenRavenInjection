package keystrokesmod.lazify;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import keystrokesmod.lazify.BedwarsMonitor.PlayerRow;
import keystrokesmod.mixin.impl.accessor.IAccessorGuiPlayerTabOverlay;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.minigames.Denick;
import keystrokesmod.module.impl.other.NameHider;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.IChatComponent;

public final class StatsTable {
   private static final int TOP = 18;
   private static final int SIDE = 5;
   private static final int ROW = 12;
   private static final int HEAD = 8;
   private static final String TEAM_ORDER = "RBGYAWPS";
   private static final double[] WLR = new double[]{30.0, 15.0, 9.0, 6.0, 3.0, 2.1, 1.5, 0.9, 0.3, 0.0};
   private static final double[] BBLR = new double[]{20.0, 10.0, 6.0, 4.0, 2.0, 1.4, 1.0, 0.6, 0.2, 0.0};
   private static final double[] INDEX = new double[]{2500000.0, 1250000.0, 360000.0, 120000.0, 20000.0, 4900.0, 1875.0, 450.0, 25.0, 0.0};
   private static final double[] WINS = new double[]{30000.0, 15000.0, 7500.0, 4500.0, 2250.0, 1500.0, 450.0, 300.0, 150.0, 0.0};
   private static final double[] FINALS = new double[]{100000.0, 50000.0, 25000.0, 15000.0, 7500.0, 5000.0, 2500.0, 1000.0, 500.0, 0.0};
   private static final double[] BEDS = new double[]{50000.0, 25000.0, 12500.0, 7500.0, 3750.0, 2500.0, 1250.0, 500.0, 250.0, 0.0};
   private static final double[] STREAK = new double[]{500.0, 250.0, 100.0, 75.0, 50.0, 40.0, 25.0, 15.0, 5.0, 0.0};
   private static final double[] SEEN = new double[]{100.0, 50.0, 30.0, 20.0, 15.0, 10.0, 7.0, 4.0, 2.0, 0.0};
   private static final int[] SCALE = new int[]{11141290, 16733695, 11141120, 16733525, 16753920, 16777045, 43520, 5635925, 16777215, 11184810};
   private static final String[] PRESTIGES = new String[]{
      "c6eabd5",
      "7ffff77",
      "7eeee67",
      "7bbbb37",
      "7aaaa27",
      "7333397",
      "7cccc47",
      "7dddd57",
      "7999917",
      "7555587",
      "87ff778",
      "ffee666",
      "66ffb33",
      "55dd6ee",
      "bbff778",
      "ffaa222",
      "44ccddd",
      "eeff888",
      "aa2266e",
      "bb33991",
      "ee66cc4",
      "992266e",
      "c4774cc",
      "999dcc4",
      "2add552",
      "c4442aa",
      "aaab991",
      "4cccb33",
      "193bbd1",
      "caaa399",
      "5ccc66e",
      "e666dd5",
      "1933b77",
      "0588550",
      "2aee55d",
      "fbbb222",
      "2bee665",
      "fccc919",
      "5c6eeb3",
      "2affaa2",
      "4599910"
   };
   private static final String LOW_PRESTIGES = "7f6b234d95";

   private StatsTable() {
   }

   public static void render(
      int index,
      int index2,
      Scoreboard scoreboard,
      ScoreObjective scoreObjective,
      Collection<NetworkPlayerInfo> collection,
      List<PlayerRow> list,
      StatsTable.Style style
   ) {
      Minecraft minecraft = Minecraft.getMinecraft();
      FontRenderer fontRendererObj2 = minecraft.fontRendererObj;
      HashMap hashMap = new HashMap();

      for (PlayerRow playerRow : list) {
         if (playerRow.uuid() != null) {
            hashMap.put(playerRow.uuid(), playerRow);
         }
      }

      ArrayList arrayList = new ArrayList();

      for (StatsTable.Column column : style.columns()) {
         if (column != StatsTable.Column.HP || scoreObjective != null) {
            arrayList.add(column);
         }
      }

      ArrayList<StatsTable.Row> arrayList2 = new ArrayList<>();

      for (NetworkPlayerInfo networkPlayerInfo : collection) {
         if (networkPlayerInfo.getGameProfile() != null && networkPlayerInfo.getGameProfile().getName() != null) {
            String name2 = networkPlayerInfo.getGameProfile().getName();
            String playerTeam = ScorePlayerTeam.formatPlayerName(networkPlayerInfo.getPlayerTeam(), name2);
            char character = firstColor(playerTeam);
            char character2 = team(character);
            int index3 = character == 0 ? 16777215 : fontRendererObj2.getColorCode(character) & 16777215;
            String text2 = name2;
            if (ModuleManager.nameHider != null && ModuleManager.nameHider.isEnabled()) {
               text2 = NameHider.getTabName(networkPlayerInfo, text2);
            }

            text2 = Denick.tabName(networkPlayerInfo, text2);
            PlayerRow gameProfile = (PlayerRow)hashMap.get(networkPlayerInfo.getGameProfile().getId());
            StatsTable.Cell[] cells2 = new StatsTable.Cell[arrayList.size()];

            for (int i = 0; i < cells2.length; i++) {
               cells2[i] = cell((StatsTable.Column)arrayList.get(i), networkPlayerInfo, gameProfile, scoreboard, scoreObjective, name2);
            }

            arrayList2.add(new StatsTable.Row(networkPlayerInfo, character2, index3, text2, cells2));
         }
      }

      arrayList2.sort((value, value2) -> {
         int index4 = Integer.compare(rank(value), rank(value2));
         return index4 != 0 ? index4 : value.name().toLowerCase(Locale.ROOT).compareTo(value2.name().toLowerCase(Locale.ROOT));
      });
      int index5 = 0;

      for (StatsTable.Row row : (Iterable<StatsTable.Row>) arrayList2) {
         index5 = Math.max(index5, 11 + fontRendererObj2.getStringWidth("§l" + row.team()) + 2 + fontRendererObj2.getStringWidth(row.name()) + 6);
      }

      index5 = Math.max(index5, 11 + fontRendererObj2.getStringWidth("Name") + 6);
      ArrayList<Integer> arrayList3 = new ArrayList<>();

      for (int j = 0; j < arrayList.size(); j++) {
         int index6 = Math.max(((StatsTable.Column)arrayList.get(j)).width, fontRendererObj2.getStringWidth(((StatsTable.Column)arrayList.get(j)).title) + 8);

         for (StatsTable.Row row2 : arrayList2) {
            index6 = Math.max(index6, fontRendererObj2.getStringWidth(row2.cells()[j].text()) + 8);
         }

         arrayList3.add(index6);
      }

      int index7 = index - 12;
      int index8 = 10 + index5;

      for (int k : arrayList3) {
         index8 += k;
      }

      while (index8 > index7 && !arrayList3.isEmpty()) {
         index8 -= arrayList3.remove(arrayList3.size() - 1);
         arrayList.remove(arrayList.size() - 1);
      }

      List<String> list2 = footer(minecraft);
      boolean flag = style.resourceLine() != null && !style.resourceLine().isEmpty();
      int index9 = flag ? 16 : 5;
      int index10 = index9 + 13;
      int index11 = list2.isEmpty() ? 4 : list2.size() * 10 + 6;
      int index12 = Math.max(1, (index2 - 18 - index10 - index11 - 6) / 12);
      int index13 = Math.min(arrayList2.size(), index12);
      int index14 = Math.max(index8, 160);
      int index15 = index10 + index13 * 12 + index11;
      int index16 = Math.max(6, (index - index14) / 2);
      byte byteValue = 18;
      int index17 = Math.max(0, Math.min(255, style.opacity() * 255 / 100));
      Gui.drawRect(index16, byteValue, index16 + index14, byteValue + index15, index17 << 24 | style.color() & 16777215);
      if (flag) {
         fontRendererObj2.drawStringWithShadow(style.resourceLine(), index16 + (index14 - fontRendererObj2.getStringWidth(style.resourceLine())) / 2.0F, byteValue + 4, 16777215);
      }

      int index18 = byteValue + index9;
      fontRendererObj2.drawStringWithShadow("Name", index16 + 5 + 11, index18, 11184810);
      int index19 = index16 + 5 + index5;

      for (int m = 0; m < arrayList.size(); m++) {
         String title2 = ((StatsTable.Column)arrayList.get(m)).title;
         fontRendererObj2.drawStringWithShadow(title2, index19 + ((Integer)arrayList3.get(m) - fontRendererObj2.getStringWidth(title2)) / 2.0F, index18, 11184810);
         index19 += arrayList3.get(m);
      }

      int index20 = byteValue + index10;

      for (int n = 0; n < index13; n++) {
         StatsTable.Row row3 = (StatsTable.Row)arrayList2.get(n);
         int index21 = index16 + 5;
         head(minecraft, row3.info(), index21 + 2, index20);
         String text3 = "§l" + row3.team();
         fontRendererObj2.drawStringWithShadow(text3, index21 + 11, index20, row3.teamColor());
         fontRendererObj2.drawStringWithShadow(row3.name(), index21 + 11 + fontRendererObj2.getStringWidth(text3) + 2, index20, row3.teamColor());
         index19 = index16 + 5 + index5;

         for (int p = 0; p < arrayList.size(); p++) {
            StatsTable.Cell cell2 = row3.cells()[p];
            fontRendererObj2.drawStringWithShadow(cell2.text(), index19 + ((Integer)arrayList3.get(p) - fontRendererObj2.getStringWidth(cell2.text())) / 2.0F, index20, cell2.color());
            index19 += arrayList3.get(p);
         }

         index20 += 12;
      }

      float value3 = byteValue + index10 + index13 * 12 + 4;

      for (String text4 : list2) {
         fontRendererObj2.drawStringWithShadow(text4, index16 + (index14 - fontRendererObj2.getStringWidth(text4)) / 2.0F, value3, 16777215);
         value3 += 10.0F;
      }

      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      GlStateManager.enableBlend();
      GlStateManager.enableTexture2D();
   }

   private static StatsTable.Cell cell(
      StatsTable.Column column, NetworkPlayerInfo networkPlayerInfo, PlayerRow playerRow, Scoreboard scoreboard, ScoreObjective scoreObjective, String text
   ) {
      switch (column) {
         case HP:
            int valueFromObjective = scoreboard.getValueFromObjective(text, scoreObjective).getScorePoints();
            return new StatsTable.Cell(
               Integer.toString(valueFromObjective), valueFromObjective >= 21 ? 170 : (valueFromObjective == 20 ? 43520 : (valueFromObjective >= 10 ? 5635925 : (valueFromObjective >= 5 ? 16755200 : 11141120)))
            );
         case PING:
            int responseTime = networkPlayerInfo.getResponseTime();
            return new StatsTable.Cell(
               Integer.toString(responseTime), code((char)(responseTime <= 100 ? 'a' : (responseTime <= 150 ? '2' : (responseTime <= 200 ? '6' : (responseTime <= 250 ? 'c' : '4')))))
            );
         default:
            LegacyPlayerStats legacyPlayerStats = playerRow == null ? null : playerRow.stats();
            if (legacyPlayerStats == null) {
               return new StatsTable.Cell("-", 5592405);
            } else if (legacyPlayerStats.nicked() && column == StatsTable.Column.STARS) {
               return new StatsTable.Cell("NICK", 16733525);
            } else if (column == StatsTable.Column.INDEX) {
               double amount = number(legacyPlayerStats.column("star"));
               double amount2 = number(legacyPlayerStats.column("fkdr"));
               if (!Double.isNaN(amount) && !Double.isNaN(amount2)) {
                  double amount3 = amount * amount2 * amount2;
                  return new StatsTable.Cell(ratio(amount3), scale(amount3, INDEX));
               } else {
                  return new StatsTable.Cell("-", 5592405);
               }
            } else {
               String text2 = legacyPlayerStats.column(column.key);
               if (column != StatsTable.Column.TAGS) {
                  if (column == StatsTable.Column.SESSION) {
                     return new StatsTable.Cell(text2, session(text2));
                  } else {
                     double amount4 = number(text2);
                     if (Double.isNaN(amount4)) {
                        return new StatsTable.Cell(text2 == null ? "-" : text2, 5592405);
                     } else {
                        return switch (column) {
                           case STARS -> new StatsTable.Cell(prestige((int)amount4), 16777215);
                           case FKDR -> new StatsTable.Cell(
                              ratio(amount4),
                              code(
                                 (char)(amount4 > 1000.0
                                    ? '5'
                                    : (amount4 > 100.0 ? '4' : (amount4 > 10.0 ? 'c' : (amount4 > 5.0 ? '6' : (amount4 > 2.4 ? 'e' : (amount4 > 1.4 ? 'f' : '7'))))))
                              )
                           );
                           case WLR -> new StatsTable.Cell(ratio(amount4), scale(amount4, WLR));
                           case KDR -> new StatsTable.Cell(
                              String.format(Locale.ROOT, "%.2f", amount4),
                              code(
                                 (char)(amount4 > 10.0
                                    ? '5'
                                    : (amount4 > 5.0 ? '4' : (amount4 > 3.5 ? '6' : (amount4 > 2.5 ? 'e' : (amount4 > 1.5 ? '2' : (amount4 > 0.5 ? 'f' : '7'))))))
                              )
                           );
                           case BBLR -> new StatsTable.Cell(ratio(amount4), scale(amount4, BBLR));
                           default -> new StatsTable.Cell(text2, 16777215);
                           case WINS -> new StatsTable.Cell(text2, scale(amount4, WINS));
                           case FINALS -> new StatsTable.Cell(text2, scale(amount4, FINALS));
                           case BEDS -> new StatsTable.Cell(text2, scale(amount4, BEDS));
                           case STREAK -> new StatsTable.Cell(text2, scale(amount4, STREAK));
                           case SEEN -> new StatsTable.Cell(text2, scale(amount4, SEEN));
                        };
                     }
                  }
               } else {
                  return text2 != null && !text2.equals("-") ? new StatsTable.Cell(text2, 16777215) : new StatsTable.Cell("", 16777215);
               }
            }
      }
   }

   public static String prestige(int index) {
      int index2 = Math.max(0, index);
      String text = Integer.toString(index2);
      if (index2 < 1000) {
         char character = "7f6b234d95".charAt(index2 / 100);
         return "§" + character + "[" + text + "✫]";
      }

      String text2 = PRESTIGES[Math.min(PRESTIGES.length - 1, index2 / 100 - 10)];
      String text3 = index2 < 1100 ? "✫" : (index2 < 2100 ? "✪" : (index2 < 3100 ? "⚝" : "✥"));
      StringBuilder stringBuilder = new StringBuilder().append('§').append(text2.charAt(0)).append('[');
      int index3 = text.length() - 4;

      for (int i = 0; i < text.length(); i++) {
         stringBuilder.append('§').append(text2.charAt(1 + Math.max(0, i - index3))).append(text.charAt(i));
      }

      stringBuilder.append('§').append(text2.charAt(5));
      if (index2 >= 2100) {
         stringBuilder.append("§l");
      }

      stringBuilder.append(text3);
      if (index2 >= 2100) {
         stringBuilder.append("§r");
      }

      return stringBuilder.append('§').append(text2.charAt(6)).append(']').toString();
   }

   private static void head(Minecraft minecraft, NetworkPlayerInfo networkPlayerInfo, int index, int index2) {
      if (networkPlayerInfo.getLocationSkin() != null) {
         GlStateManager.enableAlpha();
         GlStateManager.enableBlend();
         GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
         GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
         minecraft.getTextureManager().bindTexture(networkPlayerInfo.getLocationSkin());
         Gui.drawScaledCustomSizeModalRect(index, index2, 8.0F, 8.0F, 8, 8, 8, 8, 64.0F, 64.0F);
         Gui.drawScaledCustomSizeModalRect(index, index2, 40.0F, 8.0F, 8, 8, 8, 8, 64.0F, 64.0F);
      }
   }

   private static List<String> footer(Minecraft minecraft) {
      ArrayList arrayList = new ArrayList();
      if (minecraft.ingameGUI != null && minecraft.ingameGUI.getTabList() != null) {
         IChatComponent footer2 = ((IAccessorGuiPlayerTabOverlay)minecraft.ingameGUI.getTabList()).getFooter();
         if (footer2 == null) {
            return arrayList;
         }

         for (String text : footer2.getFormattedText().split("\n")) {
            if (!text.replace("§r", "").trim().isEmpty()) {
               arrayList.add(text);
            }
         }

         return arrayList;
      } else {
         return arrayList;
      }
   }

   private static int rank(StatsTable.Row row) {
      int index = "RBGYAWPS".indexOf(row.team());
      if (index < 0) {
         return 99;
      } else {
         return row.team() == 83 && row.teamColor() == 11184810 ? index + 1 : index;
      }
   }

   static char team(char character) {
      return switch (character) {
         case '1', '9' -> 'B';
         case '2', 'a' -> 'G';
         case '3', 'b' -> 'A';
         case '4', 'c' -> 'R';
         case '5', 'd' -> 'P';
         case '6', 'e' -> 'Y';
         case '7', '8' -> 'S';
         default -> 'W';
      };
   }

   static char firstColor(String text) {
      for (int i = 0; i + 1 < text.length(); i++) {
         if (text.charAt(i) == 167) {
            char character = Character.toLowerCase(text.charAt(i + 1));
            if (character >= '0' && character <= '9' || character >= 'a' && character <= 'f') {
               return character;
            }
         }
      }

      return '\u0000';
   }

   private static int code(char character) {
      return Minecraft.getMinecraft().fontRendererObj.getColorCode(character) & 16777215;
   }

   static int scale(double amount, double[] amounts) {
      for (int i = 0; i < amounts.length; i++) {
         if (amount >= amounts[i]) {
            return SCALE[i];
         }
      }

      return 11184810;
   }

   static String ratio(double amount) {
      return String.format(Locale.ROOT, amount < 10.0 ? "%.2f" : "%.1f", amount);
   }

   static double number(String text) {
      if (text == null) {
         return Double.NaN;
      }

      String text2 = ResourceTimers.plainLower(text).replace(",", "").trim();

      try {
         return Double.parseDouble(text2);
      } catch (NumberFormatException exception) {
         return Double.NaN;
      }
   }

   static int session(String text) {
      String text2 = ResourceTimers.plainLower(text);
      if (!text2.isEmpty() && !text2.equals("-") && !text2.equals("api") && !text2.equals("offline")) {
         double amount = 0.0;
         Matcher matcher2 = Pattern.compile("(\\d+)(y|mo|d|h|m|s)").matcher(text2);
         boolean flag = false;

         while (matcher2.find()) {
            flag = true;
            double amount2 = Double.parseDouble(matcher2.group(1));

            amount += switch (matcher2.group(2)) {
               case "y" -> amount2 * 8766.0;
               case "mo" -> amount2 * 730.5;
               case "d" -> amount2 * 24.0;
               case "h" -> amount2;
               case "m" -> amount2 / 60.0;
               default -> amount2 / 3600.0;
            };
         }

         if (!flag) {
            return 5592405;
         } else {
            return amount >= 8.0 ? 5635925 : (amount >= 4.0 ? 43520 : (amount >= 2.0 ? 16777045 : (amount >= 1.0 ? 16753920 : (amount >= 0.5 ? 16733525 : 11141120))));
         }
      } else {
         return 5592405;
      }
   }

   private record Cell(String text, int color) {
   }

   public enum Column {
      HP("HP", null, 24),
      STARS("Stars", "star", 40),
      FKDR("FKDR", "fkdr", 36),
      WLR("WLR", "wlr", 34),
      KDR("KDR", "kdr", 34),
      BBLR("BBLR", "bblr", 40),
      INDEX("IDX", null, 42),
      WINS("Wins", "wins", 32),
      FINALS("Finals", "finals", 34),
      BEDS("Beds", "beds", 34),
      STREAK("WS", "winstreaks", 34),
      SEEN("Seen", "encounters", 40),
      SESSION("Session", "session", 48),
      PING("Ping", null, 34),
      TAGS("Tags", "tags", 42);

      final String title;
      final String key;
      final int width;

      Column(String nullxx, String nullxxx, int nullxxxx) {
         this.title = nullxx;
         this.key = nullxxx;
         this.width = nullxxxx;
      }

      public String title() {
         return this.title;
      }
   }

   private record Row(NetworkPlayerInfo info, char team, int teamColor, String name, StatsTable.Cell[] cells) {
   }

   public record Style(List<StatsTable.Column> columns, int opacity, int color, String resourceLine) {
   }
}
