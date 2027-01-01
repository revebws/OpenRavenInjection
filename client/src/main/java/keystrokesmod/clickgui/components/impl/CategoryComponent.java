package keystrokesmod.clickgui.components.impl;

import io.github.raveninjection.client.gui.GuiTheme;
import io.github.raveninjection.client.render.AtlasText;
import io.github.raveninjection.client.render.GuiBatch;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import keystrokesmod.Raven;
import keystrokesmod.clickgui.animation.ScrollOffsetAnimation;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Timer;
import keystrokesmod.utility.font.RavenFontRenderer;
import keystrokesmod.utility.profile.Manager;
import keystrokesmod.utility.profile.Profile;
import net.minecraft.util.MathHelper;
import org.lwjgl.opengl.GL11;

public class CategoryComponent {
   private static final int CATEGORY_ANIMATION_MS = 220;
   private static long interactionSequence;
   private static final GuiBatch SHAPES = new GuiBatch();
   private static final Comparator<Module> MODULE_NAME_COMPARATOR = Comparator.comparingInt(CategoryComponent::getModuleNameGroup)
      .thenComparing(Module::getDisplayName, String.CASE_INSENSITIVE_ORDER)
      .thenComparing(Module::getName);
   public List<ModuleComponent> modules = new CopyOnWriteArrayList<>();
   public category category;
   public boolean opened;
   public float width;
   public float y;
   public float x;
   public float titleHeight;
   public boolean dragging;
   public float xx;
   public float yy;
   public boolean hovering = false;
   public boolean hoveringOverCategory = false;
   public Timer smoothTimer;
   public float big;
   private float lastHeight;
   public float moduleY;
   private float screenHeight;
   private float screenWidth;
   private float layoutBottom;
   private boolean customPosition;
   private final String label;
   private GuiTheme palette = GuiTheme.ECLIPSE;
   private int accentStart;
   private int accentEnd;
   private float accentPhase;
   private boolean animateAccent;
   private float animationStartHeight;
   private final ScrollOffsetAnimation scrollAnim = new ScrollOffsetAnimation(200L);
   private final ArrayList<ModuleComponent> visibleModules = new ArrayList<>();
   private final ArrayList<ModuleComponent> allModules = new ArrayList<>();
   private String filter = "";
   private boolean openedBySearch;
   public long lastInteractedTime = 0L;

   public CategoryComponent(category category) {
      this(category, true);
   }

   public CategoryComponent(category category, boolean populate) {
      this.category = category;
      String name = category.name();
      this.label = Character.toUpperCase(name.charAt(0)) + name.substring(1);
      this.width = 92.0F;
      this.x = 5.0F;
      this.moduleY = this.y = 5.0F;
      this.titleHeight = 13.0F;
      float moduleRenderY = this.titleHeight + 3.0F;
      this.scrollAnim.reset(this.moduleY);
      this.lastHeight = this.y + this.titleHeight + 4.0F;
      this.animationStartHeight = this.lastHeight;
      if (populate) {
         for (Module mod : sortModules(Raven.getModuleManager().inCategory(this.category))) {
            if (Gui.shouldShowModule(mod)) {
               ModuleComponent b = new ModuleComponent(mod, this, moduleRenderY);
               this.modules.add(b);
               moduleRenderY += 16.0F;
            }
         }

         this.allModules.addAll(this.modules);
      }
   }

   public List<ModuleComponent> getModules() {
      return this.modules;
   }

   public void reloadModules() {
      Map<String, Boolean> openStates = this.captureModuleOpenStates();
      this.modules.clear();
      this.titleHeight = 13.0F;
      float moduleRenderY = this.titleHeight + 3.0F;

      for (Module mod : sortModules(Raven.getModuleManager().inCategory(this.category))) {
         if (Gui.shouldShowModule(mod)) {
            ModuleComponent component = new ModuleComponent(mod, this, moduleRenderY);
            component.restoreOpenState(Boolean.TRUE.equals(openStates.get(mod.getName())));
            this.modules.add(component);
            moduleRenderY += 16.0F;
         }
      }

      this.applyFilter();
      this.syncAfterModuleReload();
   }

