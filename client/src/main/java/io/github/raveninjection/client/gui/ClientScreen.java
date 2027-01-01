package io.github.raveninjection.client.gui;

import io.github.raveninjection.client.gui.breeze.BreezeDescriptions;
import io.github.raveninjection.client.gui.breeze.BreezeLayout;
import io.github.raveninjection.client.platform.PlatformCursor;
import io.github.raveninjection.client.render.AtlasText;
import io.github.raveninjection.client.render.GuiBatch;
import io.github.raveninjection.client.runtime.GuiKeyBinding;
import io.github.raveninjection.client.runtime.InjectionRuntime;
import io.github.raveninjection.client.runtime.ModuleRuntime;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.DoubleConsumer;
import keystrokesmod.Raven;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.clickgui.components.impl.BindComponent;
import keystrokesmod.clickgui.components.impl.BlockSearchComponent;
import keystrokesmod.clickgui.components.impl.CategoryComponent;
import keystrokesmod.clickgui.components.impl.ColorComponent;
import keystrokesmod.clickgui.components.impl.InventoryItemSearchComponent;
import keystrokesmod.clickgui.components.impl.ItemSearchComponent;
import keystrokesmod.clickgui.components.impl.ModuleComponent;
import keystrokesmod.clickgui.components.impl.PlayerListComponent;
import keystrokesmod.clickgui.components.impl.PotionSearchComponent;
import keystrokesmod.clickgui.components.impl.StringListComponent;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.client.CommandLine;
import keystrokesmod.module.impl.client.Detach;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.BlockListSetting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.InventoryItemListSetting;
import keystrokesmod.module.setting.impl.ItemListSetting;
import keystrokesmod.module.setting.impl.KeySetting;
import keystrokesmod.module.setting.impl.PlayerListSetting;
import keystrokesmod.module.setting.impl.PotionListSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.module.setting.impl.StringListSetting;
import keystrokesmod.module.setting.impl.TextSetting;
import keystrokesmod.utility.CommandHandler;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.font.FontManager;
import keystrokesmod.utility.font.RavenFontRenderer;
import keystrokesmod.utility.profile.Profile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.MathHelper;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

public class ClientScreen extends GuiScreen {
   private static final int W = 756;
   private static final int H = 452;
   private static final int NAV = 142;
   private static final int BOTTOM = 440;
   private static final int BODY_TOP = 60;
   private static final int LIST_TOP = 99;
   private static final int SETTINGS_TOP = 112;
   private static final int MODULE_HEIGHT = 37;
   private static final int CARD_HEIGHT = 34;
   private static final int DETAIL_HEADER_Y = 72;
   private static final float BRAND_SCALE = 2.25F;
   private static final long DRAWER_NANOS = 190000000L;
   private static final long WINDOW_OPEN_NANOS = 240000000L;
   private static final long WINDOW_CLOSE_NANOS = 195000000L;
   private static final long OPTION_OPEN_NANOS = 170000000L;
   private static final long OPTION_CLOSE_NANOS = 145000000L;
   private static final long ACCENT_PERIOD_NANOS = 5600000000L;
   private static final int SEARCH_X = 462;
   private static final int SEARCH_W = 210;
   private static final int SEARCH_Y = 14;
   private static final int SEARCH_H = 30;
   private static final int SEARCH_TEXT_X = 491;
   private static final int SEARCH_TEXT_WIDTH = 151;
   private static final int THEME_X = 682;
   private static final int CLOSE_X = 714;
   private static final int CONTROL_RIGHT = 728;
   private static final int TOGGLE_X = 698;
   private static final String[] DIGITS = new String[]{"0", "1", "2", "3", "4", "5", "6", "7", "8", "9"};
   private static final float[] CATEGORY_ICON_SIZE = new float[]{13.0F, 13.5F, 13.5F, 13.0F, 12.5F, 13.5F, 14.0F, 14.0F, 13.0F, 13.0F, 13.0F};
   private static final int ICON_SEARCH = 11;
   private static final int ICON_CLOSE = 12;
   private static final int ICON_KEY = 13;
   private static final int ICON_DOWN = 14;
   private static final int ICON_RIGHT = 15;
   private static final int ICON_CHECK = 16;
   private static final int ICON_TERMINAL = 18;
   private static final int ICON_PALETTE = 19;
   private static final int OPTION_HEIGHT = 24;
   private static final int OPTION_LIMIT = 8;
   private static final int GRID_GAP = 8;
   private static final int BACK_SIZE = 24;
   private static final int HEADER_CONTROL_H = 24;
   private static final long SAVE_DELAY_NANOS = 1500000000L;
   private static final int PICKER_W = 300;
   private static final int PICKER_SV_W = 150;
   private static final int PICKER_SV_H = 110;
   private static final int PICKER_BAR_H = 10;
   private static final int UNLOAD_COLOR = -43691;
   private static final int UNLOAD_DIALOG_X = 200;
   private static final int UNLOAD_DIALOG_Y = 142;
   private static final int UNLOAD_DIALOG_W = 356;
   private static final int UNLOAD_DIALOG_H = 168;
   private static final int UNLOAD_BUTTON_Y = 261;
   private static final category[] CATEGORIES = keystrokesmod.module.Module.category.values();
   private static final String[] CATEGORY_LABELS = new String[CATEGORIES.length];
   private static final String[] BRAND_GLYPHS = "RavenInjection".chars().mapToObj(c -> String.valueOf((char)c)).toArray(String[]::new);
   private static float activeScale;
   private static float activeOffsetX;
   private static float activeOffsetY;
   private final GuiBatch shapes = new GuiBatch();
   private final List<ClientScreen.ModuleRow> modules = new ArrayList<>();
   private final List<ClientScreen.Row> rows = new ArrayList<>();
   private final IdentityHashMap<Setting, ClientScreen.Row> rowCache = new IdentityHashMap<>();
   private final float[] categoryHover = new float[CATEGORIES.length];
   private category category = keystrokesmod.module.Module.category.combat;
   private Module selected;
   private GuiTextField search;
   private GuiTextField textEditor;
   private GuiTextField commandInput;
   private SliderValueEditor sliderEditor;
   private TextSetting editingText;
   private Component editor;
   private CategoryComponent editorCategory;
   private Setting editingSetting;
   private Setting bindingSetting;
   private boolean bindingModule;
   private boolean dirty = true;
   private boolean closing;
   private boolean focused;
   private boolean settingsOpen;
   private boolean keyboardSelection;
   private boolean rowLayoutReady;
   private int detailLeft = 410;
   private SliderSetting dragging;
   private float left;
   private float top;
   private float scale = 1.0F;
   private float baseScale = 1.0F;
   private float editorScale;
   private float listTarget;
   private float listScroll;
   private float settingsTarget;
   private float settingsScroll;
   private float openAmount = 1.0F;
   private float closeFrom = 1.0F;
   private float categoryY = categoryTop(0);
   private float contentAmount = 1.0F;
   private float gridAmount = -1.0F;
   private long saveDueAt;
   private ColorSetting colorEditing;
   private GuiTextField hexInput;
   private int colorOriginal;
   private int colorPart;
   private float pickHue;
   private float pickSaturation;
   private float pickBrightness;
   private float consoleOpacity;
   private float headerEnabled;
   private float drawerAmount;
   private float drawerFrom;
   private float searchFocus;
   private float closeHover;
   private float themeHover;
   private float listScrollbarHover;
   private float settingsScrollbarHover;
   private float headerToggleHover;
   private float bindHover;
   private float backHover;
   private long openedAt;
   private long closingAt;
   private long contentAt;
   private long lastFrame;
   private long drawerAt;
   private int modalLeft;
   private int modalTop;
   private int modalWidth;
   private int modalHeight;
   private int lastMouseX;
   private int lastMouseY;
   private GuiTheme palette = GuiTheme.ECLIPSE;
   private int accent = this.palette.first;
   private int accentEnd = this.palette.second;
   private int muted;
   private int disabledColor;
   private int panelColor;
   private int navigationColor;
   private int settingsColor;
   private int cardColor;
   private int edgeColor;
   private float accentPhase;
   private boolean effects;
   private boolean flowingAccent;
   private int framebufferScale;
   private RavenFontRenderer font;
   private RavenFontRenderer small;
   private RavenFontRenderer title;
   private RavenFontRenderer moduleFont;
   private RavenFontRenderer valueFont;
   private float digitWidth;
   private GuiInputFont inputFont;
   private final DropdownLayout dropdown;
   private boolean dropdownActive;
   private final BreezeLayout breeze;
   private boolean breezeActive;
   private boolean unloadConfirmation;
   private boolean unloadPending;
   private boolean unloadConfirmFocused;
   private String unloadError;
   private float unloadHover;
   private float unloadScale;
   private float unloadLeft;
   private float unloadTop;
   private AtlasText textBatch;
   private String lastSearch;
   private String moduleCount;
   private String selectedTitle;
   private String queryKey;
   private String tooltipCandidate;
   private String tooltipText;
   private String[] tooltipLines;
   private long tooltipAt;
   private boolean searching;
   private long fontGeneration;
   private String fontFamily;
   private int firstModule;
   private int lastModule;
   private int firstRow;
   private int lastRow;
   private int selectedIndex;
   private int scrollDrag;
   private float scrollGrab;
   private SliderSetting options;
   private SliderSetting optionView;
   private Module optionsOwner;
   private int optionFirst;
   private int optionFocus;
   private int optionCount;
   private int optionMinimum;
   private float optionX;
   private float optionY;
   private float optionWidth;
   private float optionAnchor;
   private float optionAmount;
   private float optionFrom;
   private long optionAt;
   private int[][] optionColors;
   private String[] optionLabels;
   private float[] optionHover;

   public ClientScreen() {
      this(null);
   }

   protected ClientScreen(List<CategoryComponent> panels) {
      this.muted = this.palette.muted;
      this.framebufferScale = 1;
      this.unloadScale = 1.0F;
      this.lastSearch = "";
      this.moduleCount = "0";
      this.queryKey = "";
      this.dropdown = panels == null ? null : new DropdownLayout(panels);
      this.breeze = panels == null ? null : new BreezeLayout(this);
   }

   public void initMain() {
      this.dirty = true;
   }

   public boolean requestUnloadConfirmation() {
      if (this.unloadConfirmation) {
         return true;
      }

      this.sliderEditor = null;
      if (this.modalOpen()) {
         this.closeEditor(true);
      }

      this.releasePointer(true);
      this.unloadGeometry();
      if (this.search != null) {
         this.search.setFocused(false);
      }

      if (this.commandInput != null) {
         this.commandInput.setFocused(false);
      }

      this.unloadConfirmation = true;
      this.unloadPending = this.unloadConfirmFocused = false;
      this.unloadError = null;
      return true;
   }

   private void confirmUnload() {
      if (this.unloadConfirmation && !this.unloadPending) {
         this.unloadPending = InjectionRuntime.requestDetach();
         if (!this.unloadPending) {
            this.unloadError = "Unload is only available after injection.";
         }
      }
   }

   private void cancelUnload() {
      if (!this.unloadPending) {
         this.unloadConfirmation = this.unloadConfirmFocused = false;
         this.unloadError = null;
      }
   }

   public void settingsChanged(Module module) {
      if (this.selected == module) {
         this.dirty = true;
      }

      if (this.breeze != null) {
         this.breeze.settingsChanged(module);
      }
   }

   public boolean openBreezeSettings(Module module) {
      return this.breezeActive && this.breeze.openSettings(module);
   }

   public boolean editSliderValue(SliderSetting setting, DoubleConsumer apply) {
      if (setting != null && !setting.isString && !this.unloadConfirmation && !this.closing) {
         this.releasePointer(true);
         if (this.search != null) {
            this.search.setFocused(false);
         }

         if (this.commandInput != null) {
            this.commandInput.setFocused(false);
         }

         this.sliderEditor = new SliderValueEditor(this.mc, setting, apply);
         return true;
      } else {
         return false;
      }
   }

   public boolean isEditingSlider(SliderSetting setting) {
      return this.sliderEditor != null && this.sliderEditor.edits(setting);
   }

   public void positionSliderValueEditor(SliderSetting setting, float right, float center, float width, float textScale) {
      if (this.isEditingSlider(setting)) {
         this.sliderEditor
            .anchor(
               right,
               center,
               width,
               textScale,
               this.overlayLayout() ? activeScale : this.scale,
               this.overlayLayout() ? activeOffsetX : this.left,
               this.overlayLayout() ? activeOffsetY : this.top
            );
      }
   }

   private boolean overlayLayout() {
      return this.dropdownActive || this.breezeActive;
   }

   private void drawSliderValueEditor() {
      if (this.sliderEditor != null) {
         this.sliderEditor.draw(this.width, this.height);
         if (this.sliderEditor.isClosed()) {
            this.sliderEditor = null;
         }
      }
   }

   public void resetPositions() {
      this.resetScrollPositions();
      if (this.dropdown != null) {
         this.dropdown.resetPositions();
      }

      if (this.breeze != null) {
         this.breeze.resetPositions();
      }
   }

   private void resetScrollPositions() {
      this.listTarget = this.listScroll = this.settingsTarget = this.settingsScroll = 0.0F;
   }

   public void reloadModulesForCurrentMode() {
      if (this.dropdownActive) {
         this.dropdown.reload();
      } else if (this.breezeActive) {
         this.breeze.reload();
      } else {
         this.filter();
      }
   }

   public void refreshAfterProfileLoad() {
      ModuleRuntime.refresh();
      this.closeOptions();
      if (this.dropdown != null) {
         this.dropdown.invalidatePositions();
      }

      this.dirty = true;
      this.reloadModulesForCurrentMode();
   }

   public void onSliderChange() {
      if (this.mc != null) {
         this.geometry();
      }

      this.dirty = true;
   }

   public void requestScaleRefresh() {
      this.geometry();
      this.dirty = true;
   }

   public static double getActiveRenderScale() {
      return Minecraft.getMinecraft().currentScreen instanceof ClientScreen ? activeScale : 1.0;
   }

   public static float getActiveRenderOffsetX() {
      return activeOffsetX;
   }

   public static float getActiveRenderOffsetY() {
      return activeOffsetY;
   }

   public static void setRenderTransform(float scale, float x, float y) {
      activeScale = scale;
      activeOffsetX = x;
      activeOffsetY = y;
   }

   @Override
   public void initGui() {
      this.sliderEditor = null;
      if (this.modalOpen()) {
         this.closeEditor(true);
      }

      this.releasePointer();
      this.clearOptionView();
      this.closing = false;
      this.unloadConfirmation = this.unloadPending = this.unloadConfirmFocused = false;
      this.unloadError = null;
      this.openAmount = animated() ? 0.0F : 1.0F;
      this.settingsOpen = false;
      this.drawerAmount = this.drawerFrom = 0.0F;
      this.openedAt = System.nanoTime();
      this.lastFrame = 0L;
      this.focused = false;
      this.dropdownActive = this.dropdown != null && Gui.usesDropdown();
      if (this.dropdownActive) {
         activeScale = this.dropdown.open(this.mc, this.width, this.height);
         this.maintainPointer();
         this.breezeActive = false;
      } else {
         this.breezeActive = this.breeze != null && Gui.usesBreeze();
         if (this.breezeActive) {
            activeScale = this.breeze.open(this.mc, this.width, this.height);
            Keyboard.enableRepeatEvents(true);
            this.maintainPointer();
         } else {
            this.framebufferScale = new ScaledResolution(this.mc).getScaleFactor();
            this.geometry();
            this.fonts();
            this.search = new GuiTextField(1, this.inputFont, 491, this.searchTextY(), 151, 30);
            this.search.setMaxStringLength(100);
            this.search.setEnableBackgroundDrawing(false);
            this.search.setText(this.lastSearch);
            this.focusSearch();
            this.commandInput = new GuiTextField(3, this.inputFont, this.detailLeft + 23, 417, 756 - this.detailLeft - 48, 16);
            this.commandInput.setMaxStringLength(256);
            this.commandInput.setEnableBackgroundDrawing(false);
            Keyboard.enableRepeatEvents(true);
            this.filter();
            this.maintainPointer();
         }
      }
   }

   private void geometry() {
      float margin = Math.min(24.0F, Math.min(this.width, this.height) * 0.045F);
      this.baseScale = Math.max(0.2F, Math.min(0.53F * Gui.getClickGuiScale(), Math.min((this.width - margin) / 756.0F, (this.height - margin) / 452.0F)));
      int nextDetailLeft = 142 + Math.round(clamp(262.0F + ((float)this.width / Math.max(1, this.height) - 1.45F) * 25.0F, 252.0F, 282.0F));
      if (this.detailLeft != nextDetailLeft) {
         this.detailLeft = nextDetailLeft;
         this.selectedTitle = null;
         this.dirty = true;
      }

      this.positionWindow();
   }

   private void positionWindow() {
      this.scale = this.baseScale * (0.82F + 0.18F * this.openAmount);
      this.left = (this.width - 756.0F * this.scale) * 0.5F;
      this.top = (this.height - 452.0F * this.scale) * 0.5F;
      if (this.openAmount == 1.0F && this.framebufferScale > 0) {
         this.left = (float)Math.round(this.left * this.framebufferScale) / this.framebufferScale;
         this.top = (float)Math.round(this.top * this.framebufferScale) / this.framebufferScale;
      }

      if (!this.overlayLayout()) {
         activeScale = this.scale;
      }
   }

