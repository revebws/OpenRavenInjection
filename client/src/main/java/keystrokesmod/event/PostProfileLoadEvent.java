package keystrokesmod.event;

import io.github.raveninjection.client.event.Event;

public class PostProfileLoadEvent extends Event {
   public String profileName;

   public PostProfileLoadEvent(String profileName) {
      this.profileName = profileName;
   }
}
