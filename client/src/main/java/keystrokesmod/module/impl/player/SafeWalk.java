package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.GuiOpenEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import org.lwjgl.input.Keyboard;

public class SafeWalk extends Module {
   private SliderSetting sneakDelay;
   private SliderSetting motion;
   public ButtonSetting sneak;
   public static ButtonSetting blocksOnly;
   public static ButtonSetting pitchCheck;
   public static ButtonSetting disableOnForward;
   private int unsneakDelayTicks = 0;
   public boolean isSneaking;

   public SafeWalk() {
      super("SafeWalk", category.player, 0);
      this.liteModule = true;
      this.registerSetting(this.sneakDelay = new SliderSetting("Sneak delay", " tick", 0.0, 0.0, 20.0, 1.0));
      this.registerSetting(this.motion = new SliderSetting("Motion", "x", 1.0, 0.5, 1.2, 0.01));
      this.registerSetting(blocksOnly = new ButtonSetting("Blocks only", true));
      this.registerSetting(disableOnForward = new ButtonSetting("Disable on forward", false));
      this.registerSetting(pitchCheck = new ButtonSetting("Pitch check", false));
      this.registerSetting(this.sneak = new ButtonSetting("Sneak", false));
   }

   @Override
   public void onDisable() {
      if (this.sneak.isToggled() && Utils.isEdgeOfBlock()) {
         this.setSneakState(false);
      }

      this.isSneaking = false;
      this.unsneakDelayTicks = 0;
   }

   @Override
   public void onUpdate() {
      if (this.motion.getInput() != 1.0 && mc.thePlayer.onGround && Utils.isMoving() && this.settingsMet()) {
         mc.thePlayer.motionX = mc.thePlayer.motionX * this.motion.getInput();
         mc.thePlayer.motionZ = mc.thePlayer.motionZ * this.motion.getInput();
      }
   }

   @SubscribeEvent
   public void onPreUpdate(PreUpdateEvent e) {
      if (this.sneak.isToggled() && Utils.nullCheck()) {
         boolean edge = mc.thePlayer.onGround && Utils.isEdgeOfBlock();
         if (edge) {
            if (!this.settingsMet()) {
               this.setSneakState(false);
               return;
            }

            if (!this.isSneaking) {
               this.setSneakState(true);
               this.unsneakDelayTicks = (int)this.sneakDelay.getInput();
            }
         } else if (this.isSneaking) {
            if (!this.settingsMet()) {
               this.setSneakState(false);
               return;
            }

            if (this.unsneakDelayTicks > 0) {
               this.unsneakDelayTicks--;
               return;
            }

            this.setSneakState(false);
         }

         if (this.isSneaking && (mc.thePlayer.capabilities.isFlying || !this.settingsMet())) {
            this.setSneakState(false);
         }
      }
   }

   @SubscribeEvent
   public void onGuiOpen(GuiOpenEvent e) {
      if (this.sneak.isToggled() && e.gui == null) {
         this.isSneaking = mc.thePlayer.isSneaking();
      }
   }

   private void setSneakState(boolean sneakState) {
      if (!sneakState) {
         this.unsneakDelayTicks = 0;
      }

      if (this.isSneaking != sneakState) {
         if (sneakState || !Utils.isBindDown(mc.gameSettings.keyBindSneak)) {
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), sneakState);
            if (sneakState) {
               KeyBinding.onTick(mc.gameSettings.keyBindSneak.getKeyCode());
            }

            this.isSneaking = sneakState;
         }
      }
   }

   public static boolean canSafeWalk() {
      if (Tower.towering && Tower.disableSafewalk.isToggled()) {
         return false;
      }

      if (Scaffold.canSafeWalk()) {
         return true;
      }

      if (ModuleManager.safeWalk == null || !ModuleManager.safeWalk.isEnabled()) {
         return false;
      }

      if (disableOnForward.isToggled() && Keyboard.isKeyDown(mc.gameSettings.keyBindForward.getKeyCode())) {
         return false;
      }

      if (pitchCheck.isToggled() && mc.thePlayer.rotationPitch < 70.0F) {
         return false;
      }

      if (blocksOnly.isToggled()) {
         ItemStack held = mc.thePlayer.getHeldItem();
         if (held == null || !(held.getItem() instanceof ItemBlock)) {
            return false;
         }
      }

      return true;
   }

   private boolean settingsMet() {
      if (blocksOnly.isToggled()) {
         ItemStack held = mc.thePlayer.getHeldItem();
         if (held == null || !(held.getItem() instanceof ItemBlock)) {
            return false;
         }
      }

      return disableOnForward.isToggled() && Keyboard.isKeyDown(mc.gameSettings.keyBindForward.getKeyCode())
         ? false
         : !pitchCheck.isToggled() || !(mc.thePlayer.rotationPitch < 70.0F);
   }
}
