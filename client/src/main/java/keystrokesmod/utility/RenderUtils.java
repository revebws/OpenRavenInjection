package keystrokesmod.utility;

import io.github.raveninjection.client.platform.LightmapState;
import io.github.raveninjection.client.platform.NativeHooks;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.Buffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import keystrokesmod.Raven;
import keystrokesmod.clickgui.ClickGui;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import keystrokesmod.module.impl.player.Freecam;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.BlockRendererDispatcher;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;
import org.lwjgl.util.glu.GLU;

public class RenderUtils implements IMinecraftInstance {
   public static int scaledWidth;
   public static int scaledWidthD;
   public static int scaledHeight;
   public static int scaledHeightD;
   public static int scaleFactor = 1;
   public static final double[] SIN_0_90 = new double[31];
   public static final double[] COS_0_90 = new double[31];
   public static final double[] SIN_90_180 = new double[31];
   public static final double[] COS_90_180 = new double[31];
   private static final FloatBuffer MODELVIEW;
   private static final FloatBuffer PROJECTION;
   private static final IntBuffer VIEWPORT;
   private static final FloatBuffer SCREEN_COORDS;
   private static final int GUI_ITEM_LOGICAL_SIZE = 16;
   private static final RenderUtils.ProjectionContext GUI_ITEM_PROJECTION;
   private static final double[] GUI_ITEM_PROJECTED_POINT;
   private static final IntBuffer GUI_ITEM_SCISSOR;
   private static final int SCISSOR_PUSH_STACK_DEPTH = 8;
   private static final IntBuffer SCISSOR_PUSH_BUF;
   private static final int[][] scissorPushStack;
   private static int scissorPushDepth;
   private static final Map<String, ResourceLocation> iconCache;

   public static void renderBlock(BlockPos blockPos, int color, boolean outline, boolean shade) {
      renderBox(blockPos.getX(), blockPos.getY(), blockPos.getZ(), 1.0, 1.0, 1.0, color, outline, shade);
   }

   public static void drawBeam(double x, double y, double z, double height, double width, int color, float alpha) {
      x -= mc.getRenderManager().viewerPosX;
      y -= mc.getRenderManager().viewerPosY;
      z -= mc.getRenderManager().viewerPosZ;
      Tessellator tessellator = Tessellator.getInstance();
      WorldRenderer renderer = tessellator.getWorldRenderer();
      GlStateManager.disableTexture2D();
      GlStateManager.enableBlend();
      GlStateManager.disableCull();
      GlStateManager.depthMask(false);
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      float red = (color >> 16 & 0xFF) / 255.0F;
      float green = (color >> 8 & 0xFF) / 255.0F;
      float blue = (color & 0xFF) / 255.0F;
      double minX = x + 0.5 - width;
      double maxX = x + 0.5 + width;
      double minZ = z + 0.5 - width;
      double maxZ = z + 0.5 + width;
      double top = y + height;
      renderer.begin(7, DefaultVertexFormats.POSITION_COLOR);
      renderer.pos(minX, top, minZ).color(red, green, blue, alpha).endVertex();
      renderer.pos(minX, y, minZ).color(red, green, blue, alpha).endVertex();
      renderer.pos(maxX, y, minZ).color(red, green, blue, alpha).endVertex();
      renderer.pos(maxX, top, minZ).color(red, green, blue, alpha).endVertex();
      renderer.pos(maxX, top, maxZ).color(red, green, blue, alpha).endVertex();
      renderer.pos(maxX, y, maxZ).color(red, green, blue, alpha).endVertex();
      renderer.pos(minX, y, maxZ).color(red, green, blue, alpha).endVertex();
      renderer.pos(minX, top, maxZ).color(red, green, blue, alpha).endVertex();
      renderer.pos(minX, top, maxZ).color(red, green, blue, alpha).endVertex();
      renderer.pos(minX, y, maxZ).color(red, green, blue, alpha).endVertex();
      renderer.pos(minX, y, minZ).color(red, green, blue, alpha).endVertex();
      renderer.pos(minX, top, minZ).color(red, green, blue, alpha).endVertex();
      renderer.pos(maxX, top, minZ).color(red, green, blue, alpha).endVertex();
      renderer.pos(maxX, y, minZ).color(red, green, blue, alpha).endVertex();
      renderer.pos(maxX, y, maxZ).color(red, green, blue, alpha).endVertex();
      renderer.pos(maxX, top, maxZ).color(red, green, blue, alpha).endVertex();
      tessellator.draw();
      GlStateManager.depthMask(true);
      GlStateManager.enableCull();
      GlStateManager.disableBlend();
      GlStateManager.enableTexture2D();
   }

   public static void renderChest(BlockPos blockPos, int color, boolean outline, boolean shade) {
      renderBox(blockPos.getX() + 0.0625F, blockPos.getY(), blockPos.getZ() + 0.0625F, 0.875, 0.875, 0.875, color, outline, shade);
   }

   public static void renderChestBatch(List<BlockPos> positions, int color, boolean outline, boolean shade) {
      renderChestBatch(positions, color, color, outline, shade);
   }

   public static void renderChestBatch(List<BlockPos> positions, int outlineColor, int shadeColor, boolean outline, boolean shade) {
      if (positions != null && !positions.isEmpty()) {
         double vx = mc.getRenderManager().viewerPosX;
         double vy = mc.getRenderManager().viewerPosY;
         double vz = mc.getRenderManager().viewerPosZ;
         GL11.glPushMatrix();
         GL11.glBlendFunc(770, 771);
         GL11.glEnable(3042);
         GL11.glLineWidth(2.0F);
         GL11.glDisable(3553);
         GL11.glDisable(2929);
         GL11.glDepthMask(false);
         float outlineA = (outlineColor >> 24 & 0xFF) / 255.0F;
         float outlineR = (outlineColor >> 16 & 0xFF) / 255.0F;
         float outlineG = (outlineColor >> 8 & 0xFF) / 255.0F;
         float outlineB = (outlineColor & 0xFF) / 255.0F;
         float shadeA = (shadeColor >> 24 & 0xFF) / 255.0F;
         float shadeR = (shadeColor >> 16 & 0xFF) / 255.0F;
         float shadeG = (shadeColor >> 8 & 0xFF) / 255.0F;
         float shadeB = (shadeColor & 0xFF) / 255.0F;

         for (BlockPos blockPos : positions) {
            double xPos = blockPos.getX() + 0.0625 - vx;
            double yPos = blockPos.getY() - vy;
            double zPos = blockPos.getZ() + 0.0625 - vz;
            AxisAlignedBB axisAlignedBB = new AxisAlignedBB(xPos, yPos, zPos, xPos + 0.875, yPos + 0.875, zPos + 0.875);
            if (outline) {
               GL11.glColor4f(outlineR, outlineG, outlineB, outlineA);
               RenderGlobal.drawSelectionBoundingBox(axisAlignedBB);
            }

            if (shade) {
               drawBoundingBox(axisAlignedBB, shadeR, shadeG, shadeB, shadeA);
            }
         }

         GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
         GL11.glEnable(3553);
         GL11.glEnable(2929);
         GL11.glDepthMask(true);
         GL11.glDisable(3042);
         GL11.glPopMatrix();
      }
   }

   public static void renderBlock(BlockPos blockPos, int color, double y2, boolean outline, boolean shade) {
      renderBox(blockPos.getX(), blockPos.getY(), blockPos.getZ(), 1.0, y2, 1.0, color, outline, shade);
   }

   public static void scissor(double x, double y, double width, double height) {
      double guiScale = ClickGui.getActiveRenderScale();
      x = x * guiScale + ClickGui.getActiveRenderOffsetX();
      y = y * guiScale + ClickGui.getActiveRenderOffsetY();
      width *= guiScale;
      height *= guiScale;
      ScaledResolution sr = new ScaledResolution(mc);
      int scale = sr.getScaleFactor();
      double screenH = sr.getScaledHeight();
      int left = (int)Math.floor(x * scale);
      int right = (int)Math.ceil((x + width) * scale);
      int scaledWidth = Math.max(0, right - left);
      double bottomGui = y + height;
      int glBottom = (int)Math.floor((screenH - bottomGui) * scale);
      int glTop = (int)Math.ceil((screenH - y) * scale);
      int scaledHeight = Math.max(0, glTop - glBottom);
      if (scaledWidth >= 0 && scaledHeight >= 0) {
         GL11.glScissor(left, glBottom, scaledWidth, scaledHeight);
      }
   }

   public static void scissorPushGui(double x, double y, double width, double height) {
      double guiScale = ClickGui.getActiveRenderScale();
      x = x * guiScale + ClickGui.getActiveRenderOffsetX();
      y = y * guiScale + ClickGui.getActiveRenderOffsetY();
      width *= guiScale;
      height *= guiScale;
      ScaledResolution sr = new ScaledResolution(mc);
      int scale = sr.getScaleFactor();
      double screenH = sr.getScaledHeight();
      int left = (int)Math.floor(x * scale);
      int right = (int)Math.ceil((x + width) * scale);
      int scaledWidth = Math.max(0, right - left);
      double bottomGui = y + height;
      int glBottom = (int)Math.floor((screenH - bottomGui) * scale);
      int glTop = (int)Math.ceil((screenH - y) * scale);
      int scaledHeight = Math.max(0, glTop - glBottom);
      boolean wasEnabled = GL11.glIsEnabled(3089);
      if (scissorPushDepth >= 8) {
         throw new IllegalStateException("Scissor stack overflow");
      }

      int[] saved = scissorPushStack[scissorPushDepth++];
      if (wasEnabled) {
         IntBuffer intBuffer = (IntBuffer)((Buffer)SCISSOR_PUSH_BUF).clear();
         GL11.glGetInteger(3088, SCISSOR_PUSH_BUF);
         saved[0] = 1;
         saved[1] = SCISSOR_PUSH_BUF.get(0);
         saved[2] = SCISSOR_PUSH_BUF.get(1);
         saved[3] = SCISSOR_PUSH_BUF.get(2);
         saved[4] = SCISSOR_PUSH_BUF.get(3);
         int ix = Math.max(saved[1], left);
         int iy = Math.max(saved[2], glBottom);
         int iw = Math.max(0, Math.min(saved[1] + saved[3], left + scaledWidth) - ix);
         int ih = Math.max(0, Math.min(saved[2] + saved[4], glBottom + scaledHeight) - iy);
         GL11.glScissor(ix, iy, iw, ih);
      } else {
         saved[0] = 0;
         GL11.glEnable(3089);
         GL11.glScissor(left, glBottom, scaledWidth, scaledHeight);
      }
   }

   public static void scissorPop() {
      int[] saved = scissorPushStack[--scissorPushDepth];
      if (saved[0] == 1) {
         GL11.glScissor(saved[1], saved[2], saved[3], saved[4]);
      } else {
         GL11.glDisable(3089);
      }
   }

   public static boolean isInViewFrustum(Entity entity) {
      return entity == null ? false : isInViewFrustum(entity.getEntityBoundingBox()) || entity.ignoreFrustumCheck;
   }

   public static boolean isInViewFrustum(AxisAlignedBB bb) {
      return bb == null ? false : CameraFrustum.isVisible(bb.minX, bb.minY, bb.minZ, bb.maxX, bb.maxY, bb.maxZ);
   }

   public static boolean isWithinDistanceSqToRenderView(Entity entity, double maxDistSq) {
      if (entity == null) {
         return false;
      }

      Entity view = mc.getRenderViewEntity();
      return view == null ? false : entity.getDistanceSqToEntity(view) <= maxDistSq;
   }

