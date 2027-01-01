package io.github.raveninjection.client.runtime;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;

public final class ClientPaths {
   private static Path game;
   private static Path root;

   private ClientPaths() {
   }

   public static synchronized Path root() {
      Path current = Minecraft.getMinecraft().mcDataDir.toPath().toAbsolutePath().normalize();
      if (!current.equals(game)) {
         try {
            root = StorageMigration.prepare(current);
         } catch (IOException failure) {
            Path legacy = current.resolve("arcadiumutils");
            if (!Files.isDirectory(legacy)) {
               throw new IllegalStateException("Could not prepare RavenInjection data", failure);
            }

            root = legacy;
            System.err.println("[RavenInjection] Legacy data is still in use: " + failure.getMessage());
         }

         game = current;
      }

      return root;
   }

   public static File directory() {
      return root().toFile();
   }
}
