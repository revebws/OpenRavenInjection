package io.github.raveninjection.agent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

final class StartupProgress implements AutoCloseable {
   private static volatile StartupProgress current;
   private final Path file;
   private double value;
   private String last;

   private StartupProgress(Path path) {
      this.file = path;
   }

   static StartupProgress start(Path path) {
      StartupProgress startupProgress = new StartupProgress(path.resolveSibling("progress.txt"));
      current = startupProgress;
      update(0.16, "Connecting to Minecraft", true);
      return startupProgress;
   }

   static void update(double amount, String text, boolean flag) {
      StartupProgress startupProgress = current;
      if (startupProgress != null) {
         startupProgress.write(amount, text, flag);
      }
   }

   private synchronized void write(double amount, String text, boolean flag) {
      this.value = Math.max(this.value, Math.min(1.0, amount));
      String text2 = this.value + "\n" + (flag ? "1" : "0") + "\n" + text + "\n";
      if (!text2.equals(this.last)) {
         try {
            Path sibling = this.file.resolveSibling("progress.pending");
            Files.write(sibling, text2.getBytes(StandardCharsets.UTF_8));

            try {
               Files.move(sibling, this.file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
               Files.move(sibling, this.file, StandardCopyOption.REPLACE_EXISTING);
            }

            this.last = text2;
         } catch (IOException exception2) {
         }
      }
   }

   @Override
   public void close() {
      if (current == this) {
         current = null;
      }
   }
}
