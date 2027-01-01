package keystrokesmod.module.impl.other;

import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.NetworkEvent.ClientDisconnectionFromServerEvent;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.play.server.S00PacketKeepAlive;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S32PacketConfirmTransaction;
import net.minecraft.network.play.server.S3FPacketCustomPayload;

public class AntiCheatDetect extends Module {
   private static final int TRANSACTIONS = 5;
   private static final int KEEP_ALIVES = 5;
   private final AntiCheatDetect.Observer observer = new AntiCheatDetect.Observer();

   public AntiCheatDetect() {
      super("AntiCheat Detect", category.other);
      this.registerSetting(new DescriptionSetting("Detects the anticheat of the server."));
      this.closetModule = true;
      NativeEvents.EVENT_BUS.register(this.observer);
   }

   @Override
   public void onEnable() {
      this.alert();
   }

   private void completed() {
      if (this.isEnabled()) {
         mc.addScheduledTask(this::alert);
      }
   }

   private void alert() {
      if (Utils.nullCheck()) {
         ServerData currentServerData = mc.getCurrentServerData();
         AntiCheatDetect.Guess guess2 = this.observer.guess(currentServerData == null ? null : currentServerData.serverIP);
         if (guess2 != null) {
            Utils.sendMessage("&7Detected &b" + guess2.antiCheat.tag + " &7AntiCheat (&b" + guess2.certainty + "%&7 certainty).");
         }
      }
   }

   static int transactionId(int index, short index2) {
      return index == 0 ? index2 : 1073741824 | index << 16 | index2 & 65535;
   }

   enum AntiCheat {
      WATCHDOG("Watchdog", host("hypixel.net")),
      GRIM("Grim", steadyTransactions(-1, 0, 0, 75), steadyTransactions(-1, -5, -1, 40)),
      INTAVE(
         "Intave",
         channel("intave"),
         transactions(85, value -> {
            for (int i : value) {
               if (i >= -32768) {
                  return false;
               }
            }

            return new HashSet<>(differences(value)).size() > 1;
         }),
         steadyTransactions(1, -23767, -23762, 85),
         steadyTransactions(-1, Integer.MIN_VALUE, -3001, 50),
         transactions(50, value -> value.get(0) < -3000 && value.contains(0))
      ),
      VULCAN(
         "Vulcan",
         transactions(90, value -> value.get(1) - value.get(0) != 1 && value.get(1) >= -32768 && value.get(1) <= -32700 && countsBy(value.subList(1, value.size()), 1))
      ),
      MATRIX("Matrix", channel("matrix"), steadyTransactions(1, 95, 105, 60), steadyTransactions(1, -20005, -19995, 60), transactions(50, value -> {
         for (int i : value) {
            if (i < -32768 || i > -1) {
               return false;
            }
         }

         List list3 = differences(value);
         return new HashSet(list3).size() == list3.size();
      })),
      KARHU(
         "Karhu",
         transactions(90, value -> value.get(0) == -32767 && value.get(1) >= -3000 && value.get(1) <= -2995 && countsBy(value.subList(1, value.size()), -1)),
         steadyTransactions(-1, -3000, -2995, 60)
      ),
      VERUS(
         "Verus",
         transactions(60, value -> value.get(0).equals(value.get(1)) && countsBy(value.subList(2, value.size()), 1)),
         steadyTransactions(1, Integer.MIN_VALUE, Integer.MAX_VALUE, 60)
      ),
      POLAR("Polar", transactions(60, value -> {
         List list4 = differences(value);
         if ((Integer)list4.get(0) < 100) {
            return false;
         }

         for (int i = 1; i < list4.size(); i++) {
            if ((Integer)list4.get(i) != -1) {
               return false;
            }
         }

         return true;
      }), steadyTransactions(-1, Integer.MIN_VALUE, Integer.MAX_VALUE, 30), keepAlives(90, value -> {
         int list4 = 0;

         for (long list3 : value) {
            if (list3 >= -32768L && list3 <= -1L) {
               list4++;
            }
         }

         return list4 >= 2;
      }));

      final String tag;
      private final AntiCheatDetect.Evidence[] evidence;

      AntiCheat(String nullxx, AntiCheatDetect.Evidence... nullxxx) {
         this.tag = nullxx;
         this.evidence = nullxxx;
      }

      private Integer certainty(AntiCheatDetect.Observation observation) {
         double i = 1.0;

         for (AntiCheatDetect.Evidence evidence2 : this.evidence) {
            if (evidence2.matches.test(observation)) {
               i *= 1.0 - evidence2.certainty / 100.0;
            }
         }

         return i < 1.0 ? (int)((1.0 - i) * 100.0) : null;
      }

      static AntiCheatDetect.Guess guess(String text, Set<String> set, List<Integer> list, List<Long> list2) {
         HashSet hashSet = new HashSet();

         for (String text2 : set) {
            hashSet.add(namespace(text2));
         }

         int index5 = 0;

         for (AntiCheatDetect.AntiCheat antiCheat : values()) {
            for (AntiCheatDetect.Evidence evidence3 : antiCheat.evidence) {
               if (evidence3.namespace != null && hashSet.contains(evidence3.namespace)) {
                  index5++;
                  break;
               }
            }
         }

         Set set2 = index5 > 1 ? new HashSet() : set;
         AntiCheatDetect.Observation observation2 = new AntiCheatDetect.Observation(text, set2, list, list2);
         AntiCheatDetect.Guess guess2 = null;

         for (AntiCheatDetect.AntiCheat antiCheat2 : values()) {
            Integer integer = antiCheat2.certainty(observation2);
            if (integer != null && (guess2 == null || integer > guess2.certainty)) {
               guess2 = new AntiCheatDetect.Guess(antiCheat2, integer);
            }
         }

         return guess2;
      }

