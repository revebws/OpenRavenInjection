package io.github.raveninjection.client.stream;

import org.lwjgl.opengl.GLContext;

final class RenderContext {
   private final Object identity = GLContext.getCapabilities();

   boolean current() {
      return matches(this.identity);
   }

   void requireCurrent() {
      if (!this.current()) {
         throw new IllegalStateException("The private rendering context was replaced");
      }
   }

   static Object currentIdentity() {
      return GLContext.getCapabilities();
   }

   static boolean available() {
      try {
         return GLContext.getCapabilities() != null;
      } catch (RuntimeException missing) {
         return false;
      }
   }

   static boolean matches(Object identity) {
      try {
         return identity != null && GLContext.getCapabilities() == identity;
      } catch (RuntimeException missing) {
         return false;
      }
   }
}
