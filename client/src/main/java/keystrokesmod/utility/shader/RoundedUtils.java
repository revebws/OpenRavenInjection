package keystrokesmod.utility.shader;

import java.awt.Color;
import keystrokesmod.utility.RenderUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;

public class RoundedUtils {
   public static ShaderUtils roundedShader = new ShaderUtils("roundedRect");
   public static ShaderUtils roundedOutlineShader = new ShaderUtils("roundRectOutline");
   private static final ShaderUtils roundedTexturedShader = new ShaderUtils("roundRectTexture");
   private static final ShaderUtils roundedTexturedUvShader = new ShaderUtils("roundRectTextureUV");
   private static final ShaderUtils roundedGradientShader = new ShaderUtils("roundedRectGradient");
   private static final ShaderUtils roundedRectRiseShader = new ShaderUtils("roundedRectRise");
   private static final int ARC_STEPS = 8;
   private static final int ARC_STRIDE = 9;
   private static final float[] ARC_COS = new float[36];
   private static final float[] ARC_SIN = new float[36];

   public static void drawRound(float x, float y, float width, float height, float radius, Color color) {
      drawRound(x, y, width, height, radius, false, color);
   }

   public static void drawGradientHorizontal(float x, float y, float width, float height, float radius, Color left, Color right) {
      drawGradientRound(x, y, width, height, radius, left, left, right, right);
   }

   public static void drawGradientVertical(float x, float y, float width, float height, float radius, Color top, Color bottom) {
      drawGradientRound(x, y, width, height, radius, bottom, top, bottom, top);
   }

   public static void drawGradientCornerLR(float x, float y, float width, float height, float radius, Color topLeft, Color bottomRight) {
      Color mixedColor = RenderUtils.interpolateColorC(topLeft, bottomRight, 0.5F);
      drawGradientRound(x, y, width, height, radius, mixedColor, topLeft, bottomRight, mixedColor);
   }

   public static void drawGradientCornerRL(float x, float y, float width, float height, float radius, Color bottomLeft, Color topRight) {
      Color mixedColor = RenderUtils.interpolateColorC(topRight, bottomLeft, 0.5F);
      drawGradientRound(x, y, width, height, radius, bottomLeft, mixedColor, mixedColor, topRight);
   }

   public static void drawRound(float x, float y, float width, float height, float radius, int color) {
      drawRound(x, y, width, height, radius, false, color);
   }

   public static void drawRound(float x, float y, float width, float height, float radius, boolean blur, int color) {
      if (!roundedShader.isValid()) {
         drawFallbackRoundedRect(x, y, width, height, radius, color, true, true, true, true);
      } else {
         RenderUtils.resetColor();
         GlStateManager.enableBlend();
         GlStateManager.blendFunc(770, 771);
         GL11.glBlendFunc(770, 771);
         RenderUtils.setAlphaLimit(0.0F);
         roundedShader.init();
         setupRoundedRectUniforms(x, y, width, height, radius, roundedShader);
         roundedShader.setUniformi("blur", blur ? 1 : 0);
         roundedShader.setUniformf("color", getRed(color), getGreen(color), getBlue(color), getAlpha(color));
         ShaderUtils.drawQuads(x - 1.0F, y - 1.0F, width + 2.0F, height + 2.0F);
         roundedShader.unload();
         GlStateManager.disableBlend();
      }
   }

   public static void drawGradientRound(
      float x, float y, float width, float height, float radius, Color bottomLeft, Color topLeft, Color bottomRight, Color topRight
   ) {
      drawGradientRound(x, y, width, height, radius, bottomLeft.getRGB(), topLeft.getRGB(), bottomRight.getRGB(), topRight.getRGB());
   }

