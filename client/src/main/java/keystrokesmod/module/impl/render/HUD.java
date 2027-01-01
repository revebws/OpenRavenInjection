package keystrokesmod.module.impl.render;

import com.google.gson.JsonObject;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import io.github.raveninjection.client.render.GuiBatch;
import io.github.raveninjection.client.runtime.HudSlide;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.client.Rise;
import keystrokesmod.module.impl.combat.AntiKnockback;
import keystrokesmod.module.impl.combat.Velocity;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.module.setting.impl.TextSetting;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.font.FontManager;
import keystrokesmod.utility.font.RavenFontRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.MathHelper;
import org.lwjgl.opengl.GL11;

public class HUD extends Module {
   private static final String[] MODES = new String[]{"Raven", "Jade"};
   private static final String[] COLOR_MODES = new String[]{"Static", "Gradient", "Rainbow", "Theme"};
   private static final String[] WAVE_AXES = new String[]{"Vertical", "Horizontal"};
   private static final String[] VERTICAL_WAVE_DIRECTIONS = new String[]{"Down", "Up"};
   private static final String[] HORIZONTAL_WAVE_DIRECTIONS = new String[]{"Left", "Right"};
   private static final double HUD_WAVE_HORIZONTAL_X_SCALE = 0.35;
   private static final long HUD_RAINBOW_PERIOD_MS = 7500L;
   private static final double HUD_WAVE_ANGLE_SCALE = 0.12;
   public static SliderSetting mode;
   public static SliderSetting colorMode;
   public static ColorSetting hudColor;
   public static ColorSetting hudColor2;
   public static SliderSetting waveAxis;
   public static SliderSetting verticalWaveDirection;
   public static SliderSetting horizontalWaveDirection;
   public static SliderSetting waveSpeed;
   public static SliderSetting waveLength;
   public static SliderSetting font;
   public static SliderSetting fontSize;
   private static SliderSetting outline;
   public static ButtonSetting alphabeticalSort;
   private static ButtonSetting drawBackground;
   private static ButtonSetting textShadow;
   private static ButtonSetting alignRight;
   private static ButtonSetting lowercase;
   private static ButtonSetting removeSpaces;
   private final ButtonSetting animations;
   private final ButtonSetting cardSeparators;
   private final ButtonSetting editPosition;
   private final GroupSetting watermarkGroup;
   private final SliderSetting backgroundAlpha;
   private final SliderSetting roundingRadius;
   private final SliderSetting modulesToShow;
   private final SliderSetting paddingTop;
   private final SliderSetting paddingBottom;
   private final SliderSetting paddingLeft;
   private final SliderSetting paddingRight;
   public static ButtonSetting showInfo;
   public static ButtonSetting watermarkEnabled;
   public static SliderSetting watermarkPosition;
   private static TextSetting watermarkText;
   private static ButtonSetting watermarkShowFps;
   private static ButtonSetting watermarkShowCoordinates;
   private static ButtonSetting watermarkBackground;
   private static SliderSetting watermarkBackgroundAlpha;
   private static final float DEFAULT_POS_X = 5.0F;
   private static final float DEFAULT_POS_Y = 70.0F;
   public static float posX = 5.0F;
   public static float posY = 70.0F;
   private static float relativePosX = Float.NaN;
   private static float relativePosY = Float.NaN;
   private static final String[] OUTLINE_MODES = new String[]{"None", "Full", "Side"};
   private static final String[] MODULE_FILTERS = new String[]{"All", "Exclude render", "Only bound"};
   private static final String[] WATERMARK_POSITIONS = new String[]{"Top-left", "Top-right", "Bottom-left", "Bottom-right"};
   private boolean isAlphabeticalSort;
   private boolean canShowInfo;
   private String lastHudFontName = "";
   private float lastHudFontScale = -1.0F;
   private long lastHudFontGeneration = -1L;
   private final ArrayList<HUD.Row> rows = new ArrayList<>();
   private final IdentityHashMap<Module, HUD.Row> rowsByModule = new IdentityHashMap<>();
   private final HudEffects effects;
   private final JadeHud jade;
   private boolean shownJade;
   private final GuiBatch backgroundBatch = new GuiBatch();
   private long lastFrameNanos;
   private long frame;
   private Object animationWorld;
   private boolean rowsDirty;
   private static final Comparator<HUD.Row> BY_WIDTH = Comparator.<HUD.Row>comparingInt(row -> row.width).reversed();
   private static final Comparator<HUD.Row> BY_NAME = Comparator.comparing(row -> row.module.getNameInHud());
   private static final int THEME_COLOR_MODE = 3;

