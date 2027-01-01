package keystrokesmod.utility.shader.effects;

import io.github.raveninjection.client.render.AtlasText;
import java.awt.Color;
import java.util.Locale;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.PlayerSkinCache;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.font.FontManager;
import keystrokesmod.utility.shader.RoundedUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;

public final class SleekTargetHud {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static final float H = 40.0F;
   private static final float MIN_BAR_W = 96.0F;
   private static final float RADIUS = 8.0F;
   private static final float PAD = 6.0F;
   private static final float HEAD = 28.0F;
   private static final float HEAD_RADIUS = 3.5F;
   private static final float COLUMN_X = 40.0F;
   private static final float NAME_Y = 6.0F;
   private static final float HEALTH_Y = 17.75F;
   private static final float BAR_Y = 27.5F;
   private static final float BAR_H = 6.5F;
   private static final float BAR_RADIUS = 3.25F;
   private static final float NAME_SIZE = 11.5F;
   private static final float HEALTH_SIZE = 8.5F;
   private static final float WAVELENGTH = 58.0F;
   private static final float SPRING_K = 170.0F;
   private static final float SPRING_DAMPING = 0.72F;
   private static final float SPRING_STEP = 0.004166667F;
   private static final long TRAIL_HOLD_NANOS = 350000000L;
   private static final int GLASS = 1052692;
   private static final int GLASS_ALPHA = 184;
   private static final int TRACK_ALPHA = 36;
   private static final int HEALTH_TEXT = 14869218;
   private static final int ABSORPTION = 16773927;
   private final SliderSetting colorMode;
   private final ColorSetting color1;
   private final ColorSetting color2;
   private final SliderSetting gradientSpeed;
   private final ButtonSetting blur;
   private final ButtonSetting shadow;
   private float open;
   private float openVelocity;
   private float springRemainder;
   private long lastNanos;
   private boolean closed = true;
   private int lastEntityId = Integer.MIN_VALUE;
   private float shownHealth;
   private float shownAbsorption;
   private float trailRatio;
   private float lastRatio;
   private long trailHoldUntil;
   private float hurtAnim;
   private float phase;
   private float colorRatio = 1.0F;

   public SleekTargetHud(
      SliderSetting colorMode, ColorSetting color1, ColorSetting color2, SliderSetting gradientSpeed, ButtonSetting blur, ButtonSetting shadow
   ) {
      this.colorMode = colorMode;
      this.color1 = color1;
      this.color2 = color2;
      this.gradientSpeed = gradientSpeed;
      this.blur = blur;
      this.shadow = shadow;
   }

   public void reset() {
      this.open = 0.0F;
      this.openVelocity = 0.0F;
      this.springRemainder = 0.0F;
      this.lastNanos = 0L;
      this.closed = true;
      this.lastEntityId = Integer.MIN_VALUE;
      this.shownHealth = 0.0F;
      this.shownAbsorption = 0.0F;
      this.trailRatio = 0.0F;
      this.lastRatio = 0.0F;
      this.trailHoldUntil = 0L;
      this.hurtAnim = 0.0F;
      this.colorRatio = 1.0F;
   }

   public boolean isClosed() {
      return this.closed;
   }

   public float[] bounds(EntityLivingBase entity, int posX, int posY) {
      ScaledResolution sr = new ScaledResolution(mc);
      float width = this.cardWidth(nameOf(entity));
      float cx = sr.getScaledWidth() / 2.0F + posX;
      float cy = sr.getScaledHeight() / 2.0F + posY;
      return new float[]{cx - width / 2.0F, cy - 20.0F, cx + width / 2.0F, cy + 20.0F};
   }

