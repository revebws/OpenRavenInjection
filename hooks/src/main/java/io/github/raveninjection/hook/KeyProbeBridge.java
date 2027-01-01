package io.github.raveninjection.hook;

public final class KeyProbeBridge {
   public static volatile Runnable restore;
   public static int calls;
   public static int insertDown;
   public static int insertUp;
   public static int insertRepeat;
   public static int insertInactive;
   public static int insertRequested;
   public static int escapeDown;
   public static int unknown;
   private static boolean currentInsert;

   private KeyProbeBridge() {
   }

   public static void reset() {
      unknown = 0;
      escapeDown = 0;
      insertRequested = 0;
      insertInactive = 0;
      insertRepeat = 0;
      insertUp = 0;
      insertDown = 0;
      calls = 0;
   }

   public static void before(int var0, boolean var1, boolean var2, boolean var3) {
      calls++;
      currentInsert = var0 == 210;
      if (var0 == 0) {
         unknown++;
      }

      if (var0 == 1 && var1) {
         escapeDown++;
      }

      if (currentInsert) {
         if (var1) {
            insertDown++;
         } else {
            insertUp++;
         }

         if (var2) {
            insertRepeat++;
         }

         if (!var3) {
            insertInactive++;
         }
      }
   }

   public static void after(boolean var0) {
      if (currentInsert && var0) {
         insertRequested++;
      }
   }
}
