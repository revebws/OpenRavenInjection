package io.github.raveninjection.client.gui;

import io.github.raveninjection.client.render.GuiBatch;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.clickgui.components.FocusableTextComponent;
import keystrokesmod.clickgui.components.impl.BindComponent;
import keystrokesmod.clickgui.components.impl.CategoryComponent;
import keystrokesmod.clickgui.components.impl.ModuleComponent;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.utility.CommandHandler;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.font.FontManager;
import keystrokesmod.utility.font.RavenFontRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;

final class DropdownLayout {
   private static final float PANEL_WIDTH = 108.0F;
   private static final float COLUMN_GAP = 10.0F;
   private static final float STACK_GAP = 7.0F;
   private static final int SEARCH_W = 150;
   private static final int SEARCH_H = 16;
   private static final int SEARCH_Y = 8;
   private static final int ICON_SEARCH = 11;
   private static final int ICON_CLOSE = 12;
   private static final float STACK_MAX_HEIGHT = 346.0F;
   private static final int STACK_MAX_MODULES = 10;
   private static final long STAGGER_NANOS = 32000000L;
   private static final long OPEN_NANOS = 310000000L;
   private static final long CLOSE_NANOS = 245000000L;
   private static final long ACCENT_PERIOD_NANOS = 2500000000L;
   private static final Comparator<CategoryComponent> PANEL_ORDER = Comparator.comparingLong(panel -> panel.lastInteractedTime);
   private final List<CategoryComponent> panels;
   private final ArrayList<CategoryComponent> renderOrder = new ArrayList<>();
   private final ArrayList<DropdownLayout.Column> columns = new ArrayList<>();
   private final float[] panelMotion = new float[Module.category.values().length];
   private final float[] desiredHeights = new float[this.panelMotion.length];
   private CategoryComponent pressedPanel;
   private float scale;
   private float width;
   private float height;
   private boolean arranged;
   private GuiTextField commandInput;
   private GuiTextField searchInput;
   private final GuiBatch shapes = new GuiBatch();
   private String searchQuery = "";
   private float searchX;
   private GuiInputFont commandFont;
   private long fontGeneration;
   private String fontFamily;
   private int commandWidth;

   DropdownLayout(List<CategoryComponent> panels) {
      this.panels = panels;
   }

   void resetPositions() {
      this.invalidatePositions();

      for (CategoryComponent panel : this.panels) {
         panel.applySavedState(6.0F, 5.0F, true, false);
      }
   }

   void invalidatePositions() {
      this.arranged = false;
   }

   float open(Minecraft mc, int screenWidth, int screenHeight) {
      this.reload();
      this.renderOrder.clear();
      this.renderOrder.addAll(this.panels);
      this.renderOrder.sort(PANEL_ORDER);
      return this.resize(mc, screenWidth, screenHeight);
   }

   void reload() {
      for (CategoryComponent panel : this.panels) {
         if (panel.category == Module.category.profiles) {
            panel.reloadModules(true);
         } else if (panel.category == Module.category.scripts) {
            panel.reloadModules(false);
         } else {
            panel.reloadModules();
         }
      }

      this.invalidatePositions();
   }