   public void reloadModules(boolean isProfile) {
      Map<String, Boolean> openStates = this.captureModuleOpenStates();
      this.modules.clear();
      this.titleHeight = 13.0F;
      float moduleRenderY = this.titleHeight + 3.0F;
      if (this.category == keystrokesmod.module.Module.category.profiles && isProfile
         || this.category == keystrokesmod.module.Module.category.scripts && !isProfile) {
         ModuleComponent manager = new ModuleComponent(isProfile ? new Manager() : new keystrokesmod.script.Manager(), this, moduleRenderY);
         manager.restoreOpenState(Boolean.TRUE.equals(openStates.get(manager.mod.getName())));
         this.modules.add(manager);
         if (Raven.profileManager == null && isProfile || Raven.scriptManager == null && !isProfile) {
            this.applyFilter();
            return;
         }

         if (isProfile) {
            List<Module> profileModules = new ArrayList<>();

            for (Profile profile : Raven.profileManager.profiles) {
               profileModules.add(profile.getModule());
            }

            for (Module module : sortModules(profileModules)) {
               moduleRenderY += 16.0F;
               ModuleComponent b = new ModuleComponent(module, this, moduleRenderY);
               b.restoreOpenState(Boolean.TRUE.equals(openStates.get(module.getName())));
               this.modules.add(b);
            }
         } else {
            Collection<Module> modulesCollection = Raven.scriptManager.scripts.values();

            for (Module module : sortModules(modulesCollection)) {
               moduleRenderY += 16.0F;
               ModuleComponent b = new ModuleComponent(module, this, moduleRenderY);
               b.restoreOpenState(Boolean.TRUE.equals(openStates.get(module.getName())));
               this.modules.add(b);
            }
         }
      }

      this.applyFilter();
      this.syncAfterModuleReload();
   }

   public void setFilter(String query) {
      if (!query.equals(this.filter)) {
         boolean wasSearching = !this.filter.isEmpty();
         this.filter = query;
         if (!wasSearching) {
            if (!this.opened) {
               this.opened = true;
               this.openedBySearch = true;
               this.smoothTimer = null;
            }
         } else if (query.isEmpty() && this.openedBySearch) {
            this.opened = false;
            this.openedBySearch = false;
            this.smoothTimer = null;
         }

         this.filterModules();
         this.syncAfterModuleReload();
      }
   }

   public boolean hiddenBySearch() {
      return !this.filter.isEmpty() && this.modules.isEmpty();
   }

   private void applyFilter() {
      this.allModules.clear();
      this.allModules.addAll(this.modules);
      this.filterModules();
   }

   private void filterModules() {
      this.modules.clear();

      for (ModuleComponent component : this.allModules) {
         if (this.filter.isEmpty() || component.mod != null && searchKey(component.mod.getName()).contains(this.filter)) {
            this.modules.add(component);
         }
      }
   }

   public static String searchKey(String text) {
      StringBuilder key = new StringBuilder(text.length());

      for (int i = 0; i < text.length(); i++) {
         char character = text.charAt(i);
         if (!Character.isWhitespace(character) && character != '-' && character != '_') {
            key.append(Character.toLowerCase(character));
         }
      }

      return key.toString();
   }

   private static List<Module> sortModules(Collection<Module> modules) {
      List<Module> sortedModules = new ArrayList<>(modules);
      sortedModules.sort(MODULE_NAME_COMPARATOR);
      return sortedModules;
   }

   private static int getModuleNameGroup(Module module) {
      String name = module.getName();
      if (name != null && !name.isEmpty()) {
         char firstCharacter = name.charAt(0);
         if (Character.isLetter(firstCharacter)) {
            return 0;
         } else {
            return Character.isDigit(firstCharacter) ? 1 : 2;
         }
      } else {
         return 2;
      }
   }

   private Map<String, Boolean> captureModuleOpenStates() {
      Map<String, Boolean> openStates = new HashMap<>();

      for (ModuleComponent moduleComponent : this.modules) {
         if (moduleComponent.mod != null) {
            openStates.put(moduleComponent.mod.getName(), moduleComponent.isOpened);
         }
      }

      return openStates;
   }

