package keystrokesmod.lazify;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;

final class LegacyPlayerStats {
   private static final String UNAVAILABLE = "-";
   private static final String[] COLUMN_KEYS = new String[]{
      "encounters",
      "username",
      "rank",
      "star",
      "fkdr",
      "wlr",
      "bblr",
      "kdr",
      "kills",
      "finals",
      "beds",
      "wins",
      "dailyfkdr",
      "dailywlr",
      "dailystars",
      "dailybblr",
      "dailykdr",
      "weeklyfkdr",
      "weeklywlr",
      "weeklystars",
      "weeklybblr",
      "weeklykdr",
      "monthlyfkdr",
      "monthlywlr",
      "monthlystars",
      "monthlybblr",
      "monthlykdr",
      "winstreaks",
      "tags",
      "urchin",
      "session",
      "netlevel",
      "level",
      "ping"
   };
   private final Map<String, String> columns;
   private final boolean nicked;
   private final String nickReason;
   private final String rankPrefix;
   private final String provider;

   LegacyPlayerStats(Map<String, String> columns, boolean nicked, String nickReason, String rankPrefix, String provider) {
      LinkedHashMap<String, String> copy = new LinkedHashMap<>();

      for (String key : COLUMN_KEYS) {
         copy.put(key, value(columns, key));
      }

      String tag = value(columns, "tags");
      copy.put("tags", tag);
      copy.put("urchin", tag);
      String level = value(columns, "netlevel");
      copy.put("netlevel", level);
      copy.put("level", level);
      this.columns = Collections.unmodifiableMap(copy);
      this.nicked = nicked;
      this.nickReason = nickReason == null ? "" : nickReason;
      this.rankPrefix = rankPrefix == null ? "" : rankPrefix;
      this.provider = provider != null && !provider.isBlank() ? provider : "unavailable";
   }

   static LegacyPlayerStats unavailable(String username, String provider, boolean nicked, String nickReason) {
      LinkedHashMap<String, String> values = unavailableColumns();
      values.put("username", safeUsername(username));
      if (nicked) {
         values.put("rank", "N");
      }

      return new LegacyPlayerStats(values, nicked, nickReason, "", provider);
   }

   static LegacyPlayerStats from(BedwarsStats stats) {
      if (stats == null) {
         return unavailable("", "unavailable", false, "");
      }

      LinkedHashMap<String, String> values = unavailableColumns();
      values.put("username", safeUsername(stats.username()));
      values.put("rank", stats.rank().isBlank() ? "-" : stats.rank());
      if (stats.hasBedwars()) {
         values.put("star", Long.toString(stats.stars()));
         values.put("fkdr", ratio(stats.fkdr()));
         values.put("wlr", ratio(stats.wlr()));
         values.put("bblr", ratio(stats.bblr()));
         values.put("kdr", ratio(stats.kdr()));
         values.put("kills", Long.toString(stats.kills()));
         values.put("finals", Long.toString(stats.finalKills()));
         values.put("beds", Long.toString(stats.bedsBroken()));
         values.put("wins", Long.toString(stats.wins()));
         values.put("winstreaks", stats.hasWinstreak() ? Long.toString(stats.winstreak()) : "-");
      }

      if (stats.hasNetworkExperience() && stats.networkLevel() > 0.0) {
         values.put("netlevel", Long.toString((long)stats.networkLevel()));
         values.put("level", Long.toString((long)stats.networkLevel()));
      }

      if (stats.hasSessionTimestamps()) {
         if (stats.lastLogin() == 0L) {
            values.put("session", "API");
         } else if (stats.lastLogin() - stats.lastLogout() > -10000L) {
            values.put("session", relativeDuration(stats.lastLogin(), System.currentTimeMillis()));
         } else {
            values.put("session", "OFFLINE");
         }
      }

      return new LegacyPlayerStats(values, false, "", stats.rankPrefix(), stats.provider());
   }

