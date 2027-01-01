package io.github.raveninjection.client.alt;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.raveninjection.client.alt.MicrosoftAuth.AuthException;
import io.github.raveninjection.client.alt.MicrosoftAuth.BrowserLogin;
import io.github.raveninjection.client.alt.MicrosoftAuth.Progress;
import io.github.raveninjection.client.alt.MicrosoftAuth.Result;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

public final class CookieAuth {
   private static final long MAX_FILE_SIZE = 2097152L;
   private static final List<String> COOKIE_ORDER_JSHP = Arrays.asList(
      "__Host-MSAAUTH",
      "__Host-MSAAUTHP",
      "JSHP",
      "JSH",
      "MSPAuth",
      "MSPBack",
      "MSPProf",
      "MSPRequ",
      "MSPSoftVis",
      "MSPOK",
      "MSPShared",
      "MSPPre",
      "MSPCID",
      "MSPOAuthVis",
      "AMCSecAuth",
      "NAP",
      "ANON",
      "OParams",
      "PPLState",
      "WLSSC",
      "uaid",
      "pres",
      "LOpt"
   );
   private static final List<String> COOKIE_ORDER_JSH = Arrays.asList(
      "__Host-MSAAUTH",
      "__Host-MSAAUTHP",
      "JSH",
      "JSHP",
      "MSPAuth",
      "MSPBack",
      "MSPProf",
      "MSPRequ",
      "MSPSoftVis",
      "MSPOK",
      "MSPShared",
      "MSPPre",
      "MSPCID",
      "MSPOAuthVis",
      "AMCSecAuth",
      "NAP",
      "ANON",
      "OParams",
      "PPLState",
      "WLSSC",
      "uaid",
      "pres",
      "LOpt"
   );
   private static final String OAUTH_URL_SISU = "https://login.live.com/oauth20_authorize.srf?redirect_uri=https://sisu.xboxlive.com/connect/oauth/XboxLive&response_type=token&client_id=000000004420578E&scope=XboxLive.Signin%20XboxLive.offline_access&prompt=none";
   private static final String OAUTH_URL_DESKTOP = "https://login.live.com/oauth20_authorize.srf?client_id=00000000402b5328&redirect_uri=https%3A%2F%2Flogin.live.com%2Foauth20_desktop.srf&response_type=token&scope=service%3A%3Auser.auth.xboxlive.com%3A%3AMBI_SSL&prompt=none";

   private CookieAuth() {
   }

