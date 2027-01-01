package io.github.raveninjection.client.runtime;

import java.util.Arrays;

public final class ClickRateWindow {
   private long[] timestamps = new long[32];
   private int size;
   private long lastPruned = Long.MIN_VALUE;

   public synchronized void record(long now) {
      this.prune(now);
      if (this.size == this.timestamps.length) {
         this.timestamps = Arrays.copyOf(this.timestamps, this.size * 2);
      }

      this.timestamps[this.size++] = now;
   }

   public synchronized int count(long now) {
      this.prune(now);
      return this.size;
   }

   private void prune(long now) {
      if (this.lastPruned != now) {
         int retained = 0;
         long cutoff = now - 1000L;

         for (int i = 0; i < this.size; i++) {
            if (this.timestamps[i] >= cutoff) {
               this.timestamps[retained++] = this.timestamps[i];
            }
         }

         this.size = retained;
         this.lastPruned = now;
      }
   }
}
