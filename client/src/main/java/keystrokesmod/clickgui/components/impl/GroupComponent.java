package keystrokesmod.clickgui.components.impl;

import io.github.raveninjection.client.render.GuiBatch;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.utility.Timer;

public class GroupComponent extends Component {
   private static final GuiBatch SHAPES = new GuiBatch();
   public GroupSetting setting;
   private ModuleComponent component;
   public float o;
   private float x;
   private float y;
   public boolean opened;
   private Timer smoothTimer;
   private float animationProgress;
   private float animationStartProgress;
   private float animationTargetProgress;
   private static final float ANIMATION_DURATION = 200.0F;

   public GroupComponent(GroupSetting setting, ModuleComponent moduleComponent, float o) {
      this.setting = setting;
      this.component = moduleComponent;
      this.o = o;
      this.x = moduleComponent.categoryComponent.getX() + moduleComponent.categoryComponent.getWidth();
      this.y = moduleComponent.categoryComponent.getY() + moduleComponent.yPos;
      this.opened = setting.isOpened();
      this.animationProgress = this.opened ? 1.0F : 0.0F;
      this.animationStartProgress = this.animationProgress;
      this.animationTargetProgress = this.animationProgress;
   }

   public float getAnimationProgress() {
      if (this.smoothTimer != null) {
         if ((float)(System.currentTimeMillis() - this.smoothTimer.last) >= 230.0F) {
            this.smoothTimer = null;
            this.animationProgress = this.animationTargetProgress;
            this.animationStartProgress = this.animationTargetProgress;
         } else {
            this.animationProgress = this.smoothTimer.getValueFloat(this.animationStartProgress, this.animationTargetProgress, 1);
            if (this.animationProgress == this.animationTargetProgress) {
               this.smoothTimer = null;
               this.animationStartProgress = this.animationTargetProgress;
            }
         }
      }

      return this.animationProgress;
   }

   @Override
   public void render() {
      float progress = this.getAnimationProgress();
      CategoryComponent panel = this.component.categoryComponent;
      int text = panel.palette().text;
      int muted = panel.palette().muted;
      float top = panel.getY() + this.o;
      float right = panel.getX() + panel.getWidth() - 8.0F;
      panel.drawSettingText(this.setting.getName(), "", top, 12.0F, 0.0F, 10.0F, text, muted);
      SHAPES.begin();
      SHAPES.box(right - 3.0F, top + 5.5F, 6.0F, 1.0F, 0.5F, muted);
      float half = 3.0F * (1.0F - progress);
      if (half > 0.5F) {
         SHAPES.box(right - 0.5F, top + 6.0F - half, 1.0F, 2.0F * half, 0.5F, muted);
      }

      SHAPES.end();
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
   public void drawScreen(int x, int y) {
      this.y = this.component.categoryComponent.getModuleY() + this.o;
      this.x = this.component.categoryComponent.getX();
   }

   @Override
   public boolean onClick(int x, int y, int b) {
      if (this.overGroup(x, y) && (b == 0 || b == 1) && this.component.isOpened) {
         float currentProgress = this.getAnimationProgress();
         this.animationStartProgress = currentProgress;
         this.opened = !this.opened;
         this.setting.setOpened(this.opened);
         this.animationTargetProgress = this.opened ? 1.0F : 0.0F;
         if (Gui.animations.isToggled()) {
            (this.smoothTimer = new Timer(200.0F)).start();
         } else {
            this.animationProgress = this.animationTargetProgress;
            this.smoothTimer = null;
         }

         this.component.updateSettingPositions();
         return true;
      } else {
         return false;
      }
   }

   @Override
   public void onGuiClosed() {
      this.smoothTimer = null;
      this.animationProgress = this.opened ? 1.0F : 0.0F;
      this.animationStartProgress = this.animationProgress;
      this.animationTargetProgress = this.animationProgress;
   }

   public boolean overGroup(int x, int y) {
      return x > this.x && x < this.x + this.component.categoryComponent.getWidth() && y > this.y && y < this.y + 11.0F;
   }
}