   public static boolean isBlockPosWithinDistanceSqToView(BlockPos pos, double maxDistSq) {
      if (pos == null) {
         return false;
      }

      Entity view = mc.getRenderViewEntity();
      if (view == null) {
         return false;
      }

      double dx = pos.getX() + 0.5 - view.posX;
      double dy = pos.getY() + 0.5 - view.posY;
      double dz = pos.getZ() + 0.5 - view.posZ;
      return dx * dx + dy * dy + dz * dz <= maxDistSq;
   }

   public static void drawRect(double left, double top, double right, double bottom, int color) {
      beginRect();
      rawRect(left, top, right, bottom, color);
      endRect();
   }

   public static void drawPlayerBoundingBox(Vec3 pos, int color) {
      GlStateManager.pushMatrix();
      double x = pos.xCoord - mc.getRenderManager().viewerPosX;
      double y = pos.yCoord - mc.getRenderManager().viewerPosY;
      double z = pos.zCoord - mc.getRenderManager().viewerPosZ;
      AxisAlignedBB bbox = mc.thePlayer.getEntityBoundingBox().expand(0.1, 0.1, 0.1);
      AxisAlignedBB axis = new AxisAlignedBB(
         bbox.minX - mc.thePlayer.posX + x,
         bbox.minY - mc.thePlayer.posY + y,
         bbox.minZ - mc.thePlayer.posZ + z,
         bbox.maxX - mc.thePlayer.posX + x,
         bbox.maxY - mc.thePlayer.posY + y,
         bbox.maxZ - mc.thePlayer.posZ + z
      );
      float a = (color >> 24 & 0xFF) / 255.0F;
      float r = (color >> 16 & 0xFF) / 255.0F;
      float g = (color >> 8 & 0xFF) / 255.0F;
      float b = (color & 0xFF) / 255.0F;
      GL11.glBlendFunc(770, 771);
      GL11.glEnable(3042);
      GL11.glDisable(3553);
      GL11.glDisable(2929);
      GL11.glDepthMask(false);
      GL11.glLineWidth(2.0F);
      GL11.glColor4f(r, g, b, a);
      drawBoundingBox(axis, r, g, b, a);
      GL11.glEnable(3553);
      GL11.glEnable(2929);
      GL11.glDepthMask(true);
      GL11.glDisable(3042);
      GlStateManager.popMatrix();
   }

   public static void drawOutline(float x, float y, float x2, float y2, float lineWidth, int color) {
      float f5 = (color >> 24 & 0xFF) / 255.0F;
      float f6 = (color >> 16 & 0xFF) / 255.0F;
      float f7 = (color >> 8 & 0xFF) / 255.0F;
      float f8 = (color & 0xFF) / 255.0F;
      GL11.glEnable(3042);
      GL11.glDisable(3553);
      GL11.glBlendFunc(770, 771);
      GL11.glEnable(2848);
      GL11.glPushMatrix();
      GL11.glColor4f(f6, f7, f8, f5);
      GL11.glLineWidth(lineWidth);
      GL11.glBegin(1);
      GL11.glVertex2d(x, y);
      GL11.glVertex2d(x, y2);
      GL11.glVertex2d(x2, y2);
      GL11.glVertex2d(x2, y);
      GL11.glVertex2d(x, y);
      GL11.glVertex2d(x2, y);
      GL11.glVertex2d(x, y2);
      GL11.glVertex2d(x2, y2);
      GL11.glEnd();
      GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
      GL11.glPopMatrix();
      GL11.glEnable(3553);
      GL11.glDisable(3042);
      GL11.glDisable(2848);
   }

   public static void renderBlockFill(BlockPos blockPos, int color) {
      double xPos = blockPos.getX() - mc.getRenderManager().viewerPosX;
      double yPos = blockPos.getY() - mc.getRenderManager().viewerPosY;
      double zPos = blockPos.getZ() - mc.getRenderManager().viewerPosZ;
      GL11.glPushMatrix();
      GL11.glBlendFunc(770, 771);
      GL11.glEnable(3042);
      GL11.glDisable(3553);
      GL11.glDisable(2929);
      GL11.glDepthMask(false);
      drawBoundingBox(
         new AxisAlignedBB(xPos, yPos, zPos, xPos + 1.0, yPos + 1.0, zPos + 1.0),
         (color >> 16 & 0xFF) / 255.0F,
         (color >> 8 & 0xFF) / 255.0F,
         (color & 0xFF) / 255.0F,
         (color >> 24 & 0xFF) / 255.0F
      );
      GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
      GL11.glEnable(3553);
      GL11.glEnable(2929);
      GL11.glDepthMask(true);
      GL11.glDisable(3042);
      GL11.glPopMatrix();
   }

   public static void renderBox(double x, double y, double z, double x2, double y2, double z2, int color, boolean outline, boolean shade) {
      double xPos = x - mc.getRenderManager().viewerPosX;
      double yPos = y - mc.getRenderManager().viewerPosY;
      double zPos = z - mc.getRenderManager().viewerPosZ;
      GL11.glPushMatrix();
      GL11.glBlendFunc(770, 771);
      GL11.glEnable(3042);
      GL11.glLineWidth(2.0F);
      GL11.glDisable(3553);
      GL11.glDisable(2929);
      GL11.glDepthMask(false);
      float n8 = (color >> 24 & 0xFF) / 255.0F;
      float n9 = (color >> 16 & 0xFF) / 255.0F;
      float n10 = (color >> 8 & 0xFF) / 255.0F;
      float n11 = (color & 0xFF) / 255.0F;
      GL11.glColor4f(n9, n10, n11, n8);
      AxisAlignedBB axisAlignedBB = new AxisAlignedBB(xPos, yPos, zPos, xPos + x2, yPos + y2, zPos + z2);
      if (outline) {
         RenderGlobal.drawSelectionBoundingBox(axisAlignedBB);
      }

      if (shade) {
         drawBoundingBox(axisAlignedBB, n9, n10, n11);
      }

      GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
      GL11.glEnable(3553);
      GL11.glEnable(2929);
      GL11.glDepthMask(true);
      GL11.glDisable(3042);
      GL11.glPopMatrix();
   }

   public static void renderBlockFaces(BlockPos blockPos, int color, boolean outline, boolean shade, Set<EnumFacing> faces) {
      if (faces != null && !faces.isEmpty()) {
         double xPos = blockPos.getX() - mc.getRenderManager().viewerPosX;
         double yPos = blockPos.getY() - mc.getRenderManager().viewerPosY;
         double zPos = blockPos.getZ() - mc.getRenderManager().viewerPosZ;
         double maxX = xPos + 1.0;
         double maxY = yPos + 1.0;
         double maxZ = zPos + 1.0;
         float r = (color >> 16 & 0xFF) / 255.0F;
         float g = (color >> 8 & 0xFF) / 255.0F;
         float b = (color & 0xFF) / 255.0F;
         float outlineA = (color >> 24 & 0xFF) / 255.0F;
         float shadeA = 0.25F;
         GL11.glPushMatrix();
         GL11.glBlendFunc(770, 771);
         GL11.glEnable(3042);
         GL11.glLineWidth(2.0F);
         GL11.glDisable(3553);
         GL11.glDisable(2929);
         GL11.glDepthMask(false);
         Tessellator ts = Tessellator.getInstance();
         WorldRenderer vb = ts.getWorldRenderer();
         if (shade) {
            vb.begin(7, DefaultVertexFormats.POSITION_COLOR);
            if (faces.contains(EnumFacing.DOWN)) {
               vb.pos(xPos, yPos, zPos).color(r, g, b, shadeA).endVertex();
               vb.pos(maxX, yPos, zPos).color(r, g, b, shadeA).endVertex();
               vb.pos(maxX, yPos, maxZ).color(r, g, b, shadeA).endVertex();
               vb.pos(xPos, yPos, maxZ).color(r, g, b, shadeA).endVertex();
            }

            if (faces.contains(EnumFacing.UP)) {
               vb.pos(xPos, maxY, zPos).color(r, g, b, shadeA).endVertex();
               vb.pos(xPos, maxY, maxZ).color(r, g, b, shadeA).endVertex();
               vb.pos(maxX, maxY, maxZ).color(r, g, b, shadeA).endVertex();
               vb.pos(maxX, maxY, zPos).color(r, g, b, shadeA).endVertex();
            }

            if (faces.contains(EnumFacing.NORTH)) {
               vb.pos(xPos, yPos, zPos).color(r, g, b, shadeA).endVertex();
               vb.pos(xPos, maxY, zPos).color(r, g, b, shadeA).endVertex();
               vb.pos(maxX, maxY, zPos).color(r, g, b, shadeA).endVertex();
               vb.pos(maxX, yPos, zPos).color(r, g, b, shadeA).endVertex();
            }

            if (faces.contains(EnumFacing.SOUTH)) {
               vb.pos(maxX, yPos, maxZ).color(r, g, b, shadeA).endVertex();
               vb.pos(maxX, maxY, maxZ).color(r, g, b, shadeA).endVertex();
               vb.pos(xPos, maxY, maxZ).color(r, g, b, shadeA).endVertex();
               vb.pos(xPos, yPos, maxZ).color(r, g, b, shadeA).endVertex();
            }

            if (faces.contains(EnumFacing.WEST)) {
               vb.pos(xPos, yPos, zPos).color(r, g, b, shadeA).endVertex();
               vb.pos(xPos, maxY, zPos).color(r, g, b, shadeA).endVertex();
               vb.pos(xPos, maxY, maxZ).color(r, g, b, shadeA).endVertex();
               vb.pos(xPos, yPos, maxZ).color(r, g, b, shadeA).endVertex();
            }

            if (faces.contains(EnumFacing.EAST)) {
               vb.pos(maxX, yPos, maxZ).color(r, g, b, shadeA).endVertex();
               vb.pos(maxX, maxY, maxZ).color(r, g, b, shadeA).endVertex();
               vb.pos(maxX, maxY, zPos).color(r, g, b, shadeA).endVertex();
               vb.pos(maxX, yPos, zPos).color(r, g, b, shadeA).endVertex();
            }

            ts.draw();
         }

         if (outline) {
            GL11.glColor4f(r, g, b, outlineA);
            vb.begin(1, DefaultVertexFormats.POSITION);
            if (faces.contains(EnumFacing.DOWN)) {
               vb.pos(xPos, yPos, zPos).endVertex();
               vb.pos(maxX, yPos, zPos).endVertex();
               vb.pos(maxX, yPos, zPos).endVertex();
               vb.pos(maxX, yPos, maxZ).endVertex();
               vb.pos(maxX, yPos, maxZ).endVertex();
               vb.pos(xPos, yPos, maxZ).endVertex();
               vb.pos(xPos, yPos, maxZ).endVertex();
               vb.pos(xPos, yPos, zPos).endVertex();
            }

            if (faces.contains(EnumFacing.UP)) {
               vb.pos(xPos, maxY, zPos).endVertex();
               vb.pos(maxX, maxY, zPos).endVertex();
               vb.pos(maxX, maxY, zPos).endVertex();
               vb.pos(maxX, maxY, maxZ).endVertex();
               vb.pos(maxX, maxY, maxZ).endVertex();
               vb.pos(xPos, maxY, maxZ).endVertex();
               vb.pos(xPos, maxY, maxZ).endVertex();
               vb.pos(xPos, maxY, zPos).endVertex();
            }

            if (faces.contains(EnumFacing.NORTH)) {
               vb.pos(xPos, yPos, zPos).endVertex();
               vb.pos(xPos, maxY, zPos).endVertex();
               vb.pos(xPos, maxY, zPos).endVertex();
               vb.pos(maxX, maxY, zPos).endVertex();
               vb.pos(maxX, maxY, zPos).endVertex();
               vb.pos(maxX, yPos, zPos).endVertex();
               vb.pos(maxX, yPos, zPos).endVertex();
               vb.pos(xPos, yPos, zPos).endVertex();
            }

            if (faces.contains(EnumFacing.SOUTH)) {
               vb.pos(xPos, yPos, maxZ).endVertex();
               vb.pos(xPos, maxY, maxZ).endVertex();
               vb.pos(xPos, maxY, maxZ).endVertex();
               vb.pos(maxX, maxY, maxZ).endVertex();
               vb.pos(maxX, maxY, maxZ).endVertex();
               vb.pos(maxX, yPos, maxZ).endVertex();
               vb.pos(maxX, yPos, maxZ).endVertex();
               vb.pos(xPos, yPos, maxZ).endVertex();
            }

            if (faces.contains(EnumFacing.WEST)) {
               vb.pos(xPos, yPos, zPos).endVertex();
               vb.pos(xPos, maxY, zPos).endVertex();
               vb.pos(xPos, maxY, zPos).endVertex();
               vb.pos(xPos, maxY, maxZ).endVertex();
               vb.pos(xPos, maxY, maxZ).endVertex();
               vb.pos(xPos, yPos, maxZ).endVertex();
               vb.pos(xPos, yPos, maxZ).endVertex();
               vb.pos(xPos, yPos, zPos).endVertex();
            }

            if (faces.contains(EnumFacing.EAST)) {
               vb.pos(maxX, yPos, zPos).endVertex();
               vb.pos(maxX, maxY, zPos).endVertex();
               vb.pos(maxX, maxY, zPos).endVertex();
               vb.pos(maxX, maxY, maxZ).endVertex();
               vb.pos(maxX, maxY, maxZ).endVertex();
               vb.pos(maxX, yPos, maxZ).endVertex();
               vb.pos(maxX, yPos, maxZ).endVertex();
               vb.pos(maxX, yPos, zPos).endVertex();
            }

            ts.draw();
         }

         GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
         GL11.glEnable(3553);
         GL11.glEnable(2929);
         GL11.glDepthMask(true);
         GL11.glDisable(3042);
         GL11.glPopMatrix();
      }
   }

