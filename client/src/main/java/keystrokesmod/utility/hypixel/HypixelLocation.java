package keystrokesmod.utility.hypixel;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class HypixelLocation {
   private static final Pattern COLORS = Pattern.compile("(?i)§[0-9a-fk-or]");
   private static final Pattern PLAY = Pattern.compile("/play [A-Za-z0-9_]{1,64}");
   public final String server;
   public final String gametype;
   public final String lobbyname;
   public final String mode;
   public final String map;

   public HypixelLocation(String text, String text2, String text3, String text4, String text5) {
      this.server = text;
      this.gametype = text2;
      this.lobbyname = text3;
      this.mode = text4;
      this.map = text5;
   }

   public static String plain(String text) {
      return text == null ? "" : COLORS.matcher(text).replaceAll("").trim();
   }

   public static boolean looksLikeLocraw(String text) {
      String text2 = plain(text);
      return text2.startsWith("{") && text2.endsWith("}") && text2.contains("\"server\"");
   }

   public static HypixelLocation parse(String text) {
      String text2 = plain(text);
      if (text2.startsWith("{") && text2.endsWith("}")) {
         try {
            JsonObject jsonObject = new JsonParser().parse(text2).getAsJsonObject();
            return !jsonObject.has("server")
               ? null
               : new HypixelLocation(read(jsonObject, "server"), read(jsonObject, "gametype"), read(jsonObject, "lobbyname"), read(jsonObject, "mode"), read(jsonObject, "map"));
         } catch (Exception exception) {
            return null;
         }
      } else {
         return null;
      }
   }

   public boolean isBedwarsGame() {
      return (this.lobbyname == null || this.lobbyname.isEmpty()) && this.mode != null && this.map != null && "BEDWARS".equalsIgnoreCase(this.gametype);
   }

   public String playCommand() {
      if (this.mode == null) {
         return null;
      }

      String text = "/play " + this.mode;
      return PLAY.matcher(text).matches() ? text : null;
   }

   public static boolean mapMatches(List<String> list, String text) {
      if (list != null && text != null && !text.isEmpty()) {
         String text2 = text.toLowerCase(Locale.ROOT);

         for (String text3 : list) {
            for (String text4 : text3.split("[,;\\r\\n]+")) {
               String text5 = text4.trim().toLowerCase(Locale.ROOT);
               if (!text5.isEmpty()) {
                  StringBuilder stringBuilder = new StringBuilder();
                  String[] texts = text5.split("\\*", -1);

                  for (int i = 0; i < texts.length; i++) {
                     if (i > 0) {
                        stringBuilder.append(".*");
                     }

                     stringBuilder.append(Pattern.quote(texts[i]));
                  }

                  if (text2.matches(stringBuilder.toString())) {
                     return true;
                  }
               }
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private static String read(JsonObject jsonObject, String text) {
      JsonElement jsonElement = jsonObject.get(text);
      if (jsonElement != null && !jsonElement.isJsonNull() && jsonElement.isJsonPrimitive()) {
         String asString = jsonElement.getAsString();
         return asString != null && !asString.isEmpty() ? asString : null;
      } else {
         return null;
      }
   }
}
