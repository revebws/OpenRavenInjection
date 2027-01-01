package keystrokesmod.clickgui.components.impl;

import io.github.raveninjection.client.gui.ClientScreen;
import io.github.raveninjection.client.gui.GuiTheme;
import io.github.raveninjection.client.render.GuiBatch;
import keystrokesmod.Raven;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.module.impl.render.HUD;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.font.FontManager;
import keystrokesmod.utility.font.RavenFontRenderer;
import net.minecraft.client.Minecraft;

public class SliderComponent extends Component {
   private static final GuiBatch SHAPES = new GuiBatch();
   public final SliderSetting sliderSetting;
   private final ModuleComponent moduleComponent;
   public float o;
   public float x;
   private float y;
   public boolean heldDown;
   public float xOffset;
   private double targetValue;
   private double lastInput = Double.NaN;
   private String valueText;

   public SliderComponent(SliderSetting sliderSetting, ModuleComponent moduleComponent, float offset) {
      this.sliderSetting = sliderSetting;
      this.moduleComponent = moduleComponent;
      this.o = offset;
      this.onSliderChange();
   }

   @Override
   public void render() {
      CategoryComponent panel = this.moduleComponent.categoryComponent;
      GuiTheme palette = panel.palette();
      float top = panel.getY() + this.o;
      double input = this.heldDown && this.shouldCommitOnRelease() ? this.targetValue : this.sliderSetting.getInput();
      if (input != this.lastInput) {
         this.lastInput = input;
         this.valueText = this.formatValue(input);
      }

      RavenFontRenderer valueFont = this.moduleComponent.mod instanceof HUD && this.sliderSetting == HUD.font
         ? FontManager.getHudPreviewRenderer(this.sliderSetting.getSelectedOption())
         : Gui.getClickGuiSettingFontRenderer();
      ClientScreen screen = Minecraft.getMinecraft().currentScreen instanceof ClientScreen client ? client : null;
      boolean editing = screen != null && screen.isEditingSlider(this.sliderSetting);
      float inputWidth = Math.max(28.0F, (panel.getWidth() - 10.0F - this.xOffset * 0.5F) * 0.45F);
      panel.drawSettingText(
         this.sliderSetting.getName(),
         editing ? "" : this.valueText,
         top,
         12.0F,
         this.xOffset * 0.5F,
         editing ? inputWidth + 4.0F : 0.0F,
         palette.text,
         palette.muted,
         valueFont
      );
      if (editing) {
         screen.positionSliderValueEditor(this.sliderSetting, panel.getX() + panel.getWidth() - 5.0F, panel.getModuleY() + this.o + 6.0F, inputWidth, 0.83F);
      }

      if (!this.sliderSetting.isString) {
         float start = panel.getX() + 6.0F + this.xOffset * 0.5F;
         float end = panel.getX() + panel.getWidth() - 6.0F;
         float fraction = input == -1.0 && this.sliderSetting.canBeDisabled ? 0.0F : clamp((float)((input - this.sliderSetting.getMin()) / this.sliderRange()));
         float thumb = start + (end - start) * fraction;
         float trackY = top + 13.0F;
         SHAPES.begin();
         SHAPES.box(start, trackY - 1.0F, end - start, 2.0F, 1.0F, palette.border);
         if (thumb > start) {
            SHAPES.box(start, trackY - 1.0F, thumb - start, 2.0F, 1.0F, panel.accentAt(panel.getModuleY() + this.o));
         }

         SHAPES.box(thumb - 2.75F, trackY - 2.75F, 5.5F, 5.5F, 2.75F, palette.text);
         SHAPES.end();
      }
   }

   private String formatValue(double value) {
      String minimum = this.sliderSetting.getMinString();
      if (value == -1.0 && this.sliderSetting.canBeDisabled) {
         return minimum == null ? "Off" : minimum;
      }

      if (minimum != null && value == this.sliderSetting.getMin()) {
         return minimum;
      }

      if (this.sliderSetting.isString) {
         return this.sliderSetting.getSelectedOption();
      }

      String suffix = this.sliderSetting.getSuffix();
      if (value != 1.0
         && this.moduleComponent.mod.moduleCategory() != Module.category.scripts
         && (suffix.equals(" second") || suffix.equals(" block") || suffix.equals(" tick"))) {
         suffix = suffix + "s";
      }

      return Utils.asWholeNum(value) + suffix;
   }

   @Override
   public void drawScreen(int mouseX, int mouseY) {
      this.y = this.moduleComponent.categoryComponent.getModuleY() + this.o;
      this.x = this.moduleComponent.categoryComponent.getX();
      if (this.heldDown) {
         this.dragTo(mouseX);
      }
   }

   private void dragTo(int mouseX) {
      float left = this.x + 6.0F + this.xOffset * 0.5F;
      float span = Math.max(1.0F, this.moduleComponent.categoryComponent.getWidth() - 12.0F - this.xOffset * 0.5F);
      float fraction = clamp((mouseX - left) / span);
      double value = fraction == 0.0F && this.sliderSetting.canBeDisabled ? -1.0 : this.sliderSetting.getMin() + fraction * this.sliderRange();
      this.targetValue = value;
      if (!this.shouldCommitOnRelease()) {
         this.changeValue(value);
      }
   }

