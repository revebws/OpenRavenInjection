package io.github.raveninjection.client.stream;

import java.util.Arrays;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.Map.Entry;

final class RenderMapSnapshot {
   private final Map<String, Object> target;
   private String[] keys = new String[0];
   private Object[] values = new Object[0];
   private int size;

   RenderMapSnapshot(Map<String, Object> target) {
      this.target = target;
   }

   void save() {
      int count = this.target.size();
      if (this.keys.length < count) {
         this.keys = new String[Math.max(4, count * 2)];
         this.values = new Object[this.keys.length];
      }

      Arrays.fill(this.keys, 0, this.size, null);
      Arrays.fill(this.values, 0, this.size, null);
      this.size = 0;

      for (Entry<String, Object> entry : this.target.entrySet()) {
         this.keys[this.size] = entry.getKey();
         this.values[this.size] = entry.getValue();
         this.size++;
      }
   }

   void restore() {
      Iterator<String> current = this.target.keySet().iterator();

      while (current.hasNext()) {
         String key = current.next();
         boolean keep = false;

         for (int index = 0; index < this.size; index++) {
            if (Objects.equals(key, this.keys[index])) {
               keep = true;
               break;
            }
         }

         if (!keep) {
            current.remove();
         }
      }

      for (int index = 0; index < this.size; index++) {
         this.target.put(this.keys[index], this.values[index]);
      }
   }
}
