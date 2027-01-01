package keystrokesmod.module.impl.combat;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.GuiOpenEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import io.github.raveninjection.client.mixin.ContainerAccess;
import java.util.Random;
import keystrokesmod.event.PrePlayerInteractEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.combat.slinky.SlinkyAutoClicker;
import keystrokesmod.module.impl.player.AutoBlockin;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.ReflectionUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.Slot;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import org.lwjgl.input.Mouse;

public class AutoClicker extends Module {
   public SliderSetting mode;
   public SliderSetting targetCPS;
   public ButtonSetting simulateExhaust;
   public ButtonSetting notUsingItem;
   public ButtonSetting breakBlocks;
   public SliderSetting minimumBreakDelay;
   public SliderSetting maximumBreakDelay;
   public ButtonSetting weaponOnly;
   public ButtonSetting disableCreative;
   public ButtonSetting inventory;
   public SliderSetting inventoryStartDelay;
   private long nextClickTime;
   private long inventoryNextClickTime;
   private long breakHoldStart = -1L;
   private boolean isControllingAttack;
   private boolean displaceRecoveryClickRequested;
   private Random rand;
   private final SlinkyAutoClicker slinky;

   public AutoClicker() {
      super("Auto Clicker", Module.category.combat, 0);
      this.registerSetting(this.mode = new SliderSetting("Mode", 0, new String[]{"Raven", "Slinky"}));
      this.registerSetting(new DescriptionSetting("Best with delay remover."));
      this.registerSetting(this.targetCPS = new SliderSetting("Target CPS", 10.0, 1.0, 20.0, 0.5));
      this.registerSetting(this.breakBlocks = new ButtonSetting("Break blocks", false));
      this.registerSetting(this.minimumBreakDelay = new SliderSetting("Minimum break delay", "ms", 0.0, 0.0, 2000.0, 1.0));
      this.registerSetting(this.maximumBreakDelay = new SliderSetting("Maximum break delay", "ms", 10.0, 0.0, 2000.0, 1.0));
      this.registerSetting(this.simulateExhaust = new ButtonSetting("Simulate exhaust", true));
      this.registerSetting(this.notUsingItem = new ButtonSetting("Not using item", false));
      this.registerSetting(this.weaponOnly = new ButtonSetting("Weapon only", false));
      this.registerSetting(this.disableCreative = new ButtonSetting("Disable in creative", false));
      this.registerSetting(this.inventory = new ButtonSetting("Inventory", false));
      this.registerSetting(this.inventoryStartDelay = new SliderSetting("Start delay", "ms", 100.0, 0.0, 250.0, 10.0));
      this.slinky = new SlinkyAutoClicker(this.simulateExhaust, this.notUsingItem, this.weaponOnly);

      for (Setting setting : this.slinky.settings()) {
         this.registerSetting(setting);
      }

      this.closetModule = true;
      this.liteModule = true;
      this.guiUpdate();
   }

   @Override
   public void guiUpdate() {
      boolean flag = this.isSlinky();
      if (flag) {
         this.releaseAttackControl();
      } else {
         this.slinky.reset();
      }

      for (Setting setting : new Setting[]{this.targetCPS, this.breakBlocks, this.disableCreative, this.inventory, this.inventoryStartDelay}) {
         setting.setVisible(!flag, this);
      }

      this.minimumBreakDelay.setVisible(!flag && this.breakBlocks.isToggled(), this);
      this.maximumBreakDelay.setVisible(!flag && this.breakBlocks.isToggled(), this);
      this.slinky.guiUpdate(this, flag);
   }

   private boolean isSlinky() {
      return (int)this.mode.getInput() == 1;
   }

   private boolean slinkyBlocked() {
      return AutoBlockin.active
         || ModuleManager.killAura != null && ModuleManager.killAura.isEnabled() && KillAura.target != null
         || ModuleManager.autoblock != null && ModuleManager.autoblock.isWatchdogControllingAttacks()
         || ModuleManager.antiKnockback != null && ModuleManager.antiKnockback.shouldDisableAttack();
   }

   public void onMouseOver() {
      if (this.isSlinky()) {
         this.slinky.onMouseOver();
      }
   }

   @SubscribeEvent
   public void onPreUpdate(PreUpdateEvent preUpdateEvent) {
      if (this.isSlinky()) {
         this.slinky.onTick();
      }
   }

