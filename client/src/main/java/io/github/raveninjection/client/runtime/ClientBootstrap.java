package io.github.raveninjection.client.runtime;

import io.github.raveninjection.client.command.ClientCommands;
import io.github.raveninjection.client.command.OpenCommand;
import keystrokesmod.Raven;

public final class ClientBootstrap {
   private static boolean requested;

   private ClientBootstrap() {
   }

   public static void request() {
      requested = true;
   }

   public static void initializeWhenReady() {
      if (requested) {
         requested = false;
         new Raven().init();
         ClientCommands.instance.registerCommand(new OpenCommand());
         Lifecycle.ready();
      }
   }
}
