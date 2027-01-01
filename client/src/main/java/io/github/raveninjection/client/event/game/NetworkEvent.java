package io.github.raveninjection.client.event.game;

import io.github.raveninjection.client.event.Event;
import net.minecraft.network.NetworkManager;

public class NetworkEvent extends Event {
   public final NetworkManager manager;

   protected NetworkEvent(NetworkManager manager) {
      this.manager = manager;
   }

   public static final class ClientDisconnectionFromServerEvent extends NetworkEvent {
      public ClientDisconnectionFromServerEvent(NetworkManager manager) {
         super(manager);
      }
   }
}
