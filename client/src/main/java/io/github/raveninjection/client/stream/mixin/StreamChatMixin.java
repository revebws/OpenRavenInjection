package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.stream.StreamRenderer;
import io.github.raveninjection.hook.StreamBridge;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.util.IChatComponent;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(GuiNewChat.class)
public abstract class StreamChatMixin {
   @WrapMethod(method = "drawChat")
   private void ravenstream$draw(int counter, Operation<Void> original) {
      GuiNewChat mirror = StreamBridge.clean() ? StreamRenderer.chatDrawing((GuiNewChat)(Object)this) : null;
      if (mirror == null) {
         original.call(new Object[]{counter});
      } else {
         mirror.drawChat(counter);
      }
   }

   @WrapMethod(method = "getChatComponent")
   private IChatComponent ravenstream$component(int x, int y, Operation<IChatComponent> original) {
      GuiNewChat mirror = StreamBridge.clean() ? StreamRenderer.chatDrawing((GuiNewChat)(Object)this) : null;
      return mirror == null ? (IChatComponent)original.call(new Object[]{x, y}) : mirror.getChatComponent(x, y);
   }

   @WrapMethod(method = "setChatLine")
   private void ravenstream$line(IChatComponent message, int id, int counter, boolean refresh, Operation<Void> original) {
      int cookie = StreamBridge.clean() ? 0 : StreamRenderer.beginChat((GuiNewChat)(Object)this, message);

      try {
         original.call(new Object[]{message, id, counter, refresh});
      } finally {
         StreamRenderer.endChat((GuiNewChat)(Object)this, cookie, 1, message, id, counter, refresh);
      }
   }

   @WrapMethod(method = "clearChatMessages")
   private void ravenstream$clear(Operation<Void> original) {
      int cookie = StreamBridge.clean() ? 0 : StreamRenderer.beginChat((GuiNewChat)(Object)this, null);

      try {
         original.call(new Object[0]);
      } finally {
         StreamRenderer.endChat((GuiNewChat)(Object)this, cookie, 2, null, 0, 0, false);
      }
   }

   @WrapMethod(method = "refreshChat")
   private void ravenstream$refresh(Operation<Void> original) {
      int cookie = StreamBridge.clean() ? 0 : StreamRenderer.beginChat((GuiNewChat)(Object)this, null);

      try {
         original.call(new Object[0]);
      } finally {
         StreamRenderer.endChat((GuiNewChat)(Object)this, cookie, 3, null, 0, 0, false);
      }
   }

   @WrapMethod(method = "deleteChatLine")
   private void ravenstream$delete(int id, Operation<Void> original) {
      int cookie = StreamBridge.clean() ? 0 : StreamRenderer.beginChat((GuiNewChat)(Object)this, null);

      try {
         original.call(new Object[]{id});
      } finally {
         StreamRenderer.endChat((GuiNewChat)(Object)this, cookie, 4, null, id, 0, false);
      }
   }

   @WrapMethod(method = "scroll")
   private void ravenstream$scroll(int lines, Operation<Void> original) {
      int cookie = StreamBridge.clean() ? 0 : StreamRenderer.beginChat((GuiNewChat)(Object)this, null);

      try {
         original.call(new Object[]{lines});
      } finally {
         StreamRenderer.endChat((GuiNewChat)(Object)this, cookie, 5, null, lines, 0, false);
      }
   }

   @WrapMethod(method = "resetScroll")
   private void ravenstream$reset(Operation<Void> original) {
      int cookie = StreamBridge.clean() ? 0 : StreamRenderer.beginChat((GuiNewChat)(Object)this, null);

      try {
         original.call(new Object[0]);
      } finally {
         StreamRenderer.endChat((GuiNewChat)(Object)this, cookie, 6, null, 0, 0, false);
      }
   }
}
