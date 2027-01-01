package keystrokesmod.utility.hypixel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.scoreboard.ScoreObjective;

public final class HypixelSession {
   public static final HypixelSession NONE = new HypixelSession("", Collections.emptyList());
   public final boolean bedwarsPreGame;
   public final boolean bedwarsGame;
   public final boolean doubles;
   public final boolean threes;
   public final boolean fours;
   public final boolean fourVsFour;
   public final boolean megaWalls;
   public final boolean murderMystery;

   private HypixelSession(String text, List<String> list) {
      boolean flag = text.contains("bed wars") || text.contains("bedwars");
      boolean flag2 = text.contains("bed wars practice");
      boolean flag3 = !flag2 && text.contains("bed wars") && contains(list, "level:");
      this.bedwarsPreGame = !flag2 && flag && (contains(list, "waiting...") || contains(list, "starting in"));
      this.bedwarsGame = !flag2 && !flag3 && flag;
      this.doubles = this.bedwarsGame && contains(list, "mode: doubles");
      this.threes = this.bedwarsGame && contains(list, "mode: 3v3v3v3");
      this.fours = this.bedwarsGame && contains(list, "mode: 4v4v4v4");
      this.fourVsFour = this.bedwarsGame && !this.fours && contains(list, "mode: 4v4");
      this.megaWalls = text.contains("mega walls");
      this.murderMystery = text.contains("murder mystery");
   }

   public static HypixelSession of(String text, List<String> list) {
      ArrayList arrayList = new ArrayList();

      for (String text2 : list) {
         arrayList.add(normalize(text2));
      }

      return new HypixelSession(normalize(text), arrayList);
   }

   public static HypixelSession current() {
      Minecraft minecraft = Minecraft.getMinecraft();
      if (minecraft.theWorld != null && minecraft.theWorld.getScoreboard() != null) {
         ScoreObjective objectiveInDisplaySlot = minecraft.theWorld.getScoreboard().getObjectiveInDisplaySlot(1);
         return objectiveInDisplaySlot == null ? NONE : of(objectiveInDisplaySlot.getDisplayName(), Utils.getSidebarLines());
      } else {
         return NONE;
      }
   }

   private static String normalize(String text) {
      return HypixelLocation.plain(text).toLowerCase(Locale.ROOT);
   }

   private static boolean contains(List<String> list, String text) {
      for (String text2 : list) {
         if (text2.contains(text)) {
            return true;
         }
      }

      return false;
   }
}
