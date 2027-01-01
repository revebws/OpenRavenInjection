package io.github.raveninjection.client.command;

import io.github.raveninjection.client.runtime.Lifecycle;
import java.util.List;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;

public final class OpenCommand extends CommandBase {
   @Override
   public String getCommandName() {
      return "raveninjection";
   }

   @Override
   public List<String> getCommandAliases() {
      return List.of("ravenbs", "au");
   }

   @Override
   public String getCommandUsage(ICommandSender sender) {
      return "/raveninjection";
   }

   @Override
   public int getRequiredPermissionLevel() {
      return 0;
   }

   @Override
   public boolean canCommandSenderUseCommand(ICommandSender sender) {
      return true;
   }

   @Override
   public void processCommand(ICommandSender sender, String[] args) {
      Lifecycle.requestGui();
   }
}
