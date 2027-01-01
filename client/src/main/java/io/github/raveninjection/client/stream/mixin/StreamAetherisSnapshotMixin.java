package io.github.raveninjection.client.stream.mixin;

import io.github.raveninjection.client.stream.StreamRenderer;
import io.github.raveninjection.hook.StreamBridge;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.gui.GuiNewChat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = "dev.aetheris.mc189.replay.Snapshot", remap = false)
public abstract class StreamAetherisSnapshotMixin {
   @Redirect(method = "chat", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiIngame;getChatGUI()Lnet/minecraft/client/gui/GuiNewChat;"))
   private static GuiNewChat ravenstream$recordChat(GuiIngame hud) {
      GuiNewChat actual = hud.getChatGUI();
      if (StreamBridge.clean()) {
         GuiNewChat natural = StreamRenderer.chatDrawing(actual);
         if (natural != null) {
            return natural;
         }
      }

      return actual;
   }
}
