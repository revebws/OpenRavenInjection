package io.github.raveninjection.client.stream;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

final class WorldReusePolicy {
   static final int NONE = 0;
   static final int FINISHED = 1;
   static final int BEFORE_OVERLAYS = 2;
   private static final Set<String> SAFE = Collections.unmodifiableSet(
      new HashSet<>(
         Arrays.asList(
            "Gui",
            "Slinky",
            "Rise",
            "GuiModule",
            "NotificationsModule",
            "HUD",
            "AutoClicker",
            "Velocity",
            "AntiBot",
            "MovementFix",
            "RiseInterfaceModule",
            "ExtendCamera",
            "ChatCommands",
            "StreamSpoof"
         )
      )
   );
   private static final Set<String> OVERLAYS = Collections.unmodifiableSet(
      new HashSet<>(
         Arrays.asList(
            "keystrokesmod.module.impl.render.Xray",
            "keystrokesmod.module.impl.render.BlockESP",
            "keystrokesmod.module.impl.render.ItemESP",
            "keystrokesmod.module.impl.render.TNTTimer",
            "keystrokesmod.module.impl.render.Tracers"
         )
      )
   );

   private WorldReusePolicy() {
   }

   static boolean needsWorldReplay(String module) {
      return !SAFE.contains(module);
   }

   static boolean needsWorldReplay(String module, int thirdPersonView) {
      return (!"NoCameraClip".equals(module) || thirdPersonView != 0) && needsWorldReplay(module);
   }

   static boolean overlay(String binaryName) {
      return OVERLAYS.contains(binaryName);
   }

   static int stage(boolean playerView, boolean worldCallbacks, boolean riskyModule, boolean privateScript, boolean overlays, boolean anaglyph) {
      if (playerView && !worldCallbacks && !riskyModule && !privateScript && (!overlays || !anaglyph)) {
         return overlays ? 2 : 1;
      } else {
         return 0;
      }
   }

   static boolean reusable(int captured, int current) {
      return current != 0 && (captured == 2 || captured == 1 && current == 1);
   }
}
