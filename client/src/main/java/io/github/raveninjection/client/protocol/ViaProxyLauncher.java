package io.github.raveninjection.client.protocol;

import io.github.raveninjection.client.runtime.ClientPaths;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Session;

public final class ViaProxyLauncher {
   private static final ViaProxyLauncher INSTANCE = new ViaProxyLauncher();
   private static final int LOG_LINES = 200;
   private final Deque<String> log = new ArrayDeque<>();
   private Process process;
   private Thread pump;
   private Thread shutdown;
   private String key = "";
   private volatile String status = "Idle";

   private ViaProxyLauncher() {
   }

   public static ViaProxyLauncher get() {
      return INSTANCE;
   }

   public synchronized String status() {
      return this.status;
   }

   public synchronized List<String> recentLog() {
      return new ArrayList<>(this.log);
   }

   public synchronized boolean running() {
      return this.process != null && this.process.isAlive();
   }

   public synchronized void ensure(
      String targetIp, int targetPort, String version, boolean autoStart, String javaPath, String jarPath, String flags, String proxyUrl, int localPort
   ) throws IOException {
      String proxy = checkProxy(proxyUrl);
      String[] account = account();
      String next = targetIp
         + ":"
         + targetPort
         + "/"
         + version
         + "@"
         + localPort
         + "#"
         + (account == null ? "offline" : account[1] + ":" + account[0].hashCode())
         + "|"
         + (flags == null ? "" : flags.trim())
         + "|"
         + proxy;
      if (!this.running() || !this.key.equals(next) || !accepts(localPort)) {
         if (!autoStart) {
            boolean ready = accepts(localPort);
            this.status = ready ? "Using external proxy on port " + localPort : "No proxy is listening on port " + localPort;
            this.key = next;
            if (!ready) {
               throw new IOException("Start ViaProxy on port " + localPort + " or enable Auto-start.");
            }
         } else {
            if (this.running()) {
               this.stop();
            }

            this.start(targetIp, targetPort, version, javaPath, jarPath, flags, proxy, localPort, next, account);
         }
      }
   }

   private static String checkProxy(String proxyUrl) throws IOException {
      String proxy = proxyUrl == null ? "" : proxyUrl.trim();
      if (proxy.isEmpty()) {
         return "";
      } else {
         int scheme = proxy.indexOf("://");
         String type = scheme > 0 ? proxy.substring(0, scheme).toLowerCase(Locale.ROOT) : "";
         boolean known = type.equals("socks4") || type.equals("socks5") || type.equals("http") || type.equals("https");
         if (known && proxy.indexOf(32) < 0 && proxy.lastIndexOf(58) > scheme + 2) {
            return proxy;
         } else {
            throw new IOException("VPN proxy must look like socks5://host:port or http://host:port, got: " + proxy);
         }
      }
   }

   private static String[] account() {
      Session session = Minecraft.getMinecraft().getSession();
      if (session == null) {
         return null;
      }

      String token = session.getToken();
      String uuid = session.getPlayerID();
      return token != null && uuid != null && token.length() >= 32 && !uuid.isEmpty() ? new String[]{token, uuid} : null;
   }

