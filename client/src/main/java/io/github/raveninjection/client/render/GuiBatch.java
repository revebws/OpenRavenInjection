package io.github.raveninjection.client.render;

import keystrokesmod.module.Module.category;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;

public final class GuiBatch {
   private static final ResourceLocation ATLAS = new ResourceLocation("raveninjection", "gui/atlas.png");
   private static final float UV = 0.00390625F;
   private static final float WHITE_U = 0.45898438F;
   private static final float WHITE_V = 0.7089844F;
   private WorldRenderer buffer;
   private float opacity = 1.0F;
   private float pixelsPerUnit;
   private float pixelOriginX;
   private float pixelOriginY;
   private final float[] x = new float[4];
   private final float[] y = new float[4];
   private final float[] u = new float[4];
   private final float[] v = new float[4];
   private final int[] colors = new int[4];

   public void opacity(float opacity) {
      this.opacity = Math.max(0.0F, Math.min(1.0F, opacity));
   }

   public float opacity() {
      return this.opacity;
   }

   public void pixelGrid(float density, float x, float y) {
      this.pixelsPerUnit = density;
      this.pixelOriginX = x;
      this.pixelOriginY = y;
   }

   public void frame(float x, float y, float w, float h, float radius, float stroke, int border, int fill) {
      if (fill == 0) {
         float corner = Math.min(radius, Math.min(w, h) * 0.5F);
         float pad = corner * 0.25F;
         this.nineSlice(x - pad, y - pad, w + 2.0F * pad, h + 2.0F * pad, corner + pad, 74, 120, 36, 10, border, border, false, false, 0, false, false);
      } else {
         this.box(x, y, w, h, radius, border);
         this.box(x + stroke, y + stroke, w - stroke * 2.0F, h - stroke * 2.0F, Math.max(0.0F, radius - stroke), fill);
      }
   }

   public void checkerBox(float x, float y, float w, float h, int color) {
      this.quad(x, y, x + w, y + h, 0.0078125F, 0.46875F, 0.2578125F, 0.59375F, color, color, color, color);
   }

   public void begin() {
      GlStateManager.enableBlend();
      GlStateManager.enableAlpha();
      GlStateManager.enableTexture2D();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      GlStateManager.shadeModel(7425);
      Minecraft.getMinecraft().getTextureManager().bindTexture(ATLAS);
      this.buffer = Tessellator.getInstance().getWorldRenderer();
      this.buffer.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
   }

   public void end() {
      Tessellator.getInstance().draw();
      GlStateManager.shadeModel(7424);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
   }

   public void solid(float x, float y, float w, float h, int color) {
      this.horizontal(x, y, w, h, color, color);
   }

   public void horizontal(float x, float y, float w, float h, int left, int right) {
      this.quad(x, y, x + w, y + h, 0.45898438F, 0.7089844F, 0.45898438F, 0.7089844F, left, right, left, right);
   }

   public void vertical(float x, float y, float w, float h, int top, int bottom) {
      this.quad(x, y, x + w, y + h, 0.45898438F, 0.7089844F, 0.45898438F, 0.7089844F, top, top, bottom, bottom);
   }

   public void box(float x, float y, float w, float h, float radius, int color) {
      this.box(x, y, w, h, radius, color, color);
   }

   public void box(float x, float y, float w, float h, float radius, int left, int right) {
      this.box(x, y, w, h, radius, left, right, false, false);
   }

   public void box(float x, float y, float w, float h, float radius, int color, boolean joinTop, boolean joinBottom) {
      this.box(x, y, w, h, radius, color, color, joinTop, joinBottom);
   }

   public void gradientBox(float x, float y, float w, float h, float radius, int left, int middle, int right) {
      this.box(x, y, w, h, radius, left, right, false, false, middle, left != middle || middle != right);
   }

   public void verticalGradientBox(float x, float y, float w, float h, float radius, int top, int bottom) {
      if (!(w <= 0.0F) && !(h <= 0.0F)) {
         if (top == bottom) {
            this.box(x, y, w, h, radius, top);
         } else {
            float r = Math.min(radius, Math.min(w, h) * 0.5F);
            if (r < 0.75F) {
               this.vertical(x, y, w, h, top, bottom);
            } else {
               float pad = r * 0.25F;
               this.nineSlice(x - pad, y - pad, w + 2.0F * pad, h + 2.0F * pad, r + pad, 2, 180, 36, 10, top, bottom, false, false, 0, false, true);
            }
         }
      }
   }