   private int searchTextY() {
      return 14 + Math.round((30 - this.font.getFontHeight()) * 0.5F);
   }

   private void fonts() {
      long generation = FontManager.getGeneration();
      String family = Gui.getSelectedFontName();
      if (this.font == null || this.fontGeneration != generation || !family.equals(this.fontFamily)) {
         this.font = FontManager.getInterfaceRenderer(family, 1.15F);
         this.small = FontManager.getInterfaceRenderer(family, 0.95F);
         this.title = FontManager.getInterfaceRenderer(family, 1.6F);
         this.moduleFont = FontManager.getInterfaceRenderer(family, 1.33F);
         this.valueFont = FontManager.getInterfaceRenderer(family, 1.05F);
         this.digitWidth = 0.0F;

         for (String digit : DIGITS) {
            this.digitWidth = Math.max(this.digitWidth, this.valueFont.getStringWidth(digit));
         }

         if (this.inputFont == null) {
            this.inputFont = new GuiInputFont(this.mc, this.font);
         } else {
            this.inputFont.setRenderer(this.font);
         }

         if (this.search != null) {
            this.search.yPosition = this.searchTextY();
         }

         this.fontGeneration = generation;
         this.fontFamily = family;
         this.dirty = true;
         this.closeOptions();

         for (ClientScreen.ModuleRow row : this.modules) {
            row.label = null;
         }

         this.selectedTitle = null;

         for (ClientScreen.Row row : this.rowCache.values()) {
            row.name = row.textInput = row.value = null;
         }
      }
   }

   private void filter() {
      IdentityHashMap<Module, ClientScreen.ModuleRow> previous = new IdentityHashMap<>();

      for (ClientScreen.ModuleRow row : this.modules) {
         previous.put(row.module, row);
      }

      this.modules.clear();
      this.selectedTitle = null;
      String query = searchKey(this.lastSearch);
      this.queryKey = query;
      this.searching = !query.isEmpty();

      for (Module module : ModuleManager.modules) {
         if (Gui.shouldShowModule(module) && this.matches(module, query)) {
            this.modules.add(moduleRow(previous, module));
         }
      }

      if (Raven.scriptManager != null) {
         for (Module module : Raven.scriptManager.scripts.values()) {
            if (this.matches(module, query)) {
               this.modules.add(moduleRow(previous, module));
            }
         }
      }

      if (Raven.profileManager != null) {
         for (Profile profile : Raven.profileManager.profiles) {
            if (this.matches(profile.getModule(), query)) {
               this.modules.add(moduleRow(previous, profile.getModule()));
            }
         }
      }

      boolean found = false;

      for (ClientScreen.ModuleRow row : this.modules) {
         if (row.module == this.selected) {
            found = true;
            break;
         }
      }

      if (!found) {
         this.closeSettings();
         this.drawerAmount = this.drawerFrom = 0.0F;
         this.select(this.modules.isEmpty() ? null : this.modules.get(0).module);
      }

      this.updateSelectedIndex();
      this.moduleCount = Integer.toString(this.modules.size());
      this.listTarget = clamp(this.listTarget, 0.0F, this.listMaximum());
      this.listScroll = clamp(this.listScroll, 0.0F, this.listMaximum());
      this.dirty = true;
   }

   private static ClientScreen.ModuleRow moduleRow(IdentityHashMap<Module, ClientScreen.ModuleRow> previous, Module module) {
      ClientScreen.ModuleRow row = previous.remove(module);
      if (row == null) {
         return new ClientScreen.ModuleRow(module);
      }

      row.label = null;
      return row;
   }

   private boolean matches(Module module, String query) {
      return query.isEmpty() ? module.moduleCategory() == this.category : searchKey(module.getName()).contains(query);
   }

   private static String searchKey(String text) {
      StringBuilder key = new StringBuilder(text.length());
      int offset = 0;

      while (offset < text.length()) {
         int character = text.codePointAt(offset);
         if (!Character.isWhitespace(character) && !Character.isSpaceChar(character) && Character.getType(character) != 20) {
            key.appendCodePoint(character);
         }

         offset += Character.charCount(character);
      }

      return key.toString().toLowerCase(Locale.ROOT);
   }

   private void select(Module module) {
      if (this.selected != module) {
         this.selected = module;
         this.settingsTarget = this.settingsScroll = 0.0F;
         this.rowCache.clear();
         this.rowLayoutReady = false;
         this.selectedTitle = null;
         this.headerEnabled = module != null && module.isEnabled() ? 1.0F : 0.0F;
         this.bindingModule = false;
         this.bindingSetting = null;
         this.dragging = null;
         this.contentAt = System.nanoTime();
         this.contentAmount = animated() ? 0.0F : 1.0F;
         this.updateSelectedIndex();
      }

      if (this.selected != null) {
         this.selected.guiUpdate();
      }

      this.dirty = true;
   }

   private void openSettings(Module module) {
      this.closeOptions();
      this.select(module);
      this.setSettingsOpen(true);
      float selectedTop = this.selectedIndex * 37;
      float viewport = 333.0F;
      this.listTarget = clamp(this.listTarget, selectedTop - viewport + 37.0F, selectedTop);
      this.listTarget = clamp(this.listTarget, 0.0F, this.listMaximum());
   }

   private void closeSettings() {
      this.setSettingsOpen(false);
      this.bindingModule = false;
      this.bindingSetting = null;
      this.dragging = null;
      if (this.scrollDrag == 2) {
         this.scrollDrag = 0;
      }

      this.closeOptions();
   }

   private void setSettingsOpen(boolean open) {
      if (this.settingsOpen != open) {
         this.settingsOpen = open;
         this.drawerFrom = this.drawerAmount;
         this.drawerAt = System.nanoTime();
         if (!animated()) {
            this.drawerAmount = open ? 1.0F : 0.0F;
         }
      }
   }

   private float listRight() {
      return 752.0F - (752 - this.detailLeft) * this.drawerAmount;
   }

   private int gridTarget() {
      return !this.settingsOpen && Gui.centerColumns != null && Gui.centerColumns.isToggled() ? 1 : 0;
   }

   private float listWidth() {
      return this.listRight() - 142.0F - 28.0F;
   }

   private float columnWidth() {
      return (this.listWidth() - 8.0F) * 0.5F;
   }

   private float grid() {
      return Math.max(0.0F, this.gridAmount);
   }

   private float cardWidth() {
      return this.listWidth() + (this.columnWidth() - this.listWidth()) * this.grid();
   }

   private float cardX(int index) {
      return 154.0F + index % 2 * (this.columnWidth() + 8.0F) * this.grid();
   }

   private float cardY(int index) {
      return 99.0F + (index + (index / 2 - index) * this.grid()) * 37.0F - this.listScroll;
   }

   private float listContentHeight() {
      int count = this.modules.size();
      return (count + ((count + 1) / 2 - count) * this.grid()) * 37.0F;
   }

   private float rowTop(int index) {
      return (this.gridTarget() == 1 ? index / 2 : index) * 37;
   }

   private void updateVisibleModules() {
      int start = Math.max(0, (int)(this.listScroll / 37.0F));
      int end = start + 9 + 2;
      float grid = this.grid();
      this.firstModule = Math.min(this.modules.size(), grid >= 1.0F ? start * 2 : start);
      this.lastModule = Math.min(this.modules.size(), grid > 0.0F ? end * 2 : end);
   }

   private float rowLeft() {
      return this.detailLeft + 16;
   }

   private float rowWidth() {
      return 728 - this.detailLeft - 8;
   }

   private boolean overBack(int x, int y) {
      return inside(x, y, this.drawerBackX(), 72.0F, 24.0F, 24.0F);
   }

   private boolean overHeaderToggle(int x, int y) {
      return inside(x, y, 698.0F, 72.0F, 30.0F, 24.0F);
   }

   private boolean overBind(int x, int y) {
      return inside(x, y, this.bindX(), 72.0F, this.bindWidth(), 24.0F);
   }

   private boolean overListScrollbar(int x, int y) {
      return inside(x, y, this.listRight() - 16.0F, 99.0F, 12.0F, 334.0F);
   }

   private boolean overSettingsScrollbar(int x, int y) {
      return inside(x, y, 734.0F, 112.0F, 14.0F, this.settingsBottom() - 112);
   }

   private boolean modalOpen() {
      return this.editor != null || this.textEditor != null || this.colorEditing != null;
   }

   private int drawerBackX() {
      return this.detailLeft + 12;
   }

   private int sliderLeft() {
      return this.detailLeft + 26;
   }

   private int sliderWidth() {
      return 723 - this.sliderLeft();
   }

   private float strokeWidth() {
      return Math.max(0.65F, 1.0F / (this.scale * this.framebufferScale));
   }

   private void updateSelectedIndex() {
      this.selectedIndex = 0;

      for (int i = 0; i < this.modules.size(); i++) {
         if (this.modules.get(i).module == this.selected) {
            this.selectedIndex = i;
            return;
         }
      }
   }

   private static GroupSetting group(Setting setting) {
      if (setting instanceof SliderSetting s) {
         return s.groupSetting;
      } else if (setting instanceof ButtonSetting s) {
         return s.group;
      } else if (setting instanceof BlockListSetting s) {
         return s.group;
      } else if (setting instanceof TextSetting s) {
         return s.group;
      } else if (setting instanceof KeySetting s) {
         return s.group;
      } else if (setting instanceof ColorSetting s) {
         return s.groupSetting;
      } else if (setting instanceof StringListSetting s) {
         return s.group;
      } else {
         return setting instanceof PlayerListSetting s ? s.group : null;
      }
   }

   private void layout() {
      if (this.dirty && this.font != null && (this.settingsOpen || !(this.drawerAmount <= 0.0F))) {
         this.dirty = false;
         this.rows.clear();
         if (this.selected != null) {
            boolean immediate = !this.rowLayoutReady || !animated();

            for (Setting setting : this.selected.getSettings()) {
               GroupSetting parent = group(setting);
               boolean visible = setting.visible && (parent == null || !parent.visible || parent.isOpened() || !this.selected.getSettings().contains(parent));
               ClientScreen.Row row = this.rowCache.get(setting);
               if (visible || row != null) {
                  if (row == null) {
                     row = new ClientScreen.Row(setting);
                     this.rowCache.put(setting, row);
                  }

                  row.parent = parent;
                  row.wanted = visible;
                  row.name = setting.getName();
                  row.labelInset = parent == null ? 0.0F : 12.0F;
                  row.gap = setting instanceof GroupSetting && !this.rows.isEmpty() ? 8.0F : 0.0F;
                  String renderedValue = this.value(row);
                  row.controlWidth = setting instanceof ButtonSetting button && !button.isMethodButton
                     ? 30.0F
                     : (
                        setting instanceof ColorSetting
                           ? 104.0F
                           : (setting instanceof GroupSetting ? 16.0F : clamp(this.valueFont.getStringWidth(renderedValue) + 38, 78.0F, 152.0F))
                     );
                  row.controlX = 728.0F - row.controlWidth;
                  int available = (int)(row.controlX - this.detailLeft - 32.0F - row.labelInset);
                  if (setting instanceof SliderSetting slider && !slider.isString) {
                     available = (int)(
                        728 - this.detailLeft - 32 - row.labelInset - Math.max(45.0F, row.numberWidth + this.valueFont.getStringWidth(row.suffix))
                     );
                  }

                  if (setting instanceof DescriptionSetting) {
                     row.lines = this.wrap(row.name, 728 - this.detailLeft - 24, this.small);
                     row.fullHeight = row.lines.length * 13 + 12;
                     row.labelHeight = row.fullHeight;
                  } else {
                     String[] wrapped = this.wrap(row.name, Math.max(42, available), this.font);
                     row.labelLines = wrapped.length <= 2
                        ? wrapped
                        : new String[]{
                           wrapped[0], this.trim(String.join(" ", Arrays.copyOfRange(wrapped, 1, wrapped.length)), Math.max(42, available), this.font)
                        };
                     row.label = row.labelLines[0];
                     row.labelHeight = Math.max(30, row.labelLines.length * 13 + 10);
                     row.fullHeight = row.gap + row.labelHeight + (setting instanceof SliderSetting slider && !slider.isString ? 18 : 2);
                  }

                  row.targetHeight = visible ? row.fullHeight : 0.0F;
                  if (immediate) {
                     row.height = row.targetHeight;
                  }

                  this.rows.add(row);
               }
            }

            this.rowLayoutReady = true;
            this.positionRows();
         }
      }
   }

   private void positionRows() {
      float y = 0.0F;

      for (ClientScreen.Row row : this.rows) {
         row.y = y;
         y += row.height;
      }

      this.settingsTarget = clamp(this.settingsTarget, 0.0F, this.settingsMaximum());
      this.settingsScroll = clamp(this.settingsScroll, 0.0F, this.settingsMaximum());
   }

   private String[] wrap(String text, int width, RavenFontRenderer renderer) {
      List<String> lines = new ArrayList<>();

      for (String paragraph : text.split("\n", -1)) {
         StringBuilder line = new StringBuilder();

         for (String word : paragraph.split(" ")) {
            if (!line.isEmpty() && renderer.getStringWidth(line + " " + word) > width) {
               lines.add(line.toString());
               line.setLength(0);
            }

            int offset = 0;

            while (offset < word.length()) {
               int next = word.offsetByCodePoints(offset, 1);
               String glyph = word.substring(offset, next);
               if (!line.isEmpty() && renderer.getStringWidth(line + glyph) > width) {
                  lines.add(line.toString());
                  line.setLength(0);
               }

               if (offset == 0 && !line.isEmpty() && renderer.getStringWidth(line + " " + word) <= width) {
                  line.append(' ');
               }

               line.append(glyph);
               offset = next;
            }
         }

         lines.add(line.toString());
      }

      return lines.toArray(String[]::new);
   }

   @Override
   public void updateScreen() {
      this.syncLayout();
      this.maintainPointer();
      this.autosave();
      if (this.sliderEditor != null) {
         this.sliderEditor.tick();
      }

      if (this.dropdownActive) {
         this.dropdown.update();
      } else if (this.breezeActive) {
         this.breeze.update();
      } else {
         if (this.selected != null) {
            this.selected.guiUpdate();
         }

         if (this.search != null) {
            this.search.updateCursorCounter();
         }

         if (this.textEditor != null) {
            this.textEditor.updateCursorCounter();
         }

         if (this.hexInput != null) {
            this.hexInput.updateCursorCounter();
         }

         if (this.commandInput != null) {
            this.commandInput.updateCursorCounter();
         }
      }
   }

   private void autosave() {
      if (this.saveDueAt != 0L && System.nanoTime() >= this.saveDueAt && this.dragging == null && this.colorPart == 0 && this.scrollDrag == 0) {
         this.saveDueAt = 0L;
         saveProfile();
      }
   }

   private static void saveProfile() {
      if (Raven.profileManager != null && Raven.currentProfile != null) {
         Raven.profileManager.saveProfile(Raven.currentProfile);
      }
   }

   private void maintainPointer() {
      boolean active = this.windowActive();
      if (!active && this.focused) {
         this.releasePointer();
      }

      if (active && this.mc.currentScreen == this) {
         if (this.mc.inGameHasFocus) {
            this.mc.setIngameNotInFocus();
         }

         if (!this.focused || Mouse.isGrabbed()) {
            PlatformCursor.arrow();
            Keyboard.enableRepeatEvents(true);
         }
      }

      this.focused = active;
   }

   protected boolean windowActive() {
      return Display.isActive();
   }

   private void releasePointer() {
      this.releasePointer(false);
   }

   private void releasePointer(boolean preserveSearch) {
      if (this.dropdownActive) {
         if (preserveSearch) {
            this.dropdown.pausePointer();
         } else {
            this.dropdown.releasePointer();
         }
      }

      if (this.breezeActive) {
         this.breeze.releasePointer();
      }

      this.dragging = null;
      this.bindingModule = false;
      this.bindingSetting = null;
      this.scrollDrag = 0;
      this.colorPart = 0;
      this.closeOptions();
      if (this.editor != null) {
         this.editor.mouseReleased((int)(this.lastMouseX / this.editorScale), (int)(this.lastMouseY / this.editorScale), 0);
      }
   }

   private void syncLayout() {
      if (this.dropdown != null
         && (Gui.usesDropdown() != this.dropdownActive || this.breeze != null && !this.dropdownActive && Gui.usesBreeze() != this.breezeActive)) {
         this.initGui();
      }
   }

   private static boolean animated() {
      return Gui.animations == null || Gui.animations.isToggled();
   }

   private static float move(float from, float to, float weight) {
      return Math.abs(from - to) < 0.002F ? to : from + (to - from) * weight;
   }

   private static int categoryTop(int index) {
      return 72 + index * 29 + (index >= keystrokesmod.module.Module.category.client.ordinal() ? 8 : 0);
   }