   float resize(Minecraft mc, int screenWidth, int screenHeight) {
      if (!this.arranged) {
         this.packColumns();
      }

      float preferredScale = 0.9F * Gui.getClickGuiScale();
      float minimumColumnPixels = 112.0F * Gui.getClickGuiScale() / 1.25F;
      int capacity = Math.max(1, (int)((mc.displayWidth - 26) / minimumColumnPixels));
      int rows = (this.columns.size() + capacity - 1) / capacity;
      int perRow = (this.columns.size() + rows - 1) / rows;
      float rowWidth = perRow * 118.0F - 10.0F;
      float nextScale = Math.max(0.2F, Math.min(preferredScale, screenWidth * 0.966F / rowWidth));
      float nextWidth = screenWidth / nextScale;
      float nextHeight = screenHeight / nextScale;
      if (!this.arranged || nextWidth != this.width || nextHeight != this.height || nextScale != this.scale) {
         this.scale = nextScale;
         this.width = nextWidth;
         this.height = nextHeight;
         this.arrangeColumns(perRow, rows);
         this.preparePanels(Theme.selected(), 0.0F, Gui.animations.isToggled());
         this.arranged = true;
      }

      int nextCommandWidth = Math.max(16, Math.min(230, (int)this.width - 16));
      int commandX = (int)this.width - nextCommandWidth - 8;
      int commandY = (int)this.height - 24;
      long generation = FontManager.getGeneration();
      String family = Gui.getSelectedFontName();
      if (this.commandFont == null || this.fontGeneration != generation || !family.equals(this.fontFamily)) {
         RavenFontRenderer renderer = Gui.getClickGuiSettingFontRenderer();
         if (this.commandFont == null) {
            this.commandFont = new GuiInputFont(mc, renderer);
         } else {
            this.commandFont.setRenderer(renderer);
         }

         this.fontGeneration = generation;
         this.fontFamily = family;
      }

      if (this.commandInput == null || this.commandWidth != nextCommandWidth) {
         String text = this.commandInput == null ? "" : this.commandInput.getText();
         boolean focused = this.commandInput != null && this.commandInput.isFocused();
         this.commandWidth = nextCommandWidth;
         this.commandInput = new GuiTextField(3, this.commandFont, commandX, commandY, this.commandWidth, 16);
         this.commandInput.setMaxStringLength(256);
         this.commandInput.setText(text);
         this.commandInput.setFocused(focused);
      }

      this.commandInput.xPosition = commandX;
      this.commandInput.yPosition = commandY;
      this.searchX = (this.width - 150.0F) * 0.5F;
      if (this.searchInput == null) {
         this.searchInput = new GuiTextField(4, this.commandFont, 0, 0, 114, 16);
         this.searchInput.setMaxStringLength(64);
         this.searchInput.setEnableBackgroundDrawing(false);
         this.searchInput.setFocused(true);
      }

      this.searchInput.xPosition = (int)this.searchX + 18;
      this.searchInput.yPosition = 8 + (16 - this.commandFont.FONT_HEIGHT) / 2;
      return this.scale;
   }

   private void packColumns() {
      this.columns.clear();
      DropdownLayout.Column stack = null;

      for (CategoryComponent panel : this.panels) {
         float panelHeight = panel.expandedHeightHint();
         boolean shortPanel = panel.getModules().size() <= 10;
         if (shortPanel && stack != null && stack.preferredHeight + 7.0F + panelHeight <= 346.0F) {
            stack.panels.add(panel);
            stack.preferredHeight += 7.0F + panelHeight;
         } else {
            DropdownLayout.Column column = new DropdownLayout.Column();
            column.panels.add(panel);
            column.preferredHeight = panelHeight;
            this.columns.add(column);
            stack = shortPanel ? column : null;
         }
      }
   }

   private void arrangeColumns(int perRow, int rows) {
      float heightLimit = (Math.min(this.height * 0.84F, this.height - 8.0F - 16.0F - 16.0F) - (rows - 1) * 10.0F) / rows;
      float[] bandHeights = new float[rows];

      for (int i = 0; i < this.columns.size(); i++) {
         int row = i / perRow;
         bandHeights[row] = Math.max(bandHeights[row], Math.min(heightLimit, this.columns.get(i).preferredHeight));
      }

      float totalHeight = (rows - 1) * 10.0F;

      for (float bandHeight : bandHeights) {
         totalHeight += bandHeight;
      }

      float y = Math.max(32.0F, (this.height - totalHeight) * 0.5F);

      for (int row = 0; row < rows; row++) {
         int count = Math.min(perRow, this.columns.size() - row * perRow);
         float x = (this.width - count * 108.0F - (count - 1) * 10.0F) * 0.5F;

         for (int i = 0; i < count; i++) {
            DropdownLayout.Column column = this.columns.get(row * perRow + i);
            column.x = x + i * 118.0F;
            column.y = y;
            column.availableHeight = bandHeights[row];
         }

         y += bandHeights[row] + 10.0F;
      }

      for (CategoryComponent panel : this.panels) {
         panel.setScreenSize(this.width, this.height);
         if (panel.hasCustomPosition()) {
            panel.configureDropdown(108.0F, this.height - 9.0F);
            panel.limitPositions();
         }
      }
   }

