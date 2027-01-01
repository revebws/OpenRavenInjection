package keystrokesmod.module.impl.render;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import io.github.raveninjection.client.event.game.RenderPlayerEvent.Post;
import io.github.raveninjection.client.event.game.TickEvent.ClientTickEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.runtime.EntityRenderRuntime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import keystrokesmod.Raven;
import keystrokesmod.mixin.impl.accessor.IAccessorEntityRenderer;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.client.Settings;
import keystrokesmod.module.impl.player.Freecam;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.RenderUtils.ProjectionContext;
import keystrokesmod.utility.shader.GlowShader;
import keystrokesmod.utility.shader.HeavyGlowShader;
import keystrokesmod.utility.shader.OutlineShader;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import org.lwjgl.opengl.GL11;

public class PlayerESP extends Module {
   public ColorSetting color;
   public ButtonSetting teamColor;
   public ButtonSetting rainbow;
   public GroupSetting espTypes;
   public ButtonSetting twoD;
   public ButtonSetting box;
   public ButtonSetting healthBar;
   public ButtonSetting outline;
   public ButtonSetting heavyGlow;
   public ButtonSetting shaded;
   public ButtonSetting skeleton;
   public ButtonSetting ring;
   public ButtonSetting redOnDamage;
   public ButtonSetting renderSelf;
   public ButtonSetting showInvis;
   private final SliderSetting maxDistance;
   private static final float RAD_TO_DEG = (float) (180.0 / Math.PI);
   public static boolean renderingOutlinePass = false;
   private final List<PlayerESP.EspRenderState> renderStates = new ArrayList<>();
   private final List<PlayerESP.EspRenderState> visibleRenderStates = new ArrayList<>();
   private final Map<EntityPlayer, PlayerESP.EspRenderState> playerRenderStates = new HashMap<>();
   private final double[] projectedPoint = new double[3];
   private ProjectionContext projectionContext;
   private int renderStateCount;
   private int visibleRenderStateCount;
   private Framebuffer outlineFramebuffer;
   private final OutlineShader outlineShader = new OutlineShader();
   private final HeavyGlowShader heavyGlowShader = new HeavyGlowShader();
   private final GlowShader glowShader = new GlowShader();

   public PlayerESP() {
      super("PlayerESP", Module.category.render, 0);
      this.liteModule = true;
      this.registerSetting(this.espTypes = new GroupSetting("Types"));
      this.registerSetting(this.twoD = new ButtonSetting(this.espTypes, "2D", false));
      this.registerSetting(this.box = new ButtonSetting(this.espTypes, "Box", false));
      this.registerSetting(this.outline = new ButtonSetting(this.espTypes, "Outline (Light Glow)", false));
      this.registerSetting(this.heavyGlow = new ButtonSetting(this.espTypes, "Outline (Heavy Glow)", false));
      this.registerSetting(this.ring = new ButtonSetting(this.espTypes, "Ring", false));
      this.registerSetting(this.shaded = new ButtonSetting(this.espTypes, "Shaded", false));
      this.registerSetting(this.skeleton = new ButtonSetting(this.espTypes, "Skeleton", false));
      this.registerSetting(this.color = new ColorSetting("Color", 0, 255, 0));
      this.registerSetting(this.rainbow = new ButtonSetting("Rainbow", false));
      this.registerSetting(this.healthBar = new ButtonSetting("Health bar", true));
      this.registerSetting(this.redOnDamage = new ButtonSetting("Red on damage", true));
      this.registerSetting(this.renderSelf = new ButtonSetting("Render self", false));
      this.registerSetting(this.teamColor = new ButtonSetting("Team color", false));
      this.registerSetting(this.showInvis = new ButtonSetting("Show invis", true));
      this.registerSetting(this.maxDistance = new SliderSetting("Max distance", 128.0, 32.0, 256.0, 8.0));
   }

   @Override
   public void onDisable() {
      this.clearRenderStates();
   }

