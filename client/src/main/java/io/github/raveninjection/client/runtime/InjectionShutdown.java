package io.github.raveninjection.client.runtime;

import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import java.util.ArrayList;
import java.util.List;
import keystrokesmod.Raven;
import keystrokesmod.lag.api.EnumLagDirection;
import keystrokesmod.lazify.LazifyClient;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.script.ClientEntityManager;
import keystrokesmod.utility.PacketUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

final class InjectionShutdown {
   private InjectionShutdown() {
   }

   private static void attempt(List<String> warnings, String name, InjectionShutdown.Cleanup cleanup) {
      try {
         cleanup.run();
      } catch (Throwable failure) {
         warnings.add(name + ": " + failure);
      }
   }

   static List<String> run() {
      List<String> warnings = new ArrayList<>();
      Minecraft mc = Minecraft.getMinecraft();
      Lifecycle.stop();
      attempt(warnings, "GUI", () -> {
         if (mc.currentScreen != null && mc.currentScreen.getClass().getClassLoader() == InjectionRuntime.class.getClassLoader()) {
            mc.displayGuiScreen(null);
         }
      });
      List<Module> modules = new ArrayList<>(ModuleManager.modules);
      if (Raven.scriptManager != null) {
         modules.addAll(Raven.scriptManager.scripts.values());
      }

      for (Module module : modules) {
         attempt(warnings, module.getName(), module::disable);
      }

      attempt(warnings, "Script entities", ClientEntityManager::shutdown);
      attempt(warnings, "Packets", () -> {
         if (Raven.lagHandler != null) {
            Raven.lagHandler.releaseExpiredPackets(EnumLagDirection.INBOUND, 0L);
            Raven.lagHandler.releaseExpiredPackets(EnumLagDirection.OUTBOUND, 0L);
            Raven.lagHandler.onWorldUnload(new Unload(mc.theWorld));
         }

         GamePackets.invalidate();
         PacketUtils.clearEventSkips();
      });
      NativeEvents.EVENT_BUS.clear();
      attempt(warnings, "Overlay", LazifyClient::shutdown);
      attempt(warnings, "Workers", Raven::shutdown);
      attempt(warnings, "GUI key", () -> GuiKeyBinding.unregister(mc.gameSettings));
      attempt(
         warnings,
         "Input",
         () -> {
            for (KeyBinding key : mc.gameSettings.keyBindings) {
               while (key.isPressed()) {
               }

               int code = key.getKeyCode();
               boolean down = mc.inGameHasFocus
                  && mc.currentScreen == null
                  && (
                     code > 0 && code < 256 && Keyboard.isCreated() && Keyboard.isKeyDown(code)
                        || code < 0 && code >= -100 && Mouse.isCreated() && Mouse.isButtonDown(code + 100)
                  );
               KeyBinding.setKeyBindState(code, down);
            }
         }
      );
      attempt(warnings, "Resources", InjectionResources::uninstall);
      return warnings;
   }

   private interface Cleanup {
      void run() throws Exception;
   }
}