   private static void drawBoxFaceVertex(WorldRenderer wr, double x, double y, double z, int color) {
      wr.pos(x, y, z).color(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, color >> 24 & 0xFF).endVertex();
   }

   private static void drawBoxFaceVertices(WorldRenderer wr, EnumFacing face, AxisAlignedBB box, int start, int end) {
      switch (face) {
         case UP:
            drawBoxFaceVertex(wr, box.minX, box.maxY, box.maxZ, start);
            drawBoxFaceVertex(wr, box.maxX, box.maxY, box.maxZ, end);
            drawBoxFaceVertex(wr, box.maxX, box.maxY, box.minZ, start);
            drawBoxFaceVertex(wr, box.minX, box.maxY, box.minZ, end);
            break;
         case DOWN:
            drawBoxFaceVertex(wr, box.maxX, box.minY, box.maxZ, start);
            drawBoxFaceVertex(wr, box.minX, box.minY, box.maxZ, end);
            drawBoxFaceVertex(wr, box.minX, box.minY, box.minZ, start);
            drawBoxFaceVertex(wr, box.maxX, box.minY, box.minZ, end);
            break;
         case NORTH:
            drawBoxFaceVertex(wr, box.maxX, box.maxY, box.minZ, start);
            drawBoxFaceVertex(wr, box.maxX, box.minY, box.minZ, end);
            drawBoxFaceVertex(wr, box.minX, box.minY, box.minZ, start);
            drawBoxFaceVertex(wr, box.minX, box.maxY, box.minZ, end);
            break;
         case SOUTH:
            drawBoxFaceVertex(wr, box.minX, box.maxY, box.maxZ, start);
            drawBoxFaceVertex(wr, box.minX, box.minY, box.maxZ, end);
            drawBoxFaceVertex(wr, box.maxX, box.minY, box.maxZ, start);
            drawBoxFaceVertex(wr, box.maxX, box.maxY, box.maxZ, end);
            break;
         case EAST:
            drawBoxFaceVertex(wr, box.maxX, box.maxY, box.minZ, start);
            drawBoxFaceVertex(wr, box.maxX, box.maxY, box.maxZ, end);
            drawBoxFaceVertex(wr, box.maxX, box.minY, box.maxZ, start);
            drawBoxFaceVertex(wr, box.maxX, box.minY, box.minZ, end);
            break;
         case WEST:
            drawBoxFaceVertex(wr, box.minX, box.maxY, box.maxZ, start);
            drawBoxFaceVertex(wr, box.minX, box.maxY, box.minZ, end);
            drawBoxFaceVertex(wr, box.minX, box.minY, box.minZ, start);
            drawBoxFaceVertex(wr, box.minX, box.minY, box.maxZ, end);
      }
   }

   public static void drawBoxFace(AxisAlignedBB box, EnumFacing face, int overlayColor, int outlineColor, boolean overlay, boolean outline) {
      Tessellator ts = Tessellator.getInstance();
      WorldRenderer wr = ts.getWorldRenderer();
      if (overlay) {
         wr.begin(7, DefaultVertexFormats.POSITION_COLOR);
         drawBoxFaceVertices(wr, face, box, overlayColor, overlayColor);
         ts.draw();
      }

      if (outline) {
         wr.begin(2, DefaultVertexFormats.POSITION_COLOR);
         drawBoxFaceVertices(wr, face, box, outlineColor, outlineColor);
         ts.draw();
      }
   }

   public static void renderBlockShape(BlockPos pos, IBlockState state, int color, boolean outline, boolean shade, Set<EnumFacing> visibleFaces) {
      AxisAlignedBB box = BlockUtils.getBlockSelectionBox(pos);
      if (box != null) {
         double vx = mc.getRenderManager().viewerPosX;
         double vy = mc.getRenderManager().viewerPosY;
         double vz = mc.getRenderManager().viewerPosZ;
         int overlayColor = color & 16777215 | 1056964608;
         int outlineColor = color | 0xFF000000;
         GL11.glPushMatrix();
         GL11.glBlendFunc(770, 771);
         GL11.glEnable(3042);
         GL11.glLineWidth(2.0F);
         GL11.glDisable(3553);
         GL11.glDisable(2929);
         GL11.glDepthMask(false);
         if (state.getBlock() instanceof BlockStairs) {
            StairsUtils.drawStairs(
               pos,
               state,
               box,
               null,
               vx,
               vy,
               vz,
               overlayColor,
               outlineColor,
               outlineColor,
               outlineColor,
               shade,
               outline,
               (b, facex, os, oe, ls, le, ov, ol) -> drawBoxFace(b, facex, overlayColor, outlineColor, ov, ol)
            );
         } else {
            AxisAlignedBB renderBox = box.offset(-vx, -vy, -vz);

            for (EnumFacing face : visibleFaces) {
               drawBoxFace(renderBox, face, overlayColor, outlineColor, shade, outline);
            }
         }

         GL11.glEnable(3553);
         GL11.glEnable(2929);
         GL11.glDepthMask(true);
         GL11.glDisable(3042);
         GL11.glPopMatrix();
      }
   }

   public static void renderBPS(boolean b, boolean b2) {
      ScaledResolution scaledResolution = new ScaledResolution(mc);
      String s = "";
      int n = -1;
      if (b) {
         double t = Utils.gbps(Freecam.freeEntity == null ? mc.thePlayer : Freecam.freeEntity, 2);
         if (t < 10.0) {
            n = Color.green.getRGB();
         } else if (t < 30.0) {
            n = Color.yellow.getRGB();
         } else if (t < 60.0) {
            n = Color.orange.getRGB();
         } else if (t < 160.0) {
            n = Color.red.getRGB();
         } else {
            n = Color.black.getRGB();
         }

         s = s + t + "bps";
      }

      if (b2) {
         double h = Utils.getHorizontalSpeed();
         if (!s.isEmpty()) {
            s = s + " ";
         }

         s = s + Utils.round(h, 3);
      }

      mc.fontRendererObj
         .drawString(s, scaledResolution.getScaledWidth() / 2 - mc.fontRendererObj.getStringWidth(s) / 2, scaledResolution.getScaledHeight() / 2 + 15, n, false);
   }

   public static void renderEntity(Entity e, int type, double expand, double shift, int color, boolean damage) {
      if (e instanceof EntityLivingBase) {
         float partialTicks = ((IAccessorMinecraft)mc).getTimer().renderPartialTicks;
         double x = e.lastTickPosX + (e.posX - e.lastTickPosX) * partialTicks - mc.getRenderManager().viewerPosX;
         double y = e.lastTickPosY + (e.posY - e.lastTickPosY) * partialTicks - mc.getRenderManager().viewerPosY;
         double z = e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * partialTicks - mc.getRenderManager().viewerPosZ;
         float d = (float)expand / 40.0F;
         if (e instanceof EntityPlayer && damage && ((EntityPlayer)e).hurtTime != 0) {
            color = Color.RED.getRGB();
         }

         GlStateManager.pushMatrix();
         if (type == 3) {
            GL11.glTranslated(x, y - 0.2, z);
            GL11.glRotated(-mc.getRenderManager().playerViewY, 0.0, 1.0, 0.0);
            GlStateManager.disableDepth();
            GL11.glScalef(0.03F + d, 0.03F + d, 0.03F + d);
            int outline = Color.black.getRGB();
            Gui.drawRect(-20, -1, -26, 75, outline);
            Gui.drawRect(20, -1, 26, 75, outline);
            Gui.drawRect(-20, -1, 21, 5, outline);
            Gui.drawRect(-20, 70, 21, 75, outline);
            if (color != 0) {
               Gui.drawRect(-21, 0, -25, 74, color);
               Gui.drawRect(21, 0, 25, 74, color);
               Gui.drawRect(-21, 0, 24, 4, color);
               Gui.drawRect(-21, 71, 25, 74, color);
            } else {
               int st = Utils.getChroma(2L, 0L);
               int en = Utils.getChroma(2L, 1000L);
               dGR(-21, 0, -25, 74, st, en);
               dGR(21, 0, 25, 74, st, en);
               Gui.drawRect(-21, 0, 21, 4, en);
               Gui.drawRect(-21, 71, 21, 74, st);
            }

            GlStateManager.enableDepth();
         } else if (type == 4) {
            EntityLivingBase en = (EntityLivingBase)e;
            double health = en.getHealth() / en.getMaxHealth();
            int barHeight = (int)(74.0 * health);
            int healthColor = health < 0.3
               ? Color.red.getRGB()
               : (health < 0.5 ? Color.orange.getRGB() : (health < 0.7 ? Color.yellow.getRGB() : Color.green.getRGB()));
            GL11.glTranslated(x, y - 0.2, z);
            GL11.glRotated(-mc.getRenderManager().playerViewY, 0.0, 1.0, 0.0);
            GlStateManager.disableDepth();
            GL11.glScalef(0.03F + d, 0.03F + d, 0.03F + d);
            int i = (int)(21.0 + shift * 2.0);
            Gui.drawRect(i, -1, i + 4, 75, Color.black.getRGB());
            Gui.drawRect(i + 1, barHeight, i + 3, 74, Color.darkGray.getRGB());
            Gui.drawRect(i + 1, 0, i + 3, barHeight, healthColor);
            GlStateManager.enableDepth();
         } else if (type == 6) {
            drawCircle(x, y, z, 0.7F, 45, 1.5F, color, color == 0);
         } else {
            if (color == 0) {
               color = Utils.getChroma(2L, 0L);
            }

            float a = (color >> 24 & 0xFF) / 255.0F;
            float r = (color >> 16 & 0xFF) / 255.0F;
            float g = (color >> 8 & 0xFF) / 255.0F;
            float b = (color & 0xFF) / 255.0F;
            AxisAlignedBB bbox = e.getEntityBoundingBox().expand(0.1 + expand, 0.1 + expand, 0.1 + expand);
            AxisAlignedBB axis = new AxisAlignedBB(
               bbox.minX - e.posX + x, bbox.minY - e.posY + y, bbox.minZ - e.posZ + z, bbox.maxX - e.posX + x, bbox.maxY - e.posY + y, bbox.maxZ - e.posZ + z
            );
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            GlStateManager.enableBlend();
            GlStateManager.disableTexture2D();
            GlStateManager.disableDepth();
            GlStateManager.depthMask(false);
            GL11.glLineWidth(2.0F);
            GlStateManager.color(r, g, b, a);
            if (type == 1) {
               RenderGlobal.drawSelectionBoundingBox(axis);
            } else if (type == 2) {
               drawBoundingBox(axis, r, g, b);
            }

            GlStateManager.enableTexture2D();
            GlStateManager.enableDepth();
            GlStateManager.depthMask(true);
            GlStateManager.disableBlend();
         }

         GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
         GlStateManager.popMatrix();
      }
   }

