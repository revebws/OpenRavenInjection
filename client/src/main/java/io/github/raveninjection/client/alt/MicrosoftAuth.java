package io.github.raveninjection.client.alt;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.util.Session;

public final class MicrosoftAuth {
   public static final String PKCE_CLIENT = "8112e52c-0e69-4db2-8988-a49b528d4e4b";
   public static final String KSYZ_CLIENT = "42a60a84-599d-44b2-a7c6-b00cdef1d6a2";
   public static final String LEGACY_CLIENT = "00000000402b5328";
   private static final String AUTHORIZE = "https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize";
   private static final String TOKEN = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token";
   private static final String LEGACY_TOKEN = "https://login.live.com/oauth20_token.srf";
   private static final String KSYZ_REDIRECT = "http://localhost:25575/callback";
   private static final String SCOPE = "XboxLive.signin offline_access";
   private static final String LEGACY_SCOPE = "service::user.auth.xboxlive.com::MBI_SSL";
   private static final SecureRandom RANDOM = new SecureRandom();

   private MicrosoftAuth() {
   }

   public static MicrosoftAuth.Result refresh(String refreshToken, String clientId, MicrosoftAuth.Progress progress) throws IOException {
      if (progress != null) {
         progress.update("Refreshing Microsoft session...");
      }

      String client = clientId != null && !clientId.isEmpty() ? clientId : "8112e52c-0e69-4db2-8988-a49b528d4e4b";

      try {
         return executeRefresh(refreshToken, client, progress);
      } catch (MicrosoftAuth.AuthException failure) {
         if (clientId == null || clientId.isEmpty()) {
            String msg = failure.getMessage() == null ? "" : failure.getMessage().toLowerCase(Locale.ROOT);
            if (msg.contains("different app") || msg.contains("invalid or expired")) {
               return executeRefresh(refreshToken, "42a60a84-599d-44b2-a7c6-b00cdef1d6a2", progress);
            }
         }

         throw failure;
      }
   }

   private static MicrosoftAuth.Result executeRefresh(String refreshToken, String client, MicrosoftAuth.Progress progress) throws IOException {
      boolean legacy = isLegacyClient(client);
      String endpoint = legacy ? "https://login.live.com/oauth20_token.srf" : "https://login.microsoftonline.com/consumers/oauth2/v2.0/token";
      String payload;
      if ("42a60a84-599d-44b2-a7c6-b00cdef1d6a2".equalsIgnoreCase(client)) {
         payload = form("client_id", client, "grant_type", "refresh_token", "refresh_token", refreshToken, "redirect_uri", "http://localhost:25575/callback");
         endpoint = "https://login.live.com/oauth20_token.srf";
      } else {
         payload = form(
            "client_id",
            client,
            "grant_type",
            "refresh_token",
            "refresh_token",
            refreshToken,
            "scope",
            legacy ? "service::user.auth.xboxlive.com::MBI_SSL" : "XboxLive.signin offline_access"
         );
      }

      JsonObject tokens = post(endpoint, payload, "application/x-www-form-urlencoded", null);
      String nextRefresh = optionalString(tokens, "refresh_token");
      String effectiveRefresh = nextRefresh != null && !nextRefresh.isEmpty() ? nextRefresh : refreshToken;
      String msAccess = string(tokens, "access_token");
      return legacy
         ? completeLegacyFromMicrosoftToken(msAccess, effectiveRefresh, client, progress)
         : completeFromMicrosoftToken(msAccess, effectiveRefresh, client, "d=", progress);
   }

   public static MicrosoftAuth.Result completeLegacyFromMicrosoftToken(
      String msAccessToken, String refreshToken, String clientId, MicrosoftAuth.Progress progress
   ) throws IOException {
      IOException last = null;

      for (String prefix : new String[]{"t=", "d="}) {
         try {
            return completeFromMicrosoftToken(msAccessToken, refreshToken, clientId, prefix, progress);
         } catch (IOException failure) {
            last = failure;
         }
      }

      throw last != null ? last : new MicrosoftAuth.AuthException("Xbox Live sign-in failed.");
   }

