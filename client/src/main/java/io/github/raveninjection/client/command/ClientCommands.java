package io.github.raveninjection.client.command;

import keystrokesmod.lazify.LazifyClient;
import net.minecraft.command.CommandHandler;
import net.minecraft.command.ICommandSender;

public final class ClientCommands extends CommandHandler {
   public static final ClientCommands instance = new ClientCommands();

   public boolean executeLocal(ICommandSender sender, String message) {
      if (LazifyClient.handleCommand(message)) {
         return true;
      }

      if (!message.startsWith("/")) {
         return false;
      }

      int space = message.indexOf(32);
      String name = message.substring(1, space < 0 ? message.length() : space);
      if (!this.getCommands().containsKey(name)) {
         return false;
      }

      this.executeCommand(sender, message);
      return true;
   }
}
