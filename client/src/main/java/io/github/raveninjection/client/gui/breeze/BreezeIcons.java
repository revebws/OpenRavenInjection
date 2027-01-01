package io.github.raveninjection.client.gui.breeze;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;

final class BreezeIcons {
   static final int MODULES = 0;
   static final int SCRIPTING = 1;
   static final int CLOUD = 2;
   static final int CHAT = 3;
   static final int SOCIAL = 4;
   static final int ALTS = 5;
   static final int SETTINGS = 6;
   static final int DISCORD = 0;
   static final int HELP = 1;
   static final int LAYOUT = 2;
   static final int RELOAD = 3;
   static final int POWER = 4;
   private static final float RADIANS = (float) (Math.PI / 180.0);
   private WorldRenderer buffer;
   private boolean drawing;
   private float density = 1.0F;
   private float feather = 1.0F;
   private float gridX;
   private float gridY;
   private float opacity = 1.0F;
   private float[] path = new float[512];
   private float[] miter = new float[512];
   private int count;
   private float ox;
   private float oy;
   private float k = 1.0F;

   void setup(float density, float gridX, float gridY, float opacity) {
      this.density = Math.max(0.5F, density);
      this.feather = 1.0F / this.density;
      this.gridX = gridX;
      this.gridY = gridY;
      this.opacity = Math.max(0.0F, Math.min(1.0F, opacity));
   }

   void begin() {
      if (!this.drawing) {
         GlStateManager.disableTexture2D();
         GlStateManager.enableBlend();
         GlStateManager.disableCull();
         GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
         GlStateManager.shadeModel(7425);
         this.buffer = Tessellator.getInstance().getWorldRenderer();
         this.buffer.begin(4, DefaultVertexFormats.POSITION_COLOR);
         this.drawing = true;
      }
   }

   void end() {
      if (this.drawing) {
         Tessellator.getInstance().draw();
         this.drawing = false;
         GlStateManager.shadeModel(7424);
         GlStateManager.enableTexture2D();
         GlStateManager.enableCull();
         GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      }
   }

   boolean drawing() {
      return this.drawing;
   }

   void opacity(float opacity) {
      this.opacity = Math.max(0.0F, Math.min(1.0F, opacity));
   }

   float opacity() {
      return this.opacity;
   }

   float snapX(float x) {
      return (Math.round(x * this.density + this.gridX) - this.gridX) / this.density;
   }

   float snapY(float y) {
      return (Math.round(y * this.density + this.gridY) - this.gridY) / this.density;
   }

   float pixel() {
      return this.feather;
   }

   private void vertex(float x, float y, int color, float alpha) {
      int a = Math.round((color >>> 24) * this.opacity * alpha);
      this.buffer.pos(x, y, 0.0).color(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, a).endVertex();
   }

   private void quad(float x1, float y1, float a1, float x2, float y2, float a2, float x3, float y3, float a3, float x4, float y4, float a4, int color) {
      this.vertex(x1, y1, color, a1);
      this.vertex(x2, y2, color, a2);
      this.vertex(x3, y3, color, a3);
      this.vertex(x1, y1, color, a1);
      this.vertex(x3, y3, color, a3);
      this.vertex(x4, y4, color, a4);
   }

   void rect(float x, float y, float w, float h, int color) {
      if (!(w <= 0.0F) && !(h <= 0.0F) && color >>> 24 != 0) {
         float left = this.snapX(x);
         float top = this.snapY(y);
         float right = this.snapX(x + w);
         float bottom = this.snapY(y + h);
         if (right <= left) {
            right = left + this.feather;
         }

         if (bottom <= top) {
            bottom = top + this.feather;
         }

         this.quad(left, top, 1.0F, right, top, 1.0F, right, bottom, 1.0F, left, bottom, 1.0F, color);
      }
   }

   void gradient(float x, float y, float w, float h, int topLeft, int topRight, int bottomRight, int bottomLeft) {
      if (!(w <= 0.0F) && !(h <= 0.0F)) {
         this.vertexColor(x, y, topLeft);
         this.vertexColor(x + w, y, topRight);
         this.vertexColor(x + w, y + h, bottomRight);
         this.vertexColor(x, y, topLeft);
         this.vertexColor(x + w, y + h, bottomRight);
         this.vertexColor(x, y + h, bottomLeft);
      }
   }

