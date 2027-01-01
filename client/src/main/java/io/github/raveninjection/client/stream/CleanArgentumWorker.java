package io.github.raveninjection.client.stream;

import io.github.raveninjection.hook.StreamBridge;

public final class CleanArgentumWorker implements Runnable {
   private final Runnable original;

   public CleanArgentumWorker(Runnable original) {
      this.original = original;
   }

   @Override
   public void run() {
      StreamBridge.beginWorker();

      try {
         this.original.run();
      } finally {
         StreamBridge.endWorker();
      }
   }
}
