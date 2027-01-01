package io.github.raveninjection.client.gui;

import keystrokesmod.utility.font.RavenFontRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.util.ResourceLocation;

final class GuiInputFont extends FontRenderer {
   private RavenFontRenderer renderer;

   GuiInputFont(Minecraft mc, RavenFontRenderer renderer) {
      super(mc.gameSettings, new ResourceLocation("textures/font/ascii.png"), mc.getTextureManager(), false);
      this.setRenderer(renderer);
   }

   void setRenderer(RavenFontRenderer renderer) {
      this.renderer = renderer;
      this.FONT_HEIGHT = renderer.getFontHeight();
   }

   @Override
   public int drawStringWithShadow(String text, float x, float y, int color) {
      this.FONT_HEIGHT = this.renderer.getFontHeight();
      this.renderer.drawString(text, x, y, color, true);
      return Math.round(x) + this.renderer.getStringWidth(text);
   }

   @Override
   public int getStringWidth(String text) {
      return this.renderer.getStringWidth(text);
   }

   @Override
   public String trimStringToWidth(String text, int width, boolean reverse) {
      if (text != null && width > 0) {
         if (this.getStringWidth(text) <= width) {
            return text;
         }

         int low = 0;
         int high = text.codePointCount(0, text.length());

         while (low < high) {
            int count = (low + high + 1) / 2;
            if (this.getStringWidth(slice(text, count, reverse)) <= width) {
               low = count;
            } else {
               high = count - 1;
            }
         }

         return slice(text, low, reverse);
      } else {
         return "";
      }
   }

   private static String slice(String text, int count, boolean reverse) {
      return reverse ? text.substring(text.offsetByCodePoints(text.length(), -count)) : text.substring(0, text.offsetByCodePoints(0, count));
   }
}
