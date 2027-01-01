package io.github.raveninjection.client.discord;

import com.google.gson.JsonObject;
import java.lang.management.ManagementFactory;
import java.util.function.BiConsumer;

public final class DiscordIPC {
   private static volatile BiConsumer<Integer, String> onError = DiscordIPC::defaultError;
   private static volatile Connection connection;
   private static volatile Runnable onReady;
   private static volatile boolean receivedReady;
   private static volatile JsonObject queuedActivity;

   private DiscordIPC() {
   }

   public static void setOnError(BiConsumer<Integer, String> biConsumer) {
      onError = biConsumer;
   }

   public static boolean start(long time, Runnable runnable) {
      stop();
      Connection connection2 = Connection.open(DiscordIPC::onPacket);
      if (connection2 == null) {
         return false;
      }

      connection = connection2;
      onReady = runnable;
      JsonObject jsonObject = new JsonObject();
      jsonObject.addProperty("v", 1);
      jsonObject.addProperty("client_id", Long.toString(time));
      connection2.write(Opcode.Handshake, jsonObject);
      return true;
   }

   public static void setActivity(RichPresence richPresence) {
      queuedActivity = richPresence.toJson();
      if (receivedReady) {
         sendActivity();
      }
   }

   public static void stop() {
      Connection connection2 = connection;
      connection = null;
      receivedReady = false;
      queuedActivity = null;
      onReady = null;
      if (connection2 != null) {
         connection2.close();
      }
   }

   private static void sendActivity() {
      Connection connection2 = connection;
      JsonObject jsonObject = queuedActivity;
      if (connection2 != null && jsonObject != null && receivedReady) {
         JsonObject jsonObject2 = new JsonObject();
         jsonObject2.addProperty("pid", getPid());
         jsonObject2.add("activity", jsonObject);
         JsonObject jsonObject3 = new JsonObject();
         jsonObject3.addProperty("cmd", "SET_ACTIVITY");
         jsonObject3.add("args", jsonObject2);
         connection2.write(Opcode.Frame, jsonObject3);
         queuedActivity = null;
      }
   }

   private static void onPacket(Packet packet) {
      if (packet.opcode() == Opcode.Close) {
         JsonObject jsonObject = packet.data();
         reportError(jsonObject.has("code") ? jsonObject.get("code").getAsInt() : -1, jsonObject.has("message") ? jsonObject.get("message").getAsString() : "Discord IPC closed");
         stop();
      } else if (packet.opcode() == Opcode.Frame) {
         JsonObject jsonObject2 = packet.data();
         if (jsonObject2.has("evt") && "ERROR".equals(jsonObject2.get("evt").getAsString())) {
            JsonObject asJsonObject = jsonObject2.getAsJsonObject("data");
            reportError(asJsonObject.get("code").getAsInt(), asJsonObject.get("message").getAsString());
         } else {
            if (jsonObject2.has("cmd") && "DISPATCH".equals(jsonObject2.get("cmd").getAsString())) {
               receivedReady = true;
               Runnable runnable = onReady;
               if (runnable != null) {
                  runnable.run();
               }

               sendActivity();
            }
         }
      }
   }

   static void connectionClosed() {
      JsonObject jsonObject = new JsonObject();
      jsonObject.addProperty("code", -1);
      jsonObject.addProperty("message", "Discord IPC connection closed");
      onPacket(new Packet(Opcode.Close, jsonObject));
   }

   private static void reportError(int index, String text) {
      BiConsumer biConsumer = onError;
      if (biConsumer != null) {
         biConsumer.accept(index, text);
      } else {
         defaultError(index, text);
      }
   }

   private static int getPid() {
      String name = ManagementFactory.getRuntimeMXBean().getName();
      int index = name.indexOf(64);
      return Integer.parseInt(index < 0 ? name : name.substring(0, index));
   }

   private static void defaultError(int index, String text) {
      System.err.println("Discord IPC error " + index + ": " + text);
   }
}
