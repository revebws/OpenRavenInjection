package io.github.raveninjection.agent;

import com.sun.management.ThreadMXBean;
import java.lang.instrument.Instrumentation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

final class BenchmarkProbe {
   private BenchmarkProbe() {
   }

   static Map<String, Object> prepare(Instrumentation instrumentation, final Class<?> type, Path path, Path path2, Path path3) throws Exception {
      final PayloadLoader payloadLoader = new PayloadLoader(path2, type.getClassLoader(), new RuntimeNamespace(type));

      try {
         payloadLoader.loadQaArchive(path3);
         final boolean[] flags = new boolean[1];
         final boolean[] flags2 = new boolean[1];
         final LinkedHashMap linkedHashMap = new LinkedHashMap();
         Map map = FrameProbe.task(instrumentation, type, path, new Consumer<Object>() {
            @Override
            public void accept(Object object) {
               flags2[0] = true;

               try {
                  flags[0] = (Boolean)payloadLoader.loadClass("io.github.raveninjection.client.qa.BenchmarkWorld").getMethod("prepare").invoke(null);
                  linkedHashMap.putAll(new BenchmarkProbe.Sampler(type, false).inspect(object));
               } catch (Throwable exception) {
                  Throwable throwable = exception;

                  while (throwable instanceof InvocationTargetException && throwable.getCause() != null) {
                     throwable = throwable.getCause();
                  }

                  throw new IllegalStateException("The benchmark fixture could not be prepared", throwable);
               }
            }
         });
         if (!flags2[0]) {
            throw new IllegalStateException("The benchmark preparation task was not invoked");
         }

         map.putAll(linkedHashMap);
         map.put("fixtureReady", flags[0]);
         map.put("ravenLoaded", RuntimeStateProbe.payload(type) != null);
         map.remove("originalCodeRestored");
         map.put("temporaryTaskHookRemoved", true);
         return map;
      } finally {
         payloadLoader.close();
      }
   }

   static Map<String, Object> run(Instrumentation instrumentation, Class<?> type, Path path, boolean flag) throws Exception {
      BenchmarkProbe.Sampler sampler = new BenchmarkProbe.Sampler(type, flag);

      Map map;
      try {
         map = FrameProbe.observe(instrumentation, type, path, sampler);
      } finally {
         if (sampler.watch != null) {
            sampler.watch.close();
         }
      }

      map.putAll(sampler.result);
      if (sampler.watch != null) {
         map.put("slowFrameStacks", sampler.watch.stacks);
         map.put("diagnosticWorkerStopped", true);
      }

      map.remove("originalCodeRestored");
      map.put("temporaryTaskHookRemoved", true);
      return map;
   }

   private static final class Sampler implements Predicate<Object> {
      private final RuntimeNamespace names;
      private final MethodHandle active;
      private final StallWatch watch;
      private final long[] intervals = new long[65536];
      private final Map<String, Object> result = new LinkedHashMap<>();
      private final ThreadMXBean threads = (ThreadMXBean)ManagementFactory.getThreadMXBean();
      private long warm;
      private long end;
      private long previous;
      private long started;
      private long allocationStart;
      private long cpuStart;
      private long counterCost;
      private int count;
      private int inactive;
      private boolean sampling;
      private Map<String, Object> initial;

      Sampler(Class<?> type, boolean flag) throws Exception {
         this.names = new RuntimeNamespace(type);
         this.watch = flag ? new StallWatch() : null;
         Class type2 = Class.forName("org.lwjgl.opengl.Display", false, type.getClassLoader());
         this.active = MethodHandles.publicLookup().unreflect(type2.getMethod("isActive")).asType(MethodType.methodType(boolean.class));
      }