   private void animate(long now, int mouseX, int mouseY) {
      float seconds = this.lastFrame == 0L ? 0.016666668F : clamp((float)(now - this.lastFrame) / 1.0E9F, 0.0F, 0.1F);
      this.lastFrame = now;
      boolean animate = animated();
      float weight = animate ? 1.0F - (float)Math.exp(-seconds * 24.0F) : 1.0F;
      if (!animate) {
         this.openAmount = this.closing ? 0.0F : 1.0F;
      } else if (this.closing) {
         this.openAmount = this.closeFrom * (1.0F - UiMotion.smoothstep((float)(now - this.closingAt) / 1.95E8F));
      } else {
         this.openAmount = UiMotion.ease((float)(now - this.openedAt) / 2.4E8F);
      }

      this.positionWindow();
      int mx = this.ux(mouseX);
      int my = this.uy(mouseY);
      this.animateOptions(now, animate);
      this.contentAmount = animate ? UiMotion.ease((float)(now - this.contentAt - 28000000L) / 1.7E8F) : 1.0F;
      float drawerTarget = this.settingsOpen ? 1.0F : 0.0F;
      if (this.drawerAmount != drawerTarget) {
         float progress = animate ? UiMotion.ease((float)(now - this.drawerAt) / 1.9E8F) : 1.0F;
         this.drawerAmount = progress >= 1.0F ? drawerTarget : this.drawerFrom + (drawerTarget - this.drawerFrom) * progress;
      }

      float gridTarget = this.gridTarget();
      this.gridAmount = !(this.gridAmount < 0.0F) && animate ? move(this.gridAmount, gridTarget, weight) : gridTarget;
      this.listTarget = clamp(this.listTarget, 0.0F, this.listMaximum());
      this.listScroll = clamp(move(this.listScroll, this.listTarget, weight), 0.0F, this.listMaximum());
      this.settingsScroll = move(this.settingsScroll, this.settingsTarget, weight);
      this.categoryY = move(this.categoryY, categoryTop(this.category.ordinal()), weight);
      this.headerEnabled = move(this.headerEnabled, this.selected != null && this.selected.isEnabled() ? 1.0F : 0.0F, weight);
      this.headerToggleHover = move(this.headerToggleHover, this.settingsOpen && this.overHeaderToggle(mx, my) ? 1.0F : 0.0F, weight);
      this.backHover = move(this.backHover, this.settingsOpen && this.overBack(mx, my) ? 1.0F : 0.0F, weight);
      this.bindHover = move(this.bindHover, this.settingsOpen && this.overBind(mx, my) ? 1.0F : 0.0F, weight);
      this.listScrollbarHover = move(this.listScrollbarHover, this.scrollDrag != 1 && !this.overListScrollbar(mx, my) ? 0.0F : 1.0F, weight);
      this.settingsScrollbarHover = move(this.settingsScrollbarHover, this.scrollDrag != 2 && !this.overSettingsScrollbar(mx, my) ? 0.0F : 1.0F, weight);
      this.searchFocus = move(this.searchFocus, this.search.isFocused() ? 1.0F : 0.0F, weight);
      this.closeHover = move(this.closeHover, inside(mx, my, 714.0F, 14.0F, 28.0F, 30.0F) ? 1.0F : 0.0F, weight);
      this.themeHover = move(this.themeHover, !inside(mx, my, 682.0F, 14.0F, 28.0F, 30.0F) && this.options != Gui.theme ? 0.0F : 1.0F, weight);
      boolean pointer = this.options == null && !this.modalOpen() && !this.unloadConfirmation && this.sliderEditor == null;
      this.unloadHover = move(this.unloadHover, pointer && inside(mx, my, 14.0F, categoryTop(CATEGORIES.length), 118.0F, 25.0F) ? 1.0F : 0.0F, weight);

      for (int i = 0; i < CATEGORIES.length; i++) {
         this.categoryHover[i] = move(this.categoryHover[i], pointer && inside(mx, my, 14.0F, categoryTop(i), 118.0F, 25.0F) ? 1.0F : 0.0F, weight);
      }

      this.updateVisibleModules();
      float right = this.listRight();
      float cardWidth = this.cardWidth();
      boolean listHover = pointer && inside(mx, my, 149.0F, 99.0F, right - 142.0F - 15.0F, 334.0F);

      for (int i = this.firstModule; i < this.lastModule; i++) {
         ClientScreen.ModuleRow row = this.modules.get(i);
         row.hover = move(row.hover, listHover && inside(mx, my, this.cardX(i), this.cardY(i), cardWidth, 34.0F) ? 1.0F : 0.0F, weight);
         row.enabled = move(row.enabled, row.module.isEnabled() ? 1.0F : 0.0F, weight);
         row.pressed = animate && row.pressedAt != 0L ? 1.0F - UiMotion.ease((float)(now - row.pressedAt) / 1.75E8F) : 0.0F;
      }

      for (ClientScreen.Row row : this.rows) {
         row.height = move(row.height, row.targetHeight, weight);
         if (row.setting instanceof GroupSetting group) {
            row.disclosure = move(row.disclosure, group.isOpened() ? 1.0F : 0.0F, weight);
         }
      }

      this.positionRows();
      this.firstRow = 0;

      while (this.firstRow < this.rows.size() && this.rows.get(this.firstRow).y + this.rows.get(this.firstRow).height <= this.settingsScroll) {
         this.firstRow++;
      }

      this.lastRow = this.firstRow;
      int bottom = this.settingsBottom();
      boolean settingsHover = pointer
         && this.settingsOpen
         && this.drawerAmount == 1.0F
         && inside(mx, my, this.detailLeft + 8, 112.0F, 756 - this.detailLeft - 16, bottom - 112);

      while (this.drawerAmount > 0.0F && this.lastRow < this.rows.size() && 112.0F + this.rows.get(this.lastRow).y - this.settingsScroll < bottom) {
         ClientScreen.Row row = this.rows.get(this.lastRow++);
         float y = 112.0F + row.y - this.settingsScroll + row.gap;
         row.hover = move(row.hover, settingsHover && inside(mx, my, this.rowLeft(), y, this.rowWidth(), row.height - row.gap) ? 1.0F : 0.0F, weight);
         if (row.setting instanceof ButtonSetting button) {
            row.enabled = move(row.enabled, button.isToggled() ? 1.0F : 0.0F, weight);
         }
      }

      boolean previousConsole = this.consoleOpacity > 0.01F;
      this.consoleOpacity = CommandLine.animate.isToggled()
         ? move(this.consoleOpacity, this.consoleEnabled() ? 1.0F : 0.0F, weight)
         : (this.consoleEnabled() ? 1.0F : 0.0F);
      if (previousConsole != this.consoleOpacity > 0.01F) {
         this.dirty = true;
      }
   }

   private int ux(int x) {
      return (int)((x - this.left) / this.scale);
   }

   private int uy(int y) {
      return (int)((y - this.top) / this.scale);
   }

   private static float clamp(float value, float min, float max) {
      return Math.max(min, Math.min(max, value));
   }

   private static boolean inside(float x, float y, float left, float top, float width, float height) {
      return x >= left && y >= top && x < left + width && y < top + height;
   }

   private int paint(int color) {
      return this.paint(color, 1.0F);
   }

   private int paint(int color, float opacity) {
      return Math.max(4, Math.round((color >>> 24) * this.openAmount * opacity)) << 24 | color & 16777215;
   }

   private static int alpha(int color, int opacity) {
      return opacity << 24 | color & 16777215;
   }

   private void updatePalette() {
      Theme theme = Theme.selected();
      this.palette = theme.palette();
      this.accent = theme.firstColor();
      this.accentEnd = theme.secondColor();
      this.flowingAccent = animated() && this.accent != this.accentEnd;
      this.accentPhase = (float)(this.lastFrame % 5600000000L * 1.121997376282069E-9);
      this.muted = this.palette.muted;
      this.panelColor = GuiBatch.mix(this.palette.panel, this.palette.raised, 0.17F);
      this.navigationColor = GuiBatch.mix(this.palette.background, this.palette.panel, 0.55F);
      this.settingsColor = GuiBatch.mix(this.palette.panel, this.palette.raised, 0.32F);
      this.cardColor = GuiBatch.mix(this.panelColor, this.palette.raised, 0.45F);
      this.edgeColor = GuiBatch.mix(this.palette.background, this.palette.border, 0.42F);
      this.disabledColor = Gui.disabledColor.getRGB() == 9542051 ? GuiBatch.mix(this.muted, this.palette.text, 0.42F) : Gui.disabledColor.getColor();
      this.effects = Gui.effects.isToggled();
   }

   private int accentAt(float x, float y, float position) {
      if (!this.flowingAccent) {
         return GuiBatch.mix(this.accent, this.accentEnd, position);
      }

      float phase = this.accentPhase - position * 1.25F - y * 0.0025F;
      return GuiBatch.mix(this.accent, this.accentEnd, 0.5F + 0.5F * MathHelper.sin(phase));
   }

   private void selectionMarker(float x, float y, float height) {
      this.shapes.box(x, y, 2.0F, height, 1.0F, this.accentAt(x, y + height * 0.5F, 0.35F));
   }

   private void beginText() {
      if (this.font instanceof AtlasText body
         && this.small instanceof AtlasText caption
         && this.title instanceof AtlasText heading
         && this.moduleFont instanceof AtlasText names
         && this.valueFont instanceof AtlasText values
         && body.sharesAtlas(caption)
         && body.sharesAtlas(heading)
         && body.sharesAtlas(names)
         && body.sharesAtlas(values)
         && body.beginBatch()) {
         this.textBatch = body;
      }
   }

   private void endText() {
      if (this.textBatch != null) {
         this.textBatch.endBatch();
         this.textBatch = null;
      }
   }

   private void text(RavenFontRenderer renderer, String value, float x, float y, int color) {
      if (this.textBatch != null) {
         ((AtlasText)renderer).drawBatched(value, x, y, color);
      } else {
         renderer.drawString(value, x, y, color);
      }
   }

   private void centered(RavenFontRenderer renderer, String value, float x, float y, float height, int color) {
      this.text(renderer, value, x, y + (height - renderer.getFontHeight()) * 0.5F, color);
   }

   @Override
   public void drawScreen(int mouseX, int mouseY, float partial) {
      this.syncLayout();
      this.maintainPointer();
      if (this.sliderEditor != null) {
         this.sliderEditor.beginFrame();
      }

      if (this.dropdownActive) {
         activeScale = this.dropdown.resize(this.mc, this.width, this.height);
         long now = System.nanoTime();
         if (this.closing && this.dropdown.closed(now - this.closingAt)) {
            this.mc.displayGuiScreen(null);
         } else {
            GlStateManager.disableDepth();
            GlStateManager.disableLighting();
            GlStateManager.alphaFunc(516, 0.001F);

            try {
               boolean blocked = this.unloadConfirmation || this.sliderEditor != null;
               this.dropdown
                  .draw(
                     this.mc,
                     this.width,
                     this.height,
                     blocked ? -1000 : mouseX,
                     blocked ? -1000 : mouseY,
                     now,
                     this.openedAt,
                     this.closing ? this.closingAt : 0L
                  );
               this.drawBuildLabel(this.closing ? 1.0F - (float)(now - this.closingAt) / 1.95E8F : (float)(now - this.openedAt) / 2.4E8F);
               if (this.unloadConfirmation) {
                  this.drawUnloadOverlay(mouseX, mouseY);
               }

               this.drawSliderValueEditor();
            } finally {
               GL11.glDisable(3089);
               GlStateManager.alphaFunc(516, 0.1F);
            }
         }
      } else if (this.breezeActive) {
         long now = System.nanoTime();
         if (this.closing && this.breeze.closed(now - this.closingAt)) {
            this.mc.displayGuiScreen(null);
         } else {
            try {
               boolean blocked = this.unloadConfirmation || this.sliderEditor != null;
               this.breeze
                  .draw(
                     this.mc,
                     this.width,
                     this.height,
                     blocked ? -1000 : mouseX,
                     blocked ? -1000 : mouseY,
                     now,
                     this.openedAt,
                     this.closing ? this.closingAt : 0L
                  );
               this.drawBuildLabel(this.closing ? 1.0F - (float)(now - this.closingAt) / 1.95E8F : (float)(now - this.openedAt) / 2.4E8F);
               if (this.unloadConfirmation) {
                  this.drawUnloadOverlay(mouseX, mouseY);
               }

               this.drawSliderValueEditor();
            } finally {
               GL11.glDisable(3089);
               GlStateManager.alphaFunc(516, 0.1F);
            }
         }
      } else {
         this.fonts();
         this.layout();
         this.lastMouseX = mouseX;
         this.lastMouseY = mouseY;
         this.animate(System.nanoTime(), mouseX, mouseY);
         if (this.closing && this.openAmount <= 0.001F) {
            this.mc.displayGuiScreen(null);
         } else {
            int mx = this.ux(mouseX);
            int my = this.uy(mouseY);
            this.updatePalette();
            this.tooltipCandidate = null;
            if (!Mouse.isButtonDown(0)) {
               this.dragging = null;
               this.scrollDrag = 0;
               this.colorPart = 0;
            }

            if (this.dragging != null) {
               this.drag(mx);
            }

            if (this.colorPart != 0) {
               this.dragPicker(mx, my);
            }

            if (this.scrollDrag != 0) {
               this.dragScrollbar(my);
            }

            GlStateManager.disableDepth();
            GlStateManager.disableLighting();
            GlStateManager.alphaFunc(516, 0.001F);
            this.shapes.opacity(this.openAmount);
            if (Gui.darkBackground.isToggled()) {
               this.shapes.begin();
               this.shapes.vertical(0.0F, 0.0F, this.width, this.height, alpha(this.palette.panel, 114), alpha(this.palette.background, 160));
               this.shapes.end();
            }

            GlStateManager.pushMatrix();
            GlStateManager.translate(this.left, this.top, 0.0F);
            GlStateManager.scale(this.scale, this.scale, 1.0F);

            try {
               this.shapes
                  .pixelGrid(
                     this.openAmount != 1.0F || this.drawerAmount != 0.0F && this.drawerAmount != 1.0F ? 0.0F : this.scale * this.framebufferScale,
                     this.left * this.framebufferScale,
                     this.top * this.framebufferScale
                  );
               this.drawChrome(mx, my);
               this.drawModules();
               if (this.drawerAmount > 0.0F && this.selected != null) {
                  this.drawDrawer();
               }

               if (this.consoleOpacity > 0.01F) {
                  this.drawConsole();
               }

               if (this.optionView != null && this.optionAmount > 0.0F) {
                  this.drawOptions(mx, my);
               }

               if (this.modalOpen()) {
                  this.modal();
               }

               if (this.bindingModule || this.bindingSetting != null) {
                  this.tooltipCandidate = "Esc to unbind, click to cancel";
               }

               if (!this.modalOpen() && this.optionView == null && !this.unloadConfirmation && this.sliderEditor == null) {
                  this.drawTooltip(mx, my);
               }
            } finally {
               this.endText();
               GL11.glDisable(3089);
               GlStateManager.popMatrix();
               GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
               GlStateManager.alphaFunc(516, 0.1F);
               this.shapes.pixelGrid(0.0F, 0.0F, 0.0F);
            }

            this.drawBuildLabel(this.openAmount);
            if (this.editor != null) {
               this.drawEditor(mouseX, mouseY);
            }

            if (this.unloadConfirmation) {
               this.drawUnloadOverlay(mouseX, mouseY);
            }

            this.drawSliderValueEditor();
         }
      }
   }

   private void drawBuildLabel(float amount) {
      int alpha = Math.round(clamp(amount, 0.0F, 1.0F) * 150.0F);
      if (alpha >= 8) {
         String label = "261231-6";
         GL11.glDisable(3089);
         GlStateManager.enableBlend();
         this.mc
            .fontRendererObj
            .drawStringWithShadow(
               label,
               this.width - this.mc.fontRendererObj.getStringWidth(label) - 4,
               this.height - this.mc.fontRendererObj.FONT_HEIGHT - 3,
               alpha << 24 | 11842740
            );
         GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      }
   }

