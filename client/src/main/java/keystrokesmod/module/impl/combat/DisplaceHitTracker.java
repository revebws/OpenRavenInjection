package keystrokesmod.module.impl.combat;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class DisplaceHitTracker {
   private static final long HIT_CONFIRMATION_MS = 750L;
   private final Map<UUID, Long> pendingHits = new HashMap<>();
   private final Set<UUID> hitEnemies = new HashSet<>();
   private long lastHitMs;

   void expire(long now, long inactivityMs) {
      if (!this.hitEnemies.isEmpty() && now - this.lastHitMs >= inactivityMs) {
         this.clear();
      }

      this.pendingHits.values().removeIf(sentAt -> now - sentAt >= 750L);
   }

   boolean canDisplace(UUID enemy) {
      return !this.hitEnemies.contains(enemy) && !this.pendingHits.containsKey(enemy);
   }

   void attackSent(UUID enemy, long now) {
      if (this.hitEnemies.contains(enemy)) {
         this.pendingHits.put(enemy, now);
      } else {
         this.pendingHits.putIfAbsent(enemy, now);
      }
   }

   void enemyHurt(UUID enemy, long now) {
      if (this.pendingHits.remove(enemy) != null) {
         this.hitEnemies.add(enemy);
         this.lastHitMs = now;
      }
   }

   void playerHurt(long now) {
      this.lastHitMs = now;
   }

   void clear() {
      this.pendingHits.clear();
      this.hitEnemies.clear();
   }
}
