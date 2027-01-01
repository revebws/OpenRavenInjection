package io.github.raveninjection.client.alt;

import io.github.raveninjection.client.alt.MicrosoftAuth.AuthException;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class CookieHttpClient {
   private static final int TIMEOUT_MS = 30000;
   private static final String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0.0.0 Safari/537.36";
   private final CookieStore store;

   CookieHttpClient(CookieStore store) {
      this.store = store;
   }

   void followRedirects(String startUrl, int maxRedirects) throws IOException {
      String currentUrl = startUrl;

      for (int hop = 0; hop < maxRedirects; hop++) {
         URI uri = URI.create(currentUrl);
         HttpURLConnection connection = AltSsl.openConnection(uri.toURL());
         connection.setRequestMethod("GET");
         connection.setInstanceFollowRedirects(false);
         connection.setConnectTimeout(30000);
         connection.setReadTimeout(30000);
         connection.setRequestProperty("Host", uri.getHost());
         connection.setRequestProperty(
            "User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0.0.0 Safari/537.36"
         );
         connection.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
         connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
         connection.setRequestProperty("Connection", "keep-alive");
         String cookieHeader = this.store.buildCookieHeader(uri);
         if (!cookieHeader.isEmpty()) {
            connection.setRequestProperty("Cookie", cookieHeader);
         }

         int statusCode = connection.getResponseCode();
         this.mergeResponseCookies(connection, uri);
         String location = connection.getHeaderField("Location");
         drain(connection, statusCode);
         if (location == null) {
            if (statusCode >= 200 && statusCode < 300) {
               return;
            }

            throw new IOException("Request failed (" + statusCode + ") at " + currentUrl);
         }

         currentUrl = uri.resolve(location).toString();
      }

      throw new IOException("Too many redirects while requesting " + startUrl);
   }

   String followOAuthRedirects(String startUrl, int maxRedirects, List<String> preferredOrder) throws IOException {
      String currentUrl = startUrl;
      int hop = 0;

      while (hop < maxRedirects) {
         URI uri = URI.create(currentUrl);
         HttpURLConnection connection = AltSsl.openConnection(uri.toURL());
         connection.setRequestMethod("GET");
         connection.setInstanceFollowRedirects(false);
         connection.setConnectTimeout(30000);
         connection.setReadTimeout(30000);
         connection.setRequestProperty("Host", uri.getHost());
         connection.setRequestProperty(
            "User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0.0.0 Safari/537.36"
         );
         connection.setRequestProperty("Accept", "*/*");
         connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
         connection.setRequestProperty("Connection", "keep-alive");
         String cookieHeader = preferredOrder == null ? this.store.buildCookieHeader(uri) : this.store.buildCookieHeader(uri, preferredOrder);
         if (!cookieHeader.isEmpty()) {
            connection.setRequestProperty("Cookie", cookieHeader);
         }

         int statusCode = connection.getResponseCode();
         this.mergeResponseCookies(connection, uri);
         String location = connection.getHeaderField("Location");
         drain(connection, statusCode);
         if (location != null) {
            String oauthError = extractOAuthError(location);
            if (oauthError != null) {
               throw new IOException(oauthError);
            }

            String token = extractAccessToken(location);
            if (token != null) {
               return token;
            }

            if (statusCode == 302 || statusCode == 303 || statusCode == 301 || statusCode == 307) {
               currentUrl = uri.resolve(location).toString();
               hop++;
               continue;
            }
         }

         if (statusCode == 200) {
            return null;
         }
         break;
      }

      return null;
   }

   String followForLocalCallbackCode(String startUrl, int port, String expectedState, int maxRedirects) throws IOException {
      URL url = new URL(startUrl);
      int hop = 0;

      while (hop < maxRedirects) {
         if (isLocalCallback(url, port)) {
            return extractCallbackCode(url, expectedState);
         }

         String host = url.getHost();
         if ("https".equals(url.getProtocol()) && ("login.live.com".equals(host) || "login.microsoftonline.com".equals(host))) {
            URI uri = URI.create(url.toString());
            HttpURLConnection connection = AltSsl.openConnection(url);
            connection.setRequestMethod("GET");
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(30000);
            connection.setReadTimeout(30000);
            connection.setRequestProperty(
               "User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0.0.0 Safari/537.36"
            );
            connection.setRequestProperty("Accept", "text/html,application/xhtml+xml");
            String cookieHeader = this.store.buildCookieHeader(uri);
            if (!cookieHeader.isEmpty()) {
               connection.setRequestProperty("Cookie", cookieHeader);
            }

            int status = connection.getResponseCode();
            this.mergeResponseCookies(connection, uri);
            String location = connection.getHeaderField("Location");
            drain(connection, status);
            if (status >= 300 && status < 400 && location != null) {
               url = new URL(url, location);
               hop++;
               continue;
            }

            return null;
         }

         throw new AuthException("Unexpected redirect host during cookie sign-in.");
      }

      return null;
   }

   private static boolean isLocalCallback(URL url, int port) {
      String host = url.getHost();
      int actual = url.getPort() == -1 ? url.getDefaultPort() : url.getPort();
      String path = url.getPath();
      return ("localhost".equals(host) || "127.0.0.1".equals(host)) && actual == port && (path.isEmpty() || "/".equals(path));
   }

   private static String extractCallbackCode(URL url, String expectedState) throws IOException {
      Map<String, String> values = MicrosoftAuth.query(url.getQuery() == null ? "" : url.getQuery());
      if (!expectedState.equals(values.get("state"))) {
         throw new AuthException("State mismatch during cookie authentication.");
      } else {
         String error = values.get("error");
         if (error != null) {
            throw new AuthException(error);
         } else {
            return values.get("code");
         }
      }
   }

   private static void drain(HttpURLConnection connection, int status) {
      try (InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream()) {
         if (stream != null) {
            byte[] buffer = new byte[1024];

            while (stream.read(buffer) > 0) {
            }
         }
      } catch (IOException exception) {
      }
   }

   private void mergeResponseCookies(HttpURLConnection connection, URI requestUri) {
      int i = 1;

      while (true) {
         String key = connection.getHeaderFieldKey(i);
         if (key == null) {
            return;
         }

         if ("Set-Cookie".equalsIgnoreCase(key)) {
            this.parseSetCookie(connection.getHeaderField(i), requestUri);
         }

         i++;
      }
   }

   private void parseSetCookie(String headerValue, URI requestUri) {
      if (headerValue != null && !headerValue.trim().isEmpty()) {
         String[] parts = headerValue.split(";", -1);
         if (parts.length != 0) {
            String nameValue = parts[0].trim();
            int equals = nameValue.indexOf(61);
            if (equals > 0) {
               String name = nameValue.substring(0, equals).trim();
               String value = nameValue.substring(equals + 1).trim();
               String domain = requestUri.getHost();
               String path = "/";
               boolean secure = false;

               for (int i = 1; i < parts.length; i++) {
                  String attribute = parts[i].trim();
                  if (!attribute.isEmpty()) {
                     int attrEquals = attribute.indexOf(61);
                     String key = attrEquals > 0 ? attribute.substring(0, attrEquals).trim().toLowerCase(Locale.ROOT) : attribute.toLowerCase(Locale.ROOT);
                     String attrValue = attrEquals > 0 ? attribute.substring(attrEquals + 1).trim() : "";
                     if ("domain".equals(key) && !attrValue.isEmpty()) {
                        domain = attrValue;
                     } else if ("path".equals(key) && !attrValue.isEmpty()) {
                        path = attrValue;
                     } else if ("secure".equals(key)) {
                        secure = true;
                     }
                  }
               }

               this.store.put(domain, path, name, value, secure);
            }
         }
      }
   }

   private static String extractOAuthError(String location) {
      String query = location;
      if (location.contains("#")) {
         query = location.split("#", 2)[1];
      } else if (location.contains("?")) {
         query = location.split("\\?", 2)[1];
      }

      String error = null;
      String description = null;

      for (String param : query.split("&")) {
         if (param.startsWith("error=")) {
            error = param.substring("error=".length());
         } else if (param.startsWith("error_description=")) {
            description = param.substring("error_description=".length());
         }
      }

      if (error == null) {
         return null;
      }

      try {
         error = URLDecoder.decode(error, StandardCharsets.UTF_8.name());
         if (description != null) {
            description = URLDecoder.decode(description, StandardCharsets.UTF_8.name());
         }
      } catch (Exception exception) {
      }

      return description != null ? error + ": " + description : error;
   }

   private static String extractAccessToken(String location) throws IOException {
      if (location.contains("#")) {
         String fragment = location.split("#", 2)[1];

         for (String param : fragment.split("&")) {
            if (param.startsWith("access_token=")) {
               return URLDecoder.decode(param.substring("access_token=".length()), StandardCharsets.UTF_8.name());
            }
         }
      }

      if (location.contains("access_token=")) {
         int start = location.indexOf("access_token=") + "access_token=".length();
         int end = location.indexOf(38, start);
         String token = end == -1 ? location.substring(start) : location.substring(start, end);
         return URLDecoder.decode(token, StandardCharsets.UTF_8.name());
      } else {
         return null;
      }
   }
}
