package io.github.raveninjection.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import io.github.raveninjection.client.event.game.GuiScreenEvent.DrawScreenEvent.Post;
import io.github.raveninjection.client.event.game.GuiScreenEvent.DrawScreenEvent.Pre;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import io.github.raveninjection.client.runtime.Lifecycle;
import keystrokesmod.utility.CameraFrustum;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class NativeFrameMixin {
   @Inject(method = "updateCameraAndRender", at = @At("HEAD"))
   private void raveninjection$beforeFrame(float partial, long finish, CallbackInfo ci) {
      if (Lifecycle.initialized() && NativeEvents.EVENT_BUS.listening(RenderTickEvent.class)) {
         NativeEvents.EVENT_BUS.post(new RenderTickEvent(Phase.START, partial));
      }
   }

   @Inject(method = "updateCameraAndRender", at = @At("RETURN"))
   private void raveninjection$afterFrame(float partial, long finish, CallbackInfo ci) {
      if (Lifecycle.initialized() && NativeEvents.EVENT_BUS.listening(RenderTickEvent.class)) {
         NativeEvents.EVENT_BUS.post(new RenderTickEvent(Phase.END, partial));
      }
   }

   @Inject(method = "renderWorldPass", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/EntityRenderer;renderHand:Z", opcode = 180))
   private void raveninjection$world(int pass, float partial, long finish, CallbackInfo ci) {
      CameraFrustum.captureFromGl();
      if (NativeEvents.EVENT_BUS.listening(RenderWorldLastEvent.class)) {
         try {
            NativeEvents.EVENT_BUS.post(new RenderWorldLastEvent(Minecraft.getMinecraft().renderGlobal, partial));
         } finally {
            GlStateManager.resetColor();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
         }
      }
   }

   @WrapOperation(method = "updateCameraAndRender", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiScreen;drawScreen(IIF)V"))
   private void raveninjection$screen(GuiScreen gui, int x, int y, float partial, Operation<Void> original) {
      if (!NativeEvents.EVENT_BUS.listening(Pre.class) || !NativeEvents.EVENT_BUS.post(new Pre(gui, x, y, partial))) {
         original.call(new Object[]{gui, x, y, partial});
         if (NativeEvents.EVENT_BUS.listening(Post.class)) {
            NativeEvents.EVENT_BUS.post(new Post(gui, x, y, partial));
         }
      }
   }
}