   private static void installPlugin(Path directory) throws IOException {
      byte[] bytes;
      try (InputStream in = ViaProxyLauncher.class.getResourceAsStream("/assets/raveninjection/viaproxy/RavenAuth.jar")) {
         if (in == null) {
            throw new IOException("The RavenAuth ViaProxy plugin is missing from this build.");
         }

         ByteArrayOutputStream out = new ByteArrayOutputStream();
         byte[] buffer = new byte[8192];

         int count;
         while ((count = in.read(buffer)) != -1) {
            out.write(buffer, 0, count);
         }

         bytes = out.toByteArray();
      }

      Path plugins = directory.resolve("plugins");
      Files.createDirectories(plugins);
      Path target = plugins.resolve("RavenAuth.jar");
      if (!Files.isRegularFile(target) || !Arrays.equals(Files.readAllBytes(target), bytes)) {
         Path partial = plugins.resolve("RavenAuth.jar.part");
         Files.write(partial, bytes);
         Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING);
      }
   }

   private void start(
      String targetIp,
      int targetPort,
      String version,
      String javaPath,
      String jarPath,
      String flags,
      String proxy,
      int localPort,
      String next,
      String[] account
   ) throws IOException {
      Path jar = jarPath != null && !jarPath.trim().isEmpty() ? Paths.get(jarPath.trim()).toAbsolutePath() : this.findJar(javaPath);
      if (!Files.isRegularFile(jar)) {
         throw new IOException("ViaProxy jar not found: " + jar);
      }

      String java = resolveJava(javaPath);
      List<String> command = new ArrayList<>();
      command.add(java);
      command.add("-jar");
      command.add(jar.toString());
      List<String> arguments = tokenize(substitute(flags, targetIp, targetPort, version, localPort));
      command.addAll(arguments);
      if (!proxy.isEmpty() && !arguments.contains("--backend-proxy-url")) {
         command.add("--backend-proxy-url");
         command.add(proxy);
      }

      this.clearLog();
      String shown = String.join(" ", command);
      this.record("$ " + (proxy.isEmpty() ? shown : shown.replace(proxy, "<proxy>")));
      Path workDir = jar.getParent() != null ? jar.getParent() : defaultDirectory();
      installPlugin(workDir);
      ProcessBuilder builder = new ProcessBuilder(command);
      builder.directory(workDir.toFile());
      Map<String, String> environment = builder.environment();
      environment.put("VP_RUN_DIR", workDir.toAbsolutePath().toString());
      environment.remove("RAVEN_AUTH_TOKEN");
      environment.remove("RAVEN_AUTH_UUID");
      environment.remove("RAVEN_AUTH_PROXY");
      if (!proxy.isEmpty()) {
         environment.put("RAVEN_AUTH_PROXY", proxy);
      }

      if (account != null) {
         environment.put("RAVEN_AUTH_TOKEN", account[0]);
         environment.put("RAVEN_AUTH_UUID", account[1]);
      }

      builder.redirectErrorStream(true);
      this.process = builder.start();
      this.key = next;
      this.status = "Starting ViaProxy for " + targetIp + ":" + targetPort + " (" + version + ")";
      this.startPump(this.process);
      this.registerShutdownHook();
      this.waitForPort(localPort, 60000L);
   }

   public synchronized void stop() {
      if (this.process != null) {
         this.process.destroy();

         try {
            if (!this.process.waitFor(3L, TimeUnit.SECONDS)) {
               this.process.destroyForcibly();
            }
         } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
         }
      }

      this.process = null;
      this.pump = null;
      this.key = "";
      this.status = "Stopped";
      if (this.shutdown != null) {
         try {
            Runtime.getRuntime().removeShutdownHook(this.shutdown);
         } catch (IllegalStateException exception) {
         }

         this.shutdown = null;
      }
   }

   private void startPump(Process target) {
      this.pump = new Thread(() -> {
         try {
            String line;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(target.getInputStream(), StandardCharsets.UTF_8))) {
               while ((line = reader.readLine()) != null) {
                  this.record(line);
               }
            } catch (IOException exception) {
            }
         } finally {
            synchronized (this) {
               if (this.process == target) {
                  this.status = "ViaProxy exited (code " + exitValue(target) + ")";
               }
            }
         }
      }, "ViaProxy-Output");
      this.pump.setDaemon(true);
      this.pump.start();
   }

   private void registerShutdownHook() {
      if (this.shutdown == null) {
         this.shutdown = new Thread(() -> {
            Process current = this.process;
            if (current != null) {
               current.destroyForcibly();
            }
         }, "ViaProxy-Shutdown");
         Runtime.getRuntime().addShutdownHook(this.shutdown);
      }
   }

   private void waitForPort(int port, long timeoutMillis) throws IOException {
      long deadline = System.currentTimeMillis() + timeoutMillis;

      while (System.currentTimeMillis() < deadline) {
         if (this.process == null || !this.process.isAlive()) {
            throw new IOException("ViaProxy stopped before it was ready. " + this.lastLine());
         }

         if (accepts(port)) {
            this.status = "Ready on port " + port;
            return;
         }

         try {
            Thread.sleep(250L);
         } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return;
         }
      }

      this.status = "ViaProxy did not open port " + port + " in time";
      throw new IOException(this.status + ". " + this.lastLine());
   }

   private static boolean accepts(int port) {
      try (Socket socket = new Socket()) {
         socket.connect(new InetSocketAddress("127.0.0.1", port), 400);
         return true;
      } catch (IOException unavailable) {
         return false;
      }
   }

   public static Path defaultDirectory() {
      return ClientPaths.root().resolve("viaproxy");
   }

   public synchronized Path viaJar() throws IOException {
      return this.findJar("");
   }

   private Path findJar(String javaPath) throws IOException {
      Path directory = defaultDirectory();
      Files.createDirectories(directory);
      boolean java8 = (javaPath == null || javaPath.trim().isEmpty()) && runtimeMajor() < 17;
      Path best = null;

      try (DirectoryStream<Path> entries = Files.newDirectoryStream(directory, "*.jar")) {
         for (Path entry : entries) {
            String name = entry.getFileName().toString().toLowerCase();
            if (name.startsWith("viaproxy")
               && name.contains("java8") == java8
               && (best == null || Files.getLastModifiedTime(entry).compareTo(Files.getLastModifiedTime(best)) > 0)) {
               best = entry;
            }
         }
      }

      if (best != null) {
         return best.toAbsolutePath();
      }

      this.status = "Downloading ViaProxy";

      try {
         return ViaProxyDownloader.download(directory, java8);
      } catch (IOException failure) {
         throw new IOException("Could not download ViaProxy (" + failure.getMessage() + "). Put a ViaProxy jar in " + directory + ".", failure);
      }
   }

   private static int runtimeMajor() {
      String spec = System.getProperty("java.specification.version", "1.8");

      try {
         return spec.startsWith("1.") ? Integer.parseInt(spec.substring(2)) : Integer.parseInt(spec);
      } catch (NumberFormatException unknown) {
         return 8;
      }
   }

   private static String resolveJava(String javaPath) {
      if (javaPath != null && !javaPath.trim().isEmpty()) {
         return javaPath.trim();
      }

      String home = System.getProperty("java.home");
      if (home != null && !home.isEmpty()) {
         boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
         Path windowed = Paths.get(home, "bin", "javaw.exe");
         if (windows && Files.isRegularFile(windowed)) {
            return windowed.toString();
         }

         Path candidate = Paths.get(home, "bin", windows ? "java.exe" : "java");
         if (Files.isRegularFile(candidate)) {
            return candidate.toString();
         }
      }

      return "java";
   }

   private static String substitute(String flags, String targetIp, int targetPort, String version, int localPort) {
      String text = flags == null ? "" : flags;
      return text.replace("{target_ip}", targetIp)
         .replace("{target_port}", Integer.toString(targetPort))
         .replace("{version}", version)
         .replace("{bind_port}", Integer.toString(localPort))
         .replace("{local_port}", Integer.toString(localPort));
   }

   private static List<String> tokenize(String line) {
      List<String> tokens = new ArrayList<>();

      for (String token : line.trim().split("\\s+")) {
         if (!token.isEmpty()) {
            tokens.add(token);
         }
      }

      return tokens;
   }

   private static int exitValue(Process target) {
      try {
         return target.exitValue();
      } catch (IllegalThreadStateException running) {
         return -1;
      }
   }

   private synchronized void record(String line) {
      while (this.log.size() >= 200) {
         this.log.pollFirst();
      }

      this.log.addLast(line);
   }

   private synchronized void clearLog() {
      this.log.clear();
   }

   private synchronized String lastLine() {
      return this.log.isEmpty() ? "" : this.log.peekLast();
   }
}