   public static void drawPolygon(double n, double n2, double n3, int n4, int n5) {
      if (n4 >= 3) {
         float n6 = (n5 >> 24 & 0xFF) / 255.0F;
         float n7 = (n5 >> 16 & 0xFF) / 255.0F;
         float n8 = (n5 >> 8 & 0xFF) / 255.0F;
         float n9 = (n5 & 0xFF) / 255.0F;
         Tessellator getInstance = Tessellator.getInstance();
         WorldRenderer getWorldRenderer = getInstance.getWorldRenderer();
         GlStateManager.enableBlend();
         GlStateManager.disableTexture2D();
         GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
         GL11.glColor4f(n7, n8, n9, n6);
         getWorldRenderer.begin(6, DefaultVertexFormats.POSITION);

         for (int i = 0; i < n4; i++) {
            double n10 = (Math.PI * 2) * i / n4 + Math.toRadians(180.0);
            getWorldRenderer.pos(n + Math.sin(n10) * n3, n2 + Math.cos(n10) * n3, 0.0).endVertex();
         }

         getInstance.draw();
         GlStateManager.enableTexture2D();
         GlStateManager.disableBlend();
      }
   }

   public static void drawOutlinedBox(AxisAlignedBB worldBox, double viewerX, double viewerY, double viewerZ) {
      AxisAlignedBB renderBox = worldBox.offset(-viewerX, -viewerY, -viewerZ);
      RenderGlobal.drawSelectionBoundingBox(renderBox);
   }

   public static void drawBoundingBox(AxisAlignedBB abb, float r, float g, float b) {
      drawBoundingBox(abb, r, g, b, 0.25F);
   }

   public static void drawBoundingBox(AxisAlignedBB abb, float r, float g, float b, float a) {
      Tessellator ts = Tessellator.getInstance();
      WorldRenderer vb = ts.getWorldRenderer();
      vb.begin(7, DefaultVertexFormats.POSITION_COLOR);
      vb.pos(abb.minX, abb.minY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.minX, abb.maxY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.minY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.maxY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.minY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.maxY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.minX, abb.minY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.minX, abb.maxY, abb.maxZ).color(r, g, b, a).endVertex();
      ts.draw();
      vb.begin(7, DefaultVertexFormats.POSITION_COLOR);
      vb.pos(abb.maxX, abb.maxY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.minY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.minX, abb.maxY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.minX, abb.minY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.minX, abb.maxY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.minX, abb.minY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.maxY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.minY, abb.maxZ).color(r, g, b, a).endVertex();
      ts.draw();
      vb.begin(7, DefaultVertexFormats.POSITION_COLOR);
      vb.pos(abb.minX, abb.maxY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.maxY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.maxY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.minX, abb.maxY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.minX, abb.maxY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.minX, abb.maxY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.maxY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.maxY, abb.minZ).color(r, g, b, a).endVertex();
      ts.draw();
      vb.begin(7, DefaultVertexFormats.POSITION_COLOR);
      vb.pos(abb.minX, abb.minY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.minY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.minY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.minX, abb.minY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.minX, abb.minY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.minX, abb.minY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.minY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.minY, abb.minZ).color(r, g, b, a).endVertex();
      ts.draw();
      vb.begin(7, DefaultVertexFormats.POSITION_COLOR);
      vb.pos(abb.minX, abb.minY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.minX, abb.maxY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.minX, abb.minY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.minX, abb.maxY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.minY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.maxY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.minY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.maxY, abb.minZ).color(r, g, b, a).endVertex();
      ts.draw();
      vb.begin(7, DefaultVertexFormats.POSITION_COLOR);
      vb.pos(abb.minX, abb.maxY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.minX, abb.minY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.minX, abb.maxY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.minX, abb.minY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.maxY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.minY, abb.minZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.maxY, abb.maxZ).color(r, g, b, a).endVertex();
      vb.pos(abb.maxX, abb.minY, abb.maxZ).color(r, g, b, a).endVertex();
      ts.draw();
   }

   public static void renderBlockModel(IBlockState blockState, BlockPos blockPos, int color) {
      renderBlockModel(blockState, blockPos.getX(), blockPos.getY(), blockPos.getZ(), color);
   }

   public static void renderBlockModel(IBlockState blockState, double x, double y, double z, int color) {
      Minecraft mc = Minecraft.getMinecraft();
      BlockRendererDispatcher dispatcher = mc.getBlockRendererDispatcher();
      IBakedModel model = dispatcher.getModelFromBlockState(blockState, mc.theWorld, new BlockPos(x, y, z));
      double xPos = x - mc.getRenderManager().viewerPosX;
      double yPos = y - mc.getRenderManager().viewerPosY;
      double zPos = z - mc.getRenderManager().viewerPosZ;
      float a = (color >> 24 & 0xFF) / 255.0F;
      float r = (color >> 16 & 0xFF) / 255.0F;
      float g = (color >> 8 & 0xFF) / 255.0F;
      float b = (color & 0xFF) / 255.0F;
      GlStateManager.pushMatrix();
      GlStateManager.translate(xPos, yPos, zPos);
      GlStateManager.enableBlend();
      GlStateManager.blendFunc(770, 771);
      GlStateManager.disableTexture2D();
      GlStateManager.disableCull();
      GlStateManager.disableDepth();
      GlStateManager.depthMask(false);
      GlStateManager.color(r, g, b, a);
      renderModelColoredQuads(model, r, g, b, a);
      GlStateManager.depthMask(true);
      GlStateManager.enableDepth();
      GlStateManager.enableTexture2D();
      GlStateManager.enableCull();
      GlStateManager.disableBlend();
      GlStateManager.popMatrix();
   }

   private static void renderModelColoredQuads(IBakedModel model, float r, float g, float b, float a) {
      Tessellator tessellator = Tessellator.getInstance();
      WorldRenderer wr = tessellator.getWorldRenderer();

      for (EnumFacing face : EnumFacing.values()) {
         for (BakedQuad quad : model.getFaceQuads(face)) {
            drawColoredQuad(wr, quad, r, g, b, a, tessellator);
         }
      }

      for (BakedQuad quad : model.getGeneralQuads()) {
         drawColoredQuad(wr, quad, r, g, b, a, tessellator);
      }
   }

   private static void drawColoredQuad(WorldRenderer wr, BakedQuad quad, float r, float g, float b, float a, Tessellator tessellator) {
      int[] vertexData = quad.getVertexData();
      int vertexCount = 4;
      int intsPerVertex = vertexData.length / 4;
      wr.begin(7, DefaultVertexFormats.POSITION_COLOR);

      for (int i = 0; i < 4; i++) {
         int baseIndex = i * intsPerVertex;
         float vx = Float.intBitsToFloat(vertexData[baseIndex]);
         float vy = Float.intBitsToFloat(vertexData[baseIndex + 1]);
         float vz = Float.intBitsToFloat(vertexData[baseIndex + 2]);
         wr.pos(vx, vy, vz).color(r, g, b, a).endVertex();
      }

      tessellator.draw();
   }

   public static void drawTracerLine(Entity e, int color, float lineWidth, float partialTicks) {
      if (e != null && mc.getRenderManager() != null) {
         Entity viewEntity = mc.getRenderViewEntity();
         if (viewEntity == null) {
            viewEntity = mc.thePlayer;
         }

         if (viewEntity != null) {
            double targetX = e.lastTickPosX + (e.posX - e.lastTickPosX) * partialTicks - mc.getRenderManager().viewerPosX;
            double targetY = e.lastTickPosY
               + (e.posY - e.lastTickPosY) * partialTicks
               - mc.getRenderManager().viewerPosY
               + e.getEyeHeight()
               + (e.isSneaking() ? -0.125 : 0.0);
            double targetZ = e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * partialTicks - mc.getRenderManager().viewerPosZ;
            double startX = 0.0;
            double startY = viewEntity.getEyeHeight();
            double startZ = 0.0;
            if (viewEntity == mc.thePlayer && mc.gameSettings.thirdPersonView == 0) {
               float yaw = viewEntity.rotationYaw;
               float pitch = viewEntity.rotationPitch;
               double dirX = -Math.sin(Math.toRadians(yaw)) * Math.cos(Math.toRadians(pitch));
               double dirY = -Math.sin(Math.toRadians(pitch));
               double dirZ = Math.cos(Math.toRadians(yaw)) * Math.cos(Math.toRadians(pitch));
               startX = dirX;
               startY += dirY;
               startZ = dirZ;
            }

            float a = (color >> 24 & 0xFF) / 255.0F;
            float r = (color >> 16 & 0xFF) / 255.0F;
            float g = (color >> 8 & 0xFF) / 255.0F;
            float b = (color & 0xFF) / 255.0F;
            GL11.glPushMatrix();
            GL11.glEnable(3042);
            GL11.glBlendFunc(770, 771);
            GL11.glEnable(2848);
            GL11.glDisable(3553);
            GL11.glDisable(2929);
            GL11.glDepthMask(false);
            GL11.glLineWidth(lineWidth);
            GL11.glColor4f(r, g, b, a);
            GL11.glBegin(1);
            GL11.glVertex3d(startX, startY, startZ);
            GL11.glVertex3d(targetX, targetY, targetZ);
            GL11.glEnd();
            GL11.glLineWidth(1.0F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glDepthMask(true);
            GL11.glEnable(2929);
            GL11.glEnable(3553);
            GL11.glDisable(2848);
            GL11.glDisable(3042);
            GL11.glPopMatrix();
         }
      }
   }

   public static void dGR(int left, int top, int right, int bottom, int startColor, int endColor) {
      gradientRect(left, top, right, bottom, startColor, endColor);
   }

   public static void db(int w, int h, int r) {
      int c = r == -1 ? -1089466352 : r;
      Gui.drawRect(0, 0, w, h, c);
   }

   public static void drawColoredString(String text, char lineSplit, int x, int y, long s, long shift, boolean rect, FontRenderer fontRenderer) {
      int bX = x;
      int l = 0;
      long r = 0L;

      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         if (c == lineSplit) {
            l++;
            x = bX;
            y += fontRenderer.FONT_HEIGHT + 5;
            r = shift * l;
         } else {
            fontRenderer.drawString(String.valueOf(c), x, y, Utils.getChroma(s, r), rect);
            x += fontRenderer.getCharWidth(c);
            if (c != ' ') {
               r -= 90L;
            }
         }
      }
   }