   public HUD() {
      super("HUD", category.render);
      this.registerSetting(mode = new SliderSetting("Mode", 0, MODES));
      this.registerSetting(colorMode = new SliderSetting("Color mode", 3, COLOR_MODES));
      this.registerSetting(hudColor = new ColorSetting("Color", 255, 255, 255));
      this.registerSetting(hudColor2 = new ColorSetting("Color 2", 85, 85, 255));
      this.registerSetting(waveAxis = new SliderSetting("Wave axis", 0, WAVE_AXES));
      this.registerSetting(verticalWaveDirection = new SliderSetting("Wave direction", 0, VERTICAL_WAVE_DIRECTIONS));
      this.registerSetting(horizontalWaveDirection = new SliderSetting("Wave direction", 0, HORIZONTAL_WAVE_DIRECTIONS));
      this.registerSetting(waveSpeed = new SliderSetting("Wave speed", 1.0, 0.1, 5.0, 0.1));
      this.registerSetting(waveLength = new SliderSetting("Wave length", 1.0, 0.5, 5.0, 0.1));
      this.registerSetting(font = FontManager.createFontSetting("Font"));
      this.registerSetting(fontSize = new SliderSetting("Scale", 0.9, 0.5, 2.0, 0.1));
      this.registerSetting(this.animations = new ButtonSetting("Animations", true));
      this.registerSetting(outline = new SliderSetting("Outline", 0, OUTLINE_MODES));
      this.effects = new HudEffects(this);
      this.registerSetting(this.editPosition = new ButtonSetting("Edit position", () -> mc.displayGuiScreen(new HUD.EditScreen())));
      this.registerSetting(alignRight = new ButtonSetting("Align right", false));
      this.registerSetting(alphabeticalSort = new ButtonSetting("Alphabetical sort", false));
      this.registerSetting(drawBackground = new ButtonSetting("Draw background", false));
      this.registerSetting(this.cardSeparators = new ButtonSetting("Card separators", true));
      this.registerSetting(this.backgroundAlpha = new SliderSetting("Background alpha", 110.0, 0.0, 255.0, 1.0));
      this.registerSetting(this.roundingRadius = new SliderSetting("Rounding radius", 0.0, 0.0, 20.0, 0.5));
      GroupSetting padding = new GroupSetting("Card padding");
      this.registerSetting(padding);
      this.registerSetting(this.paddingTop = verticalPadding(padding, "Top"));
      this.registerSetting(this.paddingBottom = verticalPadding(padding, "Bottom"));
      this.registerSetting(this.paddingLeft = new SliderSetting(padding, "Left", 2.0, 0.0, 20.0, 1.0));
      this.registerSetting(this.paddingRight = new SliderSetting(padding, "Right", 2.0, 0.0, 20.0, 1.0));
      this.registerSetting(textShadow = new ButtonSetting("Text shadow", true));
      this.registerSetting(lowercase = new ButtonSetting("Lowercase", false));
      this.registerSetting(removeSpaces = new ButtonSetting("Remove spaces", false));
      this.registerSetting(showInfo = new ButtonSetting("Show module info", true));
      this.registerSetting(this.modulesToShow = new SliderSetting("Modules to show", 0, MODULE_FILTERS));
      this.registerSetting(watermarkEnabled = new ButtonSetting("Watermark", true));
      this.registerSetting(watermarkPosition = new SliderSetting("Watermark position", 0, WATERMARK_POSITIONS));
      this.registerSetting(this.watermarkGroup = new GroupSetting("Watermark layout"));
      this.registerSetting(watermarkText = new TextSetting(this.watermarkGroup, "Title", "Raven", "Raven", 32));
      this.registerSetting(watermarkShowFps = new ButtonSetting(this.watermarkGroup, "Show FPS", true));
      this.registerSetting(watermarkShowCoordinates = new ButtonSetting(this.watermarkGroup, "Show coordinates", false));
      this.registerSetting(watermarkBackground = new ButtonSetting(this.watermarkGroup, "Draw background", true));
      this.registerSetting(watermarkBackgroundAlpha = new SliderSetting(this.watermarkGroup, "Background opacity", 170.0, 0.0, 255.0, 1.0));
      this.jade = new JadeHud(this);
   }

   static boolean isJade() {
      return mode != null && (int)mode.getInput() == 1;
   }

   private static SliderSetting verticalPadding(GroupSetting groupSetting, String text) {
      return new SliderSetting(groupSetting, text, 1.0, 0.0, 20.0, 1.0) {
         @Override
         public void loadProfile(JsonObject jsonObject) {
            super.loadProfile(jsonObject);
            if (HUD.hasOffCenterPadding(jsonObject)) {
               this.setValue(1.0);
            }
         }
      };
   }

   private static boolean hasOffCenterPadding(JsonObject jsonObject) {
      return jsonObject.has("Card padding.Top")
         && jsonObject.has("Card padding.Bottom")
         && jsonObject.get("Card padding.Top").getAsDouble() == 2.0
         && jsonObject.get("Card padding.Bottom").getAsDouble() == 0.0;
   }

