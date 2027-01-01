package io.github.raveninjection.client.stream;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Locale;

final class NativeAssets {
   private NativeAssets() {
   }

   private static boolean windows() {
      return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
   }

   static String library() {
      return "RavenStreamBridge.dll";
   }

   static String presenter() {
      return "RavenStreamPresenter.exe";
   }

   static Path extract(String name) throws Exception {
      if (!windows() || !System.getProperty("os.arch", "").equals("amd64")) {
         throw new IllegalStateException("Private presentation is not available on this platform yet");
      }

      if (!name.equals(library()) && !name.equals(presenter())) {
         throw new IllegalArgumentException("Unknown private presentation component");
      }

      String platform = "windows-x86_64";

      byte[] bytes;
      try (InputStream input = NativeAssets.class.getResourceAsStream("/META-INF/raven-stream/" + platform + "/" + name)) {
         if (input == null) {
            throw new IllegalStateException("Private presentation component is missing: " + name);
         }

         bytes = input.readAllBytes();
      }

      MessageDigest hash = MessageDigest.getInstance("SHA-256");
      byte[] expected = hash.digest(bytes);
      StringBuilder id = new StringBuilder(64);

      for (byte value : expected) {
         id.append(String.format(Locale.ROOT, "%02x", value & 255));
      }

      String local = System.getenv("LOCALAPPDATA");
      Path fallback = Path.of(System.getProperty("java.io.tmpdir"));
      Path base = local != null && !local.isEmpty() ? Path.of(local) : fallback;
      if (!base.isAbsolute()) {
         base = fallback;
      }

      Path directory = base.resolve("RavenInjection/private-render").resolve(id.toString());
      Files.createDirectories(directory);
      Path target = directory.resolve(name);
      if (valid(target, hash, expected)) {
         return target;
      }

      Path temporary = Files.createTempFile(directory, "component-", ".pending");

      try {
         Files.write(temporary, bytes);

         try {
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
         } catch (IOException failure) {
            if (!valid(target, hash, expected)) {
               throw failure;
            }
         }
      } finally {
         Files.deleteIfExists(temporary);
      }

      return target;
   }

   private static boolean valid(Path file, MessageDigest hash, byte[] expected) throws Exception {
      return Files.isRegularFile(file) && MessageDigest.isEqual(expected, hash.digest(Files.readAllBytes(file)));
   }
}