   public static void drawCircle(double x, double y, double z, double radius, int sides, float lineWidth, int color, boolean chroma) {
      float a = (color >> 24 & 0xFF) / 255.0F;
      float r = (color >> 16 & 0xFF) / 255.0F;
      float g = (color >> 8 & 0xFF) / 255.0F;
      float b = (color & 0xFF) / 255.0F;
      mc.entityRenderer.disableLightmap();
      GL11.glDisable(3553);
      GL11.glEnable(3042);
      GL11.glBlendFunc(770, 771);
      GL11.glDisable(2929);
      GL11.glEnable(2848);
      GL11.glDepthMask(false);
      GL11.glLineWidth(lineWidth);
      if (!chroma) {
         GL11.glColor4f(r, g, b, a);
      }

      GL11.glBegin(1);
      long d = 0L;
      long ed = 15000L / sides;
      long hed = ed / 2L;

      for (int i = 0; i < sides * 2; i++) {
         if (chroma) {
            if (i % 2 != 0) {
               if (i == 47) {
                  d = hed;
               }

               d += ed;
            }

            int c = Utils.getChroma(2L, d);
            float r2 = (c >> 16 & 0xFF) / 255.0F;
            float g2 = (c >> 8 & 0xFF) / 255.0F;
            float b2 = (c & 0xFF) / 255.0F;
            GL11.glColor3f(r2, g2, b2);
         }

         double angle = (Math.PI * 2) * i / sides + Math.toRadians(180.0);
         GL11.glVertex3d(x + Math.cos(angle) * radius, y, z + Math.sin(angle) * radius);
      }

      GL11.glEnd();
      GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
      GL11.glDepthMask(true);
      GL11.glDisable(2848);
      GL11.glEnable(2929);
      GL11.glDisable(3042);
      GL11.glEnable(3553);
      mc.entityRenderer.enableLightmap();
   }

   public static void drawCaret(float x, float y, int color, double width, double length) {
      GL11.glPushMatrix();
      GL11.glEnable(2848);
      GL11.glDisable(3553);
      glColor(color);
      GL11.glLineWidth((float)width);
      float halfWidth = (float)(width / 2.0);
      float xOffset = halfWidth / 2.0F;
      float yOffset = halfWidth / 2.0F;
      GL11.glBegin(1);
      GL11.glVertex2d(x - xOffset, y + yOffset);
      GL11.glVertex2d(x + length - xOffset, y - length + yOffset);
      GL11.glVertex2d(x + length - xOffset, y - length + yOffset);
      GL11.glVertex2d(x + 2.0 * length - xOffset, y + yOffset);
      GL11.glEnd();
      GL11.glEnable(3553);
      GL11.glDisable(2848);
      GL11.glPopMatrix();
   }

   public static void drawTriangle(double x, double y, double size, double widthDiv, double heightDiv, int color) {
      boolean blend = GL11.glIsEnabled(3042);
      GL11.glEnable(3042);
      GL11.glDisable(3553);
      GL11.glBlendFunc(770, 771);
      GL11.glEnable(2848);
      GL11.glPushMatrix();
      glColor(color);
      GL11.glBegin(7);
      GL11.glVertex2d(x, y);
      GL11.glVertex2d(x - size / widthDiv, y + size);
      GL11.glVertex2d(x, y + size / heightDiv);
      GL11.glVertex2d(x + size / widthDiv, y + size);
      GL11.glVertex2d(x, y);
      GL11.glEnd();
      GL11.glColor4f(0.0F, 0.0F, 0.0F, 0.8F);
      GL11.glBegin(2);
      GL11.glVertex2d(x, y);
      GL11.glVertex2d(x - size / widthDiv, y + size);
      GL11.glVertex2d(x, y + size / heightDiv);
      GL11.glVertex2d(x + size / widthDiv, y + size);
      GL11.glVertex2d(x, y);
      GL11.glEnd();
      GL11.glPopMatrix();
      GL11.glEnable(3553);
      if (!blend) {
         GL11.glDisable(3042);
      }

      GL11.glDisable(2848);
   }

   public static void glColor(int n) {
      setColor(n);
   }

   public static void drawRoundedGradientOutlinedRectangle(float x, float y, float x2, float y2, float radius, int n6, int n7, int n8) {
      roundedRectBorder(x, y, x2, y2, radius, n6, n7, n8);
   }

   public static void draw2DPolygon(double x, double y, double radius, int sides, int color) {
      if (sides >= 3) {
         float a = (color >> 24 & 0xFF) / 255.0F;
         float r = (color >> 16 & 0xFF) / 255.0F;
         float g = (color >> 8 & 0xFF) / 255.0F;
         float b = (color & 0xFF) / 255.0F;
         Tessellator tessellator = Tessellator.getInstance();
         WorldRenderer worldrenderer = tessellator.getWorldRenderer();
         GlStateManager.enableBlend();
         GlStateManager.disableTexture2D();
         GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
         GL11.glEnable(2848);
         GL11.glColor4f(r, g, b, a);
         double rad180 = Math.toRadians(180.0);
         worldrenderer.begin(6, DefaultVertexFormats.POSITION);

         for (int i = 0; i < sides; i++) {
            double angle = (Math.PI * 2) * i / sides + rad180;
            worldrenderer.pos(x + Math.sin(angle) * radius, y + Math.cos(angle) * radius, 0.0).endVertex();
         }

         tessellator.draw();
         GlStateManager.enableTexture2D();
         GlStateManager.disableBlend();
      }
   }

   public static Framebuffer createFrameBuffer(Framebuffer framebuffer) {
      return createFrameBuffer(framebuffer, false);
   }

   public static Framebuffer createFrameBuffer(Framebuffer framebuffer, boolean depth) {
      if (needsNewFramebuffer(framebuffer)) {
         if (framebuffer != null) {
            framebuffer.deleteFramebuffer();
         }

         return new Framebuffer(mc.displayWidth, mc.displayHeight, depth);
      } else {
         return framebuffer;
      }
   }

   public static boolean needsNewFramebuffer(Framebuffer framebuffer) {
      return framebuffer == null || framebuffer.framebufferWidth != mc.displayWidth || framebuffer.framebufferHeight != mc.displayHeight;
   }

   public static void drawFramebufferFullscreen(Framebuffer framebuffer) {
      if (framebuffer != null) {
         ScaledResolution sr = new ScaledResolution(mc);
         GlStateManager.bindTexture(framebuffer.framebufferTexture);
         quad(0.0, 0.0, sr.getScaledWidth(), sr.getScaledHeight());
      }
   }

   public static void bindTexture(int texture) {
      GL11.glBindTexture(3553, texture);
   }

   public static void setAlphaLimit(float limit) {
      GlStateManager.enableAlpha();
      GlStateManager.alphaFunc(516, (float)(limit * 0.01));
   }

   public static Color interpolateColorC(Color color1, Color color2, float amount) {
      amount = Math.min(1.0F, Math.max(0.0F, amount));
      return new Color(
         interpolateInt(color1.getRed(), color2.getRed(), amount),
         interpolateInt(color1.getGreen(), color2.getGreen(), amount),
         interpolateInt(color1.getBlue(), color2.getBlue(), amount),
         interpolateInt(color1.getAlpha(), color2.getAlpha(), amount)
      );
   }

   public static int interpolateInt(int oldValue, int newValue, double interpolationValue) {
      return interpolate(oldValue, newValue, (float)interpolationValue).intValue();
   }

   public static Double interpolate(double oldValue, double newValue, double interpolationValue) {
      return oldValue + (newValue - oldValue) * interpolationValue;
   }

   public static void resetColor() {
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
   }

   public static Vec3 convertTo2D(int scaleFactor, double x, double y, double z) {
      GL11.glGetFloat(2982, MODELVIEW);
      GL11.glGetFloat(2983, PROJECTION);
      GL11.glGetInteger(2978, VIEWPORT);
      boolean result = GLU.gluProject((float)x, (float)y, (float)z, MODELVIEW, PROJECTION, VIEWPORT, SCREEN_COORDS);
      return result ? new Vec3(SCREEN_COORDS.get(0) / scaleFactor, (Display.getHeight() - SCREEN_COORDS.get(1)) / scaleFactor, SCREEN_COORDS.get(2)) : null;
   }

   public static RenderUtils.ProjectionContext captureProjectionContext(RenderUtils.ProjectionContext context, int scaleFactor) {
      if (context == null) {
         context = new RenderUtils.ProjectionContext();
      }

      context.scaleFactor = scaleFactor;
      FloatBuffer floatBuffer = (FloatBuffer)((Buffer)context.modelView).clear();
      floatBuffer = (FloatBuffer)((Buffer)context.projection).clear();
      IntBuffer intBuffer = (IntBuffer)((Buffer)context.viewport).clear();
      GL11.glGetFloat(2982, context.modelView);
      GL11.glGetFloat(2983, context.projection);
      GL11.glGetInteger(2978, context.viewport);
      floatBuffer = (FloatBuffer)((Buffer)context.modelView).rewind();
      floatBuffer = (FloatBuffer)((Buffer)context.projection).rewind();
      IntBuffer intBuffer2 = (IntBuffer)((Buffer)context.viewport).rewind();
      return context;
   }

   public static boolean projectTo2D(RenderUtils.ProjectionContext context, double x, double y, double z, double[] output) {
      return context == null ? false : projectTo2D(context, x, y, z, context.scaleFactor, output);
   }

   public static boolean projectTo2D(RenderUtils.ProjectionContext context, double x, double y, double z, int scaleFactor, double[] output) {
      if (context != null && output != null && output.length >= 3) {
         FloatBuffer floatBuffer = (FloatBuffer)((Buffer)context.screenCoords).clear();
         boolean result = GLU.gluProject((float)x, (float)y, (float)z, context.modelView, context.projection, context.viewport, context.screenCoords);
         if (!result) {
            return false;
         }

         output[0] = context.screenCoords.get(0) / scaleFactor;
         output[1] = (Display.getHeight() - context.screenCoords.get(1)) / scaleFactor;
         output[2] = context.screenCoords.get(2);
         return true;
      } else {
         return false;
      }
   }

   public static void drawRoundedRectangle(float x, float y, float x2, float y2, float radius, int color) {
      roundedRect(x, y, x2, y2, radius, color);
   }

   public static void drawRectangleGL(float x, float y, float x2, float y2, int color) {
      rect(x, y, x2, y2, color);
   }

   public static void drawRoundedGradientRect(float x, float y, float x2, float y2, float radius, int n6, int n7, int n8, int n9) {
      roundedRectGradient(x, y, x2, y2, radius, n6, n7, n8, n9);
   }

   public static int setAlpha(int rgb, double alpha) {
      if (alpha < 0.0 || alpha > 1.0) {
         alpha = 0.5;
      }

      return withAlpha(rgb, (int)(alpha * 255.0));
   }

   public static void draw2DCircle(float centerX, float centerY, float radius, int segments, float lineWidth, float r, float g, float b, float a) {
      GL11.glPushMatrix();
      GL11.glEnable(3042);
      GL11.glEnable(2884);
      GL11.glBlendFunc(770, 771);
      GL11.glDisable(3553);
      GL11.glEnable(2848);
      GL11.glColor4f(r, g, b, a);
      GL11.glLineWidth(lineWidth);
      GL11.glBegin(2);

      for (int i = 0; i <= segments; i++) {
         double theta = (Math.PI * 2) * i / segments;
         float x = (float)(radius * Math.cos(theta)) + centerX;
         float y = (float)(radius * Math.sin(theta)) + centerY;
         GL11.glVertex2f(x, y);
      }

      GL11.glEnd();
      GL11.glDisable(3042);
      GL11.glDisable(2884);
      GL11.glEnable(3553);
      GL11.glDisable(2848);
      GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
      GL11.glLineWidth(1.0F);
      GL11.glPopMatrix();
   }

