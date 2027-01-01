package io.github.raveninjection.client.gui.breeze;

import io.github.raveninjection.client.gui.breeze.BreezeLayout.Face;
import keystrokesmod.module.Module;

final class BreezeModuleCard {
   static final float STATE = 34.0F;
   static final float STRIP = 17.0F;
   static final float RADIUS = 7.0F;
   final Module module;
   private float hover;
   private float stripHover;
   private float enabled;
   private float press;
   private int bindCode = Integer.MIN_VALUE;
   private String bindLabel;

   BreezeModuleCard(Module module) {
      this.module = module;
      this.enabled = module.isEnabled() ? 1.0F : 0.0F;
   }

   void press() {
      this.press = 1.0F;
   }

   void animate(BreezeLayout ui, boolean hovered, boolean overStrip) {
      this.hover = ui.approach(this.hover, hovered ? 1.0F : 0.0F);
      this.stripHover = ui.approach(this.stripHover, overStrip ? 1.0F : 0.0F);
      this.enabled = BreezeLayout.animated() ? ui.approach(this.enabled, this.module.isEnabled() ? 1.0F : 0.0F) : (this.module.isEnabled() ? 1.0F : 0.0F);
      this.press = BreezeLayout.animated() ? Math.max(0.0F, this.press - ui.seconds * 6.0F) : 0.0F;
   }

   int zone(float mouseX, float mouseY, float x, float y, float w) {
      if (!BreezeLayout.inside(mouseX, mouseY, x, y, w, 39.5F)) {
         return 0;
      } else if (mouseX < x + 34.0F) {
         return 1;
      } else {
         return mouseX >= x + w - 17.0F ? 3 : 2;
      }
   }

   private String bind() {
      int code = this.module.getKeycode();
      if (code != this.bindCode) {
         this.bindCode = code;
         if (code == 0) {
            this.bindLabel = null;
         } else if (code >= 1000) {
            this.bindLabel = code == 1069 ? "WU" : (code == 1070 ? "WD" : "M" + (code - 999));
         } else {
            this.bindLabel = BreezeLayout.keyName(code);
         }
      }

      return this.bindLabel;
   }

   void drawShapes(BreezeLayout ui, float x, float y, float w) {
      BreezeIcons pen = ui.pen;
      float e = this.enabled;
      float lift = this.hover * 0.045F - this.press * 0.03F;
      int state = BreezePalette.mix(-14277591, -12303938, e);
      int body = BreezePalette.mix(-15066849, -14540503, e);
      int strip = BreezePalette.mix(-14343127, -14145747, e);
      body = lift >= 0.0F ? BreezePalette.mix(body, -1, lift) : BreezePalette.mix(body, -16777216, -lift);
      strip = BreezePalette.mix(strip, -1, this.stripHover * 0.06F);
      state = BreezePalette.mix(state, -1, this.hover * 0.025F);
      float h = 39.5F;
      float cy = y + h * 0.5F;
      pen.round(x, y, 34.0F, h, 7.0F, 0.0F, 0.0F, 7.0F, state);
      pen.rect(x + 34.0F, y, w - 34.0F - 17.0F, h, body);
      pen.round(x + w - 17.0F, y, 17.0F, h, 0.0F, 7.0F, 7.0F, 0.0F, strip);
      if (e > 0.02F) {
         pen.checkCircle(x + 17.0F, cy, 23.0F * (0.86F + 0.14F * e), 1.6F, BreezePalette.alpha(-2036993, e));
      }

      if (e < 0.98F) {
         pen.circle(x + 17.0F, cy, 2.6F, BreezePalette.alpha(-4147502, 1.0F - e));
      }

      pen.dots(x + w - 8.5F, cy, 2.6F, 7.2F, BreezePalette.mix(-4147503, -1971201, e));
      String bind = this.bind();
      if (bind != null) {
         Face name = ui.face(4, true);
         Face glyph = ui.face(0, true);
         float nameWidth = name.width(ui.trim(name, this.module.getDisplayName(), this.nameLimit(w, glyph, bind)));
         float badge = Math.max(10.5F, glyph.width(bind) + 5);
         pen.round(x + 39.0F + nameWidth + 5.5F, y + 8.2F, badge, 10.5F, 3.0F, -14080211);
      }
   }

   private float nameLimit(float w, Face glyph, String bind) {
      float available = w - 39.0F - 17.0F - 10.0F;
      return bind == null ? available : available - Math.max(10.5F, glyph.width(bind) + 5) - 6.0F;
   }

   void drawText(BreezeLayout ui, float x, float y, float w) {
      float e = this.enabled;
      Face name = ui.face(4, true);
      Face desc = ui.face(2, false);
      Face glyph = ui.face(0, true);
      String bind = this.bind();
      String title = ui.trim(name, this.module.getDisplayName(), this.nameLimit(w, glyph, bind));
      ui.text(name, title, x + 39.0F, y + 8.6F, BreezePalette.mix(-3225381, -1905926, e));
      if (bind != null) {
         float badge = Math.max(10.5F, glyph.width(bind) + 5);
         float bx = x + 39.0F + name.width(title) + 5.5F;
         ui.textCenter(glyph, bind, bx + badge * 0.5F, y + 13.45F, -12303938);
      }

      String description = ui.trim(desc, BreezeDescriptions.of(this.module), w - 39.0F - 17.0F - 10.0F);
      ui.text(desc, description, x + 39.0F, y + 21.8F, BreezePalette.mix(-9278846, -6252369, e));
   }
}