   public static MicrosoftAuth.Result completeFromMicrosoftToken(
      String msAccessToken, String refreshToken, String clientId, String rpsPrefix, MicrosoftAuth.Progress progress
   ) throws IOException {
      if (progress != null) {
         progress.update("Signing in to Xbox Live...");
      }

      MicrosoftAuth.XboxToken xbox = authenticateXboxLive(msAccessToken, rpsPrefix);
      if (progress != null) {
         progress.update("Authorizing Xbox Live...");
      }

      String xstsToken = authenticateXsts(xbox.token);
      if (progress != null) {
         progress.update("Signing in to Minecraft...");
      }

      String mcAccess = loginMinecraftWithXbox(xbox.userHash, xstsToken);
      if (progress != null) {
         progress.update("Loading Minecraft profile...");
      }

      JsonObject profile = fetchMinecraftProfile(mcAccess);
      return new MicrosoftAuth.Result(string(profile, "name"), string(profile, "id"), mcAccess, refreshToken, clientId);
   }

   public static MicrosoftAuth.XboxToken authenticateXboxLive(String msAccessToken, String rpsPrefix) throws IOException {
      JsonObject xblProperties = new JsonObject();
      xblProperties.addProperty("AuthMethod", "RPS");
      xblProperties.addProperty("SiteName", "user.auth.xboxlive.com");
      xblProperties.addProperty("RpsTicket", (rpsPrefix == null ? "" : rpsPrefix) + msAccessToken);
      JsonObject xblRequest = new JsonObject();
      xblRequest.add("Properties", xblProperties);
      xblRequest.addProperty("RelyingParty", "http://auth.xboxlive.com");
      xblRequest.addProperty("TokenType", "JWT");
      JsonObject xbl = post("https://user.auth.xboxlive.com/user/authenticate", xblRequest.toString(), "application/json", null);
      String userHash = xbl.getAsJsonObject("DisplayClaims").getAsJsonArray("xui").get(0).getAsJsonObject().get("uhs").getAsString();
      return new MicrosoftAuth.XboxToken(string(xbl, "Token"), userHash);
   }

   public static String authenticateXsts(String xblToken) throws IOException {
      JsonArray userTokens = new JsonArray();
      userTokens.add(new JsonPrimitive(xblToken));
      JsonObject xstsProperties = new JsonObject();
      xstsProperties.addProperty("SandboxId", "RETAIL");
      xstsProperties.add("UserTokens", userTokens);
      JsonObject xstsRequest = new JsonObject();
      xstsRequest.add("Properties", xstsProperties);
      xstsRequest.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
      xstsRequest.addProperty("TokenType", "JWT");
      JsonObject xsts = post("https://xsts.auth.xboxlive.com/xsts/authorize", xstsRequest.toString(), "application/json", null);
      return string(xsts, "Token");
   }

   public static String loginMinecraftWithXbox(String userHash, String xstsToken) throws IOException {
      JsonObject login = new JsonObject();
      login.addProperty("identityToken", "XBL3.0 x=" + userHash + ";" + xstsToken);
      login.addProperty("ensureLegacyEnabled", true);
      JsonObject minecraft = post("https://api.minecraftservices.com/authentication/login_with_xbox", login.toString(), "application/json", null);
      return string(minecraft, "access_token");
   }

   public static JsonObject fetchMinecraftProfile(String mcAccessToken) throws IOException {
      return request("https://api.minecraftservices.com/minecraft/profile", "GET", null, null, mcAccessToken);
   }

