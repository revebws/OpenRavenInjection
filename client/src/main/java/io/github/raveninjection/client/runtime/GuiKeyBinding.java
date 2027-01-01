package io.github.raveninjection.client.runtime;

import io.github.raveninjection.client.platform.ReflectionAccess;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;

public final class GuiKeyBinding {
   public static final String DESCRIPTION = "key.raveninjection.gui";
   public static final String CATEGORY = "key.categories.raveninjection";
   public static final int DEFAULT_KEY = 54;
   private static final String CURRENT_PREFIX = "key_key.raveninjection.gui:";
   private static final String LEGACY_PREFIX = "key_key.arcadiumutils.gui:";
   private static KeyBinding binding;
   private static boolean saved;
   private static boolean migrated;
   private static boolean owned;

   private GuiKeyBinding() {
   }

   public static void register(GameSettings settings, File optionsFile) {
      boolean registered = false;

      for (KeyBinding existing : settings.keyBindings) {
         if ("key.raveninjection.gui".equals(existing.getKeyDescription())) {
            binding = existing;
            registered = true;
            break;
         }
      }

      if (!registered) {
         if (binding == null) {
            binding = new KeyBinding("key.raveninjection.gui", 54, "key.categories.raveninjection");
         }

         owned = true;
         settings.keyBindings = Arrays.copyOf(settings.keyBindings, settings.keyBindings.length + 1);
         settings.keyBindings[settings.keyBindings.length - 1] = binding;
      }

      saved = readSavedBinding(optionsFile);
   }

   private static boolean readSavedBinding(File file) {
      if (file != null && file.isFile()) {
         try (BufferedReader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.ISO_8859_1)) {
            String legacy = null;

            String line;
            while ((line = reader.readLine()) != null) {
               if (line.startsWith("key_key.raveninjection.gui:") && restoreKey(line.substring("key_key.raveninjection.gui:".length()))) {
                  return true;
               }

               if (legacy == null && line.startsWith("key_key.arcadiumutils.gui:")) {
                  legacy = line.substring("key_key.arcadiumutils.gui:".length());
               }
            }

            return legacy != null ? restoreKey(legacy) : false;
         } catch (IOException unreadable) {
            return true;
         }
      } else {
         return false;
      }
   }

   public static void restoreInjectedBinding(File optionsFile) {
      if (binding != null) {
         readSavedBinding(optionsFile);
      }
   }

   public static void unregister(GameSettings settings) throws Exception {
      if (owned && binding != null) {
         settings.keyBindings = Arrays.stream(settings.keyBindings).filter(key -> key != binding).toArray(KeyBinding[]::new);
         Field field = ReflectionAccess.findField(KeyBinding.class, "keybindArray");
         if (field == null) {
            throw new IllegalStateException("The GUI key registry is unavailable");
         }

         field.setAccessible(true);
         ((List)field.get(null)).remove(binding);
         KeyBinding.resetKeyBindingArrayAndHash();
         binding = null;
         migrated = false;
         saved = false;
         owned = false;
      }
   }

   private static boolean restoreKey(String value) {
      Integer key = SavedGuiKey.parse(value);
      if (key == null) {
         return false;
      }

      binding.setKeyCode(key);
      KeyBinding.resetKeyBindingArrayAndHash();
      return true;
   }

   public static void migrateLegacy(int moduleKey) {
      if (!saved && !migrated && binding != null) {
         migrated = true;
         setModuleKey(moduleKey != 1069 && moduleKey != 1070 ? moduleKey : 54);
      }
   }

   public static int nativeKey() {
      return binding == null ? 54 : binding.getKeyCode();
   }

   public static int moduleKey() {
      int key = nativeKey();
      return key < 0 ? key + 1100 : key;
   }

   public static void setModuleKey(int moduleKey) {
      if (binding != null && moduleKey != 1069 && moduleKey != 1070) {
         int key = moduleKey >= 1000 ? moduleKey - 1100 : moduleKey;
         Minecraft.getMinecraft().gameSettings.setOptionKeyBinding(binding, key);
         KeyBinding.resetKeyBindingArrayAndHash();
         saved = true;
      }
   }

   public static void key(int key, boolean down) {
      if (down && key != 0 && key == moduleKey()) {
         Minecraft mc = Minecraft.getMinecraft();
         boolean flag = mc.currentScreen != null
            && (
               mc.currentScreen.getClass().getName().equals("dev.aetheris.mc189.gui.ReplayScreen")
                  || mc.currentScreen.getClass().getName().equals("dev.aetheris.mc189.gui.LookScreen")
            );
         if (mc.theWorld != null && mc.thePlayer != null) {
            if (flag) {
               Lifecycle.openGui(mc);
            } else if (mc.currentScreen == null) {
               Lifecycle.requestGui();
            }
         }
      }
   }

   public static boolean keyboard(int key) {
      return nativeKey() > 0 && nativeKey() == key;
   }

   public static boolean mouse(int button) {
      return nativeKey() < 0 && nativeKey() == button - 100;
   }
}
