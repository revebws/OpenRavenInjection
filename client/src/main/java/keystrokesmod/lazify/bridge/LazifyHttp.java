package keystrokesmod.lazify.bridge;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;

public final class LazifyHttp {
   private LazifyHttp() {
   }

   private static int timeout(Duration duration) {
      return (int)Math.max(1L, Math.min(2147483647L, duration.toMillis()));
   }

   public static class HttpClient {
      private int connectTimeout = 5000;

      public static LazifyHttp.HttpClient.Builder newBuilder() {
         return new LazifyHttp.HttpClient.Builder();
      }

      public LazifyHttp.HttpResponse<String> send(LazifyHttp.HttpRequest request, LazifyHttp.HttpResponse.BodyHandlers handler) throws IOException, InterruptedException {
         if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException();
         }

         String scheme = request.uri.getScheme();
         if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) {
            throw new IOException("Unsupported HTTP URI");
         }

         HttpURLConnection connection = (HttpURLConnection)request.uri.toURL().openConnection();
         connection.setConnectTimeout(this.connectTimeout);
         connection.setReadTimeout(request.timeout);
         connection.setInstanceFollowRedirects(true);
         connection.setRequestMethod(request.body == null ? "GET" : "POST");

         for (Entry<String, String> header : request.headers.entrySet()) {
            connection.setRequestProperty(header.getKey(), header.getValue());
         }

         try {
            if (request.body != null) {
               connection.setDoOutput(true);
               byte[] body = request.body.getBytes(StandardCharsets.UTF_8);
               connection.setFixedLengthStreamingMode(body.length);

               try (OutputStream output = connection.getOutputStream()) {
                  output.write(body);
               }
            }

            int status = connection.getResponseCode();
            InputStream response = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String text = "";
            if (response != null) {
               try (
                  InputStream input = response;
                  ByteArrayOutputStream bytes = new ByteArrayOutputStream();
               ) {
                  byte[] buffer = new byte[8192];

                  int count;
                  while ((count = input.read(buffer)) != -1) {
                     if (Thread.currentThread().isInterrupted()) {
                        throw new InterruptedException();
                     }

                     if (bytes.size() + count > 8388608) {
                        throw new IOException("HTTP response is too large");
                     }

                     bytes.write(buffer, 0, count);
                  }

                  text = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
               }
            }

            return new LazifyHttp.HttpResponse<>(status, text);
         } finally {
            connection.disconnect();
         }
      }

      public static final class Builder {
         private final LazifyHttp.HttpClient client = new LazifyHttp.HttpClient();

         public LazifyHttp.HttpClient.Builder connectTimeout(Duration duration) {
            this.client.connectTimeout = LazifyHttp.timeout(duration);
            return this;
         }

         public LazifyHttp.HttpClient.Builder followRedirects(LazifyHttp.HttpClient.Redirect redirect) {
            return this;
         }

         public LazifyHttp.HttpClient build() {
            return this.client;
         }
      }

      public enum Redirect {
         NORMAL;
      }
   }

   public static final class HttpRequest {
      private URI uri;
      private int timeout = 10000;
      private String body;
      private final Map<String, String> headers = new LinkedHashMap<>();

      public URI uri() {
         return this.uri;
      }

      public static LazifyHttp.HttpRequest.Builder newBuilder(URI uri) {
         return new LazifyHttp.HttpRequest.Builder(uri);
      }

      public static final class BodyPublishers {
         public static String ofString(String value) {
            return value;
         }
      }

      public static final class Builder {
         private final LazifyHttp.HttpRequest request = new LazifyHttp.HttpRequest();

         Builder(URI uri) {
            this.request.uri = uri;
         }

         public LazifyHttp.HttpRequest.Builder timeout(Duration timeout) {
            this.request.timeout = LazifyHttp.timeout(timeout);
            return this;
         }

         public LazifyHttp.HttpRequest.Builder header(String name, String value) {
            this.request.headers.put(name, value);
            return this;
         }

         public LazifyHttp.HttpRequest.Builder GET() {
            this.request.body = null;
            return this;
         }

         public LazifyHttp.HttpRequest.Builder POST(String body) {
            this.request.body = body;
            return this;
         }

         public LazifyHttp.HttpRequest build() {
            return this.request;
         }
      }
   }

   public static final class HttpResponse<T> {
      private final int status;
      private final T body;

      public HttpResponse(int status, T body) {
         this.status = status;
         this.body = body;
      }

      public int statusCode() {
         return this.status;
      }

      public T body() {
         return this.body;
      }

      public static final class BodyHandlers {
         public static LazifyHttp.HttpResponse.BodyHandlers ofString() {
            return new LazifyHttp.HttpResponse.BodyHandlers();
         }
      }
   }
}
