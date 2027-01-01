package keystrokesmod.module.impl.minigames.opsec;

public final class QuickBuyEditCooldown {
   private static final long COOLDOWN_MS = 3000L;
   private int windowId = Integer.MIN_VALUE;
   private long expiresAt;
   private boolean editObserved;

   public void start(int index, long time) {
      this.windowId = index;
      this.expiresAt = time + 3000L;
      this.editObserved = false;
   }

   public boolean active(int index, long time) {
      return this.windowId == index && time <= this.expiresAt;
   }

   public void observeEdit(int index, long time) {
      if (this.active(index, time)) {
         this.editObserved = true;
      }
   }

   public boolean editSynced(int index, long time) {
      return this.active(index, time) && this.editObserved;
   }

   public void reset() {
      this.windowId = Integer.MIN_VALUE;
      this.expiresAt = 0L;
      this.editObserved = false;
   }
}
