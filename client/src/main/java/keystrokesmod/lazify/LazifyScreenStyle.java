package keystrokesmod.lazify;

import keystrokesmod.lazify.bridge.LazifyGui.Font;
import keystrokesmod.lazify.bridge.LazifyGui.GuiGraphicsExtractor;

final class LazifyScreenStyle {
   static final int WINDOW = -267119584;
   static final int SIDEBAR = -267382760;
   static final int HEADER = -266856408;
   static final int ACCENT = -12877066;
   static final int ACCENT_DIM = -14796193;
   static final int TEXT = -2039584;
   static final int TEXT_DIM = -9408384;
   static final int DIVIDER = -14540237;

   private LazifyScreenStyle() {
   }

   static int windowWidth(int screenWidth, int preferredWidth) {
      int maximum = Math.max(180, screenWidth - 40);
      int minimum = Math.min(300, maximum);
      return Math.max(minimum, Math.min(maximum, preferredWidth));
   }

   static int windowHeight(int screenHeight, int preferredHeight) {
      int maximum = Math.max(140, screenHeight - 30);
      int minimum = Math.min(220, maximum);
      return Math.max(minimum, Math.min(maximum, preferredHeight));
   }

   static int windowPositionX(int screenWidth, int windowWidth, int preferredX) {
      int maximum = Math.max(0, screenWidth - windowWidth);
      return preferredX < 0 ? maximum / 2 : Math.max(0, Math.min(maximum, preferredX));
   }

   static int windowPositionY(int screenHeight, int windowHeight, int preferredY) {
      int maximum = Math.max(0, screenHeight - windowHeight);
      return preferredY < 0 ? maximum / 2 : Math.max(0, Math.min(maximum, preferredY));
   }

   static void drawWindow(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int height, String title) {
      graphics.fill(x, y, x + width, y + height, -267119584);
      graphics.fill(x, y, x + 70, y + height, -267382760);
      graphics.fill(x + 69, y, x + 70, y + height, -14540237);
      graphics.fill(x + 70, y, x + width, y + 24, -266856408);
      graphics.fill(x + 70, y + 23, x + width, y + 24, -14540237);
      graphics.fill(x, y, x + width, y + 1, -12877066);
      graphics.fill(x, y + height - 1, x + width, y + height, -14540237);
      graphics.fill(x, y, x + 1, y + height, -14540237);
      graphics.fill(x + width - 1, y, x + width, y + height, -14540237);
      graphics.text(font, "§bLazify", x + 8, y + 8, -1, true);
      graphics.text(font, title, x + 80, y + 8, -2039584, false);
   }

   static void drawDialog(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int height, String title) {
      graphics.fill(x, y, x + width, y + height, -267119584);
      graphics.fill(x, y, x + width, y + 24, -266856408);
      graphics.fill(x, y + 23, x + width, y + 24, -14540237);
      graphics.fill(x, y, x + width, y + 1, -12877066);
      graphics.fill(x, y + height - 1, x + width, y + height, -14540237);
      graphics.fill(x, y, x + 1, y + height, -14540237);
      graphics.fill(x + width - 1, y, x + width, y + height, -14540237);
      graphics.text(font, "§bLazify", x + 8, y + 8, -1, true);
      graphics.text(font, title, x + 80, y + 8, -2039584, false);
   }

   static void drawTab(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int height, String label, boolean selected, boolean hovered) {
      if (selected || hovered) {
         graphics.fill(x, y, x + width, y + height, 369098751);
      }

      if (selected) {
         graphics.fill(x, y + 2, x + 2, y + height - 2, -12877066);
      }

      graphics.text(font, label, x + 10, y + (height - font.lineHeight) / 2, selected ? -1 : (hovered ? -4473908 : -9408384), false);
   }

   static void drawButton(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int height, String label, int mouseX, int mouseY, boolean active) {
      boolean hovered = active && contains(mouseX, mouseY, x, y, width, height);
      int fill = !active ? -1609033700 : (hovered ? -802210488 : -1340333527);
      graphics.fill(x, y, x + width, y + height, fill);
      graphics.fill(x, y, x + width, y + 1, hovered ? -12877066 : -14540237);
      graphics.fill(x, y + height - 1, x + width, y + height, -14540237);
      graphics.fill(x, y, x + 1, y + height, -14540237);
      graphics.fill(x + width - 1, y, x + width, y + height, -14540237);
      int textWidth = font.width(label);
      graphics.text(font, label, x + Math.max(2, (width - textWidth) / 2), y + (height - font.lineHeight) / 2, active ? -2039584 : -9408384, false);
   }

   static void drawTextCentered(GuiGraphicsExtractor graphics, Font font, String text, int centerX, int y, int color, boolean shadow) {
      graphics.text(font, text, centerX - font.width(text) / 2, y, color, shadow);
   }

   static boolean contains(double mouseX, double mouseY, int x, int y, int width, int height) {
      return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
   }
}
