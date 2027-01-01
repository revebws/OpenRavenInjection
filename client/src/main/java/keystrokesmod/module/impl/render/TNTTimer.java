package keystrokesmod.module.impl.render;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import io.github.raveninjection.client.event.game.TickEvent.ClientTickEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import java.awt.Color;
import java.text.DecimalFormat;
import java.util.ArrayList;
import keystrokesmod.module.Module;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import org.lwjgl.opengl.GL11;

public class TNTTimer extends Module {
   private static final int BEDWARS_FUSE_OFFSET = 28;
   private static final float BEDWARS_MAX_FUSE = 52.0F;
   private static final float NORMAL_MAX_FUSE = 80.0F;
   private final SliderSetting scale;
   private final DecimalFormat timeFormatter = new DecimalFormat("0.0");
   private final ArrayList<EntityTNTPrimed> trackedTnt = new ArrayList<>();
   private int trackedTntCount = 0;
   private boolean trackedBedwars = false;

   public TNTTimer() {
      super("TNT Timer", Module.category.render, 0);
      this.registerSetting(this.scale = new SliderSetting("Scale", 1.0, 0.5, 3.0, 0.1));
   }

   @SubscribeEvent
   public void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         this.updateTrackedTnt();
      }
   }

   @SubscribeEvent
   public void onRenderWorldLast(RenderWorldLastEvent e) {
      if (Utils.nullCheck() && this.trackedTntCount != 0) {
         RenderManager rm = mc.getRenderManager();
         FontRenderer fr = mc.fontRendererObj;
         float partialTicks = e.partialTicks;
         boolean bedwars = this.trackedBedwars;

         for (int i = 0; i < this.trackedTntCount; i++) {
            EntityTNTPrimed tnt = this.trackedTnt.get(i);
            if (tnt != null && !tnt.isDead) {
               int fuse = bedwars ? tnt.fuse - 28 : tnt.fuse;
               if (fuse >= 1) {
                  double x = tnt.lastTickPosX + (tnt.posX - tnt.lastTickPosX) * partialTicks - rm.viewerPosX;
                  double y = tnt.lastTickPosY + (tnt.posY - tnt.lastTickPosY) * partialTicks - rm.viewerPosY;
                  double z = tnt.lastTickPosZ + (tnt.posZ - tnt.lastTickPosZ) * partialTicks - rm.viewerPosZ;
                  this.renderTimer(fr, rm, tnt, x, y, z, fuse, partialTicks, bedwars);
               }
            }
         }
      }
   }

   private void updateTrackedTnt() {
      this.trackedTntCount = 0;
      this.trackedBedwars = false;
      if (Utils.nullCheck() && mc.theWorld != null) {
         this.trackedBedwars = this.isSidebarBedwars();

         for (Entity entity : mc.theWorld.loadedEntityList) {
            if (entity instanceof EntityTNTPrimed tnt) {
               int fuse = this.trackedBedwars ? tnt.fuse - 28 : tnt.fuse;
               if (fuse >= 1 && !(tnt.getDistanceSqToEntity(mc.thePlayer) > 4096.0)) {
                  if (this.trackedTntCount >= this.trackedTnt.size()) {
                     this.trackedTnt.add(tnt);
                  } else {
                     this.trackedTnt.set(this.trackedTntCount, tnt);
                  }

                  this.trackedTntCount++;
               }
            }
         }
      }
   }

   private void renderTimer(FontRenderer fr, RenderManager rm, EntityTNTPrimed tnt, double x, double y, double z, int fuse, float partialTicks, boolean bedwars) {
      String time = this.timeFormatter.format((fuse - partialTicks) / 20.0F);
      float maxFuse = bedwars ? 52.0F : 80.0F;
      float green = Math.min(fuse / maxFuse, 1.0F);
      Color color = new Color(1.0F - green, green, 0.0F);
      float s = 0.02666667F * (float)this.scale.getInput();
      GL11.glPushMatrix();
      GlStateManager.translate((float)x, (float)y + tnt.height + 0.5F, (float)z);
      GL11.glNormal3f(0.0F, 1.0F, 0.0F);
      GlStateManager.rotate(-rm.playerViewY, 0.0F, 1.0F, 0.0F);
      GlStateManager.rotate(rm.playerViewX * (mc.gameSettings.thirdPersonView == 2 ? -1 : 1), 1.0F, 0.0F, 0.0F);
      GlStateManager.scale(-s, -s, s);
      GlStateManager.disableLighting();
      GlStateManager.depthMask(false);
      GlStateManager.disableDepth();
      GlStateManager.enableBlend();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      int halfWidth = fr.getStringWidth(time) >> 1;
      GlStateManager.enableDepth();
      GlStateManager.depthMask(true);
      GlStateManager.disableTexture2D();
      Tessellator tessellator = Tessellator.getInstance();
      WorldRenderer wr = tessellator.getWorldRenderer();
      wr.begin(7, DefaultVertexFormats.POSITION_COLOR);
      wr.pos(-halfWidth - 1, -1.0, 0.0).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
      wr.pos(-halfWidth - 1, 8.0, 0.0).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
      wr.pos(halfWidth + 1, 8.0, 0.0).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
      wr.pos(halfWidth + 1, -1.0, 0.0).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
      tessellator.draw();
      GlStateManager.enableTexture2D();
      fr.drawString(time, -halfWidth, 0, color.getRGB());
      GlStateManager.enableLighting();
      GlStateManager.disableBlend();
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      GL11.glPopMatrix();
   }

   private boolean isSidebarBedwars() {
      if (mc.theWorld == null) {
         return false;
      }

      Scoreboard sb = mc.theWorld.getScoreboard();
      if (sb == null) {
         return false;
      }

      ScoreObjective objective = sb.getObjectiveInDisplaySlot(1);
      return objective != null && Utils.stripString(objective.getDisplayName()).contains("BED WARS");
   }
}
