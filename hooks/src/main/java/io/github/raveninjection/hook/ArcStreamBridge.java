package io.github.raveninjection.hook;

import java.io.File;

public final class ArcStreamBridge {
   public static final int ABI = 1;
   private static String loaded;

   private ArcStreamBridge() {
   }

   public static synchronized void load(String var0) {
      String var1 = new File(var0).getAbsolutePath();
      if (loaded != null) {
         if (!loaded.equals(var1)) {
            throw new IllegalStateException("Restart Minecraft before replacing the ARC presentation library");
         }
      } else {
         System.load(var1);
         loaded = var1;
      }
   }

   public static native long open(String var0, long var1, long var3, int var5, int var6);

   public static native long[] images(long var0, int var2, int var3);

   public static native int acquire(long var0);

   public static native boolean poll(long var0);

   public static native void cancel(long var0, int var2);

   public static native boolean submit(long var0, int var2, long var3, int var5, int var6);

   public static native long[] counters(long var0);

   public static native int state(long var0);

   public static native void close(long var0);
}
