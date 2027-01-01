package io.github.raveninjection.client.profiling;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.TickEvent.ClientTickEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import io.github.raveninjection.client.runtime.ClientPaths;
import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.OperatingSystemMXBean;
import java.lang.management.ThreadMXBean;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Consumer;

public final class ClientProfiler {
   public static volatile boolean active;
   private static final Map<String, ClientProfiler.Site> SITES = new ConcurrentHashMap<>();
   private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();
   private static final boolean ALLOCATION = allocationSupported();
   private static final int FRAME_CAPACITY = 65536;
   private static final ClassValue<ClientProfiler.Site> UPDATE_SITES = new ClassValue<ClientProfiler.Site>() {
      protected ClientProfiler.Site computeValue(Class<?> type) {
         return ClientProfiler.site(type, "onUpdate", ClientProfiler.Tick.class);
      }
   };
   private static final ClientProfiler.Probe PROBE = new ClientProfiler.Probe();
   private static ClientProfiler.Session session;

   private ClientProfiler() {
   }

   public static ClientProfiler.Site site(Class<?> type, String text, Class<?> type2) {
      String name = type.getName();
      int index = name.lastIndexOf(46);
      String text2 = index < 0 ? name : name.substring(index + 1);
      String text3 = name + "#" + text + "(" + type2.getName() + ")";
      return SITES.computeIfAbsent(text3, value -> new ClientProfiler.Site(name, text2, text, type2.getSimpleName()));
   }

   public static ClientProfiler.Site updateSite(Class<?> type) {
      return UPDATE_SITES.get(type);
   }

   public static synchronized boolean start(Thread thread, boolean flag, int index, Runnable runnable) {
      if (session != null) {
         return false;
      }

      for (ClientProfiler.Site site : SITES.values()) {
         site.reset();
      }

      ClientProfiler.Session session2 = new ClientProfiler.Session(thread);
      if (index > 0) {
         session2.stopAt = session2.startNanos + index * 1000000000L;
         session2.expire = runnable;
      }

      if (flag) {
         startRecording(session2);
      }

      session = session2;
      active = true;
      NativeEvents.EVENT_BUS.register(PROBE);
      return true;
   }

   public static synchronized boolean running() {
      return session != null;
   }

   public static synchronized String recordingFailure() {
      return session == null ? null : session.recordingFailure;
   }

   public static boolean stop(List<ClientProfiler.ModuleInfo> list, Consumer<String> consumer) {
      ArrayList<ClientProfiler.Snapshot> arrayList = new ArrayList<>();
      ClientProfiler.Session session2;
      long time;
      synchronized (ClientProfiler.class) {
         if (session == null) {
            return false;
         }

         active = false;
         session2 = session;
         session = null;
         time = System.nanoTime();

         for (ClientProfiler.Site site : SITES.values()) {
            if (!site.ownerClass.equals(ClientProfiler.Probe.class.getName())) {
               long time2 = site.calls.sum();
               if (time2 > 0L) {
                  arrayList.add(new ClientProfiler.Snapshot(site, time2, site.nanos.sum(), site.bytes.sum(), site.max.get()));
               }
            }
         }
      }

      long time3 = processCpu();
      long time4 = threadBytes(session2.clientThreadId);
      long[] times = new long[session2.startGcCount.length];
      long[] times2 = new long[session2.startGcTime.length];
      List garbageCollectorMXBeans = ManagementFactory.getGarbageCollectorMXBeans();
      String[] texts = new String[times.length];

      for (int i = 0; i < times.length && i < garbageCollectorMXBeans.size(); i++) {
         texts[i] = ((GarbageCollectorMXBean)garbageCollectorMXBeans.get(i)).getName();
         times[i] = ((GarbageCollectorMXBean)garbageCollectorMXBeans.get(i)).getCollectionCount();
         times2[i] = ((GarbageCollectorMXBean)garbageCollectorMXBeans.get(i)).getCollectionTime();
      }

      MemoryMXBean memoryMXBean = ManagementFactory.getMemoryMXBean();
      long used = memoryMXBean.getHeapMemoryUsage().getUsed();
      long max2 = memoryMXBean.getHeapMemoryUsage().getMax();
      NativeEvents.EVENT_BUS.unregister(PROBE);
      Thread thread = new Thread(() -> {
         String text;
         try {
            text = write(session2, time, time3, time4, texts, times, times2, used, max2, arrayList, list);
         } catch (Throwable exception) {
            text = "&cCould not write the profile: " + exception;
         }

         consumer.accept(text);
      }, "RavenInjection profiler writer");
      thread.setDaemon(true);
      thread.start();
      return true;
   }

