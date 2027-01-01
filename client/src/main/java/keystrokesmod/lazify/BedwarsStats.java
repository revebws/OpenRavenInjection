package keystrokesmod.lazify;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;

record BedwarsStats(
   String username,
   String provider,
   String rank,
   String rankPrefix,
   boolean hasBedwars,
   boolean hasNetworkExperience,
   double networkLevel,
   boolean hasSessionTimestamps,
   long lastLogin,
   long lastLogout,
   long stars,
   long finalKills,
   long finalDeaths,
   long wins,
   long losses,
   long bedsBroken,
   long bedsLost,
   long kills,
   long deaths,
   boolean hasWinstreak,
   long winstreak,
   Map<String, Long> modeWinstreaks
) {
   private static final int[] FIRST_LEVEL_EXPERIENCE = new int[]{500, 1000, 2000, 3500};
   private static final Map<String, String> MODE_PREFIXES = Map.of(
      "solo", "eight_one_", "doubles", "eight_two_", "threes", "four_three_", "fours", "four_four_", "4v4", "two_four_"
   );

   BedwarsStats {
      username = username == null ? "" : username;
      provider = provider == null ? "unavailable" : provider;
      rank = rank == null ? "" : rank;
      rankPrefix = rankPrefix == null ? "" : rankPrefix;
      modeWinstreaks = Collections.unmodifiableMap(new LinkedHashMap<>(modeWinstreaks));
   }

   static BedwarsStats parse(JsonObject response, String provider) {
      JsonObject player = object(response, "player");
      if (player == null) {
         return null;
      }

      JsonObject stats = object(player, "stats");
      JsonObject bedwars = object(stats, "Bedwars");
      JsonObject achievements = object(player, "achievements");
      return fromPlayer(player, bedwars, achievements, provider);
   }

   static BedwarsStats parse(JsonObject response) {
      return parse(response, "hypixel");
   }

   static BedwarsStats fromSession(String username, JsonObject bedwars) {
      return fromPlayer(null, bedwars, null, "bordic-sessions", username);
   }

   BedwarsStats merge(BedwarsStats fallback) {
      if (fallback == null) {
         return this;
      }

      boolean useFallbackBedwars = !this.hasBedwars && fallback.hasBedwars;
      String mergedRank = this.rank.isBlank() ? fallback.rank : this.rank;
      String mergedPrefix = this.rank.isBlank() ? fallback.rankPrefix : this.rankPrefix;
      long mergedStars = useFallbackBedwars ? fallback.stars : this.stars;
      if (this.hasBedwars && fallback.hasBedwars && fallback.stars > this.stars) {
         mergedStars = fallback.stars;
      }

      boolean useFallbackNetwork = !this.hasNetworkExperience && fallback.hasNetworkExperience;
      BedwarsStats bedwars = useFallbackBedwars ? fallback : this;
      boolean hasWs = bedwars.hasWinstreak;
      long ws = bedwars.winstreak;
      LinkedHashMap<String, Long> modes = new LinkedHashMap<>(bedwars.modeWinstreaks);
      String mergedProvider = combineProviders(this.provider, fallback.provider);
      return new BedwarsStats(
         this.username.isBlank() ? fallback.username : this.username,
         mergedProvider,
         mergedRank,
         mergedPrefix,
         this.hasBedwars || fallback.hasBedwars,
         this.hasNetworkExperience || fallback.hasNetworkExperience,
         useFallbackNetwork ? fallback.networkLevel : this.networkLevel,
         this.hasSessionTimestamps,
         this.lastLogin,
         this.lastLogout,
         mergedStars,
         useFallbackBedwars ? fallback.finalKills : this.finalKills,
         useFallbackBedwars ? fallback.finalDeaths : this.finalDeaths,
         useFallbackBedwars ? fallback.wins : this.wins,
         useFallbackBedwars ? fallback.losses : this.losses,
         useFallbackBedwars ? fallback.bedsBroken : this.bedsBroken,
         useFallbackBedwars ? fallback.bedsLost : this.bedsLost,
         useFallbackBedwars ? fallback.kills : this.kills,
         useFallbackBedwars ? fallback.deaths : this.deaths,
         hasWs,
         ws,
         modes
      );
   }

   BedwarsStats withUsername(String name) {
      return name != null && !name.isBlank() && !this.username.equals(name)
         ? new BedwarsStats(
            name,
            this.provider,
            this.rank,
            this.rankPrefix,
            this.hasBedwars,
            this.hasNetworkExperience,
            this.networkLevel,
            this.hasSessionTimestamps,
            this.lastLogin,
            this.lastLogout,
            this.stars,
            this.finalKills,
            this.finalDeaths,
            this.wins,
            this.losses,
            this.bedsBroken,
            this.bedsLost,
            this.kills,
            this.deaths,
            this.hasWinstreak,
            this.winstreak,
            this.modeWinstreaks
         )
         : this;
   }

   BedwarsStats withWinstreakFallback(long overall, Map<String, Long> modeValues) {
      boolean replaceOverall = !this.hasWinstreak || this.winstreak == 0L;
      LinkedHashMap<String, Long> modes = new LinkedHashMap<>(this.modeWinstreaks);
      if (modeValues != null) {
         for (Entry<String, Long> entry : modeValues.entrySet()) {
            if (modes.getOrDefault(entry.getKey(), 0L) == 0L && entry.getValue() > 0L) {
               modes.put(entry.getKey(), entry.getValue());
            }
         }
      }

      return !replaceOverall && modes.equals(this.modeWinstreaks)
         ? this
         : new BedwarsStats(
            this.username,
            combineProviders(this.provider, "bordic-winstreaks"),
            this.rank,
            this.rankPrefix,
            this.hasBedwars,
            this.hasNetworkExperience,
            this.networkLevel,
            this.hasSessionTimestamps,
            this.lastLogin,
            this.lastLogout,
            this.stars,
            this.finalKills,
            this.finalDeaths,
            this.wins,
            this.losses,
            this.bedsBroken,
            this.bedsLost,
            this.kills,
            this.deaths,
            true,
            replaceOverall ? overall : this.winstreak,
            modes
         );
   }

   double fkdr() {
      return ratio(this.finalKills, this.finalDeaths);
   }

   double wlr() {
      return ratio(this.wins, this.losses);
   }

   double bblr() {
      return ratio(this.bedsBroken, this.bedsLost);
   }

   double kdr() {
      return ratio(this.kills, this.deaths);
   }

   static int levelFromExperience(long experience) {
      if (experience <= 0L) {
         return 0;
      }

      long prestiges = experience / 487000L;
      long remainder = experience % 487000L;
      long level = prestiges * 100L;

      for (int threshold : FIRST_LEVEL_EXPERIENCE) {
         if (remainder < threshold) {
            break;
         }

         level++;
         remainder -= threshold;
      }

      return (int)Math.min(2147483647L, level + remainder / 5000L);
   }

   private static BedwarsStats fromPlayer(JsonObject player, JsonObject bedwars, JsonObject achievements, String provider) {
      return fromPlayer(player, bedwars, achievements, provider, null);
   }

   private static BedwarsStats fromPlayer(JsonObject player, JsonObject bedwars, JsonObject achievements, String provider, String fallbackUsername) {
      long experience = number(bedwars, "Experience", number(bedwars, "experience", 0L));
      long stars = number(achievements, "bedwars_level", 0L);
      if (stars <= 0L && experience > 0L) {
         stars = levelFromExperience(experience);
      }

      double networkExperience = decimal(player, "networkExp", 0.0);
      boolean hasNetworkExperience = hasNumber(player, "networkExp");
      double networkLevel = hasNetworkExperience ? networkLevel(networkExperience) : 0.0;
      LinkedHashMap<String, Long> modeWinstreaks = new LinkedHashMap<>();
      if (bedwars != null) {
         for (Entry<String, String> entry : MODE_PREFIXES.entrySet()) {
            String key = entry.getValue() + "winstreak";
            if (hasNumber(bedwars, key)) {
               modeWinstreaks.put(entry.getKey(), number(bedwars, key, 0L));
            }
         }
      }

      boolean hasWinstreak = hasNumber(bedwars, "winstreak");
      return new BedwarsStats(
         player == null ? safe(fallbackUsername) : text(player, "displayname", safe(fallbackUsername)),
         provider,
         player == null ? "" : rank(player),
         player == null ? "" : rankPrefix(player),
         bedwars != null,
         hasNetworkExperience,
         networkLevel,
         hasNumber(player, "firstLogin") || hasNumber(player, "lastLogin") || hasNumber(player, "lastLogout"),
         number(player, "lastLogin", 0L),
         number(player, "lastLogout", 0L),
         stars,
         number(bedwars, "final_kills_bedwars", 0L),
         number(bedwars, "final_deaths_bedwars", 0L),
         number(bedwars, "wins_bedwars", 0L),
         number(bedwars, "losses_bedwars", 0L),
         number(bedwars, "beds_broken_bedwars", 0L),
         number(bedwars, "beds_lost_bedwars", 0L),
         number(bedwars, "kills_bedwars", 0L),
         number(bedwars, "deaths_bedwars", 0L),
         hasWinstreak,
         number(bedwars, "winstreak", 0L),
         modeWinstreaks
      );
   }

   private static String rank(JsonObject player) {
      String prefix = text(player, "prefix", "");
      if (!prefix.isBlank()) {
         String plain = stripFormatting(prefix).trim();
         if (plain.startsWith("[") && plain.endsWith("]") && plain.length() > 2) {
            plain = plain.substring(1, plain.length() - 1).trim();
         }

         if (!plain.isBlank()) {
            return plain;
         }
      }

      String staff = text(player, "rank", "");
      if (!isEmptyRank(staff)) {
         return normalizeRank(staff);
      }

      String monthly = text(player, "monthlyPackageRank", "");
      if (!isEmptyRank(monthly)) {
         return normalizeRank(monthly);
      }

      String packageRank = text(player, "newPackageRank", "");
      if (isEmptyRank(packageRank)) {
         packageRank = text(player, "packageRank", "");
      }

      return isEmptyRank(packageRank) ? "" : normalizeRank(packageRank);
   }

   private static String rankPrefix(JsonObject player) {
      String prefix = text(player, "prefix", "");
      if (!prefix.isBlank()) {
         return prefix.replace('&', '§');
      }

      String rank = rank(player);
      String plus = colorCode(text(player, "rankPlusColor", "RED"));

      return switch (rank) {
         case "VIP" -> "§a[VIP]";
         case "VIP+" -> "§a[VIP§6+§a]";
         case "MVP" -> "§b[MVP]";
         case "MVP+" -> "§b[MVP" + plus + "+§b]";
         case "MVP++" -> "§6[MVP" + colorCode(text(player, "monthlyRankColor", "GOLD")) + "++§6]";
         case "ADMIN", "OWNER" -> "§c[" + rank + "]";
         case "GM", "MOD", "HELPER" -> "§2[" + rank + "]";
         case "YOUTUBE" -> "§c[YT]";
         default -> rank.isBlank() ? "" : "§7[" + rank + "]";
      };
   }

   private static String normalizeRank(String rank) {
      return switch (rank) {
         case "VIP_PLUS" -> "VIP+";
         case "MVP_PLUS" -> "MVP+";
         case "SUPERSTAR" -> "MVP++";
         case "GAME_MASTER" -> "GM";
         case "MODERATOR" -> "MOD";
         case "YOUTUBER" -> "YOUTUBE";
         default -> rank;
      };
   }

   private static boolean isEmptyRank(String rank) {
      return rank == null || rank.isBlank() || rank.equalsIgnoreCase("NONE") || rank.equalsIgnoreCase("NORMAL");
   }

   private static String colorCode(String color) {
      return switch (color.toUpperCase(Locale.ROOT)) {
         case "BLACK" -> "§0";
         case "DARK_BLUE" -> "§1";
         case "DARK_GREEN" -> "§2";
         case "DARK_AQUA" -> "§3";
         case "DARK_RED" -> "§4";
         case "DARK_PURPLE" -> "§5";
         case "GOLD" -> "§6";
         case "GRAY" -> "§7";
         case "DARK_GRAY" -> "§8";
         case "BLUE" -> "§9";
         case "GREEN" -> "§a";
         case "AQUA" -> "§b";
         case "LIGHT_PURPLE" -> "§d";
         case "YELLOW" -> "§e";
         case "WHITE" -> "§f";
         default -> "§c";
      };
   }

   private static String combineProviders(String first, String second) {
      if (first == null || first.isBlank() || first.equals("unavailable")) {
         return second;
      } else {
         return second != null && !second.isBlank() && !first.equals(second) && !first.endsWith("+" + second) ? first + "+" + second : first;
      }
   }

   private static double ratio(long numerator, long denominator) {
      double value = denominator > 0L ? (double)numerator / denominator : numerator;
      return Math.round(value * 100.0) / 100.0;
   }

   private static double networkLevel(double experience) {
      return Math.round((Math.sqrt(experience + 15312.5) - 125.0 / Math.sqrt(2.0)) / (25.0 * Math.sqrt(2.0)) * 100.0) / 100.0;
   }

   private static JsonObject object(JsonObject parent, String key) {
      return parent != null && parent.has(key) && parent.get(key).isJsonObject() ? parent.getAsJsonObject(key) : null;
   }

   private static long number(JsonObject object, String key, long fallback) {
      if (!hasNumber(object, key)) {
         return fallback;
      }

      try {
         return Math.max(0L, object.get(key).getAsLong());
      } catch (RuntimeException ignored) {
         return fallback;
      }
   }

   private static double decimal(JsonObject object, String key, double fallback) {
      if (!hasNumber(object, key)) {
         return fallback;
      }

      try {
         double value = object.get(key).getAsDouble();
         return Double.isFinite(value) ? Math.max(0.0, value) : fallback;
      } catch (RuntimeException ignored) {
         return fallback;
      }
   }

   private static boolean hasNumber(JsonObject object, String key) {
      if (object != null && object.has(key)) {
         JsonElement element = object.get(key);
         if (!element.isJsonPrimitive()) {
            return false;
         }

         try {
            element.getAsDouble();
            return true;
         } catch (RuntimeException ignored) {
            return false;
         }
      } else {
         return false;
      }
   }

   private static String text(JsonObject object, String key, String fallback) {
      if (object != null && object.has(key) && object.get(key).isJsonPrimitive()) {
         try {
            return object.get(key).getAsString();
         } catch (RuntimeException ignored) {
            return fallback;
         }
      } else {
         return fallback;
      }
   }

   private static String stripFormatting(String value) {
      StringBuilder result = new StringBuilder(value.length());

      for (int index = 0; index < value.length(); index++) {
         char current = value.charAt(index);
         if (current == 167 && index + 1 < value.length()) {
            index++;
         } else {
            result.append(current);
         }
      }

      return result.toString();
   }

   private static String safe(String value) {
      return value == null ? "" : value;
   }
}