   public static void drawGradientRound(float x, float y, float width, float height, float radius, int bottomLeft, int topLeft, int bottomRight, int topRight) {
      if (!roundedGradientShader.isValid()) {
         drawFallbackGradientRoundedRect(x, y, width, height, radius, bottomLeft, topLeft, bottomRight, topRight);
      } else {
         RenderUtils.setAlphaLimit(0.0F);
         RenderUtils.resetColor();
         GlStateManager.enableBlend();
         GlStateManager.blendFunc(770, 771);
         roundedGradientShader.init();
         setupRoundedRectUniforms(x, y, width, height, radius, roundedGradientShader);
         roundedGradientShader.setUniformf("color1", getRed(topLeft), getGreen(topLeft), getBlue(topLeft), getAlpha(topLeft));
         roundedGradientShader.setUniformf("color2", getRed(bottomLeft), getGreen(bottomLeft), getBlue(bottomLeft), getAlpha(bottomLeft));
         roundedGradientShader.setUniformf("color3", getRed(topRight), getGreen(topRight), getBlue(topRight), getAlpha(topRight));
         roundedGradientShader.setUniformf("color4", getRed(bottomRight), getGreen(bottomRight), getBlue(bottomRight), getAlpha(bottomRight));
         ShaderUtils.drawQuads(x - 1.0F, y - 1.0F, width + 2.0F, height + 2.0F);
         roundedGradientShader.unload();
         GlStateManager.disableBlend();
      }
   }

   public static void drawRound(float x, float y, float width, float height, float radius, boolean blur, Color color) {
      drawRound(x, y, width, height, radius, blur, color.getRGB());
   }

   public static void drawRoundOutline(float x, float y, float width, float height, float radius, float outlineThickness, Color color, Color outlineColor) {
      if (!roundedOutlineShader.isValid()) {
         drawFallbackRoundedOutline(x, y, width, height, radius, outlineThickness, color.getRGB(), outlineColor.getRGB());
      } else {
         RenderUtils.resetColor();
         GlStateManager.enableBlend();
         GlStateManager.blendFunc(770, 771);
         GL11.glBlendFunc(770, 771);
         RenderUtils.setAlphaLimit(0.0F);
         roundedOutlineShader.init();
         ScaledResolution sr = new ScaledResolution(Minecraft.getMinecraft());
         setupRoundedRectUniforms(x, y, width, height, radius, roundedOutlineShader);
         roundedOutlineShader.setUniformf("outlineThickness", outlineThickness * sr.getScaleFactor());
         roundedOutlineShader.setUniformf("color", color.getRed() / 255.0F, color.getGreen() / 255.0F, color.getBlue() / 255.0F, color.getAlpha() / 255.0F);
         roundedOutlineShader.setUniformf(
            "outlineColor", outlineColor.getRed() / 255.0F, outlineColor.getGreen() / 255.0F, outlineColor.getBlue() / 255.0F, outlineColor.getAlpha() / 255.0F
         );
         ShaderUtils.drawQuads(
            x - (2.0F + outlineThickness), y - (2.0F + outlineThickness), width + (4.0F + outlineThickness * 2.0F), height + (4.0F + outlineThickness * 2.0F)
         );
         roundedOutlineShader.unload();
         GlStateManager.disableBlend();
      }
   }

   public static void drawRoundTextured(float x, float y, float width, float height, float radius, float alpha) {
      if (!roundedTexturedShader.isValid()) {
         drawTextureQuad(x, y, width, height, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F, alpha);
      } else {
         RenderUtils.resetColor();
         RenderUtils.setAlphaLimit(0.0F);
         GlStateManager.enableBlend();
         GlStateManager.blendFunc(770, 771);
         roundedTexturedShader.init();
         roundedTexturedShader.setUniformi("textureIn", 0);
         setupRoundedRectUniforms(x, y, width, height, radius, roundedTexturedShader);
         roundedTexturedShader.setUniformf("alpha", alpha);
         ShaderUtils.drawQuads(x - 1.0F, y - 1.0F, width + 2.0F, height + 2.0F);
         roundedTexturedShader.unload();
         GlStateManager.disableBlend();
      }
   }

   public static void drawRoundTexturedUV(float x, float y, float width, float height, float radius, float u0, float v0, float u1, float v1, int argb) {
      drawRoundTexturedUV(x, y, width, height, radius, u0, v0, u1, v1, getRed(argb), getGreen(argb), getBlue(argb), getAlpha(argb));
   }

   public static void drawRoundTexturedUV(
      float x, float y, float width, float height, float radius, float u0, float v0, float u1, float v1, float r, float g, float b, float a
   ) {
      ScaledResolution sr = new ScaledResolution(Minecraft.getMinecraft());
      drawRoundTexturedUV(x, y, width, height, radius, sr.getScaleFactor(), u0, v0, u1, v1, r, g, b, a);
   }