   public static long allocated() {
      return ALLOCATION ? threadBytes(Thread.currentThread().getId()) : 0L;
   }

   public static boolean enter() {
      ClientProfiler.Session session2 = session;
      if (session2 != null && Thread.currentThread() == session2.clientThread) {
         session2.depth++;
         return true;
      } else {
         return false;
      }
   }

   public static void record(ClientProfiler.Site site, long time, long time2, boolean flag) {
      site.calls.increment();
      site.nanos.add(time);
      site.bytes.add(time2);
      long time3 = site.max.get();

      while (time > time3 && !site.max.compareAndSet(time3, time)) {
         time3 = site.max.get();
      }

      if (flag) {
         ClientProfiler.Session session2 = session;
         if (session2 != null) {
            if (--session2.depth == 0) {
               session2.clientNanos += time;
               session2.clientBytes += time2;
            }
         }
      }
   }

   public static void frame() {
      ClientProfiler.Session session2 = session;
      if (session2 != null && Thread.currentThread() == session2.clientThread) {
         long time = System.nanoTime();
         if (session2.lastFrame != 0L) {
            long time2 = time - session2.lastFrame;
            if (session2.frameCount < 65536) {
               session2.frames[session2.frameCount] = time2;
            }

            session2.frameCount++;
            session2.frameSum += time2;
            if (time2 > session2.frameMax) {
               session2.frameMax = time2;
            }
         }

         session2.lastFrame = time;
      }
   }

   public static void tick() {
      ClientProfiler.Session session2 = session;
      if (session2 != null && Thread.currentThread() == session2.clientThread) {
         session2.ticks++;
         if (session2.expire != null && System.nanoTime() >= session2.stopAt) {
            Runnable expire2 = session2.expire;
            session2.expire = null;
            expire2.run();
         }
      }
   }

   private static String write(
      ClientProfiler.Session session,
      long time,
      long time2,
      long time3,
      String[] texts,
      long[] times,
      long[] times2,
      long time4,
      long time5,
      List<ClientProfiler.Snapshot> list,
      List<ClientProfiler.ModuleInfo> list2
   ) throws IOException {
      Path path = ClientPaths.root().resolve("profiles-perf");
      Files.createDirectories(path);
      String text = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date());
      Path path2 = path.resolve("profile-" + text + ".jfr");
      String text2 = session.recording == null ? session.recordingFailure : stopRecording(session.recording, path2);
      JfrBreakdown jfrBreakdown = null;
      if (session.recording != null && text2 == null) {
         try {
            jfrBreakdown = JfrBreakdown.analyze(path2, session.clientThread.getName());
         } catch (Throwable exception) {
            text2 = "analysis failed: " + exception;
         }
      }

