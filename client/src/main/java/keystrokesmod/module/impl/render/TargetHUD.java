package keystrokesmod.module.impl.render;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import java.awt.Color;
import keystrokesmod.event.AttackEvent;
import keystrokesmod.event.ClickMouseEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.client.Settings;
import keystrokesmod.module.impl.combat.AimAssist;
import keystrokesmod.module.impl.combat.KillAura;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.shader.effects.Animation;
import keystrokesmod.utility.shader.effects.Render3D;
import keystrokesmod.utility.shader.effects.SleekTargetHud;
import keystrokesmod.utility.shader.effects.TargetHudRenderer;
import keystrokesmod.utility.shader.effects.TargetHudRenderer.Mode;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;

public class TargetHUD extends Module {
   private SliderSetting mode;
   private ButtonSetting renderEsp;
   private ButtonSetting showDifference;
   private ButtonSetting showHealth;
   private ButtonSetting showStatus;
   private ButtonSetting healthColor;
   private ButtonSetting manual;
   private ButtonSetting aimAssist;
   private ButtonSetting killAura;
   private SliderSetting colorMode;
   private ColorSetting color1;
   private ColorSetting color2;
   private SliderSetting gradientSpeed;
   private ButtonSetting blur;
   private ButtonSetting shadow;
   private final SleekTargetHud sleek;
   private EntityLivingBase hudEntity;
   private Animation fadeTimer;
   private EntityLivingBase target;
   private EntityLivingBase manualClickTarget;
   private long lastAliveMS;
   private String hudName;
   private float hudHealth;
   private double hudRatio;
   public int posX = 70;
   public int posY = 40;
   private String[] modes = new String[]{"Modern", "Legacy", "Sleek"};
   private static final String[] COLOR_MODES = new String[]{"Theme", "Custom solid", "Custom gradient", "Health", "Rainbow", "Astolfo"};

   public TargetHUD() {
      super("TargetHUD", category.render);
      this.liteModule = true;
      this.registerSetting(this.mode = new SliderSetting("Mode", true, 0, this.modes));
      this.registerSetting(new ButtonSetting("Edit position", () -> mc.displayGuiScreen(new TargetHUD.EditScreen())));
      this.registerSetting(this.renderEsp = new ButtonSetting("Render ESP", true));
      this.registerSetting(this.showDifference = new ButtonSetting("Show difference", true));
      this.registerSetting(this.showHealth = new ButtonSetting("Show health", true));
      this.registerSetting(this.showStatus = new ButtonSetting("Show win or loss", true));
      this.registerSetting(this.healthColor = new ButtonSetting("Traditional health color", false));
      this.registerSetting(this.colorMode = new SliderSetting("Color mode", 2, COLOR_MODES));
      this.registerSetting(this.color1 = new ColorSetting("Color 1", 136, 197, 216));
      this.registerSetting(this.color2 = new ColorSetting("Color 2", 112, 105, 139));
      this.registerSetting(this.gradientSpeed = new SliderSetting("Gradient speed", 1.0, 0.2, 3.0, 0.1));
      this.registerSetting(this.blur = new ButtonSetting("Blur", true));
      this.registerSetting(this.shadow = new ButtonSetting("Shadow", true));
      this.registerSetting(new DescriptionSetting("Targets"));
      this.registerSetting(this.manual = new ButtonSetting("Manual", false));
      this.registerSetting(this.aimAssist = new ButtonSetting("AimAssist", false));
      this.registerSetting(this.killAura = new ButtonSetting("KillAura", true));
      this.sleek = new SleekTargetHud(this.colorMode, this.color1, this.color2, this.gradientSpeed, this.blur, this.shadow);
      this.guiUpdate();
   }