   public static void drawRoundTexturedUV(
      float x, float y, float width, float height, float radius, float pixelScale, float u0, float v0, float u1, float v1, float r, float g, float b, float a
   ) {
      if (!(width <= 0.0F) && !(height <= 0.0F) && !(a <= 0.0F)) {
         if (!roundedTexturedUvShader.isValid()) {
            drawTextureQuad(x, y, width, height, u0, v0, u1, v1, r, g, b, a);
         } else {
            float safeScale = Math.max(1.0F, pixelScale);
            RenderUtils.resetColor();
            RenderUtils.setAlphaLimit(0.0F);
            GlStateManager.setActiveTexture(33984);
            GlStateManager.enableTexture2D();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            roundedTexturedUvShader.init();
            roundedTexturedUvShader.setUniformi("textureIn", 0);
            roundedTexturedUvShader.setUniformf("rectSize", width * safeScale, height * safeScale);
            roundedTexturedUvShader.setUniformf("radius", radius * safeScale);
            roundedTexturedUvShader.setUniformf("uvRect", u0, v0, u1, v1);
            roundedTexturedUvShader.setUniformf("color", r, g, b, a);
            ShaderUtils.drawQuads(x, y, width, height);
            roundedTexturedUvShader.unload();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            GlStateManager.disableBlend();
         }
      }
   }

   private static void setupRoundedRectUniforms(float x, float y, float width, float height, float radius, ShaderUtils roundedTexturedShader) {
      ScaledResolution sr = new ScaledResolution(Minecraft.getMinecraft());
      roundedTexturedShader.setUniformf(
         "location", x * sr.getScaleFactor(), Minecraft.getMinecraft().displayHeight - height * sr.getScaleFactor() - y * sr.getScaleFactor()
      );
      roundedTexturedShader.setUniformf("rectSize", width * sr.getScaleFactor(), height * sr.getScaleFactor());
      roundedTexturedShader.setUniformf("radius", radius * sr.getScaleFactor());
   }

   public static void drawRoundedRectRise(
      float x, float y, float width, float height, float radius, int color, boolean leftTop, boolean rightTop, boolean rightBottom, boolean leftBottom
   ) {
      if (!roundedRectRiseShader.isValid()) {
         drawFallbackRoundedRect(x, y, width, height, radius, color, leftTop, rightTop, rightBottom, leftBottom);
      } else {
         GL11.glPushMatrix();
         GlStateManager.pushAttrib();
         roundedRectRiseShader.init();
         roundedRectRiseShader.setUniformf("u_size", width, height);
         roundedRectRiseShader.setUniformf("u_radius", radius);
         roundedRectRiseShader.setUniformf("u_color", getRed(color), getGreen(color), getBlue(color), getAlpha(color));
         roundedRectRiseShader.setUniformf("u_edges", leftTop ? 1.0F : 0.0F, rightTop ? 1.0F : 0.0F, rightBottom ? 1.0F : 0.0F, leftBottom ? 1.0F : 0.0F);
         GlStateManager.enableBlend();
         GlStateManager.blendFunc(770, 771);
         ShaderUtils.drawQuads(x, y, width, height);
         GlStateManager.disableBlend();
         roundedRectRiseShader.unload();
         GlStateManager.popAttrib();
         GL11.glPopMatrix();
      }
   }

   public static void drawRoundedRectRise(double x, double y, double width, double height, double radius, int color) {
      drawRoundedRectRise((float)x, (float)y, (float)width, (float)height, (float)radius, color, true, true, true, true);
   }

   public static void drawFallbackRoundedRect(
      float value, float value2, float value3, float value4, float value5, int index, boolean flag, boolean flag2, boolean flag3, boolean flag4
   ) {
      drawFallbackGradientRoundedRect(value, value2, value3, value4, value5, index, index, index, index, flag, flag2, flag3, flag4);
   }

   private static void drawFallbackGradientRoundedRect(
      float value, float value2, float value3, float value4, float value5, int index, int index2, int index3, int index4
   ) {
      drawFallbackGradientRoundedRect(value, value2, value3, value4, value5, index, index2, index3, index4, true, true, true, true);
   }

