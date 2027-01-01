package io.github.raveninjection.client.render;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.other.NameHider;
import keystrokesmod.utility.font.RavenFontRenderer;
import keystrokesmod.utility.font.RavenFontRenderer.GlyphColorProvider;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;

public class AtlasText implements RavenFontRenderer {
   private static final int WIDTH = 1024;
   private static final int HEIGHT = 512;
   private static final int BASE_SIZE = 32;
   private static final int PADDING = 3;
   private static final String COLORS = "0123456789abcdef";
   private static final Map<String, AtlasText.Atlas> ATLASES = new ConcurrentHashMap<>();
   private final AtlasText.Atlas atlas;
   private final String atlasKey;
   private final float scale;
   private final float size;
   private final boolean fontChanger;
   private final Map<String, Integer> widths = new LinkedHashMap<>(128, 0.75F, true);
   private boolean destroyed;

   public AtlasText(Font font, boolean antialias) {
      this(font, antialias, false);
   }

   public AtlasText(Font font, boolean antialias, boolean fontChanger) {
      this(font, antialias, fontChanger, 0.0F);
   }

   public AtlasText(Font font, float effectiveDensity) {
      this(font, true, true, effectiveDensity);
   }

   private AtlasText(Font font, boolean antialias, boolean fontChanger, float effectiveDensity) {
      this.fontChanger = fontChanger;
      this.size = font.getSize2D();
      float rasterSize;
      if (!fontChanger) {
         rasterSize = 32.0F;
      } else if (effectiveDensity > 0.0F) {
         rasterSize = Math.min(128.0F, this.size * Math.max(2.0F, effectiveDensity * 2.0F));
      } else {
         rasterSize = this.size * Math.max(2, new ScaledResolution(Minecraft.getMinecraft()).getScaleFactor() * 2);
      }

      this.scale = this.size / rasterSize;
      this.atlasKey = font.getFontName(Locale.ROOT) + "/" + font.getStyle() + (fontChanger ? "/fontchanger/" + Math.round(rasterSize * 100.0F) / 100.0F : "");
      synchronized (ATLASES) {
         this.atlas = ATLASES.computeIfAbsent(this.atlasKey, ignored -> new AtlasText.Atlas(font, rasterSize, fontChanger));
         this.atlas.references++;
      }
   }

   private static AtlasText.Bitmap rasterize(Font font, boolean fontChanger) {
      BufferedImage image = new BufferedImage(1, 1, 2);
      Graphics2D graphics = image.createGraphics();
      graphics.setFont(font);
      graphics.setColor(Color.WHITE);
      renderHints(graphics, fontChanger);
      FontMetrics metrics = graphics.getFontMetrics();
      int rowHeight = metrics.getHeight() + 6;
      int atlasWidth = fontChanger && font.getSize2D() > 32.0F ? 2048 : 1024;
      String alphabet = "ABCDEFGHOKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
      float lineHeight = (float)font.getStringBounds(alphabet, graphics.getFontRenderContext()).getHeight();
      float[] advances = new float[256];
      int[] x = new int[256];
      int[] y = new int[256];
      int[] width = new int[256];
      int px = 0;
      int py = 0;

      for (int c = 32; c < 256; c++) {
         advances[c] = (float)font.getStringBounds(String.valueOf((char)c), graphics.getFontRenderContext()).getWidth();
         int cellWidth = (int)Math.ceil(advances[c]) + 6;
         if (px + cellWidth > atlasWidth) {
            px = 0;
            py += rowHeight;
         }

         x[c] = px;
         y[c] = py;
         width[c] = cellWidth;
         px += cellWidth;
      }

      graphics.dispose();
      int atlasHeight = fontChanger ? Integer.highestOneBit(Math.max(1, py + rowHeight - 1)) << 1 : 512;
      if (py + rowHeight > atlasHeight) {
         throw new IllegalArgumentException("Font exceeds the atlas dimensions");
      }

      image = new BufferedImage(atlasWidth, atlasHeight, 2);
      graphics = image.createGraphics();
      graphics.setFont(font);
      graphics.setColor(Color.WHITE);
      renderHints(graphics, fontChanger);

      for (int c = 32; c < 256; c++) {
         graphics.drawString(String.valueOf((char)c), x[c] + 3, y[c] + 3 + metrics.getAscent());
      }

      graphics.dispose();
      int textTop = metrics.getHeight();
      int textBottom = 0;
      if (fontChanger) {
         for (char c : alphabet.toCharArray()) {
            for (int row = 0; row < metrics.getHeight(); row++) {
               for (int col = 0; col < width[c]; col++) {
                  if (image.getRGB(x[c] + col, y[c] + 3 + row) >>> 24 != 0) {
                     textTop = Math.min(textTop, row);
                     textBottom = Math.max(textBottom, row + 1);
                     break;
                  }
               }
            }
         }
      }

      if (!fontChanger) {
         textTop = 0;
         textBottom = metrics.getHeight();
      }

      for (int row = 0; row < atlasHeight; row++) {
         for (int col = 0; col < atlasWidth; col++) {
            image.setRGB(col, row, image.getRGB(col, row) | 16777215);
         }
      }

      return new AtlasText.Bitmap(image, advances, x, y, width, rowHeight, metrics.getAscent(), atlasWidth, atlasHeight, textTop, textBottom, lineHeight);
   }