   @SubscribeEvent
   public void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         if (Utils.nullCheck() && mc.theWorld != null) {
            this.updateRenderStates();
         } else {
            this.clearRenderStates();
         }
      }
   }

   @SubscribeEvent
   public void onRenderPlayerEvent(Post e) {
      if (this.skeleton.isToggled() && e.entityPlayer != null && Utils.nullCheck()) {
         PlayerESP.EspRenderState renderState = this.playerRenderStates.get(e.entityPlayer);
         if (renderState != null) {
            this.renderSkeleton(e.entityPlayer, e.renderer.getMainModel(), this.resolveBaseRenderColor(renderState), e.partialRenderTick);
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onRenderWorld(RenderWorldLastEvent e) {
      this.visibleRenderStateCount = 0;
      if (Utils.nullCheck()) {
         boolean renderWorldTypes = this.box.isToggled() || this.shaded.isToggled() || this.healthBar.isToggled() || this.ring.isToggled();
         boolean captureVisibleStates = this.outline.isToggled() || this.heavyGlow.isToggled() || this.twoD.isToggled();
         if (this.renderStateCount != 0 && (renderWorldTypes || captureVisibleStates)) {
            for (int i = 0; i < this.renderStateCount; i++) {
               PlayerESP.EspRenderState renderState = this.renderStates.get(i);
               EntityLivingBase entity = renderState.entity;
               if (entity != null && RenderUtils.isInViewFrustum(entity)) {
                  renderState.renderColor = this.resolveBaseRenderColor(renderState);
                  if (renderWorldTypes) {
                     this.render(entity, renderState.renderColor);
                  }

                  if (captureVisibleStates) {
                     this.addVisibleRenderState(renderState);
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onRenderOutline(RenderWorldLastEvent e) {
      if (Utils.nullCheck() && this.visibleRenderStateCount != 0) {
         if (this.outline.isToggled() || this.heavyGlow.isToggled()) {
            this.runOutlinePass(e.partialTicks);
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onRenderTwo2D(RenderWorldLastEvent e) {
      if (Utils.nullCheck() && this.visibleRenderStateCount != 0) {
         if (this.twoD.isToggled()) {
            this.renderTwoDPass(e.partialTicks);
         }
      }
   }

   private void runOutlinePass(float partialTicks) {
      if (this.heavyGlow.isToggled()) {
         this.runHeavyGlowPass(partialTicks);
      } else if (this.glowShader.isValid() && this.outlineShader.isValid() && this.visibleRenderStateCount != 0) {
         this.outlineFramebuffer = this.createOutlineFramebuffer(this.outlineFramebuffer);
         if (this.outlineFramebuffer != null) {
            mc.getFramebuffer().bindFramebuffer(true);
            GlStateManager.pushMatrix();
            GlStateManager.pushAttrib();
            this.outlineFramebuffer.framebufferClear();
            this.outlineFramebuffer.bindFramebuffer(true);
            ((IAccessorEntityRenderer)mc.entityRenderer).callSetupCameraTransform(partialTicks, 0);
            boolean shadows = mc.gameSettings.entityShadows;
            mc.gameSettings.entityShadows = false;
            renderingOutlinePass = true;
            this.glowShader.use();

            for (int i = 0; i < this.visibleRenderStateCount; i++) {
               PlayerESP.EspRenderState renderState = this.visibleRenderStates.get(i);
               EntityLivingBase ent = renderState.entity;
               int col = this.resolveOutlineColor(renderState);
               this.glowShader.setColor(col >> 16 & 0xFF, col >> 8 & 0xFF, col & 0xFF, col >> 24 & 0xFF);
               boolean invis = ent.isInvisible();
               if (this.showInvis.isToggled()) {
                  ent.setInvisible(false);
               }

               EntityRenderRuntime.renderStatic(mc.getRenderManager(), ent, partialTicks, true);
               ent.setInvisible(invis);
            }

            this.glowShader.stop();
            renderingOutlinePass = false;
            mc.gameSettings.entityShadows = shadows;
            mc.entityRenderer.disableLightmap();
            mc.entityRenderer.setupOverlayRendering();
            mc.getFramebuffer().bindFramebuffer(true);
            this.outlineShader.use();
            RenderUtils.drawFramebufferFullscreen(this.outlineFramebuffer);
            this.outlineShader.stop();
            this.outlineFramebuffer.framebufferClear();
            mc.getFramebuffer().bindFramebuffer(true);
            GlStateManager.popAttrib();
            GlStateManager.popMatrix();
            ((IAccessorEntityRenderer)mc.entityRenderer).callSetupCameraTransform(partialTicks, 0);
         }
      }
   }

   private void runHeavyGlowPass(float partialTicks) {
      if (OpenGlHelper.isFramebufferEnabled() && this.heavyGlowShader.isValid() && this.visibleRenderStateCount != 0) {
         this.outlineFramebuffer = this.createOutlineFramebuffer(this.outlineFramebuffer);
         RenderManager renderManager = mc.getRenderManager();
         boolean shadows = renderManager.isRenderShadow();
         int matrixMode = GL11.glGetInteger(2976);
         GL11.glMatrixMode(5889);
         GL11.glPushMatrix();
         GL11.glMatrixMode(5888);
         GL11.glPushMatrix();

         try {
            this.outlineFramebuffer.framebufferClear();
            this.outlineFramebuffer.bindFramebuffer(true);
            ((IAccessorEntityRenderer)mc.entityRenderer).callSetupCameraTransform(partialTicks, 0);
            renderManager.setRenderShadow(false);
            GlStateManager.disableLighting();
            GlStateManager.disableBlend();
            GlStateManager.enableAlpha();
            GlStateManager.alphaFunc(516, 0.001F);
            GlStateManager.depthMask(false);
            GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            GlStateManager.disableTexture2D();
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GlStateManager.enableTexture2D();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            renderingOutlinePass = true;

            for (int i = 0; i < this.visibleRenderStateCount; i++) {
               PlayerESP.EspRenderState renderState = this.visibleRenderStates.get(i);
               EntityLivingBase entity = renderState.entity;
               boolean invisible = entity.isInvisible();

               try {
                  if (this.showInvis.isToggled()) {
                     entity.setInvisible(false);
                  }

                  this.heavyGlowShader.useMask(this.resolveOutlineColor(renderState));
                  EntityRenderRuntime.renderStatic(renderManager, entity, partialTicks, true);
               } finally {
                  this.heavyGlowShader.stopMask();
                  entity.setInvisible(invisible);
               }
            }

            renderingOutlinePass = false;
            mc.entityRenderer.disableLightmap();
            mc.getFramebuffer().bindFramebuffer(true);
            mc.entityRenderer.setupOverlayRendering();
            GlStateManager.disableDepth();
            GlStateManager.depthMask(false);
            GlStateManager.disableLighting();
            GlStateManager.disableCull();
            GlStateManager.enableTexture2D();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            this.heavyGlowShader.render(this.outlineFramebuffer);
         } finally {
            this.heavyGlowShader.stopMask();
            renderingOutlinePass = false;
            renderManager.setRenderShadow(shadows);
            mc.getFramebuffer().bindFramebuffer(true);
            GL11.glMatrixMode(5888);
            GL11.glPopMatrix();
            GL11.glMatrixMode(5889);
            GL11.glPopMatrix();
            GL11.glMatrixMode(matrixMode);
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GlStateManager.bindTexture(0);
            GlStateManager.enableTexture2D();
            GlStateManager.enableDepth();
            GlStateManager.depthMask(true);
            GlStateManager.enableCull();
            GlStateManager.enableAlpha();
            GlStateManager.alphaFunc(516, 0.1F);
            GlStateManager.disableBlend();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
         }
      }
   }

   private Framebuffer createOutlineFramebuffer(Framebuffer framebuffer) {
      int width = mc.displayWidth;
      int height = mc.displayHeight;
      if (framebuffer == null || framebuffer.framebufferWidth != width || framebuffer.framebufferHeight != height) {
         if (framebuffer != null) {
            framebuffer.deleteFramebuffer();
         }

         framebuffer = new Framebuffer(width, height, false);
      }

      framebuffer.setFramebufferColor(0.0F, 0.0F, 0.0F, 0.0F);
      return framebuffer;
   }

   private void clearRenderStates() {
      this.renderStateCount = 0;
      this.visibleRenderStateCount = 0;
      this.playerRenderStates.clear();
   }

   private void updateRenderStates() {
      this.renderStateCount = 0;
      this.visibleRenderStateCount = 0;
      this.playerRenderStates.clear();
      double maxDistSq = this.maxDistance.getInput() * this.maxDistance.getInput();
      if (Raven.DEBUG && ModuleManager.debug.debugEntities.isToggled()) {
         for (Entity entity : mc.theWorld.loadedEntityList) {
            if (entity instanceof EntityLivingBase && entity != mc.thePlayer && RenderUtils.isWithinDistanceSqToRenderView(entity, maxDistSq)) {
               this.addRenderState((EntityLivingBase)entity, this.resolveStaticColor(entity));
            }
         }
      } else {
         EntityPlayer selfPlayer = Freecam.freeEntity == null ? mc.thePlayer : Freecam.freeEntity;
         boolean allowSelf = this.shouldRenderSelf(selfPlayer);

         for (EntityPlayer player : mc.theWorld.playerEntities) {
            if ((player != selfPlayer || allowSelf)
               && player.deathTime == 0
               && (this.showInvis.isToggled() || !player.isInvisible())
               && (selfPlayer == player || !AntiBot.isBot(player))
               && RenderUtils.isWithinDistanceSqToRenderView(player, maxDistSq)) {
               this.addRenderState(player, this.resolveStaticColor(player));
            }
         }
      }
   }

   private boolean shouldRenderSelf(EntityPlayer selfPlayer) {
      return selfPlayer == mc.thePlayer && this.renderSelf.isToggled() && (!Settings.hideFirstPersonESP.isToggled() || mc.gameSettings.thirdPersonView > 0);
   }

   private void addRenderState(EntityLivingBase entity, int staticColor) {
      if (this.renderStateCount >= this.renderStates.size()) {
         this.renderStates.add(new PlayerESP.EspRenderState());
      }

      PlayerESP.EspRenderState renderState = this.renderStates.get(this.renderStateCount++);
      renderState.set(entity, staticColor);
      if (entity instanceof EntityPlayer) {
         this.playerRenderStates.put((EntityPlayer)entity, renderState);
      }
   }

   private void addVisibleRenderState(PlayerESP.EspRenderState renderState) {
      if (this.visibleRenderStateCount >= this.visibleRenderStates.size()) {
         this.visibleRenderStates.add(renderState);
      } else {
         this.visibleRenderStates.set(this.visibleRenderStateCount, renderState);
      }

      this.visibleRenderStateCount++;
   }

   private int resolveStaticColor(Entity entity) {
      int rgb = this.teamColor.isToggled() ? Utils.getColorFromEntity(entity) : this.color.getColor();
      return Utils.mergeAlpha(rgb, 255);
   }

   private int resolveBaseRenderColor(PlayerESP.EspRenderState renderState) {
      return !this.teamColor.isToggled() && this.rainbow.isToggled() ? Utils.mergeAlpha(Utils.getChroma(2L, 0L), 255) : renderState.staticColor;
   }

   private int resolveOutlineColor(PlayerESP.EspRenderState renderState) {
      return this.redOnDamage.isToggled() && renderState.entity.hurtTime != 0 ? -65536 : renderState.renderColor;
   }

   public void render(Entity en, int rgb) {
      if (this.box.isToggled() || this.shaded.isToggled() || this.healthBar.isToggled() || this.ring.isToggled()) {
         if (this.box.isToggled()) {
            RenderUtils.renderEntity(en, 1, 0.0, 0.0, rgb, this.redOnDamage.isToggled());
         }

         if (this.shaded.isToggled()
            && (ModuleManager.murderMystery == null || !ModuleManager.murderMystery.isEnabled() || ModuleManager.murderMystery.isEmpty())) {
            RenderUtils.renderEntity(en, 2, 0.0, 0.0, rgb, this.redOnDamage.isToggled());
         }

         if (this.healthBar.isToggled()) {
            RenderUtils.renderEntity(en, 4, 0.0, 0.0, rgb, this.redOnDamage.isToggled());
         }

         if (this.ring.isToggled()) {
            RenderUtils.renderEntity(en, 6, 0.0, 0.0, rgb, this.redOnDamage.isToggled());
         }
      }
   }

   private void renderTwoDPass(float partialTicks) {
      RenderManager renderManager = mc.getRenderManager();
      if (renderManager != null) {
         ScaledResolution scaledResolution = new ScaledResolution(mc);
         ((IAccessorEntityRenderer)mc.entityRenderer).callSetupCameraTransform(partialTicks, 0);
         this.projectionContext = RenderUtils.captureProjectionContext(this.projectionContext, scaledResolution.getScaleFactor());
         mc.entityRenderer.setupOverlayRendering();
         int screenWidth = scaledResolution.getScaledWidth();
         int screenHeight = scaledResolution.getScaledHeight();

         for (int i = 0; i < this.visibleRenderStateCount; i++) {
            this.renderTwoD(this.visibleRenderStates.get(i), renderManager, screenWidth, screenHeight, partialTicks);
         }
      }
   }

   private void renderTwoD(PlayerESP.EspRenderState renderState, RenderManager renderManager, int screenWidth, int screenHeight, float partialTicks) {
      EntityLivingBase en = renderState.entity;
      double playerX = en.lastTickPosX + (en.posX - en.lastTickPosX) * partialTicks - renderManager.viewerPosX;
      double playerY = en.lastTickPosY + (en.posY - en.lastTickPosY) * partialTicks - renderManager.viewerPosY;
      double playerZ = en.lastTickPosZ + (en.posZ - en.lastTickPosZ) * partialTicks - renderManager.viewerPosZ;
      AxisAlignedBB bbox = en.getEntityBoundingBox().expand(0.1, 0.1, 0.1);
      double minRelX = bbox.minX - en.posX + playerX;
      double minRelY = bbox.minY - en.posY + playerY;
      double minRelZ = bbox.minZ - en.posZ + playerZ;
      double maxRelX = bbox.maxX - en.posX + playerX;
      double maxRelY = bbox.maxY - en.posY + playerY;
      double maxRelZ = bbox.maxZ - en.posZ + playerZ;
      double minX = Double.POSITIVE_INFINITY;
      double minY = Double.POSITIVE_INFINITY;
      double maxX = Double.NEGATIVE_INFINITY;
      double maxY = Double.NEGATIVE_INFINITY;
      boolean isInView = false;

      for (int corner = 0; corner < 8; corner++) {
         double x = (corner & 1) == 0 ? minRelX : maxRelX;
         double y = (corner & 2) == 0 ? minRelY : maxRelY;
         double z = (corner & 4) == 0 ? minRelZ : maxRelZ;
         if (RenderUtils.projectTo2D(this.projectionContext, x, y, z, this.projectedPoint)) {
            double depth = this.projectedPoint[2];
            if (!(depth >= 1.0003684) && !(depth <= 0.0)) {
               isInView = true;
               double screenX = this.projectedPoint[0];
               double screenY = this.projectedPoint[1];
               if (screenX < minX) {
                  minX = screenX;
               }

               if (screenY < minY) {
                  minY = screenY;
               }

               if (screenX > maxX) {
                  maxX = screenX;
               }

               if (screenY > maxY) {
                  maxY = screenY;
               }
            }
         }
      }

      if (isInView) {
         minX = Math.max(0.0, minX);
         minY = Math.max(0.0, minY);
         maxX = Math.min(screenWidth, maxX);
         maxY = Math.min(screenHeight, maxY);
         if (!(maxX <= minX) && !(maxY <= minY)) {
            int rgb = renderState.renderColor;
            float red = (rgb >> 16 & 0xFF) / 255.0F;
            float green = (rgb >> 8 & 0xFF) / 255.0F;
            float blue = (rgb & 0xFF) / 255.0F;
            GL11.glPushMatrix();
            GL11.glDisable(3553);
            GL11.glDisable(2929);
            GL11.glEnable(2848);
            GL11.glLineWidth(1.0F);
            GL11.glColor4f(0.0F, 0.0F, 0.0F, 0.4F);
            GL11.glBegin(2);
            GL11.glVertex2d(minX, minY);
            GL11.glVertex2d(maxX, minY);
            GL11.glVertex2d(maxX, maxY);
            GL11.glVertex2d(minX, maxY);
            GL11.glEnd();
            GL11.glColor4f(0.0F, 0.0F, 0.0F, 0.4F);
            GL11.glBegin(2);
            GL11.glVertex2d(minX + 1.0, minY + 1.0);
            GL11.glVertex2d(maxX - 1.0, minY + 1.0);
            GL11.glVertex2d(maxX - 1.0, maxY - 1.0);
            GL11.glVertex2d(minX + 1.0, maxY - 1.0);
            GL11.glEnd();
            GL11.glColor4f(red, green, blue, 1.0F);
            GL11.glBegin(2);
            GL11.glVertex2d(minX + 0.5, minY + 0.5);
            GL11.glVertex2d(maxX - 0.5, minY + 0.5);
            GL11.glVertex2d(maxX - 0.5, maxY - 0.5);
            GL11.glVertex2d(minX + 0.5, maxY - 0.5);
            GL11.glEnd();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glEnable(3553);
            GL11.glEnable(2929);
            GL11.glDisable(2848);
            GL11.glPopMatrix();
         }
      }
   }

   public void renderSkeleton(EntityPlayer player, ModelBiped modelBiped, int color, float partialTicks) {
      GL11.glPushMatrix();
      GL11.glDisable(2929);
      double viewerPosX = mc.getRenderManager().viewerPosX;
      double viewerPosY = mc.getRenderManager().viewerPosY;
      double viewerPosZ = mc.getRenderManager().viewerPosZ;
      double posX = player.lastTickPosX + (player.posX - player.lastTickPosX) * partialTicks - viewerPosX;
      double posY = player.lastTickPosY + (player.posY - player.lastTickPosY) * partialTicks - viewerPosY;
      double posZ = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * partialTicks - viewerPosZ;
      boolean wasBlendEnabled = GL11.glIsEnabled(3042);
      GL11.glPushMatrix();
      GL11.glBlendFunc(770, 771);
      if (!wasBlendEnabled) {
         GL11.glEnable(3042);
      }

      GL11.glBlendFunc(770, 771);
      GL11.glColor4f((color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F, (color & 0xFF) / 255.0F, 1.0F);
      GL11.glDisable(2896);
      GL11.glEnable(2848);
      GL11.glDisable(3553);
      GL11.glTranslated(posX, posY, posZ);
      float distance = mc.thePlayer.getDistanceToEntity(player);
      float computedLineWidth = 4.0F * ((100.0F - Math.min(distance, 100.0F)) / 100.0F);
      float lineWidth = Math.max(1.0F, computedLineWidth);
      GL11.glLineWidth(lineWidth);
      boolean isSneaking = player.isSneaking();
      float legHeight = isSneaking ? 0.6F : 0.75F;
      double legOffsetZ = isSneaking ? -0.2 : 0.0;
      GL11.glRotatef(player.renderYawOffset, 0.0F, -999.0F, 0.0F);
      GL11.glTranslated(-0.15, legHeight, legOffsetZ);
      float rightLegRotX = modelBiped.bipedRightLeg.rotateAngleX * (float) (180.0 / Math.PI);
      float rightLegRotY = modelBiped.bipedRightLeg.rotateAngleY * (float) (180.0 / Math.PI);
      float rightLegRotZ = modelBiped.bipedRightLeg.rotateAngleZ * (float) (180.0 / Math.PI);
      GL11.glRotatef(rightLegRotX, 1.0F, 0.0F, 0.0F);
      GL11.glRotatef(-rightLegRotY, 0.0F, 1.0F, 0.0F);
      GL11.glRotatef(-rightLegRotZ, 0.0F, 0.0F, 1.0F);
      this.drawLine(0.0, 0.0, 0.0, 0.0, -legHeight, 0.0);
      GL11.glRotatef(rightLegRotZ, 0.0F, 0.0F, 1.0F);
      GL11.glRotatef(rightLegRotY, 0.0F, 1.0F, 0.0F);
      GL11.glRotatef(-rightLegRotX, 1.0F, 0.0F, 0.0F);
      GL11.glTranslated(0.3, 0.0, 0.0);
      float leftLegRotX = modelBiped.bipedLeftLeg.rotateAngleX * (float) (180.0 / Math.PI);
      float leftLegRotY = modelBiped.bipedLeftLeg.rotateAngleY * (float) (180.0 / Math.PI);
      float leftLegRotZ = modelBiped.bipedLeftLeg.rotateAngleZ * (float) (180.0 / Math.PI);
      GL11.glRotatef(leftLegRotX, 1.0F, 0.0F, 0.0F);
      GL11.glRotatef(-leftLegRotY, 0.0F, 1.0F, 0.0F);
      GL11.glRotatef(-leftLegRotZ, 0.0F, 0.0F, 1.0F);
      this.drawLine(0.0, 0.0, 0.0, 0.0, -legHeight, 0.0);
      GL11.glRotatef(leftLegRotZ, 0.0F, 0.0F, 1.0F);
      GL11.glRotatef(leftLegRotY, 0.0F, 1.0F, 0.0F);
      GL11.glRotatef(-leftLegRotX, 1.0F, 0.0F, 0.0F);
      GL11.glTranslated(-0.15, 0.0, 0.0);
      this.drawLine(0.15, 0.0, 0.0, -0.15, 0.0, 0.0);
      if (player.isSneaking()) {
         GL11.glRotatef(20.0F, 1.0F, 0.0F, 0.0F);
      }

      this.drawLine(0.0, 0.0, 0.0, 0.0, 0.65, 0.0);
      GL11.glTranslated(0.0, 0.65, 0.0);
      this.drawLine(0.35, 0.0, 0.0, -0.35, 0.0, 0.0);
      GL11.glTranslated(-0.35, 0.0, 0.0);
      float rightArmRotX = modelBiped.bipedRightArm.rotateAngleX * (float) (180.0 / Math.PI);
      float rightArmRotY = modelBiped.bipedRightArm.rotateAngleY * (float) (180.0 / Math.PI);
      float rightArmRotZ = modelBiped.bipedRightArm.rotateAngleZ * (float) (180.0 / Math.PI);
      GL11.glRotatef(rightArmRotX, 1.0F, 0.0F, 0.0F);
      GL11.glRotatef(-rightArmRotY, 0.0F, 1.0F, 0.0F);
      GL11.glRotatef(-rightArmRotZ, 0.0F, 0.0F, 1.0F);
      this.drawLine(0.0, 0.0, 0.0, 0.0, -0.6, 0.0);
      GL11.glRotatef(rightArmRotZ, 0.0F, 0.0F, 1.0F);
      GL11.glRotatef(rightArmRotY, 0.0F, 1.0F, 0.0F);
      GL11.glRotatef(-rightArmRotX, 1.0F, 0.0F, 0.0F);
      GL11.glTranslated(0.7, 0.0, 0.0);
      float leftArmRotX = modelBiped.bipedLeftArm.rotateAngleX * (float) (180.0 / Math.PI);
      float leftArmRotY = modelBiped.bipedLeftArm.rotateAngleY * (float) (180.0 / Math.PI);
      float leftArmRotZ = modelBiped.bipedLeftArm.rotateAngleZ * (float) (180.0 / Math.PI);
      GL11.glRotatef(leftArmRotX, 1.0F, 0.0F, 0.0F);
      GL11.glRotatef(-leftArmRotY, 0.0F, 1.0F, 0.0F);
      GL11.glRotatef(-leftArmRotZ, 0.0F, 0.0F, 1.0F);
      this.drawLine(0.0, 0.0, 0.0, 0.0, -0.6, 0.0);
      GL11.glRotatef(leftArmRotZ, 0.0F, 0.0F, 1.0F);
      GL11.glRotatef(leftArmRotY, 0.0F, 1.0F, 0.0F);
      GL11.glRotatef(-leftArmRotX, 1.0F, 0.0F, 0.0F);
      GL11.glTranslated(-0.35, 0.0, 0.0);
      GL11.glRotatef(-player.renderYawOffset, 0.0F, -999.0F, 0.0F);
      double headHeight = 0.4;
      GL11.glRotated(player.rotationYaw, 0.0, -999.0, 0.0);
      GL11.glRotated(player.rotationPitch, 999.0, 0.0, 0.0);
      this.drawLine(0.0, 0.0, 0.0, 0.0, headHeight, 0.0);
      this.drawLine(0.0, headHeight, 0.0, 0.0, headHeight, 0.25);
      GL11.glRotated(player.rotationPitch, 999.0, 0.0, 0.0);
      GL11.glRotated(-player.rotationYaw, 0.0, 999.0, 0.0);
      if (!wasBlendEnabled) {
         GL11.glDisable(3042);
      }

      GL11.glEnable(3553);
      GL11.glDisable(2848);
      GL11.glEnable(2896);
      GL11.glPopMatrix();
      GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
      GL11.glEnable(2929);
      GL11.glPopMatrix();
   }

   private void drawLine(double x1, double y1, double z1, double x2, double y2, double z2) {
      GL11.glBegin(1);
      GL11.glVertex3d(x1, y1, z1);
      GL11.glVertex3d(x2, y2, z2);
      GL11.glEnd();
   }

   private static final class EspRenderState {
      private EntityLivingBase entity;
      private int staticColor;
      private int renderColor;

      EspRenderState() {
      }

      private void set(EntityLivingBase entity, int staticColor) {
         this.entity = entity;
         this.staticColor = staticColor;
         this.renderColor = staticColor;
      }
   }
}
