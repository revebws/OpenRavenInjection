package keystrokesmod.clickgui.components.impl;

import io.github.raveninjection.client.gui.GuiTheme;
import io.github.raveninjection.client.render.GuiBatch;
import keystrokesmod.Raven;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.module.Module;
import keystrokesmod.module.setting.impl.ButtonSetting;

public class ButtonComponent extends Component {
   private static final GuiBatch SHAPES = new GuiBatch();
   private Module mod;
   public ButtonSetting buttonSetting;
   private ModuleComponent moduleComponent;
   public float o;
   public float x;
   private float y;
   public float xOffset;

   public ButtonComponent(Module mod, ButtonSetting op, ModuleComponent b, float o) {
      this.mod = mod;
      this.buttonSetting = op;
      this.moduleComponent = b;
      this.x = b.categoryComponent.getX() + b.categoryComponent.getWidth();
      this.y = b.categoryComponent.getY() + b.yPos;
      this.o = o;
   }

   @Override
   public void render() {
      CategoryComponent panel = this.moduleComponent.categoryComponent;
      GuiTheme palette = panel.palette();
      float top = panel.getY() + this.o;
      panel.drawSettingText(
         this.buttonSetting.getName(),
         this.buttonSetting.isMethodButton ? "Run" : "",
         top,
         12.0F,
         this.xOffset * 0.5F,
         this.buttonSetting.isMethodButton ? 0.0F : 10.0F,
         palette.text,
         palette.muted
      );
      if (!this.buttonSetting.isMethodButton) {
         SHAPES.begin();
         SHAPES.box(
            panel.getX() + panel.getWidth() - 11.0F,
            top + 3.0F,
            6.0F,
            6.0F,
            3.0F,
            this.buttonSetting.isToggled() ? panel.accentAt(panel.getModuleY() + this.o) : palette.border
         );
         SHAPES.end();
      }
   }

   @Override
   public void updateHeight(float n) {
      this.o = n;
   }

   @Override
   public float getOffset() {
      return this.o;
   }

   @Override
   public boolean isBaseVisible() {
      return this.buttonSetting.visible;
   }

   @Override
   public void drawScreen(int x, int y) {
      this.y = this.moduleComponent.categoryComponent.getModuleY() + this.o;
      this.x = this.moduleComponent.categoryComponent.getX();
   }

   @Override
   public boolean onClick(int x, int y, int b) {
      if (this.i(x, y) && b == 0 && this.moduleComponent.isOpened && this.moduleComponent.isVisible(this)) {
         if (this.buttonSetting.isMethodButton) {
            this.buttonSetting.runMethod();
            return false;
         }

         this.buttonSetting.toggle();
         this.mod.guiButtonToggled(this.buttonSetting);
         if (Raven.currentProfile != null && !this.mod.ignoreOnSave) {
            Raven.currentProfile.getModule().saved = false;
         }
      }

      return false;
   }

   public boolean i(int x, int y) {
      return x > this.x && x < this.x + this.moduleComponent.categoryComponent.getWidth() && y > this.y && y < this.y + 11.0F;
   }
}