   private void vertexColor(float x, float y, int color) {
      this.vertex(x, y, color, 1.0F);
   }

   void round(float x, float y, float w, float h, float r, int color) {
      this.round(x, y, w, h, r, r, r, r, color);
   }

   void round(float x, float y, float w, float h, float tl, float tr, float br, float bl, int color) {
      if (!(w <= 0.0F) && !(h <= 0.0F) && color >>> 24 != 0) {
         float left = this.snapX(x);
         float top = this.snapY(y);
         float right = this.snapX(x + w);
         float bottom = this.snapY(y + h);
         this.roundPath(left, top, right - left, bottom - top, tl, tr, br, bl);
         this.fill(color);
      }
   }

   void roundStroke(float x, float y, float w, float h, float r, float stroke, int color) {
      if (!(w <= 0.0F) && !(h <= 0.0F)) {
         float half = stroke * 0.5F;
         float left = this.snapX(x);
         float top = this.snapY(y);
         float right = this.snapX(x + w);
         float bottom = this.snapY(y + h);
         float rr = Math.max(0.0F, r - half);
         this.roundPath(left + half, top + half, right - left - stroke, bottom - top - stroke, rr, rr, rr, rr);
         this.stroke(stroke, color, true);
      }
   }

   void circle(float cx, float cy, float r, int color) {
      if (!(r <= 0.0F)) {
         this.count = 0;
         this.arcPoints(cx, cy, r, 0.0F, 360.0F, false);
         this.fill(color);
      }
   }

   void ring(float cx, float cy, float r, float stroke, int color) {
      this.count = 0;
      this.arcPoints(cx, cy, r, 0.0F, 360.0F, false);
      this.stroke(stroke, color, true);
   }

   void arc(float cx, float cy, float r, float from, float to, float stroke, int color) {
      this.count = 0;
      this.arcPoints(cx, cy, r, from, to, true);
      this.stroke(stroke, color, false);
      this.caps(stroke, color);
   }

   void line(float x1, float y1, float x2, float y2, float stroke, int color) {
      this.count = 0;
      this.add(x1, y1);
      this.add(x2, y2);
      this.stroke(stroke, color, false);
      this.caps(stroke, color);
   }

   private void caps(float stroke, int color) {
      if (this.count >= 2) {
         float sx = this.path[0];
         float sy = this.path[1];
         float ex = this.path[this.count * 2 - 2];
         float ey = this.path[this.count * 2 - 1];
         float half = Math.max(stroke, this.feather) * 0.5F;
         int capColor = stroke < this.feather ? BreezePalette.alpha(color, stroke / this.feather) : color;
         this.circle(sx, sy, half, capColor);
         this.circle(ex, ey, half, capColor);
      }
   }

   private void roundPath(float x, float y, float w, float h, float tl, float tr, float br, float bl) {
      float limit = Math.min(w, h) * 0.5F;
      tl = Math.max(0.0F, Math.min(limit, tl));
      tr = Math.max(0.0F, Math.min(limit, tr));
      br = Math.max(0.0F, Math.min(limit, br));
      bl = Math.max(0.0F, Math.min(limit, bl));
      this.count = 0;
      this.corner(x + tl, y + tl, tl, 180.0F, 270.0F, x, y);
      this.corner(x + w - tr, y + tr, tr, 270.0F, 360.0F, x + w, y);
      this.corner(x + w - br, y + h - br, br, 0.0F, 90.0F, x + w, y + h);
      this.corner(x + bl, y + h - bl, bl, 90.0F, 180.0F, x, y + h);
   }

   private void corner(float cx, float cy, float r, float from, float to, float px, float py) {
      if (r * this.density < 0.35F) {
         this.add(px, py);
      } else {
         this.arcPoints(cx, cy, r, from, to, true);
      }
   }

   private void arcPoints(float cx, float cy, float r, float from, float to, boolean inclusive) {
      float sweep = to - from;
      int segments = (int)Math.ceil(Math.abs(sweep) * (float) (Math.PI / 180.0) * r * this.density / 1.4F);
      segments = Math.max(4, Math.min(96, segments));
      int last = inclusive ? segments : segments - 1;

      for (int i = 0; i <= last; i++) {
         float angle = (from + sweep * i / segments) * (float) (Math.PI / 180.0);
         this.add(cx + (float)Math.cos(angle) * r, cy + (float)Math.sin(angle) * r);
      }
   }

