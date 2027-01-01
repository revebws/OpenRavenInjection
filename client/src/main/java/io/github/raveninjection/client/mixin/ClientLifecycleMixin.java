package io.github.raveninjection.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.game.GuiOpenEvent;
import io.github.raveninjection.client.event.game.TickEvent;
import io.github.raveninjection.client.runtime.ClientBootstrap;
import io.github.raveninjection.client.runtime.Lifecycle;
import io.github.raveninjection.client.runtime.NativeInput;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.multiplayer.WorldClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class ClientLifecycleMixin {
   @Inject(method = "startGame", at = @At("RETURN"))
   private void raveninjection$ready(CallbackInfo ci) {
      ClientBootstrap.initializeWhenReady();
   }

   @Inject(method = "runTick", at = @At("HEAD"))
   private void raveninjection$beforeTick(CallbackInfo ci) {
      ClientBootstrap.initializeWhenReady();
      Lifecycle.tick((Minecraft)(Object)this, TickEvent.Phase.START);
   }

   @Inject(method = "runTick", at = @At("RETURN"))
   private void raveninjection$afterTick(CallbackInfo ci) {
      Lifecycle.tick((Minecraft)(Object)this, TickEvent.Phase.END);
   }

   @Inject(method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V", at = @At("HEAD"))
   private void raveninjection$beforeWorld(WorldClient next, String message, CallbackInfo ci) {
      Lifecycle.beforeWorldChange((Minecraft)(Object)this, next);
   }

   @Inject(method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V", at = @At("RETURN"))
   private void raveninjection$afterWorld(WorldClient next, String message, CallbackInfo ci) {
      Lifecycle.worldChanged((Minecraft)(Object)this);
   }

   @Inject(method = "dispatchKeypresses", at = @At("HEAD"))
   private void raveninjection$keys(CallbackInfo ci) {
      Lifecycle.keyboard();
   }

   @ModifyExpressionValue(method = "runTick", at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Keyboard;next()Z", remap = false))
   private boolean raveninjection$keyboard(boolean next) {
      if (next) {
         Lifecycle.keyboard();
      }

      return next;
   }

   @ModifyExpressionValue(method = "runTick", at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;next()Z", remap = false))
   private boolean raveninjection$mouse(boolean available) {
      return NativeInput.filterMouseEvent(available);
   }

   @WrapMethod(method = "displayGuiScreen")
   private void raveninjection$open(GuiScreen screen, Operation<Void> original) {
      if (!NativeEvents.EVENT_BUS.listening(GuiOpenEvent.class)) {
         original.call(new Object[]{screen});
      } else {
         GuiOpenEvent event = new GuiOpenEvent(screen);
         if (!NativeEvents.EVENT_BUS.post(event)) {
            original.call(new Object[]{event.gui});
         }
      }
   }
}
