package keystrokesmod.lazify.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import keystrokesmod.lazify.bridge.LazifyPlatform.Component;
import keystrokesmod.lazify.bridge.LazifyPlatform.Identifier;
import keystrokesmod.lazify.bridge.LazifyPlatform.Minecraft;
import keystrokesmod.lazify.bridge.LazifyPlatform.Style;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

public final class LazifyGui {
   private LazifyGui() {
   }

   public static class EditBox {
      private final LazifyGui.Font font;
      private GuiTextField field;
      private Consumer<String> responder;
      private BiFunction<String, Integer, LazifyGui.FormattedCharSequence> formatter;
      private int x;
      private int y;
      private int width;
      private int height;
      private int maximum = 32;
      private int start;

      public EditBox(LazifyGui.Font font, int x, int y, int width, int height, Component title) {
         this.font = font;
         this.x = x;
         this.y = y;
         this.width = width;
         this.height = height;
         this.rebuild();
      }

      private void rebuild() {
         String value = this.field == null ? "" : this.field.getText();
         boolean focused = this.field != null && this.field.isFocused();
         int cursor = this.field == null ? 0 : this.field.getCursorPosition();
         this.field = new GuiTextField(0, this.font.renderer, this.x, this.y, this.width, this.height);
         this.field.setMaxStringLength(this.maximum);
         this.field.setText(value);
         this.field.setCursorPosition(cursor);
         this.field.setFocused(focused);
      }

      public void setMaxLength(int maximum) {
         this.maximum = maximum;
         this.field.setMaxStringLength(maximum);
      }

      public void setValue(String value) {
         this.field.setText(value);
         this.changed();
      }

      public String getValue() {
         return this.field.getText();
      }

      public void setResponder(Consumer<String> responder) {
         this.responder = responder;
      }

      public void setFormatter(BiFunction<String, Integer, LazifyGui.FormattedCharSequence> formatter) {
         this.formatter = formatter;
      }

      public void addFormatter(BiFunction<String, Integer, LazifyGui.FormattedCharSequence> formatter) {
         this.setFormatter(formatter);
      }

      public void setFocused(boolean focused) {
         this.field.setFocused(focused);
      }

      public boolean isFocused() {
         return this.field.isFocused();
      }

      public void setX(int value) {
         if (this.x != value) {
            this.x = value;
            this.rebuild();
         }
      }

      public void setY(int value) {
         if (this.y != value) {
            this.y = value;
            this.rebuild();
         }
      }

      public void setWidth(int value) {
         if (this.width != value) {
            this.width = value;
            this.rebuild();
         }
      }

      private void changed() {
         if (this.responder != null) {
            this.responder.accept(this.field.getText());
         }
      }

      boolean key(LazifyGui.KeyEvent event) {
         String old = this.field.getText();
         boolean handled = this.field.textboxKeyTyped(event.character(), LazifyKeys.toLegacy(event.key()));
         if (!old.equals(this.field.getText())) {
            this.changed();
         }

         return handled;
      }

      boolean click(LazifyGui.MouseButtonEvent event) {
         this.field.mouseClicked((int)event.x(), (int)event.y(), event.button());
         return this.field.isFocused();
      }

      void draw() {
         if (this.formatter == null) {
            this.field.drawTextBox();
         } else {
            LazifyGui.GuiGraphicsExtractor graphics = new LazifyGui.GuiGraphicsExtractor();
            graphics.fill(this.x - 1, this.y - 1, this.x + this.width + 1, this.y + this.height + 1, this.field.isFocused() ? -5592406 : -8947849);
            graphics.fill(this.x, this.y, this.x + this.width, this.y + this.height, -16777216);
            String masked = this.formatter.apply(this.field.getText(), 0).text;
            int cursor = this.field.getCursorPosition();
            this.start = Math.max(0, Math.min(this.start, cursor));

            while (this.start < cursor && this.font.width(masked.substring(this.start, cursor)) > this.width - 10) {
               this.start++;
            }

            String visible = this.font.plainSubstrByWidth(masked.substring(this.start), this.width - 8);
            graphics.text(this.font, visible, this.x + 4, this.y + (this.height - 8) / 2, -2039584, true);
            if (this.field.isFocused() && System.currentTimeMillis() / 300L % 2L == 0L) {
               int cx = this.x + 4 + this.font.width(masked.substring(this.start, Math.min(cursor, masked.length())));
               graphics.fill(cx, this.y + 4, cx + 1, this.y + this.height - 4, -2039584);
            }
         }
      }

