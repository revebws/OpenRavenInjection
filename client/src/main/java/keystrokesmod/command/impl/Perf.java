package keystrokesmod.command.impl;

import io.github.raveninjection.client.profiling.ClientProfiler;
import java.util.ArrayList;
import java.util.List;
import keystrokesmod.command.Command;
import keystrokesmod.command.CommandInput;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.utility.Utils;

public class Perf extends Command {
   private static final int DEFAULT_SECONDS = 30;
   private static final int MAX_SECONDS = 600;

   public Perf() {
      super("profile", "perf");
   }

   @Override
   public void execute(CommandInput commandInput) {
      if (commandInput.argumentCount() > 1) {
         this.syntaxError();
      } else {
         String text = commandInput.argumentCount() == 0 ? "" : commandInput.getArgument(0).toLowerCase();
         if (!"stop".equals(text) && (!text.isEmpty() || !ClientProfiler.running())) {
            int index = 30;
            if (!text.isEmpty() && !"start".equals(text)) {
               try {
                  index = Integer.parseInt(text);
               } catch (NumberFormatException exception) {
                  this.syntaxError();
                  return;
               }

               if (index < 1 || index > 600) {
                  this.replyWithHeader("&7Seconds must be between 1 and 600.");
                  return;
               }
            }

            if (!ClientProfiler.start(Thread.currentThread(), true, index, Perf::finish)) {
               this.replyWithHeader("&7Profiling is already running.");
            } else {
               this.replyWithHeader("&7Profiling for &f" + index + "s&7. Play normally; run &f" + this.prefixed("profile stop") + " &7to end early.");
               String text2 = ClientProfiler.recordingFailure();
               if (text2 != null) {
                  this.replyWithHeader("&7JFR is unavailable on this Java (" + text2 + "), so direct hook calls will not be sampled.");
               }
            }
         } else {
            if (!finish()) {
               this.replyWithHeader("&7Profiling is not running.");
            }
         }
      }
   }

   private static boolean finish() {
      ArrayList arrayList = new ArrayList();

      for (Module module : ModuleManager.modules) {
         arrayList.add(new ClientProfiler.ModuleInfo(module.getName(), module.getClass().getName(), module.isEnabled()));
      }

      boolean flag = ClientProfiler.stop(arrayList, value -> mc.addScheduledTask(() -> {
         for (String text : value.split("\\R")) {
            Utils.sendMessage(text);
         }
      }));
      if (flag) {
         Utils.sendMessage("&7Profiling stopped, writing the report...");
      }

      return flag;
   }

   @Override
   public List<String> suggest(CommandInput commandInput) {
      return this.filterSuggestions(commandInput, "start", "stop", "30", "60", "120");
   }
}
