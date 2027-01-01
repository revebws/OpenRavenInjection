package keystrokesmod.lazify;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import keystrokesmod.lazify.LegacySettingCatalog.Option;
import keystrokesmod.lazify.LegacySettingCatalog.ValueType;
import keystrokesmod.lazify.bridge.LazifyGui;
import keystrokesmod.lazify.bridge.LazifyPlatform.Component;
import keystrokesmod.lazify.bridge.LazifyPlatform.Minecraft;
import keystrokesmod.lazify.bridge.LazifyPlatform.Style;

final class LazifySettingsScreen extends LazifyGui.Screen {
   private static final String[] SECTIONS = new String[]{"Features", "API"};
   private static final String[] API_KEYS = new String[]{"hypixelApiKey", "bordicApiKey", "urchinApiKey", "seraphApiKey"};
   private static final String[] API_LABELS = new String[]{"Hypixel API key", "Bordic API key", "Urchin API key", "Seraph API key"};
   private static final long AUTOSAVE_DELAY_NANOS = 300000000L;
   private static final int RESIZE_GRIP_SIZE = 8;
   private final LazifyGui.Screen parent;
   private final LazifyConfig config;
   private final List<Option> options;
   private final Map<String, Object> pending = new LinkedHashMap<>();
   private final String[] apiValues = new String[API_KEYS.length];
   private String section = "Features";
   private int scroll;
   private String notice = "";
   private String draggingSetting;
   private int panelX;
   private int panelY;
   private int panelW;
   private int panelH;
   private int contentX;
   private int contentY;
   private int contentW;
   private int contentH;
   private List<Option> visibleOptions = List.of();
   private final List<LazifySettingsScreen.TextFieldLayout> textFieldLayouts = new ArrayList<>();
   private int initializedVisibleRows;
   private boolean autosavePending;
   private long autosaveDeadline;
   private boolean resizing;
   private int resizeStartMouseX;
   private int resizeStartMouseY;
   private int resizeStartWidth;
   private int resizeStartHeight;
   private int resizeStartX;
   private int resizeStartY;
   private boolean draggingWindow;
   private int windowDragStartMouseX;
   private int windowDragStartMouseY;
   private int windowDragStartX;
   private int windowDragStartY;

   LazifySettingsScreen(LazifyGui.Screen parent, LazifyConfig config) {
      super(Component.literal("Lazify Settings"));
      this.parent = parent;
      this.config = config;
      this.options = LegacySettingCatalog.all();

      for (Option option : this.options) {
         this.pending.put(option.key(), this.read(option));
      }

      for (int i = 0; i < API_KEYS.length; i++) {
         this.apiValues[i] = config.getString(API_KEYS[i]);
      }
   }

   @Override
   protected void init() {
      this.clearWidgets();
      this.textFieldLayouts.clear();
      this.panelW = LazifyScreenStyle.windowWidth(this.width, this.config.getInt("clickGuiWidth"));
      this.panelH = LazifyScreenStyle.windowHeight(this.height, this.config.getInt("clickGuiHeight"));
      this.panelX = LazifyScreenStyle.windowPositionX(this.width, this.panelW, this.config.getInt("clickGuiX"));
      this.panelY = LazifyScreenStyle.windowPositionY(this.height, this.panelH, this.config.getInt("clickGuiY"));
      this.updateContentGeometry();
      int visibleRows = Math.max(1, this.contentH / 30);
      this.initializedVisibleRows = visibleRows;
      if (this.section.equals("API")) {
         this.visibleOptions = List.of();
         this.addApiControls(this.contentY);
      } else {
         this.visibleOptions = this.optionsForSection(this.section);

         for (int row = 0; row < visibleRows; row++) {
            int index = this.scroll + row;
            if (index >= this.visibleOptions.size()) {
               break;
            }

            this.addOptionRow(this.visibleOptions.get(index), row, this.contentY);
         }
      }
   }

   private void updateContentGeometry() {
      this.contentX = this.panelX + 70;
      this.contentY = this.panelY + 28;
      this.contentW = this.panelW - 70;
      this.contentH = Math.max(1, this.panelY + this.panelH - 34 - this.contentY);
   }

   private int minimumVisibleRows() {
      return Math.max(1, this.contentH / 30);
   }

