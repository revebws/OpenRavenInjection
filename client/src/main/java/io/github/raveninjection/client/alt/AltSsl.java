package io.github.raveninjection.client.alt;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.KeyStore;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

public final class AltSsl {
   private static final String KEYSTORE_PATH = "/assets/raveninjection/alt/ssl.jks";
   private static final SSLContext SSL_CONTEXT = createContext();

   private AltSsl() {
   }

   public static SSLContext sslContext() {
      return SSL_CONTEXT;
   }

   public static SSLSocketFactory socketFactory() {
      return SSL_CONTEXT == null ? null : SSL_CONTEXT.getSocketFactory();
   }

   public static HttpURLConnection openConnection(URL url) throws IOException {
      HttpURLConnection connection = (HttpURLConnection)url.openConnection();
      if (connection instanceof HttpsURLConnection) {
         SSLSocketFactory factory = socketFactory();
         if (factory != null) {
            ((HttpsURLConnection)connection).setSSLSocketFactory(factory);
         }
      }

      return connection;
   }

   private static SSLContext createContext() {
      List<X509TrustManager> delegates = new ArrayList<>();
      addDefaultTrustManagers(delegates);
      addBundledTrustManagers(delegates);

      try {
         if (delegates.isEmpty()) {
            return SSLContext.getDefault();
         }

         SSLContext context = SSLContext.getInstance("TLS");
         context.init(null, new TrustManager[]{new AltSsl.CompositeTrustManager(delegates)}, null);
         return context;
      } catch (Exception failure) {
         try {
            return SSLContext.getDefault();
         } catch (Exception fallback) {
            return null;
         }
      }
   }

   private static void addDefaultTrustManagers(List<X509TrustManager> out) {
      try {
         TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
         factory.init((KeyStore)null);
         collect(factory, out);
      } catch (Exception exception) {
      }
   }

   private static void addBundledTrustManagers(List<X509TrustManager> out) {
      try (InputStream stream = AltSsl.class.getResourceAsStream("/assets/raveninjection/alt/ssl.jks")) {
         if (stream != null) {
            KeyStore store = KeyStore.getInstance("JKS");
            store.load(stream, "changeit".toCharArray());
            TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            factory.init(store);
            collect(factory, out);
         }
      } catch (Exception exception) {
      }
   }

   private static void collect(TrustManagerFactory factory, List<X509TrustManager> out) {
      for (TrustManager manager : factory.getTrustManagers()) {
         if (manager instanceof X509TrustManager) {
            out.add((X509TrustManager)manager);
         }
      }
   }

   private static final class CompositeTrustManager implements X509TrustManager {
      private final List<X509TrustManager> delegates;
      private final X509Certificate[] acceptedIssuers;

      CompositeTrustManager(List<X509TrustManager> delegates) {
         this.delegates = delegates;
         List<X509Certificate> issuers = new ArrayList<>();

         for (X509TrustManager manager : delegates) {
            X509Certificate[] list = manager.getAcceptedIssuers();
            if (list != null) {
               Collections.addAll(issuers, list);
            }
         }

         this.acceptedIssuers = issuers.toArray(new X509Certificate[0]);
      }

      @Override
      public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
         CertificateException last = null;

         for (X509TrustManager manager : this.delegates) {
            try {
               manager.checkClientTrusted(chain, authType);
               return;
            } catch (CertificateException failure) {
               last = failure;
            }
         }

         if (last != null) {
            throw last;
         } else {
            throw new CertificateException("Untrusted client certificate");
         }
      }

      @Override
      public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
         CertificateException last = null;

         for (X509TrustManager manager : this.delegates) {
            try {
               manager.checkServerTrusted(chain, authType);
               return;
            } catch (CertificateException failure) {
               last = failure;
            }
         }

         if (last != null) {
            throw last;
         } else {
            throw new CertificateException("Untrusted server certificate");
         }
      }

      @Override
      public X509Certificate[] getAcceptedIssuers() {
         return (X509Certificate[])this.acceptedIssuers.clone();
      }
   }
}