   private void preparePanels(Theme theme, float phase, boolean animated) {
      GuiTheme palette = theme.palette();
      int first = theme.firstColor();
      int second = theme.secondColor();

      for (DropdownLayout.Column column : this.columns) {
         float bodyHeight = 0.0F;
         float headerHeight = 0.0F;
         float y = column.y;
         int autoPanels = 0;

         for (CategoryComponent panel : column.panels) {
            if (!panel.hasCustomPosition() && !panel.hiddenBySearch()) {
               int index = panel.category.ordinal();
               this.desiredHeights[index] = panel.desiredHeight();
               headerHeight += panel.headerHeight();
               bodyHeight += this.desiredHeights[index] - panel.headerHeight();
               autoPanels++;
            }
         }

         float available = column.availableHeight - headerHeight - Math.max(0, autoPanels - 1) * 7.0F;
         float fraction = bodyHeight > 0.0F ? Math.max(0.0F, Math.min(1.0F, available / bodyHeight)) : 0.0F;

         for (CategoryComponent panel : column.panels) {
            if (!panel.hasCustomPosition() && !panel.hiddenBySearch()) {
               float header = panel.headerHeight();
               float size = header + (this.desiredHeights[panel.category.ordinal()] - header) * fraction;
               panel.placeAutomatically(column.x, y, 108.0F, size);
            }

            panel.prepareFrame(palette, first, second, phase, animated);
            if (!panel.hasCustomPosition() && !panel.hiddenBySearch()) {
               y += panel.panelHeight() + 7.0F;
            }
         }
      }
   }

   void update() {
      if (this.commandInput != null) {
         this.commandInput.updateCursorCounter();
      }

      if (this.searchInput != null) {
         this.searchInput.updateCursorCounter();
      }

      for (CategoryComponent panel : this.panels) {
         if (panel.isOpened()) {
            for (ModuleComponent module : panel.getModules()) {
               if (module.isOpened) {
                  module.mod.guiUpdate();
               }
            }
         }
      }
   }

   boolean closed(long elapsed) {
      return !Gui.animations.isToggled() || elapsed >= 32000000L * (this.panels.size() - 1) + 245000000L;
   }

   private static float reveal(CategoryComponent panel, long now, long openedAt, long closingAt) {
      long delay = panel.category.ordinal() * 32000000L;
      long openingTime = (closingAt == 0L ? now : closingAt) - openedAt;
      float opened = UiMotion.springOut((float)(openingTime - delay) / 3.1E8F);
      if (closingAt == 0L) {
         return opened;
      }

      float closeProgress = Math.max(0.0F, Math.min(1.0F, (float)(now - closingAt - delay) / 2.45E8F));
      return opened * (1.0F - closeProgress * closeProgress);
   }