   @Override
   public void guiUpdate() {
      boolean flag = isJade();
      if (flag || this.shownJade) {
         for (Setting staticMode : this.getSettings()) {
            if (staticMode != HUD.mode && staticMode != this.editPosition && !this.jade.owns(staticMode)) {
               staticMode.setVisible(!flag, this);
            }
         }
      }

      this.shownJade = flag;
      this.jade.guiUpdate(this, flag);
      if (!flag) {
         int mode = colorMode == null ? 0 : (int)colorMode.getInput();
         boolean staticMode = mode == 0;
         boolean gradientMode = mode == 1;
         boolean rainbowMode = mode == 2;
         boolean showWaveSettings = gradientMode || rainbowMode;
         boolean verticalAxis = waveAxis == null || (int)waveAxis.getInput() == 0;
         if (hudColor != null) {
            hudColor.setVisible(staticMode || gradientMode, this);
         }

         if (hudColor2 != null) {
            hudColor2.setVisible(gradientMode, this);
         }

         if (waveAxis != null) {
            waveAxis.setVisible(showWaveSettings, this);
         }

         if (verticalWaveDirection != null) {
            verticalWaveDirection.setVisible(showWaveSettings && verticalAxis, this);
         }

         if (horizontalWaveDirection != null) {
            horizontalWaveDirection.setVisible(showWaveSettings && !verticalAxis, this);
         }

         if (waveSpeed != null) {
            waveSpeed.setVisible(showWaveSettings, this);
         }

         if (waveLength != null) {
            waveLength.setVisible(showWaveSettings, this);
         }

         this.effects.guiUpdate(this);
         this.backgroundAlpha.setVisible(drawBackground.isToggled(), this);
         watermarkPosition.setVisible(watermarkEnabled.isToggled(), this);
         this.updateWatermarkVisibility(watermarkEnabled.isToggled());
         boolean hasCards = drawBackground.isToggled() || this.effects.blurEnabled();
         this.cardSeparators.setVisible(hasCards, this);
         this.roundingRadius.setVisible(hasCards, this);
      }
   }

   @Override
   public void onEnable() {
      this.resetAnimations();
      this.guiUpdate();
      ModuleManager.sort();
   }

   @Override
   public void onDisable() {
      this.resetAnimations();
      if (mc.isCallingFromMinecraftThread()) {
         this.effects.release();
      } else {
         mc.addScheduledTask(this.effects::release);
      }
   }

   private void resetAnimations() {
      this.rows.clear();
      this.rowsByModule.clear();
      this.lastFrameNanos = 0L;
      this.animationWorld = null;
      this.jade.reset();
   }

   private void updateRows(RavenFontRenderer hudFont, float seconds) {
      this.frame++;
      boolean removeVelocity = ModuleManager.antiKnockback.isEnabled();
      int filter = (int)this.modulesToShow.getInput();
      synchronized (ModuleManager.organizedModules) {
         for (Module module : ModuleManager.organizedModules) {
            if (module.isEnabled() && module != this && !shouldSkipModule(module, removeVelocity, filter)) {
               String infoUpdate = module.getInfoUpdate();
               HUD.Row row = this.rowsByModule.get(module);
               if (row == null) {
                  row = new HUD.Row(module);
                  this.rows.add(row);
                  this.rowsByModule.put(module, row);
                  this.rowsDirty = true;
               }

               row.seen = this.frame;
               String text = getHudRenderText(module, infoUpdate);
               if (this.rowsDirty || !text.equals(row.text)) {
                  row.text = text;
                  row.width = hudFont.getStringWidth(text);
                  this.rowsDirty = true;
               }
            }
         }
      }

      for (int i = this.rows.size() - 1; i >= 0; i--) {
         HUD.Row row = this.rows.get(i);
         if (this.rowsDirty && row.seen != this.frame) {
            row.width = hudFont.getStringWidth(row.text);
         }

         boolean visible = row.seen == this.frame;
         if (row.slide.update(visible, seconds, this.animations.isToggled()) == 0.0F && !visible) {
            this.rows.remove(i);
            this.rowsByModule.remove(row.module);
         }
      }

      if (this.rowsDirty) {
         this.rows.sort(this.isAlphabeticalSort ? BY_NAME : BY_WIDTH);
      }

      this.rowsDirty = false;
      if (Module.sort) {
         ModuleManager.sort();
      }

      Module.sort = false;
   }

   @Override
   public void guiButtonToggled(ButtonSetting buttonSetting) {
      if (buttonSetting == alphabeticalSort || buttonSetting == showInfo) {
         ModuleManager.sort();
      }

      this.guiUpdate();
   }

