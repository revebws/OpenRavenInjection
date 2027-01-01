package keystrokesmod.utility.shader.effects;

import io.github.raveninjection.client.render.UiTexture;
import java.util.Arrays;
import keystrokesmod.slinky.client.hook.GlStateScope;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;

public final class ModernHudBackground {
   private static final int[] TEXTURES = new int[6];
   private static int cachedWidth;
   private static int cachedHeight;
   private static float[] maskKey;
   private static int copyX;
   private static int copyTop;
   private static int width;
   private static int height;
   private static int scale;

   private ModernHudBackground() {
   }

   public static void draw(float value, float value2, float value3, float value4, float value5) {
      Minecraft minecraft = Minecraft.getMinecraft();
      scale = new ScaledResolution(minecraft).getScaleFactor();
      copyX = Math.max(0, (int)Math.floor(value * scale) - 48 & -4);
      copyTop = Math.max(0, (int)Math.floor(value2 * scale) - 48 & -4);
      width = Math.min(minecraft.displayWidth - copyX, ((int)Math.ceil(value3 * scale) + 51 & -4) - copyX) & -4;
      height = Math.min(minecraft.displayHeight - copyTop, ((int)Math.ceil(value4 * scale) + 51 & -4) - copyTop) & -4;
      if (width >= 4 && height >= 4) {
         try (GlStateScope glStateScope = GlStateScope.open()) {
            GlStateManager.setActiveTexture(33984);
            GlStateManager.enableTexture2D();
            GlStateManager.disableDepth();
            GlStateManager.depthMask(false);
            GlStateManager.disableLighting();
            GlStateManager.disableCull();
            GlStateManager.disableAlpha();
            GL11.glDisable(3089);
            GL11.glTexEnvi(8960, 8704, 8448);
            allocate();
            float[] values = new float[]{width, height, value * scale - copyX, value2 * scale - copyTop, value3 - value, value4 - value2, scale};
            if (!Arrays.equals(values, maskKey)) {
               byte[][] byteValues = HudKawase.masks(width, height, values[2], values[3], values[4], values[5], scale);
               UiTexture.uploadAlpha(TEXTURES[4], width, height, byteValues[0]);
               UiTexture.uploadAlpha(TEXTURES[5], width, height, byteValues[1]);
               maskKey = values;
            }

            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
            GlStateManager.color(0.0F, 0.0F, 0.0F, value5 * value5);
            quad(TEXTURES[5], width, height, 0.0F, 0.0F, false);
            copy(TEXTURES[0], width, height);
            float value6 = Math.max(0.001F, 2.0F * value5);
            pass(TEXTURES[0], TEXTURES[1], width / 2, height / 2, value6, HudKawase.DOWN);
            pass(TEXTURES[1], TEXTURES[2], width / 4, height / 4, value6, HudKawase.DOWN);
            pass(TEXTURES[2], TEXTURES[1], width / 2, height / 2, value6, HudKawase.UP);
            pass(TEXTURES[1], 0, width, height, value6, HudKawase.UP);
            GlStateManager.disableBlend();
            GlStateManager.colorMask(false, false, false, true);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            quad(TEXTURES[4], width, height, 0.0F, 0.0F, false);
            GlStateManager.colorMask(true, true, true, true);
            copy(TEXTURES[3], width, height);
            GlStateManager.disableBlend();
            quad(TEXTURES[0], width, height, 0.0F, 0.0F, true);
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
            quad(TEXTURES[3], width, height, 0.0F, 0.0F, true);
         }
      }
   }

   private static void allocate() {
      if (cachedWidth != width || cachedHeight != height) {
         for (int i = 0; i < TEXTURES.length; i++) {
            if (TEXTURES[i] == 0) {
               TEXTURES[i] = UiTexture.create();
            }

            int index = i == 1 ? 2 : (i == 2 ? 4 : 1);
            int index2 = width / index;
            int index3 = height / index;
            UiTexture.uploadAlpha(TEXTURES[i], index2, index3, new byte[index2 * index3]);
         }

         cachedWidth = width;
         cachedHeight = height;
         maskKey = null;
      }
   }

   private static void pass(int index, int index2, int index3, int index4, float value, float[][] values) {
      GlStateManager.disableBlend();

      for (int i = 0; i < values.length; i++) {
         float[] values2 = values[i];
         GlStateManager.color(values2[2], values2[2], values2[2], 1.0F);
         quad(index, index3, index4, values2[0] * value / index3, values2[1] * value / index4, true);
         if (i == 0) {
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(1, 1, 1, 1);
         }
      }

      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      if (index2 != 0) {
         copy(index2, index3, index4);
      }
   }

   private static void copy(int index, int index2, int index3) {
      GlStateManager.bindTexture(index);
      GL11.glCopyTexSubImage2D(3553, 0, 0, 0, copyX, Minecraft.getMinecraft().displayHeight - copyTop - index3, index2, index3);
   }

   private static void quad(int index, int index2, int index3, float value, float value2, boolean flag) {
      GlStateManager.bindTexture(index);
      float value3 = (float)copyX / scale;
      float value4 = (float)copyTop / scale;
      float value5 = value3 + (float)index2 / scale;
      float value6 = value4 + (float)index3 / scale;
      float value7 = flag ? 1.0F : 0.0F;
      float value8 = flag ? 0.0F : 1.0F;
      GL11.glBegin(7);
      GL11.glTexCoord2f(value, value7 + value2);
      GL11.glVertex2f(value3, value4);
      GL11.glTexCoord2f(value, value8 + value2);
      GL11.glVertex2f(value3, value6);
      GL11.glTexCoord2f(1.0F + value, value8 + value2);
      GL11.glVertex2f(value5, value6);
      GL11.glTexCoord2f(1.0F + value, value7 + value2);
      GL11.glVertex2f(value5, value4);
      GL11.glEnd();
   }

   public static void release() {
      for (int i = 0; i < TEXTURES.length; i++) {
         if (TEXTURES[i] != 0) {
            UiTexture.delete(TEXTURES[i]);
         }

         TEXTURES[i] = 0;
      }

      cachedHeight = 0;
      cachedWidth = 0;
      maskKey = null;
   }
}
