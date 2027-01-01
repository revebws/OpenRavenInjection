package keystrokesmod.event;

import io.github.raveninjection.client.event.Cancelable;
import io.github.raveninjection.client.event.Event;

@Cancelable
public class KeyPressEvent extends Event {
   public char typedChar;
   public int keyCode;

   public KeyPressEvent(char typedChar, int keyCode) {
      this.typedChar = typedChar;
      this.keyCode = keyCode;
   }
}
