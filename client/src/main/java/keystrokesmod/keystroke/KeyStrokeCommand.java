package keystrokesmod.keystroke;

import keystrokesmod.Raven;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;

public class KeyStrokeCommand extends CommandBase {
   @Override
   public String getCommandName() {
      return "keystrokesmod";
   }

   @Override
   public void processCommand(ICommandSender sender, String[] args) {
      Raven.toggleKeyStrokeConfigGui();
   }

   @Override
   public String getCommandUsage(ICommandSender sender) {
      return "/keystrokesmod";
   }

   @Override
   public int getRequiredPermissionLevel() {
      return 0;
   }

   @Override
   public boolean canCommandSenderUseCommand(ICommandSender sender) {
      return true;
   }
}