   private void add(float x, float y) {
      if (this.count > 0) {
         float dx = x - this.path[this.count * 2 - 2];
         float dy = y - this.path[this.count * 2 - 1];
         if (dx * dx + dy * dy < 1.0E-8F) {
            return;
         }
      }

      if (this.count * 2 + 2 > this.path.length) {
         float[] grown = new float[this.path.length * 2];
         System.arraycopy(this.path, 0, grown, 0, this.path.length);
         this.path = grown;
         this.miter = new float[grown.length];
      }

      this.path[this.count * 2] = x;
      this.path[this.count * 2 + 1] = y;
      this.count++;
   }

   private void fill(int color) {
      if (this.count >= 2) {
         float dx = this.path[0] - this.path[this.count * 2 - 2];
         float dy = this.path[1] - this.path[this.count * 2 - 1];
         if (dx * dx + dy * dy < 1.0E-8F) {
            this.count--;
         }
      }

      if (this.count >= 3 && color >>> 24 != 0) {
         float area = 0.0F;
         float cx = 0.0F;
         float cy = 0.0F;

         for (int i = 0; i < this.count; i++) {
            int j = (i + 1) % this.count;
            area += this.path[i * 2] * this.path[j * 2 + 1] - this.path[j * 2] * this.path[i * 2 + 1];
            cx += this.path[i * 2];
            cy += this.path[i * 2 + 1];
         }

         cx /= this.count;
         cy /= this.count;
         float sign = area >= 0.0F ? 1.0F : -1.0F;

         for (int i = 0; i < this.count; i++) {
            int prev = (i + this.count - 1) % this.count;
            int next = (i + 1) % this.count;
            this.normal(
               this.path[prev * 2], this.path[prev * 2 + 1], this.path[i * 2], this.path[i * 2 + 1], this.path[next * 2], this.path[next * 2 + 1], sign, i
            );
         }

         float h = this.feather * 0.5F;

         for (int i = 0; i < this.count; i++) {
            int j = (i + 1) % this.count;
            float px = this.path[i * 2];
            float py = this.path[i * 2 + 1];
            float qx = this.path[j * 2];
            float qy = this.path[j * 2 + 1];
            float mx = this.miter[i * 2] * h;
            float my = this.miter[i * 2 + 1] * h;
            float nx = this.miter[j * 2] * h;
            float ny = this.miter[j * 2 + 1] * h;
            float ix = px - mx;
            float iy = py - my;
            float jx = qx - nx;
            float jy = qy - ny;
            this.vertex(cx, cy, color, 1.0F);
            this.vertex(ix, iy, color, 1.0F);
            this.vertex(jx, jy, color, 1.0F);
            this.quad(ix, iy, 1.0F, px + mx, py + my, 0.0F, qx + nx, qy + ny, 0.0F, jx, jy, 1.0F, color);
         }
      }
   }

   private void normal(float ax, float ay, float bx, float by, float cx, float cy, float sign, int index) {
      float e0x = bx - ax;
      float e0y = by - ay;
      float e1x = cx - bx;
      float e1y = cy - by;
      float l0 = (float)Math.sqrt(e0x * e0x + e0y * e0y);
      float l1 = (float)Math.sqrt(e1x * e1x + e1y * e1y);
      float n0x = 0.0F;
      float n0y = 0.0F;
      float n1x = 0.0F;
      float n1y = 0.0F;
      if (l0 > 1.0E-6F) {
         n0x = e0y / l0 * sign;
         n0y = -e0x / l0 * sign;
      }

      if (l1 > 1.0E-6F) {
         n1x = e1y / l1 * sign;
         n1y = -e1x / l1 * sign;
      }

      if (l0 <= 1.0E-6F) {
         n0x = n1x;
         n0y = n1y;
      }

      if (l1 <= 1.0E-6F) {
         n1x = n0x;
         n1y = n0y;
      }

      float mx = n0x + n1x;
      float my = n0y + n1y;
      float dot = mx * n1x + my * n1y;
      if (!(mx * mx + my * my < 1.0E-6F) && !(dot < 0.001F)) {
         mx /= dot;
         my /= dot;
         float length = (float)Math.sqrt(mx * mx + my * my);
         if (length > 3.0F) {
            mx = mx / length * 3.0F;
            my = my / length * 3.0F;
         }
      } else {
         mx = n1x;
         my = n1y;
      }

      this.miter[index * 2] = mx;
      this.miter[index * 2 + 1] = my;
   }