   void draw(Minecraft mc, int screenWidth, int screenHeight, int mouseX, int mouseY, long now, long openedAt, long closingAt) {
      if (Gui.darkBackground.isToggled()) {
         net.minecraft.client.gui.Gui.drawRect(0, 0, screenWidth, screenHeight, -1879048192);
      }

      boolean animated = Gui.animations.isToggled();
      float phase = (float)(now % 2500000000L * 2.5132741228718343E-9);
      this.preparePanels(Theme.selected(), phase, animated);

      for (CategoryComponent panel : this.renderOrder) {
         this.panelMotion[panel.category.ordinal()] = animated ? reveal(panel, now, openedAt, closingAt) : 1.0F;
      }

      int x = this.logical(mouseX);
      int y = this.logical(mouseY);
      CategoryComponent hovered = this.consoleAt(x, y) ? null : this.topmostAt(x, y);
      GlStateManager.pushMatrix();
      GlStateManager.scale(this.scale, this.scale, 1.0F);

      try {
         for (CategoryComponent panel : this.renderOrder) {
            float motion = this.motion(panel);
            if (!(motion <= 0.015F) && !panel.hiddenBySearch()) {
               int panelX = this.panelX(panel, x);
               int panelY = this.panelY(panel, y);
               boolean pointed = panel == hovered || panel == this.pressedPanel;
               panel.mousePosition(panelX, panelY, panel == hovered);
               this.drawPanel(panel, motion, now);
               if (panel.isOpened()) {
                  for (ModuleComponent module : panel.getModules()) {
                     module.drawScreen(panelX, panelY, pointed);
                  }
               }
            }
         }

         this.drawSearch(x, y);
         if (consoleEnabled()) {
            this.drawConsole();
         }
      } finally {
         GlStateManager.popMatrix();
         GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      }
   }

   private void drawPanel(CategoryComponent panel, float motion, long now) {
      float x = (panel.getX() + panel.getWidth() * 0.5F) * (1.0F - motion);
      float y = (panel.getY() + panel.panelHeight() * 0.5F) * (1.0F - motion);
      ClientScreen.setRenderTransform(this.scale * motion, this.scale * x, this.scale * y);
      GlStateManager.pushMatrix();

      try {
         GlStateManager.translate(x, y, 0.0F);
         GlStateManager.scale(motion, motion, 1.0F);
         panel.render(now);
      } finally {
         GlStateManager.popMatrix();
         ClientScreen.setRenderTransform(this.scale, 0.0F, 0.0F);
      }
   }

   private void drawSearch(int mouseX, int mouseY) {
      GuiTheme palette = Theme.selected().palette();
      int accent = Theme.selected().firstColor() | 0xFF000000;
      boolean typed = !this.searchQuery.isEmpty();
      boolean hoverClear = typed && this.searchAt(mouseX, mouseY) && mouseX >= this.searchX + 150.0F - 18.0F;
      this.shapes.begin();
      this.shapes.frame(this.searchX, 8.0F, 150.0F, 16.0F, 5.0F, 1.0F, GuiBatch.mix(palette.border, accent, typed ? 0.55F : 0.2F), palette.panel);
      this.shapes.icon(11, this.searchX + 5.0F, 11.5F, 9.0F, GuiBatch.mix(palette.muted, accent, typed ? 0.6F : 0.0F));
      if (typed) {
         this.shapes.icon(12, this.searchX + 150.0F - 13.0F, 12.5F, 7.0F, hoverClear ? palette.text : palette.muted);
      }

      this.shapes.end();
      if (!typed) {
         Gui.getClickGuiSettingFontRenderer().drawString("Search modules", this.searchInput.xPosition, this.searchInput.yPosition, palette.muted, true);
      }

      this.searchInput.setTextColor(palette.text);
      this.searchInput.drawTextBox();
   }

   private boolean searchAt(int x, int y) {
      return x >= this.searchX && x < this.searchX + 150.0F && y >= 8 && y < 24;
   }

   private void updateSearch() {
      String query = CategoryComponent.searchKey(this.searchInput.getText());
      if (!query.equals(this.searchQuery)) {
         this.searchQuery = query;

         for (CategoryComponent panel : this.panels) {
            panel.setFilter(query);
         }
      }
   }

   private void clearSearch() {
      if (this.searchInput != null) {
         this.searchInput.setText("");
         this.updateSearch();
      }
   }

   private void drawConsole() {
      int x = this.commandInput.xPosition;
      int y = this.commandInput.yPosition;
      net.minecraft.client.gui.Gui.drawRect(x - 5, y - 58, x + this.commandWidth + 4, y + 21, -535291360);
      List<String> responses = CommandHandler.responseLines;
      int first = Math.max(0, responses.size() - 5);

      for (int i = first; i < responses.size(); i++) {
         String line = this.commandFont.trimStringToWidth(responses.get(i), this.commandWidth);
         this.commandFont.drawStringWithShadow(line, x, y - 53 + (i - first) * 10, -659222);
      }

      this.commandInput.drawTextBox();
   }