      private static String namespace(String text) {
         int list4 = text.indexOf(58);
         return list4 < 0 ? "minecraft" : text.substring(0, list4).toLowerCase();
      }

      private static AntiCheatDetect.Evidence host(String text) {
         return new AntiCheatDetect.Evidence(100, null, list4 -> list4.address != null && list4.address.toLowerCase().endsWith(text.toLowerCase()));
      }

      private static AntiCheatDetect.Evidence channel(String text) {
         return new AntiCheatDetect.Evidence(95, text, list4 -> {
            for (String list3 : list4.channels) {
               if (namespace(list3).equals(text)) {
                  return true;
               }
            }

            return false;
         });
      }

      private static AntiCheatDetect.Evidence transactions(int index, Predicate<List<Integer>> predicate) {
         return new AntiCheatDetect.Evidence(index, null, value2 -> value2.transactions != null && predicate.test(value2.transactions));
      }

      private static AntiCheatDetect.Evidence steadyTransactions(int index, int index2, int index3, int index4) {
         return transactions(index4, value3 -> value3.get(0) >= index2 && value3.get(0) <= index3 && countsBy(value3, index));
      }

      private static AntiCheatDetect.Evidence keepAlives(int index, Predicate<List<Long>> predicate) {
         return new AntiCheatDetect.Evidence(index, null, value2 -> predicate.test(value2.keepAlives));
      }

      private static List<Integer> differences(List<Integer> list) {
         ArrayList list4 = new ArrayList();

         for (int i = 1; i < list.size(); i++) {
            list4.add((Integer)list.get(i) - (Integer)list.get(i - 1));
         }

         return list4;
      }

      private static boolean countsBy(List<Integer> list, int index) {
         for (int list3 : differences(list)) {
            if (list3 != index) {
               return false;
            }
         }

         return true;
      }
   }

   static final class Evidence {
      final int certainty;
      final String namespace;
      final Predicate<AntiCheatDetect.Observation> matches;

      Evidence(int index, String text, Predicate<AntiCheatDetect.Observation> predicate) {
         this.certainty = index;
         this.namespace = text;
         this.matches = predicate;
      }
   }

   static final class Guess {
      final AntiCheatDetect.AntiCheat antiCheat;
      final int certainty;

      Guess(AntiCheatDetect.AntiCheat antiCheat, int index) {
         this.antiCheat = antiCheat;
         this.certainty = index;
      }
   }

   static final class Observation {
      final String address;
      final Set<String> channels;
      final List<Integer> transactions;
      final List<Long> keepAlives;

      Observation(String text, Set<String> set, List<Integer> list, List<Long> list2) {
         this.address = text;
         this.channels = set;
         this.transactions = list;
         this.keepAlives = list2;
      }
   }

   public final class Observer {
      private final Set<String> channels = new TreeSet<>();
      private final List<Integer> transactions = new ArrayList<>();
      private final List<Long> keepAlives = new ArrayList<>();
      private boolean capturingTransactions;

      @SubscribeEvent
      public void onReceivePacket(ReceivePacketEvent receivePacketEvent) {
         boolean flag = false;
         synchronized (this) {
            if (receivePacketEvent.getPacket() instanceof S3FPacketCustomPayload) {
               S3FPacketCustomPayload packet = (S3FPacketCustomPayload)receivePacketEvent.getPacket();
               String channelName = packet.getChannelName();
               if ("REGISTER".equals(channelName) || "UNREGISTER".equals(channelName)) {
                  byte[] byteValues = new byte[packet.getBufferData().readableBytes()];
                  packet.getBufferData().getBytes(packet.getBufferData().readerIndex(), byteValues);

                  for (String text2 : new String(byteValues, StandardCharsets.UTF_8).split("\u0000")) {
                     if (!text2.isEmpty()) {
                        if ("REGISTER".equals(channelName)) {
                           this.channels.add(text2);
                        } else {
                           this.channels.remove(text2);
                        }
                     }
                  }
               }
            } else if (receivePacketEvent.getPacket() instanceof S32PacketConfirmTransaction) {
               if (this.capturingTransactions) {
                  S32PacketConfirmTransaction packet2 = (S32PacketConfirmTransaction)receivePacketEvent.getPacket();
                  this.transactions.add(AntiCheatDetect.transactionId(packet2.getWindowId(), packet2.getActionNumber()));
                  if (this.transactions.size() >= 5) {
                     this.capturingTransactions = false;
                     flag = true;
                  }
               }
            } else if (receivePacketEvent.getPacket() instanceof S00PacketKeepAlive) {
               if (this.keepAlives.size() < 5) {
                  this.keepAlives.add((long)((S00PacketKeepAlive)receivePacketEvent.getPacket()).func_149134_c());
               }
            } else if (receivePacketEvent.getPacket() instanceof S01PacketJoinGame) {
               this.transactions.clear();
               this.keepAlives.clear();
               this.capturingTransactions = true;
            }
         }

         if (flag) {
            AntiCheatDetect.this.completed();
         }
      }

      @SubscribeEvent
      public void onDisconnect(ClientDisconnectionFromServerEvent clientDisconnectionFromServerEvent) {
         synchronized (this) {
            this.channels.clear();
            this.transactions.clear();
            this.keepAlives.clear();
            this.capturingTransactions = false;
         }
      }

      synchronized AntiCheatDetect.Guess guess(String text) {
         return AntiCheatDetect.AntiCheat.guess(
            text, new TreeSet<>(this.channels), this.transactions.size() >= 5 ? new ArrayList<>(this.transactions) : null, new ArrayList<>(this.keepAlives)
         );
      }
   }
}