   private static void renderHints(Graphics2D graphics, boolean fontChanger) {
      graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
      if (fontChanger) {
         graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
         graphics.setRenderingHint(RenderingHints.KEY_ALPHA_INTERPOLATION, RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY);
         graphics.setRenderingHint(RenderingHints.KEY_COLOR_RENDERING, RenderingHints.VALUE_COLOR_RENDER_QUALITY);
         graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
         graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
      }
   }

   @Override
   public int drawString(String text, float x, float y, int color, boolean shadow) {
      text = hideNames(text);
      if (this.destroyed || text == null || text.isEmpty()) {
         return 0;
      }

      if (this.atlas.ready() == null) {
         return this.fallback(text, x, y, color, shadow);
      }

      if ((color & -67108864) == 0) {
         color |= -16777216;
      }

      if (shadow) {
         this.draw(text, x + 0.5F, y + 0.5F, color, null, true);
      }

      return this.draw(text, x, y, color, null, false);
   }

   @Override
   public int drawGlyphString(String text, float x, float y, GlyphColorProvider colors, boolean shadow) {
      text = hideNames(text);
      if (this.destroyed || text == null || text.isEmpty()) {
         return 0;
      }

      if (this.atlas.ready() == null) {
         return this.fallback(text, x, y, -1, shadow);
      }

      if (shadow) {
         this.draw(text, x + 0.5F, y + 0.5F, -1, colors, true);
      }

      return this.draw(text, x, y, -1, colors, false);
   }

   private int fallback(String text, float x, float y, int color, boolean shadow) {
      GlStateManager.pushMatrix();
      GlStateManager.translate(x, y, 0.0F);
      float factor = this.size / 9.0F;
      GlStateManager.scale(factor, factor, 1.0F);
      int result = Minecraft.getMinecraft().fontRendererObj.drawString(text, 0.0F, 0.0F, color, shadow);
      GlStateManager.popMatrix();
      return Math.round(result * factor);
   }

   private int draw(String text, float x, float y, int baseColor, GlyphColorProvider provider, boolean shadow) {
      if (!this.beginBatch()) {
         return this.fallback(text, x, y, baseColor, shadow);
      }

      try {
         return this.write(text, x, y, baseColor, provider, shadow);
      } finally {
         this.endBatch();
      }
   }

   public boolean sharesAtlas(AtlasText other) {
      return other != null && this.atlas == other.atlas;
   }

