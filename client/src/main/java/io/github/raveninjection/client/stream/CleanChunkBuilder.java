package io.github.raveninjection.client.stream;

import io.github.raveninjection.hook.StreamBridge;
import java.util.concurrent.BlockingQueue;
import java.util.function.Supplier;

final class CleanChunkBuilder<T> implements AutoCloseable {
   private final Thread thread;
   private volatile Throwable failure;

   CleanChunkBuilder(String name, CleanChunkBuilder.Source<T> source) {
      this.thread = new Thread(() -> this.run(source), name);
      this.thread.setDaemon(true);
      this.thread.start();
   }

   private void run(CleanChunkBuilder.Source<T> source) {
      try {
         StreamBridge.beginWorker();
      } catch (Throwable failed) {
         this.failure = failed;
         return;
      }

      try {
         while (!Thread.currentThread().isInterrupted()) {
            T task = source.next();

            try {
               source.process(task);
            } catch (Throwable failed) {
               source.abandon(task);
               throw failed;
            }
         }
      } catch (InterruptedException exception) {
      } catch (Throwable failed) {
         this.failure = failed;
      } finally {
         StreamBridge.endWorker();
      }
   }

   static <B> void reserve(BlockingQueue<B> blockingQueue, Supplier<B> supplier) {
      if (blockingQueue.isEmpty()) {
         blockingQueue.offer(supplier.get());
      }
   }

   Throwable failure() {
      return this.failure;
   }

   boolean running() {
      return this.thread.isAlive();
   }

   @Override
   public void close() {
      this.thread.interrupt();
      if (this.thread != Thread.currentThread()) {
         try {
            this.thread.join(1000L);
         } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
         }
      }
   }

   interface Source<T> {
      T next() throws InterruptedException;

      void process(T object) throws InterruptedException;

      void abandon(T object);
   }
}
