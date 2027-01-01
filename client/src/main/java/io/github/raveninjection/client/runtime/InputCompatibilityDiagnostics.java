package io.github.raveninjection.client.runtime;

import java.util.StringJoiner;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import org.apache.logging.log4j.LogManager;

public final class InputCompatibilityDiagnostics {
   private static final String[] INPUT_MODULES = new String[]{"Aim Assist", "KillAura", "Scaffold", "NoSlow", "Freecam", "Freelook", "Raw Input", "Timer"};

   private InputCompatibilityDiagnostics() {
   }

   public static void profileLoaded() {
      if (Boolean.getBoolean("arcadium.slinkybridge.active")) {
         StringJoiner enabled = new StringJoiner(", ");

         for (String name : INPUT_MODULES) {
            Module module = ModuleManager.getModule(name);
            if (module != null && module.isEnabled()) {
               enabled.add(module.getName());
            }
         }

         LogManager.getLogger("RavenInjection")
            .info("Bridge input diagnostics: enabled Utils input/rotation modules: {}", new Object[]{enabled.length() == 0 ? "none" : enabled.toString()});
      }
   }
}
