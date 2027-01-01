package io.github.raveninjection.client.runtime;

import io.github.raveninjection.client.runtime.BedDefenseMaps.Direction;
import io.github.raveninjection.client.runtime.BedDefenseMaps.Location;

public final class BedDefenseMapState {
   private Object session;
   private String map = "";
   private String hiddenMessage = "";
   private Direction direction = Direction.UNKNOWN;
   private int requests;
   private long nextRequest;
   private long deadline;
   private long hideUntil;
   private boolean pending;

   public boolean bind(Object session, long now) {
      if (this.session == session) {
         return false;
      }

      this.session = session;
      this.clear(now);
      return true;
   }

   public void clear(long now) {
      this.map = "";
      this.hiddenMessage = "";
      this.direction = Direction.UNKNOWN;
      this.requests = 0;
      this.pending = false;
      this.nextRequest = now + 1000000000L;
   }

   public void stopRequests() {
      this.pending = false;
   }

   public void observeMap(String map) {
      this.map = map == null ? "" : map.trim();
      this.direction = BedDefenseMaps.direction(this.map);
   }

   public Direction direction() {
      return this.direction;
   }

   public boolean requestDue(long now, boolean bedwars, boolean hypixel) {
      if (bedwars && hypixel && this.map.isEmpty() && this.requests < 2 && now >= this.nextRequest && (!this.pending || now >= this.deadline)) {
         this.pending = true;
         this.requests++;
         this.deadline = now + 5000000000L;
         this.nextRequest = this.deadline + 1000000000L;
         return true;
      } else {
         return false;
      }
   }

   public void accept(Location location, String message, long now) {
      if (this.pending && now <= this.deadline) {
         this.hiddenMessage = message;
         this.hideUntil = now + 5000000000L;
      }

      this.pending = false;
      this.observeMap(location.map());
   }

   public boolean hideResponse(String message, long now) {
      if (now <= this.hideUntil && !this.hiddenMessage.isEmpty() && this.hiddenMessage.equals(message)) {
         this.hiddenMessage = "";
         return true;
      } else {
         return false;
      }
   }
}