   public boolean beginBatch() {
      if (!this.destroyed && this.atlas.ready() != null) {
         GlStateManager.enableTexture2D();
         GlStateManager.enableBlend();
         GlStateManager.enableAlpha();
         GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
         this.atlas.bind();
         WorldRenderer buffer = Tessellator.getInstance().getWorldRenderer();
         buffer.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
         return true;
      } else {
         return false;
      }
   }

   public void drawBatched(String text, float x, float y, int color) {
      this.drawBatched(text, x, y, color, false);
   }

   public void drawBatched(String text, float x, float y, int color, boolean shadow) {
      text = hideNames(text);
      if (text != null && !text.isEmpty()) {
         if (shadow) {
            this.write(text, x + 0.5F, y + 0.5F, color, null, true);
         }

         this.write(text, x, y, color, null, false);
      }
   }

   public void endBatch() {
      Tessellator.getInstance().draw();
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
   }

   private int write(String text, float x, float y, int baseColor, GlyphColorProvider provider, boolean shadow) {
      AtlasText.Bitmap data = this.atlas.ready();
      WorldRenderer buffer = Tessellator.getInstance().getWorldRenderer();
      float advance = 0.0F;
      Integer formatting = null;
      boolean bold = false;
      boolean italic = false;
      int color = baseColor;

      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         if (c == 167 && i + 1 < text.length()) {
            char code = Character.toLowerCase(text.charAt(++i));
            int index = "0123456789abcdef".indexOf(code);
            if (index >= 0) {
               formatting = Minecraft.getMinecraft().fontRendererObj.getColorCode(code);
               color = baseColor & 0xFF000000 | formatting;
               italic = false;
               bold = false;
            } else if (code == 'r') {
               color = baseColor;
               formatting = null;
               italic = false;
               bold = false;
            } else if (code == 'l' && !this.fontChanger) {
               bold = true;
            } else if (code == 'o' && !this.fontChanger) {
               italic = true;
            }
         } else if (c == '\n') {
            advance = 0.0F;
            y += this.getLineHeight();
         } else if (c >= ' ') {
            if (c > 255) {
               Tessellator.getInstance().draw();
               String glyph = String.valueOf(c);
               advance += this.fallback(glyph, x + advance, y, shadow ? shadowColor(color) : color, false);
               this.atlas.bind();
               buffer.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
            } else {
               float glyphWidth = data.advance[c] * this.scale;
               int paint = provider == null ? color : provider.colorForGlyph(c, advance, glyphWidth, formatting);
               if ((paint & 0xFF000000) == 0) {
                  paint |= -16777216;
               }

               if (shadow) {
                  paint = shadowColor(paint);
               }

               this.quad(buffer, data, c, x + advance, y, paint, italic);
               if (bold) {
                  this.quad(buffer, data, c, x + advance + this.scale, y, paint, italic);
               }

               advance += glyphWidth + (bold ? this.scale : 0.0F);
            }
         }
      }

