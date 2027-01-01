package keystrokesmod.module.impl.minigames.opsec;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import keystrokesmod.lazify.LazifyClient;
import keystrokesmod.utility.NetworkUtils;

public final class QuickBuyStats {
   private static final String MOJANG_URL = "https://api.mojang.com/users/profiles/minecraft/";
   private static final String HYPIXEL_URL = "https://api.hypixel.net/v2/player?uuid=";
   private static final String BORDIC_CACHE_URL = "https://bordic.xyz/api/v2/resources/cache/hypixel?uuid=";
   private static final int TIMEOUT_MS = 10000;
   private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(value -> {
      Thread thread = new Thread(value, "Opsec Quick Buy lookup");
      thread.setDaemon(true);
      return thread;
   });

   private QuickBuyStats() {
   }

   public static CompletableFuture<QuickBuyStats.Result> lookup(String text, UUID uuid) {
      return CompletableFuture.supplyAsync(() -> {
         JsonObject jsonObject = json(get("https://api.mojang.com/users/profiles/minecraft/" + encode(text)));
         if (jsonObject != null && jsonObject.has("id")) {
            String text2 = jsonObject.has("name") ? jsonObject.get("name").getAsString() : text;
            String text3 = jsonObject.get("id").getAsString();
            List list = favourites(text3);
            String text4 = uuid == null ? "" : uuid.toString().replace("-", "");
            List list2 = !QuickBuyLayout.isValid(list) && !text4.isEmpty() && !text4.equalsIgnoreCase(text3) ? favourites(text4) : Collections.emptyList();
            String text5 = list != null || list2 != null && !list2.isEmpty() ? "" : "Stats unavailable";
            return new QuickBuyStats.Result(text2, list, list2, text5);
         } else {
            return new QuickBuyStats.Result(text, null, null, "IGN not found.");
         }
      }, EXECUTOR);
   }

   private static List<String> favourites(String text) {
      String text2 = apiKey();
      if (!text2.isEmpty()) {
         List list = find(json(get("https://api.hypixel.net/v2/player?uuid=" + text + "&key=" + encode(text2))));
         if (list != null) {
            return list;
         }
      }

      return find(json(get("https://bordic.xyz/api/v2/resources/cache/hypixel?uuid=" + text)));
   }

   private static String apiKey() {
      String text = LazifyClient.hypixelApiKey();
      if (text == null || text.trim().isEmpty()) {
         text = NetworkUtils.API_KEY;
      }

      return text == null ? "" : text.trim();
   }

   private static List<String> find(JsonElement jsonElement) {
      if (jsonElement == null) {
         return null;
      }

      if (jsonElement.isJsonObject()) {
         for (Entry entry : jsonElement.getAsJsonObject().entrySet()) {
            if (((String)entry.getKey()).equals("favourites_2") || ((String)entry.getKey()).equals("favorites_2")) {
               List value = items((JsonElement)entry.getValue());
               if (value != null) {
                  return value;
               }
            }
         }

         for (Entry entry2 : jsonElement.getAsJsonObject().entrySet()) {
            List value2 = find((JsonElement)entry2.getValue());
            if (value2 != null) {
               return value2;
            }
         }
      } else if (jsonElement.isJsonArray()) {
         for (JsonElement jsonElement2 : jsonElement.getAsJsonArray()) {
            List list = find(jsonElement2);
            if (list != null) {
               return list;
            }
         }
      }

      return null;
   }

   private static List<String> items(JsonElement jsonElement) {
      if (jsonElement.isJsonPrimitive()) {
         return QuickBuyLayout.parse(jsonElement.getAsString());
      }

      if (!jsonElement.isJsonArray()) {
         return null;
      }

      ArrayList arrayList = new ArrayList();

      for (JsonElement jsonElement2 : jsonElement.getAsJsonArray()) {
         if (jsonElement2.isJsonPrimitive()) {
            arrayList.add(QuickBuyLayout.normalize(jsonElement2.getAsString()));
         }
      }

      return arrayList;
   }

   private static JsonObject json(String text) {
      if (text != null && !text.isEmpty()) {
         try {
            JsonElement jsonElement = new JsonParser().parse(text);
            return jsonElement.isJsonObject() ? jsonElement.getAsJsonObject() : null;
         } catch (Exception exception) {
            return null;
         }
      } else {
         return null;
      }
   }

   private static String get(String text) {
      HttpURLConnection httpURLConnection = null;

      try {
         httpURLConnection = (HttpURLConnection)new URL(text).openConnection();
         httpURLConnection.setConnectTimeout(10000);
         httpURLConnection.setReadTimeout(10000);
         httpURLConnection.setRequestProperty(
            "User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
         );
         if (httpURLConnection.getResponseCode() != 200) {
            return null;
         }

         try (InputStream inputStream = httpURLConnection.getInputStream()) {
            ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            byte[] byteValues = new byte[8192];

            int index;
            while ((index = inputStream.read(byteValues)) != -1) {
               byteArrayOutputStream.write(byteValues, 0, index);
            }

            return new String(byteArrayOutputStream.toByteArray(), StandardCharsets.UTF_8);
         }
      } catch (Exception exception) {
         return null;
      } finally {
         if (httpURLConnection != null) {
            httpURLConnection.disconnect();
         }
      }
   }

   private static String encode(String text) {
      try {
         return URLEncoder.encode(text, "UTF-8");
      } catch (Exception exception) {
         return text;
      }
   }

   public static final class Result {
      public final String name;
      public final List<String> source;
      public final List<String> fallback;
      public final String failure;

      Result(String text, List<String> list, List<String> list2, String text2) {
         this.name = text;
         this.source = QuickBuyLayout.copy(list);
         this.fallback = QuickBuyLayout.copy(list2);
         this.failure = text2;
      }
   }
}