   private void syncAfterModuleReload() {
      CategoryComponent.CategoryLayoutMetrics layoutMetrics = this.computeLayoutMetrics(this.opened || this.smoothTimer != null);
      float minScrollY = layoutMetrics.minScrollY;
      float maxScrollY = this.y;
      float clampedScroll = Math.max(minScrollY, Math.min(maxScrollY, this.scrollAnim.getTarget()));
      this.moduleY = clampedScroll;
      this.scrollAnim.reset(clampedScroll);
      if (this.opened && !this.modules.isEmpty()) {
         this.big = layoutMetrics.visibleHeight;
         this.lastHeight = layoutMetrics.contentBottom;
      } else {
         if (!this.opened && this.smoothTimer == null) {
            this.big = 0.0F;
         }

         this.lastHeight = this.y + this.titleHeight + 4.0F;
      }
   }

   public void setX(float newX, boolean limit) {
      if (limit) {
         newX = Math.max(newX, 2.0F);
         newX = Math.min(newX, this.screenWidth - this.width - 4.0F);
      }

      this.x = newX;
   }

   public void setY(float y, boolean limit) {
      if (limit) {
         y = Math.max(y, 1.0F);
         float maxY = this.screenHeight - this.titleHeight - 5.0F;
         y = Math.min(y, maxY);
      }

      float scrollOffset = this.scrollAnim.getTarget() - this.y;
      this.lastHeight = this.lastHeight + (y - this.y);
      this.animationStartHeight = this.animationStartHeight + (y - this.y);
      this.y = y;
      float newTarget = y + scrollOffset;
      this.moduleY = newTarget;
      this.scrollAnim.reset(newTarget);
   }

   public void overTitle(boolean d) {
      this.dragging = d;
   }

   public boolean isOpened() {
      return this.opened;
   }

   public void markInteracted() {
      this.lastInteractedTime = ++interactionSequence;
   }

   public void mouseClicked(boolean on) {
      this.animationStartHeight = this.lastHeight;
      this.opened = on;
      this.openedBySearch = false;
      this.smoothTimer = Gui.animations.isToggled() ? new Timer(220.0F) : null;
      if (this.smoothTimer != null) {
         this.smoothTimer.start();
      }
   }

   public void onScroll(int mouseScrollInput) {
      this.onScroll(mouseScrollInput, Float.NaN, Float.NaN);
   }

   public void onScroll(int mouseScrollInput, float mouseX, float mouseY) {
      for (ModuleComponent mod : this.modules) {
         mod.onScroll(mouseScrollInput);
      }

      if (this.hoveringOverCategory && this.opened) {
         if (!Float.isNaN(mouseX) && !Float.isNaN(mouseY)) {
            for (ModuleComponent mod : this.modules) {
               for (Component comp : mod.settings) {
                  if (mod.isOpened && mod.isVisible(comp)) {
                     if (comp instanceof AbstractSearchListComponent searchListComponent) {
                        if (searchListComponent.capturesCategoryScroll(mouseX, mouseY)) {
                           return;
                        }
                     } else if (comp instanceof PlayerListComponent plc) {
                        if (plc.capturesCategoryScroll(mouseX, mouseY)) {
                           return;
                        }
                     } else if (comp instanceof StringListComponent slc && slc.capturesCategoryScroll(mouseX, mouseY)) {
                        return;
                     }
                  }
               }
            }
         }

         this.markInteracted();
         float scrollSpeed = (float)Gui.scrollSpeed.getInput();
         float minScrollY = this.computeMinScrollY();
         float maxScrollY = this.y;
         float delta = scrollSpeed * (mouseScrollInput / 120.0F);
         if (delta != 0.0F) {
            this.scrollAnim.extend(delta);
         }

         this.scrollAnim.clampTarget(minScrollY, maxScrollY);
      }
   }

   private float computeMinScrollY() {
      return this.computeLayoutMetrics(false).minScrollY;
   }