   private List<Option> optionsForSection(String selectedSection) {
      return !selectedSection.equals("Features")
         ? List.of()
         : this.options
            .stream()
            .filter(value -> !LegacySettingCatalog.display(value) && !value.section().equals("Interface") && !value.section().equals("API keys"))
            .toList();
   }

   private void addOptionRow(Option option, int row, int top) {
      if (option.type() == ValueType.TEXT) {
         int x = this.contentX + 12;
         int y = top + row * 30;
         int labelWidth = Math.min(160, Math.max(90, this.contentW / 3));
         int fieldX = x + labelWidth + 10;
         int fieldWidth = Math.max(80, this.panelX + this.panelW - 12 - fieldX);
         LazifyGui.EditBox field = new LazifyGui.EditBox(this.font, fieldX, y, fieldWidth, 20, Component.literal(option.label()));
         field.setMaxLength(512);
         Object value = this.pending.get(option.key());
         field.setValue(value == null ? "" : value.toString());
         field.setResponder(text -> this.setPending(option.key(), text));
         this.addRenderableWidget(field);
         this.textFieldLayouts.add(new LazifySettingsScreen.TextFieldLayout(field, row, false));
      }
   }

   private void addApiControls(int top) {
      int rowHeight = 34;
      int x = this.contentX + 12;
      int labelWidth = Math.min(140, Math.max(100, this.contentW / 3));
      int fieldX = x + labelWidth + 10;
      int fieldWidth = Math.max(80, this.panelX + this.panelW - 12 - fieldX);

      for (int i = 0; i < API_KEYS.length; i++) {
         int index = i;
         int y = top + i * rowHeight;
         LazifyGui.EditBox field = new LazifyGui.EditBox(this.font, fieldX, y, fieldWidth, 20, Component.literal(API_LABELS[i]));
         field.setMaxLength(256);
         field.setValue(this.apiValues[i] == null ? "" : this.apiValues[i]);
         field.addFormatter((value, firstCharacterIndex) -> LazifyGui.FormattedCharSequence.forward("•".repeat(value.length()), Style.EMPTY));
         field.setResponder(text -> this.setApiValue(index, text));
         this.addRenderableWidget(field);
         this.textFieldLayouts.add(new LazifySettingsScreen.TextFieldLayout(field, i, true));
      }

      this.notice = "API key contents are masked while editing.";
   }

   private void updateTextFieldLayouts() {
      for (LazifySettingsScreen.TextFieldLayout layout : this.textFieldLayouts) {
         int labelWidth = layout.api() ? Math.min(140, Math.max(100, this.contentW / 3)) : Math.min(160, Math.max(90, this.contentW / 3));
         int x = this.contentX + 12 + labelWidth + 10;
         int y = this.contentY + layout.row() * (layout.api() ? 34 : 30);
         int fieldWidth = Math.max(80, this.panelX + this.panelW - 12 - x);
         layout.field().setX(x);
         layout.field().setY(y);
         layout.field().setWidth(fieldWidth);
      }
   }

   private Object read(Option option) {
      return switch (option.type()) {
         case BOOLEAN -> this.config.getBoolean(option.key());
         case INTEGER -> this.config.getInt(option.key());
         case DECIMAL -> this.config.getDouble(option.key());
         case TEXT -> this.config.getString(option.key());
      };
   }

   private void changeScroll(int delta) {
      int count = this.section.equals("API") ? 0 : this.visibleOptions.size();
      int visible = Math.max(1, this.contentH / 30);
      this.scroll = Math.max(0, Math.min(Math.max(0, count - visible), this.scroll + delta));
      this.init();
   }

   private void setPending(String key, Object value) {
      Option option = LegacySettingCatalog.option(key);
      if (option != null) {
         this.pending.put(key, value);
         switch (option.type()) {
            case BOOLEAN:
               this.config.setBoolean(key, (Boolean)value);
               break;
            case INTEGER:
               this.config.setInt(key, ((Number)value).intValue());
               break;
            case DECIMAL:
               this.config.setDouble(key, ((Number)value).doubleValue());
               break;
            case TEXT:
               this.config.setString(key, value.toString());
         }

         this.scheduleAutosave();
      }
   }

   private void setApiValue(int index, String value) {
      this.apiValues[index] = value;
      this.config.setString(API_KEYS[index], value);
      this.scheduleAutosave();
   }

   private void scheduleAutosave() {
      this.autosavePending = true;
      this.autosaveDeadline = System.nanoTime() + 300000000L;
      this.notice = "Saving...";
   }