   public static CookieStore parseFile(Path file) throws IOException {
      if (!Files.isRegularFile(file)) {
         throw new IOException("Cookie file could not be read.");
      } else if (Files.size(file) > 2097152L) {
         throw new IOException("Cookie file is too large.");
      } else {
         return parseText(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
      }
   }

   public static CookieStore parseText(String content) throws IOException {
      if (content == null) {
         return new CookieStore();
      }

      String clean = content.replace("\ufeff", "").trim();
      if (clean.isEmpty()) {
         return new CookieStore();
      }

      if (clean.startsWith("[") || clean.startsWith("{")) {
         CookieStore jsonCookies = parseJsonCookies(clean);
         if (!jsonCookies.isEmpty()) {
            return jsonCookies;
         }
      }

      CookieStore netscape = parseNetscapeCookies(clean);
      return !netscape.isEmpty() ? netscape : parseLooseCookies(clean);
   }

   private static CookieStore parseJsonCookies(String content) {
      CookieStore store = new CookieStore();

      try {
         JsonElement root = new JsonParser().parse(content);
         JsonArray array;
         if (root.isJsonArray()) {
            array = root.getAsJsonArray();
         } else {
            if (!root.isJsonObject() || !root.getAsJsonObject().has("cookies")) {
               return store;
            }

            array = root.getAsJsonObject().getAsJsonArray("cookies");
         }

         for (JsonElement element : array) {
            if (element.isJsonObject()) {
               JsonObject obj = element.getAsJsonObject();
               if (obj.has("name") && obj.has("value")) {
                  if (obj.has("expirationDate") && !obj.get("expirationDate").isJsonNull()) {
                     double expiration = obj.get("expirationDate").getAsDouble();
                     if (expiration > 0.0 && expiration < System.currentTimeMillis() / 1000.0) {
                        continue;
                     }
                  }

                  String domain = "";
                  if (obj.has("domain") && !obj.get("domain").isJsonNull()) {
                     domain = obj.get("domain").getAsString();
                  } else if (obj.has("host") && !obj.get("host").isJsonNull()) {
                     domain = obj.get("host").getAsString();
                  }

                  String path = obj.has("path") && !obj.get("path").isJsonNull() ? obj.get("path").getAsString() : "/";
                  String name = obj.get("name").getAsString().trim();
                  String value = obj.get("value").getAsString().trim();
                  boolean secure = !obj.has("secure") || obj.get("secure").isJsonNull() || obj.get("secure").getAsBoolean();
                  if (CookieStore.isRelevantDomain(domain) && !value.isEmpty()) {
                     store.put(domain, path, name, value, secure);
                  }
               }
            }
         }
      } catch (Exception exception) {
      }

      return store;
   }

   private static CookieStore parseNetscapeCookies(String content) {
      CookieStore store = new CookieStore();
      long nowSeconds = System.currentTimeMillis() / 1000L;

      for (String line : content.split("\\r?\\n")) {
         line = line.trim();
         if (!line.isEmpty()) {
            if (line.startsWith("#")) {
               if (!line.startsWith("#HttpOnly_")) {
                  continue;
               }

               line = line.substring("#HttpOnly_".length());
            }

            String[] parts = line.split("\t", 7);
            if (parts.length >= 7) {
               String domain = parts[0].trim();
               String path = parts[2].trim();
               boolean secure = "TRUE".equalsIgnoreCase(parts[3].trim());

               try {
                  long expiry = Long.parseLong(parts[4].trim());
                  if (expiry > 0L && expiry < nowSeconds) {
                     continue;
                  }
               } catch (NumberFormatException exception) {
               }

               String name = parts[5].trim();
               String value = parts[6].trim();
               if (CookieStore.isRelevantDomain(domain) && !value.isEmpty()) {
                  store.put(domain, path, name, value, secure);
               }
            }
         }
      }

      return store;
   }

   private static CookieStore parseLooseCookies(String content) {
      CookieStore store = new CookieStore();
      String normalized = content.replace("\n", "").replace("\r", "");

      for (String segment : normalized.split(";")) {
         segment = segment.trim();
         int equals = segment.indexOf(61);
         if (equals > 0) {
            String name = segment.substring(0, equals).trim();
            String value = segment.substring(equals + 1).trim();
            if (!value.isEmpty()) {
               store.put("", "/", name, value, true);
            }
         }
      }

      if (store.isEmpty()) {
         for (String line : content.split("\\r?\\n")) {
            line = line.trim();
            int equals = line.indexOf(61);
            if (equals > 0) {
               String name = line.substring(0, equals).trim();
               String value = line.substring(equals + 1).trim();
               if (!value.isEmpty()) {
                  store.put("", "/", name, value, true);
               }
            }
         }
      }

      return store;
   }

   public static AltAccount loginWithStoredCookies(String serializedCookies, Progress progress) throws IOException {
      CookieStore store = CookieStore.deserialize(serializedCookies);
      if (store.isEmpty()) {
         throw new AuthException("No saved cookie data for this account.");
      } else {
         return authenticate(store, progress);
      }
   }

   public static AltAccount authenticate(CookieStore store, Progress progress) throws IOException {
      if (store != null && !store.isEmpty()) {
         Exception lastError = null;
         if (store.hasRequiredAuthCookies()) {
            try {
               if (progress != null) {
                  progress.update("Authenticating with Microsoft cookies...");
               }

               String msAccessToken = getMicrosoftAccessToken(store);
               if (msAccessToken != null) {
                  Result result = MicrosoftAuth.completeLegacyFromMicrosoftToken(msAccessToken, store.serialize(), null, progress);
                  return new AltAccount(
                     AccountType.COOKIE, result.name(), result.uuid(), result.accessToken(), store.serialize(), null, 0L, System.currentTimeMillis()
                  );
               }
            } catch (Exception e) {
               lastError = e;
            }
         }

         try {
            if (progress != null) {
               progress.update("Trying minecraft.net session fallback...");
            }

            String mcAccessToken = MinecraftNetAuth.loginForMinecraftToken(store);
            if (mcAccessToken != null) {
               if (progress != null) {
                  progress.update("Loading Minecraft profile...");
               }

               JsonObject profile = MicrosoftAuth.fetchMinecraftProfile(mcAccessToken);
               return new AltAccount(
                  AccountType.COOKIE,
                  profile.get("name").getAsString(),
                  profile.get("id").getAsString(),
                  mcAccessToken,
                  store.serialize(),
                  null,
                  0L,
                  System.currentTimeMillis()
               );
            }
         } catch (Exception e) {
            lastError = e;
         }

         if (store.hasMicrosoftOnlineCookies()) {
            try (BrowserLogin pkce = new BrowserLogin()) {
               if (progress != null) {
                  progress.update("Trying silent Microsoft OAuth...");
               }

               CookieHttpClient client = new CookieHttpClient(store);
               String code = client.followForLocalCallbackCode(pkce.silentUrl, pkce.port, pkce.state, 20);
               if (code != null && !code.isEmpty()) {
                  Result result = pkce.exchangeCode(code, progress);
                  return new AltAccount(
                     AccountType.COOKIE, result.name(), result.uuid(), result.accessToken(), store.serialize(), null, 0L, System.currentTimeMillis()
                  );
               }
            } catch (Exception e) {
               lastError = e;
            }
         }

         if (lastError instanceof IOException) {
            throw (IOException)lastError;
         } else if (lastError != null) {
            throw new AuthException(lastError.getMessage());
         } else if (!store.hasRequiredAuthCookies()) {
            throw new AuthException("Missing auth cookies (__Host-MSAAUTH, JSH, or JSHP).");
         } else {
            throw new AuthException("Failed to authenticate with cookies (cookies may be expired).");
         }
      } else {
         throw new AuthException("No valid Microsoft cookies found.");
      }
   }

   private static String getMicrosoftAccessToken(CookieStore store) throws IOException {
      CookieHttpClient client = new CookieHttpClient(store);
      IOException lastError = null;
      String[] oauthUrls = new String[]{
         "https://login.live.com/oauth20_authorize.srf?redirect_uri=https://sisu.xboxlive.com/connect/oauth/XboxLive&response_type=token&client_id=000000004420578E&scope=XboxLive.Signin%20XboxLive.offline_access&prompt=none",
         "https://login.live.com/oauth20_authorize.srf?client_id=00000000402b5328&redirect_uri=https%3A%2F%2Flogin.live.com%2Foauth20_desktop.srf&response_type=token&scope=service%3A%3Auser.auth.xboxlive.com%3A%3AMBI_SSL&prompt=none"
      };
      List<List<String>> orderings = Arrays.asList(COOKIE_ORDER_JSHP, COOKIE_ORDER_JSH);

      for (String oauthUrl : oauthUrls) {
         for (List<String> ordering : orderings) {
            try {
               String token = client.followOAuthRedirects(oauthUrl, 12, ordering);
               if (token != null) {
                  return token;
               }
            } catch (IOException e) {
               lastError = e;
            }
         }
      }

      if (lastError != null) {
         throw lastError;
      } else {
         return null;
      }
   }
}
