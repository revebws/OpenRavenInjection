package keystrokesmod.module.impl.combat;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.MouseEvent;
import keystrokesmod.helper.MouseHelper;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import org.lwjgl.opengl.Display;

public class ClickAssist extends Module {
   private SliderSetting chanceLeft;
   private SliderSetting chanceRight;
   private ButtonSetting rightClick;
   private ButtonSetting blocksOnly;
   private ButtonSetting weaponOnly;
   private ButtonSetting onlyWhileTargeting;
   private ButtonSetting aboveCPS;
   private ButtonSetting leftClick;
   private ButtonSetting disableInCreative;

   public ClickAssist() {
      super("ClickAssist", category.combat, 0);
      this.liteModule = true;
      this.registerSetting(new DescriptionSetting("Boost your CPS."));
      this.registerSetting(this.disableInCreative = new ButtonSetting("Disable in creative", true));
      this.registerSetting(this.leftClick = new ButtonSetting("Left click", true));
      this.registerSetting(this.chanceLeft = new SliderSetting("Chance left", 80.0, 0.0, 100.0, 1.0));
      this.registerSetting(this.weaponOnly = new ButtonSetting("Weapon only", true));
      this.registerSetting(this.onlyWhileTargeting = new ButtonSetting("Only while targeting", false));
      this.registerSetting(this.rightClick = new ButtonSetting("Right click", false));
      this.registerSetting(this.chanceRight = new SliderSetting("Chance right", 80.0, 0.0, 100.0, 1.0));
      this.registerSetting(this.blocksOnly = new ButtonSetting("Blocks only", true));
      this.registerSetting(this.aboveCPS = new ButtonSetting("Above 5 cps", false));
      this.closetModule = true;
   }

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void onMouseUpdate(MouseEvent event) {
      if (Utils.nullCheck()
         && mc.currentScreen == null
         && mc.inGameHasFocus
         && Display.isActive()
         && event.buttonstate
         && !Utils.isConsuming(mc.thePlayer)
         && (!this.disableInCreative.isToggled() || !mc.thePlayer.capabilities.isCreativeMode)) {
         if (event.button == 0 && this.leftClick.isToggled() && this.chanceLeft.getInput() > 0.0) {
            if (this.weaponOnly.isToggled() && !Utils.holdingWeapon()
               || this.onlyWhileTargeting.isToggled() && (mc.objectMouseOver == null || mc.objectMouseOver.entityHit == null)) {
               return;
            }

            if (this.chanceLeft.getInput() >= 100.0 || Math.random() < this.chanceLeft.getInput() / 100.0) {
               KeyBinding.onTick(mc.gameSettings.keyBindAttack.getKeyCode());
               MouseHelper.aL();
            }
         } else if (event.button == 1 && this.rightClick.isToggled() && this.chanceRight.getInput() > 0.0) {
            ItemStack held = mc.thePlayer.getHeldItem();
            if (this.blocksOnly.isToggled() && (held == null || !(held.getItem() instanceof ItemBlock)) || this.aboveCPS.isToggled() && MouseHelper.i() <= 5) {
               return;
            }

            if (this.chanceRight.getInput() >= 100.0 || Math.random() < this.chanceRight.getInput() / 100.0) {
               KeyBinding.onTick(mc.gameSettings.keyBindUseItem.getKeyCode());
               MouseHelper.aR();
            }
         }
      }
   }
}