   private void stroke(float width, int color, boolean closed) {
      if (closed && this.count >= 2) {
         float dx = this.path[0] - this.path[this.count * 2 - 2];
         float dy = this.path[1] - this.path[this.count * 2 - 1];
         if (dx * dx + dy * dy < 1.0E-8F) {
            this.count--;
         }
      }

      if (this.count >= 2 && color >>> 24 != 0) {
         float alpha = 1.0F;
         float half = width * 0.5F;
         if (width < this.feather) {
            alpha = width / this.feather;
            half = this.feather * 0.5F;
         }

         float core = Math.max(0.0F, half - this.feather * 0.5F);
         float outer = half + this.feather * 0.5F;

         for (int i = 0; i < this.count; i++) {
            int prev = i - 1;
            int next = i + 1;
            if (closed) {
               prev = (i + this.count - 1) % this.count;
               next = (i + 1) % this.count;
            }

            float ax = prev < 0 ? this.path[i * 2] * 2.0F - this.path[next * 2] : this.path[prev * 2];
            float ay = prev < 0 ? this.path[i * 2 + 1] * 2.0F - this.path[next * 2 + 1] : this.path[prev * 2 + 1];
            float cx = next >= this.count ? this.path[i * 2] * 2.0F - this.path[prev * 2] : this.path[next * 2];
            float cy = next >= this.count ? this.path[i * 2 + 1] * 2.0F - this.path[prev * 2 + 1] : this.path[next * 2 + 1];
            this.normal(ax, ay, this.path[i * 2], this.path[i * 2 + 1], cx, cy, 1.0F, i);
         }

         int segments = closed ? this.count : this.count - 1;

         for (int s = 0; s < segments; s++) {
            int i = s;
            int j = (s + 1) % this.count;
            float px = this.path[i * 2];
            float py = this.path[i * 2 + 1];
            float qx = this.path[j * 2];
            float qy = this.path[j * 2 + 1];
            float mx = this.miter[i * 2];
            float my = this.miter[i * 2 + 1];
            float nx = this.miter[j * 2];
            float ny = this.miter[j * 2 + 1];
            float loix = px + mx * outer;
            float loiy = py + my * outer;
            float lijx = px + mx * core;
            float lijy = py + my * core;
            float lojx = qx + nx * outer;
            float lojy = qy + ny * outer;
            float ljx = qx + nx * core;
            float ljy = qy + ny * core;
            float rix = px - mx * core;
            float riy = py - my * core;
            float rox = px - mx * outer;
            float roy = py - my * outer;
            float rjx = qx - nx * core;
            float rjy = qy - ny * core;
            float rojx = qx - nx * outer;
            float rojy = qy - ny * outer;
            this.quad(loix, loiy, 0.0F, lijx, lijy, alpha, ljx, ljy, alpha, lojx, lojy, 0.0F, color);
            if (core > 0.0F) {
               this.quad(lijx, lijy, alpha, rix, riy, alpha, rjx, rjy, alpha, ljx, ljy, alpha, color);
            }

            this.quad(rix, riy, alpha, rox, roy, 0.0F, rojx, rojy, 0.0F, rjx, rjy, alpha, color);
         }
      }
   }

   private void frame(float x, float y, float size, float unit) {
      this.ox = x;
      this.oy = y;
      this.k = size / unit;
   }

   private void start() {
      this.count = 0;
   }

   private void pt(float x, float y) {
      this.add(this.ox + x * this.k, this.oy + y * this.k);
   }

   private void strokeOpen(float width, int color) {
      this.stroke(width * this.k, color, false);
      this.caps(width * this.k, color);
   }

   private void strokeClosed(float width, int color) {
      this.stroke(width * this.k, color, true);
   }

   private void iRound(float x, float y, float w, float h, float tl, float tr, float br, float bl, int color) {
      this.roundPath(this.ox + x * this.k, this.oy + y * this.k, w * this.k, h * this.k, tl * this.k, tr * this.k, br * this.k, bl * this.k);
      this.fill(color);
   }