   @Override
   public void guiUpdate() {
      boolean sleekMode = this.isSleek();
      int colors = (int)this.colorMode.getInput();
      this.showDifference.setVisible(!sleekMode, this);
      this.showHealth.setVisible(!sleekMode, this);
      this.showStatus.setVisible(!sleekMode, this);
      this.healthColor.setVisible(!sleekMode, this);
      this.colorMode.setVisible(sleekMode, this);
      this.color1.setVisible(sleekMode && (colors == 1 || colors == 2), this);
      this.color2.setVisible(sleekMode && colors == 2, this);
      this.gradientSpeed.setVisible(sleekMode && (colors == 0 || colors == 2 || colors == 4 || colors == 5), this);
      this.blur.setVisible(sleekMode, this);
      this.shadow.setVisible(sleekMode, this);
   }

   @Override
   public void onDisable() {
      this.reset();
      TargetHudRenderer.reset();
   }

   private boolean isSleek() {
      return (int)this.mode.getInput() == 2;
   }

   @SubscribeEvent
   public void onClickMouse(ClickMouseEvent event) {
      this.manualClickTarget = null;
      if (this.manual.isToggled() && Utils.nullCheck() && mc.objectMouseOver != null) {
         Entity clickedEntity = mc.objectMouseOver.entityHit;
         if (clickedEntity instanceof EntityLivingBase) {
            if (ModuleManager.killAura == null || !ModuleManager.killAura.isEnabled() || KillAura.attackingEntity != clickedEntity) {
               this.manualClickTarget = (EntityLivingBase)clickedEntity;
            }
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onAttack(AttackEvent event) {
      if (this.manualClickTarget != null) {
         if (event.attacker == mc.thePlayer && event.target == this.manualClickTarget) {
            this.activateTarget(this.manualClickTarget);
         }

         this.manualClickTarget = null;
      }
   }

   @SubscribeEvent
   public void onRenderTick(RenderTickEvent event) {
      if (event.phase == Phase.END) {
         if (!Utils.nullCheck()) {
            this.reset();
         } else {
            EntityLivingBase activeTarget = this.getActiveTarget();
            if (activeTarget != null) {
               this.activateTarget(activeTarget);
            }

            if (this.target != null) {
               boolean sleekMode = this.isSleek();
               long age = System.currentTimeMillis() - this.lastAliveMS;
               if (age < 650L || sleekMode && !this.sleek.isClosed()) {
                  if (!sleekMode && age >= 250L && this.fadeTimer == null) {
                     this.fadeTimer = new Animation(400.0F);
                     this.fadeTimer.start();
                  }

                  if (!mc.gameSettings.showDebugInfo
                     && (!Utils.hudScreenOpen() || !Settings.setChatAsInventory.isToggled() && mc.currentScreen instanceof GuiChat)) {
                     EntityLivingBase dataTarget = this.killAura.isToggled() && ModuleManager.killAura.isEnabled() && KillAura.target != null
                        ? KillAura.target
                        : activeTarget;
                     if (dataTarget != null) {
                        this.hudName = dataTarget.getDisplayName().getUnformattedText();
                        this.hudHealth = mc.theWorld.getEntityByID(dataTarget.getEntityId()) != null ? Utils.getTotalHealth(dataTarget) : 0.0F;
                        this.hudRatio = Math.min(this.hudHealth / dataTarget.getMaxHealth(), 1.0F);
                        this.hudEntity = dataTarget;
                     }

                     if (sleekMode) {
                        this.drawSleek(this.hudEntity, age < 250L);
                     } else {
                        this.drawTargetHUD(this.fadeTimer, this.hudName, this.hudHealth, this.hudRatio);
                     }
                  }
               } else {
                  this.fadeTimer = null;
                  this.target = null;
                  this.hudEntity = null;
               }
            }
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onRenderWorld(RenderWorldLastEvent renderWorldLastEvent) {
      if (this.renderEsp.isToggled() && Utils.nullCheck()) {
         EntityLivingBase hudTarget = this.getEspTarget();
         if (hudTarget != null && !hudTarget.isDead) {
            if (!ModuleManager.backtrack.isRenderingServerPositionFor(hudTarget)) {
               this.drawTargetBox(hudTarget, renderWorldLastEvent.partialTicks, Theme.getGradient(Theme.DEFAULT_THEME_INDEX, 0.0));
            }
         }
      }
   }

   private EntityLivingBase getEspTarget() {
      if (this.killAura.isToggled() && ModuleManager.killAura.isEnabled() && KillAura.target != null) {
         return KillAura.target;
      }

      EntityLivingBase activeTarget = this.getActiveTarget();
      return activeTarget != null ? activeTarget : (this.manual.isToggled() ? this.target : null);
   }

   private void drawTargetBox(EntityLivingBase entity, float partialTicks, int color) {
      Render3D.entityBox(entity, 2, color, partialTicks);
   }

   private EntityLivingBase getActiveTarget() {
      if (this.killAura.isToggled() && ModuleManager.killAura != null) {
         EntityLivingBase auraTarget = ModuleManager.killAura.getRenderTarget();
         if (auraTarget != null) {
            return auraTarget;
         }
      }

      if (this.aimAssist.isToggled()) {
         Module aimAssistModule = ModuleManager.getModule(AimAssist.class);
         if (aimAssistModule instanceof AimAssist && aimAssistModule.isEnabled()) {
            Entity aimAssistTarget = ((AimAssist)aimAssistModule).getAimAssistTarget();
            if (aimAssistTarget instanceof EntityLivingBase) {
               return (EntityLivingBase)aimAssistTarget;
            }
         }
      }

      return null;
   }

   private void activateTarget(EntityLivingBase activeTarget) {
      this.target = activeTarget;
      this.lastAliveMS = System.currentTimeMillis();
      this.fadeTimer = null;
      this.hudEntity = activeTarget;
      this.hudName = activeTarget.getDisplayName().getUnformattedText();
      this.hudHealth = Utils.getTotalHealth(activeTarget);
      this.hudRatio = Math.min(this.hudHealth / activeTarget.getMaxHealth(), 1.0F);
   }

   private void bindRenderer() {
      RenderUtils.updateResolution();
      switch ((int)this.mode.getInput()) {
         case 1:
            TargetHudRenderer.mode = Mode.Legacy;
            break;
         case 2:
            TargetHudRenderer.mode = Mode.Sleek;
            break;
         default:
            TargetHudRenderer.mode = Mode.Modern;
      }

      TargetHudRenderer.offsetX = this.posX;
      TargetHudRenderer.offsetY = this.posY;
      TargetHudRenderer.showHealth = this.showHealth;
      TargetHudRenderer.showDifference = this.showDifference;
      TargetHudRenderer.showWinLoss = this.showStatus;
      TargetHudRenderer.traditionalHealthColor = this.healthColor;
   }

   private String getTargetText(String name, float health, double ratio) {
      this.bindRenderer();
      return TargetHudRenderer.text(name, health, ratio);
   }

   private void drawTargetHUD(Animation fade, String name, float health, double ratio) {
      if (this.mode.getInput() != -1.0) {
         this.bindRenderer();
         TargetHudRenderer.render(fade, name, health, ratio);
      }
   }

   private void drawSleek(EntityLivingBase entity, boolean alive) {
      if (entity != null && this.mode.getInput() != -1.0) {
         RenderUtils.updateResolution();
         boolean present = mc.theWorld != null && mc.theWorld.getEntityByID(entity.getEntityId()) != null;
         this.sleek.render(entity, alive, present, this.posX, this.posY);
      }
   }

   private void reset() {
      this.fadeTimer = null;
      this.target = null;
      this.manualClickTarget = null;
      this.hudEntity = null;
      this.sleek.reset();
      this.hudName = null;
      this.hudHealth = 0.0F;
      this.hudRatio = 0.0;
   }

   public boolean isEspActiveFor(EntityLivingBase entity) {
      return this.isEnabled() && this.renderEsp.isToggled() && entity != null && this.getEspTarget() == entity;
   }

   public Color getCurrentEspColor(int alpha) {
      int color = Theme.getGradient(Theme.DEFAULT_THEME_INDEX, 0.0);
      int safeAlpha = Math.max(0, Math.min(255, alpha));
      return new Color(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, safeAlpha);
   }

   class EditScreen extends GuiScreen {
      GuiButton resetPosition;
      boolean d = false;
      int miX = 0;
      int miY = 0;
      int maX = 0;
      int maY = 0;
      int aX = 70;
      int aY = 40;
      int laX = 0;
      int laY = 0;
      int lmX = 0;
      int lmY = 0;
      int clickMinX = 0;

      @Override
      public void initGui() {
         super.initGui();
         this.buttonList.add(this.resetPosition = new GuiButton(1, this.width - 90, this.height - 25, 85, 20, "Reset position"));
         this.aX = TargetHUD.this.posX;
         this.aY = TargetHUD.this.posY;
      }

      @Override
      public void drawScreen(int mX, int mY, float pt) {
         ScaledResolution res = new ScaledResolution(this.mc);
         drawRect(0, 0, this.width, this.height, -1308622848);
         int miX = this.aX;
         int miY = this.aY;
         TargetHUD.this.posX = miX;
         TargetHUD.this.posY = miY;
         if (TargetHUD.this.isSleek()) {
            TargetHUD.this.drawSleek(this.mc.thePlayer, true);
            float[] bounds = TargetHUD.this.sleek.bounds(this.mc.thePlayer, miX, miY);
            this.miX = (int)Math.floor(bounds[0]);
            this.miY = (int)Math.floor(bounds[1]);
            this.maX = (int)Math.ceil(bounds[2]);
            this.maY = (int)Math.ceil(bounds[3]);
            this.clickMinX = this.miX;
         } else {
            String playerInfo = this.mc.thePlayer.getDisplayName().getUnformattedText();
            double health = Math.min(this.mc.thePlayer.getHealth() / this.mc.thePlayer.getMaxHealth(), 1.0F);
            TargetHUD.this.drawTargetHUD(null, playerInfo, this.mc.thePlayer.getHealth(), health);
            int stringWidth = this.mc.fontRendererObj.getStringWidth(TargetHUD.this.getTargetText(playerInfo, this.mc.thePlayer.getHealth(), health)) + 8;
            int maX = res.getScaledWidth() / 2 - stringWidth / 2 + miX + stringWidth;
            int maY = res.getScaledHeight() / 2 + miY + this.mc.fontRendererObj.FONT_HEIGHT - 1 + 8 + 13;
            int minX = res.getScaledWidth() / 2 - stringWidth / 2 + miX - 8;
            int minY = res.getScaledHeight() / 2 + miY - 8;
            this.miX = minX;
            this.miY = minY;
            this.maX = maX;
            this.maY = maY;
            this.clickMinX = minX;
         }

         TargetHUD.this.posX = miX;
         TargetHUD.this.posY = miY;
         String edit = "Edit the HUD position by dragging.";
         int x = res.getScaledWidth() / 2 - this.fontRendererObj.getStringWidth(edit) / 2;
         int y = res.getScaledHeight() / 2 - 20;
         RenderUtils.drawColoredString(edit, '-', x, y, 2L, 0L, true, this.mc.fontRendererObj);
         super.drawScreen(mX, mY, pt);
      }

      @Override
      protected void mouseClickMove(int mX, int mY, int b, long t) {
         super.mouseClickMove(mX, mY, b, t);
         if (b == 0) {
            if (this.d) {
               this.aX = this.laX + (mX - this.lmX);
               this.aY = this.laY + (mY - this.lmY);
            } else if (mX > this.clickMinX && mX < this.maX && mY > this.miY && mY < this.maY) {
               this.d = true;
               this.lmX = mX;
               this.lmY = mY;
               this.laX = this.aX;
               this.laY = this.aY;
            }
         }
      }

      @Override
      protected void mouseReleased(int mX, int mY, int s) {
         super.mouseReleased(mX, mY, s);
         if (s == 0) {
            this.d = false;
         }
      }

      @Override
      public void actionPerformed(GuiButton b) {
         if (b == this.resetPosition) {
            this.aX = TargetHUD.this.posX = 70;
            this.aY = TargetHUD.this.posY = 40;
         }
      }

      @Override
      public boolean doesGuiPauseGame() {
         return false;
      }
   }
}