   private static void drawFallbackGradientRoundedRect(
      float value,
      float value2,
      float value3,
      float value4,
      float value5,
      int index,
      int index2,
      int index3,
      int index4,
      boolean flag,
      boolean flag2,
      boolean flag3,
      boolean flag4
   ) {
      if (!(value3 <= 0.0F) && !(value4 <= 0.0F) && ((index2 | index4 | index | index3) & 0xFF000000) != 0) {
         float value6 = clampRadius(value5, value3, value4);
         boolean flag5 = index2 != index4 || index2 != index || index2 != index3;
         boolean flag6 = GL11.glIsEnabled(3042);
         boolean flag7 = GL11.glIsEnabled(3553);
         boolean flag8 = GL11.glIsEnabled(3008);
         boolean flag9 = GL11.glIsEnabled(2884);
         int index5 = flag5 ? GL11.glGetInteger(2900) : 0;

         try {
            GlStateManager.disableTexture2D();
            GlStateManager.enableBlend();
            GlStateManager.disableAlpha();
            GlStateManager.disableCull();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            if (flag5) {
               GlStateManager.shadeModel(7425);
            }

            Tessellator tessellator = Tessellator.getInstance();
            WorldRenderer worldRenderer = tessellator.getWorldRenderer();
            worldRenderer.begin(6, DefaultVertexFormats.POSITION_COLOR);
            float value7 = flag ? value6 : 0.0F;
            if (!flag5) {
               float red = getRed(index2);
               float green = getGreen(index2);
               float blue = getBlue(index2);
               float alpha = getAlpha(index2);
               worldRenderer.pos(value + value3 * 0.5F, value2 + value4 * 0.5F, 0.0).color(red, green, blue, alpha).endVertex();

               for (int i = 0; i < 4; i++) {
                  float value8 = cornerRadius(value6, i, flag, flag2, flag3, flag4);
                  float value9 = cornerCenterX(value, value3, value8, i);
                  float value10 = cornerCenterY(value2, value4, value8, i);
                  if (value8 <= 0.001F) {
                     worldRenderer.pos(value9, value10, 0.0).color(red, green, blue, alpha).endVertex();
                  } else {
                     int index6 = i * 9;

                     for (int j = 0; j <= 8; j++) {
                        worldRenderer.pos(value9 + ARC_COS[index6 + j] * value8, value10 + ARC_SIN[index6 + j] * value8, 0.0)
                           .color(red, green, blue, alpha)
                           .endVertex();
                     }
                  }
               }

               worldRenderer.pos(value, value2 + value7, 0.0).color(red, green, blue, alpha).endVertex();
            } else {
               float red2 = getRed(index2);
               float green2 = getGreen(index2);
               float blue2 = getBlue(index2);
               float alpha2 = getAlpha(index2);
               float red3 = getRed(index4);
               float green3 = getGreen(index4);
               float blue3 = getBlue(index4);
               float alpha3 = getAlpha(index4);
               float red4 = getRed(index);
               float green4 = getGreen(index);
               float blue4 = getBlue(index);
               float alpha4 = getAlpha(index);
               float red5 = getRed(index3);
               float green5 = getGreen(index3);
               float blue5 = getBlue(index3);
               float alpha5 = getAlpha(index3);
               float value11 = 1.0F / value3;
               float value12 = 1.0F / value4;
               worldRenderer.pos(value + value3 * 0.5F, value2 + value4 * 0.5F, 0.0)
                  .color(
                     (red2 + red3 + red4 + red5) * 0.25F,
                     (green2 + green3 + green4 + green5) * 0.25F,
                     (blue2 + blue3 + blue4 + blue5) * 0.25F,
                     (alpha2 + alpha3 + alpha4 + alpha5) * 0.25F
                  )
                  .endVertex();

               for (int k = 0; k < 4; k++) {
                  float value13 = cornerRadius(value6, k, flag, flag2, flag3, flag4);
                  float value14 = cornerCenterX(value, value3, value13, k);
                  float value15 = cornerCenterY(value2, value4, value13, k);
                  if (value13 <= 0.001F) {
                     float value16 = Math.max(0.0F, Math.min(1.0F, (value14 - value) * value11));
                     float value17 = Math.max(0.0F, Math.min(1.0F, (value15 - value2) * value12));
                     worldRenderer.pos(value14, value15, 0.0)
                        .color(
                           bilerp(red2, red3, red4, red5, value16, value17),
                           bilerp(green2, green3, green4, green5, value16, value17),
                           bilerp(blue2, blue3, blue4, blue5, value16, value17),
                           bilerp(alpha2, alpha3, alpha4, alpha5, value16, value17)
                        )
                        .endVertex();
                  } else {
                     int index7 = k * 9;

                     for (int m = 0; m <= 8; m++) {
                        float value18 = value14 + ARC_COS[index7 + m] * value13;
                        float value19 = value15 + ARC_SIN[index7 + m] * value13;
                        float value20 = Math.max(0.0F, Math.min(1.0F, (value18 - value) * value11));
                        float value21 = Math.max(0.0F, Math.min(1.0F, (value19 - value2) * value12));
                        worldRenderer.pos(value18, value19, 0.0)
                           .color(
                              bilerp(red2, red3, red4, red5, value20, value21),
                              bilerp(green2, green3, green4, green5, value20, value21),
                              bilerp(blue2, blue3, blue4, blue5, value20, value21),
                              bilerp(alpha2, alpha3, alpha4, alpha5, value20, value21)
                           )
                           .endVertex();
                     }
                  }
               }

               float value22 = Math.max(0.0F, Math.min(1.0F, value7 * value12));
               worldRenderer.pos(value, value2 + value7, 0.0)
                  .color(red2 + (red4 - red2) * value22, green2 + (green4 - green2) * value22, blue2 + (blue4 - blue2) * value22, alpha2 + (alpha4 - alpha2) * value22)
                  .endVertex();
            }

            tessellator.draw();
         } finally {
            if (flag5) {
               GlStateManager.shadeModel(index5);
            }

            if (flag9) {
               GlStateManager.enableCull();
            } else {
               GlStateManager.disableCull();
            }

            if (flag8) {
               GlStateManager.enableAlpha();
            } else {
               GlStateManager.disableAlpha();
            }

            if (flag7) {
               GlStateManager.enableTexture2D();
            } else {
               GlStateManager.disableTexture2D();
            }

            if (!flag6) {
               GlStateManager.disableBlend();
            }

            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
         }
      }
   }

