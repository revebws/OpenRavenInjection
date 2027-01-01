package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.GuiOpenEvent;
import io.github.raveninjection.client.event.game.WorldEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import java.util.List;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.module.setting.impl.StringListSetting;
import keystrokesmod.utility.RenderUtils;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.network.play.server.S2EPacketCloseWindow;
import net.minecraft.util.ResourceLocation;

public class HideWindow extends Module {
   private static final String ICON_PATH = "/assets/keystrokesmod/textures/gui/tv_off.png";
   private static final int ICON_BASE_SIZE = 16;
   private static final float DEFAULT_RELATIVE_X = 0.5F;
   private static final float DEFAULT_RELATIVE_Y = 0.05F;
   private static final int EDIT_OUTLINE_COLOR = -1;
   private final ColorSetting iconColor;
   private final SliderSetting iconScale;
   private final ButtonSetting onlyWhileCrouching;
   private final ButtonSetting whitelist;
   private final StringListSetting whitelistEntries;
   private GuiContainer hiddenGui;
   private float posX = Float.NaN;
   private float posY = Float.NaN;
   private float relativePosX = Float.NaN;
   private float relativePosY = Float.NaN;

   public HideWindow() {
      super("Hide Window", category.player);
      this.registerSetting(this.iconColor = new ColorSetting("Icon color", 255, 255, 255));
      this.registerSetting(this.iconScale = new SliderSetting("Icon scale", 1.0, 0.5, 3.0, 0.1));
      this.registerSetting(new ButtonSetting("Edit position", () -> mc.displayGuiScreen(new HideWindow.EditScreen())));
      this.registerSetting(this.onlyWhileCrouching = new ButtonSetting("Only while crouching", false));
      this.registerSetting(this.whitelist = new ButtonSetting("Whitelist", false));
      this.registerSetting(this.whitelistEntries = new StringListSetting("Whitelist names", "e.g. Upgrades & Traps", 128));
      this.whitelistEntries.visible = false;
   }

   @Override
   public String getInfo() {
      return this.hiddenGui != null ? "Hidden" : "";
   }

   @Override
   public void guiUpdate() {
      this.whitelistEntries.setVisible(this.whitelist.isToggled(), this);
   }

