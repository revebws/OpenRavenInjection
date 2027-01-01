package io.github.raveninjection.client.runtime;

import keystrokesmod.module.Module;
import net.minecraft.client.renderer.EntityRenderer;

public final class ViewRuntime {
   private static volatile ViewRuntime.Observer observer;
   private static Runnable preparation;

   private ViewRuntime() {
   }

   public static void observe(ViewRuntime.Observer value) {
      observer = value;
   }

   public static void prepareWith(Runnable value) {
      preparation = value;
   }

   public static void prepare() {
      Runnable value = preparation;
      preparation = null;
      if (value != null) {
         value.run();
      }
   }

   public static ViewRuntime.Observer begin(Module module, int perspective, boolean changesShader) {
      ViewRuntime.Observer value = observer;
      if (value != null) {
         try {
            value.before(module, perspective, changesShader);
         } catch (Throwable failure) {
            value.failed(failure);
         }
      }

      return value;
   }

   public static void end(ViewRuntime.Observer value, Module module) {
      if (value != null) {
         try {
            value.after(module);
         } catch (Throwable failure) {
            value.failed(failure);
         }
      }
   }

   public static ViewRuntime.Observer beginDistance(EntityRenderer renderer) {
      ViewRuntime.Observer value = observer;
      if (value != null) {
         try {
            value.beforeDistance(renderer);
         } catch (Throwable failure) {
            value.failed(failure);
         }
      }

      return value;
   }

   public static void endDistance(ViewRuntime.Observer value, EntityRenderer renderer) {
      if (value != null) {
         try {
            value.afterDistance(renderer);
         } catch (Throwable failure) {
            value.failed(failure);
         }
      }
   }

   public interface Observer {
      void before(Module module, int index, boolean flag) throws Exception;

      void after(Module module) throws Exception;

      void failed(Throwable throwable);

      default void beforeDistance(EntityRenderer renderer) throws Exception {
      }

      default void afterDistance(EntityRenderer renderer) throws Exception {
      }
   }
}