   void click(int mouseX, int mouseY, int button) {
      int x = this.logical(mouseX);
      int y = this.logical(mouseY);
      if (this.searchAt(x, y)) {
         if (button != 1 && (this.searchQuery.isEmpty() || !(x >= this.searchX + 150.0F - 18.0F))) {
            this.searchInput.mouseClicked(x, y, button);
         } else {
            this.clearSearch();
         }

         this.searchInput.setFocused(true);
         if (this.commandInput != null) {
            this.commandInput.setFocused(false);
         }

         this.unfocusText(null, x, y);
      } else {
         boolean console = this.consoleAt(x, y);
         this.commandInput.mouseClicked(console ? x : -1, y, button);
         CategoryComponent panel = console ? null : this.topmostAt(x, y);
         if (panel != null) {
            x = this.panelX(panel, x);
            y = this.panelY(panel, y);
         }

         this.unfocusText(panel, x, y);
         if (panel != null) {
            if (button == 0) {
               this.pressedPanel = panel;
            }

            panel.markInteracted();
            this.renderOrder.remove(panel);
            this.renderOrder.add(panel);
            if (button == 1 && panel.overTitle(x, y)) {
               panel.mouseClicked(!panel.isOpened());
            } else if (button == 0 && panel.draggable(x, y)) {
               panel.xx = x - panel.getX();
               panel.yy = y - panel.getY();
               panel.overTitle(true);
            } else if (panel.isOpened() && panel.overCategory(x, y)) {
               for (ModuleComponent module : panel.getModules()) {
                  if (module.onClick(x, y, button)) {
                     break;
                  }
               }
            }
         }
      }
   }

   void release(int mouseX, int mouseY, int button) {
      int x = this.logical(mouseX);
      int y = this.logical(mouseY);

      for (CategoryComponent panel : this.panels) {
         if (button == 0) {
            panel.overTitle(false);
         }

         if (panel.isOpened()) {
            for (ModuleComponent module : panel.getModules()) {
               module.mouseReleased(x, y, button);
            }
         }
      }

      if (button == 0) {
         this.pressedPanel = null;
      }
   }

   void scroll(int mouseX, int mouseY, int wheel) {
      BindComponent key = this.activeBind();
      if (key != null) {
         key.onScroll(wheel);
      } else {
         int x = this.logical(mouseX);
         int y = this.logical(mouseY);
         CategoryComponent panel = this.consoleAt(x, y) ? null : this.topmostAt(x, y);
         if (panel != null) {
            x = this.panelX(panel, x);
            y = this.panelY(panel, y);
            panel.mousePosition(x, y, true);
            panel.onScroll(wheel, x, y);
         }
      }
   }

   boolean keyTyped(char character, int key) {
      BindComponent bind = this.activeBind();
      if (bind != null) {
         bind.keyTyped(character, key);
         return true;
      }

      if (consoleEnabled() && this.commandInput.isFocused()) {
         if (key == 1) {
            this.commandInput.setFocused(false);
         } else if (key != 28 && key != 156) {
            this.commandInput.textboxKeyTyped(character, key);
         } else {
            CommandHandler.runCommand(this.commandInput.getText());
            this.commandInput.setText("");
         }

         return true;
      } else {
         for (CategoryComponent panel : this.panels) {
            if (panel.isOpened()) {
               for (ModuleComponent module : panel.getModules()) {
                  if (module.isOpened) {
                     for (Component setting : module.settings) {
                        if (setting instanceof FocusableTextComponent input && input.isTextInputFocused() && module.isVisible(setting)) {
                           if (key == 1) {
                              input.unfocusTextInput();
                           } else {
                              setting.keyTyped(character, key);
                           }

                           return true;
                        }
                     }
                  }
               }
            }
         }

         if (this.searchInput != null) {
            if (key == 1 && !this.searchQuery.isEmpty()) {
               this.clearSearch();
               return true;
            }

            this.searchInput.setFocused(true);
            String before = this.searchInput.getText();
            boolean handled = this.searchInput.textboxKeyTyped(character, key);
            if (before.equals(this.searchInput.getText())) {
               if (key == 14 && !before.isEmpty()) {
                  this.searchInput.setText(before.substring(0, before.length() - 1));
                  this.searchInput.setCursorPositionEnd();
                  handled = true;
               } else if (!Character.isISOControl(character) && before.length() < 64) {
                  this.searchInput.setText(before + character);
                  this.searchInput.setCursorPositionEnd();
                  handled = true;
               }
            }

            if (!before.equals(this.searchInput.getText())) {
               this.updateSearch();
               return true;
            }

            if (handled) {
               return true;
            }
         }

         return false;
      }
   }

