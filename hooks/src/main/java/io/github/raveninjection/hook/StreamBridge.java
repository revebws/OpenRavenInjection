package io.github.raveninjection.hook;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamClass;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public final class StreamBridge {
   public static final int ABI = 4;
   private static String loaded;
   private static volatile Thread cleanOwner;
   private static final StreamBridge.RandomState renderRandoms = new StreamBridge.RandomState(-2147483647, -1073741824);
   private static volatile StreamBridge.Worker[] workers = new StreamBridge.Worker[0];
   private static int workerRanges;

   private StreamBridge() {
   }

   public static synchronized void load(String var0) {
      String var1 = new File(var0).getAbsolutePath();
      if (loaded != null) {
         if (!loaded.equals(var1)) {
            throw new IllegalStateException("A different private rendering library is already loaded");
         }
      } else {
         System.load(var1);
         loaded = var1;
      }
   }

   public static boolean clean() {
      return Thread.currentThread() == cleanOwner || worker() != null;
   }

   private static StreamBridge.Worker worker() {
      Thread var0 = Thread.currentThread();

      for (StreamBridge.Worker var4 : workers) {
         if (var4.thread == var0) {
            return var4;
         }
      }

      return null;
   }

   private static StreamBridge.RandomState state() {
      if (Thread.currentThread() == cleanOwner) {
         return renderRandoms;
      }

      StreamBridge.Worker var0 = worker();
      return var0 == null ? null : var0.randoms;
   }

   public static synchronized void beginWorker() {
      if (Thread.currentThread() == cleanOwner || worker() != null) {
         throw new IllegalStateException("A clean worker scope is already active");
      }

      if (workerRanges >= 1024) {
         throw new IllegalStateException("The clean worker entity ranges are exhausted");
      }

      int var0 = -1073741824 + workerRanges++ * 1048576;
      StreamBridge.Worker[] var1 = new StreamBridge.Worker[workers.length + 1];
      System.arraycopy(workers, 0, var1, 0, workers.length);
      var1[workers.length] = new StreamBridge.Worker(Thread.currentThread(), new StreamBridge.RandomState(var0, var0 + 1048576));
      workers = var1;
   }

   public static synchronized void endWorker() {
      StreamBridge.Worker var0 = worker();
      if (var0 == null) {
         throw new IllegalStateException("This thread has no clean worker scope");
      }

      StreamBridge.Worker[] var1 = new StreamBridge.Worker[workers.length - 1];
      int var2 = 0;

      for (StreamBridge.Worker var6 : workers) {
         if (var6 != var0) {
            var1[var2++] = var6;
         }
      }

      workers = var1;
   }

   public static void resetRandoms() {
      if (cleanOwner == null && workers.length == 0) {
         renderRandoms.randoms.clear();
         renderRandoms.clearLast();

         while (renderRandoms.retired.poll() != null) {
         }
      } else {
         throw new IllegalStateException("Cannot reset random state during clean rendering");
      }
   }

   public static void beginClean() {
      if (cleanOwner == null && worker() == null) {
         cleanOwner = Thread.currentThread();
      } else {
         throw new IllegalStateException("A clean render pass is already active");
      }
   }

   public static void endClean() {
      if (Thread.currentThread() != cleanOwner) {
         throw new IllegalStateException("The clean render pass belongs to another thread");
      }

      renderRandoms.clearLast();
      cleanOwner = null;
   }

   public static double mathRandom() {
      StreamBridge.RandomState var0 = state();
      return var0 == null ? Math.random() : var0.math.nextDouble();
   }

   public static Random newRandom() {
      StreamBridge.RandomState var0 = state();
      return var0 == null ? new Random() : new StreamBridge.CleanRandom(var0.math.nextLong());
   }

   public static UUID randomUuid() {
      StreamBridge.RandomState var0 = state();
      if (var0 == null) {
         return UUID.randomUUID();
      }

      long var1 = var0.math.nextLong() & -61441L | 16384L;
      long var3 = var0.math.nextLong() & 4611686018427387903L | Long.MIN_VALUE;
      return new UUID(var1, var3);
   }

   public static int entityCounter() {
      StreamBridge.RandomState var0 = state();
      return (var0 == null ? renderRandoms : var0).entity;
   }

   public static void entityCounter(int var0) {
      StreamBridge.RandomState var1 = state();
      if (var1 != null && var0 >= var1.firstEntity && var0 < var1.entityLimit) {
         var1.entity = var0;
      } else {
         throw new IllegalStateException("Invalid clean entity counter update");
      }
   }

   public static Random random(Random var0) {
      return random(var0, false, 0L);
   }

   public static Random seededRandom(Random var0, long var1) {
      return random(var0, true, var1);
   }

   private static Random random(Random var0, boolean var1, long var2) {
      StreamBridge.RandomState var4 = state();
      return var4 != null && var0 != null && !(var0 instanceof StreamBridge.CleanRandom) ? var4.random(var0, var1, var2) : var0;
   }

   private static Random copy(Random var0) {
      Class var1 = var0.getClass();
      final ClassLoader var2 = var1.getClassLoader();

      try {
         ByteArrayOutputStream var3 = new ByteArrayOutputStream(128);
         ObjectOutputStream var4 = new ObjectOutputStream(var3);

         try {
            var4.writeObject(var0);
         } catch (Throwable var10) {
            try {
               var4.close();
            } catch (Throwable var8) {
               var10.addSuppressed(var8);
            }

            throw var10;
         }

         var4.close();
         ObjectInputStream var12 = new ObjectInputStream(new ByteArrayInputStream(var3.toByteArray())) {
            @Override
            protected Class<?> resolveClass(ObjectStreamClass var1) throws IOException, ClassNotFoundException {
               if (var2 != null) {
                  try {
                     return Class.forName(var1.getName(), false, var2);
                  } catch (ClassNotFoundException var3x) {
                  }
               }

               return super.resolveClass(var1);
            }
         };

         Random var6;
         try {
            Object var5 = var12.readObject();
            var6 = var5.getClass() == var1 ? (Random)var5 : null;
         } catch (Throwable var9) {
            try {
               var12.close();
            } catch (Throwable var7) {
               var9.addSuppressed(var7);
            }

            throw var9;
         }

         var12.close();
         return var6;
      } catch (Exception var11) {
         return null;
      }
   }

   public static native long open(String var0, int var1, int var2);

   public static native boolean submit(long var0, int var2, int var3, int var4);

   public static native int state(long var0);

   public static native long[] counters(long var0);

   public static native void close(long var0);

   private static final class CleanRandom extends Random {
      private static final long serialVersionUID = 1L;

      CleanRandom(long var1) {
         super(var1);
      }
   }

   private static final class RandomKey extends WeakReference<Random> {
      private final int hash;

      RandomKey(Random var1, ReferenceQueue<Random> var2) {
         super(var1, var2);
         this.hash = System.identityHashCode(var1);
      }

      @Override
      public int hashCode() {
         return this.hash;
      }

      @Override
      public boolean equals(Object var1) {
         if (this == var1) {
            return true;
         }

         Random var2 = this.get();
         return var2 != null && var1 instanceof StreamBridge.RandomKey && var2 == ((StreamBridge.RandomKey)var1).get();
      }
   }

   private static final class RandomLookup {
      Random value;

      private RandomLookup() {
      }

      @Override
      public int hashCode() {
         return System.identityHashCode(this.value);
      }

      @Override
      public boolean equals(Object var1) {
         return var1 instanceof StreamBridge.RandomKey && this.value == ((StreamBridge.RandomKey)var1).get();
      }
   }

   private static final class RandomState {
      final Random math = new Random(6800995791284996941L ^ System.nanoTime());
      final ReferenceQueue<Random> retired = new ReferenceQueue<>();
      final Map<StreamBridge.RandomKey, Random> randoms = new HashMap<>();
      final StreamBridge.RandomLookup lookup = new StreamBridge.RandomLookup();
      final int firstEntity;
      final int entityLimit;
      int entity;
      Random lastSource;
      Random lastRandom;

      RandomState(int var1, int var2) {
         this.firstEntity = var1;
         this.entity = var1;
         this.entityLimit = var2;
      }

      void clearLast() {
         this.lastSource = this.lastRandom = null;
         this.lookup.value = null;
      }

      Random random(Random var1, boolean var2, long var3) {
         if (var1 == this.lastSource) {
            return this.lastRandom;
         }

         StreamBridge.RandomKey var5;
         while ((var5 = (StreamBridge.RandomKey)this.retired.poll()) != null) {
            this.randoms.remove(var5);
         }

         this.lookup.value = var1;
         Random var6 = this.randoms.get(this.lookup);
         if (var6 == null) {
            var6 = var2 && var1.getClass() == Random.class ? new StreamBridge.CleanRandom(var3) : StreamBridge.copy(var1);
            if (var6 == null) {
               var6 = new StreamBridge.CleanRandom(var2 ? var3 : this.math.nextLong());
            }

            this.randoms.put(new StreamBridge.RandomKey(var1, this.retired), var6);
         }

         this.lastSource = var1;
         this.lastRandom = var6;
         this.lookup.value = null;
         return var6;
      }
   }

   private static final class Worker {
      final Thread thread;
      final StreamBridge.RandomState randoms;

      Worker(Thread var1, StreamBridge.RandomState var2) {
         this.thread = var1;
         this.randoms = var2;
      }
   }
}