   private static void drawFallbackRoundedOutline(float value, float value2, float value3, float value4, float value5, float value6, int index, int index2) {
      if (!(value3 <= 0.0F) && !(value4 <= 0.0F)) {
         if ((index >>> 24 & 0xFF) > 0) {
            drawFallbackRoundedRect(value, value2, value3, value4, value5, index, true, true, true, true);
         }

         if (!(value6 <= 0.0F) && (index2 >>> 24 & 0xFF) != 0) {
            float value7 = clampRadius(value5, value3, value4);
            float value8 = value - value6;
            float value9 = value2 - value6;
            float value10 = value3 + value6 * 2.0F;
            float value11 = value4 + value6 * 2.0F;
            float value12 = value7 > 0.001F ? value7 + value6 : 0.0F;
            float alpha = getAlpha(index2);
            float red = getRed(index2);
            float green = getGreen(index2);
            float blue = getBlue(index2);
            boolean flag = GL11.glIsEnabled(3042);
            boolean flag2 = GL11.glIsEnabled(3553);
            boolean flag3 = GL11.glIsEnabled(3008);
            boolean flag4 = GL11.glIsEnabled(2884);

            try {
               GlStateManager.disableTexture2D();
               GlStateManager.enableBlend();
               GlStateManager.disableAlpha();
               GlStateManager.disableCull();
               GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
               Tessellator tessellator = Tessellator.getInstance();
               WorldRenderer worldRenderer = tessellator.getWorldRenderer();
               worldRenderer.begin(5, DefaultVertexFormats.POSITION_COLOR);
               int index3 = value12 > 0.001F ? 8 : 0;

               for (int i = 0; i < 4; i++) {
                  float value13 = cornerCenterX(value8, value10, value12, i);
                  float value14 = cornerCenterY(value9, value11, value12, i);
                  float value15 = cornerCenterX(value, value3, value7, i);
                  float value16 = cornerCenterY(value2, value4, value7, i);
                  int index4 = i * 9;

                  for (int j = 0; j <= index3; j++) {
                     float value17 = ARC_COS[index4 + j];
                     float value18 = ARC_SIN[index4 + j];
                     worldRenderer.pos(value13 + value17 * value12, value14 + value18 * value12, 0.0).color(red, green, blue, alpha).endVertex();
                     worldRenderer.pos(value15 + value17 * value7, value16 + value18 * value7, 0.0).color(red, green, blue, alpha).endVertex();
                  }
               }

               worldRenderer.pos(value8, value9 + value12, 0.0).color(red, green, blue, alpha).endVertex();
               worldRenderer.pos(value, value2 + value7, 0.0).color(red, green, blue, alpha).endVertex();
               tessellator.draw();
            } finally {
               if (flag4) {
                  GlStateManager.enableCull();
               } else {
                  GlStateManager.disableCull();
               }

               if (flag3) {
                  GlStateManager.enableAlpha();
               } else {
                  GlStateManager.disableAlpha();
               }

               if (flag2) {
                  GlStateManager.enableTexture2D();
               } else {
                  GlStateManager.disableTexture2D();
               }

               if (!flag) {
                  GlStateManager.disableBlend();
               }

               GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            }
         }
      }
   }