   public static void draw2DCircleArc(float centerX, float centerY, float radius, float startAngle, float endAngle, float lineWidth, int color) {
      float r = (color >> 16 & 0xFF) / 255.0F;
      float g = (color >> 8 & 0xFF) / 255.0F;
      float b = (color & 0xFF) / 255.0F;
      float a = (color >> 24 & 0xFF) / 255.0F;
      GL11.glPushMatrix();
      GL11.glEnable(3042);
      GL11.glEnable(2884);
      GL11.glBlendFunc(770, 771);
      GL11.glDisable(3553);
      GL11.glEnable(2848);
      GL11.glColor4f(r, g, b, a);
      GL11.glLineWidth(lineWidth);
      GL11.glBegin(3);

      for (float angle = startAngle; angle <= endAngle; angle++) {
         double theta = Math.toRadians(angle + 180.0F);
         float x = (float)(radius * Math.cos(theta)) + centerX;
         float y = (float)(radius * Math.sin(theta)) + centerY;
         GL11.glVertex2f(x, y);
      }

      GL11.glEnd();
      GL11.glDisable(3042);
      GL11.glDisable(2884);
      GL11.glEnable(3553);
      GL11.glDisable(2848);
      GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
      GL11.glLineWidth(1.0F);
      GL11.glPopMatrix();
   }

   public static void drawHorizontalGradientRect(float left, float top, float right, float bottom, int leftColor, int rightColor) {
      float la = (leftColor >> 24 & 0xFF) / 255.0F;
      float lr = (leftColor >> 16 & 0xFF) / 255.0F;
      float lg = (leftColor >> 8 & 0xFF) / 255.0F;
      float lb = (leftColor & 0xFF) / 255.0F;
      float ra = (rightColor >> 24 & 0xFF) / 255.0F;
      float rr = (rightColor >> 16 & 0xFF) / 255.0F;
      float rg = (rightColor >> 8 & 0xFF) / 255.0F;
      float rb = (rightColor & 0xFF) / 255.0F;
      GlStateManager.disableTexture2D();
      GlStateManager.enableBlend();
      GlStateManager.disableAlpha();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      GlStateManager.shadeModel(7425);
      Tessellator tessellator = Tessellator.getInstance();
      WorldRenderer wr = tessellator.getWorldRenderer();
      wr.begin(7, DefaultVertexFormats.POSITION_COLOR);
      wr.pos(left, bottom, 0.0).color(lr, lg, lb, la).endVertex();
      wr.pos(right, bottom, 0.0).color(rr, rg, rb, ra).endVertex();
      wr.pos(right, top, 0.0).color(rr, rg, rb, ra).endVertex();
      wr.pos(left, top, 0.0).color(lr, lg, lb, la).endVertex();
      tessellator.draw();
      GlStateManager.shadeModel(7424);
      GlStateManager.disableBlend();
      GlStateManager.enableAlpha();
      GlStateManager.enableTexture2D();
   }

   public static void drawVerticalGradientRect(float left, float top, float right, float bottom, int topColor, int bottomColor) {
      gradientRect(left, top, right, bottom, bottomColor, topColor);
   }

   public static void renderItemAndEffectIntoGui3D(ItemStack stack, int xPos, int yPos) {
      if (stack != null) {
         if (!renderGuiItemInScreenSpace(stack, xPos, yPos)) {
            renderGuiItemDirectFallback(stack, xPos, yPos);
         }
      }
   }

