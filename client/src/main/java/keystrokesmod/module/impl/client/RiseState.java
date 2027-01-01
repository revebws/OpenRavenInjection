package keystrokesmod.module.impl.client;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.raveninjection.client.runtime.ClientPaths;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Map.Entry;
import org.apache.logging.log4j.LogManager;

final class RiseState {
   private static final Path DIRECTORY = ClientPaths.root();
   private static final Path FILE = DIRECTORY.resolve("rise.json");
   private static final Map<String, String> values = new LinkedHashMap<>();
   private static boolean loaded;
   private static boolean dirty;
   private static long saveAfter;

   private RiseState() {
   }

   static synchronized String get(String key) {
      load();
      return values.get(key);
   }

   static synchronized boolean set(String key, String value) {
      load();
      if (!Objects.equals(values.put(key, value), value)) {
         dirty = true;
         saveAfter = System.currentTimeMillis() + 1000L;
      }

      return true;
   }

   private static void load() {
      if (!loaded) {
         loaded = true;

         try {
            Path legacy = DIRECTORY.resolve("script_config.txt");
            if (Files.isRegularFile(legacy)) {
               for (String line : Files.readAllLines(legacy, StandardCharsets.UTF_8)) {
                  int separator = line.indexOf(": ");
                  if (separator > 0 && line.startsWith("rise_")) {
                     values.put(line.substring(0, separator), line.substring(separator + 2));
                  }
               }
            }

            if (Files.isRegularFile(FILE)) {
               JsonObject json = new JsonParser().parse(Files.readString(FILE)).getAsJsonObject();

               for (Entry<String, JsonElement> entry : json.entrySet()) {
                  values.put(entry.getKey(), entry.getValue().getAsString());
               }
            }
         } catch (Exception error) {
            LogManager.getLogger("RavenInjection").warn("Could not load Rise presentation state", error);
         }
      }
   }

   static synchronized void tick() {
      if (dirty && System.currentTimeMillis() >= saveAfter) {
         flush();
      }
   }

   static synchronized void flush() {
      if (dirty) {
         try {
            Files.createDirectories(DIRECTORY);
            Path pending = DIRECTORY.resolve("rise.json.tmp");
            Files.writeString(pending, new Gson().toJson(values), StandardCharsets.UTF_8);
            Files.move(pending, FILE, StandardCopyOption.REPLACE_EXISTING);
            dirty = false;
         } catch (Exception error) {
            saveAfter = System.currentTimeMillis() + 5000L;
            LogManager.getLogger("RavenInjection").warn("Could not save Rise presentation state", error);
         }
      }
   }
}
