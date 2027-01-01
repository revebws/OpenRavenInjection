package keystrokesmod.slinky.client.hook;

import io.github.raveninjection.client.render.RenderBackend;
import org.lwjgl.opengl.GL11;

public final class GlStateScope implements AutoCloseable {
   private static final GlStateScope.Attributes OPENGL = new GlStateScope.Attributes() {
      @Override
      public void pushServer() {
         GL11.glPushAttrib(1048575);
      }

      @Override
      public void pushClient() {
         if (!RenderBackend.usesCompatibilityRenderer()) {
            GL11.glPushClientAttrib(3);
         }
      }

      @Override
      public void popClient() {
         if (!RenderBackend.usesCompatibilityRenderer()) {
            GL11.glPopClientAttrib();
         }
      }

      @Override
      public void popServer() {
         GL11.glPopAttrib();
      }
   };
   private static int depth;
   private final GlStateScope.Attributes attributes;
   private final Runnable restoreCache;
   private boolean server;
   private boolean client;
   private boolean closed;
   private boolean counted;

   GlStateScope(GlStateScope.Attributes attributes, Runnable restoreCache) {
      this.attributes = attributes;
      this.restoreCache = restoreCache;

      try {
         attributes.pushServer();
         this.server = true;
         attributes.pushClient();
         this.client = true;
      } catch (Error | RuntimeException exception) {
         try {
            this.close();
         } catch (Error | RuntimeException exception2) {
            exception.addSuppressed(exception2);
         }

         throw exception;
      }
   }

   public static GlStateScope open() {
      GlStateCacheSnapshot cache = GlStateCacheSnapshot.capture();
      GlStateScope scope = new GlStateScope(OPENGL, cache::restore);
      depth++;
      scope.counted = true;
      return scope;
   }

   public static boolean active() {
      return depth > 0;
   }

   @Override
   public void close() {
      if (!this.closed) {
         this.closed = true;
         if (this.counted) {
            depth--;
         }

         Throwable failure = null;
         if (this.client) {
            failure = restore(this.attributes::popClient, failure);
         }

         if (this.server) {
            failure = restore(this.attributes::popServer, failure);
         }

         failure = restore(this.restoreCache, failure);
         if (this.counted && depth == 0 && failure == null && !RenderBackend.usesCompatibilityRenderer()) {
            failure = restore(GlCacheResync::run, failure);
         }

         if (failure instanceof RuntimeException) {
            throw (RuntimeException)failure;
         }

         if (failure instanceof Error) {
            throw (Error)failure;
         }
      }
   }

   private static Throwable restore(Runnable action, Throwable failure) {
      try {
         action.run();
      } catch (Error | RuntimeException exception) {
         if (failure == null) {
            return exception;
         }

         failure.addSuppressed(exception);
      }

      return failure;
   }

   interface Attributes {
      void pushServer();

      void pushClient();

      void popClient();

      void popServer();
   }
}
