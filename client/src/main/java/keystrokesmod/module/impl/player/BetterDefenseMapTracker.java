package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.runtime.BedDefenseMapState;
import io.github.raveninjection.client.runtime.BedDefenseMaps;
import io.github.raveninjection.client.runtime.GamePackets;
import java.util.List;
import keystrokesmod.mixin.impl.accessor.IAccessorGuiPlayerTabOverlay;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.server.S02PacketChat;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

final class BetterDefenseMapTracker {
   private final BetterDefense owner;
   private final BedDefenseMapState state = new BedDefenseMapState();
   private long nextPoll;

   BetterDefenseMapTracker(BetterDefense owner) {
      this.owner = owner;
   }

   private void bind(World world, long now) {
      if (this.state.bind(world, now)) {
         this.nextPoll = 0L;
      }
   }

   void reset() {
      this.bind(null, System.nanoTime());
   }

   void stopRequests() {
      this.state.stopRequests();
   }

   BedDefenseMaps.Direction direction(World world) {
      this.bind(world, System.nanoTime());
      return this.state.direction();
   }

   void tick() {
      Minecraft mc = Minecraft.getMinecraft();
      long now = System.nanoTime();
      this.bind(mc.theWorld, now);
      if (mc.theWorld != null && mc.thePlayer != null && now >= this.nextPoll) {
         this.nextPoll = now + 1000000000L;
         ScoreObjective objective = mc.theWorld.getScoreboard().getObjectiveInDisplaySlot(1);
         if (objective != null) {
            if (!BedDefenseMaps.normalize(objective.getDisplayName()).contains("bedwars")) {
               this.state.clear(now);
            } else {
               List<String> lines = Utils.getSidebarLines();
               boolean hypixel = mc.getCurrentServerData() != null && BedDefenseMaps.hypixelHost(mc.getCurrentServerData().serverIP);
               String found = null;

               for (String line : lines) {
                  String map = BedDefenseMaps.mapLine(line);
                  if (map != null && !map.isEmpty()) {
                     found = map;
                  }

                  if (Utils.stripColor(line).trim().equalsIgnoreCase("www.hypixel.net")) {
                     hypixel = true;
                  }
               }

               if (found == null && mc.ingameGUI != null) {
                  IAccessorGuiPlayerTabOverlay tab = (IAccessorGuiPlayerTabOverlay)mc.ingameGUI.getTabList();
                  found = tabMap(tab.getHeader());
                  if (found == null) {
                     found = tabMap(tab.getFooter());
                  }
               }

               if (found != null) {
                  this.state.observeMap(found);
               }

               if (this.state.requestDue(now, true, hypixel && !mc.isSingleplayer())) {
                  mc.thePlayer.sendChatMessage("/locraw");
               }
            }
         }
      }
   }

   private static String tabMap(IChatComponent text) {
      if (text == null) {
         return null;
      }

      for (String line : text.getUnformattedText().split("\\n")) {
         String map = BedDefenseMaps.mapLine(line);
         if (map != null && !map.isEmpty()) {
            return map;
         }
      }

      return null;
   }

   void receive(S02PacketChat packet) {
      if (packet.getType() != 2) {
         String message = packet.getChatComponent().getUnformattedText();
         BedDefenseMaps.Location location = BedDefenseMaps.location(message);
         if (location != null) {
            Minecraft mc = Minecraft.getMinecraft();
            World world = mc.theWorld;
            long generation = GamePackets.generation();
            mc.addScheduledTask(() -> {
               if (this.owner.isEnabled() && this.owner.endstone.isToggled() && mc.theWorld == world && GamePackets.generation() == generation) {
                  long now = System.nanoTime();
                  this.bind(world, now);
                  this.state.accept(location, message, now);
               }
            });
         }
      }
   }

   boolean hideResponse(String message) {
      Minecraft mc = Minecraft.getMinecraft();
      long now = System.nanoTime();
      this.bind(mc.theWorld, now);
      return this.state.hideResponse(message, now);
   }
}
