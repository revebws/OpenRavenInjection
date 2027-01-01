package keystrokesmod.mixin.impl.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.raveninjection.client.event.NativeEvents;
import keystrokesmod.event.ClickMouseEvent;
import keystrokesmod.event.GameTickEvent;
import keystrokesmod.event.GuiUpdateEvent;
import keystrokesmod.event.KeyEvent;
import keystrokesmod.event.PostEntityUpdateStepEvent;
import keystrokesmod.event.PostMouseSelectionEvent;
import keystrokesmod.event.PostRightClickMouseEvent;
import keystrokesmod.event.PreAttackEvent;
import keystrokesmod.event.PreEntityUpdateStepEvent;
import keystrokesmod.event.PreInputEvent;
import keystrokesmod.event.PrePlayerInteractEvent;
import keystrokesmod.event.PreSlotScrollEvent;
import keystrokesmod.event.RightClickDelayTickEvent;
import keystrokesmod.event.RightClickMouseEvent;
import keystrokesmod.event.RunGameLoopEvent;
import keystrokesmod.event.SlotUpdateEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.player.BedAura;
import keystrokesmod.module.impl.player.FastMine;
import keystrokesmod.module.impl.render.Freelook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Timer;
import org.lwjgl.input.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MixinMinecraft {
   @WrapOperation(method = "runGameLoop", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Timer;updateTimer()V"))
   private void augustus$frame(Timer timer, Operation<Void> original) {
      original.call(new Object[]{timer});
      if (ModuleManager.backtrack != null) {
         ModuleManager.backtrack.onAugustusFrame(timer.elapsedTicks);
      }
   }

   @WrapOperation(method = "runGameLoop", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;updateCameraAndRender(FJ)V"))
   private void augustus$renderFrame(EntityRenderer renderer, float partial, long time, Operation<Void> original) {
      if (ModuleManager.backtrack == null || !ModuleManager.backtrack.skipsAugustusRender()) {
         original.call(new Object[]{renderer, partial, time});
      }
   }

   @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;getMouseOver(F)V", shift = Shift.BEFORE))
   public void onBeforeGetMouseOver(CallbackInfo ci) {
      RotationHelper.get().updateServerRotations();
   }

   @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;getMouseOver(F)V", shift = Shift.AFTER))
   public void onRunTickMouseOver(CallbackInfo ci) {
      if (ModuleManager.autoblock != null) {
         ModuleManager.autoblock.onRunTickMouseOver();
      }

      NativeEvents.EVENT_BUS.post(new PostMouseSelectionEvent());
   }

   @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/EntityPlayerSP;isUsingItem()Z", ordinal = 0))
   private void injectBeforeChatVisibility(CallbackInfo ci) {
      keystrokesmod.module.impl.movement.Timer.flushPendingActions();
      NativeEvents.EVENT_BUS.post(new PrePlayerInteractEvent());
   }

   @WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/settings/KeyBinding;isKeyDown()Z"))
   private boolean raven$hypixelAutoBlockUseKey(KeyBinding key, Operation<Boolean> original) {
      Minecraft mc = (Minecraft)(Object)this;
      if (mc.gameSettings != null && key == mc.gameSettings.keyBindUseItem && ModuleManager.autoblock != null) {
         if (ModuleManager.autoblock.shouldForceUseDown()) {
            return true;
         }

         if (ModuleManager.autoblock.shouldSuppressUseDown()) {
            return false;
         }
      }

      return (Boolean)original.call(new Object[]{key});
   }

   @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;dispatchKeypresses()V"))
   private void injectBeforeDispatchKeypresses(CallbackInfo ci) {
      NativeEvents.EVENT_BUS
         .post(
            new KeyEvent(
               Keyboard.getKeyName(Keyboard.getEventKey()), Keyboard.getEventKey(), Keyboard.getEventKeyState(), Minecraft.getMinecraft().currentScreen != null
            )
         );
   }

   @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/profiler/Profiler;endStartSection(Ljava/lang/String;)V", ordinal = 2))
   private void onRunTick(CallbackInfo ci) {
      NativeEvents.EVENT_BUS.post(new PreInputEvent());
   }

   @Inject(method = "runGameLoop", at = @At("HEAD"))
   public void onRunGameLoop(CallbackInfo ci) {
      NativeEvents.EVENT_BUS.post(new RunGameLoopEvent());
   }

   @Inject(method = "clickMouse", at = @At("HEAD"), cancellable = true)
   public void injectClickMouse(CallbackInfo ci) {
      if (!keystrokesmod.module.impl.movement.Timer.allowAttack()) {
         ci.cancel();
      } else {
         Minecraft mc = (Minecraft)(Object)this;
         MovingObjectPosition mop = mc.objectMouseOver;
         PreAttackEvent preAttack = new PreAttackEvent(mop);
         NativeEvents.EVENT_BUS.post(preAttack);
         if (preAttack.isCanceled()) {
            ci.cancel();
         } else {
            NativeEvents.EVENT_BUS.post(new ClickMouseEvent());
         }
      }
   }

   @Inject(method = "rightClickMouse", at = @At("HEAD"), cancellable = true)
   public void injectRightClickMouse(CallbackInfo ci) {
      if (!keystrokesmod.module.impl.movement.Timer.allowUse()) {
         ci.cancel();
      } else {
         RightClickMouseEvent event = new RightClickMouseEvent();
         NativeEvents.EVENT_BUS.post(event);
         if (event.isCanceled()) {
            ci.cancel();
         }
      }
   }

   @Inject(method = "runTick", at = @At("HEAD"))
   public void onRunTickStart(CallbackInfo ci) {
      if (ModuleManager.velocity != null) {
         ModuleManager.velocity.beginClientTick();
      }

      keystrokesmod.module.impl.movement.Timer.beginClientTick();
      NativeEvents.EVENT_BUS.post(new GameTickEvent());
   }

   @Inject(method = "runTick", at = @At("RETURN"))
   public void onRunTickEnd(CallbackInfo ci) {
      if (ModuleManager.velocity != null) {
         ModuleManager.velocity.finishClientTick();
      }
   }

   @Inject(method = "sendClickBlockToController", at = @At("HEAD"), cancellable = true)
   private void raven$gateBlockAttack(boolean attack, CallbackInfo ci) {
      if (attack && !keystrokesmod.module.impl.movement.Timer.shouldProcessPlayerActions()) {
         ci.cancel();
      }
   }

   @Inject(method = "rightClickMouse", at = @At("RETURN"))
   public void postRightClickMouse(CallbackInfo ci) {
      NativeEvents.EVENT_BUS.post(new PostRightClickMouseEvent());
   }

   @Inject(
      method = "runTick",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/profiler/Profiler;startSection(Ljava/lang/String;)V", ordinal = 0, shift = Shift.BEFORE)
   )
   public void onRunTickAfterRightClickDelay(CallbackInfo ci) {
      NativeEvents.EVENT_BUS.post(new RightClickDelayTickEvent());
   }

   @Redirect(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/PlayerControllerMP;updateController()V"))
   private void raven$timerUpdateController(PlayerControllerMP controller) {
      for (int i = 0; i < keystrokesmod.module.impl.movement.Timer.getWorldUpdateCount(); i++) {
         controller.updateController();
      }
   }

   @Redirect(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;updateRenderer()V"))
   private void raven$timerUpdateRenderer(EntityRenderer renderer) {
      for (int i = 0; i < keystrokesmod.module.impl.movement.Timer.getWorldUpdateCount(); i++) {
         renderer.updateRenderer();
      }
   }

   @Redirect(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/RenderGlobal;updateClouds()V"))
   private void raven$timerUpdateClouds(RenderGlobal renderer) {
      for (int i = 0; i < keystrokesmod.module.impl.movement.Timer.getWorldUpdateCount(); i++) {
         renderer.updateClouds();
      }
   }

   @Redirect(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/WorldClient;updateEntities()V"))
   private void raven$timerUpdateEntities(WorldClient world) {
      for (int i = 0; i < keystrokesmod.module.impl.movement.Timer.getWorldUpdateCount(); i++) {
         NativeEvents.EVENT_BUS.post(new PreEntityUpdateStepEvent());
         world.updateEntities();
         NativeEvents.EVENT_BUS.post(new PostEntityUpdateStepEvent());
      }
   }

   @Redirect(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/WorldClient;tick()V"))
   private void raven$timerTickWorld(WorldClient world) {
      for (int i = 0; i < keystrokesmod.module.impl.movement.Timer.getWorldUpdateCount(); i++) {
         world.tick();
      }
   }

   @Redirect(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/EffectRenderer;updateEffects()V"))
   private void raven$timerUpdateEffects(EffectRenderer renderer) {
      for (int i = 0; i < keystrokesmod.module.impl.movement.Timer.getWorldUpdateCount(); i++) {
         renderer.updateEffects();
      }
   }

   @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;sendClickBlockToController(Z)V", shift = Shift.BEFORE))
   private void raven$fastMineBeforeClickBlock(CallbackInfo ci) {
      BedAura bedAura = ModuleManager.bedAura;
      if (bedAura == null || !bedAura.shouldOverrideFastMine()) {
         FastMine fm = ModuleManager.fastMine;
         if (fm != null) {
            fm.onBeforeClickBlock((Minecraft)(Object)this);
         }
      }
   }

   @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;sendClickBlockToController(Z)V", shift = Shift.AFTER))
   private void raven$fastMineAfterClickBlock(CallbackInfo ci) {
      BedAura bedAura = ModuleManager.bedAura;
      if (bedAura == null || !bedAura.shouldOverrideFastMine()) {
         FastMine fm = ModuleManager.fastMine;
         if (fm != null) {
            fm.onAfterClickBlock((Minecraft)(Object)this);
         }
      }
   }

   @Inject(method = "displayGuiScreen(Lnet/minecraft/client/gui/GuiScreen;)V", at = @At("HEAD"))
   public void onDisplayGuiScreen(GuiScreen guiScreen, CallbackInfo ci) {
      Minecraft mc = (Minecraft)(Object)this;
      GuiScreen previousGui = mc.currentScreen;
      GuiScreen setGui = guiScreen;
      boolean opened = setGui != null;
      if (!opened) {
         setGui = previousGui;
      }

      GuiUpdateEvent event = new GuiUpdateEvent(setGui, opened);
      NativeEvents.EVENT_BUS.post(event);
   }

   @Redirect(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/InventoryPlayer;changeCurrentItem(I)V"))
   public void changeCurrentItem(InventoryPlayer inventoryPlayer, int slot) {
      PreSlotScrollEvent event = new PreSlotScrollEvent(slot, inventoryPlayer.currentItem);
      NativeEvents.EVENT_BUS.post(event);
      if (!event.isCanceled()) {
         inventoryPlayer.changeCurrentItem(slot);
      }
   }

   @WrapOperation(method = "runTick", at = @At(value = "FIELD", target = "Lnet/minecraft/client/settings/GameSettings;thirdPersonView:I", opcode = 181))
   private void onSetThirdPersonView(GameSettings gameSettings, int value, Operation<Void> original) {
      if (ModuleManager.freelook != null && Freelook.perspectiveToggled) {
         ModuleManager.freelook.resetPerspective();
      } else {
         original.call(new Object[]{gameSettings, value});
      }
   }

   @Redirect(method = "runTick", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/player/InventoryPlayer;currentItem:I", opcode = 181))
   private void onSetCurrentItem(InventoryPlayer inventoryPlayer, int slot) {
      SlotUpdateEvent e = new SlotUpdateEvent(slot);
      NativeEvents.EVENT_BUS.post(e);
      if (!e.isCanceled()) {
         inventoryPlayer.currentItem = slot;
      }
   }
}
