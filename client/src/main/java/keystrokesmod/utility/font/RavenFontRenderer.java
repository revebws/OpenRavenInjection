package keystrokesmod.utility.font;

public interface RavenFontRenderer {
   int drawString(String text, float value, float value2, int index, boolean flag);

   int drawGlyphString(String text, float value, float value2, RavenFontRenderer.GlyphColorProvider glyphColorProvider, boolean flag);

   default int drawString(String text, float x, float y, int color) {
      return this.drawString(text, x, y, color, false);
   }

   default int drawGlyphString(String text, float x, float y, RavenFontRenderer.GlyphColorProvider colorProvider) {
      return this.drawGlyphString(text, x, y, colorProvider, false);
   }

   default int drawStringWithShadow(String text, float x, float y, int color) {
      return this.drawString(text, x, y, color, true);
   }

   int getStringWidth(String text);

   int getFontHeight();

   default int getLineHeight() {
      return this.getFontHeight();
   }

   default int getTextTopOffset() {
      return 0;
   }

   default int getTextBottomOffset() {
      return this.getFontHeight();
   }

   default void destroy() {
   }

   @FunctionalInterface
   interface GlyphColorProvider {
      int colorForGlyph(char character, float value, float value2, Integer integer);
   }
}
