package keystrokesmod.module.impl.movement;

import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.settings.KeyBinding;

public class Sprint extends Module {
   private final ButtonSetting allowUsingItem;
   private final ButtonSetting allowBackwards;
   private final ButtonSetting allowSideways;
   private final ButtonSetting allowInInventory;

   public Sprint() {
      super("Sprint", category.movement, 0);
      this.liteModule = true;
      this.registerSetting(new DescriptionSetting("Allow while"));
      this.registerSetting(this.allowUsingItem = new ButtonSetting("Using item", false));
      this.registerSetting(this.allowBackwards = new ButtonSetting("Backwards", false));
      this.registerSetting(this.allowSideways = new ButtonSetting("Sideways", false));
      this.registerSetting(this.allowInInventory = new ButtonSetting("In inventory", false));
      this.closetModule = true;
   }

   @Override
   public void onDisable() {
      if (Utils.nullCheck()) {
         KeyBinding.setKeyBindState(mc.gameSettings.keyBindSprint.getKeyCode(), false);
      }
   }

   @Override
   public void onUpdate() {
      if (Utils.nullCheck()) {
         boolean inGame = mc.inGameHasFocus;
         boolean inInv = this.allowInInventory.isToggled() && (mc.currentScreen instanceof GuiInventory || mc.currentScreen instanceof GuiChest);
         if (inGame || inInv) {
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindSprint.getKeyCode(), true);
         }
      }
   }

   public boolean allowWhileUsingItem() {
      return this.isEnabled() && this.allowUsingItem.isToggled();
   }

   public boolean allowWhileBackwards() {
      return this.isEnabled() && this.allowBackwards.isToggled();
   }

   public boolean allowWhileSideways() {
      return this.isEnabled() && this.allowSideways.isToggled();
   }
}