   public void render(EntityLivingBase entity, boolean alive, boolean present, int posX, int posY) {
      if (entity != null) {
         long now = System.nanoTime();
         float dt = this.lastNanos == 0L ? 0.0F : clamp((float)(now - this.lastNanos) / 1.0E9F, 0.0F, 0.05F);
         this.lastNanos = now;
         this.stepSpring(alive ? 1.0F : 0.0F, dt);
         if (alive) {
            this.closed = false;
         } else if (this.open <= 0.01F) {
            this.open = 0.0F;
            this.openVelocity = 0.0F;
            this.springRemainder = 0.0F;
            this.closed = true;
            return;
         }

         float maxHealth = Math.max(1.0F, entity.getMaxHealth());
         float health = present ? Math.max(0.0F, entity.getHealth()) : 0.0F;
         float absorption = present ? Math.max(0.0F, entity.getAbsorptionAmount()) : 0.0F;
         float ratio = clamp(health / maxHealth, 0.0F, 1.0F);
         float hurtTarget = clamp((float)entity.hurtTime / Math.max(1, entity.maxHurtTime), 0.0F, 1.0F);
         if (entity.getEntityId() != this.lastEntityId) {
            this.lastEntityId = entity.getEntityId();
            this.shownHealth = health;
            this.shownAbsorption = absorption;
            this.trailRatio = ratio;
            this.lastRatio = ratio;
            this.trailHoldUntil = 0L;
            this.hurtAnim = hurtTarget;
         }

         this.shownHealth = this.shownHealth + (health - this.shownHealth) * ease(dt, 12.0F);
         if (Math.abs(health - this.shownHealth) < 0.01F) {
            this.shownHealth = health;
         }

         this.shownAbsorption = this.shownAbsorption + (absorption - this.shownAbsorption) * ease(dt, 12.0F);
         if (absorption <= 0.0F && this.shownAbsorption < 0.01F) {
            this.shownAbsorption = 0.0F;
         }

         float shownRatio = clamp(this.shownHealth / maxHealth, 0.0F, 1.0F);
         if (ratio < this.lastRatio - 1.0E-4F) {
            this.trailHoldUntil = now + 350000000L;
         }

         this.lastRatio = ratio;
         if (this.trailRatio < shownRatio) {
            this.trailRatio = shownRatio;
         } else if (now > this.trailHoldUntil) {
            this.trailRatio = this.trailRatio + (shownRatio - this.trailRatio) * ease(dt, 4.5F);
            if (Math.abs(this.trailRatio - shownRatio) < 0.001F) {
               this.trailRatio = shownRatio;
            }
         }

         this.hurtAnim = this.hurtAnim + (hurtTarget - this.hurtAnim) * ease(dt, hurtTarget > this.hurtAnim ? 40.0F : 14.0F);
         if (hurtTarget <= 0.0F && this.hurtAnim < 0.002F) {
            this.hurtAnim = 0.0F;
         }

         this.phase = this.phase + dt * 0.25F * (float)this.gradientSpeed.getInput();
         this.phase = this.phase - (float)Math.floor(this.phase);
         this.colorRatio = shownRatio;
         this.draw(entity, posX, posY, shownRatio);
      }
   }

