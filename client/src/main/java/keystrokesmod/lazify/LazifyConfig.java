package keystrokesmod.lazify;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import keystrokesmod.lazify.LegacySettingCatalog.Option;
import keystrokesmod.lazify.LegacySettingCatalog.ValueType;
import keystrokesmod.lazify.bridge.LazifyPlatform.Minecraft;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

final class LazifyConfig {
   private static final Logger LOGGER = LogManager.getLogger("lazify");
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static final Path FILE = Minecraft.configDir().resolve("lazify.json");
   private final Map<String, Object> settings = new LinkedHashMap<>(LegacySettingCatalog.defaults());
   private volatile long revision;

   synchronized void load() {
      this.reload();
   }

   long revision() {
      return this.revision;
   }

   synchronized void reload() {
      this.revision++;
      this.settings.clear();
      this.settings.putAll(LegacySettingCatalog.defaults());
      if (!Files.exists(FILE)) {
         Path legacyFile = LegacyConfigImporter.find(FILE.getParent());
         if (legacyFile != null) {
            try {
               int imported = LegacyConfigImporter.importFile(legacyFile, this);
               LOGGER.info("Imported {} settings from legacy configuration {}", imported, legacyFile.getFileName());
            } catch (IOException e) {
               LOGGER.warn("Could not import legacy Lazify configuration {}", legacyFile.getFileName());
               return;
            }
         }

         this.save();
      } else {
         try {
            JsonElement parsed = JsonParser.parseString(Files.readString(FILE));
            if (!parsed.isJsonObject()) {
               LOGGER.warn("Could not read {}; keeping safe defaults", FILE);
               return;
            }

            JsonObject json = parsed.getAsJsonObject();

            for (Option option : LegacySettingCatalog.all()) {
               JsonElement value = json.get(option.key());
               if (value != null) {
                  Object safe = decode(option, value);
                  if (safe != null) {
                     this.settings.put(option.key(), safe);
                  }
               }
            }
         } catch (Exception e) {
            LOGGER.warn("Could not read {}; keeping safe defaults", FILE);
         }
      }
   }

   synchronized void save() {
      JsonObject json = new JsonObject();

      for (Option option : LegacySettingCatalog.all()) {
         Object value = this.settings.get(option.key());
         switch (option.type()) {
            case BOOLEAN:
               json.addProperty(option.key(), (Boolean)value);
               break;
            case INTEGER:
               json.addProperty(option.key(), (Integer)value);
               break;
            case DECIMAL:
               json.addProperty(option.key(), (Double)value);
               break;
            case TEXT:
               json.addProperty(option.key(), (String)value);
         }
      }

      Path temporary = FILE.resolveSibling(FILE.getFileName() + ".tmp");

      try {
         Files.createDirectories(FILE.getParent());
         Files.writeString(temporary, GSON.toJson(json) + System.lineSeparator());

         try {
            Files.move(temporary, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
         } catch (IOException atomicMoveUnsupported) {
            Files.move(temporary, FILE, StandardCopyOption.REPLACE_EXISTING);
         }
      } catch (IOException e) {
         LOGGER.warn("Could not save {}", FILE);

         try {
            Files.deleteIfExists(temporary);
         } catch (IOException exception) {
         }
      }
   }

   synchronized boolean getBoolean(String key) {
      return (Boolean)this.value(key, ValueType.BOOLEAN);
   }

   synchronized int getInt(String key) {
      return (Integer)this.value(key, ValueType.INTEGER);
   }

   synchronized double getDouble(String key) {
      return (Double)this.value(key, ValueType.DECIMAL);
   }

   synchronized String getString(String key) {
      return (String)this.value(key, ValueType.TEXT);
   }

   synchronized void setBoolean(String key, boolean value) {
      this.set(key, ValueType.BOOLEAN, value);
   }

   synchronized void setInt(String key, int value) {
      this.set(key, ValueType.INTEGER, value);
   }

   synchronized void setDouble(String key, double value) {
      this.set(key, ValueType.DECIMAL, value);
   }

   synchronized void setString(String key, String value) {
      this.set(key, ValueType.TEXT, value);
   }

   synchronized boolean overlayEnabled() {
      return this.getBoolean("overlayEnabled");
   }

   synchronized void toggleOverlay() {
      this.setBoolean("overlayEnabled", !this.overlayEnabled());
      this.save();
   }

   synchronized String hypixelApiKey() {
      return this.getString("hypixelApiKey");
   }

   synchronized String bordicApiKey() {
      return this.getString("bordicApiKey");
   }

   synchronized String urchinApiKey() {
      return this.getString("urchinApiKey");
   }

   synchronized String seraphApiKey() {
      return this.getString("seraphApiKey");
   }

   synchronized int maxRows() {
      return this.getInt("maxRows");
   }

   Path file() {
      return FILE;
   }

   private Object value(String key, ValueType expected) {
      Option option = option(key);
      if (option.type() != expected) {
         throw new IllegalArgumentException("Setting " + key + " is " + option.type() + ", not " + expected);
      } else {
         return this.settings.get(key);
      }
   }

   private void set(String key, ValueType expected, Object value) {
      Option option = option(key);
      if (option.type() != expected) {
         throw new IllegalArgumentException("Setting " + key + " is " + option.type() + ", not " + expected);
      }

      Object normalized = normalize(option, value);
      Object previous = this.settings.put(key, normalized);
      if (!Objects.equals(previous, normalized)) {
         this.revision++;
      }
   }

   private static Option option(String key) {
      Option option = LegacySettingCatalog.option(key);
      if (option == null) {
         throw new IllegalArgumentException("Unknown setting: " + key);
      } else {
         return option;
      }
   }

   private static Object decode(Option option, JsonElement value) {
      if (!value.isJsonPrimitive()) {
         return null;
      }

      try {
         return switch (option.type()) {
            case BOOLEAN -> value.getAsJsonPrimitive().isBoolean() ? value.getAsBoolean() : null;
            case INTEGER -> value.getAsJsonPrimitive().isNumber() ? normalize(option, value.getAsBigDecimal()) : null;
            case DECIMAL -> value.getAsJsonPrimitive().isNumber() ? normalize(option, value.getAsDouble()) : null;
            case TEXT -> value.getAsJsonPrimitive().isString() ? value.getAsString() : null;
         };
      } catch (RuntimeException ignored) {
         return null;
      }
   }

   private static Object normalize(Option option, Object value) {
      return switch (option.type()) {
         case BOOLEAN -> (Boolean)value;
         case INTEGER -> {
            BigDecimal number = value instanceof BigDecimal decimal ? decimal : BigDecimal.valueOf(((Number)value).longValue());
            BigDecimal min = BigDecimal.valueOf(option.min());
            BigDecimal max = BigDecimal.valueOf(option.max());
            yield number.max(min).min(max).intValue();
         }
         case DECIMAL -> {
            double number = ((Number)value).doubleValue();
            if (!Double.isFinite(number)) {
               number = ((Number)LegacySettingCatalog.defaultValue(option.key())).doubleValue();
            }

            yield Math.max(option.min(), Math.min(option.max(), number));
         }
         case TEXT -> value == null ? "" : ((String)value).trim();
      };
   }
}