   public void prepareFrame(GuiTheme theme, int first, int second, float phase, boolean animated) {
      this.palette = theme;
      this.animateAccent = animated;
      this.accentPhase = phase;
      this.accentStart = first;
      this.accentEnd = second;
      if (this.smoothTimer != null && System.currentTimeMillis() - this.smoothTimer.last >= 220L) {
         this.smoothTimer = null;
      }

      boolean showModules = this.opened || this.smoothTimer != null;
      if (showModules) {
         for (ModuleComponent component : this.modules) {
            component.updateAnimationState();
         }
      }

      CategoryComponent.CategoryLayoutMetrics metrics = this.computeLayoutMetrics(showModules);
      this.big = showModules ? metrics.visibleHeight : 0.0F;
      this.scrollAnim.clampTarget(metrics.minScrollY, this.y);
      this.moduleY = Math.max(metrics.minScrollY, Math.min(this.y, animated ? this.scrollAnim.getValue() : this.scrollAnim.getTarget()));
      float targetBottom = this.opened ? metrics.contentBottom : this.y + this.titleHeight + 4.0F;
      this.lastHeight = this.smoothTimer == null ? targetBottom : this.smoothTimer.getValueFloat(this.animationStartHeight, targetBottom, 1);
   }

   public int accentAt(float rowY) {
      float blend = this.animateAccent
         ? 0.5F + 0.5F * MathHelper.sin(this.accentPhase + rowY * 0.0295F)
         : MathHelper.clamp_float((rowY - this.y) / this.panelHeight(), 0.0F, 1.0F);
      return GuiBatch.mix(this.accentStart, this.accentEnd, blend);
   }

   public GuiTheme palette() {
      return this.palette;
   }

   public float panelHeight() {
      return Math.max(this.titleHeight + 4.0F, this.lastHeight - this.y);
   }

   public float headerHeight() {
      return this.titleHeight + 4.0F;
   }

   public float expandedHeightHint() {
      return this.headerHeight() + this.modules.size() * 16;
   }

   public float desiredHeight() {
      float height = this.headerHeight();
      if (this.opened || this.smoothTimer != null) {
         for (ModuleComponent module : this.modules) {
            height += module.getHeightF();
         }
      }

      return height;
   }

   void drawSettingText(String label, String value, float top, float height, float indent, float trailing, int labelColor, int valueColor) {
      RavenFontRenderer font = Gui.getClickGuiSettingFontRenderer();
      this.drawSettingText(label, value, top, height, indent, trailing, labelColor, valueColor, font);
   }

   void drawSettingText(
      String label, String value, float top, float height, float indent, float trailing, int labelColor, int valueColor, RavenFontRenderer valueFont
   ) {
      RavenFontRenderer font = Gui.getClickGuiSettingFontRenderer();
      float textScale = 0.83F;
      float left = this.x + 5.0F + indent;
      float right = this.x + this.width - 5.0F - trailing;
      int available = Math.max(1, (int)((right - left) / textScale));
      String valueText = fitText(valueFont, value, label.isEmpty() ? available : available * 9 / 16);
      int valueWidth = valueFont.getStringWidth(valueText);
      String labelText = fitText(font, label, available - valueWidth - (valueText.isEmpty() ? 0 : 4));
      float textY = (top + (height - font.getFontHeight() * textScale) * 0.5F) / textScale;
      GL11.glPushMatrix();
      GL11.glScalef(textScale, textScale, 1.0F);

      try {
         font.drawString(labelText, left / textScale, textY, labelColor, false);
         if (!valueText.isEmpty()) {
            valueFont.drawString(valueText, right / textScale - valueWidth, textY, valueColor, false);
         }
      } finally {
         GL11.glPopMatrix();
      }
   }

   private static String fitText(RavenFontRenderer font, String text, int available) {
      if (font.getStringWidth(text) <= available) {
         return text;
      }

      int end = text.length();
      int width = available - font.getStringWidth("…");

      while (end > 0 && font.getStringWidth(text.substring(0, end)) > width) {
         end = text.offsetByCodePoints(end, -1);
      }

      return end > 0 ? text.substring(0, end) + "…" : "";
   }