   @Override
   public void onSlide(SliderSetting setting) {
      if (!(this.minimumBreakDelay.getInput() <= this.maximumBreakDelay.getInput())) {
         if (setting == this.minimumBreakDelay) {
            this.maximumBreakDelay.setValue(this.minimumBreakDelay.getInput());
         } else if (setting == this.maximumBreakDelay) {
            this.minimumBreakDelay.setValue(this.maximumBreakDelay.getInput());
         }
      }
   }

   @Override
   public String getInfo() {
      if (this.isSlinky()) {
         return this.slinky.info();
      }

      double cps = this.targetCPS.getInput();
      return cps == Math.rint(cps) ? Integer.toString((int)cps) : Double.toString(Utils.round(cps, 1));
   }

   @Override
   public void onEnable() {
      this.rand = new Random();
      this.slinky.reset();
      this.nextClickTime = 0L;
      this.inventoryNextClickTime = 0L;
      this.breakHoldStart = -1L;
      this.isControllingAttack = false;
      this.displaceRecoveryClickRequested = false;
   }

   @Override
   public void onDisable() {
      this.slinky.reset();
      this.releaseAttackControl();
      this.nextClickTime = 0L;
      this.inventoryNextClickTime = 0L;
      this.isControllingAttack = false;
      this.displaceRecoveryClickRequested = false;
   }

   private boolean consumeDisplaceRecoveryClickRequest() {
      boolean requested = this.displaceRecoveryClickRequested;
      this.displaceRecoveryClickRequested = false;
      return requested;
   }

   @SubscribeEvent
   public void onGuiOpen(GuiOpenEvent event) {
      if (event.gui != null) {
         this.breakHoldStart = -1L;
      }
   }

   @SubscribeEvent
   public void onWorldUnload(Unload event) {
      this.slinky.reset();
      this.releaseAttackControl();
      this.inventoryNextClickTime = 0L;
   }