      double amount = Math.max(1.0E-9, (time - session.startNanos) / 1.0E9);
      int frameCount2 = session.frameCount;
      int index = Math.min(frameCount2, 65536);
      long[] times3 = Arrays.copyOf(session.frames, index);
      Arrays.sort(times3);
      StringBuilder stringBuilder = new StringBuilder(8192);
      stringBuilder.append("RavenInjection profile\n");
      stringBuilder.append(String.format(Locale.ROOT, "Duration: %.1f s%n", amount));
      stringBuilder.append(
         String.format(
            Locale.ROOT, "Java: %s %s (%s)%n", System.getProperty("java.vendor"), System.getProperty("java.version"), System.getProperty("java.vm.name")
         )
      );
      stringBuilder.append(String.format(Locale.ROOT, "Processors: %d%n%n", Runtime.getRuntime().availableProcessors()));
      stringBuilder.append("== Frames ==\n");
      if (frameCount2 > 0) {
         stringBuilder.append(String.format(Locale.ROOT, "Frames: %d, average FPS: %.1f%n", frameCount2, frameCount2 / amount));
         stringBuilder.append(
            String.format(
               Locale.ROOT,
               "Frame time ms: average %.2f, p50 %.2f, p95 %.2f, p99 %.2f, max %.2f%n",
               (double)session.frameSum / frameCount2 / 1000000.0,
               percentile(times3, 0.5),
               percentile(times3, 0.95),
               percentile(times3, 0.99),
               session.frameMax / 1000000.0
            )
         );
         stringBuilder.append(String.format(Locale.ROOT, "Frames over 33 ms: %d, over 50 ms: %d%n", countOver(times3, 33000000L), countOver(times3, 50000000L)));
      } else {
         stringBuilder.append("No frames recorded\n");
      }

      stringBuilder.append(String.format(Locale.ROOT, "Client ticks: %d (%.1f/s)%n%n", session.ticks, session.ticks / amount));
      stringBuilder.append("== RavenInjection event listeners (client thread, outermost calls) ==\n");
      stringBuilder.append(
         String.format(
            Locale.ROOT,
            "Time: %.1f ms total, %.3f ms per frame, %.2f%% of frame time%n",
            session.clientNanos / 1000000.0,
            frameCount2 > 0 ? (double)session.clientNanos / frameCount2 / 1000000.0 : 0.0,
            session.frameSum > 0L ? 100.0 * session.clientNanos / session.frameSum : 0.0
         )
      );
      if (ALLOCATION) {
         long time6 = time3 - session.startClientBytes;
         stringBuilder.append(
            String.format(
               Locale.ROOT,
               "Allocation: %.2f MB/s by listeners, %.2f MB/s by the whole client thread (%.1f%% from listeners)%n%n",
               session.clientBytes / amount / 1000000.0,
               time6 / amount / 1000000.0,
               time6 > 0L ? 100.0 * session.clientBytes / time6 : 0.0
            )
         );
      } else {
         stringBuilder.append("Allocation: not supported by this JVM\n\n");
      }

      stringBuilder.append("== Process ==\n");
      if (session.startCpu >= 0L && time2 >= 0L) {
         stringBuilder.append(
            String.format(
               Locale.ROOT,
               "Process CPU: %.1f%% of one core (%.1f%% of all cores)%n",
               100.0 * (time2 - session.startCpu) / 1.0E9 / amount,
               100.0 * (time2 - session.startCpu) / 1.0E9 / amount / Runtime.getRuntime().availableProcessors()
            )
         );
      }

      stringBuilder.append(
         String.format(Locale.ROOT, "Heap used: %.1f MB -> %.1f MB (max %.1f MB)%n", session.startHeap / 1000000.0, time4 / 1000000.0, time5 / 1000000.0)
      );

      for (int i = 0; i < texts.length; i++) {
         if (texts[i] != null) {
            long time7 = times[i] - session.startGcCount[i];
            long time8 = times2[i] - session.startGcTime[i];
            stringBuilder.append(
               String.format(
                  Locale.ROOT, "GC %s: %d collections, %d ms total, %.2f ms average%n", texts[i], time7, time8, time7 > 0L ? (double)time8 / time7 : 0.0
               )
            );
         }
      }

      stringBuilder.append('\n');
      LinkedHashMap linkedHashMap = new LinkedHashMap();

