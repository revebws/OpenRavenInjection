package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.stream.StreamRenderer;
import io.github.raveninjection.hook.StreamBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPlayerTabOverlay;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(GuiPlayerTabOverlay.class)
public abstract class StreamTabMixin {
   @WrapMethod(method = "renderPlayerlist")
   private void ravenstream$tab(int width, Scoreboard board, ScoreObjective objective, Operation<Void> original) {
      boolean clean = StreamBridge.clean();
      if (clean) {
         StreamRenderer.beginTab((GuiPlayerTabOverlay)(Object)this);
      } else {
         StreamRenderer.beforeTab((GuiPlayerTabOverlay)(Object)this);
      }

      try {
         original.call(new Object[]{width, board, objective});
      } finally {
         if (clean) {
            StreamRenderer.endTab();
         } else {
            StreamRenderer.afterTab();
         }
      }
   }

   @WrapMethod(method = "drawScoreboardValues")
   private void ravenstream$tabEntry(ScoreObjective objective, int y, String name, int left, int right, NetworkPlayerInfo info, Operation<Void> original) {
      boolean clean = StreamBridge.clean();
      NetworkPlayerInfo previous = StreamRenderer.tabEntry(info, clean);

      try {
         original.call(new Object[]{objective, y, name, left, right, info});
      } finally {
         StreamRenderer.leaveTabEntry(previous);
      }
   }

   @Redirect(method = "drawScoreboardValues", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;getSystemTime()J", ordinal = 0))
   private long ravenstream$tabDamageClock() {
      return StreamRenderer.tabClock(Minecraft.getSystemTime(), StreamBridge.clean(), 0);
   }

   @Redirect(method = "drawScoreboardValues", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;getSystemTime()J", ordinal = 1))
   private long ravenstream$tabHealClock() {
      return StreamRenderer.tabClock(Minecraft.getSystemTime(), StreamBridge.clean(), 1);
   }

   @Redirect(method = "drawScoreboardValues", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;getSystemTime()J", ordinal = 2))
   private long ravenstream$tabExpiryClock() {
      return StreamRenderer.tabClock(Minecraft.getSystemTime(), StreamBridge.clean(), 2);
   }

   @Redirect(method = "drawScoreboardValues", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;getSystemTime()J", ordinal = 3))
   private long ravenstream$tabResetClock() {
      return StreamRenderer.tabClock(Minecraft.getSystemTime(), StreamBridge.clean(), 3);
   }
}
