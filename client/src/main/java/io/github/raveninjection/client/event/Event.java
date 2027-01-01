package io.github.raveninjection.client.event;

public class Event {
   private boolean canceled;
   private Event.Result result = Event.Result.DEFAULT;

   public boolean isCanceled() {
      return this.canceled;
   }

   public void setCanceled(boolean canceled) {
      this.canceled = canceled;
   }

   public boolean isCancelable() {
      return this.getClass().isAnnotationPresent(Cancelable.class);
   }

   public Event.Result getResult() {
      return this.result;
   }

   public void setResult(Event.Result result) {
      this.result = result;
   }

   public enum Result {
      DENY,
      DEFAULT,
      ALLOW;
   }
}