   private void iRoundStroke(float x, float y, float w, float h, float r, float width, int color) {
      this.roundPath(this.ox + x * this.k, this.oy + y * this.k, w * this.k, h * this.k, r * this.k, r * this.k, r * this.k, r * this.k);
      this.stroke(width * this.k, color, true);
   }

   private void iCircle(float cx, float cy, float r, int color) {
      this.circle(this.ox + cx * this.k, this.oy + cy * this.k, r * this.k, color);
   }

   private void iRing(float cx, float cy, float r, float width, int color) {
      this.ring(this.ox + cx * this.k, this.oy + cy * this.k, r * this.k, width * this.k, color);
   }

   private void iArc(float cx, float cy, float r, float from, float to, float width, int color) {
      this.arc(this.ox + cx * this.k, this.oy + cy * this.k, r * this.k, from, to, width * this.k, color);
   }

   private void iLine(float x1, float y1, float x2, float y2, float width, int color) {
      this.line(this.ox + x1 * this.k, this.oy + y1 * this.k, this.ox + x2 * this.k, this.oy + y2 * this.k, width * this.k, color);
   }

   private void chevron(float x1, float y1, float x2, float y2, float x3, float y3, float width, int color) {
      this.start();
      this.pt(x1, y1);
      this.pt(x2, y2);
      this.pt(x3, y3);
      this.strokeOpen(width, color);
   }

   private void tooth(float cx, float cy, float degrees, float from, float to, float halfWidth, int color) {
      float a = degrees * (float) (Math.PI / 180.0);
      float dx = (float)Math.cos(a);
      float dy = (float)Math.sin(a);
      float px = -dy * halfWidth;
      float py = dx * halfWidth;
      this.start();
      this.pt(cx + dx * from + px, cy + dy * from + py);
      this.pt(cx + dx * to + px * 0.82F, cy + dy * to + py * 0.82F);
      this.pt(cx + dx * to - px * 0.82F, cy + dy * to - py * 0.82F);
      this.pt(cx + dx * from - px, cy + dy * from - py);
      this.fill(color);
   }