   @SubscribeEvent
   public void onRenderTick(RenderTickEvent event) {
      if (!Rise.replacesHud()) {
         if (event.phase == Phase.END) {
            if (!Utils.nullCheck()) {
               if (this.animationWorld != null) {
                  this.resetAnimations();
                  this.effects.release();
               }
            } else {
               if (this.animationWorld != mc.theWorld) {
                  this.resetAnimations();
                  this.animationWorld = mc.theWorld;
               }

               long now = System.nanoTime();
               float seconds = this.lastFrameNanos == 0L ? 0.0F : Math.min(0.1F, Math.max(0.0F, (float)(now - this.lastFrameNanos) / 1.0E9F));
               this.lastFrameNanos = now;
               if (isJade()) {
                  this.renderJade();
               } else {
                  if (this.isAlphabeticalSort != alphabeticalSort.isToggled()) {
                     this.isAlphabeticalSort = alphabeticalSort.isToggled();
                     this.rowsDirty = true;
                     ModuleManager.sort();
                  }

                  if (this.canShowInfo != showInfo.isToggled()) {
                     this.canShowInfo = showInfo.isToggled();
                     this.rowsDirty = true;
                     ModuleManager.sort();
                  }

                  String currentFontName = getSelectedFontName();
                  float currentFontScale = getSelectedFontScale();
                  long fontGeneration = FontManager.getGeneration();
                  if (!currentFontName.equals(this.lastHudFontName)
                     || Float.compare(currentFontScale, this.lastHudFontScale) != 0
                     || fontGeneration != this.lastHudFontGeneration) {
                     this.lastHudFontName = currentFontName;
                     this.lastHudFontScale = currentFontScale;
                     this.lastHudFontGeneration = fontGeneration;
                     this.rowsDirty = true;
                     ModuleManager.sort();
                  }

                  RavenFontRenderer hudFont = getHudFontRenderer();
                  this.updateRows(hudFont, seconds);
                  if (!Utils.hudScreenOpen() && !mc.gameSettings.showDebugInfo) {
                     boolean drawWatermark = watermarkEnabled != null && watermarkEnabled.isToggled();
                     if (!this.rows.isEmpty() || drawWatermark) {
                        ScaledResolution resolution = new ScaledResolution(mc);
                        syncPositionToResolution(resolution);

                        try {
                           if (!this.rows.isEmpty()) {
                              this.renderRows(hudFont, resolution, this.rows, posX, posY, false);
                           }

                           if (drawWatermark) {
                              renderWatermark(hudFont, resolution);
                           }
                        } catch (Exception exception) {
                           Utils.sendMessage("&cAn error occurred rendering HUD. check your logs");
                           exception.printStackTrace();
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void renderJade() {
      if (Module.sort) {
         ModuleManager.sort();
      }

      Module.sort = false;
      if (!Utils.hudScreenOpen() && !mc.gameSettings.showDebugInfo) {
         ScaledResolution scaledResolution = new ScaledResolution(mc);
         syncPositionToResolution(scaledResolution);

         try {
            this.jade.render(scaledResolution, posX, posY);
         } catch (Exception exception) {
            Utils.sendMessage("&cAn error occurred rendering HUD. check your logs");
            exception.printStackTrace();
         }
      }
   }

   private void renderRows(RavenFontRenderer hudFont, ScaledResolution resolution, List<HUD.Row> entries, float x, float y, boolean preview) {
      float fontScale = getSelectedFontScale();
      int topPadding = Math.round((float)this.paddingTop.getInput() * fontScale);
      int bottomPadding = Math.round((float)this.paddingBottom.getInput() * fontScale);
      int leftPadding = Math.round((float)this.paddingLeft.getInput() * fontScale);
      int rightPadding = Math.round((float)this.paddingRight.getInput() * fontScale);
      int textTop = hudFont.getTextTopOffset();
      int rowHeight = Math.max(1, hudFont.getTextBottomOffset() - textTop) + topPadding + bottomPadding;
      int horizontalPadding = leftPadding + rightPadding;
      int thickness = Math.max(1, Math.round(fontScale));
      int outlineMode = (int)outline.getInput();
      boolean right = alignRight.isToggled();
      boolean verticalWave = hudWaveIsVertical();
      boolean separateCards = this.cardSeparators.isToggled();
      double phase = 0.0;
      double waveStep = verticalWave ? getVerticalWaveStep() : 0.0;
      HUD.Row previous = null;

      for (HUD.Row row : entries) {
         float progress = row.progress = preview ? 1.0F : row.slide.value();
         if (!(progress <= 0.0F)) {
            float anchor = x - (right ? row.width : 0);
            float travel = row.width + horizontalPadding + 2 * thickness + 2;
            row.x = anchor + (right ? 1 : -1) * travel * (1.0F - progress);
            row.textY = y + topPadding - textTop;
            row.left = row.x - leftPadding;
            row.right = row.x + row.width + rightPadding;
            row.top = y;
            row.bottom = y += rowHeight * progress;
            row.clipLeft = progress < 1.0F ? anchor - leftPadding - thickness : Float.NEGATIVE_INFINITY;
            row.clipRight = progress < 1.0F ? row.clipLeft + travel : Float.POSITIVE_INFINITY;
            row.clippedLeft = Math.max(row.left, row.clipLeft);
            row.clippedRight = Math.min(row.right, row.clipRight);
            row.joinTop = !separateCards
               && previous != null
               && Math.max(row.clippedLeft, previous.clippedLeft) < Math.min(row.clippedRight, previous.clippedRight);
            row.joinBottom = false;
            if (row.joinTop) {
               previous.joinBottom = true;
            }

            previous = row;
            double wavePhase = hudWavePhase(phase, (row.left + row.right) * 0.5);
            row.color = getHudColor(wavePhase);
            phase += waveStep;
         }
      }

      boolean background = drawBackground.isToggled();
      int alpha = background ? (int)this.backgroundAlpha.getInput() : 0;
      float rounding = (float)this.roundingRadius.getInput();
      boolean drewBackdrop = this.effects.draw(mc.getFramebuffer(), resolution, entries, hudFont, background, alpha, rounding, outlineMode, thickness, right);
      previous = null;

      for (HUD.Row row : entries) {
         if (!(row.progress <= 0.0F)) {
            float outlineTop = row.top - thickness;
            boolean clipped = row.progress < 1.0F;
            if (clipped) {
               RenderUtils.scissorPushGui(row.clipLeft, outlineTop, row.clipRight - row.clipLeft, row.bottom - outlineTop);
            }

            try {
               if (background && alpha > 0 && !drewBackdrop) {
                  this.drawRowBackground(row, rounding, alpha << 24);
               }

               if (outlineMode != 0) {
                  drawRowOutline(row, previous, outlineMode, thickness, right);
               }

               drawHudText(hudFont, row.text, row.x, row.textY, row.color);
            } finally {
               if (clipped) {
                  RenderUtils.scissorPop();
               }
            }

            previous = row;
         }
      }

      if (outlineMode == 1 && previous != null) {
         boolean clipped = previous.progress < 1.0F;
         if (clipped) {
            RenderUtils.scissorPushGui(previous.clipLeft, previous.bottom, previous.clipRight - previous.clipLeft, thickness);
         }

         try {
            int color = getHudColor(hudWavePhase(phase, (previous.left + previous.right) * 0.5));
            RenderUtils.drawRect(previous.left - thickness, previous.bottom, previous.right + thickness, previous.bottom + thickness, color);
         } finally {
            if (clipped) {
               RenderUtils.scissorPop();
            }
         }
      }
   }

   private void drawRowBackground(HUD.Row row, float rounding, int color) {
      if (!(rounding <= 0.0F)) {
         this.backgroundBatch.begin();
         GlStateManager.disableAlpha();

         try {
            this.backgroundBatch.box(row.left, row.top, row.right - row.left, row.bottom - row.top, rounding, color, row.joinTop, row.joinBottom);
         } finally {
            this.backgroundBatch.end();
            GlStateManager.enableAlpha();
         }
      } else {
         boolean restoreAlpha = color >>> 24 < 26 && GL11.glIsEnabled(3008);
         if (restoreAlpha) {
            GlStateManager.disableAlpha();
         }

         try {
            RenderUtils.drawRect(row.left, row.top, row.right, row.bottom, color);
         } finally {
            if (restoreAlpha) {
               GlStateManager.enableAlpha();
            }
         }
      }
   }

   private static void drawRowOutline(HUD.Row row, HUD.Row previous, int mode, int thickness, boolean right) {
      if (mode == 1) {
         float left = row.left - thickness;
         float edge = row.right + thickness;
         if (previous != null) {
            float previousEdge = right ? previous.left - thickness : previous.right + thickness;
            float currentEdge = right ? left : edge;
            left = Math.min(previousEdge, currentEdge);
            edge = Math.max(previousEdge, currentEdge);
         }

         RenderUtils.drawRect(left, row.top - thickness, edge, row.top, row.color);
      }

      if (mode == 1 || !right) {
         RenderUtils.drawRect(row.left - thickness, row.top, row.left, row.bottom, row.color);
      }

      if (mode == 1 || right) {
         RenderUtils.drawRect(row.right, row.top, row.right + thickness, row.bottom, row.color);
      }
   }

   public static int getLongestModule() {
      RavenFontRenderer hudFont = getHudFontRenderer();
      int length = 0;

      for (Module module : ModuleManager.organizedModules) {
         if (module.isEnabled()) {
            length = Math.max(length, hudFont.getStringWidth(getHudRenderText(module)));
         }
      }

      return length;
   }

   private static boolean shouldSkipModule(Module module, boolean removeVelocity, int filter) {
      return module.isHidden()
         || module == ModuleManager.commandLine
         || removeVelocity && module instanceof Velocity
         || filter == 1 && module.moduleCategory() == category.render
         || filter == 2 && module.getKeycode() == 0;
   }

   public static RavenFontRenderer getHudFontRenderer() {
      return FontManager.getHudRenderer(getSelectedFontName(), getSelectedFontScale());
   }

   public static String getHudText(Module module) {
      String moduleName = module instanceof AntiKnockback ? "Velocity" : module.getNameInHud();
      if (removeSpaces != null && removeSpaces.isToggled()) {
         moduleName = moduleName.replace(" ", "");
      }

      if (lowercase != null && lowercase.isToggled()) {
         moduleName = moduleName.toLowerCase();
      }

      return moduleName;
   }

   public static String getHudRenderText(Module module) {
      return getHudRenderText(module, showInfo != null && showInfo.isToggled() ? module.getInfo() : "");
   }

   private static String getHudRenderText(Module module, String text) {
      String text2 = showInfo != null && showInfo.isToggled() && text != null ? text : "";
      return module.hudLabel(module.getNameInHud(), text2, lowercase != null && lowercase.isToggled(), removeSpaces != null && removeSpaces.isToggled());
   }

   public static String getSelectedFontName() {
      if (Rise.isActive()) {
         return "Product Sans";
      }

      if (font == null) {
         return FontManager.getDefaultFontName();
      }

      int index = (int)Math.max(0.0, Math.min(font.getOptions().length - 1, font.getInput()));
      return font.getOptions()[index];
   }

   public static float getSelectedFontScale() {
      return fontSize == null ? 0.9F : (float)fontSize.getInput();
   }

   public static float getRelativePosX() {
      syncPositionToResolution();
      return relativePosX;
   }

   public static float getRelativePosY() {
      syncPositionToResolution();
      return relativePosY;
   }

   public static void setRelativePosition(float normalizedX, float normalizedY) {
      relativePosX = normalizedX;
      relativePosY = normalizedY;
      syncPositionToResolution();
   }

   public static void setAbsolutePosition(float absoluteX, float absoluteY) {
      setAbsolutePosition(absoluteX, absoluteY, new ScaledResolution(mc));
   }

   public static void resetPosition() {
      resetPosition(new ScaledResolution(mc));
   }

   private static void syncPositionToResolution() {
      syncPositionToResolution(new ScaledResolution(mc));
   }

   private static void syncPositionToResolution(ScaledResolution resolution) {
      int scaledWidth = Math.max(1, resolution.getScaledWidth());
      int scaledHeight = Math.max(1, resolution.getScaledHeight());
      if (Float.isNaN(relativePosX) || Float.isNaN(relativePosY)) {
         relativePosX = posX / scaledWidth;
         relativePosY = posY / scaledHeight;
      }

      posX = relativePosX * scaledWidth;
      posY = relativePosY * scaledHeight;
   }

   private static void setAbsolutePosition(float absoluteX, float absoluteY, ScaledResolution resolution) {
      posX = absoluteX;
      posY = absoluteY;
      int scaledWidth = Math.max(1, resolution.getScaledWidth());
      int scaledHeight = Math.max(1, resolution.getScaledHeight());
      relativePosX = absoluteX / scaledWidth;
      relativePosY = absoluteY / scaledHeight;
   }

   private static void resetPosition(ScaledResolution resolution) {
      setAbsolutePosition(5.0F, 70.0F, resolution);
   }

   private static boolean shouldDrawTextShadow() {
      return textShadow == null || textShadow.isToggled();
   }

   private static boolean hudWaveIsVertical() {
      return isThemeMode() || waveAxis == null || (int)waveAxis.getInput() == 0;
   }

   private static double hudWavePhase(double verticalAccum, double rowCenterX) {
      return hudWaveIsVertical() ? verticalAccum : rowCenterX * (0.35 / getWaveLengthMultiplier()) * getHorizontalWaveDirectionSign();
   }

   private static void drawHudText(RavenFontRenderer hudFont, String moduleName, float xPos, float textY, int fallbackColor) {
      if (!shouldUseHorizontalWaveText()) {
         hudFont.drawString(moduleName, xPos, textY, fallbackColor, shouldDrawTextShadow());
      } else {
         hudFont.drawGlyphString(
            moduleName,
            xPos,
            textY,
            (character, xOffset, width, formattingColor) -> formattingColor != null
               ? formattingColor
               : getHudColor(hudWavePhase(0.0, xPos + xOffset + width * 0.5F)),
            shouldDrawTextShadow()
         );
      }
   }

   private static void renderWatermark(RavenFontRenderer hudFont, ScaledResolution resolution) {
      int screenW = resolution.getScaledWidth();
      int screenH = resolution.getScaledHeight();
      float scale = getSelectedFontScale();
      String title = watermarkText != null && !watermarkText.getText().trim().isEmpty() ? watermarkText.getText().trim() : "Raven";
      String fps = watermarkShowFps != null && watermarkShowFps.isToggled() ? "FPS " + Minecraft.getDebugFPS() : "";
      String coordinates = watermarkShowCoordinates != null && watermarkShowCoordinates.isToggled() && mc.thePlayer != null
         ? "XYZ "
            + MathHelper.floor_double(mc.thePlayer.posX)
            + ", "
            + MathHelper.floor_double(mc.thePlayer.posY)
            + ", "
            + MathHelper.floor_double(mc.thePlayer.posZ)
         : "";
      int separatorWidth = hudFont.getStringWidth("  |  ");
      int margin = Math.min(Math.round(6.0F * scale), Math.max(0, (screenW - 1) / 2));
      int paddingX = Math.min(Math.max(4, Math.round(6.0F * scale)), Math.max(0, (screenW - margin * 2) / 2));
      int paddingY = Math.max(3, Math.round(4.0F * scale));
      int maxContentWidth = Math.max(0, screenW - margin * 2 - paddingX * 2);
      fps = fitWatermarkText(fps, hudFont, Math.max(0, maxContentWidth - separatorWidth));
      int fpsTextWidth = fps.isEmpty() ? 0 : hudFont.getStringWidth(fps);
      int fpsWidth = fps.isEmpty() ? 0 : separatorWidth + fpsTextWidth;
      int titleWidth = hudFont.getStringWidth(title);
      int coordinatesLimit = Math.max(0, maxContentWidth - titleWidth - fpsWidth - (coordinates.isEmpty() ? 0 : separatorWidth));
      coordinates = fitWatermarkText(coordinates, hudFont, coordinatesLimit);
      int coordinatesWidth = coordinates.isEmpty() ? 0 : separatorWidth + hudFont.getStringWidth(coordinates);
      title = fitWatermarkText(title, hudFont, Math.max(0, maxContentWidth - fpsWidth - coordinatesWidth));
      titleWidth = hudFont.getStringWidth(title);
      int width = titleWidth + fpsWidth + coordinatesWidth + paddingX * 2;
      int textTopOffset = hudFont.getTextTopOffset();
      int height = hudFont.getTextBottomOffset() - textTopOffset + paddingY * 2;
      int pos = watermarkPosition == null ? 0 : Math.max(0, Math.min(WATERMARK_POSITIONS.length - 1, (int)watermarkPosition.getInput()));
      float x;
      float y;
      if (pos == 0) {
         x = margin;
         y = margin;
      } else if (pos == 1) {
         x = screenW - width - margin;
         y = margin;
      } else if (pos == 2) {
         x = margin;
         y = screenH - height - margin;
      } else {
         x = screenW - width - margin;
         y = screenH - height - margin;
      }

      x = Math.max(0.0F, Math.min(x, Math.max(0, screenW - width)));
      y = Math.max(0.0F, Math.min(y, Math.max(0, screenH - height)));
      int accent = getHudColor(0.0);
      boolean flag = watermarkBackground == null || watermarkBackground.isToggled();
      float value = 2.0F * scale;
      if (flag) {
         int alpha = watermarkBackgroundAlpha == null ? 170 : (int)watermarkBackgroundAlpha.getInput();
         RenderUtils.drawRoundedRectangle(x, y, x + width, y + height, 4.0F * scale, alpha << 24 | 1052692);
         RenderUtils.drawRect(x + 4.0F * scale, y, x + width - 4.0F * scale, y + value, accent & 16777215 | alpha << 24);
      }

      float textX = x + paddingX;
      float textY = y + paddingY - textTopOffset + (flag ? value / 2.0F : 0.0F);
      hudFont.drawString(title, textX, textY, accent, shouldDrawTextShadow());
      textX += titleWidth;
      if (!fps.isEmpty()) {
         hudFont.drawString("  |  ", textX, textY, -6645094, shouldDrawTextShadow());
         textX += separatorWidth;
         hudFont.drawString(fps, textX, textY, -1, shouldDrawTextShadow());
         textX += fpsTextWidth;
      }

      if (!coordinates.isEmpty()) {
         hudFont.drawString("  |  ", textX, textY, -6645094, shouldDrawTextShadow());
         textX += separatorWidth;
         hudFont.drawString(coordinates, textX, textY, -1, shouldDrawTextShadow());
      }
   }

   private static String fitWatermarkText(String text, RavenFontRenderer hudFont, int maxWidth) {
      if (!text.isEmpty() && maxWidth > 0) {
         if (hudFont.getStringWidth(text) <= maxWidth) {
            return text;
         }

         String suffix = "...";
         int suffixWidth = hudFont.getStringWidth(suffix);
         int availableWidth = maxWidth - suffixWidth;
         if (availableWidth < 0) {
            availableWidth = maxWidth;
         }

         int end = text.length();

         while (end > 0 && hudFont.getStringWidth(text.substring(0, end)) > availableWidth) {
            end = text.offsetByCodePoints(0, text.codePointCount(0, end) - 1);
         }

         return text.substring(0, end).trim() + (availableWidth == maxWidth ? "" : suffix);
      } else {
         return "";
      }
   }

   private void updateWatermarkVisibility(boolean visible) {
      this.watermarkGroup.setVisible(visible, this);
      watermarkText.setVisible(visible, this);
      watermarkShowFps.setVisible(visible, this);
      watermarkShowCoordinates.setVisible(visible, this);
      watermarkBackground.setVisible(visible, this);
      watermarkBackgroundAlpha.setVisible(visible && watermarkBackground.isToggled(), this);
   }

   private static boolean shouldUseHorizontalWaveText() {
      if (colorMode == null) {
         return false;
      }

      int mode = (int)colorMode.getInput();
      return (mode == 1 || mode == 2) && !hudWaveIsVertical();
   }

   private static double getVerticalWaveStep() {
      if (isThemeMode()) {
         return Theme.selected() == Theme.Rainbow ? 120.0 : 12.0;
      } else {
         return 12.0 / getWaveLengthMultiplier() * getVerticalWaveDirectionSign();
      }
   }

   private static int getVerticalWaveDirectionSign() {
      return verticalWaveDirection != null && (int)verticalWaveDirection.getInput() != 0 ? 1 : -1;
   }

   private static int getHorizontalWaveDirectionSign() {
      return horizontalWaveDirection != null && (int)horizontalWaveDirection.getInput() != 0 ? 1 : -1;
   }

   public static int getHudColor(double gradientOffset) {
      if (colorMode == null) {
         return 16777215;
      } else {
         int mode = (int)colorMode.getInput();
         if (mode == 3) {
            return Theme.getGradient(Theme.DEFAULT_THEME_INDEX, gradientOffset);
         } else if (mode == 2) {
            return getRainbowWaveColor(gradientOffset);
         } else if (mode == 1 && hudColor != null && hudColor2 != null) {
            double weight = (Math.sin(getAnimatedWaveAngle(gradientOffset)) + 1.0) * 0.5;
            return Theme.blendRgb(hudColor.getRGB(), hudColor2.getRGB(), weight);
         } else {
            return hudColor == null ? -1 : 0xFF000000 | hudColor.getRGB();
         }
      }
   }

   private static int getRainbowWaveColor(double gradientOffset) {
      double hue = getAnimatedWaveAngle(gradientOffset) / (Math.PI * 2);
      hue -= Math.floor(hue);
      return Color.HSBtoRGB((float)hue, 1.0F, 1.0F);
   }

   private static double getAnimatedWaveAngle(double gradientOffset) {
      return System.currentTimeMillis() / 7500.0 * (Math.PI * 2) * getWaveSpeedMultiplier() + gradientOffset * 0.12;
   }

   private static double getWaveSpeedMultiplier() {
      return waveSpeed == null ? 1.0 : Math.max(0.1, waveSpeed.getInput());
   }

   private static double getWaveLengthMultiplier() {
      return waveLength == null ? 1.0 : Math.max(0.5, waveLength.getInput());
   }

   private static boolean isThemeMode() {
      return colorMode != null && (int)colorMode.getInput() == 3;
   }

   static class EditScreen extends GuiScreen {
      private final ArrayList<HUD.Row> previewRows = new ArrayList<>();
      private final IdentityHashMap<Module, HUD.Row> previewByModule = new IdentityHashMap<>();
      private final HUD.Row example = new HUD.Row(null);
      private final List<HUD.Row> exampleRows = List.of(this.example);
      private GuiButton resetPosition;
      private boolean dragging;
      private float actualX;
      private float actualY;
      private float startX;
      private float startY;
      private float clickLeft;
      private float clickRight;
      private float clickBottom;
      private int startMouseX;
      private int startMouseY;

      @Override
      public void initGui() {
         super.initGui();
         this.buttonList.add(this.resetPosition = new GuiButton(1, this.width - 90, this.height - 25, 85, 20, "Reset position"));
         HUD.syncPositionToResolution(new ScaledResolution(this.mc));
         this.actualX = HUD.posX;
         this.actualY = HUD.posY;
         this.example.text = "Example HUD";
      }

      @Override
      public void drawScreen(int mouseX, int mouseY, float partialTicks) {
         ScaledResolution resolution = new ScaledResolution(this.mc);
         if (!this.dragging) {
            HUD.syncPositionToResolution(resolution);
            this.actualX = HUD.posX;
            this.actualY = HUD.posY;
         }

         drawRect(0, 0, this.width, this.height, -1308622848);
         this.drawPreview(resolution);
         HUD.setAbsolutePosition(this.actualX, this.actualY, resolution);
         int textX = resolution.getScaledWidth() / 2 - 84;
         int textY = resolution.getScaledHeight() / 2 - 20;
         RenderUtils.drawColoredString("Edit the HUD position by dragging.", '-', textX, textY, 2L, 0L, true, this.mc.fontRendererObj);
         super.drawScreen(mouseX, mouseY, partialTicks);
      }

      private void drawPreview(ScaledResolution resolution) {
         HUD hud = ModuleManager.hud;
         if (HUD.isJade()) {
            float[] values = hud.jade.preview(resolution, this.actualX, this.actualY);
            this.clickLeft = values[0];
            this.clickRight = values[2];
            this.clickBottom = values[3];
         } else {
            RavenFontRenderer font = HUD.getHudFontRenderer();
            int filter = (int)hud.modulesToShow.getInput();
            boolean removeVelocity = ModuleManager.antiKnockback.isEnabled();
            this.previewRows.clear();
            synchronized (ModuleManager.organizedModules) {
               for (Module module : ModuleManager.organizedModules) {
                  if (module != hud && module.isEnabled() && !HUD.shouldSkipModule(module, removeVelocity, filter)) {
                     HUD.Row row = this.previewByModule.computeIfAbsent(module, HUD.Row::new);
                     row.text = HUD.getHudRenderText(module);
                     row.width = font.getStringWidth(row.text);
                     this.previewRows.add(row);
                  }
               }
            }

            this.previewRows.sort(HUD.alphabeticalSort.isToggled() ? HUD.BY_NAME : HUD.BY_WIDTH);
            this.example.width = font.getStringWidth(this.example.text);
            List<HUD.Row> entries = this.previewRows.isEmpty() ? this.exampleRows : this.previewRows;
            hud.renderRows(font, resolution, entries, this.actualX, this.actualY, true);
            this.clickLeft = this.actualX;
            this.clickRight = this.actualX;
            this.clickBottom = this.actualY;

            for (HUD.Row row : entries) {
               this.clickLeft = Math.min(this.clickLeft, row.left);
               this.clickRight = Math.max(this.clickRight, row.right);
               this.clickBottom = Math.max(this.clickBottom, row.bottom);
            }
         }
      }

      @Override
      protected void mouseClickMove(int mouseX, int mouseY, int button, long timeSinceLastClick) {
         super.mouseClickMove(mouseX, mouseY, button, timeSinceLastClick);
         if (button == 0) {
            if (this.dragging) {
               this.actualX = this.startX + mouseX - this.startMouseX;
               this.actualY = this.startY + mouseY - this.startMouseY;
            } else if (mouseX >= this.clickLeft && mouseX <= this.clickRight && mouseY >= this.actualY && mouseY <= this.clickBottom) {
               this.dragging = true;
               this.startMouseX = mouseX;
               this.startMouseY = mouseY;
               this.startX = this.actualX;
               this.startY = this.actualY;
            }
         }
      }

      @Override
      protected void mouseReleased(int mouseX, int mouseY, int state) {
         super.mouseReleased(mouseX, mouseY, state);
         if (state == 0) {
            this.dragging = false;
         }
      }

      @Override
      public void actionPerformed(GuiButton button) {
         if (button == this.resetPosition) {
            HUD.resetPosition(new ScaledResolution(this.mc));
            this.actualX = HUD.posX;
            this.actualY = HUD.posY;
         }
      }

      @Override
      public boolean doesGuiPauseGame() {
         return false;
      }
   }

   static final class Row {
      final Module module;
      final HudSlide slide = new HudSlide();
      String text;
      int width;
      long seen;
      float progress;
      float x;
      float textY;
      float left;
      float right;
      float top;
      float bottom;
      float clipLeft;
      float clipRight;
      float clippedLeft;
      float clippedRight;
      boolean joinTop;
      boolean joinBottom;
      int color;

      Row(Module module) {
         this.module = module;
      }
   }
}