   private void save() {
      for (Option option : this.options) {
         if (!option.key().toLowerCase(Locale.ROOT).contains("apikey")) {
            Object value = this.pending.get(option.key());
            if (value != null) {
               switch (option.type()) {
                  case BOOLEAN:
                     this.config.setBoolean(option.key(), (Boolean)value);
                     break;
                  case INTEGER:
                     this.config.setInt(option.key(), ((Number)value).intValue());
                     break;
                  case DECIMAL:
                     this.config.setDouble(option.key(), ((Number)value).doubleValue());
                     break;
                  case TEXT:
                     this.config.setString(option.key(), value.toString());
               }
            }
         }
      }

      for (int i = 0; i < API_KEYS.length; i++) {
         this.config.setString(API_KEYS[i], this.apiValues[i] == null ? "" : this.apiValues[i]);
      }

      this.config.save();
      this.autosavePending = false;
      this.notice = "Settings saved to " + this.config.file().getFileName();
   }

   private void flushAutosave() {
      if (this.autosavePending) {
         this.config.save();
         this.autosavePending = false;
         this.notice = "Settings saved to " + this.config.file().getFileName();
      }
   }

   void reloadPending() {
      this.pending.clear();

      for (Option option : this.options) {
         this.pending.put(option.key(), this.read(option));
      }

      for (int i = 0; i < API_KEYS.length; i++) {
         this.apiValues[i] = this.config.getString(API_KEYS[i]);
      }

      this.autosavePending = false;
      this.init();
   }

   @Override
   public void tick() {
      super.tick();
      if (this.autosavePending && System.nanoTime() - this.autosaveDeadline >= 0L) {
         this.flushAutosave();
      }
   }

   @Override
   public void extractRenderState(LazifyGui.GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
      LazifyScreenStyle.drawWindow(graphics, this.font, this.panelX, this.panelY, this.panelW, this.panelH, this.section);
      this.drawContentBackgrounds(graphics, mouseX, mouseY);
      super.extractRenderState(graphics, mouseX, mouseY, partialTick);
      this.drawSidebar(graphics, mouseX, mouseY);
      this.drawContent(graphics, mouseX, mouseY);
      this.drawFooter(graphics, mouseX, mouseY);
      this.drawResizeGrip(graphics, mouseX, mouseY);
   }

   private int footerY() {
      return this.panelY + this.panelH - 25;
   }

   private int doneButtonX() {
      return this.panelX + this.panelW - 48;
   }

   private int saveButtonX() {
      return this.doneButtonX() - 4 - 88;
   }

   private void drawContentBackgrounds(LazifyGui.GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
      int bodyBottom = this.panelY + this.panelH - 34;
      int rowHeight = this.section.equals("API") ? 34 : 30;
      int rows = this.section.equals("API") ? API_KEYS.length : this.visibleOptions.size();
      int start = this.section.equals("API") ? 0 : this.scroll;
      int visible = Math.max(0, (bodyBottom - this.contentY) / rowHeight);

      for (int row = 0; row < visible && start + row < rows; row++) {
         int y = this.contentY + row * rowHeight;
         int fill = row % 2 == 1 ? 150994943 : 0;
         if (LazifyScreenStyle.contains(mouseX, mouseY, this.contentX + 8, y, this.panelX + this.panelW - this.contentX - 16, rowHeight)) {
            fill = 419430399;
         }

         if (fill != 0) {
            graphics.fill(this.contentX + 8, y, this.panelX + this.panelW - 8, y + rowHeight, fill);
         }
      }

      graphics.fill(this.contentX, bodyBottom, this.panelX + this.panelW, bodyBottom + 1, -14540237);
   }

   private void drawSidebar(LazifyGui.GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
      for (int i = 0; i < SECTIONS.length; i++) {
         int y = this.panelY + 28 + i * 20;
         LazifyScreenStyle.drawTab(
            graphics,
            this.font,
            this.panelX,
            y,
            69,
            20,
            SECTIONS[i],
            this.section.equals(SECTIONS[i]),
            LazifyScreenStyle.contains(mouseX, mouseY, this.panelX, y, 69, 20)
         );
      }
   }

   private void drawContent(LazifyGui.GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
      if (this.section.equals("API")) {
         this.drawApiLabels(graphics);
      } else {
         for (int row = 0; row < Math.max(0, this.contentH / 30); row++) {
            int index = this.scroll + row;
            if (index >= this.visibleOptions.size()) {
               break;
            }

            this.drawOption(graphics, this.visibleOptions.get(index), this.contentY + row * 30);
         }
      }

      this.drawScrollbar(graphics);
   }