      @Override
      public boolean test(Object object) {
         try {
            long time2 = System.nanoTime();
            long time3 = Thread.currentThread().getId();
            if (this.watch != null) {
               this.watch.frame(time2);
            }

            if (this.warm == 0L) {
               this.initial = this.inspect(object);
               this.result.putAll(this.initial);
               this.result.put("ravenLoaded", RuntimeStateProbe.payload(object.getClass()) != null);
               this.counterCost = Long.MAX_VALUE;
               if (this.threads.isThreadAllocatedMemorySupported() && this.threads.isThreadAllocatedMemoryEnabled()) {
                  for (int i = 0; i < 32; i++) {
                     this.threads.getThreadAllocatedBytes(time3);
                  }

                  for (int j = 0; j < 16; j++) {
                     long threadAllocatedBytes = this.threads.getThreadAllocatedBytes(time3);
                     this.counterCost = Math.min(this.counterCost, this.threads.getThreadAllocatedBytes(time3) - threadAllocatedBytes);
                  }
               } else {
                  this.counterCost = 0L;
               }

               this.warm = System.nanoTime() + 2000000000L;
               this.end = this.warm + 6000000000L;
               return false;
            } else {
               if (time2 < this.warm) {
                  return false;
               }

               if (!this.sampling) {
                  this.sampling = true;
                  this.started = this.previous = time2;
                  if (this.watch != null) {
                     this.watch.sample();
                  }

                  this.allocationStart = this.threads.isThreadAllocatedMemorySupported() ? this.threads.getThreadAllocatedBytes(time3) : -1L;
                  this.cpuStart = this.threads.isCurrentThreadCpuTimeSupported() ? this.threads.getCurrentThreadCpuTime() : -1L;
                  return false;
               } else {
                  if (this.count >= this.intervals.length) {
                     throw new IllegalStateException("The benchmark sample buffer is full");
                  }

                  this.intervals[this.count++] = time2 - this.previous;
                  this.previous = time2;
                  if (!(boolean)this.active.invokeExact()) {
                     this.inactive++;
                  }

                  if (time2 < this.end) {
                     return false;
                  }

                  long time4 = this.allocationStart < 0L ? -1L : this.threads.getThreadAllocatedBytes(time3) - this.allocationStart - this.counterCost;
                  long exception = this.cpuStart < 0L ? -1L : this.threads.getCurrentThreadCpuTime() - this.cpuStart;
                  Map map = this.inspect(object);
                  boolean flag2 = this.initial.equals(map);
                  Arrays.sort(this.intervals, 0, this.count);
                  double amount2 = (time2 - this.started) / 1.0E9;
                  this.result.put("samples", this.count);
                  this.result.put("seconds", amount2);
                  this.result.put("fps", this.count / amount2);
                  this.result.put("p50Ms", this.percentile(0.5) / 1000000.0);
                  this.result.put("p95Ms", this.percentile(0.95) / 1000000.0);
                  this.result.put("p99Ms", this.percentile(0.99) / 1000000.0);
                  this.result.put("maxMs", this.intervals[this.count - 1] / 1000000.0);
                  this.result.put("cpuMsPerFrame", exception < 0L ? -1.0 : exception / 1000000.0 / this.count);
                  this.result.put("allocatedBytesPerFrame", time4 < 0L ? -1.0 : (double)time4 / this.count);
                  this.result.put("allocationCounterOverheadBytes", this.counterCost);
                  this.result.put("inactiveFrames", this.inactive);
                  this.result.put("sceneMetadataStable", flag2);
                  int index = ((Number)this.initial.get("fpsLimit")).intValue();
                  this.result
                     .put(
                        "comparisonCandidate",
                        this.watch == null
                           && this.count >= 100
                           && this.inactive == 0
                           && flag2
                           && Boolean.TRUE.equals(this.initial.get("worldPresent"))
                           && Boolean.TRUE.equals(this.initial.get("noScreen"))
                           && (index == 0 || index >= 260)
                     );
                  this.result.put("timingScope", "game-loop wall time; two-second warmup; six-second sample");
                  this.result.put("diagnosticStackSampling", this.watch != null);
                  return true;
               }
            }
         } catch (Throwable exception2) {
            throw new IllegalStateException("The benchmark sample failed", exception2);
         }
      }

      private long percentile(double amount) {
         return this.intervals[(int)((this.count - 1) * amount)];
      }

      private Object field(Object object, String text, String text2, String text3) throws Exception {
         String text4 = this.names.mapFieldName(text, text2, text3);

         for (Class time4 = object.getClass(); time4 != null; time4 = time4.getSuperclass()) {
            try {
               Field threadAllocatedBytes = time4.getDeclaredField(text4);
               threadAllocatedBytes.setAccessible(true);
               return threadAllocatedBytes.get(object);
            } catch (NoSuchFieldException exception) {
            }
         }

         throw new NoSuchFieldException(text + "/" + text2);
      }

      private Map<String, Object> inspect(Object object) throws Exception {
         String time2 = "net/minecraft/client/Minecraft";
         String type2 = "net/minecraft/client/settings/GameSettings";
         LinkedHashMap time3 = new LinkedHashMap();
         time3.put("width", this.field(object, time2, "displayWidth", "I"));
         time3.put("height", this.field(object, time2, "displayHeight", "I"));
         Object text4 = this.field(object, time2, "gameSettings", "Lnet/minecraft/client/settings/GameSettings;");
         time3.put("fpsLimit", this.field(text4, type2, "limitFramerate", "I"));
         time3.put("renderDistance", this.field(text4, type2, "renderDistanceChunks", "I"));
         Object time4 = this.field(object, time2, "theWorld", "Lnet/minecraft/client/multiplayer/WorldClient;");
         time3.put("worldPresent", time4 != null);
         time3.put("noScreen", this.field(object, time2, "currentScreen", "Lnet/minecraft/client/gui/GuiScreen;") == null);
         if (time4 != null) {
            time3.put("players", ((List)this.field(time4, "net/minecraft/world/World", "playerEntities", "Ljava/util/List;")).size());
         }

         Object threadAllocatedBytes = this.field(object, time2, "thePlayer", "Lnet/minecraft/client/entity/EntityPlayerSP;");
         if (threadAllocatedBytes != null) {
            for (String flag2 : new String[]{"posX", "posY", "posZ"}) {
               time3.put(flag2, this.field(threadAllocatedBytes, "net/minecraft/entity/Entity", flag2, "D"));
            }

            for (String exception2 : new String[]{"rotationYaw", "rotationPitch"}) {
               time3.put(exception2, this.field(threadAllocatedBytes, "net/minecraft/entity/Entity", exception2, "F"));
            }
         }

         return time3;
      }
   }
}