   void navIcon(int index, float x, float y, float size, int color, int cutout) {
      this.frame(x, y, size, 12.0F);
      switch (index) {
         case 0:
            this.iLine(0.9F, 2.4F, 11.1F, 2.4F, 1.2F, color);
            this.iLine(0.9F, 6.0F, 11.1F, 6.0F, 1.2F, color);
            this.iLine(0.9F, 9.6F, 11.1F, 9.6F, 1.2F, color);
            this.iRound(7.0F, 0.5F, 2.6F, 3.8F, 0.8F, 0.8F, 0.8F, 0.8F, color);
            this.iRound(2.4F, 4.1F, 2.6F, 3.8F, 0.8F, 0.8F, 0.8F, 0.8F, color);
            this.iRound(4.9F, 7.7F, 2.6F, 3.8F, 0.8F, 0.8F, 0.8F, 0.8F, color);
            break;
         case 1:
            this.iRoundStroke(0.6F, 0.6F, 10.8F, 10.8F, 2.6F, 1.2F, color);
            this.chevron(5.0F, 4.0F, 3.3F, 6.0F, 5.0F, 8.0F, 1.15F, color);
            this.chevron(7.0F, 4.0F, 8.7F, 6.0F, 7.0F, 8.0F, 1.15F, color);
            break;
         case 2:
            this.start();
            this.pt(0.6F, 3.6F);
            this.pt(0.6F, 11.4F);
            this.pt(9.8F, 11.4F);
            this.strokeOpen(1.15F, color);
            this.start();
            this.pt(2.7F, 1.2F);
            this.pt(5.6F, 1.2F);
            this.pt(6.8F, 2.6F);
            this.pt(11.4F, 2.6F);
            this.pt(11.4F, 9.4F);
            this.pt(2.7F, 9.4F);
            this.strokeClosed(1.15F, color);
            this.iCircle(6.1F, 6.5F, 1.25F, color);
            this.iCircle(7.7F, 5.8F, 1.6F, color);
            this.iCircle(9.1F, 6.7F, 1.1F, color);
            this.iRound(5.0F, 6.6F, 5.2F, 1.4F, 0.7F, 0.7F, 0.7F, 0.7F, color);
            break;
         case 3:
            this.iRoundStroke(0.6F, 0.7F, 10.8F, 8.3F, 1.8F, 1.2F, color);
            this.start();
            this.pt(2.4F, 8.9F);
            this.pt(1.4F, 11.5F);
            this.pt(4.9F, 8.9F);
            this.strokeOpen(1.15F, color);
            this.iLine(3.1F, 3.7F, 8.9F, 3.7F, 1.1F, color);
            this.iLine(3.1F, 6.1F, 7.0F, 6.1F, 1.1F, color);
            break;
         case 4:
            this.iCircle(8.5F, 3.4F, 2.0F, color);
            this.iRound(5.6F, 6.4F, 6.2F, 4.6F, 3.0F, 3.0F, 0.7F, 0.7F, color);
            this.iCircle(4.3F, 3.6F, 3.1F, cutout);
            this.iRound(-0.5F, 6.1F, 9.6F, 6.2F, 4.2F, 4.2F, 1.3F, 1.3F, cutout);
            this.iCircle(4.3F, 3.6F, 2.3F, color);
            this.iRound(0.3F, 6.9F, 8.0F, 4.6F, 3.4F, 3.4F, 0.7F, 0.7F, color);
            break;
         case 5:
            this.start();
            this.pt(0.6F, 3.2F);
            this.pt(0.6F, 11.4F);
            this.pt(8.8F, 11.4F);
            this.strokeOpen(1.2F, color);
            this.iRound(2.6F, 0.5F, 9.0F, 9.0F, 1.5F, 1.5F, 1.5F, 1.5F, color);
            this.iCircle(7.1F, 3.9F, 1.55F, cutout);
            this.iRound(4.4F, 6.3F, 5.4F, 3.2F, 2.5F, 2.5F, 0.0F, 0.0F, cutout);
            break;
         case 6:
            for (int i = 0; i < 6; i++) {
               this.tooth(6.0F, 6.0F, i * 60 + 30, 3.6F, 5.9F, 1.35F, color);
            }

            this.iRing(6.0F, 6.0F, 3.35F, 2.3F, color);
            break;
         default:
            this.iCircle(6.0F, 6.0F, 2.0F, color);
      }
   }

   void utilityIcon(int index, float cx, float cy, float size, int color, int cutout) {
      this.frame(cx - size * 0.5F, cy - size * 0.5F, size, 12.0F);
      switch (index) {
         case 0:
            this.start();
            this.pt(3.2F, 2.2F);
            this.pt(5.0F, 1.7F);
            this.pt(5.5F, 2.6F);
            this.pt(6.5F, 2.6F);
            this.pt(7.0F, 1.7F);
            this.pt(8.8F, 2.2F);
            this.pt(10.4F, 4.2F);
            this.pt(11.4F, 7.6F);
            this.pt(11.3F, 9.0F);
            this.pt(9.4F, 10.3F);
            this.pt(8.5F, 9.1F);
            this.pt(6.0F, 9.6F);
            this.pt(3.5F, 9.1F);
            this.pt(2.6F, 10.3F);
            this.pt(0.7F, 9.0F);
            this.pt(0.6F, 7.6F);
            this.pt(1.6F, 4.2F);
            this.fill(color);
            this.iCircle(4.4F, 6.5F, 1.05F, cutout);
            this.iCircle(7.6F, 6.5F, 1.05F, cutout);
            break;
         case 1:
            this.start();
            float r = 2.7F;

            for (int i = 0; i <= 14; i++) {
               float a = (200.0F + 200 * i / 14.0F) * (float) (Math.PI / 180.0);
               this.pt(6.0F + (float)Math.cos(a) * r, 3.9F + (float)Math.sin(a) * r);
            }

            this.pt(6.1F, 6.9F);
            this.pt(6.1F, 7.9F);
            this.strokeOpen(1.45F, color);
            this.iCircle(6.1F, 10.4F, 0.95F, color);
            break;
         case 2:
            this.iRoundStroke(0.6F, 1.4F, 10.8F, 9.2F, 1.8F, 1.15F, color);
            this.chevron(2.9F, 5.4F, 2.9F, 3.6F, 4.7F, 3.6F, 1.05F, color);
            this.chevron(9.1F, 6.6F, 9.1F, 8.4F, 7.3F, 8.4F, 1.05F, color);
            this.iLine(3.2F, 3.9F, 5.3F, 5.8F, 1.0F, color);
            this.iLine(8.8F, 8.1F, 6.7F, 6.2F, 1.0F, color);
            break;
         case 3:
            this.iArc(6.0F, 6.0F, 4.5F, 90.0F, 352.0F, 1.3F, color);
            this.chevron(8.7F, 4.3F, 10.5F, 6.1F, 12.0F, 4.1F, 1.2F, color);
            this.iCircle(8.4F, 8.4F, 0.62F, color);
            this.iCircle(10.1F, 8.4F, 0.62F, color);
            this.iCircle(8.4F, 10.1F, 0.62F, color);
            this.iCircle(10.1F, 10.1F, 0.62F, color);
            break;
         case 4:
            this.iArc(6.0F, 6.6F, 4.6F, 305.0F, 595.0F, 1.3F, color);
            this.iLine(6.0F, 0.8F, 6.0F, 5.8F, 1.3F, color);
            break;
         default:
            this.iCircle(6.0F, 6.0F, 2.0F, color);
      }
   }

