package io.github.raveninjection.agent;

import java.lang.Thread.State;
import java.util.ArrayList;
import java.util.List;

final class StallWatch implements AutoCloseable {
   final List<String> stacks = new ArrayList<>();
   private volatile long frame;
   private volatile boolean sampling;
   private volatile boolean stopped;
   private Thread target;
   private Thread worker;

   void frame(long time) {
      this.frame = time;
      if (this.worker == null) {
         this.target = Thread.currentThread();
         this.worker = new Thread(
            new Runnable() {
               @Override
               public void run() {
                  long time2 = 0L;

                  while (!StallWatch.this.stopped) {
                     try {
                        Thread.sleep(10L);
                     } catch (InterruptedException exception) {
                        return;
                     }

                     long frame2 = StallWatch.this.frame;
                     long time3 = System.nanoTime() - frame2;
                     if (StallWatch.this.sampling && time3 >= 150000000L && frame2 != time2 && StallWatch.this.stacks.size() < 8) {
                        time2 = frame2;
                        State state2 = StallWatch.this.target.getState();
                        StackTraceElement[] stackTrace = StallWatch.this.target.getStackTrace();
                        StringBuilder stringBuilder = new StringBuilder("elapsedMs=")
                           .append(time3 / 1000000.0)
                           .append(", state=")
                           .append(state2)
                           .append(", frameAdvancedDuringCapture=")
                           .append(StallWatch.this.frame != frame2);

                        for (StackTraceElement stackTraceElement : stackTrace) {
                           stringBuilder.append('\n').append(stackTraceElement);
                        }

                        StallWatch.this.stacks.add(stringBuilder.toString());
                     }
                  }
               }
            },
            "Raven temporary frame diagnostic"
         );
         this.worker.setDaemon(true);
         this.worker.start();
      }
   }

   void sample() {
      this.sampling = true;
   }

   @Override
   public void close() throws InterruptedException {
      this.stopped = true;
      if (this.worker != null) {
         this.worker.interrupt();
         this.worker.join(2000L);
         if (this.worker.isAlive()) {
            throw new IllegalStateException("The frame diagnostic did not stop");
         }
      }
   }
}