   private static float clampRadius(float value, float value2, float value3) {
      return Math.max(0.0F, Math.min(value, Math.min(value2, value3) * 0.5F));
   }

   private static float cornerRadius(float value, int index, boolean flag, boolean flag2, boolean flag3, boolean flag4) {
      switch (index) {
         case 0:
            return flag ? value : 0.0F;
         case 1:
            return flag2 ? value : 0.0F;
         case 2:
            return flag3 ? value : 0.0F;
         default:
            return flag4 ? value : 0.0F;
      }
   }

   private static float cornerCenterX(float value, float value2, float value3, int index) {
      return index != 1 && index != 2 ? value + value3 : value + value2 - value3;
   }

   private static float cornerCenterY(float value, float value2, float value3, int index) {
      return index != 2 && index != 3 ? value + value3 : value + value2 - value3;
   }

   private static float bilerp(float value, float value2, float value3, float value4, float value5, float value6) {
      float value7 = value + (value2 - value) * value5;
      float value8 = value3 + (value4 - value3) * value5;
      return value7 + (value8 - value7) * value6;
   }

   private static void drawTextureQuad(
      float value,
      float value2,
      float value3,
      float value4,
      float value5,
      float value6,
      float value7,
      float value8,
      float value9,
      float value10,
      float value11,
      float value12
   ) {
      if (!(value3 <= 0.0F) && !(value4 <= 0.0F) && !(value12 <= 0.0F)) {
         boolean flag = GL11.glIsEnabled(3042);
         boolean flag2 = GL11.glIsEnabled(3553);
         boolean flag3 = GL11.glIsEnabled(3008);

         try {
            GlStateManager.setActiveTexture(33984);
            GlStateManager.enableTexture2D();
            GlStateManager.enableBlend();
            GlStateManager.disableAlpha();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            GlStateManager.color(value9, value10, value11, value12);
            GL11.glBegin(7);
            GL11.glTexCoord2f(value5, value6);
            GL11.glVertex2f(value, value2);
            GL11.glTexCoord2f(value5, value8);
            GL11.glVertex2f(value, value2 + value4);
            GL11.glTexCoord2f(value7, value8);
            GL11.glVertex2f(value + value3, value2 + value4);
            GL11.glTexCoord2f(value7, value6);
            GL11.glVertex2f(value + value3, value2);
            GL11.glEnd();
         } finally {
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            if (flag3) {
               GlStateManager.enableAlpha();
            } else {
               GlStateManager.disableAlpha();
            }

            if (!flag2) {
               GlStateManager.disableTexture2D();
            }

            if (!flag) {
               GlStateManager.disableBlend();
            }
         }
      }
   }

   private static float getRed(int color) {
      return (color >> 16 & 0xFF) / 255.0F;
   }

   private static float getGreen(int color) {
      return (color >> 8 & 0xFF) / 255.0F;
   }

   private static float getBlue(int color) {
      return (color & 0xFF) / 255.0F;
   }

   private static float getAlpha(int color) {
      return (color >> 24 & 0xFF) / 255.0F;
   }

   static {
      for (int i = 0; i < 4; i++) {
         double amount = Math.PI + i * (Math.PI / 2);

         for (int j = 0; j <= 8; j++) {
            double amount2 = amount + (Math.PI / 2) * j / 8.0;
            int index = i * 9 + j;
            ARC_COS[index] = (float)Math.cos(amount2);
            ARC_SIN[index] = (float)Math.sin(amount2);
         }
      }
   }
}