   private static void renderGuiItemDirectFallback(ItemStack stack, int xPos, int yPos) {
      float previousBrightnessX = LightmapState.x;
      float previousBrightnessY = LightmapState.y;
      GlStateManager.pushMatrix();

      try {
         prepareGuiItemRenderState();
         GlStateManager.depthMask(true);
         GlStateManager.clear(256);
         OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
         GlStateManager.pushMatrix();
         boolean normalizeEnabled = GL11.glIsEnabled(2977);

         try {
            GlStateManager.scale(1.0F, 1.0F, -0.01F);
            GlStateManager.enableNormalize();
            RenderHelper.enableGUIStandardItemLighting();
            mc.getRenderItem().zLevel = -150.0F;
            mc.getRenderItem().renderItemAndEffectIntoGUI(stack, xPos, yPos);
         } finally {
            mc.getRenderItem().zLevel = 0.0F;
            if (!normalizeEnabled) {
               GlStateManager.disableNormalize();
            }

            GlStateManager.popMatrix();
         }
      } finally {
         RenderHelper.disableStandardItemLighting();
         OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, previousBrightnessX, previousBrightnessY);
         prepareGuiTextureRenderState();
         GlStateManager.disableBlend();
         GlStateManager.popMatrix();
      }
   }

   private static boolean projectGuiItemPoint(double x, double y) {
      FloatBuffer floatBuffer = (FloatBuffer)((Buffer)GUI_ITEM_PROJECTION.modelView).rewind();
      floatBuffer = (FloatBuffer)((Buffer)GUI_ITEM_PROJECTION.projection).rewind();
      IntBuffer intBuffer = (IntBuffer)((Buffer)GUI_ITEM_PROJECTION.viewport).rewind();
      floatBuffer = (FloatBuffer)((Buffer)GUI_ITEM_PROJECTION.screenCoords).clear();
      if (!GLU.gluProject(
         (float)x,
         (float)y,
         0.0F,
         GUI_ITEM_PROJECTION.modelView,
         GUI_ITEM_PROJECTION.projection,
         GUI_ITEM_PROJECTION.viewport,
         GUI_ITEM_PROJECTION.screenCoords
      )) {
         return false;
      }

      GUI_ITEM_PROJECTED_POINT[0] = GUI_ITEM_PROJECTION.screenCoords.get(0) - GUI_ITEM_PROJECTION.viewport.get(0);
      GUI_ITEM_PROJECTED_POINT[1] = GUI_ITEM_PROJECTION.viewport.get(3) - (GUI_ITEM_PROJECTION.screenCoords.get(1) - GUI_ITEM_PROJECTION.viewport.get(1));
      GUI_ITEM_PROJECTED_POINT[2] = GUI_ITEM_PROJECTION.screenCoords.get(2);
      return GUI_ITEM_PROJECTED_POINT[2] >= 0.0 && GUI_ITEM_PROJECTED_POINT[2] <= 1.0;
   }

   private static boolean renderGuiItemInScreenSpace(ItemStack stack, int xPos, int yPos) {
      captureProjectionContext(GUI_ITEM_PROJECTION, 1);
      int viewportWidth = GUI_ITEM_PROJECTION.viewport.get(2);
      int viewportHeight = GUI_ITEM_PROJECTION.viewport.get(3);
      if (viewportWidth > 0 && viewportHeight > 0) {
         if (!projectGuiItemPoint(xPos + 8.0, yPos + 8.0)) {
            return false;
         }

         double centerX = GUI_ITEM_PROJECTED_POINT[0];
         double centerY = GUI_ITEM_PROJECTED_POINT[1];
         if (!projectGuiItemPoint(xPos + 16, yPos + 8.0)) {
            return false;
         }

         double halfWidth = Math.hypot(GUI_ITEM_PROJECTED_POINT[0] - centerX, GUI_ITEM_PROJECTED_POINT[1] - centerY);
         if (!projectGuiItemPoint(xPos + 8.0, yPos + 16)) {
            return false;
         }

         double halfHeight = Math.hypot(GUI_ITEM_PROJECTED_POINT[0] - centerX, GUI_ITEM_PROJECTED_POINT[1] - centerY);
         double renderScale = (halfWidth + halfHeight) / 16.0;
         if (Double.isFinite(renderScale) && !(renderScale <= 0.0)) {
            double renderPixelSize = Math.max(1.0, Math.round(16.0 * renderScale));
            renderScale = renderPixelSize / 16.0;
            double screenX = Math.round(centerX - renderPixelSize * 0.5);
            double screenY = Math.round(centerY - renderPixelSize * 0.5);
            int previousMatrixMode = GL11.glGetInteger(2976);
            int previousProgram = OpenGlHelper.shadersSupported ? GL11.glGetInteger(35725) : 0;
            float previousBrightnessX = LightmapState.x;
            float previousBrightnessY = LightmapState.y;
            float previousZLevel = mc.getRenderItem().zLevel;
            boolean fogEnabled = GL11.glIsEnabled(2912);
            boolean scissorEnabled = GL11.glIsEnabled(3089);
            boolean projectionPushed = false;
            boolean modelViewPushed = false;
            if (scissorEnabled) {
               IntBuffer intBuffer = (IntBuffer)((Buffer)GUI_ITEM_SCISSOR).clear();
               GL11.glGetInteger(3088, GUI_ITEM_SCISSOR);
            }

            try {
               if (OpenGlHelper.shadersSupported) {
                  OpenGlHelper.glUseProgram(0);
               }

               GL11.glDisable(3089);
               GlStateManager.disableFog();
               prepareGuiItemRenderState();
               GlStateManager.depthMask(true);
               GlStateManager.clear(256);
               GlStateManager.matrixMode(5889);
               GlStateManager.pushMatrix();
               projectionPushed = true;
               GlStateManager.loadIdentity();
               GlStateManager.ortho(0.0, viewportWidth / renderScale, viewportHeight / renderScale, 0.0, 1000.0, 3000.0);
               GlStateManager.matrixMode(5888);
               GlStateManager.pushMatrix();
               modelViewPushed = true;
               GlStateManager.loadIdentity();
               GlStateManager.translate(0.0F, 0.0F, -2000.0F);
               RenderHelper.enableGUIStandardItemLighting();
               OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
               GlStateManager.translate((float)(screenX / renderScale), (float)(screenY / renderScale), 0.0F);
               mc.getRenderItem().zLevel = 0.0F;
               mc.getRenderItem().renderItemAndEffectIntoGUI(stack, 0, 0);
               return true;
            } finally {
               mc.getRenderItem().zLevel = previousZLevel;
               RenderHelper.disableStandardItemLighting();
               OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, previousBrightnessX, previousBrightnessY);
               if (modelViewPushed) {
                  GlStateManager.matrixMode(5888);
                  GlStateManager.popMatrix();
               }

               if (projectionPushed) {
                  GlStateManager.matrixMode(5889);
                  GlStateManager.popMatrix();
               }

               GlStateManager.matrixMode(previousMatrixMode);
               if (OpenGlHelper.shadersSupported) {
                  OpenGlHelper.glUseProgram(previousProgram);
               }

               if (fogEnabled) {
                  GlStateManager.enableFog();
               } else {
                  GlStateManager.disableFog();
               }

               if (scissorEnabled) {
                  GL11.glEnable(3089);
                  GL11.glScissor(GUI_ITEM_SCISSOR.get(0), GUI_ITEM_SCISSOR.get(1), GUI_ITEM_SCISSOR.get(2), GUI_ITEM_SCISSOR.get(3));
               } else {
                  GL11.glDisable(3089);
               }

               prepareGuiTextureRenderState();
               GlStateManager.disableBlend();
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static int getDurabilityColor(float ratio) {
      if (ratio > 0.6F) {
         return 65280;
      } else {
         return ratio > 0.3F ? 16776960 : 16711680;
      }
   }

   public static void drawDurabilityBar(int xPos, int yPos, float durabilityRatio) {
      int barWidth = (int)(durabilityRatio * 13.0F);
      int barColor = getDurabilityColor(durabilityRatio);
      GlStateManager.disableTexture2D();
      Tessellator tess = Tessellator.getInstance();
      WorldRenderer wr = tess.getWorldRenderer();
      wr.begin(7, DefaultVertexFormats.POSITION_COLOR);
      wr.pos(xPos + 2, yPos + 15, 0.0).color(0.0F, 0.0F, 0.0F, 1.0F).endVertex();
      wr.pos(xPos + 2, yPos + 16, 0.0).color(0.0F, 0.0F, 0.0F, 1.0F).endVertex();
      wr.pos(xPos + 15, yPos + 16, 0.0).color(0.0F, 0.0F, 0.0F, 1.0F).endVertex();
      wr.pos(xPos + 15, yPos + 15, 0.0).color(0.0F, 0.0F, 0.0F, 1.0F).endVertex();
      tess.draw();
      float r = (barColor >> 16 & 0xFF) / 255.0F;
      float g = (barColor >> 8 & 0xFF) / 255.0F;
      float b = (barColor & 0xFF) / 255.0F;
      wr.begin(7, DefaultVertexFormats.POSITION_COLOR);
      wr.pos(xPos + 2, yPos + 15, 0.0).color(r, g, b, 1.0F).endVertex();
      wr.pos(xPos + 2, yPos + 16, 0.0).color(r, g, b, 1.0F).endVertex();
      wr.pos(xPos + 2 + barWidth, yPos + 16, 0.0).color(r, g, b, 1.0F).endVertex();
      wr.pos(xPos + 2 + barWidth, yPos + 15, 0.0).color(r, g, b, 1.0F).endVertex();
      tess.draw();
      GlStateManager.enableTexture2D();
   }

   public static int getEnchantColor(int level) {
      switch (level) {
         case 1:
            return 16777215;
         case 2:
            return 5636095;
         case 3:
            return 43690;
         case 4:
            return 11141290;
         case 5:
            return 16755200;
         case 6:
         case 7:
         case 8:
         case 9:
         default:
            return level > 5 ? 16733695 : 16777215;
         case 10:
            return 16733695;
      }
   }

   public static int drawEnchantWithColor(FontRenderer fr, String letter, int level, int x, int y) {
      int letterWidth = fr.drawStringWithShadow(letter, x, y, 16777215);
      fr.drawStringWithShadow(String.valueOf(level), letterWidth, y, getEnchantColor(level));
      return letterWidth;
   }

   public static void prepareGuiTextureRenderState() {
      GlStateManager.disableLighting();
      GlStateManager.disableDepth();
      GlStateManager.depthMask(false);
      GlStateManager.enableTexture2D();
      GlStateManager.enableAlpha();
      GlStateManager.alphaFunc(516, 0.1F);
      GlStateManager.enableBlend();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
   }

   public static void prepareGuiItemRenderState() {
      GlStateManager.disableLighting();
      GlStateManager.enableTexture2D();
      GlStateManager.enableAlpha();
      GlStateManager.alphaFunc(516, 0.1F);
      GlStateManager.enableBlend();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      GlStateManager.enableDepth();
      GlStateManager.depthMask(true);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
   }

   public static String getEnchantmentAbbreviated(int id) {
      switch (id) {
         case 0:
            return "pt";
         case 1:
            return "frp";
         case 2:
            return "ff";
         case 3:
            return "blp";
         case 4:
            return "prp";
         case 5:
            return "thr";
         case 6:
            return "res";
         case 7:
            return "aa";
         case 8:
         case 9:
         case 10:
         case 11:
         case 12:
         case 13:
         case 14:
         case 15:
         case 22:
         case 23:
         case 24:
         case 25:
         case 26:
         case 27:
         case 28:
         case 29:
         case 30:
         case 31:
         case 36:
         case 37:
         case 38:
         case 39:
         case 40:
         case 41:
         case 42:
         case 43:
         case 44:
         case 45:
         case 46:
         case 47:
         default:
            return null;
         case 16:
            return "sh";
         case 17:
            return "smt";
         case 18:
            return "ban";
         case 19:
            return "kb";
         case 20:
            return "fa";
         case 21:
            return "lot";
         case 32:
            return "eff";
         case 33:
            return "sil";
         case 34:
            return "ub";
         case 35:
            return "for";
         case 48:
            return "pow";
         case 49:
            return "pun";
         case 50:
            return "flm";
         case 51:
            return "inf";
      }
   }

   public static ResourceLocation buildWhiteMaskedTexture(String resourcePath, String registryName, ResourceLocation fallback) {
      try (InputStream stream = Raven.class.getResourceAsStream(resourcePath)) {
         if (stream == null) {
            return fallback;
         }

         BufferedImage src = ImageIO.read(stream);
         int w = src.getWidth();
         int h = src.getHeight();
         BufferedImage dst = new BufferedImage(w, h, 2);

         for (int py = 0; py < h; py++) {
            for (int px = 0; px < w; px++) {
               int alpha = src.getRGB(px, py) >>> 24 & 0xFF;
               if (alpha > 0) {
                  dst.setRGB(px, py, alpha << 24 | 16777215);
               }
            }
         }

         return mc.getTextureManager().getDynamicTextureLocation(registryName, new DynamicTexture(dst));
      } catch (Exception e) {
         e.printStackTrace();
         return fallback;
      }
   }

   public static ResourceLocation getIcon(String resourcePath) {
      ResourceLocation cached = iconCache.get(resourcePath);
      if (cached != null) {
         return cached;
      }

      String registryName = "raven_icon_" + resourcePath.hashCode();
      ResourceLocation icon = buildWhiteMaskedTexture(resourcePath, registryName, null);
      if (icon != null) {
         iconCache.put(resourcePath, icon);
      }

      return icon;
   }

   public static void drawIcon(ResourceLocation texture, float x, float y, int size, int argbColor) {
      if (texture != null) {
         boolean depthEnabled = GL11.glIsEnabled(2929);
         boolean blendEnabled = GL11.glIsEnabled(3042);
         boolean depthMask = GL11.glGetBoolean(2930);
         prepareGuiTextureRenderState();
         mc.getTextureManager().bindTexture(texture);
         float a = (argbColor >>> 24 & 0xFF) / 255.0F;
         float r = (argbColor >> 16 & 0xFF) / 255.0F;
         float g = (argbColor >> 8 & 0xFF) / 255.0F;
         float b = (argbColor & 0xFF) / 255.0F;
         GlStateManager.color(r, g, b, a);
         GL11.glPushMatrix();
         GL11.glTranslatef(x, y, 0.0F);
         Gui.drawModalRectWithCustomSizedTexture(0, 0, 0.0F, 0.0F, size, size, size, size);
         GL11.glPopMatrix();
         restoreGuiRenderState(depthEnabled, blendEnabled, depthMask);
      }
   }

   public static void restoreGuiRenderState(boolean depthEnabled, boolean blendEnabled, boolean depthMask) {
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      if (blendEnabled) {
         GlStateManager.enableBlend();
      } else {
         GlStateManager.disableBlend();
      }

      if (depthEnabled) {
         GlStateManager.enableDepth();
      } else {
         GlStateManager.disableDepth();
      }

      GlStateManager.depthMask(depthMask);
   }

   public static void updateResolution() {
      ScaledResolution sr = new ScaledResolution(mc);
      scaledWidth = sr.getScaledWidth();
      scaledWidthD = (int)sr.getScaledWidth_double();
      scaledHeight = sr.getScaledHeight();
      scaledHeightD = (int)sr.getScaledHeight_double();
      scaleFactor = sr.getScaleFactor();
   }

   public static int rainbow(long speed, long... offset) {
      long l2 = System.currentTimeMillis() + (offset.length > 0 ? offset[0] : 0L);
      return Color.getHSBColor((float)(l2 % (15000L / speed)) / (15000.0F / (float)speed), 0.75F, 1.0F).getRGB();
   }

   public static int blend(Color color, Color color2, double d) {
      int n = (int)(d * 255.0);
      int n2 = 255 - n;
      int r = color.getRed() * n + color2.getRed() * n2 >> 8;
      int g = color.getGreen() * n + color2.getGreen() * n2 >> 8;
      int b = color.getBlue() * n + color2.getBlue() * n2 >> 8;
      return 0xFF000000 | r << 16 | g << 8 | b;
   }

   public static int withAlpha(int rgb, int alpha) {
      return rgb & 16777215 | alpha << 24;
   }

   public static int clampAlpha(int n) {
      if (n > 255) {
         return 255;
      } else {
         return n < 4 ? 4 : n;
      }
   }

   public static String dots(long period) {
      StringBuilder sb = new StringBuilder();
      int n = (int)(System.currentTimeMillis() / period % 4L);

      for (int i = 0; i < n; i++) {
         sb.append('.');
      }

      return sb.toString();
   }

   public static void setColor(int n) {
      float a = (n >> 24 & 0xFF) / 255.0F;
      float r = (n >> 16 & 0xFF) / 255.0F;
      float g = (n >> 8 & 0xFF) / 255.0F;
      float b = (n & 0xFF) / 255.0F;
      GlStateManager.color(r, g, b, a);
   }

   public static void roundedRect(float x, float y, float x2, float y2, float r, int color) {
      float value;
      float value2;
      float value3;
      float value4;
      r = Math.min(r, Math.min(((value3 = x2 * 2.0F) - (value = x * 2.0F)) / 2.0F, ((value4 = y2 * 2.0F) - (value2 = y * 2.0F)) / 2.0F));
      float f6 = value + r;
      float f7 = value2 + r;
      float f8 = value3 - r;
      float f9 = value4 - r;
      GL11.glPushAttrib(0);
      GL11.glScaled(0.5, 0.5, 0.5);
      GL11.glEnable(3042);
      GL11.glDisable(3553);
      GL11.glEnable(2848);
      GL11.glBegin(9);
      setColor(color);

      for (int n = 0; n <= 30; n++) {
         GL11.glVertex2d(f6 + SIN_0_90[n] * -r, f7 + COS_0_90[n] * -r);
      }

      for (int i = 0; i <= 30; i++) {
         GL11.glVertex2d(f6 + SIN_90_180[i] * -r, f9 + COS_90_180[i] * -r);
      }

      for (int j = 0; j <= 30; j++) {
         GL11.glVertex2d(f8 + SIN_0_90[j] * r, f9 + COS_0_90[j] * r);
      }

      for (int k = 0; k <= 30; k++) {
         GL11.glVertex2d(f8 + SIN_90_180[k] * r, f7 + COS_90_180[k] * r);
      }

      GL11.glEnd();
      GL11.glEnable(3553);
      GL11.glDisable(3042);
      GL11.glDisable(2848);
      GL11.glEnable(3553);
      GL11.glScaled(2.0, 2.0, 2.0);
      GL11.glPopAttrib();
      resetColor();
   }

   public static void rect(float x, float y, float x2, float y2, int color) {
      beginRect();
      rawRect(x, y, x2, y2, color);
      endRect();
   }

   public static void beginRect() {
      GlStateManager.enableBlend();
      GlStateManager.disableTexture2D();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
   }

   public static void rawRect(float f, float f2, float f3, float f4, int n) {
      rawRect((double)f, (double)f2, (double)f3, (double)f4, n);
   }

   public static void rawRect(double f, double f2, double f3, double f4, int n) {
      if (f < f3) {
         double t = f;
         f = f3;
         f3 = t;
      }

      if (f2 < f4) {
         double t = f2;
         f2 = f4;
         f4 = t;
      }

      float a = (n >>> 24) / 255.0F;
      float r = (n >> 16 & 0xFF) / 255.0F;
      float g = (n >> 8 & 0xFF) / 255.0F;
      float b = (n & 0xFF) / 255.0F;
      GlStateManager.color(r, g, b, a);
      Tessellator tessellator = Tessellator.getInstance();
      WorldRenderer wr = tessellator.getWorldRenderer();
      wr.begin(7, DefaultVertexFormats.POSITION);
      wr.pos(f, f4, 0.0).endVertex();
      wr.pos(f3, f4, 0.0).endVertex();
      wr.pos(f3, f2, 0.0).endVertex();
      wr.pos(f, f2, 0.0).endVertex();
      tessellator.draw();
   }

   public static void endRect() {
      resetColor();
      GlStateManager.enableTexture2D();
      GlStateManager.disableBlend();
   }

   public static void quad(double x, double y, double w, double h) {
      GL11.glBegin(7);
      GL11.glTexCoord2f(0.0F, 0.0F);
      GL11.glVertex2d(x, y + h);
      GL11.glTexCoord2f(1.0F, 0.0F);
      GL11.glVertex2d(x + w, y + h);
      GL11.glTexCoord2f(1.0F, 1.0F);
      GL11.glVertex2d(x + w, y);
      GL11.glTexCoord2f(0.0F, 1.0F);
      GL11.glVertex2d(x, y);
      GL11.glEnd();
   }

   public static void screenQuad() {
      quad(0.0, 0.0, scaledWidth, scaledHeight);
   }

   public static void drawItem(ItemStack stack, float x, float y) {
      if (stack != null && stack.getItem() != null) {
         RenderHelper.enableGUIStandardItemLighting();
         RenderItem renderItem = mc.getRenderItem();
         renderItem.zLevel = -100.0F;
         IBakedModel model = renderItem.getItemModelMesher().getItemModel(stack);
         GlStateManager.pushMatrix();
         mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
         mc.getTextureManager().getTexture(TextureMap.locationBlocksTexture).setBlurMipmap(false, false);
         GlStateManager.enableRescaleNormal();
         GlStateManager.enableBlend();
         GlStateManager.blendFunc(770, 771);
         resetColor();
         GlStateManager.translate(x, y, 100.0F + renderItem.zLevel);
         GlStateManager.translate(8.0F, 8.0F, 0.0F);
         GlStateManager.scale(1.0F, 1.0F, -1.0F);
         GlStateManager.scale(0.5F, 0.5F, 0.5F);
         if (model.isGui3d()) {
            GlStateManager.scale(40.0F, 40.0F, 40.0F);
            GlStateManager.rotate(210.0F, 1.0F, 0.0F, 0.0F);
            GlStateManager.rotate(-135.0F, 0.0F, 1.0F, 0.0F);
            GlStateManager.enableLighting();
         } else {
            GlStateManager.scale(64.0F, 64.0F, 64.0F);
            GlStateManager.rotate(180.0F, 1.0F, 0.0F, 0.0F);
            GlStateManager.disableLighting();
         }

         model = NativeHooks.handleCameraTransforms(model, TransformType.GUI);
         renderItem.renderItem(stack, model);
         GlStateManager.disableBlend();
         GlStateManager.disableRescaleNormal();
         GlStateManager.disableLighting();
         GlStateManager.popMatrix();
         mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
         mc.getTextureManager().getTexture(TextureMap.locationBlocksTexture).restoreLastBlurMipmap();
         renderItem.zLevel = 0.0F;
         RenderHelper.disableStandardItemLighting();
      }
   }

   public static int blendInt(int n, int n2, double d) {
      int n3 = (int)(d * 255.0);
      int n4 = 255 - n3;
      int a = (n >> 24 & 0xFF) * n3 + (n2 >> 24 & 0xFF) * n4 >> 8;
      int r = (n >> 16 & 0xFF) * n3 + (n2 >> 16 & 0xFF) * n4 >> 8;
      int g = (n >> 8 & 0xFF) * n3 + (n2 >> 8 & 0xFF) * n4 >> 8;
      int b = (n & 0xFF) * n3 + (n2 & 0xFF) * n4 >> 8;
      return a << 24 | r << 16 | g << 8 | b;
   }

   public static void gradientRect(float x, float y, float x2, float y2, int bottomColor, int topColor) {
      if (x < x2) {
         float t = x;
         x = x2;
         x2 = t;
      }

      if (y < y2) {
         float t = y;
         y = y2;
         y2 = t;
      }

      float a = (bottomColor >> 24 & 0xFF) / 255.0F;
      float r = (bottomColor >> 16 & 0xFF) / 255.0F;
      float g = (bottomColor >> 8 & 0xFF) / 255.0F;
      float b = (bottomColor & 0xFF) / 255.0F;
      float a2 = (topColor >> 24 & 0xFF) / 255.0F;
      float r2 = (topColor >> 16 & 0xFF) / 255.0F;
      float g2 = (topColor >> 8 & 0xFF) / 255.0F;
      float b2 = (topColor & 0xFF) / 255.0F;
      GlStateManager.disableTexture2D();
      GlStateManager.enableBlend();
      GlStateManager.disableAlpha();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      GlStateManager.shadeModel(7425);
      Tessellator tessellator = Tessellator.getInstance();
      WorldRenderer wr = tessellator.getWorldRenderer();
      wr.begin(7, DefaultVertexFormats.POSITION_COLOR);
      wr.pos(x2, y, 0.0).color(r, g, b, a).endVertex();
      wr.pos(x, y, 0.0).color(r, g, b, a).endVertex();
      wr.pos(x, y2, 0.0).color(r2, g2, b2, a2).endVertex();
      wr.pos(x2, y2, 0.0).color(r2, g2, b2, a2).endVertex();
      tessellator.draw();
      GlStateManager.shadeModel(7424);
      GlStateManager.disableBlend();
      GlStateManager.enableAlpha();
      GlStateManager.enableTexture2D();
   }

   public static void roundedRectBorder(float f, float f2, float f3, float f4, float f5, int n, int n2, int n3) {
      f *= 2.0F;
      f2 *= 2.0F;
      f3 *= 2.0F;
      f4 *= 2.0F;
      GL11.glPushAttrib(1);
      GL11.glScaled(0.5, 0.5, 0.5);
      GL11.glEnable(3042);
      GL11.glDisable(3553);
      GL11.glEnable(2848);
      GL11.glBegin(9);
      setColor(n);
      float f6 = f + f5;
      float f7 = f2 + f5;
      float f8 = f3 - f5;
      float f9 = f4 - f5;

      for (int i = 0; i <= 30; i++) {
         GL11.glVertex2d(f6 + SIN_0_90[i] * -f5, f7 + COS_0_90[i] * -f5);
      }

      for (int j = 0; j <= 30; j++) {
         GL11.glVertex2d(f6 + SIN_90_180[j] * -f5, f9 + COS_90_180[j] * -f5);
      }

      for (int k = 0; k <= 30; k++) {
         GL11.glVertex2d(f8 + SIN_0_90[k] * f5, f9 + COS_0_90[k] * f5);
      }

      for (int m = 0; m <= 30; m++) {
         GL11.glVertex2d(f8 + SIN_90_180[m] * f5, f7 + COS_90_180[m] * f5);
      }

      GL11.glEnd();
      GL11.glPushMatrix();
      GL11.glShadeModel(7425);
      GL11.glLineWidth(2.0F);
      GL11.glBegin(2);
      if (n2 != 0) {
         setColor(n2);
      }

      for (int p = 0; p <= 30; p++) {
         GL11.glVertex2d(f6 + SIN_0_90[p] * -f5, f7 + COS_0_90[p] * -f5);
      }

      for (int q = 0; q <= 30; q++) {
         GL11.glVertex2d(f6 + SIN_90_180[q] * -f5, f9 + COS_90_180[q] * -f5);
      }

      if (n3 != 0) {
         setColor(n3);
      }

      for (int index = 0; index <= 30; index++) {
         GL11.glVertex2d(f8 + SIN_0_90[index] * f5, f9 + COS_0_90[index] * f5);
      }

      for (int index2 = 0; index2 <= 30; index2++) {
         GL11.glVertex2d(f8 + SIN_90_180[index2] * f5, f7 + COS_90_180[index2] * f5);
      }

      GL11.glEnd();
      GL11.glPopMatrix();
      GL11.glEnable(3553);
      GL11.glDisable(3042);
      GL11.glDisable(2848);
      GL11.glEnable(3553);
      GL11.glScaled(2.0, 2.0, 2.0);
      GL11.glPopAttrib();
      GL11.glLineWidth(1.0F);
      GL11.glShadeModel(7424);
      resetColor();
   }

   public static void roundedRectGradient(float f, float f2, float f3, float f4, float f5, int n, int n2, int n3, int n4) {
      float value;
      float value2;
      float value3;
      float value4;
      f5 = Math.min(f5, Math.min(((value3 = f3 * 2.0F) - (value = f * 2.0F)) / 2.0F, ((value4 = f4 * 2.0F) - (value2 = f2 * 2.0F)) / 2.0F));
      float f6 = value + f5;
      float f7 = value2 + f5;
      float f8 = value3 - f5;
      float f9 = value4 - f5;
      GL11.glEnable(3042);
      GL11.glDisable(3553);
      GL11.glBlendFunc(770, 771);
      GL11.glEnable(2848);
      GL11.glShadeModel(7425);
      GL11.glPushAttrib(0);
      GL11.glScaled(0.5, 0.5, 0.5);
      GL11.glEnable(3042);
      GL11.glDisable(3553);
      GL11.glEnable(2848);
      GL11.glShadeModel(7425);
      GL11.glBegin(9);
      setColor(n);

      for (int i = 0; i <= 30; i++) {
         GL11.glVertex2d(f6 + SIN_0_90[i] * -f5, f7 + COS_0_90[i] * -f5);
      }

      setColor(n2);

      for (int j = 0; j <= 30; j++) {
         GL11.glVertex2d(f6 + SIN_90_180[j] * -f5, f9 + COS_90_180[j] * -f5);
      }

      setColor(n3);

      for (int k = 0; k <= 30; k++) {
         GL11.glVertex2d(f8 + SIN_0_90[k] * f5, f9 + COS_0_90[k] * f5);
      }

      setColor(n4);

      for (int m = 0; m <= 30; m++) {
         GL11.glVertex2d(f8 + SIN_90_180[m] * f5, f7 + COS_90_180[m] * f5);
      }

      GL11.glEnd();
      GL11.glEnable(3553);
      GL11.glDisable(3042);
      GL11.glDisable(2848);
      GL11.glDisable(3042);
      GL11.glEnable(3553);
      GL11.glScaled(2.0, 2.0, 2.0);
      GL11.glPopAttrib();
      GL11.glEnable(3553);
      GL11.glDisable(3042);
      GL11.glDisable(2848);
      GL11.glShadeModel(7424);
      resetColor();
   }

   public static void shadowText(String s, float x, float y, int color) {
      GlStateManager.enableBlend();
      mc.fontRendererObj.drawString(s, x, y, color, true);
      GlStateManager.disableBlend();
      resetColor();
   }

   static {
      for (int n = 0; n <= 90; n += 3) {
         double d = n * (float) (Math.PI / 180.0);
         SIN_0_90[n / 3] = Math.sin(d);
         COS_0_90[n / 3] = Math.cos(d);
      }

      for (int n = 90; n <= 180; n += 3) {
         double d = n * (float) (Math.PI / 180.0);
         SIN_90_180[(n - 90) / 3] = Math.sin(d);
         COS_90_180[(n - 90) / 3] = Math.cos(d);
      }

      MODELVIEW = BufferUtils.createFloatBuffer(16);
      PROJECTION = BufferUtils.createFloatBuffer(16);
      VIEWPORT = BufferUtils.createIntBuffer(16);
      SCREEN_COORDS = BufferUtils.createFloatBuffer(3);
      GUI_ITEM_PROJECTION = new RenderUtils.ProjectionContext();
      GUI_ITEM_PROJECTED_POINT = new double[3];
      GUI_ITEM_SCISSOR = BufferUtils.createIntBuffer(16);
      SCISSOR_PUSH_BUF = BufferUtils.createIntBuffer(16);
      scissorPushStack = new int[8][5];
      scissorPushDepth = 0;
      iconCache = new HashMap<>();
   }

   public static final class ProjectionContext {
      private int scaleFactor;
      private final FloatBuffer modelView = BufferUtils.createFloatBuffer(16);
      private final FloatBuffer projection = BufferUtils.createFloatBuffer(16);
      private final IntBuffer viewport = BufferUtils.createIntBuffer(16);
      private final FloatBuffer screenCoords = BufferUtils.createFloatBuffer(3);
   }
}
