package io.github.raveninjection.client.runtime;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.IChatComponent;

public final class ChatMessageRuntime {
   private static volatile ChatMessageRuntime.Observer observer;

   private ChatMessageRuntime() {
   }

   public static void observe(ChatMessageRuntime.Observer value) {
      observer = value;
   }

   public static void message(EntityPlayer player, IChatComponent message) {
      ChatMessageRuntime.Observer value = observer;
      if (value == null) {
         player.addChatMessage(message);
      } else {
         value.beginPrivate(message);

         try {
            player.addChatMessage(message);
         } finally {
            value.endPrivate();
         }
      }
   }

   public interface Observer {
      void beginPrivate(IChatComponent iChatComponent);

      void endPrivate();
   }
}
