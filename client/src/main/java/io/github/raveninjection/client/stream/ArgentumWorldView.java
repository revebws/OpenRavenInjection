package io.github.raveninjection.client.stream;

import io.github.raveninjection.client.stream.CleanChunkEvents.Target;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.MethodHandles.Lookup;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.IdentityHashMap;

public final class ArgentumWorldView implements AutoCloseable, Target {
   private static final IdentityHashMap<Object, ArgentumWorldView> owned = new IdentityHashMap<>();
   private final Object sourceRenderer;
   private final Object renderer;
   private final Object sourceManager;
   private final Object manager;
   private final Method getManager;
   private final MethodHandle added;
   private final MethodHandle removed;
   private final DeferredChunkEvents pending = new DeferredChunkEvents();
   private int initialPasses = 2;

   static ArgentumWorldView open(Object source, Object target) throws Exception {
      Method access;
      try {
         access = source.getClass().getMethod("argentum$getWorldRenderer");
      } catch (NoSuchMethodException absent) {
         return null;
      }

      return new ArgentumWorldView(access.invoke(source), access.invoke(target));
   }

   private ArgentumWorldView(Object source, Object target) throws Exception {
      this.sourceRenderer = source;
      this.renderer = target;
      if (source != null && target != null && source != target) {
         this.getManager = source.getClass().getMethod("getRenderSectionManager");
         this.sourceManager = this.getManager.invoke(source);
         this.manager = this.getManager.invoke(target);
         if (this.sourceManager != null && this.manager != null && this.sourceManager != this.manager) {
            Lookup lookup = MethodHandles.lookup();
            this.added = lookup.unreflect(this.manager.getClass().getMethod("onChunkAdded", int.class, int.class))
               .bindTo(this.manager)
               .asType(MethodType.methodType(void.class, int.class, int.class));
            this.removed = lookup.unreflect(this.manager.getClass().getMethod("onChunkRemoved", int.class, int.class))
               .bindTo(this.manager)
               .asType(MethodType.methodType(void.class, int.class, int.class));
            owned.put(target, this);
            CleanChunkEvents.add(this.sourceManager, this);
         } else {
            throw new IllegalStateException("The clean Argentum chunk cache is not independent");
         }
      } else {
         throw new IllegalStateException("The clean Argentum renderer is not independent");
      }
   }

   boolean valid() throws Exception {
      return this.getManager.invoke(this.sourceRenderer) == this.sourceManager && this.getManager.invoke(this.renderer) == this.manager;
   }

   @Override
   public void change(int x, int z, boolean loaded) throws Exception {
      this.pending.add(x, z, loaded);
   }

   public static void applyChunks(Object renderer) {
      ArgentumWorldView value = owned.get(renderer);
      if (value != null) {
         value.pending.apply(value.added, value.removed);
      }
   }

   public static boolean initialFrame(Object renderer) {
      ArgentumWorldView value = owned.get(renderer);
      return value != null && value.initialPasses > 0;
   }

   public static void frameReady(Object renderer) {
      ArgentumWorldView value = owned.get(renderer);
      if (value != null && value.initialPasses > 0) {
         value.initialPasses--;
      }
   }

   void projectionChanged() {
      this.initialPasses = 2;
   }

   static void dispose(Object target, boolean graphics) throws Exception {
      Method access;
      try {
         access = target.getClass().getMethod("argentum$getWorldRenderer");
      } catch (NoSuchMethodException absent) {
         return;
      }

      Object renderer = access.invoke(target);
      if (renderer != null) {
         disposeRenderer(renderer, graphics);
      }
   }

   private static void stopWorker(Object renderer) throws Exception {
      Object manager = renderer.getClass().getMethod("getRenderSectionManager").invoke(renderer);
      if (manager != null) {
         for (Class<?> type = manager.getClass(); type != null; type = type.getSuperclass()) {
            try {
               Field field = type.getDeclaredField("builder");
               field.setAccessible(true);
               Object builder = field.get(manager);
               if (builder != null) {
                  builder.getClass().getMethod("shutdown").invoke(builder);
               }

               return;
            } catch (NoSuchFieldException exception) {
            }
         }

         throw new IllegalStateException("The clean Argentum worker could not be stopped");
      }
   }

   @Override
   public void close() throws Exception {
      this.close(true);
   }

   void close(boolean graphics) throws Exception {
      CleanChunkEvents.remove(this.sourceManager, this);
      owned.remove(this.renderer);
      this.pending.clear();
      disposeRenderer(this.renderer, graphics);
   }

   private static Object field(Object owner, String name) throws Exception {
      for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
         try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(owner);
         } catch (NoSuchFieldException exception) {
         }
      }

      throw new NoSuchFieldException(name);
   }

   private static void disposeRenderer(Object renderer, boolean graphics) throws Exception {
      if (!graphics) {
         stopWorker(renderer);
      } else {
         Class<?> device = Class.forName("org.embeddedt.embeddium.impl.gl.device.RenderDevice", false, renderer.getClass().getClassLoader());
         Method create = device.getMethod("createCommandList");
         device.getMethod("enterManagedCode").invoke(null);

         try {
            Object commands = create.invoke(device.getField("INSTANCE").get(null));
            Exception failure = null;

            try {
               for (String name : new String[]{"entityShadowBatch", "modelInstancer", "weatherRenderer"}) {
                  try {
                     Object resource = field(renderer, name);
                     resource.getClass().getMethod("close", create.getReturnType()).invoke(resource, commands);
                  } catch (Exception problem) {
                     if (failure == null) {
                        failure = problem;
                     } else {
                        failure.addSuppressed(problem);
                     }
                  }
               }

               try {
                  Object manager = renderer.getClass().getMethod("getRenderSectionManager").invoke(renderer);
                  if (manager != null) {
                     manager.getClass().getMethod("destroy").invoke(manager);
                  }
               } catch (Exception problem) {
                  if (failure == null) {
                     failure = problem;
                  } else {
                     failure.addSuppressed(problem);
                  }
               }
            } finally {
               ((AutoCloseable)commands).close();
            }

            if (failure != null) {
               throw failure;
            }
         } finally {
            device.getMethod("exitManagedCode").invoke(null);
         }
      }
   }
}