   public void render(long now) {
      RavenFontRenderer font = Gui.getClickGuiHeaderFontRenderer();
      float nameX = this.x + (this.width - font.getStringWidth(this.label) - 14.0F) * 0.5F + 14.0F;
      float centerY = this.y + 1.0F + (this.titleHeight + 2.0F) * 0.5F;
      float textY = centerY - (font.getTextTopOffset() + font.getTextBottomOffset()) * 0.5F;
      int accent = GuiBatch.mix(this.accentAt(this.y), this.palette.text, 0.1F);
      SHAPES.begin();
      SHAPES.box(this.x, this.y, this.width, this.panelHeight(), 4.0F, this.palette.background);
      SHAPES.box(this.x + 1.0F, this.y + 1.0F, this.width - 2.0F, this.titleHeight + 2.0F, 3.0F, this.palette.panel);
      SHAPES.categoryIcon(this.category, nameX - 13.0F, centerY - 5.0F, 10.0F, accent);
      SHAPES.end();
      font.drawString(this.label, nameX, textY, accent, false);
      float viewportTop = this.y + this.titleHeight + 3.0F;
      float viewportHeight = Math.max(0.0F, this.lastHeight - viewportTop - 1.0F);
      if ((this.opened || this.smoothTimer != null) && viewportHeight > 0.0F) {
         RenderUtils.scissorPushGui(this.x + 1.0F, viewportTop, this.width - 2.0F, viewportHeight);
         GL11.glPushMatrix();
         GL11.glTranslatef(0.0F, this.moduleY - this.y, 0.0F);

         try {
            this.visibleModules.clear();

            for (ModuleComponent component : this.modules) {
               float moduleTop = this.moduleY + component.yPos;
               if (moduleTop < this.lastHeight && moduleTop + component.getHeightF() > viewportTop) {
                  this.visibleModules.add(component);
               }
            }

            SHAPES.begin();

            for (int i = 0; i < this.visibleModules.size(); i++) {
               this.visibleModules.get(i).drawRow(SHAPES, now, this.animateAccent);
            }

            SHAPES.end();
            RavenFontRenderer names = Gui.getClickGuiSettingFontRenderer();
            AtlasText batch = names instanceof AtlasText atlas && atlas.beginBatch() ? atlas : null;

            try {
               for (int i = 0; i < this.visibleModules.size(); i++) {
                  this.visibleModules.get(i).drawName(names, batch);
               }
            } finally {
               if (batch != null) {
                  batch.endBatch();
               }
            }

            for (int i = 0; i < this.visibleModules.size(); i++) {
               this.visibleModules.get(i).drawDetails();
            }
         } finally {
            GL11.glPopMatrix();
            RenderUtils.scissorPop();
         }
      }
   }

   public void updateHeight() {
      float y = this.titleHeight + 3.0F;

      for (Component component : this.modules) {
         component.updateHeight(y);
         y += component.getHeightF();
      }
   }

   public float getX() {
      return this.x;
   }

   public float getY() {
      return this.y;
   }

   public float getModuleY() {
      return this.moduleY;
   }

   public float getWidth() {
      return this.width;
   }

   public void mousePosition(int mouseX, int mouseY, boolean isTopmostUnderCursor) {
      if (this.dragging) {
         float newX = mouseX - this.xx;
         float newY = mouseY - this.yy;
         newX = Math.max(newX, 2.0F);
         newX = Math.min(newX, this.screenWidth - this.width - 4.0F);
         newY = Math.max(newY, 1.0F);
         int maxY = (int)(this.screenHeight - this.titleHeight - 5.0F);
         newY = Math.min(newY, maxY);
         if (this.x != newX || this.y != newY) {
            this.customPosition = true;
         }

         this.setX(newX, false);
         this.setY(newY, false);
      }

      this.hoveringOverCategory = isTopmostUnderCursor && this.overCategory(mouseX, mouseY);
      this.hovering = isTopmostUnderCursor && this.overTitle(mouseX, mouseY);
   }

   public boolean overTitle(int x, int y) {
      return x >= this.x && x <= this.x + this.width && y >= this.y && y < this.y + this.titleHeight + 3.0F;
   }

   public boolean overCategory(int x, int y) {
      return x >= this.x && x <= this.x + this.width && y >= this.y && y <= this.lastHeight;
   }

   public boolean draggable(int x, int y) {
      return this.overTitle(x, y);
   }

   public boolean overRect(int x, int y) {
      return x >= this.x && x <= this.x + this.width && y >= this.y && y <= this.lastHeight;
   }

   public void setScreenSize(float screenWidth, float screenHeight) {
      this.screenWidth = screenWidth;
      this.screenHeight = screenHeight;
   }

   public void configureDropdown(float panelWidth, float bottom) {
      this.width = panelWidth;
      this.layoutBottom = bottom;
   }