   private void drawChrome(int mx, int my) {
      this.shapes.begin();
      if (this.effects) {
         this.shapes.shadow(0.0F, 4.0F, 756.0F, 452.0F, 12.0F, 11.0F, 1744830464);
         this.shapes.shadow(0.0F, 2.0F, 756.0F, 452.0F, 12.0F, 4.0F, 1979711488);
      }

      this.shapes.frame(0.0F, 0.0F, 756.0F, 452.0F, 12.0F, this.strokeWidth(), this.edgeColor, this.palette.background);
      this.shapes.box(12.0F, 60.0F, 122.0F, 380.0F, 9.0F, this.navigationColor);
      this.shapes.box(148.0F, 60.0F, this.listRight() - 142.0F - 12.0F, 380.0F, 9.0F, this.panelColor);
      this.shapes
         .solid(24.0F, categoryTop(keystrokesmod.module.Module.category.client.ordinal()) - 5, 94.0F, this.strokeWidth(), alpha(this.palette.border, 96));
      int searchAccent = this.accentAt(462.0F, 29.0F, 0.5F);
      int searchFill = GuiBatch.mix(this.navigationColor, this.cardColor, this.searchFocus * 0.45F);
      this.shapes
         .frame(462.0F, 14.0F, 210.0F, 30.0F, 7.0F, this.strokeWidth(), GuiBatch.mix(this.edgeColor, searchAccent, this.searchFocus * 0.36F), searchFill);
      this.shapes.icon(11, 472.0F, 22.5F, 13.0F, GuiBatch.mix(this.muted, searchAccent, this.searchFocus * 0.7F));
      if (this.lastSearch.isEmpty()) {
         this.shapes.box(633.0F, 21.0F, 31.0F, 16.0F, 4.0F, GuiBatch.mix(searchFill, this.palette.border, 0.18F));
      } else {
         float clearHover = inside(mx, my, 645.0F, 14.0F, 26.0F, 30.0F) ? 1.0F : 0.0F;
         this.shapes.box(647.0F, 18.0F, 21.0F, 22.0F, 5.0F, GuiBatch.mix(searchFill, this.palette.raised, clearHover));
         this.shapes.icon(12, 653.0F, 23.0F, 11.0F, this.muted);
      }

      this.shapes.box(682.0F, 14.0F, 28.0F, 30.0F, 7.0F, GuiBatch.mix(this.navigationColor, this.cardColor, this.themeHover));
      this.shapes.icon(19, 689.0F, 22.0F, 14.0F, GuiBatch.mix(this.muted, searchAccent, this.themeHover));
      this.shapes.box(714.0F, 14.0F, 28.0F, 30.0F, 7.0F, GuiBatch.mix(this.navigationColor, -11128521, this.closeHover));
      this.shapes.icon(12, 722.0F, 23.0F, 12.0F, GuiBatch.mix(this.muted, this.palette.text, this.closeHover));

      for (int i = 0; i < CATEGORIES.length; i++) {
         if (this.categoryHover[i] > 0.01F) {
            this.shapes.box(18.0F, categoryTop(i), 108.0F, 25.0F, 7.0F, GuiBatch.mix(this.navigationColor, this.palette.raised, this.categoryHover[i] * 0.7F));
         }
      }

      if (!this.searching) {
         this.shapes
            .gradientBox(
               18.0F,
               this.categoryY,
               108.0F,
               25.0F,
               7.0F,
               GuiBatch.mix(this.cardColor, this.accentAt(18.0F, this.categoryY, 0.0F), 0.17F),
               GuiBatch.mix(this.cardColor, this.accentAt(76.0F, this.categoryY, 0.5F), 0.08F),
               this.cardColor
            );
         this.selectionMarker(22.0F, this.categoryY + 6.0F, 13.0F);
      }

      for (int i = 0; i < CATEGORIES.length; i++) {
         boolean active = this.category == CATEGORIES[i] && !this.searching;
         float size = CATEGORY_ICON_SIZE[i];
         this.shapes
            .categoryIcon(
               CATEGORIES[i],
               31.0F + (14.0F - size) * 0.5F,
               categoryTop(i) + (25.0F - size) * 0.5F,
               size,
               active ? this.accentAt(31.0F, categoryTop(i), 0.35F) : GuiBatch.mix(this.muted, this.palette.text, this.categoryHover[i])
            );
      }

      int unloadY = categoryTop(CATEGORIES.length);
      if (this.unloadHover > 0.01F) {
         this.shapes.box(18.0F, unloadY, 108.0F, 25.0F, 7.0F, GuiBatch.mix(this.navigationColor, -10212300, this.unloadHover * 0.65F));
      }

      this.shapes.icon(12, 32.0F, unloadY + 6, 13.0F, -43691);
      this.shapes.end();
      this.drawBrandTitle();
      this.beginText();
      if (this.lastSearch.isEmpty()) {
         this.centered(this.small, "Ctrl+F", 637.0F, 21.0F, 16.0F, this.paint(GuiBatch.mix(this.muted, searchFill, 0.2F)));
         this.text(this.font, "Search modules", 491.0F, this.search.yPosition, this.paint(this.muted));
      }

      for (int i = 0; i < CATEGORIES.length; i++) {
         boolean active = this.category == CATEGORIES[i] && !this.searching;
         this.centered(this.font, CATEGORY_LABELS[i], 51.0F, categoryTop(i), 25.0F, this.paint(active ? this.palette.text : this.disabledColor));
      }

      this.centered(this.font, "Unload", 51.0F, unloadY, 25.0F, this.paint(-43691));
      this.centered(
         this.font, this.searching ? "Search results" : CATEGORY_LABELS[this.category.ordinal()], 166.0F, 72.0F, 24.0F, this.paint(this.palette.text)
      );
      if (this.searching) {
         this.centered(
            this.small, this.moduleCount, this.listRight() - 24.0F - this.small.getStringWidth(this.moduleCount), 72.0F, 24.0F, this.paint(this.muted)
         );
      }

      this.endText();
      if (!this.lastSearch.isEmpty()) {
         this.search.setTextColor(this.paint(this.palette.text));
         this.search.drawTextBox();
      }
   }

   private int titlePixelScale() {
      int step = this.mc.fontRendererObj.getUnicodeFlag() ? 2 : 1;
      return step * Math.max(1, Math.round(this.baseScale * this.framebufferScale * 2.25F / step));
   }

   private void drawBrandTitle() {
      int pixels = this.titlePixelScale();
      float x = (float)Math.round((this.left + 19.0F * this.scale) * this.framebufferScale) / this.framebufferScale;
      float y = (float)Math.round((this.top + 29.5F * this.scale) * this.framebufferScale - this.mc.fontRendererObj.FONT_HEIGHT * pixels * 0.5F)
         / this.framebufferScale;
      float fontScale = pixels / (this.scale * this.framebufferScale);
      if (this.effects) {
         this.shapes.begin();
         int advance = 0;
         int width = Math.max(1, this.mc.fontRendererObj.getStringWidth("RavenInjection"));
         float centerY = (y - this.top) / this.scale + this.mc.fontRendererObj.FONT_HEIGHT * fontScale * 0.45F;

         for (String glyph : BRAND_GLYPHS) {
            int glyphWidth = this.mc.fontRendererObj.getCharWidth(glyph.charAt(0));
            float center = advance + glyphWidth * 0.5F;
            if (!glyph.equals(" ")) {
               this.shapes.radialGlow((x - this.left) / this.scale + center * fontScale, centerY, 9.0F, alpha(this.accentAt(0.0F, 29.5F, center / width), 20));
            }

            advance += glyphWidth;
         }

         this.shapes.end();
      }

      GlStateManager.pushMatrix();

      try {
         GlStateManager.translate((x - this.left) / this.scale, (y - this.top) / this.scale, 0.0F);
         GlStateManager.scale(fontScale, fontScale, 1.0F);
         int width = Math.max(1, this.mc.fontRendererObj.getStringWidth("RavenInjection"));
         float start = (x - this.left) / this.scale;
         int advance = 0;

         for (String glyph : BRAND_GLYPHS) {
            int glyphWidth = this.mc.fontRendererObj.getCharWidth(glyph.charAt(0));
            float sample = advance + glyphWidth * 0.5F;
            if (!glyph.equals(" ")) {
               int color = this.accentAt(start + sample * fontScale, 29.5F, sample / width);
               this.mc.fontRendererObj.drawString(glyph, advance, 0.0F, this.paint(color), false);
            }

            advance += glyphWidth;
         }
      } finally {
         GlStateManager.popMatrix();
      }
   }

   private void clip(float x, float y, float w, float h) {
      float px = (float)this.mc.displayWidth / this.width;
      float py = (float)this.mc.displayHeight / this.height;
      GL11.glEnable(3089);
      GL11.glScissor(
         Math.round((this.left + x * this.scale) * px),
         Math.round(this.mc.displayHeight - (this.top + (y + h) * this.scale) * py),
         Math.max(0, Math.round(w * this.scale * px)),
         Math.max(0, Math.round(h * this.scale * py))
      );
   }

   private void toggle(float x, float y, float value, float hover) {
      int track = GuiBatch.mix(this.palette.border, this.palette.text, 0.06F);
      int edge = GuiBatch.mix(track, this.palette.text, hover * 0.18F);
      this.shapes.frame(x, y, 30.0F, 15.0F, 7.5F, this.strokeWidth(), edge, track);
      if (value > 0.002F) {
         float opacity = this.shapes.opacity();
         this.shapes.opacity(opacity * value);
         this.shapes.gradientBox(x, y, 30.0F, 15.0F, 7.5F, this.accentAt(x, y, 0.0F), this.accentAt(x + 15.0F, y, 0.5F), this.accentAt(x + 30.0F, y, 1.0F));
         this.shapes.opacity(opacity);
      }

      float thumb = x + 3.0F + 15.0F * value;
      if (hover > 0.01F) {
         this.shapes.box(thumb - 1.0F, y + 2.0F, 11.0F, 11.0F, 5.5F, alpha(this.palette.text, Math.round(24.0F * hover)));
      }

      this.shapes
         .box(thumb, y + 3.0F, 9.0F, 9.0F, 4.5F, GuiBatch.mix(GuiBatch.mix(this.muted, this.palette.text, 0.45F), this.palette.background | 0xFF000000, value));
   }

   private void drawModules() {
      float right = this.listRight();
      this.clip(149.0F, 99.0F, right - 142.0F - 15.0F, 334.0F);

      try {
         this.shapes.begin();
         float width = this.cardWidth();

         for (int i = this.firstModule; i < this.lastModule; i++) {
            ClientScreen.ModuleRow row = this.modules.get(i);
            float x = this.cardX(i);
            float y = this.cardY(i);
            boolean detail = this.settingsOpen && row.module == this.selected;
            int base = GuiBatch.mix(this.cardColor, this.palette.raised, row.hover * 0.52F);
            base = GuiBatch.mix(base, this.palette.background, row.pressed * 0.25F);
            float tint = 0.06F * row.enabled + (detail ? 0.1F : 0.0F);
            this.shapes
               .gradientBox(
                  x,
                  y,
                  width,
                  34.0F,
                  8.0F,
                  GuiBatch.mix(base, this.accentAt(x, y, 0.0F), tint),
                  GuiBatch.mix(base, this.accentAt(x + width * 0.5F, y, 0.5F), tint * 0.45F),
                  base
               );
            if (row.hover > 0.03F) {
               this.shapes.frame(x, y, width, 34.0F, 8.0F, this.strokeWidth(), alpha(this.palette.text, Math.round(18.0F * row.hover)), 0);
            }

            if (detail) {
               this.selectionMarker(x + 5.0F, y + 10.0F, 14.0F);
            }

            if (this.keyboardSelection && row.module == this.selected) {
               this.shapes.frame(x, y, width, 34.0F, 8.0F, this.strokeWidth(), alpha(this.palette.text, 96), 0);
            }

            float controlY = y + 9.5F + row.pressed * 0.6F;
            if (row.module.canBeEnabled()) {
               this.toggle(x + width - 36.0F, controlY, row.enabled, row.hover);
            } else {
               this.shapes.icon(15, x + width - 20.0F, y + 11.0F, 12.0F, this.muted);
            }
         }

         this.shapes.end();
         this.beginText();
         int labelWidth = Math.max(40, (int)(width - 66.0F) / 8 * 8);
         int nameHeight = this.moduleFont.getFontHeight();
         float nameOffset = (34 - nameHeight) * 0.5F;
         if (this.searching) {
            nameOffset -= (this.small.getFontHeight() + 2) * 0.5F;
         }

         for (int i = this.firstModule; i < this.lastModule; i++) {
            ClientScreen.ModuleRow row = this.modules.get(i);
            float y = this.cardY(i);
            if (row.label == null || row.labelWidth != labelWidth) {
               this.updateModuleLabel(row, labelWidth);
            }

            int color = GuiBatch.mix(this.disabledColor, this.palette.text, Math.max(row.hover, row.enabled));
            if (this.settingsOpen && row.module == this.selected || this.keyboardSelection && row.module == this.selected) {
               color = this.palette.text;
            }

            if (row.module instanceof Detach) {
               color = -43691;
            }

            float nameY = y + nameOffset + row.pressed * 0.6F;
            float nameX = this.cardX(i) + 16.0F;
            if (this.searching && row.match != null) {
               this.text(this.moduleFont, row.beforeMatch, nameX, nameY, this.paint(color));
               this.text(
                  this.moduleFont,
                  row.match,
                  nameX + row.beforeWidth,
                  nameY,
                  this.paint(row.module instanceof Detach ? -43691 : this.accentAt(nameX, nameY, 0.4F))
               );
               this.text(this.moduleFont, row.afterMatch, nameX + row.beforeWidth + row.matchWidth, nameY, this.paint(color));
            } else {
               this.text(this.moduleFont, row.label, nameX, nameY, this.paint(color));
            }

            if (this.searching) {
               this.text(this.small, CATEGORY_LABELS[row.module.moduleCategory().ordinal()], nameX, nameY + nameHeight + 2.0F, this.paint(this.muted));
            }

            if (row.hover > 0.6F && row.tooltip != null) {
               this.tooltipCandidate = row.tooltip;
            }
         }

         if (this.modules.isEmpty()) {
            this.centered(this.font, "No modules found", 166.0F, 107.0F, 28.0F, this.paint(this.muted));
         }
      } finally {
         this.endText();
         GL11.glDisable(3089);
      }

      this.drawScrollEdge(
         right - 11.0F, 99.0F, 334.0F, this.listContentHeight(), this.listScroll, 150.0F, right - 142.0F - 20.0F, this.panelColor, this.listScrollbarHover
      );
   }

   private void updateModuleLabel(ClientScreen.ModuleRow row, int width) {
      String name = row.module.getDisplayName();
      row.label = this.trim(name, width, this.moduleFont);
      row.labelWidth = width;
      String description = BreezeDescriptions.describe(row.module);
      boolean cut = !row.label.equals(name);
      row.tooltip = cut ? (description == null ? name : name + "\n" + description) : description;
      row.match = null;
      if (this.searching) {
         String normalized = searchKey(row.label);
         int matchStart = normalized.indexOf(this.queryKey);
         if (matchStart >= 0) {
            int start = -1;
            int end = 0;
            int normalizedOffset = 0;
            int offset = 0;

            while (offset < row.label.length()) {
               int character = row.label.codePointAt(offset);
               int next = offset + Character.charCount(character);
               if (!Character.isWhitespace(character) && !Character.isSpaceChar(character) && Character.getType(character) != 20) {
                  if (normalizedOffset == matchStart) {
                     start = offset;
                  }

                  if (++normalizedOffset == matchStart + this.queryKey.length()) {
                     end = next;
                     break;
                  }
               }

               offset = next;
            }

            if (start >= 0 && end > start) {
               row.beforeMatch = row.label.substring(0, start);
               row.match = row.label.substring(start, end);
               row.afterMatch = row.label.substring(end);
               row.beforeWidth = this.moduleFont.getStringWidth(row.beforeMatch);
               row.matchWidth = this.moduleFont.getStringWidth(row.match);
            }
         }
      }
   }

   private String value(ClientScreen.Row row) {
      if (row.setting instanceof DescriptionSetting) {
         return "";
      }

      if (row.setting instanceof SliderSetting slider) {
         if (row.value == null || row.lastValue != slider.getInput()) {
            row.lastValue = slider.getInput();
            row.number = slider.canBeDisabled && slider.getInput() == -1.0
               ? "Off"
               : (slider.isString ? slider.getSelectedOption() : Utils.asWholeNum(slider.getInput()));
            row.suffix = !slider.isString && (!slider.canBeDisabled || slider.getInput() != -1.0) ? slider.getSuffix() : "";
            row.value = row.number + row.suffix;
            row.numberWidth = 0.0F;
            row.numberGlyphs = new String[row.number.length()];

            for (int i = 0; i < row.number.length(); i++) {
               char character = row.number.charAt(i);
               row.numberGlyphs[i] = character >= '0' && character <= '9' ? DIGITS[character - '0'] : String.valueOf(character);
               row.numberWidth = row.numberWidth
                  + (character >= '0' && character <= '9' ? this.digitWidth : this.valueFont.getStringWidth(row.numberGlyphs[i]));
            }
         }

         return row.value;
      } else if (row.setting instanceof ButtonSetting button) {
         return button.isMethodButton ? "Run" : "";
      } else if (row.setting instanceof KeySetting key) {
         if (this.bindingSetting == key) {
            return "Press a key";
         }

         int code = key.getKey();
         if (row.value == null || row.lastValue != code) {
            row.lastValue = code;
            row.value = keyName(code);
         }

         return row.value;
      } else {
         if (row.setting instanceof GroupSetting) {
            return "";
         }

         if (!(row.setting instanceof ColorSetting color)) {
            if (row.setting instanceof TextSetting text) {
               String input = text.getText();
               if (!Objects.equals(row.textInput, input)) {
                  row.textInput = input;
                  row.value = input.isEmpty() ? "Edit" : input;
               }

               return row.value;
            } else {
               return "Edit";
            }
         } else {
            if (row.value == null || row.lastValue != color.getColor()) {
               row.lastValue = color.getColor();
               row.value = String.format(Locale.ROOT, "#%06X", color.getRGB());
            }

            return row.value;
         }
      }
   }

   private String trim(String text, int max) {
      return this.trim(text, max, this.small);
   }

