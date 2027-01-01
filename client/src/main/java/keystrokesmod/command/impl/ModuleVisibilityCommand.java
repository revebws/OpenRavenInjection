package keystrokesmod.command.impl;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import keystrokesmod.Raven;
import keystrokesmod.command.Command;
import keystrokesmod.command.CommandInput;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;

public abstract class ModuleVisibilityCommand extends Command {
   private final boolean hidden;

   protected ModuleVisibilityCommand(String name, boolean hidden) {
      super(name, name + "all");
      this.hidden = hidden;
   }

   @Override
   public final void execute(CommandInput input) {
      boolean allAlias = (this.getName() + "all").equalsIgnoreCase(input.getLabel());
      if (!allAlias && !this.getName().equalsIgnoreCase(input.getLabel())) {
         this.syntaxError();
      } else if (allAlias && input.argumentCount() != 0) {
         this.reply("&7Usage: " + this.prefixed(this.getName() + "all"));
      } else if (!allAlias && input.argumentCount() == 0) {
         this.reply("&7Usage: " + this.prefixed(this.getName()) + " <module>");
      } else if (!allAlias && (input.argumentCount() != 1 || !"all".equalsIgnoreCase(input.getArgument(0)))) {
         String query = input.joinArguments(0);
         boolean scriptsOnly = query.regionMatches(true, 0, "sc-", 0, 3);
         if (scriptsOnly) {
            query = query.substring(3);
         }

         String normalizedQuery = normalize(query);
         Module exact = null;
         Module normalized = null;
         boolean exactAmbiguous = false;
         boolean normalizedAmbiguous = false;

         for (Module candidate : targets(scriptsOnly)) {
            if (candidate.getName().equalsIgnoreCase(query)) {
               exactAmbiguous |= exact != null;
               exact = candidate;
            }

            if (normalize(candidate.getName()).equals(normalizedQuery)) {
               normalizedAmbiguous |= normalized != null;
               normalized = candidate;
            }
         }

         if (exact != null ? !exactAmbiguous : !normalizedAmbiguous) {
            Module module = exact != null ? exact : normalized;
            if (module == null) {
               this.replyWithHeader("&cModule not found.");
            } else {
               if (module.isHidden() != this.hidden) {
                  module.setHidden(this.hidden);
                  markChanged();
               }

               this.replyWithHeader("&b" + module.getName() + (this.hidden ? " &7hidden from HUD." : " &7visible in HUD."));
            }
         } else {
            this.replyWithHeader("&cModule name is ambiguous. &7Use sc-<name> to select a script.");
         }
      } else {
         int count = 0;

         for (Module module : targets(false)) {
            if (module.isHidden() != this.hidden) {
               module.setHidden(this.hidden);
               count++;
            }
         }

         if (count > 0) {
            markChanged();
         }

         this.replyWithHeader(
            "&7" + (this.hidden ? "Hidden &c" : "Made &a") + count + " &7module" + (count == 1 ? "" : "s") + (this.hidden ? " from HUD." : " visible in HUD.")
         );
      }
   }

   private static void markChanged() {
      if (Raven.currentProfile != null) {
         Raven.currentProfile.getModule().saved = false;
      }
   }

   private static Collection<Module> targets(boolean scriptsOnly) {
      Collection<Module> scripts = Raven.scriptManager == null ? Collections.emptyList() : Raven.scriptManager.scripts.values();
      if (scriptsOnly) {
         return scripts;
      }

      if (scripts.isEmpty()) {
         return ModuleManager.modules;
      }

      List<Module> modules = new ArrayList<>(ModuleManager.modules.size() + scripts.size());
      modules.addAll(ModuleManager.modules);
      modules.addAll(scripts);
      return modules;
   }

   @Override
   public final List<String> suggest(CommandInput input) {
      if (!this.getName().equalsIgnoreCase(input.getLabel())) {
         return Collections.emptyList();
      }

      String query = input.joinArguments(0);
      boolean scriptsOnly = query.regionMatches(true, 0, "sc-", 0, 3);
      query = normalize(scriptsOnly ? query.substring(3) : query);
      List<String> suggestions = new ArrayList<>();

      for (Module module : targets(scriptsOnly)) {
         if (normalize(module.getName()).startsWith(query)) {
            suggestions.add((module.script != null ? "sc-" : "") + module.getName());
         }
      }

      if (!scriptsOnly && "all".startsWith(query)) {
         suggestions.add("all");
      }

      return suggestions;
   }

   @Override
   public final int getSuggestionArgumentStart(CommandInput input) {
      return 0;
   }

   private static String normalize(String value) {
      StringBuilder normalized = new StringBuilder(value.length());

      for (int i = 0; i < value.length(); i++) {
         char character = value.charAt(i);
         if (Character.isLetterOrDigit(character)) {
            normalized.append(Character.toLowerCase(character));
         }
      }

      return normalized.toString();
   }
}