      void tick() {
         this.field.updateCursorCounter();
      }
   }

   public static final class Font {
      final FontRenderer renderer;
      public final int lineHeight;

      public Font(FontRenderer renderer) {
         this.renderer = renderer;
         this.lineHeight = renderer == null ? 9 : renderer.FONT_HEIGHT;
      }

      public int width(String text) {
         return this.renderer == null ? text.length() * 6 : this.renderer.getStringWidth(text);
      }

      public String plainSubstrByWidth(String text, int width) {
         return this.renderer != null ? this.renderer.trimStringToWidth(text, width) : text.substring(0, Math.min(text.length(), Math.max(0, width / 6)));
      }
   }

   public static final class FormattedCharSequence {
      private final String text;

      private FormattedCharSequence(String text) {
         this.text = text;
      }

      public static LazifyGui.FormattedCharSequence forward(String text, Style style) {
         return new LazifyGui.FormattedCharSequence(text);
      }
   }

   public static final class GuiGraphicsExtractor {
      private final LazifyGui.Pose pose = new LazifyGui.Pose();

      public int guiWidth() {
         return new ScaledResolution(Minecraft.nativeGame()).getScaledWidth();
      }

      public int guiHeight() {
         return new ScaledResolution(Minecraft.nativeGame()).getScaledHeight();
      }

      public LazifyGui.Pose pose() {
         return this.pose;
      }

      public void fill(int left, int top, int right, int bottom, int color) {
         Gui.drawRect(left, top, right, bottom, color);
      }

      public void text(LazifyGui.Font font, String text, int x, int y, int color, boolean shadow) {
         if (font.renderer != null) {
            font.renderer.drawString(text, x, y, color, shadow);
         }
      }

      public void blit(Identifier texture, int x, int y, int width, int height, float u, float v, float uw, float vh) {
         Minecraft.nativeGame().getTextureManager().bindTexture(texture.nativeLocation);
         GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
         Gui.drawScaledCustomSizeModalRect(x, y, u * 64.0F, v * 64.0F, Math.round(uw * 64.0F), Math.round(vh * 64.0F), width, height, 64.0F, 64.0F);
      }
   }

   public static final class KeyEvent {
      private final int key;
      private final char character;

      public KeyEvent(int key, char character) {
         this.key = key;
         this.character = character;
      }

      public int key() {
         return this.key;
      }

      public char character() {
         return this.character;
      }
   }

   public static final class MouseButtonEvent {
      private final double x;
      private final double y;
      private final int button;

      public MouseButtonEvent(double x, double y, int button) {
         this.x = x;
         this.y = y;
         this.button = button;
      }

      public double x() {
         return this.x;
      }

      public double y() {
         return this.y;
      }

      public int button() {
         return this.button;
      }
   }

   public static final class NativeScreen extends LazifyGui.Screen {
      public final GuiScreen delegate;

      public NativeScreen(GuiScreen delegate) {
         super(Component.literal(""));
         this.delegate = delegate;
      }
   }

   public static final class Pose {
      public void pushMatrix() {
         GlStateManager.pushMatrix();
      }

      public void popMatrix() {
         GlStateManager.popMatrix();
      }

      public void translate(float x, float y) {
         GlStateManager.translate(x, y, 0.0F);
      }

      public void scale(float x, float y) {
         GlStateManager.scale(x, y, 1.0F);
      }
   }

   public static class Screen extends GuiScreen {
      protected LazifyGui.Font font;
      private final List<LazifyGui.EditBox> widgets = new ArrayList<>();
      private int lastMouseX;
      private int lastMouseY;

      public Screen(Component title) {
      }

      protected void init() {
      }