   void logo(float x, float y, float width, int color) {
      this.frame(x, y, width, 49.0F);
      float stroke = 2.6F;
      this.iArc(16.4F, 15.4F, 6.2F, 175.0F, 300.0F, stroke, color);
      this.iArc(29.4F, 12.4F, 9.0F, 198.0F, 380.0F, stroke, color);
      this.iArc(41.4F, 18.6F, 5.8F, 220.0F, 450.0F, stroke, color);
      this.iLine(41.4F, 24.4F, 1.4F, 24.4F, stroke, color);
      this.iLine(3.6F, 20.4F, 30.6F, 20.4F, stroke, color);
      this.iLine(6.4F, 16.6F, 11.4F, 16.6F, stroke, color);
   }

   void magnifier(float x, float y, float size, int color) {
      this.frame(x, y, size, 12.0F);
      this.iRing(5.0F, 5.0F, 3.9F, 1.35F, color);
      this.iLine(7.9F, 7.9F, 11.0F, 11.0F, 1.45F, color);
   }

   void checkCircle(float cx, float cy, float diameter, float stroke, int color) {
      float r = diameter * 0.5F - stroke * 0.5F;
      this.ring(cx, cy, r, stroke, color);
      float u = diameter / 23.0F;
      this.count = 0;
      this.add(cx - 6.8F * u, cy + 0.8F * u);
      this.add(cx - 2.0F * u, cy + 5.2F * u);
      this.add(cx + 6.0F * u, cy - 3.2F * u);
      this.stroke(stroke, color, false);
      this.caps(stroke, color);
   }

   void dots(float cx, float cy, float diameter, float pitch, int color) {
      float r = diameter * 0.5F;
      this.circle(cx, cy - pitch, r, color);
      this.circle(cx, cy, r, color);
      this.circle(cx, cy + pitch, r, color);
   }

   void chevronLeft(float cx, float cy, float size, float stroke, int color) {
      this.frame(cx - size * 0.5F, cy - size * 0.5F, size, 12.0F);
      this.chevron(7.6F, 2.4F, 4.0F, 6.0F, 7.6F, 9.6F, stroke / this.k, color);
   }

   void chevronRight(float cx, float cy, float size, float stroke, int color) {
      this.frame(cx - size * 0.5F, cy - size * 0.5F, size, 12.0F);
      this.chevron(4.4F, 2.4F, 8.0F, 6.0F, 4.4F, 9.6F, stroke / this.k, color);
   }

   void chevronDown(float cx, float cy, float size, float stroke, float turn, int color) {
      float a = -90.0F * (1.0F - turn) * (float) (Math.PI / 180.0);
      float cos = (float)Math.cos(a);
      float sin = (float)Math.sin(a);
      float s = size * 0.3F;
      this.count = 0;
      this.rotated(cx, cy, -s, -s * 0.5F, cos, sin);
      this.rotated(cx, cy, 0.0F, s * 0.5F, cos, sin);
      this.rotated(cx, cy, s, -s * 0.5F, cos, sin);
      this.stroke(stroke, color, false);
      this.caps(stroke, color);
   }

