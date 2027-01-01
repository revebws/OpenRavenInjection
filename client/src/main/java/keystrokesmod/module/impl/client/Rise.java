package keystrokesmod.module.impl.client;

import com.google.gson.JsonObject;
import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.MouseEvent;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import io.github.raveninjection.client.event.game.GuiScreenEvent.DrawScreenEvent.Post;
import io.github.raveninjection.client.event.game.TickEvent.ClientTickEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import io.github.raveninjection.client.platform.NativeSymbols;
import io.github.raveninjection.client.platform.PlatformCursor;
import io.github.raveninjection.client.runtime.GuiKeyBinding;
import keystrokesmod.event.AttackEvent;
import keystrokesmod.event.GuiUpdateEvent;
import keystrokesmod.event.KeyEvent;
import keystrokesmod.event.KeyPressEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorEntityRenderer;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.KeySetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.script.ScriptDefaults.render;
import keystrokesmod.script.model.Entity;
import keystrokesmod.utility.Utils;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

public final class Rise extends Module {
   final SliderSetting guiMode;
   final KeySetting guiKey;
   final SliderSetting fontScale;
   private final RisePresentation presentation = new RisePresentation();

   public Rise() {
      super("Rise", category.client);
      this.registerSetting(this.guiMode = new SliderSetting("GUI mode", 0, new String[]{"Modern", "Dropdown"}));
      this.registerSetting(this.fontScale = new SliderSetting("Font scale", 1.0, 0.5, 2.0, 0.05));
      this.registerSetting(this.guiKey = new KeySetting("GUI Keybind", GuiKeyBinding.moduleKey()) {
         @Override
         public int getKey() {
            return GuiKeyBinding.moduleKey();
         }

         @Override
         public void setKey(int key) {
            if (key != this.getKey()) {
               GuiKeyBinding.setModuleKey(key);
               Rise.mc.gameSettings.saveOptions();
            }
         }

         @Override
         public void loadProfile(JsonObject data) {
         }
      });
   }

   public void registerPresentation(ModuleManager manager) {
      RisePresentation.initialize(this, manager);
   }

   public static boolean isActive() {
      return ModuleManager.rise != null && ModuleManager.rise.isEnabled();
   }

   public static boolean replacesHud() {
      return isActive() && RisePresentation.interfaceModule != null && RisePresentation.interfaceModule.isEnabled();
   }

   public static boolean isDefaultOverlay(Module module) {
      return module == RisePresentation.interfaceModule;
   }

   public void openGui() {
      if (this.isEnabled() && !RisePresentation.guiScreenOpen) {
         RisePresentation.openRiseClickGui();
      }
   }

   void showScreen() {
      mc.displayGuiScreen(new Rise.RiseScreen());
   }

   @Override
   public void onEnable() {
      if (Slinky.isActive()) {
         ModuleManager.slinky.disable();
      }

      RiseText.beginFrame();
      RiseText.renderer();
      this.presentation.onEnable();
      Module.sort = true;
   }

   @Override
   public void onDisable() {
      this.presentation.onDisable();
      RiseState.flush();
      Module.sort = true;
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void preUpdate(PreUpdateEvent event) {
      this.presentation.onPreUpdate();
   }

   @SubscribeEvent
   public void tick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         if (!Utils.nullCheck()) {
            this.presentation.onPreUpdate();
         }

         RiseState.tick();
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void attack(AttackEvent event) {
      if (!event.isCanceled()) {
         this.presentation.onAttackEntity(Entity.convert(event.target), Entity.convert(event.attacker));
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void key(KeyPressEvent event) {
      if (!event.isCanceled() && !this.presentation.onKeyPress(event.typedChar, event.keyCode)) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void key(KeyEvent event) {
      if (!event.isCanceled()) {
         this.presentation.onKey(event.keyName, event.keyCode, event.state, event.inGui);
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void mouse(MouseEvent event) {
      if (!event.isCanceled() && (event.button != -1 || event.dwheel != 0)) {
         boolean state = event.button == -1 ? event.dwheel > 0 : event.buttonstate;
         if (!this.presentation.onMouse(event.button, state, event.x, event.y)) {
            event.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void gui(GuiUpdateEvent event) {
      if (event.guiScreen != null) {
         this.presentation.onGuiUpdate(NativeSymbols.simpleName(event.guiScreen.getClass()), event.opened);
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void screen(Post event) {
      RiseText.beginFrame();

      try {
         this.presentation
            .onScreenRender(event.gui == null ? "" : NativeSymbols.simpleName(event.gui.getClass()), event.mouseX, event.mouseY, event.renderPartialTicks);
      } finally {
         restoreOverlay();
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void overlay(RenderTickEvent event) {
      if (event.phase == Phase.END && Utils.nullCheck()) {
         RiseText.beginFrame();
         mc.entityRenderer.setupOverlayRendering();

         try {
            this.presentation.onRenderTick(event.renderTickTime);
         } finally {
            restoreOverlay();
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void world(RenderWorldLastEvent event) {
      if (Utils.nullCheck() && RisePresentation.targetInfoModule.isEnabled() && RisePresentation.targetInfoModule.followPlayer.isToggled()) {
         ((IAccessorEntityRenderer)mc.entityRenderer).callSetupCameraTransform(event.partialTicks, 0);
         render.beginWorldToScreen(new ScaledResolution(mc).getScaleFactor());

         try {
            this.presentation.onRenderWorld(event.partialTicks);
         } finally {
            render.endWorldToScreen();
            ((IAccessorEntityRenderer)mc.entityRenderer).callSetupCameraTransform(event.partialTicks, 0);
            restoreCommon();
            GlStateManager.enableDepth();
            GlStateManager.enableCull();
         }
      }
   }

   private static void restoreOverlay() {
      mc.entityRenderer.setupOverlayRendering();
      restoreCommon();
      GlStateManager.disableDepth();
      GlStateManager.disableLighting();
   }

   private static void restoreCommon() {
      GlStateManager.resetColor();
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      GlStateManager.colorMask(true, true, true, true);
      GlStateManager.enableTexture2D();
      GlStateManager.enableAlpha();
      GlStateManager.alphaFunc(516, 0.1F);
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      GlStateManager.disableBlend();
      GlStateManager.depthMask(true);
      GlStateManager.shadeModel(7424);
      GL11.glLineWidth(1.0F);
      GL11.glDisable(2848);
      GL11.glDisable(3089);
      RenderHelper.disableStandardItemLighting();
   }

   private final class RiseScreen extends GuiScreen {
      private boolean focused;

      RiseScreen() {
      }

      @Override
      public void initGui() {
         PlatformCursor.arrow();
         Keyboard.enableRepeatEvents(true);
      }

      @Override
      public void drawScreen(int mouseX, int mouseY, float partialTicks) {
         boolean active = Display.isActive();
         if (active && (!this.focused || Mouse.isGrabbed())) {
            PlatformCursor.arrow();
            Keyboard.enableRepeatEvents(true);
         }

         this.focused = active;
      }

      @Override
      public boolean doesGuiPauseGame() {
         return false;
      }

      @Override
      public void onGuiClosed() {
         Keyboard.enableRepeatEvents(false);
      }
   }
}