   public static MicrosoftAuth.AccessTokenCheck checkAccessToken(String mcToken) {
      if (mcToken != null && !mcToken.trim().isEmpty()) {
         try {
            HttpURLConnection connection = AltSsl.openConnection(new URL("https://api.minecraftservices.com/minecraft/profile"));
            connection.setRequestMethod("GET");
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Authorization", "Bearer " + mcToken);
            int status = connection.getResponseCode();
            InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String body = stream == null ? "" : read(stream);
            if (status == 401 || status == 403) {
               return MicrosoftAuth.AccessTokenCheck.expired("Minecraft access token expired or was revoked.");
            }

            if (status == 404) {
               return MicrosoftAuth.AccessTokenCheck.expired("This account does not own Minecraft Java Edition.");
            }

            if (status == 200) {
               JsonObject json = new JsonParser().parse(body).getAsJsonObject();
               if (json.has("error")) {
                  String error = optionalString(json, "error");
                  String detail = optionalString(json, "errorMessage");
                  return isTokenExpiredError(error)
                     ? MicrosoftAuth.AccessTokenCheck.expired(detail != null ? detail : error)
                     : MicrosoftAuth.AccessTokenCheck.transientFailure(detail != null ? error + ": " + detail : error);
               } else {
                  String name = optionalString(json, "name");
                  String id = optionalString(json, "id");
                  return name != null && !name.isEmpty() && id != null && !id.isEmpty()
                     ? MicrosoftAuth.AccessTokenCheck.valid(new Session(name, AltAccount.normalizeUuid(id), mcToken, "mojang"))
                     : MicrosoftAuth.AccessTokenCheck.transientFailure("Minecraft profile was incomplete.");
               }
            } else {
               if (!body.trim().isEmpty() && body.trim().startsWith("{")) {
                  try {
                     JsonObject json = new JsonParser().parse(body).getAsJsonObject();
                     String error = optionalString(json, "error");
                     if (isTokenExpiredError(error)) {
                        return MicrosoftAuth.AccessTokenCheck.expired(optionalString(json, "errorMessage"));
                     }
                  } catch (RuntimeException exception) {
                  }
               }

               return MicrosoftAuth.AccessTokenCheck.transientFailure("HTTP " + status + " checking Minecraft profile.");
            }
         } catch (IOException failure) {
            String msg = failure.getMessage();
            return MicrosoftAuth.AccessTokenCheck.transientFailure(msg != null && !msg.isEmpty() ? msg : failure.getClass().getSimpleName());
         }
      } else {
         return MicrosoftAuth.AccessTokenCheck.expired("Minecraft access token is empty.");
      }
   }

   public static Session createDirectSession(String accessToken, String username, String uuid) {
      if (accessToken != null && !accessToken.trim().isEmpty() && username != null && !username.trim().isEmpty() && uuid != null && !uuid.trim().isEmpty()) {
         return new Session(username.trim(), AltAccount.normalizeUuid(uuid.trim()), accessToken.trim(), "mojang");
      } else {
         throw new IllegalArgumentException("Access token, username, and UUID cannot be empty.");
      }
   }

   private static boolean isTokenExpiredError(String error) {
      if (error != null && !error.isEmpty()) {
         String normalized = error.toLowerCase(Locale.ROOT);
         return normalized.contains("unauthorized") || normalized.contains("invalid") || normalized.contains("expired") || normalized.contains("forbidden");
      } else {
         return false;
      }
   }

