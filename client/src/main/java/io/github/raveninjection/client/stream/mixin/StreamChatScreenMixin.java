package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.stream.StreamRenderer;
import io.github.raveninjection.hook.StreamBridge;
import net.minecraft.client.gui.GuiChat;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(GuiChat.class)
public abstract class StreamChatScreenMixin {
   @WrapMethod(method = "drawScreen")
   private void ravenstream$input(int x, int y, float partial, Operation<Void> original) {
      boolean entered = StreamBridge.clean() && StreamRenderer.beginChatInput((GuiChat)(Object)this);

      try {
         original.call(new Object[]{x, y, partial});
      } finally {
         if (entered) {
            StreamRenderer.endChatInput();
         }
      }
   }
}
