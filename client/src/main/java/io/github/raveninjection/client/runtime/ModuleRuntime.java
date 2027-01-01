package io.github.raveninjection.client.runtime;

import io.github.raveninjection.client.profiling.ClientProfiler;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import keystrokesmod.Raven;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.utility.profile.Profile;
import net.minecraft.client.Minecraft;

public final class ModuleRuntime {
   private static volatile Module[] updates = new Module[0];
   private static volatile Map<Integer, Module[]> bindings = Map.of();

   private ModuleRuntime() {
   }

   public static void refresh() {
      ArrayList<Module> all = new ArrayList<>(ModuleManager.modules);
      if (Raven.scriptManager != null) {
         all.addAll(Raven.scriptManager.scripts.values());
      }

      if (Raven.profileManager != null) {
         for (Profile profile : Raven.profileManager.profiles) {
            all.add(profile.getModule());
         }
      }

      ArrayList<Module> ticking = new ArrayList<>();
      Map<Integer, List<Module>> keys = new HashMap<>();

      for (Module module : all) {
         if (!(module instanceof Gui) && module.getKeycode() != 0 && module.canBeEnabled()) {
            keys.computeIfAbsent(module.getKeycode(), ignored -> new ArrayList<>()).add(module);
         }

         if (module.isEnabled()) {
            try {
               if (module.getClass().getMethod("onUpdate").getDeclaringClass() != Module.class) {
                  ticking.add(module);
               }
            } catch (NoSuchMethodException failure) {
               throw new IllegalStateException(failure);
            }
         }
      }

      Map<Integer, Module[]> result = new HashMap<>();
      keys.forEach((key, modules) -> result.put(key, modules.toArray(Module[]::new)));
      updates = ticking.toArray(Module[]::new);
      bindings = Map.copyOf(result);
   }

   public static void tick() {
      if (ClientProfiler.active) {
         profiledTick();
      } else {
         for (Module module : updates) {
            if (module.isEnabled()) {
               module.onUpdate();
            }
         }
      }
   }

   private static void profiledTick() {
      for (Module module : updates) {
         if (module.isEnabled()) {
            boolean flag = ClientProfiler.enter();
            long time = ClientProfiler.allocated();
            long time2 = System.nanoTime();

            try {
               module.onUpdate();
            } finally {
               long time3 = System.nanoTime() - time2;
               ClientProfiler.record(ClientProfiler.updateSite(module.getClass()), time3, ClientProfiler.allocated() - time, flag);
            }
         }
      }
   }

   public static void key(int key, boolean down) {
      GuiKeyBinding.key(key, down);
      Module[] modules = bindings.get(key);
      if (modules != null) {
         Minecraft mc = Minecraft.getMinecraft();

         for (Module module : modules) {
            boolean mayToggle = mc.currentScreen == null && mc.theWorld != null && mc.thePlayer != null;
            if (down && mayToggle) {
               module.toggle();
            }

            module.syncKeyBindState();
         }
      }
   }
}