   String column(String legacyKey) {
      if (legacyKey == null) {
         return "-";
      }

      String key = legacyKey.toLowerCase(Locale.ROOT);
      if (key.equals("seen")) {
         key = "encounters";
      }

      if (key.equals("netlevel")) {
         key = "level";
      }

      if (key.equals("urchin")) {
         key = "tags";
      }

      return this.columns.getOrDefault(key, "-");
   }

   Map<String, String> columns() {
      return this.columns;
   }

   boolean nicked() {
      return this.nicked;
   }

   String nickReason() {
      return this.nickReason;
   }

   String rankPrefix() {
      return this.rankPrefix;
   }

   String provider() {
      return this.provider;
   }

   LegacyPlayerStats withColumns(Map<String, String> updates) {
      if (updates != null && !updates.isEmpty()) {
         LinkedHashMap<String, String> copy = new LinkedHashMap<>(this.columns);

         for (Entry<String, String> entry : updates.entrySet()) {
            if (entry.getKey() != null) {
               String key = entry.getKey().toLowerCase(Locale.ROOT);
               String value = entry.getValue() == null ? "-" : entry.getValue();
               switch (key) {
                  case "seen":
                     copy.put("encounters", value);
                     break;
                  case "netlevel":
                  case "level":
                     copy.put("netlevel", value);
                     copy.put("level", value);
                     break;
                  case "urchin":
                  case "tags":
                     copy.put("tags", value);
                     copy.put("urchin", value);
                     break;
                  default:
                     if (copy.containsKey(key)) {
                        copy.put(key, value);
                     }
               }
            }
         }

         return new LegacyPlayerStats(copy, this.nicked, this.nickReason, this.rankPrefix, this.provider);
      } else {
         return this;
      }
   }

   private static LinkedHashMap<String, String> unavailableColumns() {
      LinkedHashMap<String, String> values = new LinkedHashMap<>();

      for (String key : COLUMN_KEYS) {
         values.put(key, "-");
      }

      return values;
   }

   private static String value(Map<String, String> values, String key) {
      if (values == null) {
         return "-";
      }

      String value = values.get(key);
      if (value == null && key.equals("tags")) {
         value = values.get("urchin");
      }

      if (value == null && (key.equals("level") || key.equals("netlevel"))) {
         value = values.get("netlevel");
      }

      return value == null ? "-" : value;
   }

   private static String safeUsername(String username) {
      return username != null && !username.isBlank() ? username : "-";
   }

   private static String ratio(double value) {
      String formatted = String.format(Locale.ROOT, "%.2f", value);

      while (formatted.endsWith("0")) {
         formatted = formatted.substring(0, formatted.length() - 1);
      }

      if (formatted.endsWith(".")) {
         formatted = formatted.substring(0, formatted.length() - 1);
      }

      return formatted;
   }

   private static String relativeDuration(long from, long to) {
      long seconds = Math.max(0L, (to - from) / 1000L);
      long original = seconds;
      long years = seconds / 31557600L;
      seconds %= 31557600L;
      long months = seconds / 2629800L;
      seconds %= 2629800L;
      long days = seconds / 86400L;
      seconds %= 86400L;
      long hours = seconds / 3600L;
      seconds %= 3600L;
      long minutes = seconds / 60L;
      long remainingSeconds = seconds % 60L;
      StringBuilder text = new StringBuilder(8);
      int count = 0;
      if (years > 0L && count++ < 2) {
         text.append(years).append('y');
      }

      if (months > 0L && count++ < 2) {
         text.append(months).append("mo");
      }

      if (days > 0L && count++ < 2) {
         text.append(days).append('d');
      }

      if (hours > 0L && count++ < 2) {
         text.append(hours).append('h');
      }

      if (minutes > 0L && count++ < 2) {
         text.append(minutes).append('m');
      }

      if (remainingSeconds > 0L && count < 2 || original == 0L) {
         text.append(remainingSeconds).append('s');
      }

      return text.toString();
   }
}
