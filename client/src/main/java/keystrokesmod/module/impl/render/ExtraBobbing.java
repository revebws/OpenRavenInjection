package keystrokesmod.module.impl.render;

import keystrokesmod.module.Module;
import keystrokesmod.module.setting.impl.SliderSetting;

public class ExtraBobbing extends Module {
   public SliderSetting level;
   private boolean viewBobbingEnabled;

   public ExtraBobbing() {
      super("Extra Bobbing", Module.category.render);
      this.registerSetting(this.level = new SliderSetting("Level", 1.0, 0.0, 8.0, 0.1));
   }

   @Override
   public void onEnable() {
      this.viewBobbingEnabled = mc.gameSettings.viewBobbing;
      if (!this.viewBobbingEnabled) {
         mc.gameSettings.viewBobbing = true;
      }
   }

   @Override
   public void onDisable() {
      mc.gameSettings.viewBobbing = this.viewBobbingEnabled;
   }

   @Override
   public void onUpdate() {
      if (!mc.gameSettings.viewBobbing) {
         mc.gameSettings.viewBobbing = true;
      }

      if (mc.thePlayer.movementInput.moveForward != 0.0F || mc.thePlayer.movementInput.moveStrafe != 0.0F) {
         mc.thePlayer.cameraYaw = (float)(mc.thePlayer.cameraYaw + this.level.getInput() / 2.0);
      }
   }
}