   private void drawApiLabels(LazifyGui.GuiGraphicsExtractor graphics) {
      for (int row = 0; row < API_KEYS.length; row++) {
         graphics.text(this.font, API_LABELS[row], this.contentX + 12, this.contentY + row * 34 + 6, -2039584, false);
      }
   }

   private void drawOption(LazifyGui.GuiGraphicsExtractor graphics, Option option, int y) {
      String key = option.key();
      int right = this.panelX + this.panelW - 12;
      int labelX = this.contentX + 12;
      int labelWidth = option.type() == ValueType.TEXT
         ? Math.min(160, Math.max(90, this.contentW / 3)) + 4
         : Math.max(40, right - (option.type() == ValueType.BOOLEAN ? 28 : 142) - labelX - 6);
      graphics.text(this.font, this.ellipsize(option.label(), labelWidth), labelX, y + 5, -2039584, false);
      graphics.text(this.font, this.ellipsize(option.description(), labelWidth), labelX, y + 17, -9408384, false);
      Object value = this.pending.get(key);
      if (option.type() == ValueType.BOOLEAN) {
         this.drawToggle(graphics, right - 20, y + 10, Boolean.TRUE.equals(value));
      } else if (option.type() == ValueType.INTEGER || option.type() == ValueType.DECIMAL) {
         this.drawSlider(graphics, option, value, right - 80, y + 12);
      }
   }

   private void drawValue(LazifyGui.GuiGraphicsExtractor graphics, String value, int right, int y) {
      String label = this.ellipsize(value, 150);
      graphics.text(this.font, label, right - this.font.width(label), y + 10, -2039584, false);
   }

   private void drawToggle(LazifyGui.GuiGraphicsExtractor graphics, int x, int y, boolean on) {
      graphics.fill(x, y, x + 20, y + 10, on ? -12877066 : -12961206);
      int knobX = on ? x + 11 : x + 1;
      graphics.fill(knobX, y + 1, knobX + 8, y + 9, -2039584);
   }

   private void drawSlider(LazifyGui.GuiGraphicsExtractor graphics, Option option, Object value, int x, int y) {
      double number = value instanceof Number numeric ? numeric.doubleValue() : option.min();
      double range = option.max() - option.min();
      float position = range <= 0.0 ? 0.0F : (float)((number - option.min()) / range);
      position = Math.max(0.0F, Math.min(1.0F, position));
      graphics.fill(x, y, x + 80, y + 6, -14342859);
      int fill = Math.round(80.0F * position);
      if (fill > 0) {
         graphics.fill(x, y, x + fill, y + 6, this.draggingSetting != null && this.draggingSetting.equals(option.key()) ? -12877066 : -14796193);
      }

      int knob = Math.min(x + 78, Math.max(x, x + fill));
      graphics.fill(knob - 1, y - 1, knob + 3, y + 7, -2039584);
      String text = value instanceof Number numeric && option.type() == ValueType.DECIMAL
         ? String.format(Locale.ROOT, "%.2f", numeric.doubleValue())
         : String.valueOf(value);
      text = this.ellipsize(text, 50);
      graphics.text(this.font, text, x - 8 - this.font.width(text), y - 1, -7303008, false);
   }

   private void drawScrollbar(LazifyGui.GuiGraphicsExtractor graphics) {
      int count = this.section.equals("API") ? 0 : this.visibleOptions.size();
      int rowHeight = 30;
      int totalHeight = count * rowHeight;
      if (totalHeight > this.contentH) {
         int thumbHeight = Math.max(10, this.contentH * this.contentH / totalHeight);
         int maxScroll = Math.max(1, count - Math.max(1, this.contentH / rowHeight));
         int thumbY = this.contentY + (int)((double)this.scroll / maxScroll * (this.contentH - thumbHeight));
         graphics.fill(this.panelX + this.panelW - 3, thumbY, this.panelX + this.panelW - 1, thumbY + thumbHeight, 1090519039);
      }
   }