   private void box(float x, float y, float w, float h, float radius, int left, int right, boolean joinTop, boolean joinBottom) {
      this.box(x, y, w, h, radius, left, right, joinTop, joinBottom, 0, false);
   }

   private void box(float x, float y, float w, float h, float radius, int left, int right, boolean joinTop, boolean joinBottom, int middle, boolean gradient) {
      if (!(w <= 0.0F) && !(h <= 0.0F)) {
         float r = Math.min(radius, Math.min(w, h) / 2.0F);
         if (r < 0.75F) {
            if (gradient) {
               this.horizontal(x, y, w * 0.5F, h, left, middle);
               this.horizontal(x + w * 0.5F, y, w * 0.5F, h, middle, right);
            } else {
               this.horizontal(x, y, w, h, left, right);
            }
         } else {
            float pad = r * 0.25F;
            float topPad = joinTop ? 0.0F : pad;
            float bottomPad = joinBottom ? 0.0F : pad;
            this.nineSlice(
               x - pad, y - topPad, w + 2.0F * pad, h + topPad + bottomPad, r + pad, 2, 180, 36, 10, left, right, joinTop, joinBottom, middle, gradient, false
            );
         }
      }
   }

   public void shadow(float x, float y, float w, float h, float radius, float spread, int color) {
      float corner = Math.min(radius, Math.min(w, h) / 2.0F) + spread;
      this.nineSlice(x - spread, y - spread, w + spread * 2.0F, h + spread * 2.0F, corner, 42, 180, 68, 25, color, color, false, false, 0, false, false);
   }

   public void radialGlow(float centerX, float centerY, float radius, int color) {
      this.quad(
         centerX - radius, centerY - radius, centerX + radius, centerY + radius, 0.4921875F, 0.703125F, 0.6796875F, 0.890625F, color, color, color, color
      );
   }

   public void icon(int index, float x, float y, float size, int color) {
      this.icon(index, x, y, size, color, false);
   }

   public void icon(int index, float x, float y, float size, int color, boolean mirror) {
      float u = (index % 7 * 36 + 2) * 0.00390625F;
      float v = (index / 7 * 36 + 2) * 0.00390625F;
      float right = u + 0.125F;
      this.quad(x, y, x + size, y + size, mirror ? right : u, v, mirror ? u : right, v + 0.125F, color, color, color, color);
   }

   public void categoryIcon(category category, float x, float y, float size, int color) {
      this.icon(category.ordinal(), x, y, size, color);
   }

   public void rotatedIcon(int index, float x, float y, float size, float degrees, int color) {
      float u = (index % 7 * 36 + 2) * 0.00390625F;
      float v = (index / 7 * 36 + 2) * 0.00390625F;
      float angle = degrees * (float) Math.PI / 180.0F;
      float cosine = (float)Math.cos(angle);
      float sine = (float)Math.sin(angle);
      float half = size * 0.5F;
      float centerX = x + half;
      float centerY = y + half;
      this.vertex(centerX - half * cosine - half * sine, centerY - half * sine + half * cosine, u, v + 0.125F, color);
      this.vertex(centerX + half * cosine - half * sine, centerY + half * sine + half * cosine, u + 0.125F, v + 0.125F, color);
      this.vertex(centerX + half * cosine + half * sine, centerY + half * sine - half * cosine, u + 0.125F, v, color);
      this.vertex(centerX - half * cosine + half * sine, centerY - half * sine - half * cosine, u, v, color);
   }

