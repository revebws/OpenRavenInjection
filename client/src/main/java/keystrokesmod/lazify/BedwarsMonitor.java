package keystrokesmod.lazify;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import keystrokesmod.lazify.bridge.LazifyPlatform.Minecraft;

final class BedwarsMonitor {
   private final LegacyGameplayTracker tracker = new LegacyGameplayTracker();

   void tick(Minecraft client, LazifyConfig config, PlayerStatsService statsService) {
      this.tracker.tick(client, config, statsService);
   }

   List<BedwarsMonitor.PlayerRow> players() {
      return this.tracker.players();
   }

   boolean inBedwars() {
      return this.tracker.inBedwars();
   }

   boolean isLobby() {
      return this.tracker.isLobby();
   }

   void onMessage(String plainText) {
      this.tracker.onMessage(plainText);
   }

   void onPartyDetectorPlayerJoin(String playerName) {
      this.tracker.onPartyDetectorPlayerJoin(playerName);
   }

   boolean shouldHideMessage(String plainText) {
      return this.tracker.shouldHideMessage(plainText);
   }

   void onWorldChange() {
      this.tracker.onWorldChange();
   }

   void clearOverlay() {
      this.tracker.clearOverlay();
   }

   void refreshNow() {
      this.tracker.refreshNow();
   }

   Set<String> partyMembers() {
      return this.tracker.partyMembers();
   }

   record PlayerRow(UUID uuid, String name, int ping, boolean self, String team, int encounters, LegacyPlayerStats stats, String tag, long joinedAtMillis) {
   }
}