   public static boolean isLegacyClient(String clientId) {
      if (clientId != null && clientId.length() == 16) {
         for (int i = 0; i < clientId.length(); i++) {
            if (Character.digit(clientId.charAt(i), 16) < 0) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   public static JsonObject post(String url, String body, String type, String bearer) throws IOException {
      return request(url, "POST", body, type, bearer);
   }

   public static JsonObject request(String url, String method, String body, String type, String bearer) throws IOException {
      HttpURLConnection connection = AltSsl.openConnection(new URL(url));
      connection.setRequestMethod(method);
      connection.setConnectTimeout(15000);
      connection.setReadTimeout(20000);
      connection.setRequestProperty("Accept", "application/json");
      if (bearer != null) {
         connection.setRequestProperty("Authorization", "Bearer " + bearer);
      }

      if (body != null) {
         connection.setDoOutput(true);
         connection.setRequestProperty("Content-Type", type);

         try (OutputStream output = connection.getOutputStream()) {
            output.write(body.getBytes(StandardCharsets.UTF_8));
         }
      }

      int status = connection.getResponseCode();
      InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
      String text = stream == null ? "" : read(stream);
      JsonObject json = null;

      try {
         JsonElement parsed = text.isEmpty() ? null : new JsonParser().parse(text);
         if (parsed != null && parsed.isJsonObject()) {
            json = parsed.getAsJsonObject();
         }
      } catch (RuntimeException exception) {
      }

      if (status >= 400) {
         throw failure(url, status, json);
      } else if (json == null) {
         throw new MicrosoftAuth.AuthException("Unexpected response from " + new URL(url).getHost() + ".");
      } else {
         return json;
      }
   }

   private static MicrosoftAuth.AuthException failure(String url, int status, JsonObject json) {
      if (url.contains("xsts.auth.xboxlive.com") && json != null && json.has("XErr")) {
         long code = json.get("XErr").getAsLong();
         if (code == 2148916233L) {
            return new MicrosoftAuth.AuthException("This Microsoft account has no Xbox profile. Sign in once at minecraft.net.");
         } else if (code == 2148916235L) {
            return new MicrosoftAuth.AuthException("Xbox Live is not available in this account's region.");
         } else if (code == 2148916236L || code == 2148916237L) {
            return new MicrosoftAuth.AuthException("This account needs adult verification on Xbox.com.");
         } else {
            return code == 2148916238L
               ? new MicrosoftAuth.AuthException("This is a child account. Add it to a Microsoft family first.")
               : new MicrosoftAuth.AuthException("Xbox Live refused the sign-in (" + code + ").");
         }
      } else {
         if (url.endsWith("/minecraft/profile") && status == 404) {
            return new MicrosoftAuth.AuthException("This account does not own Minecraft Java Edition.");
         }

         if ((url.equals("https://login.microsoftonline.com/consumers/oauth2/v2.0/token") || url.equals("https://login.live.com/oauth20_token.srf"))
            && json != null
            && json.has("error")) {
            String error = json.get("error").getAsString();
            if (error.equals("invalid_grant")) {
               return new MicrosoftAuth.AuthException("This Microsoft token is invalid or expired. Add a new one or sign in with Microsoft.");
            } else {
               return !error.equals("invalid_client") && !error.equals("unauthorized_client")
                  ? new MicrosoftAuth.AuthException("Microsoft sign-in failed: " + error)
                  : new MicrosoftAuth.AuthException("This token was issued for a different app. Sign in with Microsoft instead.");
            }
         } else {
            return status == 429
               ? new MicrosoftAuth.AuthException("Too many sign-in attempts. Wait a moment and try again.")
               : new MicrosoftAuth.AuthException("Sign-in failed at " + host(url) + " (HTTP " + status + ").");
         }
      }
   }

   private static String host(String url) {
      try {
         return new URL(url).getHost();
      } catch (IOException invalid) {
         return url;
      }
   }

   private static String string(JsonObject json, String key) throws MicrosoftAuth.AuthException {
      String value = optionalString(json, key);
      if (value != null && !value.isEmpty()) {
         return value;
      } else {
         throw new MicrosoftAuth.AuthException("The sign-in response is missing " + key + ".");
      }
   }

   private static String optionalString(JsonObject json, String key) {
      if (json == null) {
         return null;
      }

      JsonElement value = json.get(key);
      return value != null && !value.isJsonNull() ? value.getAsString() : null;
   }

   private static String read(InputStream stream) throws IOException {
      try (InputStream input = stream) {
         ByteArrayOutputStream output = new ByteArrayOutputStream();
         byte[] buffer = new byte[8192];

         int count;
         while ((count = input.read(buffer)) > 0) {
            output.write(buffer, 0, count);
         }

         return new String(output.toByteArray(), StandardCharsets.UTF_8);
      }
   }

   private static void respond(Socket socket, int status, String message) throws IOException {
      String page = "<!doctype html><html><head><meta charset=\"utf-8\"><title>Raven</title><style>body{margin:0;height:100vh;display:flex;align-items:center;justify-content:center;background:#151515;color:#f5f4f5;font:16px system-ui,sans-serif}</style></head><body><p>"
         + message.replace("&", "&amp;").replace("<", "&lt;")
         + "</p></body></html>";
      byte[] body = page.getBytes(StandardCharsets.UTF_8);
      String reason = status == 200 ? "OK" : (status == 404 ? "Not Found" : "Bad Request");
      OutputStream output = socket.getOutputStream();
      output.write(
         ("HTTP/1.1 "
               + status
               + " "
               + reason
               + "\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: "
               + body.length
               + "\r\nConnection: close\r\n\r\n")
            .getBytes(StandardCharsets.ISO_8859_1)
      );
      output.write(body);
      output.flush();
   }

   public static Map<String, String> query(String text) {
      Map<String, String> values = new HashMap<>();

      for (String pair : text.split("&")) {
         if (!pair.isEmpty()) {
            int split = pair.indexOf(61);

            try {
               values.put(
                  URLDecoder.decode(split < 0 ? pair : pair.substring(0, split), "UTF-8"),
                  split < 0 ? "" : URLDecoder.decode(pair.substring(split + 1), "UTF-8")
               );
            } catch (IOException | IllegalArgumentException exception) {
            }
         }
      }

      return values;
   }

   public static String form(String... pairs) {
      StringBuilder result = new StringBuilder();

      try {
         for (int i = 0; i < pairs.length; i += 2) {
            if (result.length() > 0) {
               result.append('&');
            }

            result.append(URLEncoder.encode(pairs[i], "UTF-8")).append('=').append(URLEncoder.encode(pairs[i + 1], "UTF-8"));
         }
      } catch (IOException impossible) {
         throw new IllegalStateException(impossible);
      }

      return result.toString();
   }

   private static String token() {
      byte[] bytes = new byte[32];
      RANDOM.nextBytes(bytes);
      return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
   }

   private static String challenge(String verifier) {
      try {
         byte[] digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
         return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
      } catch (NoSuchAlgorithmException impossible) {
         throw new IllegalStateException(impossible);
      }
   }

   public static final class AccessTokenCheck {
      private final MicrosoftAuth.AccessTokenCheck.Status status;
      private final Session session;
      private final String message;

      private AccessTokenCheck(MicrosoftAuth.AccessTokenCheck.Status status, Session session, String message) {
         this.status = status;
         this.session = session;
         this.message = message;
      }

      public static MicrosoftAuth.AccessTokenCheck valid(Session session) {
         return new MicrosoftAuth.AccessTokenCheck(MicrosoftAuth.AccessTokenCheck.Status.VALID, session, null);
      }

      public static MicrosoftAuth.AccessTokenCheck expired(String message) {
         return new MicrosoftAuth.AccessTokenCheck(MicrosoftAuth.AccessTokenCheck.Status.EXPIRED, null, message);
      }

      public static MicrosoftAuth.AccessTokenCheck transientFailure(String message) {
         return new MicrosoftAuth.AccessTokenCheck(MicrosoftAuth.AccessTokenCheck.Status.TRANSIENT, null, message);
      }

      public boolean isValid() {
         return this.status == MicrosoftAuth.AccessTokenCheck.Status.VALID;
      }

      public boolean isExpired() {
         return this.status == MicrosoftAuth.AccessTokenCheck.Status.EXPIRED;
      }

      public boolean isTransient() {
         return this.status == MicrosoftAuth.AccessTokenCheck.Status.TRANSIENT;
      }

      public Session getSession() {
         return this.session;
      }

      public String getMessage() {
         return this.message;
      }

      public enum Status {
         VALID,
         EXPIRED,
         TRANSIENT;
      }
   }

   public static final class AuthException extends IOException {
      public AuthException(String message) {
         super(message);
      }
   }

   public static final class BrowserLogin implements Closeable {
      private final ServerSocket server;
      private final String verifier = MicrosoftAuth.token();
      public final String state = MicrosoftAuth.token();
      public final String redirect;
      public final int port;
      public final String url;
      public final String silentUrl;
      private volatile boolean closed;

      public BrowserLogin() throws IOException {
         this.server = new ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"));
         this.server.setSoTimeout(300000);
         this.port = this.server.getLocalPort();
         this.redirect = "http://localhost:" + this.port;
         String base = "https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize?"
            + MicrosoftAuth.form(
               "client_id",
               "8112e52c-0e69-4db2-8988-a49b528d4e4b",
               "response_type",
               "code",
               "redirect_uri",
               this.redirect,
               "response_mode",
               "query",
               "scope",
               "XboxLive.signin offline_access",
               "state",
               this.state,
               "code_challenge",
               MicrosoftAuth.challenge(this.verifier),
               "code_challenge_method",
               "S256"
            );
         this.url = base + "&" + MicrosoftAuth.form("prompt", "select_account");
         this.silentUrl = base + "&" + MicrosoftAuth.form("prompt", "none");
      }

      public MicrosoftAuth.Result await(MicrosoftAuth.Progress progress) throws IOException {
         return this.exchangeCode(this.callback(), progress);
      }

      public MicrosoftAuth.Result exchangeCode(String code, MicrosoftAuth.Progress progress) throws IOException {
         if (progress != null) {
            progress.update("Signing in to Xbox Live...");
         }

         JsonObject tokens = MicrosoftAuth.post(
            "https://login.microsoftonline.com/consumers/oauth2/v2.0/token",
            MicrosoftAuth.form(
               "client_id",
               "8112e52c-0e69-4db2-8988-a49b528d4e4b",
               "grant_type",
               "authorization_code",
               "code",
               code,
               "redirect_uri",
               this.redirect,
               "code_verifier",
               this.verifier,
               "scope",
               "XboxLive.signin offline_access"
            ),
            "application/x-www-form-urlencoded",
            null
         );
         return MicrosoftAuth.completeFromMicrosoftToken(
            MicrosoftAuth.string(tokens, "access_token"), MicrosoftAuth.string(tokens, "refresh_token"), "8112e52c-0e69-4db2-8988-a49b528d4e4b", "d=", progress
         );
      }

      private String callback() throws IOException {
         while (true) {
            Socket socket;
            try {
               socket = this.server.accept();
            } catch (SocketTimeoutException timeout) {
               throw new MicrosoftAuth.AuthException("The browser sign-in timed out.");
            } catch (SocketException stopped) {
               if (this.closed) {
                  throw new MicrosoftAuth.AuthException("Sign-in cancelled.");
               }

               throw stopped;
            }

            try (Socket client = socket) {
               client.setSoTimeout(10000);
               BufferedReader reader = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.ISO_8859_1));
               String line = reader.readLine();
               String[] parts = line == null ? new String[0] : line.split(" ");
               if (parts.length >= 2 && parts[0].equals("GET")) {
                  String target = parts[1];
                  int query = target.indexOf(63);
                  String path = query < 0 ? target : target.substring(0, query);
                  if (!path.equals("/")) {
                     MicrosoftAuth.respond(client, 404, "Not found");
                  } else {
                     Map<String, String> values = MicrosoftAuth.query(query < 0 ? "" : target.substring(query + 1));
                     if (!this.state.equals(values.get("state"))) {
                        MicrosoftAuth.respond(client, 400, "This sign-in link is no longer valid.");
                     } else {
                        String error = values.get("error");
                        if (error != null) {
                           MicrosoftAuth.respond(client, 200, "Sign-in was not completed. You can close this tab.");
                           String description = values.get("error_description");
                           throw new MicrosoftAuth.AuthException(
                              error.equals("access_denied")
                                 ? "Sign-in was cancelled in the browser."
                                 : (description == null ? "Microsoft sign-in failed: " + error : description)
                           );
                        }

                        String code = values.get("code");
                        if (code != null && !code.isEmpty()) {
                           MicrosoftAuth.respond(client, 200, "Signed in. You can close this tab and return to Minecraft.");
                           return code;
                        }

                        MicrosoftAuth.respond(client, 400, "Missing authorization code.");
                     }
                  }
               } else {
                  MicrosoftAuth.respond(client, 400, "Bad request");
               }
            }
         }
      }

      @Override
      public void close() {
         this.closed = true;

         try {
            this.server.close();
         } catch (IOException exception) {
         }
      }
   }

   public interface Progress {
      void update(String text);
   }

   public record Result(String name, String uuid, String accessToken, String refreshToken, String oauthClientId) {
   }

   public static final class XboxToken {
      public final String token;
      public final String userHash;

      public XboxToken(String token, String userHash) {
         this.token = token;
         this.userHash = userHash;
      }
   }
}