      for (ClientProfiler.ModuleInfo moduleInfo : list2) {
         linkedHashMap.putIfAbsent(moduleInfo.className(), new ClientProfiler.ModuleRow(moduleInfo));
      }

      LinkedHashMap<String, ClientProfiler.OwnerTotal> linkedHashMap2 = new LinkedHashMap<>();

      for (ClientProfiler.Snapshot snapshot : list) {
         ClientProfiler.OwnerTotal ifAbsent = linkedHashMap2.computeIfAbsent(snapshot.site.owner, ClientProfiler.OwnerTotal::new);
         ifAbsent.calls = ifAbsent.calls + snapshot.calls;
         ifAbsent.nanos = ifAbsent.nanos + snapshot.nanos;
         ifAbsent.bytes = ifAbsent.bytes + snapshot.bytes;
         String ownerClass2 = snapshot.site.ownerClass;
         int index2 = ownerClass2.indexOf(36);
         ClientProfiler.ModuleRow moduleRow = (ClientProfiler.ModuleRow)linkedHashMap.get(index2 < 0 ? ownerClass2 : ownerClass2.substring(0, index2));
         if (moduleRow != null) {
            moduleRow.calls = moduleRow.calls + snapshot.calls;
            moduleRow.nanos = moduleRow.nanos + snapshot.nanos;
            moduleRow.bytes = moduleRow.bytes + snapshot.bytes;
         }
      }

      if (jfrBreakdown != null) {
         jfrBreakdown.byClass.forEach((value, value2) -> {
            ClientProfiler.ModuleRow moduleRow2 = (ClientProfiler.ModuleRow)linkedHashMap.get(value);
            if (moduleRow2 != null) {
               moduleRow2.samples = moduleRow2.samples + value2[0];
               moduleRow2.sampledBytes = moduleRow2.sampledBytes + value2[1];
            }
         });
      }

      ArrayList<ClientProfiler.ModuleRow> arrayList = new ArrayList<>(linkedHashMap.values());
      arrayList.sort(
         Comparator.<ClientProfiler.ModuleRow>comparingLong(value3 -> value3.nanos + value3.samples * 20000000L)
            .reversed()
            .thenComparing(value3 -> value3.module.name())
      );
      stringBuilder.append("== All modules ==\n");
      stringBuilder.append("Measured: event listeners and onUpdate. Sampled (JFR): every call made from the module's code, including direct calls from hooks.\n");
      stringBuilder.append(
         String.format(
            Locale.ROOT,
            "%-28s %-4s %10s %12s %12s %12s %12s %14s%n",
            "Module",
            "On",
            "Calls",
            "Total ms",
            "us/frame",
            "Alloc KB/s",
            "CPU samples",
            "Sampled alloc MB"
         )
      );

      for (ClientProfiler.ModuleRow moduleRow3 : arrayList) {
         stringBuilder.append(
            String.format(
               Locale.ROOT,
               "%-28s %-4s %10d %12.2f %12.2f %12.1f %12s %14s%n",
               moduleRow3.module.name(),
               moduleRow3.module.enabled() ? "yes" : "",
               moduleRow3.calls,
               moduleRow3.nanos / 1000000.0,
               frameCount2 > 0 ? (double)moduleRow3.nanos / frameCount2 / 1000.0 : 0.0,
               moduleRow3.bytes / amount / 1000.0,
               jfrBreakdown == null ? "-" : Long.toString(moduleRow3.samples),
               jfrBreakdown == null ? "-" : String.format(Locale.ROOT, "%.2f", moduleRow3.sampledBytes / 1000000.0)
            )
         );
      }

