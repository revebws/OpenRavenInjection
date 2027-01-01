package keystrokesmod.module.impl.render;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.TickEvent.ClientTickEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import java.awt.Color;
import java.util.ArrayList;
import keystrokesmod.mixin.impl.accessor.IAccessorEntityRenderer;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import keystrokesmod.module.Module;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.RenderUtils.ProjectionContext;
import keystrokesmod.utility.font.FontManager;
import keystrokesmod.utility.font.RavenFontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.EntityPlayer;
import org.lwjgl.opengl.GL11;

public class Arrows extends Module {
   private SliderSetting arrow;
   private SliderSetting range;
   private SliderSetting radius;
   private SliderSetting font;
   private ButtonSetting teamColor;
   private ButtonSetting hideTeammates;
   private ButtonSetting renderFriends;
   private ButtonSetting renderEnemies;
   private ButtonSetting renderDistance;
   private ButtonSetting renderOnlyOffScreen;
   private int friendColor = new Color(0, 255, 0, 255).getRGB();
   private int enemyColor = new Color(255, 0, 0, 255).getRGB();
   private final ArrayList<Arrows.ArrowRenderState> renderStates = new ArrayList<>();
   private int renderStateCount = 0;
   private final ProjectionContext projection = new ProjectionContext();
   private final double[] projected = new double[3];
   private String[] arrowTypes = new String[]{"Caret", "Greater than", "Triangle"};

   public Arrows() {
      super("Arrows", Module.category.render);
      this.registerSetting(this.arrow = new SliderSetting("Arrow", 0, this.arrowTypes));
      this.registerSetting(this.radius = new SliderSetting("Circle radius", 50.0, 30.0, 200.0, 5.0));
      this.registerSetting(this.range = new SliderSetting("Range", " block", 200.0, 25.0, 300.0, 5.0));
      this.registerSetting(this.font = FontManager.createFontSetting("Font"));
      this.registerSetting(this.teamColor = new ButtonSetting("Team color", true));
      this.registerSetting(this.hideTeammates = new ButtonSetting("Hide teammates", true));
      this.registerSetting(this.renderFriends = new ButtonSetting("Render friends (green)", true));
      this.registerSetting(this.renderEnemies = new ButtonSetting("Render enemies (red)", true));
      this.registerSetting(this.renderDistance = new ButtonSetting("Render distance", true));
      this.registerSetting(this.renderOnlyOffScreen = new ButtonSetting("Render only offscreen", false));
   }