   private double sliderRange() {
      return Math.max(1.0E-4, this.sliderSetting.getMax() - this.sliderSetting.getMin());
   }

   private static float clamp(float value) {
      return Math.max(0.0F, Math.min(1.0F, value));
   }

   private void changeValue(double value) {
      double previous = this.sliderSetting.getInput();
      if (value == -1.0 && this.sliderSetting.canBeDisabled) {
         if (previous == -1.0) {
            return;
         }

         this.sliderSetting.setValueRawWithEvent(-1.0);
      } else {
         double step = this.sliderSetting.getInterval();
         double snapped = Math.round(value / step) * step;
         if (Math.abs(previous - snapped) < 5.0E-5) {
            return;
         }

         this.sliderSetting.setValueWithEvent(value);
      }

      if (previous != this.sliderSetting.getInput()) {
         this.moduleComponent.mod.onSlide(this.sliderSetting);
         this.moduleComponent.mod.guiUpdate();
         if (ModuleManager.hud != null && ModuleManager.hud.isEnabled() && !ModuleManager.organizedModules.isEmpty()) {
            ModuleManager.sort();
         }

         if (Raven.currentProfile != null) {
            Raven.currentProfile.getModule().saved = false;
         }
      }
   }

   public void onSliderChange() {
      this.targetValue = this.sliderSetting.getInput();
      this.lastInput = Double.NaN;
   }

   public boolean isHovered(int mouseX, int mouseY) {
      float rowHeight = this.sliderSetting.isString ? 12.0F : 18.0F;
      return mouseX > this.x
         && mouseX < this.x + this.moduleComponent.categoryComponent.getWidth()
         && mouseY >= this.y
         && mouseY < this.y + rowHeight
         && this.moduleComponent.isOpened
         && this.moduleComponent.isVisible(this);
   }

   public void adjustValue(int direction) {
      if (direction != 0) {
         double previous = this.sliderSetting.getInput();
         double minimum = this.sliderSetting.getMin();
         double next = previous + direction * this.sliderSetting.getInterval();
         if (this.sliderSetting.canBeDisabled && previous == -1.0) {
            next = direction > 0 ? minimum : -1.0;
         } else if (this.sliderSetting.canBeDisabled && direction < 0 && previous <= minimum) {
            next = -1.0;
         }

         this.changeValue(next);
         if (this.shouldCommitOnRelease() && previous != this.sliderSetting.getInput()) {
            Raven.clickGui.requestScaleRefresh();
         }
      }
   }

   @Override
   public boolean onClick(int mouseX, int mouseY, int button) {
      if (!this.isHovered(mouseX, mouseY)) {
         return false;
      }

      if (!this.sliderSetting.isString || button != 0 && button != 1) {
         if (button != 0) {
            return false;
         }

         CategoryComponent panel = this.moduleComponent.categoryComponent;
         RavenFontRenderer font = Gui.getClickGuiSettingFontRenderer();
         float valueWidth = Math.min(
            font.getStringWidth(this.formatValue(this.sliderSetting.getInput())) * 0.83F, (panel.getWidth() - 10.0F - this.xOffset * 0.5F) * 9.0F / 16.0F
         );
         if (mouseY < this.y + 11.0F
            && mouseX >= this.x + panel.getWidth() - 8.0F - valueWidth
            && Minecraft.getMinecraft().currentScreen instanceof ClientScreen screen
            && screen.editSliderValue(this.sliderSetting, value -> {
               this.changeValue(value);
               this.onSliderChange();
               if (this.shouldCommitOnRelease()) {
                  screen.requestScaleRefresh();
               }
            })) {
            return true;
         }

         this.heldDown = true;
         this.dragTo(mouseX);
         return true;
      } else {
         double minimum = this.sliderSetting.canBeDisabled ? -1.0 : this.sliderSetting.getMin();
         double maximum = this.sliderSetting.getMax();
         double next = this.sliderSetting.getInput() + (button == 0 ? 1 : -1);
         this.changeValue(next > maximum ? minimum : (next < minimum ? maximum : next));
         return true;
      }
   }

   @Override
   public void mouseReleased(int mouseX, int mouseY, int button) {
      if (button == 0 && this.heldDown) {
         this.heldDown = false;
         if (this.shouldCommitOnRelease()) {
            this.changeValue(this.targetValue);
            this.onSliderChange();
            Raven.clickGui.requestScaleRefresh();
         }
      }
   }

   @Override
   public void onGuiClosed() {
      this.heldDown = false;
   }

   @Override
   public void updateHeight(float offset) {
      this.o = offset;
   }

   private boolean shouldCommitOnRelease() {
      return this.moduleComponent.mod instanceof Gui && this.sliderSetting == Gui.guiScale;
   }

   @Override
   public float getOffset() {
      return this.o;
   }

   @Override
   public boolean isBaseVisible() {
      return this.sliderSetting.visible;
   }
}
