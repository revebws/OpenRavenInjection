package io.github.raveninjection.client.event.game;

import io.github.raveninjection.client.event.Cancelable;
import io.github.raveninjection.client.event.Event;
import org.lwjgl.input.Mouse;

@Cancelable
public final class MouseEvent extends Event {
   public int button = -1;
   public int dx;
   public int dy;
   public int x;
   public int y;
   public int dwheel;
   public boolean buttonstate;
   public long nanoseconds;

   public static MouseEvent current() {
      MouseEvent event = new MouseEvent();
      event.button = Mouse.getEventButton();
      event.buttonstate = Mouse.getEventButtonState();
      event.dx = Mouse.getEventDX();
      event.dy = Mouse.getEventDY();
      event.x = Mouse.getEventX();
      event.y = Mouse.getEventY();
      event.dwheel = Mouse.getEventDWheel();
      event.nanoseconds = Mouse.getEventNanoseconds();
      return event;
   }
}