   private void rotated(float cx, float cy, float x, float y, float cos, float sin) {
      this.add(cx + x * cos - y * sin, cy + x * sin + y * cos);
   }

   void close(float cx, float cy, float size, float stroke, int color) {
      float h = size * 0.5F;
      this.line(cx - h, cy - h, cx + h, cy + h, stroke, color);
      this.line(cx - h, cy + h, cx + h, cy - h, stroke, color);
   }

   void plus(float cx, float cy, float size, float stroke, int color) {
      float h = size * 0.5F;
      this.line(cx - h, cy, cx + h, cy, stroke, color);
      this.line(cx, cy - h, cx, cy + h, stroke, color);
   }

   void star(float cx, float cy, float radius, boolean filled, float stroke, int color) {
      this.count = 0;

      for (int i = 0; i < 10; i++) {
         float r = i % 2 == 0 ? radius : radius * 0.46F;
         float a = (-90 + i * 36) * (float) (Math.PI / 180.0);
         this.add(cx + (float)Math.cos(a) * r, cy + (float)Math.sin(a) * r);
      }

      if (filled) {
         this.fill(color);
      } else {
         this.stroke(stroke, color, true);
      }
   }

   void arrow(float cx, float cy, float size, boolean up, float stroke, int color) {
      float h = size * 0.5F;
      float d = up ? -1.0F : 1.0F;
      this.count = 0;
      this.add(cx - h, cy - d * h * 0.45F);
      this.add(cx, cy + d * h * 0.45F);
      this.add(cx + h, cy - d * h * 0.45F);
      this.stroke(stroke, color, false);
      this.caps(stroke, color);
   }

   void keyboard(float x, float y, float size, int color) {
      this.frame(x, y, size, 12.0F);
      this.iRoundStroke(0.6F, 2.4F, 10.8F, 7.4F, 1.6F, 1.1F, color);

      for (int i = 0; i < 4; i++) {
         this.iCircle(2.9F + i * 2.1F, 4.8F, 0.55F, color);
      }

      this.iLine(3.6F, 7.4F, 8.4F, 7.4F, 1.0F, color);
   }

   void send(float x, float y, float size, int color) {
      this.frame(x, y, size, 12.0F);
      this.start();
      this.pt(1.0F, 1.4F);
      this.pt(11.2F, 6.0F);
      this.pt(1.0F, 10.6F);
      this.pt(2.8F, 6.0F);
      this.fill(color);
   }

   void trash(float x, float y, float size, int color) {
      this.frame(x, y, size, 12.0F);
      this.iLine(1.4F, 2.8F, 10.6F, 2.8F, 1.1F, color);
      this.iLine(4.6F, 1.0F, 7.4F, 1.0F, 1.1F, color);
      this.start();
      this.pt(2.6F, 3.4F);
      this.pt(3.3F, 11.0F);
      this.pt(8.7F, 11.0F);
      this.pt(9.4F, 3.4F);
      this.strokeOpen(1.1F, color);
   }

   void folder(float x, float y, float size, int color) {
      this.frame(x, y, size, 12.0F);
      this.start();
      this.pt(0.8F, 1.8F);
      this.pt(4.4F, 1.8F);
      this.pt(5.6F, 3.2F);
      this.pt(11.2F, 3.2F);
      this.pt(11.2F, 10.4F);
      this.pt(0.8F, 10.4F);
      this.strokeClosed(1.15F, color);
   }

   void user(float x, float y, float size, int color) {
      this.frame(x, y, size, 12.0F);
      this.iCircle(6.0F, 3.6F, 2.6F, color);
      this.iRound(1.4F, 7.2F, 9.2F, 4.6F, 3.8F, 3.8F, 0.8F, 0.8F, color);
   }

   void check(float cx, float cy, float size, float stroke, int color) {
      float u = size / 12.0F;
      this.count = 0;
      this.add(cx - 4.4F * u, cy + 0.2F * u);
      this.add(cx - 1.4F * u, cy + 3.2F * u);
      this.add(cx + 4.4F * u, cy - 3.0F * u);
      this.stroke(stroke, color, false);
      this.caps(stroke, color);
   }
}