   public void placeAutomatically(float x, float y, float panelWidth, float height) {
      if (this.x != x) {
         this.setX(x, false);
      }

      if (this.y != y) {
         this.setY(y, false);
      }

      this.configureDropdown(panelWidth, y + height);
   }

   public boolean hasCustomPosition() {
      return this.customPosition;
   }

   public void limitPositions() {
      this.setX(this.x, true);
      this.setY(this.y, true);
   }

   public void applySavedState(float x, float y, boolean opened, boolean clampToScreen) {
      this.customPosition = clampToScreen;
      if (clampToScreen && this.screenWidth > 0.0F && this.screenHeight > 0.0F) {
         this.setX(x, true);
         this.setY(y, true);
      } else {
         float scrollOffset = this.scrollAnim.getTarget() - this.y;
         this.x = x;
         this.y = y;
         float newTarget = y + scrollOffset;
         this.moduleY = newTarget;
         this.scrollAnim.reset(newTarget);
      }

      this.opened = opened;
      this.smoothTimer = null;
      if (opened && !this.modules.isEmpty()) {
         CategoryComponent.CategoryLayoutMetrics layoutMetrics = this.computeLayoutMetrics(true);
         this.big = layoutMetrics.visibleHeight;
         this.lastHeight = layoutMetrics.contentBottom;
      } else {
         this.big = 0.0F;
         this.lastHeight = this.y + this.titleHeight + 4.0F;
      }

      this.moduleY = this.y;
      this.scrollAnim.reset(this.y);
   }

   public void onGuiClosed() {
      this.dragging = false;
      this.hovering = this.hoveringOverCategory = false;

      for (ModuleComponent module : this.modules) {
         module.onGuiClosed();
      }

      if (this.smoothTimer != null) {
         float finalHeight = this.y + this.titleHeight;
         if (this.opened && !this.modules.isEmpty()) {
            float modulesHeight = 0.0F;

            for (ModuleComponent c : this.modules) {
               modulesHeight += c.getHeightF();
            }

            finalHeight += modulesHeight + 4.0F;
         } else {
            finalHeight += 4.0F;
         }

         this.lastHeight = finalHeight;
      }

      this.smoothTimer = null;
      this.moduleY = this.scrollAnim.getTarget();
      this.scrollAnim.reset(this.moduleY);
   }

   private CategoryComponent.CategoryLayoutMetrics computeLayoutMetrics(boolean updateModuleOffsets) {
      if (!this.modules.isEmpty() && (this.opened || this.smoothTimer != null)) {
         float limit = this.customPosition ? this.screenHeight - 9.0F : this.layoutBottom;
         if (limit <= 0.0F) {
            limit = this.screenHeight - 9.0F;
         }

         float maxModulesHeight = Math.max(0.0F, limit - this.y - this.titleHeight - 4.0F);
         float visibleHeight = 0.0F;
         float totalScrollExtent = 0.0F;
         float moduleOffset = this.titleHeight + 3.0F;

         for (ModuleComponent component : this.modules) {
            if (updateModuleOffsets) {
               component.updateHeight(moduleOffset);
            }

            float componentHeight = component.getHeightF();
            moduleOffset += componentHeight;
            totalScrollExtent += component.getScrollExtentHeightF();
            if (visibleHeight < maxModulesHeight) {
               visibleHeight += Math.min(componentHeight, maxModulesHeight - visibleHeight);
            }
         }

         float viewport = Math.min(maxModulesHeight, totalScrollExtent);
         float overflow = Math.max(0.0F, totalScrollExtent - viewport);
         float minScrollY = overflow > 0.0F ? this.y - overflow : this.y;
         float contentBottom = this.y + this.titleHeight + visibleHeight + 4.0F;
         return new CategoryComponent.CategoryLayoutMetrics(Math.max(0.0F, visibleHeight), minScrollY, contentBottom);
      } else {
         return new CategoryComponent.CategoryLayoutMetrics(0.0F, this.y, this.y + this.titleHeight + 4.0F);
      }
   }

   private static final class CategoryLayoutMetrics {
      private final float visibleHeight;
      private final float minScrollY;
      private final float contentBottom;

      CategoryLayoutMetrics(float visibleHeight, float minScrollY, float contentBottom) {
         this.visibleHeight = visibleHeight;
         this.minScrollY = minScrollY;
         this.contentBottom = contentBottom;
      }
   }
}