   private String trim(String text, int max, RavenFontRenderer renderer) {
      if (renderer.getStringWidth(text) <= max) {
         return text;
      }

      int end = text.length();
      int width = Math.max(0, max - renderer.getStringWidth("…"));

      while (end > 0 && renderer.getStringWidth(text.substring(0, end).stripTrailing()) > width) {
         end = text.offsetByCodePoints(end, -1);
      }

      return text.substring(0, end).stripTrailing() + "…";
   }

   private void clipDrawer(float x, float y, float w, float h, float shift) {
      this.clip(x + shift, y, Math.max(0.0F, Math.min(w, 746.0F - x - shift)), h);
   }

   private float bindWidth() {
      return this.selected != null && this.selected.canBeEnabled()
         ? clamp(this.small.getStringWidth(this.bindingModule ? "Press key" : keyName(this.selected.getKeycode())) + 25, 46.0F, 100.0F)
         : 0.0F;
   }

   private float bindX() {
      return 688.0F - this.bindWidth();
   }

   private void drawDrawer() {
      float shift = this.listRight() - this.detailLeft;
      this.clipDrawer(this.detailLeft + 6, 60.0F, 756 - this.detailLeft - 18, 380.0F, shift);
      GlStateManager.pushMatrix();

      try {
         GlStateManager.translate(shift, 0.0F, 0.0F);
         this.drawSettings(shift);
      } finally {
         GlStateManager.popMatrix();
         GL11.glDisable(3089);
      }
   }

   private void drawSettings(float shift) {
      float bindWidth = this.bindWidth();
      float bindX = this.bindX();
      int titleWidth = (int)((this.selected.canBeEnabled() ? bindX - 10.0F : 728.0F) - this.detailLeft - 44.0F);
      this.selectedTitle = this.trim(this.selected.getDisplayName(), titleWidth, this.title);
      int headerAccent = this.accentAt(bindX, 72.0F, 0.5F);
      this.shapes.begin();
      this.shapes.box(this.detailLeft + 6, 60.0F, 756 - this.detailLeft - 18, 380.0F, 9.0F, this.settingsColor);
      this.shapes.box(this.drawerBackX(), 72.0F, 24.0F, 24.0F, 6.0F, GuiBatch.mix(this.settingsColor, this.palette.raised, this.backHover * 0.8F));
      this.shapes.icon(15, this.drawerBackX() + 6, 78.0F, 12.0F, this.muted, true);
      this.shapes.solid(this.detailLeft + 24, 103.0F, 728 - this.detailLeft - 24, this.strokeWidth(), alpha(this.palette.border, 80));
      if (this.selected.canBeEnabled()) {
         this.shapes
            .frame(
               bindX,
               72.0F,
               bindWidth,
               24.0F,
               6.0F,
               this.strokeWidth(),
               GuiBatch.mix(this.edgeColor, headerAccent, this.bindingModule ? 0.45F : this.bindHover * 0.3F),
               GuiBatch.mix(this.settingsColor, this.palette.raised, 0.48F + this.bindHover * 0.25F)
            );
         this.shapes.icon(13, bindX + 7.0F, 78.0F, 12.0F, this.bindingModule ? headerAccent : this.muted);
         this.toggle(698.0F, 76.5F, this.headerEnabled, this.headerToggleHover);
      }

      this.shapes.end();
      this.beginText();
      this.centered(
         this.title, this.selectedTitle, this.detailLeft + 44, 72.0F, 24.0F, this.paint(this.selected instanceof Detach ? -43691 : this.palette.text)
      );
      if (this.selected.canBeEnabled()) {
         String bind = this.bindingModule ? "Press key" : keyName(this.selected.getKeycode());
         this.centered(
            this.small, this.trim(bind, (int)bindWidth - 25), bindX + 23.0F, 72.0F, 24.0F, this.paint(this.bindingModule ? headerAccent : this.disabledColor)
         );
      }

      this.endText();
      if (!this.selectedTitle.equals(this.selected.getDisplayName())
         && inside(this.ux(this.lastMouseX), this.uy(this.lastMouseY), this.detailLeft + 44 + shift, 72.0F, titleWidth, 24.0F)) {
         this.tooltipCandidate = this.selected.getDisplayName();
      }

      int bottom = this.settingsBottom();
      this.clipDrawer(this.detailLeft + 12, 112.0F, 756 - this.detailLeft - 28, bottom - 112, shift);

      try {
         this.shapes.begin();

         for (int i = this.firstRow; i < this.lastRow; i++) {
            ClientScreen.Row row = this.rows.get(i);
            float visibility = this.rowVisibility(row);
            if (!(visibility < 0.08F)) {
               float y = 112.0F + row.y - this.settingsScroll + row.gap;
               float center = y + row.labelHeight * 0.5F;
               Setting setting = row.setting;
               this.shapes.opacity(this.openAmount * this.contentAmount * visibility);
               if (row.parent != null) {
                  this.shapes
                     .box(
                        this.detailLeft + 17,
                        y,
                        728 - this.detailLeft - 10,
                        Math.max(0.0F, row.height - row.gap - 2.0F),
                        4.0F,
                        GuiBatch.mix(this.settingsColor, this.palette.raised, 0.13F)
                     );
               }

               if (!(setting instanceof DescriptionSetting)) {
                  if (row.hover > 0.01F) {
                     this.shapes
                        .box(
                           this.detailLeft + 16,
                           y,
                           728 - this.detailLeft - 8,
                           Math.max(0.0F, row.height - row.gap - 2.0F),
                           6.0F,
                           GuiBatch.mix(this.settingsColor, this.palette.raised, row.hover * 0.56F)
                        );
                  }

                  if (setting instanceof SliderSetting slider && !slider.isString) {
                     this.drawSlider(row, slider, y);
                  } else if (setting instanceof ButtonSetting button && !button.isMethodButton) {
                     this.toggle(698.0F, center - 7.5F, row.enabled, row.hover);
                  } else if (setting instanceof ColorSetting color) {
                     this.shapes.frame(692.0F, center - 9.0F, 36.0F, 18.0F, 4.0F, this.strokeWidth(), this.palette.border, this.palette.background);
                     this.shapes.checkerBox(693.0F, center - 8.0F, 34.0F, 16.0F, GuiBatch.mix(this.settingsColor, this.palette.text, 0.42F));
                     this.shapes.box(693.0F, center - 8.0F, 34.0F, 16.0F, 3.0F, color.getColor());
                  } else if (setting instanceof GroupSetting) {
                     this.shapes
                        .rotatedIcon(
                           15, 714.0F, center - 6.0F, 12.0F, 90.0F * row.disclosure, GuiBatch.mix(this.muted, this.accentAt(728.0F, center, 0.5F), 0.35F)
                        );
                  } else {
                     int field = GuiBatch.mix(this.settingsColor, this.palette.raised, 0.65F + row.hover * 0.22F);
                     boolean active = setting == this.options || setting == this.bindingSetting;
                     this.shapes
                        .frame(
                           row.controlX,
                           center - 12.0F,
                           row.controlWidth,
                           24.0F,
                           6.0F,
                           this.strokeWidth(),
                           GuiBatch.mix(this.edgeColor, this.accentAt(728.0F, center, 0.5F), active ? 0.5F : row.hover * 0.15F),
                           field
                        );
                     int icon = setting instanceof SliderSetting ? 14 : (setting instanceof KeySetting ? 13 : 15);
                     this.shapes.icon(icon, 709.0F, center - 5.5F, 11.0F, this.muted);
                  }
               }
            }
         }

         this.shapes.end();
         this.shapes.opacity(this.openAmount);
         this.beginText();

         for (int i = this.firstRow; i < this.lastRow; i++) {
            ClientScreen.Row row = this.rows.get(i);
            float visibility = this.rowVisibility(row);
            if (!(visibility < 0.15F)) {
               float y = 112.0F + row.y - this.settingsScroll + row.gap;
               float center = y + row.labelHeight * 0.5F;
               Setting setting = row.setting;
               float fade = this.contentAmount * visibility * visibility;
               if (setting instanceof DescriptionSetting) {
                  if (!Objects.equals(row.name, setting.getName())) {
                     this.dirty = true;
                  }

                  for (int j = 0; j < row.lines.length; j++) {
                     this.text(this.small, row.lines[j], this.detailLeft + 24, y + 5.0F + j * 13, this.paint(this.muted, fade));
                  }
               } else {
                  float labelY = center - row.labelLines.length * 13 * 0.5F;

                  for (int line = 0; line < row.labelLines.length; line++) {
                     this.text(
                        this.font,
                        row.labelLines[line],
                        this.detailLeft + 24 + row.labelInset,
                        labelY + line * 13,
                        this.paint(
                           setting instanceof GroupSetting
                              ? GuiBatch.mix(this.palette.text, this.accentAt(this.detailLeft, y, 0.4F), 0.28F)
                              : this.palette.text,
                           fade
                        )
                     );
                  }

                  String value = this.value(row);
                  if (setting instanceof SliderSetting slider && !slider.isString) {
                     this.drawNumber(row, 728.0F, center, fade);
                  } else if (!value.isEmpty()) {
                     float right = setting instanceof ColorSetting ? 685.0F : 703.0F;
                     int max = setting instanceof ColorSetting ? 68 : (int)row.controlWidth - 33;
                     String fitted = this.trim(value, max, this.valueFont);
                     this.centered(this.valueFont, fitted, right - this.valueFont.getStringWidth(fitted), y, row.labelHeight, this.paint(this.muted, fade));
                     if (!fitted.equals(value) && row.hover > 0.7F) {
                        this.tooltipCandidate = value;
                     }
                  }

                  if (row.hover > 0.7F && row.labelLines[row.labelLines.length - 1].endsWith("…")) {
                     this.tooltipCandidate = row.name;
                  }
               }
            }
         }
      } finally {
         this.endText();
         GL11.glDisable(3089);
         this.shapes.opacity(this.openAmount);
      }

      this.clipDrawer(this.detailLeft + 6, 60.0F, 756 - this.detailLeft - 18, 380.0F, shift);
      this.drawScrollEdge(
         737.0F,
         112.0F,
         bottom - 112,
         this.settingsHeight(),
         this.settingsScroll,
         this.detailLeft + 13,
         756 - this.detailLeft - 30,
         this.settingsColor,
         this.settingsScrollbarHover
      );
   }

   private float rowVisibility(ClientScreen.Row row) {
      return row.fullHeight <= 0.0F ? 0.0F : clamp(row.height / row.fullHeight, 0.0F, 1.0F);
   }

   private void drawSlider(ClientScreen.Row row, SliderSetting slider, float y) {
      float fraction = clamp((float)((slider.getInput() - slider.getMin()) / Math.max(1.0E-5, slider.getMax() - slider.getMin())), 0.0F, 1.0F);
      float start = this.sliderLeft();
      float width = this.sliderWidth();
      float centerY = y + row.labelHeight + 5.0F;
      float length = width * fraction;
      float thumbX = start + length;
      int thumb = this.accentAt(thumbX, centerY, fraction);
      this.shapes.box(start, centerY - 1.5F, width, 3.0F, 1.5F, GuiBatch.mix(this.palette.border, this.settingsColor, 0.18F));
      this.shapes
         .gradientBox(
            start,
            centerY - 1.5F,
            length,
            3.0F,
            1.5F,
            this.accentAt(start, centerY, 0.0F),
            this.accentAt(start + length * 0.5F, centerY, fraction * 0.5F),
            thumb
         );
      if (this.effects && this.dragging == slider) {
         this.shapes.radialGlow(thumbX, centerY, 9.0F, alpha(thumb, 80));
      }

      this.shapes.box(thumbX - 4.5F, centerY - 4.5F, 9.0F, 9.0F, 4.5F, thumb);
   }

   private void drawNumber(ClientScreen.Row row, float right, float center, float fade) {
      if (this.isEditingSlider((SliderSetting)row.setting)) {
         if (center >= 112.0F + this.valueFont.getFontHeight() * 0.5F && center < this.settingsBottom() - this.valueFont.getFontHeight() * 0.5F) {
            this.positionSliderValueEditor(
               (SliderSetting)row.setting, right, center, Math.max(45.0F, row.numberWidth + this.valueFont.getStringWidth(row.suffix)), 1.0F
            );
         }
      } else {
         float suffixWidth = this.valueFont.getStringWidth(row.suffix);
         float x = right - row.numberWidth - suffixWidth;
         float y = center - this.valueFont.getFontHeight() * 0.5F;

         for (String glyph : row.numberGlyphs) {
            char character = glyph.charAt(0);
            float width = character >= '0' && character <= '9' ? this.digitWidth : this.valueFont.getStringWidth(glyph);
            this.text(this.valueFont, glyph, x + (width - this.valueFont.getStringWidth(glyph)) * 0.5F, y, this.paint(this.palette.text, fade));
            x += width;
         }

         this.text(this.valueFont, row.suffix, right - suffixWidth, y, this.paint(this.muted, fade));
      }
   }

   private static float thumbHeight(float viewport, float content) {
      return Math.max(22.0F, viewport * viewport / content);
   }

   private void drawScrollEdge(float x, float y, float viewport, float content, float scroll, float clipX, float clipWidth, int surface, float hover) {
      if (!(content <= viewport) && !(viewport <= 0.0F)) {
         float thumb = thumbHeight(viewport, content);
         float thickness = 1.5F + hover * 1.5F;
         float scrollY = y + (viewport - thumb) * scroll / (content - viewport);
         this.shapes.begin();
         this.shapes.box(x, y, 1.5F, viewport, 0.75F, alpha(this.palette.border, 80));
         this.shapes
            .box(x + (1.5F - thickness) * 0.5F, scrollY, thickness, thumb, thickness * 0.5F, GuiBatch.mix(this.palette.border, this.muted, 0.4F + hover * 0.4F));
         float fade = 15.0F;
         if (scroll > 1.0F) {
            this.shapes.vertical(clipX, y, clipWidth, fade, surface, alpha(surface, 0));
         }

         if (scroll < content - viewport - 1.0F) {
            this.shapes.vertical(clipX, y + viewport - fade, clipWidth, fade, alpha(surface, 0), surface);
         }

         this.shapes.end();
      }
   }

   private void drawTooltip(int x, int y) {
      if (!Objects.equals(this.tooltipCandidate, this.tooltipText)) {
         this.tooltipText = this.tooltipCandidate;
         this.tooltipAt = this.lastFrame;
         this.tooltipLines = this.tooltipText == null ? null : this.wrap(this.tooltipText, 250, this.small);
      }

      long delay = Gui.tooltipDelay == null ? 420000000L : (long)(Gui.tooltipDelay.getInput() * 1000000.0);
      if (this.tooltipLines != null && this.lastFrame - this.tooltipAt >= delay) {
         float width = 0.0F;

         for (String line : this.tooltipLines) {
            width = Math.max(width, this.small.getStringWidth(line));
         }

         width += 18.0F;
         float height = this.tooltipLines.length * 13 + 12;
         float left = clamp(x + 11, 8.0F, 756.0F - width - 8.0F);
         float top = y + 15;
         if (top + height > 444.0F) {
            top = Math.max(8.0F, y - height - 9.0F);
         }

         this.shapes.begin();
         if (this.effects) {
            this.shapes.shadow(left, top + 2.0F, width, height, 6.0F, 5.0F, 1694498816);
         }

         this.shapes.frame(left, top, width, height, 6.0F, this.strokeWidth(), this.edgeColor, this.palette.raised);
         this.shapes.end();
         this.beginText();

         for (int i = 0; i < this.tooltipLines.length; i++) {
            this.text(this.small, this.tooltipLines[i], left + 9.0F, top + 6.0F + i * 13, this.paint(this.palette.text));
         }

         this.endText();
      }
   }

   private static String keyName(int key) {
      if (key == 0) {
         return "Unbound";
      }

      if (key >= 1000) {
         return key == 1069 ? "Wheel up" : (key == 1070 ? "Wheel down" : "Mouse " + (key - 999));
      }

      String name = Keyboard.getKeyName(key);
      return name == null ? "Unbound" : name;
   }

   private boolean consoleEnabled() {
      return ModuleManager.commandLine != null && ModuleManager.commandLine.isEnabled();
   }

   private int settingsBottom() {
      return !this.consoleEnabled() && !(this.consoleOpacity > 0.01F) ? 434 : 295;
   }

   private float settingsHeight() {
      return this.rows.isEmpty() ? 0.0F : this.rows.get(this.rows.size() - 1).y + this.rows.get(this.rows.size() - 1).height;
   }

   private float settingsMaximum() {
      return Math.max(0.0F, this.settingsHeight() - (this.settingsBottom() - 112));
   }

   private float listMaximum() {
      int count = this.modules.size();
      return Math.max(0, (this.gridTarget() == 1 ? (count + 1) / 2 : count) * 37 - 334);
   }