   @Override
   public void onDisable() {
      if (this.hiddenGui != null && mc.thePlayer != null) {
         mc.thePlayer.closeScreen();
      }

      this.hiddenGui = null;
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onGuiOpen(GuiOpenEvent event) {
      if (event.gui != null && mc.thePlayer != null) {
         if (event.gui instanceof GuiContainer && !(event.gui instanceof GuiInventory)) {
            if (mc.currentScreen instanceof GuiContainer) {
               this.hiddenGui = null;
            } else {
               GuiContainer gui = (GuiContainer)event.gui;
               if (!this.onlyWhileCrouching.isToggled() || mc.thePlayer.isSneaking()) {
                  if (!this.whitelist.isToggled() || this.matchesWhitelist(gui)) {
                     this.hiddenGui = gui;
                     mc.thePlayer.openContainer = this.hiddenGui.inventorySlots;
                     event.setCanceled(true);
                  }
               }
            }
         } else {
            if (event.gui instanceof GuiInventory && this.hiddenGui != null) {
               event.gui = this.hiddenGui;
               this.hiddenGui = null;
            }
         }
      }
   }

   @SubscribeEvent
   public void onReceivePacket(ReceivePacketEvent event) {
      if (event.getPacket() instanceof S2EPacketCloseWindow) {
         this.hiddenGui = null;
      }
   }

   @SubscribeEvent
   public void onWorldLoad(WorldEvent.Load event) {
      this.hiddenGui = null;
   }

   @SubscribeEvent
   public void onRenderTick(RenderTickEvent event) {
      if (event.phase == Phase.END) {
         if (this.hiddenGui != null && mc.currentScreen == null && !mc.gameSettings.showDebugInfo) {
            this.renderIcon(false);
         }
      }
   }

   public float getPosX() {
      this.syncPosition();
      return this.posX;
   }

   public float getPosY() {
      this.syncPosition();
      return this.posY;
   }

   public float getRelativePosX() {
      this.syncPosition();
      return this.relativePosX;
   }

   public float getRelativePosY() {
      this.syncPosition();
      return this.relativePosY;
   }

   public void setRelativePosition(float normalizedX, float normalizedY) {
      this.relativePosX = normalizedX;
      this.relativePosY = normalizedY;
      this.syncPosition();
   }

   public void setAbsolutePosition(float absoluteX, float absoluteY) {
      this.setAbsolutePosition(absoluteX, absoluteY, new ScaledResolution(mc));
   }

   public void resetPosition() {
      this.setRelativePosition(0.5F, 0.05F);
   }

   private void renderIcon(boolean editing) {
      this.syncPosition();
      ResourceLocation icon = RenderUtils.getIcon("/assets/keystrokesmod/textures/gui/tv_off.png");
      if (icon != null) {
         float scale = (float)this.iconScale.getInput();
         int size = Math.round(16.0F * scale);
         float drawX = this.posX - size / 2.0F;
         float drawY = this.posY - size / 2.0F;
         RenderUtils.drawIcon(icon, drawX, drawY, size, 0xFF000000 | this.iconColor.getRGB());
         if (editing) {
            float outLeft = drawX - 2.0F;
            float outTop = drawY - 2.0F;
            float outRight = drawX + size + 2.0F;
            float outBottom = drawY + size + 2.0F;
            RenderUtils.drawRect(outLeft, outTop, outRight, outTop + 1.0F, -1);
            RenderUtils.drawRect(outLeft, outBottom - 1.0F, outRight, outBottom, -1);
            RenderUtils.drawRect(outLeft, outTop, outLeft + 1.0F, outBottom, -1);
            RenderUtils.drawRect(outRight - 1.0F, outTop, outRight, outBottom, -1);
         }
      }
   }

   private void syncPosition() {
      this.syncPosition(new ScaledResolution(mc));
   }

   private void syncPosition(ScaledResolution resolution) {
      int w = Math.max(1, resolution.getScaledWidth());
      int h = Math.max(1, resolution.getScaledHeight());
      if (Float.isNaN(this.relativePosX) || Float.isNaN(this.relativePosY)) {
         if (!Float.isNaN(this.posX) && !Float.isNaN(this.posY)) {
            this.relativePosX = this.posX / w;
            this.relativePosY = this.posY / h;
         } else {
            this.relativePosX = 0.5F;
            this.relativePosY = 0.05F;
         }
      }

      this.posX = this.relativePosX * w;
      this.posY = this.relativePosY * h;
   }

   private void setAbsolutePosition(float absoluteX, float absoluteY, ScaledResolution resolution) {
      this.posX = absoluteX;
      this.posY = absoluteY;
      int w = Math.max(1, resolution.getScaledWidth());
      int h = Math.max(1, resolution.getScaledHeight());
      this.relativePosX = absoluteX / w;
      this.relativePosY = absoluteY / h;
   }

   private boolean matchesWhitelist(GuiContainer gui) {
      List<String> entries = this.whitelistEntries.getEntries();
      if (entries.isEmpty()) {
         return false;
      }

      String title = getContainerTitle(gui);
      if (title.isEmpty()) {
         return false;
      }

      String lower = title.toLowerCase();

      for (String name : entries) {
         if (lower.contains(name.toLowerCase())) {
            return true;
         }
      }

      return false;
   }

   private static String getContainerTitle(GuiContainer gui) {
      return gui.inventorySlots instanceof ContainerChest
         ? ((ContainerChest)gui.inventorySlots).getLowerChestInventory().getDisplayName().getUnformattedText()
         : "";
   }

   private class EditScreen extends GuiScreen {
      private GuiButton resetBtn;
      private boolean dragging;
      private float actualX;
      private float actualY;
      private float lastActualX;
      private float lastActualY;
      private int lastMouseX;
      private int lastMouseY;

      EditScreen() {
      }

      @Override
      public void initGui() {
         super.initGui();
         this.buttonList.add(this.resetBtn = new GuiButton(1, this.width - 90, this.height - 25, 85, 20, "Reset position"));
         HideWindow.this.syncPosition(new ScaledResolution(this.mc));
         this.actualX = HideWindow.this.posX;
         this.actualY = HideWindow.this.posY;
      }

      @Override
      public void drawScreen(int mouseX, int mouseY, float partialTicks) {
         ScaledResolution resolution = new ScaledResolution(this.mc);
         if (!this.dragging) {
            HideWindow.this.syncPosition(resolution);
            this.actualX = HideWindow.this.posX;
            this.actualY = HideWindow.this.posY;
         }

         drawRect(0, 0, this.width, this.height, -1308622848);
         HideWindow.this.setAbsolutePosition(this.actualX, this.actualY, resolution);
         HideWindow.this.renderIcon(true);
         this.actualX = HideWindow.this.posX;
         this.actualY = HideWindow.this.posY;
         String message = "Drag the icon to reposition it.";
         int textX = resolution.getScaledWidth() / 2 - this.fontRendererObj.getStringWidth(message) / 2;
         int textY = resolution.getScaledHeight() / 2 - 10;
         RenderUtils.drawColoredString(message, '-', textX, textY, 2L, 0L, true, this.mc.fontRendererObj);
         super.drawScreen(mouseX, mouseY, partialTicks);
      }

      @Override
      protected void mouseClickMove(int mouseX, int mouseY, int button, long timeSinceLastClick) {
         super.mouseClickMove(mouseX, mouseY, button, timeSinceLastClick);
         if (button == 0) {
            if (this.dragging) {
               this.actualX = this.lastActualX + (mouseX - this.lastMouseX);
               this.actualY = this.lastActualY + (mouseY - this.lastMouseY);
            } else {
               float scale = (float)HideWindow.this.iconScale.getInput();
               int size = Math.round(16.0F * scale);
               float minX = HideWindow.this.posX - size / 2.0F - 2.0F;
               float minY = HideWindow.this.posY - size / 2.0F - 2.0F;
               float maxX = HideWindow.this.posX + size / 2.0F + 2.0F;
               float maxY = HideWindow.this.posY + size / 2.0F + 2.0F;
               if (mouseX >= minX && mouseX <= maxX && mouseY >= minY && mouseY <= maxY) {
                  this.dragging = true;
                  this.lastMouseX = mouseX;
                  this.lastMouseY = mouseY;
                  this.lastActualX = this.actualX;
                  this.lastActualY = this.actualY;
               }
            }
         }
      }

      @Override
      protected void mouseReleased(int mouseX, int mouseY, int state) {
         super.mouseReleased(mouseX, mouseY, state);
         if (state == 0) {
            this.dragging = false;
         }
      }

      @Override
      public void actionPerformed(GuiButton button) {
         if (button == this.resetBtn) {
            HideWindow.this.resetPosition();
            this.actualX = HideWindow.this.posX;
            this.actualY = HideWindow.this.posY;
         }
      }

      @Override
      public boolean doesGuiPauseGame() {
         return false;
      }
   }
}