      @Override
      public final void initGui() {
         this.font = new LazifyGui.Font(this.fontRendererObj);
         Keyboard.enableRepeatEvents(true);
         this.init();
      }

      protected void clearWidgets() {
         this.widgets.clear();
      }

      protected <T extends LazifyGui.EditBox> T addRenderableWidget(T widget) {
         this.widgets.add(widget);
         return widget;
      }

      public void tick() {
         for (LazifyGui.EditBox widget : this.widgets) {
            widget.tick();
         }
      }

      @Override
      public final void updateScreen() {
         this.tick();
      }

      public void extractRenderState(LazifyGui.GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partial) {
         for (LazifyGui.EditBox widget : this.widgets) {
            widget.draw();
         }
      }

      @Override
      public final void drawScreen(int mouseX, int mouseY, float partial) {
         this.extractRenderState(new LazifyGui.GuiGraphicsExtractor(), mouseX, mouseY, partial);
      }

      public boolean mouseClicked(LazifyGui.MouseButtonEvent event, boolean doubleClick) {
         boolean handled = false;

         for (LazifyGui.EditBox widget : this.widgets) {
            handled |= widget.click(event);
         }

         return handled;
      }

      @Override
      protected final void mouseClicked(int x, int y, int button) {
         this.lastMouseX = x;
         this.lastMouseY = y;
         this.mouseClicked(new LazifyGui.MouseButtonEvent(x, y, button), false);
      }

      public boolean mouseReleased(LazifyGui.MouseButtonEvent event) {
         return false;
      }

      @Override
      protected final void mouseReleased(int x, int y, int button) {
         this.mouseReleased(new LazifyGui.MouseButtonEvent(x, y, button));
      }

      public boolean mouseDragged(LazifyGui.MouseButtonEvent event, double dx, double dy) {
         return false;
      }

      @Override
      protected final void mouseClickMove(int x, int y, int button, long elapsed) {
         this.mouseDragged(new LazifyGui.MouseButtonEvent(x, y, button), x - this.lastMouseX, y - this.lastMouseY);
         this.lastMouseX = x;
         this.lastMouseY = y;
      }

      public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
         return false;
      }

      @Override
      public final void handleMouseInput() {
         super.handleMouseInput();
         int delta = Mouse.getEventDWheel();
         if (delta != 0) {
            this.mouseScrolled(
               Mouse.getEventX() * this.width / this.mc.displayWidth,
               this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1,
               0.0,
               Integer.signum(delta)
            );
         }
      }

      public boolean keyPressed(LazifyGui.KeyEvent event) {
         if (event.key() == 258 && !this.widgets.isEmpty()) {
            int focused = -1;

            for (int index = 0; index < this.widgets.size(); index++) {
               if (this.widgets.get(index).isFocused()) {
                  focused = index;
               }

               this.widgets.get(index).setFocused(false);
            }

            boolean reverse = Keyboard.isCreated() && (Keyboard.isKeyDown(42) || Keyboard.isKeyDown(54));
            int next = focused < 0 ? (reverse ? this.widgets.size() - 1 : 0) : Math.floorMod(focused + (reverse ? -1 : 1), this.widgets.size());
            this.widgets.get(next).setFocused(true);
            return true;
         } else {
            for (LazifyGui.EditBox widget : this.widgets) {
               if (widget.key(event)) {
                  return true;
               }
            }

            if (event.key() == 256) {
               this.onClose();
               return true;
            } else {
               return false;
            }
         }
      }

      @Override
      protected final void keyTyped(char character, int key) {
         this.keyPressed(new LazifyGui.KeyEvent(key == 0 ? -1 : LazifyKeys.toGlfw(key), character));
      }

      public void onClose() {
         this.mc.displayGuiScreen(null);
      }

      public boolean isPauseScreen() {
         return false;
      }

      @Override
      public final boolean doesGuiPauseGame() {
         return this.isPauseScreen();
      }

      public void removed() {
      }

      @Override
      public void onGuiClosed() {
         try {
            this.removed();
         } finally {
            Keyboard.enableRepeatEvents(false);
         }
      }
   }
}