   @SubscribeEvent
   public void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         this.updateRenderStates();
      }
   }

   @SubscribeEvent
   public void onRenderTick(RenderTickEvent event) {
      if (event.phase == Phase.END) {
         if (!Utils.hudScreenOpen() && Utils.nullCheck()) {
            if (this.renderStateCount != 0) {
               ScaledResolution resolution = new ScaledResolution(mc);
               ((IAccessorEntityRenderer)mc.entityRenderer).callSetupCameraTransform(((IAccessorMinecraft)mc).getTimer().renderPartialTicks, 0);
               RenderUtils.captureProjectionContext(this.projection, resolution.getScaleFactor());
               mc.entityRenderer.setupOverlayRendering();
               RavenFontRenderer renderer = this.getArrowFontRenderer();

               try {
                  for (int i = 0; i < this.renderStateCount; i++) {
                     Arrows.ArrowRenderState renderState = this.renderStates.get(i);
                     if (renderState.player != null) {
                        this.renderIndicatorFor(renderState.player, renderState.color, event.renderTickTime, resolution, renderer);
                     }
                  }
               } catch (Exception exception) {
               }
            }
         }
      }
   }

   private void updateRenderStates() {
      this.renderStateCount = 0;
      if (Utils.nullCheck() && mc.theWorld != null) {
         for (EntityPlayer en : mc.theWorld.playerEntities) {
            if (en != null
               && en != mc.thePlayer
               && !AntiBot.isBot(en)
               && (!Utils.isTeammate(en) || !this.hideTeammates.isToggled())
               && !(mc.thePlayer.getDistanceToEntity(en) > this.range.getInput())) {
               int color = -1;
               if (this.renderFriends.isToggled() && Utils.isFriended(en)) {
                  color = this.friendColor;
               } else if (this.renderEnemies.isToggled() && Utils.isEnemy(en)) {
                  color = this.enemyColor;
               } else if (this.teamColor.isToggled()) {
                  color = Utils.getColorFromEntity(en);
               }

               if (this.renderStateCount >= this.renderStates.size()) {
                  this.renderStates.add(new Arrows.ArrowRenderState());
               }

               this.renderStates.get(this.renderStateCount++).set(en, color);
            }
         }
      }
   }

   private void renderIndicatorFor(EntityPlayer en, int color, float partialTicks, ScaledResolution res, RavenFontRenderer renderer) {
      if (!this.renderOnlyOffScreen.isToggled() || !RenderUtils.isInViewFrustum(en)) {
         double x = en.lastTickPosX + (en.posX - en.lastTickPosX) * partialTicks - mc.getRenderManager().viewerPosX;
         double y = en.lastTickPosY + (en.posY - en.lastTickPosY) * partialTicks - mc.getRenderManager().viewerPosY + en.height / 2.0F;
         double z = en.lastTickPosZ + (en.posZ - en.lastTickPosZ) * partialTicks - mc.getRenderManager().viewerPosZ;
         if (RenderUtils.projectTo2D(this.projection, x, y, z, this.projected)) {
            double dx = this.projected[0] - res.getScaledWidth() / 2.0;
            double dy = this.projected[1] - res.getScaledHeight() / 2.0;
            boolean inFrustum = this.projected[2] < 1.0003684;
            if (!inFrustum) {
               dx *= -1.0;
               dy *= -1.0;
            }

            double angle1 = Math.atan2(dx, dy);
            double angle2 = Math.atan2(dy, dx) * (float) (180.0 / Math.PI) + 90.0;
            double hypotenuse = Math.hypot(dx, dy);
            double radiusInput = this.radius.getInput();
            if (inFrustum && hypotenuse < radiusInput + 15.0) {
               return;
            }

            double baseX = res.getScaledWidth() / 2.0;
            double baseY = res.getScaledHeight() / 2.0;
            double sinAng = Math.sin(angle1);
            double cosAng = Math.cos(angle1);
            double renderX = baseX + radiusInput * sinAng;
            double renderY = baseY + radiusInput * cosAng;
            GlStateManager.pushMatrix();
            GlStateManager.translate(renderX, renderY, 0.0);
            GlStateManager.rotate((float)angle2, 0.0F, 0.0F, 1.0F);
            GlStateManager.scale(1.0F, 1.0F, 1.0F);
            int arrowInput = (int)this.arrow.getInput();
            if (arrowInput == 0) {
               if (color == -1) {
                  GL11.glColor3d(1.0, 1.0, 1.0);
               } else {
                  int rgb = color;
                  float red = (rgb >> 16 & 0xFF) / 255.0F;
                  float green = (rgb >> 8 & 0xFF) / 255.0F;
                  float blue = (rgb & 0xFF) / 255.0F;
                  GL11.glColor4f(red, green, blue, 1.0F);
               }

               GL11.glEnable(3042);
               GL11.glDisable(3553);
               GL11.glBlendFunc(770, 771);
               GL11.glEnable(2848);
               double halfAngle = 0.61086524F;
               double size = 9.0;
               double offsetY = 5.0;
               GL11.glLineWidth(3.0F);
               GL11.glBegin(3);
               GL11.glVertex2d(Math.sin(-halfAngle) * size, Math.cos(-halfAngle) * size - offsetY);
               GL11.glVertex2d(0.0, -offsetY);
               GL11.glVertex2d(Math.sin(halfAngle) * size, Math.cos(halfAngle) * size - offsetY);
               GL11.glEnd();
               GL11.glEnable(3553);
               GL11.glDisable(3042);
               GL11.glDisable(2848);
            } else if (arrowInput == 1) {
               GlStateManager.rotate(-90.0F, 0.0F, 0.0F, 1.0F);
               GlStateManager.scale(1.5, 1.5, 1.5);
               renderer.drawString(">", -2.0F, -4.0F, color, false);
            } else if (arrowInput == 2) {
               RenderUtils.draw2DPolygon(0.0, 0.0, 5.0, 3, Utils.mergeAlpha(color, 255));
            }

            GlStateManager.popMatrix();
            renderX = baseX + (radiusInput - 13.0) * sinAng;
            renderY = baseY + (radiusInput - 13.0) * cosAng;
            GlStateManager.pushMatrix();
            GlStateManager.translate(renderX, renderY, 0.0);
            GlStateManager.scale(0.8, 0.8, 0.8);
            if (this.renderDistance.isToggled()) {
               String text = (int)mc.thePlayer.getDistanceToEntity(en) + "m";
               renderer.drawString(text, -renderer.getStringWidth(text) / 2, -4.0F, -1, true);
            }

            GlStateManager.popMatrix();
         }
      }
   }

   private String getSelectedFontName() {
      if (this.font == null) {
         return FontManager.getDefaultFontName();
      }

      int index = (int)Math.max(0.0, Math.min(this.font.getOptions().length - 1, this.font.getInput()));
      return this.font.getOptions()[index];
   }

   private RavenFontRenderer getArrowFontRenderer() {
      return FontManager.getNametagRenderer(this.getSelectedFontName());
   }

   private static final class ArrowRenderState {
      private EntityPlayer player;
      private int color;

      ArrowRenderState() {
      }

      private void set(EntityPlayer player, int color) {
         this.player = player;
         this.color = color;
      }
   }
}
