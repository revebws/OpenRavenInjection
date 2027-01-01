package io.github.raveninjection.client.runtime;

import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.game.MouseEvent;
import net.minecraft.client.Minecraft;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;

public final class NativeInput {
   private NativeInput() {
   }

   public static boolean nextMouse() {
      return filterMouseEvent(Mouse.next());
   }

   public static boolean filterMouseEvent(boolean available) {
      while (available) {
         if (!Lifecycle.initialized()) {
            return true;
         }

         if (Minecraft.getMinecraft().currentScreen != null) {
            return true;
         }

         int button = Mouse.getEventButton();
         int wheel = Mouse.getEventDWheel();
         if (Display.isActive()) {
            if (button >= 0) {
               ModuleRuntime.key(1000 + button, Mouse.getEventButtonState());
            }

            if (wheel != 0) {
               ModuleRuntime.key(wheel > 0 ? 1069 : 1070, true);
            }
         }

         if (!NativeEvents.EVENT_BUS.listening(MouseEvent.class) || !NativeEvents.EVENT_BUS.post(MouseEvent.current())) {
            return true;
         }

         available = Mouse.next();
      }

      return false;
   }
}