   private void drawFooter(LazifyGui.GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
      int y = this.footerY();
      if (!this.notice.isEmpty()) {
         graphics.text(this.font, this.ellipsize(this.notice, Math.max(30, this.saveButtonX() - this.contentX - 16)), this.contentX + 8, y + 5, -9408384, false);
      }

      LazifyScreenStyle.drawButton(graphics, this.font, this.saveButtonX(), y, 88, 18, "Save & Apply", mouseX, mouseY, true);
      LazifyScreenStyle.drawButton(graphics, this.font, this.doneButtonX(), y, 40, 18, "Done", mouseX, mouseY, true);
   }

   private void drawResizeGrip(LazifyGui.GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
      int x = this.panelX + this.panelW - 8;
      int y = this.panelY + this.panelH - 8;
      int color = LazifyScreenStyle.contains(mouseX, mouseY, x, y, 8, 8) ? -12877066 : -14540237;

      for (int offset = 0; offset < 5; offset++) {
         graphics.fill(x + 8 - 1 - offset, y + 8 - 1 - offset, x + 8 - offset, y + 8 - offset, color);
      }
   }

   private String ellipsize(String value, int maxWidth) {
      if (value != null && this.font.width(value) > maxWidth) {
         String suffix = "...";
         int end = value.length();

         while (end > 0 && this.font.width(value.substring(0, end) + suffix) > maxWidth) {
            end--;
         }

         return end == 0 ? "" : value.substring(0, end) + suffix;
      } else {
         return value == null ? "" : value;
      }
   }

   private void setSlider(Option option, double mouseX) {
      int sliderX = this.panelX + this.panelW - 12 - 80;
      double ratio = Math.max(0.0, Math.min(1.0, (mouseX - sliderX) / 80.0));
      double value = option.min() + ratio * (option.max() - option.min());
      if (option.type() == ValueType.INTEGER) {
         this.setPending(option.key(), (int)Math.round(value));
      } else {
         this.setPending(option.key(), Math.max(option.min(), Math.min(option.max(), Math.round(value * 100.0) / 100.0)));
      }
   }

   @Override
   public boolean mouseClicked(LazifyGui.MouseButtonEvent event, boolean doubleClick) {
      if (event.button() != 0) {
         return super.mouseClicked(event, doubleClick);
      }

      double mouseX = event.x();
      double mouseY = event.y();
      if (LazifyScreenStyle.contains(mouseX, mouseY, this.panelX, this.panelY, this.panelW, 24)) {
         this.draggingWindow = true;
         this.windowDragStartMouseX = (int)Math.round(mouseX);
         this.windowDragStartMouseY = (int)Math.round(mouseY);
         this.windowDragStartX = this.panelX;
         this.windowDragStartY = this.panelY;
         return true;
      }

      int gripX = this.panelX + this.panelW - 8;
      int gripY = this.panelY + this.panelH - 8;
      if (LazifyScreenStyle.contains(mouseX, mouseY, gripX, gripY, 8, 8)) {
         this.resizing = true;
         this.resizeStartMouseX = (int)Math.round(mouseX);
         this.resizeStartMouseY = (int)Math.round(mouseY);
         this.resizeStartWidth = this.panelW;
         this.resizeStartHeight = this.panelH;
         this.resizeStartX = this.panelX;
         this.resizeStartY = this.panelY;
         return true;
      }

      for (int i = 0; i < SECTIONS.length; i++) {
         int y = this.panelY + 28 + i * 20;
         if (LazifyScreenStyle.contains(mouseX, mouseY, this.panelX, y, 69, 20)) {
            this.section = SECTIONS[i];
            this.scroll = 0;
            this.init();
            return true;
         }
      }

      int footerY = this.footerY();
      if (LazifyScreenStyle.contains(mouseX, mouseY, this.doneButtonX(), footerY, 40, 18)) {
         this.onClose();
         return true;
      }

      if (LazifyScreenStyle.contains(mouseX, mouseY, this.saveButtonX(), footerY, 88, 18)) {
         this.save();
         return true;
      }

      if (mouseY >= this.contentY && mouseY < this.panelY + this.panelH - 34 && !this.section.equals("API")) {
         int row = (int)((mouseY - this.contentY) / 30.0) + this.scroll;
         if (row >= 0 && row < this.visibleOptions.size() && this.clickOption(this.visibleOptions.get(row), mouseX)) {
            this.flushAutosave();
            return true;
         }
      }

      return super.mouseClicked(event, doubleClick);
   }

