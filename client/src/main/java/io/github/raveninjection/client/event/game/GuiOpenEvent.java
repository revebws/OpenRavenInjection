package io.github.raveninjection.client.event.game;

import io.github.raveninjection.client.event.Cancelable;
import io.github.raveninjection.client.event.Event;
import net.minecraft.client.gui.GuiScreen;

@Cancelable
public final class GuiOpenEvent extends Event {
   public GuiScreen gui;

   public GuiOpenEvent(GuiScreen gui) {
      this.gui = gui;
   }
}
