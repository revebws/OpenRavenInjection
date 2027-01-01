package io.github.raveninjection.client.runtime;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;

public final class StorageMigration {
   public static final String DIRECTORY = "RavenInjection";
   public static final String LEGACY_DIRECTORY = "arcadiumutils";

   private StorageMigration() {
   }

   public static synchronized Path prepare(Path gameDirectory) throws IOException {
      Path game = gameDirectory.toAbsolutePath().normalize();
      Path legacy = child(game, "arcadiumutils");
      Path target = child(game, "RavenInjection");
      if (!Files.exists(legacy, LinkOption.NOFOLLOW_LINKS)) {
         Files.createDirectories(target);
         return target;
      }

      if (!Files.isDirectory(legacy)) {
         throw new IOException("Legacy data path is not a directory");
      }

      try (
         FileChannel channel = FileChannel.open(child(game, ".raveninjection-migration.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
         FileLock lock = channel.lock();
      ) {
         if (!Files.exists(legacy, LinkOption.NOFOLLOW_LINKS)) {
            Files.createDirectories(target);
            return target;
         }

         if (!Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            try {
               Files.move(legacy, target);
               return target;
            } catch (IOException locked) {
               Files.createDirectories(target);
            }
         }

         if (!Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("RavenInjection data path is not a directory");
         }

         mergeMissing(legacy, target);
         Path backup = child(game, "RavenInjection-legacy-backup");

         for (int index = 2; Files.exists(backup, LinkOption.NOFOLLOW_LINKS); index++) {
            backup = child(game, "RavenInjection-legacy-backup-" + index);
         }

         try {
            Files.move(legacy, backup);
         } catch (IOException locked) {
            System.err.println("[RavenInjection] Legacy data copied; the original directory is still in use.");
         }

         return target;
      }
   }

   private static Path child(Path root, String name) throws IOException {
      Path result = root.resolve(name).normalize();
      if (!result.getParent().equals(root)) {
         throw new IOException("Data migration escaped its game directory");
      } else {
         return result;
      }
   }

   private static void mergeMissing(final Path source, final Path target) throws IOException {
      Files.walkFileTree(source, new SimpleFileVisitor<Path>() {
         private Path destination(Path path) throws IOException {
            Path result = target.resolve(source.relativize(path)).normalize();
            if (!result.startsWith(target)) {
               throw new IOException("Data migration escaped its target");
            } else {
               return result;
            }
         }

         public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) throws IOException {
            Path to = this.destination(directory);
            if (Files.exists(to, LinkOption.NOFOLLOW_LINKS) && !Files.isDirectory(to, LinkOption.NOFOLLOW_LINKS)) {
               return FileVisitResult.SKIP_SUBTREE;
            }

            Files.createDirectories(to);
            return FileVisitResult.CONTINUE;
         }

         public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
            Path to = this.destination(file);
            if (!Files.exists(to, LinkOption.NOFOLLOW_LINKS)) {
               Files.copy(file, to, LinkOption.NOFOLLOW_LINKS);
            }

            return FileVisitResult.CONTINUE;
         }
      });
   }
}
