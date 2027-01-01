package com.tires.logging;

import java.util.ArrayDeque;
import java.util.Queue;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ChatComponentText;

public final class TiresLog {
   private static final int MAX_PENDING = 100;
   private static final int MAX_PER_FLUSH = 10;
   private static final Queue<String> PENDING = new ArrayDeque<>();

   private TiresLog() {
   }

   public static void info(String text) {
      enqueue("§b[Tires] §f" + text, "[Tires] " + text);
   }

   public static void warn(String text) {
      enqueue("§b[Tires] §e" + text, "[Tires] WARN " + text);
   }

   public static void error(String text, Throwable throwable) {
      String text2 = text;
      if (throwable != null) {
         String message = throwable.getMessage();
         text2 = message != null && !message.isEmpty() ? text + ": " + message : text + " (" + throwable.getClass().getSimpleName() + ")";
      }

      enqueue("§b[Tires] §c" + text2, "[Tires] ERROR " + text2);
      if (throwable != null) {
         throwable.printStackTrace(System.out);
      }
   }

   private static void enqueue(String text, String text2) {
      System.out.println(text2);
      synchronized (PENDING) {
         while (PENDING.size() >= 100) {
            PENDING.poll();
         }

         PENDING.offer(text);
      }
   }

   public static void flush(Minecraft minecraft) {
      if (minecraft != null && minecraft.thePlayer != null) {
         for (int i = 0; i < 10; i++) {
            String text;
            synchronized (PENDING) {
               text = PENDING.poll();
            }

            if (text == null) {
               return;
            }

            try {
               minecraft.thePlayer.addChatMessage(new ChatComponentText(text));
            } catch (Throwable exception) {
               return;
            }
         }
      }
   }

   public static int pendingCount() {
      synchronized (PENDING) {
         return PENDING.size();
      }
   }
}
