package io.github.raveninjection.client.runtime;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;

public final class BedDefenseMaps {
   private static final Map<String, BedDefenseMaps.Direction> DIRECTIONS = load();

   private BedDefenseMaps() {
   }

   private static Map<String, BedDefenseMaps.Direction> load() {
      try (InputStream stream = BedDefenseMaps.class.getResourceAsStream("/assets/raveninjection/bed-defense-maps.json")) {
         if (stream == null) {
            throw new IllegalStateException("Missing bed defense maps");
         }

         JsonObject root = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
         Map<String, BedDefenseMaps.Direction> maps = new HashMap<>();

         for (Entry<String, JsonElement> group : root.entrySet()) {
            for (Entry<String, JsonElement> entries : group.getValue().getAsJsonObject().entrySet()) {
               BedDefenseMaps.Direction direction = entries.getKey().equals("pillow") ? BedDefenseMaps.Direction.PILLOW : BedDefenseMaps.Direction.OPPOSITE;

               for (JsonElement name : entries.getValue().getAsJsonArray()) {
                  BedDefenseMaps.Direction old = maps.put(normalize(name.getAsString()), direction);
                  if (old != null && old != direction) {
                     throw new IllegalStateException("Conflicting bed defense map");
                  }
               }
            }
         }

         return Map.copyOf(maps);
      } catch (IOException exception) {
         throw new IllegalStateException("Could not read bed defense maps", exception);
      }
   }

   public static BedDefenseMaps.Direction direction(String map) {
      return DIRECTIONS.getOrDefault(normalize(map), BedDefenseMaps.Direction.UNKNOWN);
   }

   public static String normalize(String text) {
      if (text == null) {
         return "";
      }

      StringBuilder result = new StringBuilder(text.length());

      for (int i = 0; i < text.length(); i++) {
         char character = text.charAt(i);
         if (character == 167 && i + 1 < text.length()) {
            i++;
         } else if (Character.isLetterOrDigit(character)) {
            result.append(Character.toLowerCase(character));
         }
      }

      String name = result.toString();
      return name.equals("pharaoh") ? "pharoah" : name;
   }

   public static String mapLine(String line) {
      if (line == null) {
         return null;
      }

      String plain = TextSanitizer.scoreboard(line).trim();
      return plain.regionMatches(true, 0, "Map:", 0, 4) ? plain.substring(4).trim() : null;
   }

   public static BedDefenseMaps.Location location(String message) {
      if (message != null && message.length() <= 4096) {
         String text = message.trim();
         if (text.startsWith("{") && text.endsWith("}") && text.contains("\"server\"")) {
            try {
               JsonObject data = new JsonParser().parse(text).getAsJsonObject();
               if (string(data, "server").isEmpty()) {
                  return null;
               }

               boolean bedwars = string(data, "gametype").equalsIgnoreCase("BEDWARS") && string(data, "lobbyname").isEmpty();
               return new BedDefenseMaps.Location(bedwars ? string(data, "map").trim() : "");
            } catch (RuntimeException ignored) {
               return null;
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static String string(JsonObject object, String key) {
      JsonElement value = object.get(key);
      return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : "";
   }

   public static boolean hypixelHost(String address) {
      if (address == null) {
         return false;
      }

      String host = address.toLowerCase(Locale.ROOT).trim();
      int colon = host.indexOf(58);
      if (colon >= 0) {
         host = host.substring(0, colon);
      }

      if (host.endsWith(".")) {
         host = host.substring(0, host.length() - 1);
      }

      return host.equals("hypixel.net") || host.endsWith(".hypixel.net");
   }

   public enum Direction {
      UNKNOWN,
      PILLOW,
      OPPOSITE;
   }

   public record Location(String map) {
   }
}
