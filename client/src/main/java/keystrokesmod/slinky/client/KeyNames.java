package keystrokesmod.slinky.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import keystrokesmod.slinky.inject.Platform;

public final class KeyNames {
   private static final List<String> NAMES = read();

   private static List<String> read() {
      List<String> names = new ArrayList<>();

      try (InputStreamReader reader = new InputStreamReader(Platform.resource("/assets/slinkysemantic/KeyNames.json"), StandardCharsets.UTF_8)) {
         for (JsonElement entry : new JsonParser().parse(reader).getAsJsonArray()) {
            names.add(entry.getAsString());
         }

         return names;
      } catch (IOException error) {
         throw new IllegalStateException(error);
      }
   }

   public static String displayName(int key) {
      return key >= 0 && key < NAMES.size() ? NAMES.get(key) : "None";
   }

   public static int toNative(int key) {
      return key >= 1000 && key < 1005 ? NativeKeyMap.mouseId(key - 1000) : NativeKeyMap.keyboardId(key);
   }

   public static int toGame(int key) {
      int value = NativeKeyMap.gameCode(key);
      return value < 0 ? value + 1100 : value;
   }

   private KeyNames() {
   }
}
