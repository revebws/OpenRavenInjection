package io.github.raveninjection.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.game.GuiScreenEvent.MouseInputEvent.Post;
import io.github.raveninjection.client.event.game.GuiScreenEvent.MouseInputEvent.Pre;
import io.github.raveninjection.client.runtime.Lifecycle;
import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GuiScreen.class)
public abstract class NativeScreenMixin {
   @ModifyExpressionValue(method = "handleInput", at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Keyboard;next()Z", remap = false))
   private boolean raveninjection$keyboard(boolean next) {
      if (next) {
         Lifecycle.keyboard();
      }

      return next;
   }

   @WrapOperation(method = "handleInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiScreen;handleMouseInput()V"))
   private void raveninjection$mouseInput(GuiScreen screen, Operation<Void> original) {
      if (!NativeEvents.EVENT_BUS.listening(Pre.class) || !NativeEvents.EVENT_BUS.post(new Pre(screen))) {
         original.call(new Object[]{screen});
         if (NativeEvents.EVENT_BUS.listening(Post.class)) {
            NativeEvents.EVENT_BUS.post(new Post(screen));
         }
      }
   }

   @WrapOperation(method = "handleInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiScreen;handleKeyboardInput()V"))
   private void raveninjection$keyInput(GuiScreen screen, Operation<Void> original) {
      if (!NativeEvents.EVENT_BUS.listening(io.github.raveninjection.client.event.game.GuiScreenEvent.KeyboardInputEvent.Pre.class)
         || !NativeEvents.EVENT_BUS.post(new io.github.raveninjection.client.event.game.GuiScreenEvent.KeyboardInputEvent.Pre(screen))) {
         original.call(new Object[]{screen});
         if (NativeEvents.EVENT_BUS.listening(io.github.raveninjection.client.event.game.GuiScreenEvent.KeyboardInputEvent.Post.class)) {
            NativeEvents.EVENT_BUS.post(new io.github.raveninjection.client.event.game.GuiScreenEvent.KeyboardInputEvent.Post(screen));
         }
      }
   }
}
