package keystrokesmod.module.impl.client;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.TickEvent.ClientTickEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import io.github.raveninjection.client.runtime.ModuleRuntime;
import java.nio.IntBuffer;
import keystrokesmod.Raven;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.render.GuiModule;
import keystrokesmod.module.impl.render.NotificationsModule;
import keystrokesmod.slinky.client.SemanticEvent;
import keystrokesmod.slinky.client.hook.GlStateScope;
import keystrokesmod.slinky.client.render.RecoveredGuiScreen;
import keystrokesmod.slinky.client.render.RenderAccess;
import keystrokesmod.slinky.module.ModuleManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

public final class Slinky extends Module {
   private ModuleManager bridge;
   private GuiModule gui;
   private NotificationsModule notifications;
   private boolean resumeNotifications = true;
   private boolean drawing;
   private boolean releaseAfterFrame;
   private boolean openRequested;
   private double previousFrame;

   public Slinky() {
      super("Slinky", category.client);
      this.liteModule = true;
   }

   public void registerPresentation(keystrokesmod.module.ModuleManager manager) {
      this.bridge = new ModuleManager();
      manager.addModule(this.gui = new GuiModule(this, this.bridge));
      manager.addModule(this.notifications = new NotificationsModule(this, this.bridge));
   }

   public static boolean isActive() {
      return keystrokesmod.module.ModuleManager.slinky != null && keystrokesmod.module.ModuleManager.slinky.isEnabled();
   }

   public static boolean isVisualModule(Module module) {
      return module instanceof GuiModule || module instanceof NotificationsModule;
   }

   public static boolean isVisible(Module module) {
      return !isVisualModule(module) || isActive();
   }

   public void restoreProfileState(boolean enabled, boolean notificationEnabled) {
      this.resumeNotifications = notificationEnabled;
      if (enabled && !this.isEnabled()) {
         this.enable();
      }

      if (!enabled && this.isEnabled()) {
         this.disable();
      }

      if (enabled) {
         if (notificationEnabled) {
            this.notifications.enable();
         } else {
            this.notifications.disable();
         }
      }

      this.resumeNotifications = notificationEnabled;
   }

   public void openGui() {
      if (this.isEnabled()) {
         if (!this.gui.isEnabled()) {
            this.gui.enable();
         } else if (!(mc.currentScreen instanceof RecoveredGuiScreen)) {
            this.bridge.gui().runtime().start(RenderAccess.now());
            mc.displayGuiScreen(new RecoveredGuiScreen(this.bridge, this.bridge.gui()));
         }
      }
   }

   public void requestOpenGui() {
      if (this.isEnabled()) {
         this.openRequested = true;
      }
   }

   @SubscribeEvent
   public void tick(ClientTickEvent event) {
      if (event.phase == Phase.END && this.openRequested) {
         this.openRequested = false;
         this.openGui();
      }
   }

   @Override
   public void onEnable() {
      if (Rise.isActive()) {
         keystrokesmod.module.ModuleManager.rise.disable();
      }

      this.previousFrame = RenderAccess.now();
      if (this.resumeNotifications) {
         this.notifications.enable();
      }

      this.refreshMenu();
   }

   @Override
   public void onDisable() {
      this.openRequested = false;
      this.resumeNotifications = this.notifications.isEnabled();
      this.gui.disable();
      this.notifications.disable();
      if (this.drawing) {
         this.releaseAfterFrame = true;
      } else {
         RenderAccess.releaseCanvasResources();
      }

      this.refreshMenu();
   }

   private void refreshMenu() {
      if (Raven.clickGui != null) {
         Raven.clickGui.reloadModulesForCurrentMode();
      }

      ModuleRuntime.refresh();
      Module.sort = true;
   }

   public static void stateChanged(Module module, boolean enabled) {
      Slinky owner = keystrokesmod.module.ModuleManager.slinky;
      if (owner != null && owner.isEnabled() && owner.bridge != null && !isVisualModule(module)) {
         owner.bridge.changed(module, enabled);
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void render(RenderTickEvent event) {
      if (event.phase == Phase.END && mc.displayWidth > 0 && mc.displayHeight > 0) {
         double now = RenderAccess.now();
         float elapsed = (float)Math.max(0.0, Math.min(0.25, now - this.previousFrame));
         this.previousFrame = now;
         if (this.gui.isEnabled() && !(mc.currentScreen instanceof RecoveredGuiScreen)) {
            this.gui.disable();
         }

         if (this.notifications.isEnabled()) {
            this.bridge.notifications().advance(this.bridge.context(), elapsed, 0);
         }

         if (this.gui.isEnabled() || this.notifications.isEnabled() && !this.bridge.notifications().queue().messages().isEmpty()) {
            IntBuffer intBuffer = BufferUtils.createIntBuffer(16);
            GL11.glGetInteger(2976, intBuffer);
            int oldMatrix = intBuffer.get(0);
            this.drawing = true;

            try (GlStateScope ignored = GlStateScope.open()) {
               GL11.glMatrixMode(5889);
               GL11.glPushMatrix();
               GL11.glLoadIdentity();
               GL11.glOrtho(0.0, mc.displayWidth, mc.displayHeight, 0.0, -3000.0, 3000.0);
               GL11.glMatrixMode(5888);
               GL11.glPushMatrix();

               try {
                  GL11.glLoadIdentity();
                  GL11.glDisable(2929);
                  GL11.glDisable(2896);
                  GL11.glDisable(2884);
                  if (this.gui.isEnabled()) {
                     ((RecoveredGuiScreen)mc.currentScreen).drawRecoveredFrame(event.renderTickTime);
                  }

                  if (this.notifications.isEnabled()) {
                     this.bridge.notifications().onEvent(this.bridge.context(), new SemanticEvent(10));
                  }
               } finally {
                  GL11.glMatrixMode(5888);
                  GL11.glPopMatrix();
                  GL11.glMatrixMode(5889);
                  GL11.glPopMatrix();
                  GL11.glMatrixMode(oldMatrix);
               }
            } finally {
               this.drawing = false;
               if (this.releaseAfterFrame) {
                  this.releaseAfterFrame = false;
                  RenderAccess.releaseCanvasResources();
               }
            }
         }
      }
   }

   @SubscribeEvent
   public void unload(Unload event) {
      this.bridge.notifications().queue().clearAll();
      this.bridge.gui().runtime().finishModal(true);
      this.bridge.gui().runtime().clearInteraction();
   }
}
