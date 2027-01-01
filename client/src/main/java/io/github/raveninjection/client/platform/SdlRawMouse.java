package io.github.raveninjection.client.platform;

import java.lang.reflect.Method;
import org.apache.logging.log4j.LogManager;

public final class SdlRawMouse implements AutoCloseable {
   private static final String HINT = "SDL_MOUSE_RELATIVE_SYSTEM_SCALE";
   private final Method set;
   private final Method reset;
   private final String previous;

   private SdlRawMouse(Method set, Method reset, String previous) {
      this.set = set;
      this.reset = reset;
      this.previous = previous;
   }

   public static SdlRawMouse open() {
      try {
         Class.forName("pl.tomgirl.pylon.window.MouseSdl", false, SdlRawMouse.class.getClassLoader());
         Class<?> hints = Class.forName("org.lwjgl.sdl.SDLHints");
         Method get = hints.getMethod("SDL_GetHint", CharSequence.class);
         Method set = hints.getMethod("SDL_SetHint", CharSequence.class, CharSequence.class);
         Method reset = hints.getMethod("SDL_ResetHint", CharSequence.class);
         String previous = (String)get.invoke(null, "SDL_MOUSE_RELATIVE_SYSTEM_SCALE");
         set.invoke(null, "SDL_MOUSE_RELATIVE_SYSTEM_SCALE", "0");
         return !"0".equals(get.invoke(null, "SDL_MOUSE_RELATIVE_SYSTEM_SCALE")) ? null : new SdlRawMouse(set, reset, previous);
      } catch (ClassNotFoundException unavailable) {
         return null;
      } catch (ReflectiveOperationException failure) {
         LogManager.getLogger("RavenInjection").warn("Cannot enable native raw mouse input", failure);
         return null;
      }
   }

   @Override
   public void close() {
      try {
         if (this.previous == null) {
            this.reset.invoke(null, "SDL_MOUSE_RELATIVE_SYSTEM_SCALE");
         } else {
            this.set.invoke(null, "SDL_MOUSE_RELATIVE_SYSTEM_SCALE", this.previous);
         }
      } catch (ReflectiveOperationException failure) {
         LogManager.getLogger("RavenInjection").warn("Cannot restore native mouse input", failure);
      }
   }
}