   private void drawConsole() {
      int panelTop = 304;
      this.shapes.opacity(this.openAmount * this.consoleOpacity);
      this.shapes.begin();
      if (this.effects) {
         this.shapes.shadow(this.detailLeft + 12, panelTop, 756 - this.detailLeft - 24, 127.0F, 6.0F, 7.0F, -1342177280);
      }

      this.shapes.box(this.detailLeft + 12, panelTop, 756 - this.detailLeft - 24, 127.0F, 6.0F, this.palette.raised);
      this.shapes.box(this.detailLeft + 19, 409.0F, 756 - this.detailLeft - 38, 23.0F, 4.0F, this.palette.background);
      this.shapes.icon(18, this.detailLeft + 21, panelTop + 8, 12.0F, this.accent);
      this.shapes.end();
      this.shapes.opacity(this.openAmount);
      this.text(this.small, "Command line", this.detailLeft + 39, panelTop + 9, this.paint(this.muted));
      this.clip(this.detailLeft + 21, panelTop + 27, 756 - this.detailLeft - 42, 70.0F);

      try {
         int count = CommandHandler.responseLines.size();
         int first = Math.max(0, count - 5);
         this.beginText();

         for (int i = first; i < count; i++) {
            this.text(this.small, CommandHandler.responseLines.get(i), this.detailLeft + 22, panelTop + 28 + (i - first) * 13, this.paint(this.palette.text));
         }
      } finally {
         this.endText();
         GL11.glDisable(3089);
      }

      this.commandInput.setTextColor(this.paint(this.palette.text));
      this.commandInput.drawTextBox();
      if (this.commandInput.getText().isEmpty() && !this.commandInput.isFocused()) {
         this.small.drawString("Enter a command", this.detailLeft + 23, 417.0F, this.paint(this.muted));
      }
   }

   private void focusSearch() {
      this.search.setFocused(true);
      this.search.setCursorPositionEnd();
      this.search.setSelectionPos(0);
   }

   private void updateSearch() {
      this.lastSearch = this.search.getText();
      this.listTarget = this.listScroll = 0.0F;
      this.filter();
   }

   private void openOptions(Module owner, SliderSetting setting, float x, float y, float width) {
      this.optionFrom = this.optionView == setting ? this.optionAmount : 0.0F;
      this.optionAmount = animated() ? this.optionFrom : 1.0F;
      this.optionAt = System.nanoTime();
      this.optionView = setting;
      this.options = setting;
      this.optionsOwner = owner;
      this.optionMinimum = setting.canBeDisabled ? -1 : 0;
      this.optionCount = setting.getOptions().length - this.optionMinimum;
      this.optionFocus = (int)clamp((float)setting.getInput() - this.optionMinimum, 0.0F, this.optionCount - 1);
      this.optionFirst = Math.max(0, this.optionFocus - 8 + 1);
      this.optionWidth = Math.min(732.0F, Math.max(width, 140.0F));
      this.optionX = clamp(x, 12.0F, 756.0F - this.optionWidth - 12.0F);
      this.optionHover = new float[this.optionCount];
      boolean opensBelow = y + this.optionsHeight() <= 442.0F;
      this.optionY = opensBelow ? y : Math.max(8.0F, y - this.optionsHeight() - 28.0F);
      this.optionAnchor = opensBelow ? this.optionY : this.optionY + this.optionsHeight();
      this.search.setFocused(false);
      this.commandInput.setFocused(false);
      this.optionColors = null;
      if (setting == Gui.theme) {
         this.optionColors = new int[this.optionCount][];

         for (int i = 0; i < this.optionCount; i++) {
            this.optionColors[i] = Theme.getGradients(i + 1);
         }
      }

      this.optionLabels = new String[this.optionCount];
      int inset = this.optionColors == null ? 11 : 40;

      for (int i = 0; i < this.optionCount; i++) {
         int value = i + this.optionMinimum;
         this.optionLabels[i] = this.trim(value < 0 ? "Off" : setting.getOptions()[value], (int)this.optionWidth - inset - 24, this.valueFont);
      }
   }

   private float optionsHeight() {
      return 33 + Math.min(8, this.optionCount) * 24;
   }

   private void animateOptions(long now, boolean animated) {
      if (this.optionView != null) {
         float target = this.options == null ? 0.0F : 1.0F;
         if (this.optionAmount != target || target == 0.0F) {
            long duration = target == 1.0F ? 170000000L : 145000000L;
            float progress = animated ? UiMotion.smoothstep((float)(now - this.optionAt) / (float)duration) : 1.0F;
            this.optionAmount = progress >= 1.0F ? target : this.optionFrom + (target - this.optionFrom) * progress;
            if (target == 0.0F && this.optionAmount <= 0.0F) {
               this.clearOptionView();
            }
         }

         if (this.optionHover != null) {
            int x = this.ux(this.lastMouseX);
            float y = this.optionLocalY(this.uy(this.lastMouseY));

            for (int i = 0; i < Math.min(8, this.optionCount); i++) {
               int index = this.optionFirst + i;
               boolean hovered = this.options != null && inside(x, y, this.optionX + 4.0F, this.optionY + 27.0F + i * 24, this.optionWidth - 8.0F, 24.0F);
               this.optionHover[index] = move(this.optionHover[index], hovered ? 1.0F : 0.0F, animated ? 0.3F : 1.0F);
            }
         }
      }
   }

   private float optionOffset() {
      return (this.optionAnchor == this.optionY ? -4 : 4) * (1.0F - this.optionAmount);
   }

   private float optionLocalY(int y) {
      return y - this.optionOffset();
   }

   private float optionRevealTop() {
      return this.optionAnchor == this.optionY ? this.optionY : this.optionAnchor - this.optionsHeight() * this.optionAmount;
   }

   private void drawOptions(int mx, int my) {
      float offset = this.optionOffset();
      float revealTop = this.optionRevealTop();
      float revealHeight = this.optionsHeight() * this.optionAmount;
      this.clip(this.optionX - 8.0F, revealTop + offset - 8.0F, this.optionWidth + 16.0F, revealHeight + 16.0F);
      GlStateManager.pushMatrix();
      this.shapes.opacity(this.openAmount * this.optionAmount);

      try {
         GlStateManager.translate(0.0F, offset, 0.0F);
         this.renderOptions(mx, this.optionLocalY(my), revealTop, revealHeight);
      } finally {
         this.endText();
         this.shapes.opacity(this.openAmount);
         GL11.glDisable(3089);
         GlStateManager.popMatrix();
      }
   }

   private void renderOptions(int mx, float my, float revealTop, float revealHeight) {
      int visible = Math.min(8, this.optionCount);
      int active = (int)this.optionView.getInput() - this.optionMinimum;
      float itemTop = this.optionY + 27.0F;
      this.shapes.begin();
      if (this.effects) {
         this.shapes.shadow(this.optionX, revealTop + 2.0F, this.optionWidth, revealHeight, 7.0F, 5.0F, -2013265920);
      }

      this.shapes.frame(this.optionX, revealTop, this.optionWidth, revealHeight, 7.0F, this.strokeWidth(), this.edgeColor, this.settingsColor);
      this.shapes.end();
      this.clip(this.optionX + 2.0F, revealTop + this.optionOffset() + 2.0F, this.optionWidth - 4.0F, Math.max(0.0F, revealHeight - 4.0F));
      this.shapes.begin();
      this.shapes.solid(this.optionX + 10.0F, this.optionY + 25.0F, this.optionWidth - 20.0F, this.strokeWidth(), alpha(this.palette.border, 65));

      for (int i = 0; i < visible; i++) {
         int index = this.optionFirst + i;
         float y = itemTop + i * 24;
         if (index == active) {
            this.shapes
               .box(
                  this.optionX + 5.0F,
                  y + 1.0F,
                  this.optionWidth - 10.0F,
                  22.0F,
                  5.0F,
                  GuiBatch.mix(this.cardColor, this.accentAt(this.optionX, y, 0.5F), 0.13F)
               );
         } else if (this.optionHover != null && this.optionHover[index] > 0.01F) {
            this.shapes
               .box(
                  this.optionX + 5.0F,
                  y + 1.0F,
                  this.optionWidth - 10.0F,
                  22.0F,
                  5.0F,
                  GuiBatch.mix(this.settingsColor, this.palette.raised, this.optionHover[index])
               );
         }

         if (index == this.optionFocus && this.options != null && this.keyboardSelection) {
            this.shapes.frame(this.optionX + 5.0F, y + 1.0F, this.optionWidth - 10.0F, 22.0F, 5.0F, this.strokeWidth(), alpha(this.palette.text, 64), 0);
         }

         if (this.optionColors != null) {
            int[] colors = this.optionColors[index];
            this.shapes.box(this.optionX + 11.0F, y + 8.0F, 22.0F, 8.0F, 3.0F, colors[0], colors[1]);
         }

         if (index == active) {
            this.shapes.icon(16, this.optionX + this.optionWidth - 24.0F, y + 6.0F, 12.0F, this.accentAt(this.optionX, y, 0.5F));
         }
      }

      if (this.optionCount > visible) {
         float size = visible * 24;
         float thumb = thumbHeight(size, this.optionCount * 24);
         float y = itemTop + (size - thumb) * this.optionFirst / (this.optionCount - visible);
         this.shapes.box(this.optionX + this.optionWidth - 4.0F, y, 1.5F, thumb, 0.75F, this.palette.border);
      }

      this.shapes.end();
      this.beginText();
      this.centered(this.small, this.optionView.getName(), this.optionX + 11.0F, this.optionY + 2.0F, 23.0F, this.paint(this.muted, this.optionAmount));
      int inset = this.optionColors == null ? 12 : 42;

      for (int i = 0; i < visible; i++) {
         int index = this.optionFirst + i;
         this.centered(
            this.valueFont,
            this.optionLabels[index],
            this.optionX + inset,
            itemTop + i * 24,
            24.0F,
            this.paint(index == active ? this.palette.text : this.disabledColor, this.optionAmount)
         );
      }

      this.endText();
   }

   private void pickOption(int index) {
      if (index >= 0 && index < this.optionCount) {
         SliderSetting setting = this.options;
         Module owner = this.optionsOwner;
         this.closeOptions();
         int value = index + this.optionMinimum;
         if (value < 0) {
            setting.setValueRawWithEvent(-1.0);
         } else {
            setting.setValueWithEvent(value);
         }

         owner.onSlide(setting);
         owner.guiUpdate();
         this.changed();
      }
   }

   private void closeOptions() {
      if (this.options != null) {
         this.options = null;
         this.optionsOwner = null;
         this.optionFrom = this.optionAmount;
         this.optionAt = System.nanoTime();
         if (!animated() || this.optionAmount == 0.0F) {
            this.clearOptionView();
         }
      }
   }

   private void clearOptionView() {
      this.optionView = null;
      this.optionAmount = this.optionFrom = 0.0F;
      this.optionColors = null;
      this.optionLabels = null;
      this.optionHover = null;
   }

   private void navigateOptions(int direction) {
      this.keyboardSelection = true;
      this.optionFocus = (int)clamp(this.optionFocus + direction, 0.0F, this.optionCount - 1);
      if (this.optionFocus < this.optionFirst) {
         this.optionFirst = this.optionFocus;
      }

      if (this.optionFocus >= this.optionFirst + 8) {
         this.optionFirst = this.optionFocus - 8 + 1;
      }
   }

   private void startScrollbar(int id, int mouseY) {
      float viewport = id == 1 ? 334.0F : this.settingsBottom() - 112;
      float total = id == 1 ? this.listContentHeight() : this.settingsHeight();
      float start = id == 1 ? 99.0F : 112.0F;
      float scroll = id == 1 ? this.listScroll : this.settingsScroll;
      if (!(total <= viewport)) {
         float thumb = thumbHeight(viewport, total);
         float y = start + (viewport - thumb) * scroll / (total - viewport);
         this.scrollGrab = mouseY >= y && mouseY < y + thumb ? mouseY - y : thumb * 0.5F;
         this.scrollDrag = id;
         this.dragScrollbar(mouseY);
      }
   }

   private void dragScrollbar(int mouseY) {
      boolean list = this.scrollDrag == 1;
      float start = list ? 99.0F : 112.0F;
      float viewport = list ? 334.0F : this.settingsBottom() - 112;
      float total = list ? this.listContentHeight() : this.settingsHeight();
      if (!(total <= viewport)) {
         float travel = Math.max(1.0F, viewport - thumbHeight(viewport, total));
         float scroll = (total - viewport) * clamp((mouseY - start - this.scrollGrab) / travel, 0.0F, 1.0F);
         if (list) {
            this.listTarget = this.listScroll = scroll;
         } else {
            this.settingsTarget = this.settingsScroll = scroll;
         }
      }
   }

   private void changed() {
      if (Raven.currentProfile != null) {
         Raven.currentProfile.getModule().saved = false;
      }

      this.saveDueAt = System.nanoTime() + 1500000000L;
      if (this.selected != null) {
         this.selected.guiUpdate();
      }

      this.dirty = true;
   }

   private void requestClose() {
      if (!this.closing) {
         this.releasePointer();
         this.closing = true;
         this.closingAt = System.nanoTime();
         this.closeFrom = this.openAmount;
         if (!animated()) {
            this.mc.displayGuiScreen(null);
         }
      }
   }

