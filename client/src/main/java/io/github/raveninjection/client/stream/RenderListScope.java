package io.github.raveninjection.client.stream;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class RenderListScope<T> implements AutoCloseable {
   private final ArrayList<T> saved = new ArrayList<>();
   private List<T> target;

   void begin(List<T> list, Map<T, ?> hidden) {
      if (this.target != null) {
         throw new IllegalStateException("Nested clean list scope");
      }

      if (!hidden.isEmpty()) {
         this.saved.clear();

         for (int index = 0; index < list.size(); index++) {
            this.saved.add(list.get(index));
         }

         this.target = list;
         int shown = 0;

         for (int index = 0; index < this.saved.size(); index++) {
            T value = this.saved.get(index);
            if (!hidden.containsKey(value)) {
               list.set(shown++, value);
            }
         }

         for (int index = list.size() - 1; index >= shown; index--) {
            list.remove(index);
         }
      }
   }

   @Override
   public void close() {
      if (this.target != null) {
         try {
            this.target.clear();

            for (int index = 0; index < this.saved.size(); index++) {
               this.target.add(this.saved.get(index));
            }
         } finally {
            this.target = null;
            this.saved.clear();
         }
      }
   }
}