      if (jfrBreakdown != null) {
         long[] times4 = jfrBreakdown.byClass.get("(RavenInjection, outside modules)");
         stringBuilder.append(
            String.format(
               Locale.ROOT,
               "Client thread CPU samples: %d, in RavenInjection code: %d (%.1f%%), outside modules: %d%n",
               jfrBreakdown.clientSamples,
               jfrBreakdown.ravenClientSamples,
               jfrBreakdown.clientSamples > 0L ? 100.0 * jfrBreakdown.ravenClientSamples / jfrBreakdown.clientSamples : 0.0,
               times4 == null ? 0L : times4[0]
            )
         );
         stringBuilder.append(
            String.format(
               Locale.ROOT,
               "Sampled allocation: %.1f MB total, %.1f MB from RavenInjection (%.1f%%), outside modules: %.1f MB%n",
               jfrBreakdown.allocationBytes / 1000000.0,
               jfrBreakdown.ravenAllocationBytes / 1000000.0,
               jfrBreakdown.allocationBytes > 0L ? 100.0 * jfrBreakdown.ravenAllocationBytes / jfrBreakdown.allocationBytes : 0.0,
               times4 == null ? 0.0 : times4[1] / 1000000.0
            )
         );
      } else {
         stringBuilder.append("JFR sampling unavailable" + (text2 == null ? "" : ": " + text2) + "\n");
      }

      stringBuilder.append('\n');
      ArrayList<ClientProfiler.OwnerTotal> arrayList2 = new ArrayList<>(linkedHashMap2.values());
      arrayList2.sort(Comparator.<ClientProfiler.OwnerTotal>comparingLong(value3 -> value3.nanos).reversed());
      stringBuilder.append("== By owner (all threads, nested calls included) ==\n");
      stringBuilder.append(String.format(Locale.ROOT, "%-40s %10s %12s %12s %12s%n", "Owner", "Calls", "Total ms", "us/frame", "Alloc KB/s"));

      for (ClientProfiler.OwnerTotal ownerTotal : arrayList2) {
         stringBuilder.append(
            String.format(
               Locale.ROOT,
               "%-40s %10d %12.2f %12.2f %12.1f%n",
               ownerTotal.owner,
               ownerTotal.calls,
               ownerTotal.nanos / 1000000.0,
               frameCount2 > 0 ? (double)ownerTotal.nanos / frameCount2 / 1000.0 : 0.0,
               ownerTotal.bytes / amount / 1000.0
            )
         );
      }

      stringBuilder.append('\n');
      list.sort(Comparator.<ClientProfiler.Snapshot>comparingLong(value3 -> value3.nanos).reversed());
      stringBuilder.append("== By listener, sorted by time ==\n");
      appendListeners(stringBuilder, list, amount);
      stringBuilder.append('\n');
      ArrayList arrayList3 = new ArrayList(list);
      arrayList3.sort(Comparator.<ClientProfiler.Snapshot>comparingLong(value3 -> value3.bytes).reversed());
      stringBuilder.append("== By listener, sorted by allocation ==\n");
      appendListeners(stringBuilder, arrayList3, amount);
      Path path3 = path.resolve("profile-" + text + ".txt");
      Files.write(path3, stringBuilder.toString().getBytes(StandardCharsets.UTF_8));
      StringBuilder stringBuilder2 = new StringBuilder();
      stringBuilder2.append(String.format(Locale.ROOT, "&7Profile saved: &f%s%n", path3.toAbsolutePath()));
      if (frameCount2 > 0) {
         stringBuilder2.append(
            String.format(
               Locale.ROOT,
               "&7FPS &f%.0f&7, frame p99 &f%.1f ms&7, Raven &f%.2f ms/frame (%.1f%%)",
               frameCount2 / amount,
               percentile(times3, 0.99),
               (double)session.clientNanos / frameCount2 / 1000000.0,
               session.frameSum > 0L ? 100.0 * session.clientNanos / session.frameSum : 0.0
            )
         );
      }

      int index3 = 0;