      return Math.round(advance);
   }

   private static int shadowColor(int color) {
      return color & 0xFF000000 | (color & 16579836) >>> 2;
   }

   private void quad(WorldRenderer buffer, AtlasText.Bitmap data, char c, float x, float y, int color, boolean italic) {
      float left = x - 3.0F * this.scale;
      float top = y - (3 + data.textTop) * this.scale;
      float right = left + data.width[c] * this.scale;
      float bottom = top + data.height * this.scale;
      float u = (float)data.x[c] / data.atlasWidth;
      float v = (float)data.y[c] / data.atlasHeight;
      float u2 = (float)(data.x[c] + data.width[c]) / data.atlasWidth;
      float v2 = (float)(data.y[c] + data.height) / data.atlasHeight;
      int r = color >> 16 & 0xFF;
      int g = color >> 8 & 0xFF;
      int b = color & 0xFF;
      int a = color >>> 24;
      float slant = italic ? this.size * 0.12F : 0.0F;
      buffer.pos(left - slant, bottom, 0.0).tex(u, v2).color(r, g, b, a).endVertex();
      buffer.pos(right - slant, bottom, 0.0).tex(u2, v2).color(r, g, b, a).endVertex();
      buffer.pos(right + slant, top, 0.0).tex(u2, v).color(r, g, b, a).endVertex();
      buffer.pos(left + slant, top, 0.0).tex(u, v).color(r, g, b, a).endVertex();
   }

   @Override
   public int getStringWidth(String text) {
      text = hideNames(text);
      if (text != null && !text.isEmpty()) {
         AtlasText.Bitmap data = this.atlas.ready();
         if (data == null) {
            return Math.round(Minecraft.getMinecraft().fontRendererObj.getStringWidth(text) * this.size / 9.0F);
         }

         Integer cached = this.widths.get(text);
         if (cached != null) {
            return cached;
         }

         float width = 0.0F;
         boolean bold = false;

         for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == 167 && i + 1 < text.length()) {
               char code = Character.toLowerCase(text.charAt(++i));
               if (code == 'l' && !this.fontChanger) {
                  bold = true;
               } else if (code == 'r' || "0123456789abcdef".indexOf(code) >= 0) {
                  bold = false;
               }
            } else if (c >= ' ') {
               width += c < 256
                  ? data.advance[c] * this.scale + (bold ? this.scale : 0.0F)
                  : Minecraft.getMinecraft().fontRendererObj.getCharWidth(c) * this.size / 9.0F;
            }
         }

         int result = Math.round(width);
         if (this.widths.size() >= 512) {
            this.widths.remove(this.widths.keySet().iterator().next());
         }

         this.widths.put(text, result);
         return result;
      } else {
         return 0;
      }
   }

   @Override
   public int getFontHeight() {
      AtlasText.Bitmap data = this.atlas.ready();
      return Math.max(1, Math.round(data == null ? this.size : (data.textBottom - data.textTop) * this.scale));
   }

   @Override
   public int getLineHeight() {
      AtlasText.Bitmap data = this.atlas.ready();
      return this.fontChanger && data != null ? Math.round(Math.max(this.getFontHeight(), data.lineHeight * this.scale)) : this.getFontHeight();
   }

   @Override
   public void destroy() {
      if (!this.destroyed) {
         this.destroyed = true;
         this.widths.clear();
         int texture = 0;
         synchronized (ATLASES) {
            if (--this.atlas.references == 0) {
               ATLASES.remove(this.atlasKey, this.atlas);
               texture = this.atlas.texture;
               this.atlas.texture = 0;
            }
         }

         if (texture != 0) {
            int released = texture;
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.isCallingFromMinecraftThread()) {
               UiTexture.delete(released);
            } else {
               mc.addScheduledTask(() -> UiTexture.delete(released));
            }
         }
      }
   }

   private static String hideNames(String text) {
      return text != null && ModuleManager.nameHider != null && ModuleManager.nameHider.isEnabled() ? NameHider.getFakeName(text) : text;
   }

   private static final class Atlas {
      private final CompletableFuture<AtlasText.Bitmap> future;
      private AtlasText.Bitmap bitmap;
      private int texture;
      private int references;

      Atlas(Font font, float rasterSize, boolean fontChanger) {
         this.future = CompletableFuture.supplyAsync(() -> AtlasText.rasterize(font.deriveFont(rasterSize), fontChanger));
      }

      private AtlasText.Bitmap ready() {
         if (this.bitmap == null && this.future.isDone()) {
            this.bitmap = this.future.join();
         }

         return this.bitmap;
      }

      private void bind() {
         AtlasText.Bitmap data = this.ready();
         if (this.texture == 0 && data != null) {
            this.texture = UiTexture.create();
            UiTexture.upload(this.texture, data.pixels);
         }

         if (this.texture != 0) {
            GlStateManager.bindTexture(this.texture);
         }
      }
   }

   private record Bitmap(
      BufferedImage pixels,
      float[] advance,
      int[] x,
      int[] y,
      int[] width,
      int height,
      int ascent,
      int atlasWidth,
      int atlasHeight,
      int textTop,
      int textBottom,
      float lineHeight
   ) {
   }
}
