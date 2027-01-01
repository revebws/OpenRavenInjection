package io.github.raveninjection.client.discord;

import com.google.gson.JsonObject;

public final class RichPresence {
   private String details;
   private String state;
   private long start;

   public void setDetails(String text) {
      this.details = text;
   }

   public void setState(String text) {
      this.state = text;
   }

   public void setStart(long time) {
      this.start = time;
   }

   public JsonObject toJson() {
      JsonObject jsonObject = new JsonObject();
      if (this.details != null) {
         jsonObject.addProperty("details", this.details);
      }

      if (this.state != null) {
         jsonObject.addProperty("state", this.state);
      }

      if (this.start > 0L) {
         JsonObject jsonObject2 = new JsonObject();
         jsonObject2.addProperty("start", this.start);
         jsonObject.add("timestamps", jsonObject2);
      }

      return jsonObject;
   }
}