   private boolean clickOption(Option option, double mouseX) {
      int right = this.panelX + this.panelW - 12;
      String key = option.key();
      if (option.type() == ValueType.BOOLEAN && mouseX >= right - 28) {
         this.setPending(key, !Boolean.TRUE.equals(this.pending.get(key)));
         return true;
      }

      if (option.type() != ValueType.INTEGER && option.type() != ValueType.DECIMAL) {
         return false;
      }

      if (mouseX < right - 142) {
         return false;
      }

      this.setSlider(option, mouseX);
      this.draggingSetting = key;
      return true;
   }

   private void resizeWindow(double mouseX, double mouseY) {
      int maximumWidth = Math.max(180, this.width - this.resizeStartX - 20);
      int maximumHeight = Math.max(140, this.height - this.resizeStartY - 20);
      int minimumWidth = Math.min(300, maximumWidth);
      int minimumHeight = Math.min(220, maximumHeight);
      int newWidth = Math.max(minimumWidth, Math.min(maximumWidth, this.resizeStartWidth + (int)Math.round(mouseX - this.resizeStartMouseX)));
      int newHeight = Math.max(minimumHeight, Math.min(maximumHeight, this.resizeStartHeight + (int)Math.round(mouseY - this.resizeStartMouseY)));
      if (newWidth != this.panelW || newHeight != this.panelH) {
         this.panelW = newWidth;
         this.panelH = newHeight;
         this.panelX = this.resizeStartX;
         this.panelY = this.resizeStartY;
         this.updateContentGeometry();
         this.setPending("clickGuiWidth", this.panelW);
         this.setPending("clickGuiHeight", this.panelH);
         if (this.minimumVisibleRows() != this.initializedVisibleRows) {
            int left = this.panelX;
            int top = this.panelY;
            this.init();
            this.panelX = left;
            this.panelY = top;
            this.updateContentGeometry();
         }

         this.updateTextFieldLayouts();
      }
   }

   private void moveWindow(double mouseX, double mouseY) {
      int deltaX = (int)Math.round(mouseX - this.windowDragStartMouseX);
      int deltaY = (int)Math.round(mouseY - this.windowDragStartMouseY);
      if (deltaX != 0 || deltaY != 0) {
         int maximumX = Math.max(0, this.width - this.panelW);
         int maximumY = Math.max(0, this.height - this.panelH);
         this.panelX = Math.max(0, Math.min(maximumX, this.windowDragStartX + deltaX));
         this.panelY = Math.max(0, Math.min(maximumY, this.windowDragStartY + deltaY));
         this.updateContentGeometry();
         this.setPending("clickGuiX", this.panelX);
         this.setPending("clickGuiY", this.panelY);
         this.updateTextFieldLayouts();
      }
   }

   @Override
   public boolean mouseDragged(LazifyGui.MouseButtonEvent event, double dragX, double dragY) {
      if (this.draggingWindow && event.button() == 0) {
         this.moveWindow(event.x(), event.y());
         return true;
      }

      if (this.resizing && event.button() == 0) {
         this.resizeWindow(event.x(), event.y());
         return true;
      }

      if (this.draggingSetting != null && event.button() == 0) {
         Option option = LegacySettingCatalog.option(this.draggingSetting);
         if (option != null) {
            this.setSlider(option, event.x());
         }

         return true;
      } else {
         return super.mouseDragged(event, dragX, dragY);
      }
   }

   @Override
   public boolean mouseReleased(LazifyGui.MouseButtonEvent event) {
      if (event.button() == 0 && this.draggingWindow) {
         this.draggingWindow = false;
         this.flushAutosave();
         return true;
      } else if (event.button() == 0 && this.resizing) {
         this.resizing = false;
         this.flushAutosave();
         return true;
      } else if (event.button() == 0 && this.draggingSetting != null) {
         this.draggingSetting = null;
         this.flushAutosave();
         return true;
      } else {
         return super.mouseReleased(event);
      }
   }

   @Override
   public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
      if (verticalAmount == 0.0) {
         return false;
      }

      this.changeScroll(verticalAmount > 0.0 ? -1 : 1);
      return true;
   }

   @Override
   public void onClose() {
      if (this.autosavePending) {
         this.save();
      }

      Minecraft.getInstance().setScreenAndShow(this.parent);
   }

   @Override
   public void removed() {
      if (this.autosavePending) {
         this.save();
      }
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   private record TextFieldLayout(LazifyGui.EditBox field, int row, boolean api) {
   }
}
