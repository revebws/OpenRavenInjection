package keystrokesmod.module.impl.client;

import keystrokesmod.module.ModuleManager;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.font.FontManager;
import keystrokesmod.utility.font.RavenFontRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;

final class RiseText {
   private static RavenFontRenderer cached;
   private static long generation = -1L;
   private static int density;
   private static int cachedDensity;
   private static float fontScale;

   private RiseText() {
   }

   static void beginFrame() {
      density = new ScaledResolution(Minecraft.getMinecraft()).getScaleFactor();
   }

   static RavenFontRenderer renderer() {
      float scale = ModuleManager.rise == null ? 1.0F : (float)ModuleManager.rise.fontScale.getInput();
      if (density == 0) {
         beginFrame();
      }

      long nextGeneration = FontManager.getGeneration();
      if (cached == null || cachedDensity != density || fontScale != scale || generation != nextGeneration) {
         cached = FontManager.getRiseRenderer(scale);
         cachedDensity = density;
         fontScale = scale;
         generation = nextGeneration;
      }

      return cached;
   }

   static float width(String text, float scale) {
      return (renderer().getStringWidth(text) + Utils.getBoldWidth(text)) * scale;
   }

   static float height(float scale) {
      return 9.0F * scale;
   }

   static void draw(String text, float x, float y, float scale, int color, boolean shadow) {
      GlStateManager.pushMatrix();

      try {
         GlStateManager.translate(x, y, 0.0F);
         GlStateManager.scale(scale, scale, 1.0F);
         renderer().drawString(text, 0.0F, 0.0F, color, shadow);
      } finally {
         GlStateManager.popMatrix();
      }
   }
}