   private void nineSlice(
      float x,
      float y,
      float w,
      float h,
      float corner,
      int tx,
      int ty,
      int size,
      int edge,
      int left,
      int right,
      boolean joinTop,
      boolean joinBottom,
      int middle,
      boolean gradient,
      boolean verticalColors
   ) {
      float[] px = this.x;
      float[] py = this.y;
      float[] u = this.u;
      float[] v = this.v;
      px[0] = x;
      px[1] = x + corner;
      px[2] = x + w - corner;
      px[3] = x + w;
      py[0] = y;
      py[1] = joinTop ? y : y + corner;
      py[2] = joinBottom ? y + h : y + h - corner;
      py[3] = y + h;
      u[0] = (tx + 0.5F) * 0.00390625F;
      u[1] = (tx + edge) * 0.00390625F;
      u[2] = (tx + size - edge) * 0.00390625F;
      u[3] = (tx + size - 0.5F) * 0.00390625F;
      v[0] = (ty + 0.5F) * 0.00390625F;
      v[1] = (ty + edge) * 0.00390625F;
      v[2] = (ty + size - edge) * 0.00390625F;
      v[3] = (ty + size - 0.5F) * 0.00390625F;
      this.colors[0] = left;
      float fraction = corner / (verticalColors ? h : w);
      this.colors[1] = gradient ? mix(left, middle, 2.0F * fraction) : mix(left, right, fraction);
      this.colors[2] = gradient ? mix(middle, right, 1.0F - 2.0F * fraction) : mix(left, right, 1.0F - fraction);
      this.colors[3] = right;
      float centerX = x + w * 0.5F;

      for (int row = 0; row < 3; row++) {
         for (int col = 0; col < 3; col++) {
            if (verticalColors) {
               this.quad(
                  px[col],
                  py[row],
                  px[col + 1],
                  py[row + 1],
                  u[col],
                  v[row],
                  u[col + 1],
                  v[row + 1],
                  this.colors[row],
                  this.colors[row],
                  this.colors[row + 1],
                  this.colors[row + 1]
               );
            } else if (gradient && px[col] < centerX && centerX < px[col + 1]) {
               float centerU = u[col] + (u[col + 1] - u[col]) * (centerX - px[col]) / (px[col + 1] - px[col]);
               this.quad(px[col], py[row], centerX, py[row + 1], u[col], v[row], centerU, v[row + 1], this.colors[col], middle, this.colors[col], middle);
               this.quad(
                  centerX,
                  py[row],
                  px[col + 1],
                  py[row + 1],
                  centerU,
                  v[row],
                  u[col + 1],
                  v[row + 1],
                  middle,
                  this.colors[col + 1],
                  middle,
                  this.colors[col + 1]
               );
            } else {
               this.quad(
                  px[col],
                  py[row],
                  px[col + 1],
                  py[row + 1],
                  u[col],
                  v[row],
                  u[col + 1],
                  v[row + 1],
                  this.colors[col],
                  this.colors[col + 1],
                  this.colors[col],
                  this.colors[col + 1]
               );
            }
         }
      }
   }

   private void quad(
      float x, float y, float right, float bottom, float u, float v, float u2, float v2, int topLeft, int topRight, int bottomLeft, int bottomRight
   ) {
      if (!(right <= x) && !(bottom <= y)) {
         this.vertex(x, bottom, u, v2, bottomLeft);
         this.vertex(right, bottom, u2, v2, bottomRight);
         this.vertex(right, y, u2, v, topRight);
         this.vertex(x, y, u, v, topLeft);
      }
   }

   private void vertex(float x, float y, float u, float v, int argb) {
      if (this.pixelsPerUnit > 0.0F) {
         x = (Math.round(x * this.pixelsPerUnit + this.pixelOriginX) - this.pixelOriginX) / this.pixelsPerUnit;
         y = (Math.round(y * this.pixelsPerUnit + this.pixelOriginY) - this.pixelOriginY) / this.pixelsPerUnit;
      }

      this.buffer.pos(x, y, 0.0).tex(u, v).color(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, Math.round((argb >>> 24) * this.opacity)).endVertex();
   }

   public static int mix(int first, int second, float amount) {
      if (first == second || amount <= 0.0F) {
         return first;
      }

      if (amount >= 1.0F) {
         return second;
      }

      int a = mixChannel(first >>> 24, second >>> 24, amount);
      int r = mixChannel(first >> 16 & 0xFF, second >> 16 & 0xFF, amount);
      int g = mixChannel(first >> 8 & 0xFF, second >> 8 & 0xFF, amount);
      int b = mixChannel(first & 0xFF, second & 0xFF, amount);
      return a << 24 | r << 16 | g << 8 | b;
   }

   private static int mixChannel(int first, int second, float amount) {
      return Math.round(first + (second - first) * amount);
   }
}
