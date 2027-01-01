package keystrokesmod.utility.profile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.File;
import keystrokesmod.Raven;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.setting.Setting;

public final class GlobalModules {
   private static final String FILE_NAME = "global-modules.json";

   private GlobalModules() {
   }

   static File file(ProfileManager manager) {
      return new File(manager.directory.getParentFile(), "global-modules.json");
   }

   public static void save() {
      save(Raven.profileManager);
   }

   static void save(ProfileManager manager) {
      if (manager != null && Raven.moduleManager != null) {
         JsonArray modules = new JsonArray();

         for (Module module : Raven.moduleManager.getModules()) {
            if (module.globalSettings) {
               modules.add(ProfileManager.getJsonObject(module));
            }
         }

         JsonObject root = new JsonObject();
         root.add("modules", modules);

         try {
            ProfileCodec.write(file(manager), root);
         } catch (Exception failure) {
            failure.printStackTrace();
         }
      }
   }

   static void load(ProfileManager manager) {
      JsonArray modules = read(file(manager));
      if (modules == null) {
         String fallback = manager.getDefaultProfileName();
         if (fallback != null && !fallback.isEmpty()) {
            modules = read(new File(manager.directory, fallback + ".json"));
         }
      }

      if (modules != null) {
         for (JsonElement element : modules) {
            if (element.isJsonObject()) {
               JsonObject data = element.getAsJsonObject();
               if (data.has("name")) {
                  Module module = ModuleManager.getModule(data.get("name").getAsString());
                  if (module != null && module.globalSettings) {
                     for (Setting setting : module.getSettings()) {
                        setting.loadProfile(data);
                     }

                     if (data.has("keybind")) {
                        module.setBind(data.get("keybind").getAsInt());
                     }

                     if (data.has("hidden")) {
                        module.setHidden(data.get("hidden").getAsBoolean());
                     }

                     boolean enabled = data.has("enabled") && data.get("enabled").getAsBoolean();
                     if (enabled && !module.isEnabled()) {
                        module.enable();
                     } else if (!enabled && module.isEnabled()) {
                        module.disable();
                     }
                  }
               }
            }
         }

         save(manager);
      }
   }

   private static JsonArray read(File file) {
      if (file != null && file.isFile()) {
         try {
            JsonObject root = ProfileCodec.read(file);
            return root != null && root.has("modules") && root.get("modules").isJsonArray() ? root.getAsJsonArray("modules") : null;
         } catch (Exception failure) {
            return null;
         }
      } else {
         return null;
      }
   }
}
