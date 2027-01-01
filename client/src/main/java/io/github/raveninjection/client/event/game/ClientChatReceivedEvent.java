package io.github.raveninjection.client.event.game;

import io.github.raveninjection.client.event.Cancelable;
import io.github.raveninjection.client.event.Event;
import net.minecraft.util.IChatComponent;

@Cancelable
public final class ClientChatReceivedEvent extends Event {
   public final byte type;
   public IChatComponent message;

   public ClientChatReceivedEvent(byte type, IChatComponent message) {
      this.type = type;
      this.message = message;
   }
}
