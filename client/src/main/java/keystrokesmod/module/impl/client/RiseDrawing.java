package keystrokesmod.module.impl.client;

import io.github.raveninjection.client.render.GuiBatch;
import keystrokesmod.module.Module.category;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;

final class RiseDrawing {
   private static final GuiBatch icons = new GuiBatch();

   private RiseDrawing() {
   }

   static void guiIcon(float x, float y, int color) {
      icons.begin();
      icons.categoryIcon(category.client, x, y, 8.0F, color);
      icons.end();
   }

   static void line(double x1, double y1, double x2, double y2, float width, int color) {
      begin(width, (color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F, (color & 0xFF) / 255.0F, (color >>> 24 & 0xFF) / 255.0F);
      GL11.glBegin(1);
      GL11.glVertex2d(x1, y1);
      GL11.glVertex2d(x2, y2);
      GL11.glEnd();
      end();
   }

   static void circleOutline(float x, float y, float radius, int segments, float width, float red, float green, float blue, float alpha) {
      begin(width, red, green, blue, alpha);
      GL11.glBegin(2);

      for (int i = 0; i < segments; i++) {
         double angle = (Math.PI * 2) * i / segments;
         GL11.glVertex2d(x + Math.cos(angle) * radius, y + Math.sin(angle) * radius);
      }

      GL11.glEnd();
      end();
   }

   private static void begin(float width, float red, float green, float blue, float alpha) {
      GlStateManager.disableTexture2D();
      GlStateManager.enableBlend();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      GlStateManager.color(red, green, blue, alpha);
      GL11.glEnable(2848);
      GL11.glLineWidth(width);
   }

   private static void end() {
      GL11.glDisable(2848);
      GL11.glLineWidth(1.0F);
      GlStateManager.enableTexture2D();
      GlStateManager.disableBlend();
      GlStateManager.resetColor();
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
   }
}
