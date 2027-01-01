package io.github.raveninjection.client.protocol;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Reader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

final class ViaProxyDownloader {
   private static final String LATEST = "https://api.github.com/repos/ViaVersion/ViaProxy/releases/latest";
   private static final String AGENT = "RavenInjection";

   private ViaProxyDownloader() {
   }

   static Path download(Path directory, boolean java8) throws IOException {
      HttpURLConnection api = open("https://api.github.com/repos/ViaVersion/ViaProxy/releases/latest");
      api.setRequestProperty("Accept", "application/vnd.github+json");

      JsonObject release;
      try (Reader reader = new InputStreamReader(read(api), StandardCharsets.UTF_8)) {
         release = new JsonParser().parse(reader).getAsJsonObject();
      } finally {
         api.disconnect();
      }

      JsonObject asset = pick(release.getAsJsonArray("assets"), java8);
      if (asset == null) {
         throw new IOException("No ViaProxy jar found in the latest release.");
      }

      String name = asset.get("name").getAsString();
      if (!name.contains("/") && !name.contains("\\") && !name.contains("..")) {
         Path target = directory.resolve(name);
         Path partial = directory.resolve(name + ".part");
         HttpURLConnection file = open(asset.get("browser_download_url").getAsString());

         try (
            InputStream in = read(file);
            OutputStream out = Files.newOutputStream(partial);
         ) {
            byte[] buffer = new byte[65536];

            int count;
            while ((count = in.read(buffer)) != -1) {
               out.write(buffer, 0, count);
            }
         } catch (IOException failure) {
            Files.deleteIfExists(partial);
            throw failure;
         } finally {
            file.disconnect();
         }

         long expected = asset.has("size") ? asset.get("size").getAsLong() : -1L;
         if (expected > 0L && Files.size(partial) != expected) {
            Files.deleteIfExists(partial);
            throw new IOException("ViaProxy download was incomplete.");
         } else {
            Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING);
            return target.toAbsolutePath();
         }
      } else {
         throw new IOException("Unexpected asset name: " + name);
      }
   }

   private static JsonObject pick(JsonArray assets, boolean java8) {
      if (assets == null) {
         return null;
      }

      JsonObject fallback = null;

      for (JsonElement element : assets) {
         JsonObject asset = element.getAsJsonObject();
         String name = asset.get("name").getAsString().toLowerCase(Locale.ROOT);
         if (name.startsWith("viaproxy") && name.endsWith(".jar") && !name.contains("sources")) {
            if (name.contains("java8") == java8) {
               return asset;
            }

            if (fallback == null) {
               fallback = asset;
            }
         }
      }

      return fallback;
   }

   private static HttpURLConnection open(String url) throws IOException {
      HttpURLConnection connection = (HttpURLConnection)new URL(url).openConnection();
      connection.setRequestProperty("User-Agent", "RavenInjection");
      connection.setConnectTimeout(10000);
      connection.setReadTimeout(30000);
      connection.setInstanceFollowRedirects(true);
      return connection;
   }

   private static InputStream read(HttpURLConnection connection) throws IOException {
      int code = connection.getResponseCode();
      if (code / 100 != 2) {
         throw new IOException("ViaProxy download failed (HTTP " + code + ") from " + connection.getURL().getHost());
      } else {
         return connection.getInputStream();
      }
   }
}
