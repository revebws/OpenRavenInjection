package io.github.raveninjection.client.stream;

import java.util.IdentityHashMap;

public final class CleanChunkEvents {
   private static final IdentityHashMap<Object, IdentityHashMap<CleanChunkEvents.Target, Boolean>> targets = new IdentityHashMap<>();

   private CleanChunkEvents() {
   }

   static void add(Object source, CleanChunkEvents.Target target) {
      IdentityHashMap<CleanChunkEvents.Target, Boolean> values = targets.get(source);
      if (values == null) {
         values = new IdentityHashMap<>();
         targets.put(source, values);
      }

      values.put(target, Boolean.TRUE);
   }

   static void remove(Object source, CleanChunkEvents.Target target) {
      IdentityHashMap<CleanChunkEvents.Target, Boolean> values = targets.get(source);
      if (values != null) {
         values.remove(target);
         if (values.isEmpty()) {
            targets.remove(source);
         }
      }
   }

   public static void change(Object source, int x, int z, boolean loaded) {
      IdentityHashMap<CleanChunkEvents.Target, Boolean> values = targets.get(source);
      if (values != null) {
         try {
            for (CleanChunkEvents.Target target : values.keySet()) {
               target.change(x, z, loaded);
            }
         } catch (Exception failure) {
            StreamRenderer.viewFailed(failure);
         }
      }
   }

   interface Target {
      void change(int index, int index2, boolean flag) throws Exception;
   }
}