      for (ClientProfiler.ModuleRow moduleRow4 : arrayList) {
         if (index3++ == 5 || moduleRow4.nanos == 0L && moduleRow4.samples == 0L) {
            break;
         }

         stringBuilder2.append(String.format(Locale.ROOT, "%n&7- &f%s&7: %.1f ms", moduleRow4.module.name(), moduleRow4.nanos / 1000000.0));
         if (jfrBreakdown != null) {
            stringBuilder2.append(String.format(Locale.ROOT, ", %d samples", moduleRow4.samples));
         }
      }

      if (session.recording != null) {
         stringBuilder2.append(text2 == null ? String.format(Locale.ROOT, "%n&7JFR saved: &f%s", path2.toAbsolutePath()) : "\n&cJFR: " + text2);
      }

      return stringBuilder2.toString();
   }

   private static void appendListeners(StringBuilder stringBuilder, List<ClientProfiler.Snapshot> list, double amount) {
      stringBuilder.append(
         String.format(Locale.ROOT, "%-70s %10s %12s %10s %10s %12s %10s%n", "Listener", "Calls", "Total ms", "Avg us", "Max us", "Alloc KB/s", "B/call")
      );

      for (ClientProfiler.Snapshot snapshot : list) {
         String text = snapshot.site.owner + "." + snapshot.site.method + "(" + snapshot.site.event + ")";
         stringBuilder.append(
            String.format(
               Locale.ROOT,
               "%-70s %10d %12.2f %10.1f %10.1f %12.1f %10d%n",
               text,
               snapshot.calls,
               snapshot.nanos / 1000000.0,
               (double)snapshot.nanos / snapshot.calls / 1000.0,
               snapshot.max / 1000.0,
               snapshot.bytes / amount / 1000.0,
               snapshot.bytes / snapshot.calls
            )
         );
      }
   }

   private static double percentile(long[] times, double amount) {
      if (times.length == 0) {
         return 0.0;
      }

      int index = (int)Math.min(times.length - 1, Math.max(0.0, Math.ceil(amount * times.length) - 1.0));
      return times[index] / 1000000.0;
   }

   private static int countOver(long[] times, long time) {
      int index = 0;

      for (long time2 : times) {
         if (time2 > time) {
            index++;
         }
      }

      return index;
   }

   private static boolean allocationSupported() {
      try {
         if (!(THREADS instanceof com.sun.management.ThreadMXBean threadMXBean)) {
            return false;
         } else {
            if (!threadMXBean.isThreadAllocatedMemorySupported()) {
               return false;
            }

            if (!threadMXBean.isThreadAllocatedMemoryEnabled()) {
               threadMXBean.setThreadAllocatedMemoryEnabled(true);
            }

            return threadMXBean.isThreadAllocatedMemoryEnabled();
         }
      } catch (Throwable exception) {
         return false;
      }
   }

   private static long threadBytes(long time) {
      if (!ALLOCATION) {
         return 0L;
      }

      long threadAllocatedBytes = ((com.sun.management.ThreadMXBean)THREADS).getThreadAllocatedBytes(time);
      return Math.max(0L, threadAllocatedBytes);
   }

   private static long processCpu() {
      try {
         OperatingSystemMXBean operatingSystemMXBean = ManagementFactory.getOperatingSystemMXBean();
         if (operatingSystemMXBean instanceof com.sun.management.OperatingSystemMXBean) {
            return ((com.sun.management.OperatingSystemMXBean)operatingSystemMXBean).getProcessCpuTime();
         }
      } catch (Throwable exception) {
      }

      return -1L;
   }

   private static void startRecording(ClientProfiler.Session session) {
      try {
         Class type = Class.forName("jdk.jfr.Configuration");
         Object object = type.getMethod("getConfiguration", String.class).invoke(null, "profile");
         Class type2 = Class.forName("jdk.jfr.Recording");
         Object constructor = type2.getConstructor(type).newInstance(object);
         type2.getMethod("start").invoke(constructor);
         session.recording = constructor;
      } catch (Throwable exception) {
         session.recordingFailure = exception.getClass().getSimpleName() + (exception.getMessage() == null ? "" : ": " + exception.getMessage());
      }
   }

   private static String stopRecording(Object object, Path path) {
      try {
         Class type = object.getClass();
         type.getMethod("stop").invoke(object);
         Method method = type.getMethod("dump", Path.class);
         method.invoke(object, path);
         type.getMethod("close").invoke(object);
         return null;
      } catch (Throwable exception) {
         return exception.getClass().getSimpleName() + (exception.getMessage() == null ? "" : ": " + exception.getMessage());
      }
   }

   public record ModuleInfo(String name, String className, boolean enabled) {
   }

   private static final class ModuleRow {
      final ClientProfiler.ModuleInfo module;
      long calls;
      long nanos;
      long bytes;
      long samples;
      long sampledBytes;

      ModuleRow(ClientProfiler.ModuleInfo moduleInfo) {
         this.module = moduleInfo;
      }
   }

   private static final class OwnerTotal {
      final String owner;
      long calls;
      long nanos;
      long bytes;

      OwnerTotal(String text) {
         this.owner = text;
      }
   }

   public static final class Probe {
      @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
      public void onFrame(RenderTickEvent renderTickEvent) {
         if (renderTickEvent.phase == Phase.START) {
            ClientProfiler.frame();
         }
      }

      @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
      public void onTick(ClientTickEvent clientTickEvent) {
         if (clientTickEvent.phase == Phase.START) {
            ClientProfiler.tick();
         }
      }
   }

   private static final class Session {
      final long startNanos = System.nanoTime();
      final long startCpu = ClientProfiler.processCpu();
      final long[] startGcCount;
      final long[] startGcTime;
      final long startHeap;
      final Thread clientThread;
      final long clientThreadId;
      final long startClientBytes;
      final long[] frames = new long[65536];
      int frameCount;
      long lastFrame;
      long frameSum;
      long frameMax;
      long clientNanos;
      long clientBytes;
      long ticks;
      int depth;
      Object recording;
      String recordingFailure;
      long stopAt;
      Runnable expire;

      Session(Thread thread) {
         this.clientThread = thread;
         this.clientThreadId = thread.getId();
         this.startClientBytes = ClientProfiler.threadBytes(this.clientThreadId);
         List garbageCollectorMXBeans = ManagementFactory.getGarbageCollectorMXBeans();
         this.startGcCount = new long[garbageCollectorMXBeans.size()];
         this.startGcTime = new long[garbageCollectorMXBeans.size()];

         for (int i = 0; i < garbageCollectorMXBeans.size(); i++) {
            this.startGcCount[i] = ((GarbageCollectorMXBean)garbageCollectorMXBeans.get(i)).getCollectionCount();
            this.startGcTime[i] = ((GarbageCollectorMXBean)garbageCollectorMXBeans.get(i)).getCollectionTime();
         }

         this.startHeap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
      }
   }

   public static final class Site {
      private final String ownerClass;
      private final String owner;
      private final String method;
      private final String event;
      private final LongAdder calls = new LongAdder();
      private final LongAdder nanos = new LongAdder();
      private final LongAdder bytes = new LongAdder();
      private final AtomicLong max = new AtomicLong();

      Site(String text, String text2, String text3, String text4) {
         this.ownerClass = text;
         this.owner = text2;
         this.method = text3;
         this.event = text4;
      }

      private void reset() {
         this.calls.reset();
         this.nanos.reset();
         this.bytes.reset();
         this.max.set(0L);
      }
   }

   private static final class Snapshot {
      final ClientProfiler.Site site;
      final long calls;
      final long nanos;
      final long bytes;
      final long max;

      Snapshot(ClientProfiler.Site site, long time, long time2, long time3, long time4) {
         this.site = site;
         this.calls = time;
         this.nanos = time2;
         this.bytes = time3;
         this.max = time4;
      }
   }

   private static final class Tick {
   }
}