   private void draw(EntityLivingBase entity, int posX, int posY, float shownRatio) {
      String name = nameOf(entity);
      AtlasText nameFont = FontManager.getTargetHudRenderer(11.5F);
      AtlasText healthFont = FontManager.getTargetHudRenderer("Inter", 8.5F);
      float nameWidth = nameFont.getStringWidth(name);
      float barMaxW = Math.max(96.0F, nameWidth + 6.0F);
      float width = 40.0F + barMaxW + 6.0F;
      ScaledResolution sr = new ScaledResolution(mc);
      float cx = sr.getScaledWidth() / 2.0F + posX;
      float cy = sr.getScaledHeight() / 2.0F + posY;
      float left = cx - width / 2.0F;
      float top = cy - 20.0F;
      float alpha = clamp(this.open, 0.0F, 1.0F);
      float scale = clamp(0.85F + 0.15F * this.open, 0.8F, 1.06F);
      int ia = Math.round(255.0F * alpha);
      if (ia > 0) {
         float sx = cx + (left - cx) * scale;
         float sy = cy + (top - cy) * scale;
         float sw = width * scale;
         float sh = 40.0F * scale;
         float sr8 = 8.0F * scale;
         if (this.shadow.isToggled() && GlowShader.get().isValid()) {
            GlowShader.get().startCapture();
            EspShaders.roundRect(sx, sy, sx + sw, sy + sh, sr8, RenderUtils.withAlpha(0, Math.round(200.0F * alpha)));
            GlowShader.get().render(2, 1.4F * Math.max(0.05F, alpha));
         }

         if (this.blur.isToggled() && Blur.get().isValid()) {
            Blur.get().startStencil();
            EspShaders.roundRect(sx, sy, sx + sw, sy + sh, sr8, RenderUtils.withAlpha(16777215, ia));
            Blur.get().render(2, 2.0F);
         }

         RoundedUtils.drawRound(sx, sy, sw, sh, sr8, RenderUtils.withAlpha(1052692, Math.round(184.0F * alpha)));
         this.drawHead(entity, name, nameFont, left + 6.0F + 14.0F, top + 6.0F + 14.0F, cx, cy, scale, alpha);
         float barX = left + 40.0F;
         float barY = top + 27.5F;
         int barLeft = this.colorAt(-this.phase);
         int barRight = this.colorAt(0.3F - this.phase);
         int trailA = Math.round(191.25F * alpha);
         int index = RenderUtils.withAlpha(16777215, Math.round(36.0F * alpha));
         this.capsule(barX, barY, barMaxW, cx, cy, scale, index, index);
         this.capsule(
            barX,
            barY,
            barMaxW * clamp(this.trailRatio, 0.0F, 1.0F),
            cx,
            cy,
            scale,
            RenderUtils.withAlpha(barLeft, trailA),
            RenderUtils.withAlpha(barRight, trailA)
         );
         this.capsule(barX, barY, barMaxW * shownRatio, cx, cy, scale, RenderUtils.withAlpha(barLeft, ia), RenderUtils.withAlpha(barRight, ia));
         if (this.shownAbsorption > 0.01F) {
            float maxHealth = Math.max(1.0F, entity.getMaxHealth());
            int abs = RenderUtils.withAlpha(16773927, ia);
            this.capsule(barX, barY, barMaxW * clamp(this.shownAbsorption / maxHealth, 0.0F, 1.0F), cx, cy, scale, abs, abs);
         }

         if (ia >= 4) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(cx, cy, 0.0F);
            GlStateManager.scale(scale, scale, 1.0F);
            GlStateManager.translate(-cx, -cy, 0.0F);
            int textAlpha = ia;
            float textX = left + 40.0F;
            nameFont.drawGlyphString(
               name,
               textX,
               top + 6.0F,
               (ch, xOffset, glyphWidth, formatting) -> RenderUtils.withAlpha(this.colorAt((xOffset + glyphWidth * 0.5F) / 58.0F - this.phase), textAlpha),
               false
            );
            healthFont.drawString(String.format("%.1f", this.shownHealth), textX, top + 17.75F, RenderUtils.withAlpha(14869218, textAlpha), false);
            GlStateManager.popMatrix();
         }

         restoreState();
      }
   }

   private void drawHead(EntityLivingBase entity, String name, AtlasText font, float hcx, float hcy, float cx, float cy, float scale, float alpha) {
      float headScale = 1.0F - 0.06F * this.hurtAnim;
      float half = 14.0F * headScale;
      float x = cx + (hcx - half - cx) * scale;
      float y = cy + (hcy - half - cy) * scale;
      float size = 28.0F * headScale * scale;
      float radius = 3.5F * headScale * scale;
      float g = 1.0F - 0.4F * this.hurtAnim;
      float b = 1.0F - 0.44F * this.hurtAnim;
      ResourceLocation skin = this.skinOf(entity, name);
      if (skin != null) {
         mc.getTextureManager().bindTexture(skin);
         RoundedUtils.drawRoundTexturedUV(x, y, size, size, radius, 0.125F, 0.125F, 0.25F, 0.25F, 1.0F, g, b, alpha);
         RoundedUtils.drawRoundTexturedUV(x, y, size, size, radius, 0.625F, 0.125F, 0.75F, 0.25F, 1.0F, g, b, alpha);
      } else {
         int ia = Math.round(255.0F * alpha);
         int top = RenderUtils.withAlpha(tint(this.colorAt(-this.phase), g, b), ia);
         int bottom = RenderUtils.withAlpha(tint(this.colorAt(0.5F - this.phase), g, b), ia);
         RoundedUtils.drawGradientRound(x, y, size, size, radius, bottom, top, bottom, top);
         if (ia >= 4 && !name.isEmpty()) {
            String initial = name.substring(0, 1).toUpperCase(Locale.ROOT);
            float textW = font.getStringWidth(initial);
            float textH = font.getFontHeight();
            GlStateManager.pushMatrix();
            GlStateManager.translate(cx, cy, 0.0F);
            GlStateManager.scale(scale, scale, 1.0F);
            GlStateManager.translate(-cx, -cy, 0.0F);
            font.drawString(initial, hcx - textW / 2.0F, hcy - textH / 2.0F, RenderUtils.withAlpha(16777215, ia), false);
            GlStateManager.popMatrix();
         }
      }
   }

   private ResourceLocation skinOf(EntityLivingBase entity, String name) {
      if (entity instanceof AbstractClientPlayer) {
         return ((AbstractClientPlayer)entity).getLocationSkin();
      } else {
         return entity instanceof EntityPlayer ? PlayerSkinCache.getSkin(name, null) : null;
      }
   }

   private void capsule(float x, float y, float w, float cx, float cy, float scale, int left, int right) {
      if (!(w < 0.5F)) {
         float tx = cx + (x - cx) * scale;
         float ty = cy + (y - cy) * scale;
         float radius = Math.min(3.25F, w * 0.5F) * scale;
         RoundedUtils.drawGradientRound(tx, ty, w * scale, 6.5F * scale, radius, left, left, right, right);
      }
   }

   private void stepSpring(float goal, float dt) {
      float damping = 2.0F * (float)Math.sqrt(170.0) * 0.72F;

      for (this.springRemainder += dt; this.springRemainder >= 0.004166667F; this.springRemainder -= 0.004166667F) {
         float acceleration = 170.0F * (goal - this.open) - damping * this.openVelocity;
         this.openVelocity += acceleration * 0.004166667F;
         this.open = this.open + this.openVelocity * 0.004166667F;
      }
   }

   private int colorAt(float u) {
      float wave = 0.5F + 0.5F * (float)Math.cos((Math.PI * 2) * u);
      switch ((int)this.colorMode.getInput()) {
         case 1:
            return 0xFF000000 | this.color1.getRGB();
         case 2:
            return Theme.blendRgb(this.color1.getRGB(), this.color2.getRGB(), wave);
         case 3:
            return Color.HSBtoRGB(this.colorRatio * 0.33F, 0.55F, 0.88F + 0.08F * wave);
         case 4:
            return Color.HSBtoRGB(fraction(u * 0.5F), 0.45F, 1.0F);
         case 5:
            float hue = fraction(u * 0.5F);
            if (hue > 0.5F) {
               hue = 1.0F - hue;
            }

            return Color.HSBtoRGB(hue + 0.5F, 0.5F, 1.0F);
         default:
            int[] theme = Theme.getGradients(Theme.DEFAULT_THEME_INDEX);
            return theme[0] == 0 && theme[1] == 0 ? Theme.blendRgb(this.color1.getRGB(), this.color2.getRGB(), wave) : Theme.blendRgb(theme[0], theme[1], wave);
      }
   }

   private float cardWidth(String name) {
      AtlasText font = FontManager.getTargetHudRenderer(11.5F);
      return 40.0F + Math.max(96.0F, font.getStringWidth(name) + 6.0F) + 6.0F;
   }

   private static String nameOf(EntityLivingBase entity) {
      if (entity == null) {
         return "";
      }

      String stripped = EnumChatFormatting.getTextWithoutFormattingCodes(entity.getName());
      return stripped == null ? "" : stripped;
   }

   private static int tint(int rgb, float g, float b) {
      int red = rgb >> 16 & 0xFF;
      int green = Math.round((rgb >> 8 & 0xFF) * g);
      int blue = Math.round((rgb & 0xFF) * b);
      return red << 16 | green << 8 | blue;
   }

   private static void restoreState() {
      RenderUtils.resetColor();
      GlStateManager.enableTexture2D();
      GlStateManager.enableAlpha();
      GlStateManager.alphaFunc(516, 0.1F);
      GlStateManager.enableBlend();
      GlStateManager.blendFunc(770, 771);
      GlStateManager.bindTexture(0);
      GlStateManager.disableBlend();
   }

   private static float ease(float dt, float rate) {
      return 1.0F - (float)Math.exp(-dt * rate);
   }

   private static float fraction(float value) {
      return value - (float)Math.floor(value);
   }

   private static float clamp(float value, float min, float max) {
      return value < min ? min : Math.min(value, max);
   }
}
