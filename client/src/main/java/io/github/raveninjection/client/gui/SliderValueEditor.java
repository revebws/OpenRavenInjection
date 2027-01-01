package io.github.raveninjection.client.gui;

import io.github.raveninjection.client.render.GuiBatch;
import java.math.BigDecimal;
import java.util.function.DoubleConsumer;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.font.RavenFontRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;

final class SliderValueEditor {
   private final SliderSetting setting;
   private final DoubleConsumer apply;
   private final GuiBatch shapes = new GuiBatch();
   private final GuiInputFont inputFont;
   private GuiTextField input;
   private int inputWidth = 40;
   private int inputHeight;
   private String error;
   private float scale = 1.0F;
   private float left;
   private float top;
   private int width;
   private int height;
   private boolean closed;
   private boolean anchored;

   SliderValueEditor(Minecraft mc, SliderSetting setting, DoubleConsumer apply) {
      this.setting = setting;
      this.apply = apply;
      this.inputFont = new GuiInputFont(mc, Gui.getClickGuiSettingFontRenderer());
      this.inputHeight = this.inputFont.FONT_HEIGHT;
      this.createInput();
      this.input.setText(number(setting.getInput()));
      this.input.setCursorPositionEnd();
      this.input.setSelectionPos(0);
   }

   private void createInput() {
      this.input = new GuiTextField(5, this.inputFont, 3, 1, this.inputWidth, this.inputHeight);
      this.input.setEnableBackgroundDrawing(false);
      this.input.setMaxStringLength(64);
      this.input.setFocused(true);
      this.input.setCanLoseFocus(false);
   }

   private static String number(double value) {
      return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
   }

   boolean edits(SliderSetting candidate) {
      return !this.closed && this.setting == candidate;
   }

   void beginFrame() {
      this.anchored = false;
   }

   void anchor(float right, float center, float availableWidth, float textScale, float renderScale, float offsetX, float offsetY) {
      this.inputFont.setRenderer(Gui.getClickGuiSettingFontRenderer());
      this.scale = renderScale * textScale;
      this.width = Math.max(24, (int)(availableWidth / textScale));
      this.height = this.inputFont.FONT_HEIGHT + 2;
      this.left = offsetX + right * renderScale - this.width * this.scale;
      this.top = offsetY + center * renderScale - this.height * this.scale * 0.5F;
      if (this.inputWidth != this.width - 6 || this.inputHeight != this.inputFont.FONT_HEIGHT) {
         String text = this.input.getText();
         int cursor = this.input.getCursorPosition();
         int selection = this.input.getSelectionEnd();
         this.inputWidth = this.width - 6;
         this.inputHeight = this.inputFont.FONT_HEIGHT;
         this.createInput();
         this.input.setText(text);
         this.input.setCursorPosition(cursor);
         this.input.setSelectionPos(selection);
      }

      this.anchored = true;
   }

   void draw(int screenWidth, int screenHeight) {
      if (!this.anchored) {
         this.closed = true;
      } else {
         GuiTheme palette = Theme.selected().palette();
         RavenFontRenderer font = Gui.getClickGuiSettingFontRenderer();
         this.inputFont.setRenderer(font);
         float previousScale = (float)ClientScreen.getActiveRenderScale();
         float previousX = ClientScreen.getActiveRenderOffsetX();
         float previousY = ClientScreen.getActiveRenderOffsetY();
         ClientScreen.setRenderTransform(this.scale, this.left, this.top);
         GlStateManager.pushMatrix();
         GlStateManager.translate(this.left, this.top, 0.0F);
         GlStateManager.scale(this.scale, this.scale, 1.0F);

         try {
            this.shapes.begin();
            this.shapes
               .frame(
                  -1.0F,
                  -1.0F,
                  this.width + 2,
                  this.height + 2,
                  2.0F,
                  1.0F,
                  this.error == null ? Theme.selected().firstColor() | 0xFF000000 : -43691,
                  palette.panel
               );
            this.shapes.end();
            this.input.setTextColor(palette.text);
            this.input.drawTextBox();
            if (this.error != null) {
               int errorWidth = font.getStringWidth(this.error) + 8;
               float x = Math.max(-this.left / this.scale, Math.min(this.width - errorWidth, (screenWidth - this.left) / this.scale - errorWidth));
               float y = this.top + (this.height * 2 + 6) * this.scale < screenHeight ? this.height + 4 : -this.height - 4;
               this.shapes.begin();
               this.shapes.frame(x, y, errorWidth, this.height + 2, 2.0F, 1.0F, -43691, palette.panel);
               this.shapes.end();
               font.drawString(this.error, x + 4.0F, y + 2.0F, -43691);
            }
         } finally {
            GlStateManager.popMatrix();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            ClientScreen.setRenderTransform(previousScale, previousX, previousY);
         }
      }
   }

   private static boolean inside(int x, int y, int left, int top, int width, int height) {
      return x >= left && x < left + width && y >= top && y < top + height;
   }

   void click(int mouseX, int mouseY, int button) {
      int x = (int)((mouseX - this.left) / this.scale);
      int y = (int)((mouseY - this.top) / this.scale);
      if (this.anchored && inside(x, y, -2, -2, this.width + 4, this.height + 4)) {
         this.input.mouseClicked(x, y, button);
      } else {
         this.closed = true;
      }
   }

   void key(char character, int key) {
      if (key == 1) {
         this.closed = true;
      } else if (key == 28 || key == 156) {
         this.submit();
      } else if (this.input.textboxKeyTyped(character, key)) {
         this.error = null;
      }
   }

   private void submit() {
      double value;
      try {
         value = Double.parseDouble(this.input.getText().trim());
      } catch (NumberFormatException invalid) {
         this.error = "Enter a number.";
         return;
      }

      if (Double.isFinite(value) && (!(value < this.setting.getMin()) && !(value > this.setting.getMax()) || this.setting.canBeDisabled && value == -1.0)) {
         this.apply.accept(value);
         this.closed = true;
      } else {
         this.error = "Allowed: " + number(this.setting.getMin()) + " - " + number(this.setting.getMax());
      }
   }

   void tick() {
      this.input.updateCursorCounter();
   }

   boolean isClosed() {
      return this.closed;
   }
}