   BindComponent activeBind() {
      for (CategoryComponent panel : this.panels) {
         if (panel.isOpened()) {
            for (ModuleComponent module : panel.getModules()) {
               if (module.isOpened) {
                  for (Component setting : module.settings) {
                     if (setting instanceof BindComponent bind && bind.isBinding && module.isVisible(setting)) {
                        return bind;
                     }
                  }
               }
            }
         }
      }

      return null;
   }

   void releasePointer() {
      this.releasePointer(false);
   }

   void pausePointer() {
      this.releasePointer(true);
   }

   private void releasePointer(boolean preserveSearch) {
      this.pressedPanel = null;

      for (CategoryComponent panel : this.panels) {
         panel.onGuiClosed();
      }

      if (this.commandInput != null) {
         this.commandInput.setFocused(false);
      }

      if (this.searchInput != null) {
         this.searchInput.setFocused(false);
      }

      if (!preserveSearch) {
         this.clearSearch();
      }
   }

   private void unfocusText(CategoryComponent clicked, int x, int y) {
      for (CategoryComponent panel : this.panels) {
         if (panel.isOpened()) {
            for (ModuleComponent module : panel.getModules()) {
               if (module.isOpened) {
                  for (Component setting : module.settings) {
                     if (setting instanceof FocusableTextComponent input && input.isTextInputFocused() && (panel != clicked || !input.containsClick(x, y))) {
                        input.unfocusTextInput();
                     }
                  }
               }
            }
         }
      }
   }

   private CategoryComponent topmostAt(int x, int y) {
      for (int i = this.renderOrder.size() - 1; i >= 0; i--) {
         CategoryComponent panel = this.renderOrder.get(i);
         if (this.motion(panel) > 0.2F && !panel.hiddenBySearch() && panel.overRect(this.panelX(panel, x), this.panelY(panel, y))) {
            return panel;
         }
      }

      return null;
   }

   private float motion(CategoryComponent panel) {
      return Gui.animations.isToggled() ? this.panelMotion[panel.category.ordinal()] : 1.0F;
   }

   private int panelX(CategoryComponent panel, int x) {
      float center = panel.getX() + panel.getWidth() * 0.5F;
      return (int)Math.floor(center + (x - center) / this.motion(panel));
   }

   private int panelY(CategoryComponent panel, int y) {
      float center = panel.getY() + panel.panelHeight() * 0.5F;
      return (int)Math.floor(center + (y - center) / this.motion(panel));
   }

   private int logical(int coordinate) {
      return (int)Math.floor(coordinate / this.scale);
   }

   private boolean consoleAt(int x, int y) {
      return consoleEnabled()
         && x >= this.commandInput.xPosition - 5
         && x < this.commandInput.xPosition + this.commandWidth + 4
         && y >= this.commandInput.yPosition - 58
         && y < this.commandInput.yPosition + 21;
   }

   private static boolean consoleEnabled() {
      return ModuleManager.commandLine != null && ModuleManager.commandLine.isEnabled();
   }

   private static final class Column {
      final List<CategoryComponent> panels = new ArrayList<>();
      float preferredHeight;
      float x;
      float y;
      float availableHeight;

      Column() {
      }
   }
}
