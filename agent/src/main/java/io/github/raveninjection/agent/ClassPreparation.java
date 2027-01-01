package io.github.raveninjection.agent;

import java.util.List;
import java.util.concurrent.FutureTask;

final class ClassPreparation implements AutoCloseable {
   private final FutureTask<Void> work;
   private final Thread thread;

   ClassPreparation(PayloadLoader payloadLoader, List<String> list) {
      this.work = new FutureTask<>(() -> {
         payloadLoader.preparedRestored();

         for (String text : list) {
            if (Thread.currentThread().isInterrupted()) {
               throw new InterruptedException("Payload preparation interrupted");
            }

            payloadLoader.mappedBytes(text);
         }

         return null;
      });
      if (Runtime.getRuntime().availableProcessors() >= 4 && !Boolean.getBoolean("raven.injection.serialPreparation")) {
         this.thread = new Thread(this.work, "Raven payload preparation");
         this.thread.setDaemon(true);
         this.thread.setPriority(4);
         this.thread.start();
      } else {
         this.thread = null;
         this.work.run();
      }
   }

   boolean parallel() {
      return this.thread != null;
   }

   void await() throws Exception {
      this.work.get();
   }

   @Override
   public void close() {
      if (this.thread != null) {
         if (!this.work.isDone()) {
            this.thread.interrupt();
         }

         boolean flag = false;

         while (true) {
            try {
               this.thread.join();
               break;
            } catch (InterruptedException exception) {
               flag = true;
            }
         }

         if (flag) {
            Thread.currentThread().interrupt();
         }
      }
   }
}
