package io.github.raveninjection.client.stream;

import java.lang.invoke.MethodHandle;
import java.util.ArrayDeque;

final class DeferredChunkEvents {
   private final ArrayDeque<DeferredChunkEvents.Change> pending = new ArrayDeque<>();

   void add(int x, int z, boolean loaded) {
      this.pending.addLast(new DeferredChunkEvents.Change(x, z, loaded));
   }

   void clear() {
      this.pending.clear();
   }

   void apply(MethodHandle added, MethodHandle removed) {
      try {
         while (!this.pending.isEmpty()) {
            DeferredChunkEvents.Change event = this.pending.removeFirst();
            if (event.loaded) {
               added.invokeExact((int)event.x, (int)event.z);
            } else {
               removed.invokeExact((int)event.x, (int)event.z);
            }
         }
      } catch (RuntimeException | Error failure) {
         throw failure;
      } catch (Throwable failure) {
         throw new IllegalStateException(failure);
      }
   }

   private static final class Change {
      final int x;
      final int z;
      final boolean loaded;

      Change(int x, int z, boolean loaded) {
         this.x = x;
         this.z = z;
         this.loaded = loaded;
      }
   }
}
