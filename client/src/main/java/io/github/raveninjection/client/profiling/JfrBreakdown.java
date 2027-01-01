package io.github.raveninjection.client.profiling;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordedMethod;
import jdk.jfr.consumer.RecordedStackTrace;
import jdk.jfr.consumer.RecordedThread;
import jdk.jfr.consumer.RecordingFile;

final class JfrBreakdown {
   static final String OTHER = "(RavenInjection, outside modules)";
   private static final String MODULE_PREFIX = "keystrokesmod.module.impl.";
   final Map<String, long[]> byClass = new HashMap<>();
   long clientSamples;
   long ravenClientSamples;
   long allocationBytes;
   long ravenAllocationBytes;

   private JfrBreakdown() {
   }

   static JfrBreakdown analyze(Path path, String text) throws IOException {
      JfrBreakdown jfrBreakdown = new JfrBreakdown();
      HashMap hashMap = new HashMap();
      HashMap hashMap2 = new HashMap();
      long[] times = new long[2];
      long[] times2 = new long[2];

      try (RecordingFile recordingFile = new RecordingFile(path)) {
         while (recordingFile.hasMoreEvents()) {
            RecordedEvent event = recordingFile.readEvent();
            String name = event.getEventType().getName();
            switch (name) {
               case "jdk.ExecutionSample":
                  RecordedThread thread = event.getThread("sampledThread");
                  if (thread != null && text.equals(thread.getJavaName())) {
                     jfrBreakdown.clientSamples++;
                     String stackTrace = owner(event.getStackTrace());
                     if (stackTrace != null) {
                        jfrBreakdown.ravenClientSamples++;
                        jfrBreakdown.byClass.computeIfAbsent(stackTrace, value -> new long[2])[0]++;
                     }
                  }
                  break;
               case "jdk.ObjectAllocationSample":
                  add(hashMap, times, event, event.getLong("weight"));
                  break;
               case "jdk.ObjectAllocationInNewTLAB":
                  add(hashMap2, times2, event, event.getLong("tlabSize"));
                  break;
               case "jdk.ObjectAllocationOutsideTLAB":
                  add(hashMap2, times2, event, event.getLong("allocationSize"));
            }
         }
      }

      boolean flag = times[0] > 0L;
      HashMap<String, long[]> hashMap3 = flag ? hashMap : hashMap2;
      long[] times3 = flag ? times : times2;
      jfrBreakdown.allocationBytes = times3[0];
      jfrBreakdown.ravenAllocationBytes = times3[1];
      hashMap3.forEach((value2, value3) -> jfrBreakdown.byClass.computeIfAbsent(value2, value4 -> new long[2])[1] += value3[0]);
      return jfrBreakdown;
   }

   private static void add(Map<String, long[]> map, long[] times, RecordedEvent recordedEvent, long time) {
      if (!recorderInternal(recordedEvent.getStackTrace())) {
         times[0] += time;
         String stackTrace = owner(recordedEvent.getStackTrace());
         if (stackTrace != null) {
            times[1] += time;
            map.computeIfAbsent(stackTrace, value -> new long[1])[0] += time;
         }
      }
   }

   private static boolean recorderInternal(RecordedStackTrace recordedStackTrace) {
      if (recordedStackTrace == null) {
         return false;
      }

      for (RecordedFrame recordedFrame : recordedStackTrace.getFrames()) {
         RecordedMethod recordedMethod = recordedFrame.getMethod();
         if (recordedMethod != null && recordedMethod.getType() != null && recordedMethod.getType().getName().startsWith("jdk.jfr.")) {
            return true;
         }
      }

      return false;
   }

   private static String owner(RecordedStackTrace recordedStackTrace) {
      if (recordedStackTrace == null) {
         return null;
      }

      List<RecordedFrame> frames = recordedStackTrace.getFrames();
      boolean flag = false;

      for (RecordedFrame recordedFrame : frames) {
         RecordedMethod recordedMethod = recordedFrame.getMethod();
         if (recordedMethod != null && recordedMethod.getType() != null) {
            String name = recordedMethod.getType().getName();
            if (name.startsWith("keystrokesmod.module.impl.")) {
               int index = name.indexOf(36);
               return index < 0 ? name : name.substring(0, index);
            }

            if (name.startsWith("keystrokesmod.") || name.startsWith("io.github.raveninjection.")) {
               flag = true;
            }
         }
      }

      return flag ? "(RavenInjection, outside modules)" : null;
   }
}