   @SubscribeEvent
   public void onRenderTick(RenderTickEvent e) {
      if (e.phase == Phase.END) {
         if (this.isSlinky()) {
            this.slinky.onFrame(this.slinkyBlocked());
         } else if (this.inventory.isToggled()) {
            if (Utils.nullCheck()) {
               if (!(mc.currentScreen instanceof GuiContainer)) {
                  this.inventoryNextClickTime = 0L;
               } else if (!Mouse.isButtonDown(0)) {
                  this.inventoryNextClickTime = 0L;
               } else {
                  long now = System.currentTimeMillis();
                  if (this.inventoryNextClickTime == 0L) {
                     this.inventoryNextClickTime = now + (long)this.inventoryStartDelay.getInput();
                  }

                  int clicks = 0;

                  while (this.inventoryNextClickTime <= now) {
                     clicks++;
                     this.inventoryNextClickTime = this.inventoryNextClickTime + this.nextDelay();
                  }

                  if (clicks > 0) {
                     GuiContainer gui = (GuiContainer)mc.currentScreen;
                     Slot slot = getHoveredSlot(gui);
                     if (slot != null && slot.slotNumber >= 0) {
                        int windowId = gui.inventorySlots.windowId;
                        int slotId = slot.slotNumber;
                        int mode = GuiScreen.isShiftKeyDown() ? 1 : 0;
                        if (mc.playerController != null && mc.thePlayer != null) {
                           for (int i = 0; i < clicks; i++) {
                              mc.playerController.windowClick(windowId, slotId, 0, mode, mc.thePlayer);
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent
   public void onPrePlayerInteract(PrePlayerInteractEvent e) {
      if (!this.isSlinky()) {
         boolean recoveryClickRequested = this.consumeDisplaceRecoveryClickRequest();
         if (Utils.nullCheck()
            && !AutoBlockin.active
            && (ModuleManager.killAura == null || !ModuleManager.killAura.isEnabled() || KillAura.target == null)
            && (ModuleManager.autoblock == null || !ModuleManager.autoblock.isWatchdogControllingAttacks())
            && (ModuleManager.antiKnockback == null || !ModuleManager.antiKnockback.shouldDisableAttack())
            && (!this.notUsingItem.isToggled() || !mc.thePlayer.isUsingItem())
            && (!this.disableCreative.isToggled() || !mc.thePlayer.capabilities.isCreativeMode)
            && mc.currentScreen == null
            && mc.inGameHasFocus
            && (!this.weaponOnly.isToggled() || Utils.holdingWeapon())) {
            this.updateAttack(System.currentTimeMillis(), Mouse.isButtonDown(0), recoveryClickRequested);
         } else {
            this.releaseAttackControl();
         }
      }
   }

   void updateAttack(long now, boolean attackHeld, boolean recoveryClickRequested) {
      int key = mc.gameSettings.keyBindAttack.getKeyCode();
      if (attackHeld) {
         this.isControllingAttack = true;
         if (this.shouldBreakBlock(now)) {
            KeyBinding.setKeyBindState(key, true);
            ((IAccessorMinecraft)mc).setLeftClickCounter(0);
            this.nextClickTime = 0L;
            return;
         }

         KeyBinding.setKeyBindState(key, false);
         int clicks = 0;
         if (this.nextClickTime == 0L) {
            if (recoveryClickRequested) {
               clicks = 1;
            }

            this.nextClickTime = now + this.nextDelay();
         } else {
            while (this.nextClickTime <= now) {
               clicks++;
               this.nextClickTime = this.nextClickTime + this.nextDelay();
            }

            if (recoveryClickRequested && clicks == 0) {
               clicks = 1;
               this.nextClickTime = now + this.nextDelay();
            }
         }

         for (int i = 0; i < clicks; i++) {
            KeyBinding.onTick(key);
            ReflectionUtils.setButton(0, true);
         }
      } else {
         this.nextClickTime = 0L;
         this.breakHoldStart = -1L;
         this.isControllingAttack = false;
         KeyBinding.setKeyBindState(key, false);
         ReflectionUtils.setButton(0, false);
      }
   }

   private boolean shouldBreakBlock(long now) {
      if (this.breakBlocks.isToggled() && mc.thePlayer.capabilities.allowEdit) {
         if (this.breakHoldStart < 0L) {
            this.breakHoldStart = now;
         }

         double minimum = Math.min(this.minimumBreakDelay.getInput(), this.maximumBreakDelay.getInput());
         double maximum = Math.max(this.minimumBreakDelay.getInput(), this.maximumBreakDelay.getInput());
         long delay = (long)(minimum + (maximum - minimum) * this.rand.nextDouble());
         if (now - this.breakHoldStart < delay) {
            return false;
         }

         if (mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == MovingObjectType.BLOCK) {
            BlockPos pos = mc.objectMouseOver.getBlockPos();
            Block block = mc.theWorld.getBlockState(pos).getBlock();
            if (block != Blocks.air && !(block instanceof BlockLiquid)) {
               return true;
            }
         }

         this.breakHoldStart = now;
         return false;
      } else {
         this.breakHoldStart = -1L;
         return false;
      }
   }

   private void releaseAttackControl() {
      if (this.isControllingAttack) {
         KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), mc.currentScreen == null && mc.inGameHasFocus && Mouse.isButtonDown(0));
         this.isControllingAttack = false;
      }

      this.nextClickTime = 0L;
      this.breakHoldStart = -1L;
   }

   private long nextDelay() {
      int target = Math.max(1, (int)this.targetCPS.getInput());
      int baseDelay = 1000 / target;
      int finalDelay;
      if (this.simulateExhaust.isToggled()) {
         int variation = this.rand.nextInt(baseDelay + 1) - baseDelay / 2;
         finalDelay = baseDelay + variation;
         if (this.rand.nextInt(100) < 15) {
            if (this.rand.nextBoolean()) {
               finalDelay = 25 + this.rand.nextInt(16);
            } else {
               finalDelay = baseDelay + 50 + this.rand.nextInt(41);
            }
         }

         if (this.rand.nextInt(100) < 8) {
            int spikeMult = 50 + this.rand.nextInt(151);
            finalDelay = finalDelay * spikeMult / 100;
         }

         if (this.rand.nextInt(100) < 10) {
            finalDelay += 10 + this.rand.nextInt(26);
         }
      } else {
         finalDelay = baseDelay + (this.rand.nextInt(21) - 10);
      }

      return Math.max(33, Math.min(180, finalDelay));
   }

   private static Slot getHoveredSlot(GuiContainer gui) {
      return gui == null ? null : ((ContainerAccess)gui).raveninjection$hoveredSlot();
   }
}
