package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.stream.StreamRenderer;
import io.github.raveninjection.hook.StreamBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(GuiIngame.class)
public abstract class StreamHudMixin {
   @WrapMethod(method = "displayTitle")
   private void ravenstream$title(String title, String subtitle, int fadeIn, int duration, int fadeOut, Operation<Void> original) {
      boolean clean = StreamBridge.clean();
      if (!clean) {
         StreamRenderer.beforeHudMessage((GuiIngame)(Object)this);
      }

      original.call(new Object[]{title, subtitle, fadeIn, duration, fadeOut});
      if (!clean) {
         StreamRenderer.afterHudTitle((GuiIngame)(Object)this, title, subtitle, fadeIn, duration, fadeOut);
      }
   }

   @WrapMethod(method = "setDefaultTitlesTimes")
   private void ravenstream$titleDefaults(Operation<Void> original) {
      boolean clean = StreamBridge.clean();
      if (!clean) {
         StreamRenderer.beforeHudMessage((GuiIngame)(Object)this);
      }

      original.call(new Object[0]);
      if (!clean) {
         StreamRenderer.resetHudTitleTimes((GuiIngame)(Object)this);
      }
   }

   @WrapMethod(method = "setRecordPlaying(Ljava/lang/String;Z)V")
   private void ravenstream$record(String text, boolean playing, Operation<Void> original) {
      boolean clean = StreamBridge.clean();
      if (!clean) {
         StreamRenderer.beforeHudMessage((GuiIngame)(Object)this);
      }

      try {
         original.call(new Object[]{text, playing});
      } finally {
         if (!clean) {
            StreamRenderer.afterHudMessage((GuiIngame)(Object)this);
         }
      }
   }

   @WrapMethod(method = "updateTick")
   private void ravenstream$messageTick(Operation<Void> original) {
      boolean clean = StreamBridge.clean();
      if (!clean) {
         StreamRenderer.beforeHudMessage((GuiIngame)(Object)this);
      }

      original.call(new Object[0]);
      if (!clean) {
         StreamRenderer.tickHudMessages((GuiIngame)(Object)this);
      }
   }

   @WrapMethod(method = "renderGameOverlay")
   private void ravenstream$hud(float partial, Operation<Void> original) {
      boolean clean = StreamBridge.clean();
      if (!clean) {
         StreamRenderer.beforeHud((GuiIngame)(Object)this, partial);
      }

      try {
         original.call(new Object[]{partial});
      } finally {
         if (!clean) {
            StreamRenderer.afterHud((GuiIngame)(Object)this);
         }
      }
   }

   @Redirect(method = "renderPlayerStats", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;getSystemTime()J", ordinal = 0))
   private long ravenstream$damageClock() {
      return StreamRenderer.hudClock(Minecraft.getSystemTime(), StreamBridge.clean(), 0);
   }

   @Redirect(method = "renderPlayerStats", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;getSystemTime()J", ordinal = 1))
   private long ravenstream$healingClock() {
      return StreamRenderer.hudClock(Minecraft.getSystemTime(), StreamBridge.clean(), 1);
   }

   @Redirect(method = "renderPlayerStats", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;getSystemTime()J", ordinal = 2))
   private long ravenstream$expiryClock() {
      return StreamRenderer.hudClock(Minecraft.getSystemTime(), StreamBridge.clean(), 2);
   }

   @Redirect(method = "renderPlayerStats", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;getSystemTime()J", ordinal = 3))
   private long ravenstream$resetClock() {
      return StreamRenderer.hudClock(Minecraft.getSystemTime(), StreamBridge.clean(), 3);
   }
}