   @Override
   protected void mouseClicked(int mouseX, int mouseY, int button) {
      this.maintainPointer();
      if (!this.closing && this.focused) {
         if (this.sliderEditor != null) {
            this.sliderEditor.click(mouseX, mouseY, button);
            if (this.sliderEditor.isClosed()) {
               this.sliderEditor = null;
            }
         } else if (this.unloadConfirmation) {
            this.unloadGeometry();
            int x = (int)((mouseX - this.unloadLeft) / this.unloadScale);
            int y = (int)((mouseY - this.unloadTop) / this.unloadScale);
            if (!this.unloadPending && button == 0) {
               if (inside(x, y, 218.0F, 261.0F, 152.0F, 30.0F)) {
                  this.cancelUnload();
               } else if (inside(x, y, 386.0F, 261.0F, 152.0F, 30.0F)) {
                  this.confirmUnload();
               } else if (!inside(x, y, 200.0F, 142.0F, 356.0F, 168.0F)) {
                  this.cancelUnload();
               }
            }
         } else if (this.dropdownActive) {
            BindComponent bind = this.dropdown.activeBind();
            if (bind != null && button > 1) {
               bind.keyTyped('\u0000', 1000 + button);
            } else if (bind == null && GuiKeyBinding.mouse(button)) {
               this.requestClose();
            } else {
               this.dropdown.click(mouseX, mouseY, button);
            }
         } else if (this.breezeActive) {
            if (!this.breeze.capturing() && GuiKeyBinding.mouse(button)) {
               this.requestClose();
            } else {
               this.breeze.click(mouseX, mouseY, button);
            }
         } else {
            this.fonts();
            this.layout();
            this.keyboardSelection = false;
            int x = this.ux(mouseX);
            int y = this.uy(mouseY);
            if (!this.bindingModule && this.bindingSetting == null) {
               if (this.modalOpen()) {
                  if (inside(x, y, this.modalLeft, this.modalTop, this.modalWidth, this.modalHeight)
                     && !inside(x, y, this.modalLeft + this.modalWidth - 67, this.modalTop + 8, 57.0F, 29.0F)) {
                     if (this.editor != null) {
                        this.positionEditor();
                        this.editor.onClick((int)(mouseX / this.editorScale), (int)(mouseY / this.editorScale), button);
                     }

                     if (this.textEditor != null) {
                        this.textEditor.mouseClicked(x, y, button);
                     }

                     if (this.colorEditing != null && button == 0) {
                        this.clickPicker(x, y);
                     }
                  } else {
                     this.closeEditor(true);
                  }
               } else if (GuiKeyBinding.mouse(button)) {
                  this.requestClose();
               } else if (this.options != null) {
                  float menuY = this.optionLocalY(y);
                  if (button == 0
                     && menuY >= this.optionRevealTop()
                     && menuY <= this.optionRevealTop() + this.optionsHeight() * this.optionAmount
                     && inside(x, menuY, this.optionX + 4.0F, this.optionY + 27.0F, this.optionWidth - 8.0F, Math.min(8, this.optionCount) * 24)) {
                     this.pickOption(this.optionFirst + (int)((menuY - this.optionY - 27.0F) / 24.0F));
                  } else {
                     this.closeOptions();
                  }
               } else if (button == 0 && inside(x, y, 462.0F, 14.0F, 210.0F, 30.0F)) {
                  this.commandInput.setFocused(false);
                  if (x >= 645 && !this.lastSearch.isEmpty()) {
                     this.search.setText("");
                     this.updateSearch();
                     this.focusSearch();
                  } else {
                     int textX = (int)clamp(x, 491.0F, 641.0F);
                     this.search.mouseClicked(textX, this.search.yPosition, button);
                  }
               } else {
                  this.search.setFocused(false);
                  if (this.consoleEnabled()) {
                     this.commandInput.mouseClicked(x, y, button);
                  }

                  if (button == 0 && inside(x, y, 682.0F, 14.0F, 28.0F, 30.0F)) {
                     this.openOptions(ModuleManager.getModule("Gui"), Gui.theme, 529.0F, 47.0F, 181.0F);
                  } else if (!this.consoleEnabled() || x <= this.detailLeft || y < 304 || y >= 440) {
                     if (button == 0 && inside(x, y, 714.0F, 14.0F, 28.0F, 30.0F)) {
                        this.requestClose();
                     } else {
                        for (int i = 0; i < CATEGORIES.length; i++) {
                           if (inside(x, y, 14.0F, categoryTop(i), 118.0F, 25.0F)) {
                              this.closeSettings();
                              this.category = CATEGORIES[i];
                              this.search.setText("");
                              this.resetScrollPositions();
                              this.updateSearch();
                              return;
                           }
                        }

                        if (button == 0 && inside(x, y, 14.0F, categoryTop(CATEGORIES.length), 118.0F, 25.0F)) {
                           this.requestUnloadConfirmation();
                        } else {
                           float right = this.listRight();
                           if (button == 0 && this.overListScrollbar(x, y) && this.listMaximum() > 0.0F) {
                              this.startScrollbar(1, y);
                           } else if (this.settingsOpen
                              && this.drawerAmount == 1.0F
                              && button == 0
                              && this.overSettingsScrollbar(x, y)
                              && this.settingsMaximum() > 0.0F) {
                              this.startScrollbar(2, y);
                           } else if (inside(x, y, 149.0F, 99.0F, right - 142.0F - 15.0F, 334.0F)) {
                              this.updateVisibleModules();
                              float cardWidth = this.cardWidth();

                              for (int index = this.firstModule; index < this.lastModule; index++) {
                                 if (inside(x, y, this.cardX(index), this.cardY(index), cardWidth, 34.0F)) {
                                    ClientScreen.ModuleRow row = this.modules.get(index);
                                    Module module = row.module;
                                    row.pressedAt = System.nanoTime();
                                    if (button == 0 && module instanceof Detach) {
                                       this.requestUnloadConfirmation();
                                       return;
                                    }

                                    if (button == 0 && module.canBeEnabled()) {
                                       module.toggle();
                                       this.changed();
                                       break;
                                    }

                                    if (button == 1) {
                                       if (this.settingsOpen && this.selected == module) {
                                          this.closeSettings();
                                       } else {
                                          this.openSettings(module);
                                       }
                                    }
                                    break;
                                 }
                              }
                           } else if (this.settingsOpen && this.drawerAmount == 1.0F && this.selected != null) {
                              if (button == 0 && this.overBack(x, y)) {
                                 this.closeSettings();
                              } else if (this.selected.canBeEnabled() && this.overHeaderToggle(x, y)) {
                                 this.selected.toggle();
                                 this.changed();
                              } else if (this.selected.canBeEnabled() && this.overBind(x, y)) {
                                 this.bindingModule = true;
                                 if (button == 1) {
                                    this.bind(0);
                                 }
                              } else if (y >= 112 && y < this.settingsBottom() && x > this.detailLeft) {
                                 for (ClientScreen.Row row : this.rows) {
                                    float rowY = 112.0F + row.y - this.settingsScroll + row.gap;
                                    if (row.wanted
                                       && !(this.rowVisibility(row) < 0.85F)
                                       && inside(x, y, this.rowLeft(), rowY, this.rowWidth(), row.height - row.gap)) {
                                       Setting setting = row.setting;
                                       if (setting instanceof ButtonSetting s) {
                                          if (s.isMethodButton) {
                                             s.runMethod();
                                          } else {
                                             s.toggle();
                                          }

                                          this.selected.guiButtonToggled(s);
                                          this.changed();
                                       } else if (setting instanceof GroupSetting s) {
                                          s.setOpened(!s.isOpened());
                                          this.dirty = true;
                                       } else if (setting instanceof KeySetting s) {
                                          if (button == 1) {
                                             this.bindingSetting = s;
                                             this.bind(0);
                                          } else {
                                             this.bindingSetting = s;
                                          }

                                          this.dirty = true;
                                       } else if (setting instanceof SliderSetting s) {
                                          if (s.isString) {
                                             if (button == 0) {
                                                this.openOptions(this.selected, s, row.controlX, rowY + row.labelHeight, row.controlWidth);
                                             } else if (button == 1) {
                                                int value = (int)s.getInput() - 1;
                                                if (value < (s.canBeDisabled ? -1 : 0)) {
                                                   value = (int)s.getMax();
                                                }

                                                if (value == -1) {
                                                   s.setValueRawWithEvent(-1.0);
                                                } else {
                                                   s.setValueWithEvent(value);
                                                }

                                                this.selected.onSlide(s);
                                                this.changed();
                                             }
                                          } else if (button == 0
                                             && inside(
                                                x,
                                                y,
                                                728.0F - row.numberWidth - this.valueFont.getStringWidth(row.suffix) - 5.0F,
                                                rowY,
                                                row.numberWidth + this.valueFont.getStringWidth(row.suffix) + 10.0F,
                                                row.labelHeight - 2.0F
                                             )) {
                                             Module owner = this.selected;
                                             this.editSliderValue(s, value -> {
                                                if (s.canBeDisabled && value == -1.0) {
                                                   s.setValueRawWithEvent(-1.0);
                                                } else {
                                                   s.setValueWithEvent(value);
                                                }

                                                owner.onSlide(s);
                                                owner.guiUpdate();
                                                this.changed();
                                                if (s == Gui.centerScale) {
                                                   this.requestScaleRefresh();
                                                }
                                             });
                                          } else if (button == 1 && s.canBeDisabled) {
                                             s.setValueRawWithEvent(-1.0);
                                             this.changed();
                                          } else if (button == 0 && y >= rowY + row.labelHeight - 2.0F) {
                                             this.dragging = s;
                                             this.drag(x);
                                          }
                                       } else if (!(setting instanceof DescriptionSetting)) {
                                          this.openEditor(setting);
                                       }

                                       return;
                                    }
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            } else {
               if (button > 1) {
                  this.bind(1000 + button);
               } else {
                  this.cancelBinding();
               }
            }
         }
      }
   }

   private void drag(int mouse) {
      float fraction = clamp((float)(mouse - this.sliderLeft()) / this.sliderWidth(), 0.0F, 1.0F);
      double next = this.dragging.getMin() + fraction * (this.dragging.getMax() - this.dragging.getMin());
      double step = this.dragging.getInterval();
      double snapped = Math.round(next / step) * step;
      if (!(Math.abs(snapped - this.dragging.getInput()) < 1.0E-5)) {
         this.dragging.setValueWithEvent(next);
         this.selected.onSlide(this.dragging);
         this.changed();
      }
   }

   @Override
   protected void mouseReleased(int mouseX, int mouseY, int button) {
      if (!this.unloadConfirmation && this.sliderEditor == null) {
         if (this.dropdownActive) {
            this.dropdown.release(mouseX, mouseY, button);
         } else if (this.breezeActive) {
            this.breeze.release(mouseX, mouseY, button);
         } else {
            if (this.dragging != null && button == 0) {
               this.drag(this.ux(mouseX));
            }

            this.dragging = null;
            if (button == 0) {
               this.colorPart = 0;
               this.scrollDrag = 0;
            }

            if (this.editor != null) {
               this.editor.mouseReleased((int)(mouseX / this.editorScale), (int)(mouseY / this.editorScale), button);
            }
         }
      }
   }

   @Override
   public void handleMouseInput() {
      this.maintainPointer();
      super.handleMouseInput();
      int wheel = Mouse.getEventDWheel();
      if (wheel != 0 && !this.closing && this.focused && !this.unloadConfirmation && this.sliderEditor == null) {
         if (this.dropdownActive) {
            this.dropdown
               .scroll(Mouse.getEventX() * this.width / this.mc.displayWidth, this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1, wheel);
         } else if (this.breezeActive) {
            this.breeze
               .scroll(Mouse.getEventX() * this.width / this.mc.displayWidth, this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1, wheel);
         } else if (this.bindingModule || this.bindingSetting != null) {
            this.bind(wheel > 0 ? 1069 : 1070);
         } else if (this.options != null) {
            this.optionFirst = (int)clamp(this.optionFirst - (wheel > 0 ? 1 : -1), 0.0F, Math.max(0, this.optionCount - 8));
         } else if (this.editor != null) {
            this.editor.onScroll(wheel);
         } else if (this.textEditor == null && this.colorEditing == null) {
            int x = this.ux(Mouse.getEventX() * this.width / this.mc.displayWidth);
            int y = this.uy(this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1);
            if (inside(x, y, 142.0F, 99.0F, 614.0F, 341.0F)) {
               float amount = -wheel / 120.0F * (float)Gui.scrollSpeed.getInput();
               if (x < this.listRight()) {
                  this.listTarget = clamp(this.listTarget + amount, 0.0F, this.listMaximum());
               } else if (this.settingsOpen && this.drawerAmount == 1.0F) {
                  this.settingsTarget = clamp(this.settingsTarget + amount, 0.0F, this.settingsMaximum());
               }
            }
         }
      }
   }

   private void bind(int key) {
      if (!this.bindingModule || !(this.selected instanceof Gui) || key != 1069 && key != 1070) {
         if (this.bindingModule && this.selected instanceof Gui && key == 0) {
            this.cancelBinding();
         } else {
            if (this.bindingModule && this.selected != null) {
               this.selected.setBind(key);
            } else if (this.bindingSetting instanceof KeySetting setting) {
               setting.setKey(key);
            }

            this.bindingModule = false;
            this.bindingSetting = null;
            this.changed();
         }
      }
   }

   private void cancelBinding() {
      this.bindingModule = false;
      this.bindingSetting = null;
      this.dirty = true;
   }

   @Override
   protected void keyTyped(char character, int key) {
      this.maintainPointer();
      if (!this.closing && this.focused) {
         if (this.sliderEditor != null) {
            this.sliderEditor.key(character, key);
            if (this.sliderEditor.isClosed()) {
               this.sliderEditor = null;
            }
         } else if (this.unloadConfirmation) {
            if (!this.unloadPending) {
               if (key == 1) {
                  this.cancelUnload();
               } else if (key == 15) {
                  this.unloadConfirmFocused = !this.unloadConfirmFocused;
               } else if (key == 203) {
                  this.unloadConfirmFocused = false;
               } else if (key == 205) {
                  this.unloadConfirmFocused = true;
               } else if (key == 28 || key == 156) {
                  if (this.unloadConfirmFocused) {
                     this.confirmUnload();
                  } else {
                     this.cancelUnload();
                  }
               }
            }
         } else if (this.dropdownActive) {
            if (!this.dropdown.keyTyped(character, key) && (key == 1 || !Keyboard.isRepeatEvent() && GuiKeyBinding.keyboard(key))) {
               this.requestClose();
            }
         } else if (this.breezeActive) {
            if (!this.breeze.keyTyped(character, key) && (key == 1 || !this.breeze.capturing() && !Keyboard.isRepeatEvent() && GuiKeyBinding.keyboard(key))) {
               this.requestClose();
            }
         } else if (this.bindingModule || this.bindingSetting != null) {
            this.bind(key == 1 ? 0 : key);
         } else if (this.options != null) {
            if (key == 1) {
               this.closeOptions();
            } else if (key == 200) {
               this.navigateOptions(-1);
            } else if (key == 208) {
               this.navigateOptions(1);
            } else if (key == 28 || key == 156) {
               this.pickOption(this.optionFocus);
            }
         } else if (key == 1) {
            if (this.modalOpen()) {
               this.closeEditor(this.editor != null);
            } else if (this.settingsOpen) {
               this.closeSettings();
            } else {
               this.requestClose();
            }
         } else if (this.editor != null) {
            this.editor.keyTyped(character, key);
         } else if (this.textEditor != null) {
            if (key != 28 && key != 156) {
               this.textEditor.textboxKeyTyped(character, key);
            } else {
               this.closeEditor(true);
            }
         } else if (this.colorEditing != null) {
            this.pickerKey(character, key);
         } else if (this.consoleEnabled() && this.commandInput.isFocused()) {
            if (key != 28 && key != 156) {
               this.commandInput.textboxKeyTyped(character, key);
            } else {
               CommandHandler.runCommand(this.commandInput.getText());
               this.commandInput.setText("");
            }
         } else if (key != 33 || !Keyboard.isKeyDown(29) && !Keyboard.isKeyDown(157)) {
            if ((!this.search.isFocused() || Character.isISOControl(character)) && !Keyboard.isRepeatEvent() && GuiKeyBinding.keyboard(key)) {
               this.requestClose();
            } else {
               if (this.search.isFocused() && !this.modules.isEmpty()) {
                  if (key == 200 || key == 208) {
                     this.keyboardSelection = true;
                     int step = this.gridTarget() == 1 ? 2 : 1;
                     int next = (int)clamp(this.selectedIndex + (key == 208 ? step : -step), 0.0F, this.modules.size() - 1);
                     this.select(this.modules.get(next).module);
                     float row = this.rowTop(next);
                     float viewport = 334.0F;
                     this.listTarget = clamp(this.listTarget, row - viewport + 37.0F, row);
                     this.listTarget = clamp(this.listTarget, 0.0F, this.listMaximum());
                     return;
                  }

                  if (key == 28 || key == 156) {
                     this.search.setFocused(false);
                     this.openSettings(this.modules.get(this.selectedIndex).module);
                     return;
                  }
               }

               if (this.search.textboxKeyTyped(character, key) && !this.lastSearch.equals(this.search.getText())) {
                  this.updateSearch();
               }
            }
         } else {
            this.commandInput.setFocused(false);
            this.focusSearch();
         }
      }
   }

   private void openEditor(Setting setting) {
      this.editingSetting = setting;
      this.dragging = null;
      this.search.setFocused(false);
      this.commandInput.setFocused(false);
      this.modalWidth = setting instanceof ColorSetting ? 230 : (setting instanceof TextSetting ? 410 : 682);
      this.modalHeight = setting instanceof ColorSetting ? 200 : (setting instanceof TextSetting ? 130 : 286);
      this.modalLeft = (756 - this.modalWidth) / 2;
      this.modalTop = (452 - this.modalHeight) / 2;
      if (setting instanceof ColorSetting color) {
         this.openPicker(color);
      } else if (setting instanceof TextSetting text) {
         this.editingText = text;
         this.textEditor = new GuiTextField(2, this.inputFont, this.modalLeft + 17, this.modalTop + 58, this.modalWidth - 34, 24);
         this.textEditor.setMaxStringLength(text.getMaxLength());
         this.textEditor.setText(text.getText());
         this.textEditor.setFocused(true);
      } else {
         this.editorScale = this.scale * 2.0F;
         this.editorCategory = new CategoryComponent(this.selected.moduleCategory(), false);
         this.positionEditor();
         ModuleComponent owner = new ModuleComponent(this.selected, this.editorCategory, 0.0F);
         owner.restoreOpenState(true);
         if (setting instanceof InventoryItemListSetting s) {
            this.editor = new InventoryItemSearchComponent(s, owner, 0.0F);
         } else if (setting instanceof ItemListSetting s) {
            this.editor = new ItemSearchComponent(s, owner, 0.0F);
         } else if (setting instanceof PotionListSetting s) {
            this.editor = new PotionSearchComponent(s, owner, 0.0F);
         } else if (setting instanceof BlockListSetting s) {
            this.editor = new BlockSearchComponent(s, owner, 0.0F);
         } else if (setting instanceof StringListSetting s) {
            this.editor = new StringListComponent(s, owner, 0.0F);
         } else if (setting instanceof PlayerListSetting s) {
            this.editor = new PlayerListComponent(s, owner, 0.0F);
         }
      }
   }

   private void openPicker(ColorSetting color) {
      this.colorEditing = color;
      this.colorOriginal = color.getColor();
      this.colorPart = 0;
      this.syncPicker(true);
      this.modalWidth = 300;
      this.modalHeight = 180 + (color.hasAlpha() ? 22 : 0) + 10 + 18;
      this.modalLeft = (756 - this.modalWidth) / 2;
      this.modalTop = (452 - this.modalHeight) / 2;
      this.hexInput = new GuiTextField(
         4,
         this.inputFont,
         Math.round(this.sideX()) + 8,
         this.hexY() + Math.round((22 - this.font.getFontHeight()) * 0.5F),
         Math.round(this.sideWidth()) - 16,
         14
      );
      this.hexInput.setMaxStringLength(7);
      this.hexInput.setEnableBackgroundDrawing(false);
      this.refreshHex();
      this.hexInput.setFocused(true);
      this.hexInput.setCursorPositionEnd();
   }

   private float pickerX() {
      return this.modalLeft + 17;
   }

   private float pickerY() {
      return this.modalTop + 56;
   }

   private float hueY() {
      return this.pickerY() + 110.0F + 14.0F;
   }

   private float alphaY() {
      return this.hueY() + 22.0F;
   }

   private float barWidth() {
      return this.modalWidth - 34;
   }

   private float sideX() {
      return this.pickerX() + 150.0F + 14.0F;
   }

   private float sideWidth() {
      return this.modalLeft + this.modalWidth - 17 - this.sideX();
   }

   private int hexY() {
      return Math.round(this.pickerY()) + 66;
   }

   private void syncPicker(boolean reset) {
      float[] hsb = Color.RGBtoHSB(this.colorEditing.getRed(), this.colorEditing.getGreen(), this.colorEditing.getBlue(), null);
      if (reset || hsb[1] > 0.001F && hsb[2] > 0.001F) {
         this.pickHue = hsb[0] * 360.0F;
      }

      if (reset || hsb[2] > 0.001F) {
         this.pickSaturation = hsb[1];
      }

      this.pickBrightness = hsb[2];
   }

   private void refreshHex() {
      if (this.hexInput != null && this.colorEditing != null) {
         this.hexInput.setText(String.format(Locale.ROOT, "#%06X", this.colorEditing.getRGB()));
      }
   }

   private void clickPicker(int x, int y) {
      float left = this.pickerX();
      float bar = this.barWidth();
      if (inside(x, y, left - 3.0F, this.pickerY() - 3.0F, 156.0F, 116.0F)) {
         this.colorPart = 1;
      } else if (inside(x, y, left - 3.0F, this.hueY() - 4.0F, bar + 6.0F, 18.0F)) {
         this.colorPart = 2;
      } else if (this.colorEditing.hasAlpha() && inside(x, y, left - 3.0F, this.alphaY() - 4.0F, bar + 6.0F, 18.0F)) {
         this.colorPart = 3;
      } else if (inside(x, y, this.sideX(), this.hexY(), this.sideWidth(), 22.0F)) {
         this.hexInput.setFocused(true);
         this.hexInput.mouseClicked((int)clamp(x, this.hexInput.xPosition, this.hexInput.xPosition + this.hexInput.getWidth() - 1), this.hexInput.yPosition, 0);
         return;
      }

      if (this.colorPart != 0) {
         this.hexInput.setFocused(false);
         this.dragPicker(x, y);
      }
   }

   private void dragPicker(int x, int y) {
      if (this.colorEditing != null) {
         int before = this.colorEditing.getColor();
         float fx = clamp((x - this.pickerX()) / this.barWidth(), 0.0F, 1.0F);
         if (this.colorPart == 1) {
            this.pickSaturation = clamp((x - this.pickerX()) / 150.0F, 0.0F, 1.0F);
            this.pickBrightness = 1.0F - clamp((y - this.pickerY()) / 110.0F, 0.0F, 1.0F);
            this.colorEditing.setFromHSB(this.pickHue, this.pickSaturation, this.pickBrightness);
         } else if (this.colorPart == 2) {
            this.pickHue = fx * 360.0F;
            this.colorEditing.setFromHSB(this.pickHue, this.pickSaturation, this.pickBrightness);
         } else if (this.colorPart == 3) {
            this.colorEditing.setAlpha(Math.round(fx * 255.0F));
         }

         if (this.colorEditing.getColor() != before) {
            this.refreshHex();
            this.changed();
         }
      }
   }

   private void pickerKey(char character, int key) {
      if (key != 28 && key != 156) {
         if (!this.hexInput.isFocused()) {
            this.hexInput.setFocused(true);
         }

         if (this.hexInput.textboxKeyTyped(character, key)) {
            String text = this.hexInput.getText().trim();
            if (text.startsWith("#")) {
               text = text.substring(1);
            }

            if (text.length() == 6) {
               try {
                  int rgb = Integer.parseInt(text, 16);
                  if (rgb == this.colorEditing.getRGB()) {
                     return;
                  }

                  this.colorEditing.setColor(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF);
                  this.syncPicker(false);
                  this.changed();
               } catch (NumberFormatException exception) {
               }
            }
         }
      } else {
         this.closeEditor(true);
      }
   }

   private void drawPicker() {
      ColorSetting color = this.colorEditing;
      float x = this.pickerX();
      float y = this.pickerY();
      float bar = this.barWidth();
      float side = this.sideX();
      float sideWidth = this.sideWidth();
      float hueY = this.hueY();
      float alphaY = this.alphaY();
      int hexY = this.hexY();
      int hue = 0xFF000000 | Color.HSBtoRGB(this.pickHue / 360.0F, 1.0F, 1.0F);
      int checker = GuiBatch.mix(this.settingsColor, this.palette.text, 0.42F);
      this.shapes.begin();
      this.shapes.horizontal(x, y, 150.0F, 110.0F, -1, hue);
      this.shapes.vertical(x, y, 150.0F, 110.0F, 0, -16777216);
      this.shapes.frame(x - 0.5F, y - 0.5F, 151.0F, 111.0F, 1.0F, this.strokeWidth(), this.palette.border, 0);
      float cursorX = x + 150.0F * this.pickSaturation;
      float cursorY = y + 110.0F * (1.0F - this.pickBrightness);
      this.shapes.frame(cursorX - 5.0F, cursorY - 5.0F, 10.0F, 10.0F, 5.0F, this.strokeWidth(), -1879048192, 0);
      this.shapes.frame(cursorX - 4.0F, cursorY - 4.0F, 8.0F, 8.0F, 4.0F, 1.4F, -1, 0);

      for (int i = 0; i < 6; i++) {
         this.shapes
            .horizontal(
               x + bar * i / 6.0F,
               hueY,
               bar / 6.0F,
               10.0F,
               0xFF000000 | Color.HSBtoRGB(i / 6.0F, 1.0F, 1.0F),
               0xFF000000 | Color.HSBtoRGB((i + 1) / 6.0F, 1.0F, 1.0F)
            );
      }

      this.pickerThumb(x + bar * this.pickHue / 360.0F, hueY);
      if (color.hasAlpha()) {
         int rgb = color.getRGB();

         for (float offset = 0.0F; offset < bar; offset += 20.0F) {
            this.shapes.checkerBox(x + offset, alphaY, Math.min(20.0F, bar - offset), 10.0F, checker);
         }

         this.shapes.horizontal(x, alphaY, bar, 10.0F, rgb, 0xFF000000 | rgb);
         this.pickerThumb(x + bar * color.getAlpha() / 255.0F, alphaY);
      }

      this.shapes.frame(side, y, sideWidth, 44.0F, 6.0F, this.strokeWidth(), this.palette.border, this.palette.background);
      this.shapes.checkerBox(side + 1.0F, y + 1.0F, sideWidth - 2.0F, 42.0F, checker);
      this.shapes.box(side + 1.0F, y + 1.0F, (sideWidth - 2.0F) * 0.5F, 42.0F, 0.0F, this.colorOriginal);
      this.shapes.box(side + 1.0F + (sideWidth - 2.0F) * 0.5F, y + 1.0F, (sideWidth - 2.0F) * 0.5F, 42.0F, 0.0F, color.getColor());
      boolean focused = this.hexInput.isFocused();
      this.shapes
         .frame(
            side,
            hexY,
            sideWidth,
            22.0F,
            5.0F,
            this.strokeWidth(),
            GuiBatch.mix(this.edgeColor, this.accentAt(side, hexY, 0.5F), focused ? 0.5F : 0.0F),
            GuiBatch.mix(this.settingsColor, this.palette.raised, 0.65F)
         );
      this.shapes.end();
      this.beginText();
      this.text(this.small, "Hex", side, hexY - 14, this.paint(this.muted));
      if (color.hasAlpha()) {
         this.text(this.small, "Alpha " + Math.round(color.getAlpha() / 2.55F) + "%", side, hexY + 30, this.paint(this.muted));
      }

      this.endText();
      this.hexInput.setTextColor(this.paint(this.palette.text));
      this.hexInput.drawTextBox();
   }

   private void pickerThumb(float x, float y) {
      this.shapes.frame(x - 2.5F, y - 3.5F, 5.0F, 17.0F, 2.5F, this.strokeWidth(), -1879048192, 0);
      this.shapes.box(x - 2.0F, y - 3.0F, 4.0F, 16.0F, 2.0F, -1);
   }

   private void unloadGeometry() {
      float margin = Math.min(24.0F, Math.min(this.width, this.height) * 0.045F);
      float preferred = Gui.centerScale == null ? 1.5F : (float)Gui.centerScale.getInput();
      this.unloadScale = Math.max(0.2F, Math.min(0.53F * preferred, Math.min((this.width - margin) / 756.0F, (this.height - margin) / 452.0F)));
      int pixels = Math.max(1, new ScaledResolution(this.mc).getScaleFactor());
      this.unloadLeft = (float)Math.round((this.width - 756.0F * this.unloadScale) * 0.5F * pixels) / pixels;
      this.unloadTop = (float)Math.round((this.height - 452.0F * this.unloadScale) * 0.5F * pixels) / pixels;
   }

   private void drawUnloadOverlay(int mouseX, int mouseY) {
      this.fonts();
      this.updatePalette();
      this.unloadGeometry();
      float previousScale = activeScale;
      float previousX = activeOffsetX;
      float previousY = activeOffsetY;
      float previousOpacity = this.shapes.opacity();
      setRenderTransform(this.unloadScale, this.unloadLeft, this.unloadTop);
      this.shapes.opacity(1.0F);
      GlStateManager.pushMatrix();
      GlStateManager.translate(this.unloadLeft, this.unloadTop, 0.0F);
      GlStateManager.scale(this.unloadScale, this.unloadScale, 1.0F);

      try {
         this.shapes
            .pixelGrid(
               this.unloadScale * new ScaledResolution(this.mc).getScaleFactor(),
               this.unloadLeft * new ScaledResolution(this.mc).getScaleFactor(),
               this.unloadTop * new ScaledResolution(this.mc).getScaleFactor()
            );
         this.drawUnloadConfirmation((int)((mouseX - this.unloadLeft) / this.unloadScale), (int)((mouseY - this.unloadTop) / this.unloadScale));
      } finally {
         this.endText();
         GlStateManager.popMatrix();
         GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
         this.shapes.pixelGrid(0.0F, 0.0F, 0.0F);
         this.shapes.opacity(previousOpacity);
         setRenderTransform(previousScale, previousX, previousY);
      }
   }

   private void drawUnloadConfirmation(int mx, int my) {
      boolean cancelHover = !this.unloadPending && inside(mx, my, 218.0F, 261.0F, 152.0F, 30.0F);
      boolean confirmHover = !this.unloadPending && inside(mx, my, 386.0F, 261.0F, 152.0F, 30.0F);
      this.shapes.begin();
      if (this.overlayLayout()) {
         this.shapes
            .solid(
               -this.unloadLeft / this.unloadScale,
               -this.unloadTop / this.unloadScale,
               this.width / this.unloadScale,
               this.height / this.unloadScale,
               -1073083376
            );
      } else {
         this.shapes.box(0.0F, 0.0F, 756.0F, 452.0F, 10.0F, -1073083376);
      }

      if (this.effects) {
         this.shapes.shadow(200.0F, 146.0F, 356.0F, 168.0F, 10.0F, 12.0F, -671088640);
      }

      this.shapes.frame(200.0F, 142.0F, 356.0F, 168.0F, 9.0F, this.strokeWidth(), this.palette.border, this.palette.panel);
      this.shapes
         .frame(
            218.0F,
            261.0F,
            152.0F,
            30.0F,
            6.0F,
            this.strokeWidth(),
            !this.unloadConfirmFocused ? this.palette.text : this.palette.border,
            GuiBatch.mix(this.palette.raised, this.palette.border, cancelHover ? 0.45F : 0.0F)
         );
      this.shapes
         .frame(
            386.0F,
            261.0F,
            152.0F,
            30.0F,
            6.0F,
            this.strokeWidth(),
            this.unloadConfirmFocused ? -43691 : this.palette.border,
            GuiBatch.mix(this.palette.raised, -9624275, confirmHover ? 0.75F : 0.35F)
         );
      this.shapes.end();
      this.beginText();
      this.centered(this.title, "Unload", 220.0F, 155.0F, 29.0F, -43691);
      this.centered(this.font, "Are you sure you want to unload the client?", 220.0F, 191.0F, 19.0F, this.palette.text);
      this.centered(this.small, "Minecraft will stay open.", 220.0F, 214.0F, 16.0F, this.muted);
      if (this.unloadError != null) {
         this.centered(this.small, this.unloadError, 220.0F, 233.0F, 16.0F, -43691);
      }

      this.centered(this.font, "Cancel", 294.0F - this.font.getStringWidth("Cancel") * 0.5F, 261.0F, 30.0F, this.palette.text);
      String action = this.unloadPending ? "Unloading..." : "Unload";
      this.centered(this.font, action, 462.0F - this.font.getStringWidth(action) * 0.5F, 261.0F, 30.0F, -43691);
      this.endText();
   }

   private void modal() {
      if (this.editor != null && !(this.editor instanceof ColorComponent)) {
         this.modalHeight = Math.min(286, Math.max(132, (int)Math.ceil(this.editor.getHeightF() * 2.0F) + 74));
         this.modalTop = (452 - this.modalHeight) / 2;
      }

      this.shapes.begin();
      this.shapes.box(0.0F, 0.0F, 756.0F, 452.0F, 10.0F, -1073083376);
      if (this.effects) {
         this.shapes.shadow(this.modalLeft, this.modalTop + 4, this.modalWidth, this.modalHeight, 8.0F, 12.0F, -671088640);
      }

      this.shapes.box(this.modalLeft - 1, this.modalTop - 1, this.modalWidth + 2, this.modalHeight + 2, 9.0F, this.palette.border);
      this.shapes.box(this.modalLeft, this.modalTop, this.modalWidth, this.modalHeight, 8.0F, this.palette.panel);
      this.shapes.box(this.modalLeft + this.modalWidth - 63, this.modalTop + 9, 51.0F, 26.0F, 5.0F, this.palette.raised);
      this.shapes.horizontal(this.modalLeft + 15, this.modalTop + 43, this.modalWidth - 30, 1.0F, this.accent, alpha(this.accentEnd, 40));
      this.shapes.end();
      this.font.drawString(this.editingSetting.getName(), this.modalLeft + 17, this.modalTop + 18, this.paint(this.palette.text));
      this.small.drawString("Done", this.modalLeft + this.modalWidth - 49, this.modalTop + 18, this.paint(this.accent));
      if (this.textEditor != null) {
         this.textEditor.drawTextBox();
      }

      if (this.colorEditing != null) {
         this.drawPicker();
      }
   }

   private void drawEditor(int x, int y) {
      this.positionEditor();
      activeScale = this.editorScale;
      GlStateManager.pushMatrix();
      GlStateManager.scale(this.editorScale, this.editorScale, 1.0F);

      try {
         this.editor.drawScreen((int)(x / this.editorScale), (int)(y / this.editorScale));
         this.editor.render();
      } finally {
         GL11.glDisable(3089);
         GlStateManager.popMatrix();
         activeScale = this.scale;
      }
   }

   private void positionEditor() {
      if (this.editorCategory != null) {
         this.editorScale = this.scale * 2.0F;
         this.editorCategory.x = (this.left + (this.modalLeft + 17) * this.scale) / this.editorScale;
         this.editorCategory.y = (this.top + (this.modalTop + 54) * this.scale) / this.editorScale;
         this.editorCategory.moduleY = this.editorCategory.y;
         this.editorCategory.width = (this.modalWidth - 34) * this.scale / this.editorScale;
      }
   }

   private void closeEditor(boolean commit) {
      if (this.editor != null) {
         this.editor.onGuiClosed();
      }

      if (this.editingText != null && commit) {
         this.editingText.setText(this.textEditor.getText());
         this.editingText.submit();
      }

      if (this.colorEditing != null && !commit) {
         int color = this.colorOriginal;
         this.colorEditing.setColor(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, color >>> 24);
      }

      boolean modified = commit || this.colorEditing != null;
      this.editor = null;
      this.editorCategory = null;
      this.textEditor = null;
      this.editingText = null;
      this.editingSetting = null;
      this.colorEditing = null;
      this.hexInput = null;
      this.colorPart = 0;
      if (modified) {
         this.changed();
      }
   }

   @Override
   public void onGuiClosed() {
      this.sliderEditor = null;
      if (this.breezeActive) {
         this.breeze.onClosed();
      }

      this.unloadConfirmation = this.unloadPending = false;
      if (this.modalOpen()) {
         this.closeEditor(true);
      }

      this.releasePointer();
      this.closing = false;
      Keyboard.enableRepeatEvents(false);
      this.clearOptionView();
      this.saveDueAt = 0L;
      saveProfile();
   }

   @Override
   public boolean doesGuiPauseGame() {
      return false;
   }

   static {
      for (int i = 0; i < CATEGORIES.length; i++) {
         String name = CATEGORIES[i].name();
         CATEGORY_LABELS[i] = Character.toUpperCase(name.charAt(0)) + name.substring(1);
      }

      activeScale = 1.0F;
   }

   private static final class ModuleRow {
      final Module module;
      String label;
      String tooltip;
      String beforeMatch;
      String match;
      String afterMatch;
      float beforeWidth;
      float matchWidth;
      int labelWidth;
      float hover;
      float enabled;
      float pressed;
      long pressedAt;

      ModuleRow(Module module) {
         this.module = module;
         this.enabled = module.isEnabled() ? 1.0F : 0.0F;
      }
   }

   private static final class Row {
      final Setting setting;
      float y;
      float height;
      float targetHeight;
      float fullHeight;
      float hover;
      float enabled;
      float labelInset;
      float labelHeight;
      float controlX;
      float controlWidth;
      float gap;
      float disclosure;
      boolean wanted;
      GroupSetting parent;
      double lastValue = Double.NaN;
      String value;
      String textInput;
      String name;
      String label;
      String number;
      String suffix;
      float numberWidth;
      String[] lines;
      String[] labelLines;
      String[] numberGlyphs;

      Row(Setting setting) {
         this.setting = setting;
         this.enabled = setting instanceof ButtonSetting b && b.isToggled() ? 1 : 0;
         this.disclosure = setting instanceof GroupSetting g && g.isOpened() ? 1 : 0;
      }
   }
}
