package keystrokesmod.event;

import io.github.raveninjection.client.event.Event;
import net.minecraft.client.gui.GuiScreen;

public class GuiUpdateEvent extends Event {
   public GuiScreen guiScreen;
   public boolean opened;

   public GuiUpdateEvent(GuiScreen guiScreen, boolean opened) {
      this.guiScreen = guiScreen;
      this.opened = opened;
   }
}
