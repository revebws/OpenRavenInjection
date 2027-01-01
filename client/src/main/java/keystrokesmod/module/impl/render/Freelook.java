package keystrokesmod.module.impl.render;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.GuiOpenEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Load;
import io.github.raveninjection.client.runtime.ViewRuntime;
import io.github.raveninjection.client.runtime.ViewRuntime.Observer;
import keystrokesmod.mixin.impl.accessor.IAccessorMouseHelper;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.player.Freecam;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.KeySetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;

public class Freelook extends Module {
   public static boolean perspectiveToggled;
   public static float cameraYaw;
   public static float cameraPitch;
   private ButtonSetting hold;
   private ButtonSetting invertPitch;
   private ButtonSetting lockPitch;
   private ButtonSetting customFov;
   private SliderSetting fov;
   private KeySetting freelookKey;
   private boolean prevKeyState;
   private int previousPerspective;
   private float lastFov;

   public Freelook() {
      super("Free Look", category.render);
      this.registerSetting(this.freelookKey = new KeySetting("Key", 56));
      this.registerSetting(this.hold = new ButtonSetting("Hold", true));
      this.registerSetting(this.invertPitch = new ButtonSetting("Invert pitch", false));
      this.registerSetting(this.lockPitch = new ButtonSetting("Lock pitch", true));
      this.registerSetting(this.customFov = new ButtonSetting("Custom FOV", false));
      this.registerSetting(this.fov = new SliderSetting("FOV", 90.0, 10.0, 150.0, 1.0));
   }

   @Override
   public void guiUpdate() {
      this.fov.setVisible(this.customFov.isToggled(), this);
   }

   @SubscribeEvent
   public void onRenderTick(RenderTickEvent e) {
      if (e.phase == Phase.END && mc.currentScreen == null && Utils.nullCheck()) {
         Module freecamMod = ModuleManager.getModule(Freecam.class);
         if (!(freecamMod instanceof Freecam) || Freecam.freeEntity == null) {
            boolean down = this.freelookKey.isPressed();
            if (down != this.prevKeyState) {
               this.onPressed(down);
               this.prevKeyState = down;
            }
         }
      }
   }

   @SubscribeEvent
   public void onGuiOpen(GuiOpenEvent event) {
      if (event.gui != null && perspectiveToggled && this.hold.isToggled()) {
         this.resetPerspective();
      }
   }

   @SubscribeEvent
   public void onWorldLoad(Load e) {
      if (perspectiveToggled) {
         this.resetPerspective();
      }
   }

   private void onPressed(boolean state) {
      if (!this.isEnabled()) {
         if (perspectiveToggled) {
            this.resetPerspective();
         }
      } else {
         if (state) {
            cameraYaw = mc.thePlayer.rotationYaw;
            cameraPitch = mc.thePlayer.rotationPitch;
            if (perspectiveToggled) {
               this.resetPerspective();
            } else {
               this.enterPerspective();
            }
         } else if (this.hold.isToggled()) {
            this.resetPerspective();
         }
      }
   }

   private void enterPerspective() {
      perspectiveToggled = true;
      this.previousPerspective = mc.gameSettings.thirdPersonView;
      this.applyThirdPersonView(1);
      this.lastFov = mc.gameSettings.fovSetting;
   }

   public void resetPerspective() {
      perspectiveToggled = false;
      this.applyThirdPersonView(this.previousPerspective);
      if (mc.currentScreen == null && mc.inGameHasFocus && !Mouse.isGrabbed()) {
         mc.mouseHelper.grabMouseCursor();
      }

      if (this.hold.isToggled() || mc.gameSettings.fovSetting == this.lastFov || this.customFov.isToggled()) {
         mc.gameSettings.fovSetting = this.lastFov;
      }
   }

   public static boolean overrideMouse(Minecraft mc) {
      if (!mc.inGameHasFocus) {
         return false;
      }

      if (ModuleManager.freelook != null && ModuleManager.freelook.isEnabled() && perspectiveToggled) {
         if (Minecraft.isRunningOnMac && Display.isActive() && !Mouse.isInsideWindow()) {
            Mouse.setGrabbed(false);
            Mouse.setCursorPosition(mc.displayWidth / 2, mc.displayHeight / 2 - 20);
            Mouse.setGrabbed(true);
         }

         mc.mouseHelper.mouseXYChange();
         float sens = mc.gameSettings.mouseSensitivity * 0.6F + 0.2F;
         float mult = sens * sens * sens * 8.0F;
         Freelook fl = ModuleManager.freelook;
         if (fl != null) {
            int dx = ((IAccessorMouseHelper)mc.mouseHelper).getDeltaX();
            int dy = ((IAccessorMouseHelper)mc.mouseHelper).getDeltaY();
            float fdx = dx * mult;
            float fdy = dy * mult;
            cameraYaw += fdx * 0.15F;
            if (fl.invertPitch.isToggled()) {
               fdy = -fdy;
            }

            cameraPitch += fdy * 0.15F;
            if (fl.lockPitch.isToggled()) {
               cameraPitch = Math.max(-90.0F, Math.min(90.0F, cameraPitch));
            }

            if (fl.customFov.isToggled()) {
               mc.gameSettings.fovSetting = (float)fl.fov.getInput();
            }
         }

         return false;
      } else {
         return true;
      }
   }

   @Override
   public void onDisable() {
      if (perspectiveToggled) {
         perspectiveToggled = false;
         this.applyThirdPersonView(0);
         if (mc.currentScreen == null && mc.inGameHasFocus && !Mouse.isGrabbed()) {
            mc.mouseHelper.grabMouseCursor();
         }

         mc.gameSettings.fovSetting = this.lastFov;
      }
   }

   private void applyThirdPersonView(int view) {
      if (view < 0) {
         view = 0;
      } else if (view > 2) {
         view = 2;
      }

      Observer observer = ViewRuntime.begin(this, view, view != 2);

      try {
         mc.gameSettings.thirdPersonView = view;
         if (mc.entityRenderer != null) {
            if (view == 0) {
               mc.entityRenderer.loadEntityShader(mc.getRenderViewEntity());
            } else if (view == 1) {
               mc.entityRenderer.loadEntityShader((Entity)null);
            }
         }

         if (mc.renderGlobal != null) {
            mc.renderGlobal.setDisplayListEntitiesDirty();
         }
      } finally {
         ViewRuntime.end(observer, this);
      }
   }
}
