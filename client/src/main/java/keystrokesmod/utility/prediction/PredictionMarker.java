package keystrokesmod.utility.prediction;

import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.shader.effects.Render3D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import org.lwjgl.opengl.GL11;

public final class PredictionMarker {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static final double MOVE_THRESHOLD = 0.6;
   private EntityPlayer target;
   private AxisAlignedBB box;
   private float fade;
   private long frame;
   private int locked;

   public void reset() {
      this.target = null;
      this.box = null;
      this.fade = 0.0F;
      this.frame = 0L;
      this.locked = 0;
   }

   public void lock(EntityPlayer player, AxisAlignedBB spot, int ticks) {
      if (this.box == null || this.target != player || MovementPredictor.center(this.box).distanceTo(MovementPredictor.center(spot)) > 0.6) {
         this.fade = 0.0F;
         this.box = spot;
      }

      this.target = player;
      this.locked = Math.max(0, ticks);
   }

   public void release() {
      this.locked = 0;
      this.target = null;
   }

   public boolean locked() {
      return this.locked > 0;
   }

   public void hide() {
      if (this.locked > 0) {
         this.locked--;
      } else {
         this.target = null;
      }
   }

   public void show(EntityPlayer player, AxisAlignedBB next) {
      if (this.locked > 0) {
         this.locked--;
      } else {
         boolean moved = this.box == null || this.target != player || MovementPredictor.center(this.box).distanceTo(MovementPredictor.center(next)) > 0.6;
         if (moved) {
            if (this.target != null) {
               this.fade = 0.0F;
            }

            this.box = next;
         }

         this.target = player;
      }
   }

   public void follow(EntityPlayer player, AxisAlignedBB next) {
      if (this.locked > 0) {
         this.locked--;
      } else {
         if (this.target != null && this.target != player) {
            this.fade = 0.0F;
         }

         this.box = next;
         this.target = player;
      }
   }

   public void render(float partialTicks, boolean enabled, int color, double sizePercent) {
      long now = System.nanoTime();
      float elapsed = this.frame == 0L ? 0.0F : Math.min(0.1F, (float)(now - this.frame) / 1.0E9F);
      this.frame = now;
      boolean visible = enabled && this.target != null && this.box != null && mc.thePlayer != null;
      this.fade = Math.max(0.0F, Math.min(1.0F, this.fade + (visible ? elapsed / 0.25F : -elapsed / 0.3F)));
      if (!(this.fade <= 0.0F) && this.box != null && mc.thePlayer != null) {
         RenderManager manager = mc.getRenderManager();
         double ox = this.box.minX - manager.viewerPosX;
         double oy = this.box.minY - manager.viewerPosY;
         double oz = this.box.minZ - manager.viewerPosZ;
         double scale = sizePercent / 100.0;
         double width = this.box.maxX - this.box.minX;
         double height = this.box.maxY - this.box.minY;
         double depth = this.box.maxZ - this.box.minZ;
         double cx = ox + width * 0.5;
         double cy = oy + height * 0.5;
         double cz = oz + depth * 0.5;
         double halfX = width * 0.5 * scale;
         double halfY = height * 0.5 * scale;
         double halfZ = depth * 0.5 * scale;
         AxisAlignedBB drawn = new AxisAlignedBB(cx - halfX, cy - halfY, cz - halfZ, cx + halfX, cy + halfY, cz + halfZ);
         double wave = Math.sin(now / 1.0E9 * Math.PI * 2.0 / 1.2);
         float alpha = 0.37F * this.fade * (0.65F + 0.35F * (float)(0.5 + 0.5 * wave));
         GL11.glPushMatrix();
         GL11.glBlendFunc(770, 771);
         GL11.glEnable(3042);
         GL11.glDisable(3553);
         GL11.glDisable(2929);
         GL11.glDepthMask(false);
         Render3D.filledBox(drawn, (color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F, (color & 0xFF) / 255.0F, alpha);
         RenderUtils.resetColor();
         GL11.glEnable(3553);
         GL11.glEnable(2929);
         GL11.glDepthMask(true);
         GL11.glDisable(3042);
         GL11.glPopMatrix();
      }
   }

   public static String[] themeNames() {
      String[] names = new String[Theme.CLIENT_THEMES.length + 1];
      names[0] = "Client";
      System.arraycopy(Theme.CLIENT_THEMES, 0, names, 1, Theme.CLIENT_THEMES.length);
      return names;
   }

   public static boolean custom(SliderSetting theme) {
      return themeIndex(theme) == Theme.Custom.ordinal();
   }

   public static int color(SliderSetting theme, ColorSetting customColor) {
      int index = themeIndex(theme);
      return index == Theme.Custom.ordinal() ? customColor.getRGB() : Theme.getGradient(index, 0.0);
   }

   private static int themeIndex(SliderSetting theme) {
      int index = (int)theme.getInput();
      return index <= 0 ? Theme.DEFAULT_THEME_INDEX : Math.min(index, Theme.CLIENT_THEMES.length);
   }
}
