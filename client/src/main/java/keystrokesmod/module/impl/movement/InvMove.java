package keystrokesmod.module.impl.movement;

import com.google.gson.JsonObject;
import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import java.util.concurrent.ConcurrentLinkedQueue;
import keystrokesmod.clickgui.ClickGui;
import keystrokesmod.event.JumpEvent;
import keystrokesmod.event.PreMovementPacketEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.client.Settings;
import keystrokesmod.module.impl.movement.invmove.WatchdogBlinkless;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.PacketUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C0DPacketCloseWindow;
import net.minecraft.network.play.client.C0EPacketClickWindow;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.network.play.client.C16PacketClientStatus.EnumState;
import org.lwjgl.input.Keyboard;

public class InvMove extends Module {
   private static final int MODE_NORMAL = 0;
   private static final int MODE_WATCHDOG_A = 1;
   private static final int MODE_WATCHDOG_B = 2;
   private static final int INVENTORY_MODE_LEGIT = 1;
   private static final int INVENTORY_MODE_BLINK = 2;
   private static final int INVENTORY_MODE_CLOSE = 3;
   private static final double LEGACY_SLOW_DELAY_MS = 250.0;
   private static final double TICK_DURATION_MS = 50.0;
   public SliderSetting mode;
   private SliderSetting stopDelay;
   public SliderSetting inventory;
   private SliderSetting interactDelay;
   private SliderSetting chestAndOthers;
   private SliderSetting motion;
   private final ButtonSetting watchdogScreenCheck;
   private final ButtonSetting watchdogChests;
   private final ButtonSetting watchdogInventory;
   private final ButtonSetting watchdogClickGui;
   private final ButtonSetting watchdogOverrideSneak;
   private ButtonSetting delayOpenPacket;
   private ButtonSetting modifyMotionPost;
   private ButtonSetting slowWhenNecessary;
   private ButtonSetting allowJumping;
   private ButtonSetting allowSneak;
   private ButtonSetting allowMidair;
   private ButtonSetting allowRotating;
   private ButtonSetting allowSprinting;
   private final WatchdogBlinkless watchdog = new WatchdogBlinkless();
   private int previousMode;
   private final Setting[] sharedStandardSettings;
   private final Setting[] normalOnlySettings;
   private final Setting[] watchdogASettings;
   public int ticks;
   public boolean setMotion;
   private int clickStopTicks;
   private int movementReleaseTicks;
   private int legitCloseReleaseTicks;
   private boolean legitInventorySession;
   private boolean restoreMovementAfterLegitClose;
   private boolean restoreRestrictedInput;
   private boolean inventoryInputActive;
   private boolean inventorySneak;
   private C16PacketClientStatus delayedOpenPacket;
   private Packet legitClosePacket;
   private final ConcurrentLinkedQueue<Packet> blinkedPackets = new ConcurrentLinkedQueue<>();
   private final ConcurrentLinkedQueue<Packet> legitPackets = new ConcurrentLinkedQueue<>();
   private final String[] MODES = new String[]{"Normal", "Watchdog A", "Watchdog B"};
   private final String[] INVENTORY_MODES = new String[]{"Vanilla", "Legit", "Blink", "Close"};
   private final String[] CHEST_AND_OTHER_MODES = new String[]{"Vanilla", "Blink"};

   public InvMove() {
      super("InvMove", category.movement);
      this.registerSetting(
         this.mode = new SliderSetting("Mode", 0, this.MODES) {
            @Override
            public boolean setSelectedOption(String option) {
               if ("Watchdog Blinkless".equalsIgnoreCase(option)) {
                  option = "Watchdog A";
               } else if ("Hypixel".equalsIgnoreCase(option)
                  || "Hypixel C".equalsIgnoreCase(option)
                  || "HypixelC".equalsIgnoreCase(option)
                  || "WatchdogB".equalsIgnoreCase(option)) {
                  option = "Watchdog B";
               }

               return super.setSelectedOption(option);
            }
         }
      );
      this.registerSetting(this.stopDelay = new SliderSetting("Click delay", 10.0, 0.0, 20.0, 1.0));
      this.registerSetting(
         this.inventory = new SliderSetting("Inventory", true, 0, this.INVENTORY_MODES) {
            @Override
            public void loadProfile(JsonObject data) {
               if (data.has(this.getProfileKey()) && data.get(this.getProfileKey()).isJsonPrimitive()) {
                  if (data.getAsJsonPrimitive(this.getProfileKey()).isString()
                     && "Legit (Slow)".equalsIgnoreCase(data.getAsJsonPrimitive(this.getProfileKey()).getAsString())) {
                     this.setValue(1.0);
                     InvMove.this.interactDelay.setValue(250.0);
                     return;
                  }

                  if (data.getAsJsonPrimitive(this.getProfileKey()).isNumber()) {
                     int legacyMode = data.getAsJsonPrimitive(this.getProfileKey()).getAsInt();
                     if (legacyMode == 2) {
                        this.setValue(1.0);
                        InvMove.this.interactDelay.setValue(250.0);
                        return;
                     }

                     if (legacyMode >= 3) {
                        this.setValue(legacyMode - 1);
                        return;
                     }
                  }
               }

               super.loadProfile(data);
            }
         }
      );
      this.registerSetting(this.interactDelay = new SliderSetting("Interact delay", "ms", 50.0, 50.0, 1000.0, 50.0));
      this.registerSetting(this.chestAndOthers = new SliderSetting("Chest & others", true, 0, this.CHEST_AND_OTHER_MODES));
      this.registerSetting(this.motion = new SliderSetting("Motion", "x", 1.0, 0.05, 1.0, 0.01));
      this.registerSetting(this.watchdogScreenCheck = new ButtonSetting("Screen check", true));
      this.registerSetting(this.watchdogChests = new ButtonSetting("Allow chest", true));
      this.registerSetting(this.watchdogInventory = new ButtonSetting("Allow inventory", true));
      this.registerSetting(this.watchdogClickGui = new ButtonSetting("Allow ClickGUI", true));
      this.registerSetting(this.watchdogOverrideSneak = new ButtonSetting("Override sneak", true));
      this.registerSetting(this.delayOpenPacket = new ButtonSetting("Delay open packet", false));
      this.registerSetting(this.modifyMotionPost = new ButtonSetting("Modify motion after click", false));
      this.registerSetting(this.slowWhenNecessary = new ButtonSetting("Slow motion when necessary", false));
      this.registerSetting(this.allowJumping = new ButtonSetting("Allow jumping", true));
      this.registerSetting(this.allowSneak = new ButtonSetting("Allow sneak", true));
      this.registerSetting(this.allowMidair = new ButtonSetting("Allow midair", true));
      this.registerSetting(this.allowRotating = new ButtonSetting("Allow rotating", true));
      this.registerSetting(this.allowSprinting = new ButtonSetting("Allow sprinting", true));
      this.sharedStandardSettings = new Setting[]{
         this.inventory, this.chestAndOthers, this.allowJumping, this.allowSneak, this.allowMidair, this.allowRotating, this.allowSprinting
      };
      this.normalOnlySettings = new Setting[]{this.motion, this.modifyMotionPost, this.slowWhenNecessary};
      this.watchdogASettings = new Setting[]{
         this.watchdogScreenCheck, this.watchdogChests, this.watchdogInventory, this.watchdogClickGui, this.watchdogOverrideSneak
      };
      this.guiUpdate();
   }

   @Override
   public void guiUpdate() {
      boolean input = this.mode.getInput() == 0.0;
      boolean flag = this.isWatchdogAMode();
      boolean flag2 = this.isWatchdogBMode();
      boolean normal = input || flag2;
      this.stopDelay.setVisible(flag2, this);

      for (Setting setting : this.sharedStandardSettings) {
         setting.setVisible(normal, this);
      }

      this.interactDelay.setVisible(normal && this.inventory.getInput() == 1.0, this);
      this.delayOpenPacket.setVisible(normal && this.inventory.getInput() == 1.0, this);

      for (Setting setting : this.normalOnlySettings) {
         setting.setVisible(input, this);
      }

      for (Setting setting2 : this.watchdogASettings) {
         setting2.setVisible(flag, this);
      }
   }

   @Override
   public void onSlide(SliderSetting sliderSetting) {
      if (sliderSetting == this.mode) {
         this.syncMode();
         this.guiUpdate();
      } else if (sliderSetting == this.inventory) {
         this.guiUpdate();
      }
   }

   @Override
   public String getInfo() {
      if (this.isWatchdogAMode()) {
         return "Watchdog A";
      }

      if (this.isWatchdogBMode()) {
         return "Watchdog B";
      }

      int input = (int)this.inventory.getInput();
      return input >= 0 && input < this.INVENTORY_MODES.length ? this.INVENTORY_MODES[input] : "";
   }

   @Override
   public void onDisable() {
      this.watchdog.disable();
      this.reset();
      this.releasePackets();
      this.releaseLegitPackets();
      this.releaseLegitClosePacket();
      this.releaseDelayedOpenPacket();
      if (this.restoreMovementAfterLegitClose && mc.currentScreen == null) {
         this.restoreMovementKeys();
      }

      this.legitInventorySession = false;
      this.restoreMovementAfterLegitClose = false;
      this.inventoryInputActive = false;
      this.inventorySneak = false;
   }

   @SubscribeEvent
   public void onWorldUnload(Unload unload) {
      if (unload.world == mc.theWorld) {
         this.watchdog.disable();
         this.reset();
         this.blinkedPackets.clear();
         this.legitPackets.clear();
         this.delayedOpenPacket = null;
         this.legitClosePacket = null;
         this.legitCloseReleaseTicks = 0;
         this.legitInventorySession = false;
         this.restoreMovementAfterLegitClose = false;
         this.restoreRestrictedInput = false;
         this.inventoryInputActive = false;
         this.inventorySneak = false;
      }
   }

   @SubscribeEvent
   public void onPreUpdate(PreUpdateEvent e) {
      this.syncMode();
      if (Utils.nullCheck()) {
         if (this.isWatchdogAMode()) {
            this.watchdog.tick(this.watchdogInventory.isToggled(), this.watchdogScreen(), this.watchdogOverrideSneak.isToggled());
         } else {
            if (this.delayedOpenPacket != null && !this.shouldDelayOpenPacket()) {
               this.releaseDelayedOpenPacket();
            }

            if (this.isLegitInventoryMode() && mc.currentScreen instanceof GuiInventory) {
               this.legitInventorySession = true;
            } else if (this.legitClosePacket == null && this.legitPackets.isEmpty()) {
               this.legitInventorySession = false;
            }

            if (this.legitClosePacket != null) {
               if (this.legitCloseReleaseTicks <= 0 && this.movementReleaseTicks <= 0) {
                  this.releaseCloseActionKeys();
               } else {
                  this.releaseMovementKeys();
               }
            }

            if (this.restoreMovementAfterLegitClose && mc.currentScreen == null && this.movementReleaseTicks > 0) {
               this.ticks = 0;
               this.setMotion = false;
               this.releaseMovementKeys();
               this.movementReleaseTicks--;
            } else {
               if (this.restoreMovementAfterLegitClose && mc.currentScreen == null && this.legitClosePacket == null) {
                  this.restoreMovementAfterLegitClose = false;
                  this.restoreMovementKeys();
               }

               if (!this.guiCheck()) {
                  this.inventoryInputActive = false;
                  this.inventorySneak = false;
                  if (this.restoreRestrictedInput && mc.currentScreen == null) {
                     this.restoreMovementKeys();
                     this.restoreRestrictedInput = false;
                  }

                  this.reset();
               } else {
                  if (!(mc.currentScreen instanceof ClickGui)) {
                     if (this.isWatchdogBMode()) {
                        this.ticks = 0;
                        this.setMotion = false;
                     } else {
                        if (this.setMotion && ++this.ticks == 10) {
                           this.ticks = 0;
                           this.setMotion = false;
                        }

                        if (this.setMotion && !this.isSneakRequested() && (this.motion.getInput() != 1.0 || this.slowWhenNecessary.isToggled())) {
                           int speedAmplifier = Utils.getSpeedAmplifier();
                           double slowedMotion = 0.65;
                           switch (speedAmplifier) {
                              case 1:
                                 slowedMotion = 0.615;
                                 break;
                              case 2:
                                 slowedMotion = 0.3;
                           }

                           Utils.setSpeed(Utils.getHorizontalSpeed() * (this.slowWhenNecessary.isToggled() ? slowedMotion : this.motion.getInput()));
                        }
                     }
                  } else {
                     this.reset();
                  }

                  boolean releaseMovement = this.shouldReleaseMovement();
                  if (releaseMovement) {
                     this.releaseMovementKeys();
                     if (this.movementReleaseTicks > 0) {
                        this.movementReleaseTicks--;
                     }

                     if (this.clickStopTicks > 0) {
                        this.clickStopTicks--;
                     }
                  } else {
                     this.restoreMovementKeys();
                  }

                  boolean applyAllowSettings = this.shouldApplyAllowSettings();
                  this.restoreRestrictedInput = applyAllowSettings && (!this.allowSneak.isToggled() || !this.allowMidair.isToggled() && !mc.thePlayer.onGround);
                  boolean sneakRequested = this.isSneakRequested();
                  boolean sprintingAllowed = !applyAllowSettings || this.allowSprinting.isToggled();
                  boolean foodLvlMet = mc.thePlayer.getFoodStats().getFoodLevel() > 6.0F || mc.thePlayer.capabilities.allowFlying;
                  boolean flag = ModuleManager.sprint != null && ModuleManager.sprint.isEnabled();
                  if (!releaseMovement
                     && !sneakRequested
                     && (Utils.isBindDown(mc.gameSettings.keyBindSprint) || flag)
                     && mc.thePlayer.movementInput.moveForward >= 0.8F
                     && foodLvlMet
                     && !mc.thePlayer.isSprinting()
                     && sprintingAllowed) {
                     mc.thePlayer.setSprinting(true);
                  }

                  if (releaseMovement || sneakRequested || !sprintingAllowed) {
                     mc.thePlayer.setSprinting(false);
                  }

                  if (!applyAllowSettings || this.allowRotating.isToggled()) {
                     if (Keyboard.isKeyDown(208) && mc.thePlayer.rotationPitch < 90.0F) {
                        mc.thePlayer.rotationPitch += 6.0F;
                     }

                     if (Keyboard.isKeyDown(200) && mc.thePlayer.rotationPitch > -90.0F) {
                        mc.thePlayer.rotationPitch -= 6.0F;
                     }

                     if (Keyboard.isKeyDown(205)) {
                        mc.thePlayer.rotationYaw += 6.0F;
                     }

                     if (Keyboard.isKeyDown(203)) {
                        mc.thePlayer.rotationYaw -= 6.0F;
                     }
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent
   public void onJump(JumpEvent e) {
      if (!this.isWatchdogAMode()) {
         if (e.entity == mc.thePlayer
            && this.shouldApplyAllowSettings()
            && !this.allowJumping.isToggled()
            && mc.currentScreen != null
            && !(mc.currentScreen instanceof ClickGui)) {
            e.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onPrePlayerInput(PrePlayerInputEvent e) {
      this.syncMode();
      if (Utils.nullCheck()) {
         if (this.isWatchdogAMode()) {
            this.watchdog.input(this.watchdogInventory.isToggled(), this.watchdogScreen(), this.watchdogOverrideSneak.isToggled(), e);
         } else if (!this.guiCheck()) {
            this.inventoryInputActive = false;
            this.inventorySneak = false;
         } else {
            boolean applyAllowSettings = this.shouldApplyAllowSettings();
            boolean sneak = (!applyAllowSettings || this.allowSneak.isToggled()) && e.isSneak();
            if (applyAllowSettings && !this.allowMidair.isToggled() && !mc.thePlayer.onGround) {
               e.setForward(0.0F);
               e.setStrafe(0.0F);
               e.setJump(false);
               sneak = false;
            }

            e.setSneak(sneak);
            if (sneak) {
               e.setSneakSlowDownMultiplier(0.3);
               mc.thePlayer.setSprinting(false);
            }

            if (this.inventoryInputActive && sneak != this.inventorySneak) {
               e.setForward(0.0F);
               e.setStrafe(0.0F);
               e.setJump(false);
            }

            if (this.shouldReleaseMovement() || sneak || applyAllowSettings && !this.allowSprinting.isToggled()) {
               e.setSprintPressed(false);
            }

            this.inventoryInputActive = true;
            this.inventorySneak = sneak;
         }
      }
   }

   @SubscribeEvent
   public void onPreMovementPacket(PreMovementPacketEvent e) {
      if (!this.isWatchdogAMode()) {
         this.releaseLegitPackets();
         boolean releasedClose = false;
         if (this.legitClosePacket != null) {
            if (this.legitCloseReleaseTicks > 0) {
               this.legitCloseReleaseTicks--;
            } else {
               releasedClose = this.releaseLegitClosePacket();
            }
         }

         if (releasedClose && this.restoreMovementAfterLegitClose && this.movementReleaseTicks <= 0) {
            this.restoreMovementAfterLegitClose = false;
            if (mc.currentScreen == null) {
               this.restoreMovementKeys();
            }
         }
      }
   }

   @SubscribeEvent
   public void onSendPacket(SendPacketEvent e) {
      this.syncMode();
      if (this.isWatchdogAMode()) {
         this.watchdog.send(this.watchdogInventory.isToggled(), e);
      } else {
         if (e.getPacket() instanceof C16PacketClientStatus) {
            C16PacketClientStatus packet = (C16PacketClientStatus)e.getPacket();
            if (this.shouldDelayOpenPacket() && packet.getStatus() == EnumState.OPEN_INVENTORY_ACHIEVEMENT) {
               this.delayedOpenPacket = packet;
               e.setCanceled(true);
            }
         } else if (e.getPacket() instanceof C0EPacketClickWindow) {
            if (this.isWatchdogBMode() && this.stopDelay.getInput() > 0.0) {
               this.clickStopTicks = (int)this.stopDelay.getInput();
               this.releaseMovementKeys();
            }

            boolean inventoryManagerClick = ModuleManager.inventory != null && ModuleManager.inventory.isSendingInventoryClick();
            if (this.isLegitInventoryMode() && mc.currentScreen instanceof GuiInventory) {
               this.legitInventorySession = true;
               this.movementReleaseTicks = Math.max(this.movementReleaseTicks, this.getMovementReleaseTicks());
               this.releaseMovementKeys();
               this.legitPackets.add(e.getPacket());
               e.setCanceled(true);
               this.releaseDelayedOpenPacket();
            }

            if (!this.isWatchdogBMode() && (this.modifyMotionPost.isToggled() || this.slowWhenNecessary.isToggled() && !this.canBlink())) {
               this.setMotion = true;
               this.ticks = 0;
            }

            if (!inventoryManagerClick && this.canBlink()) {
               this.blinkedPackets.add(e.getPacket());
               e.setCanceled(true);
            }
         } else if (e.getPacket() instanceof C0DPacketCloseWindow) {
            if (this.delayedOpenPacket != null && this.shouldDelayOpenPacket() && mc.currentScreen instanceof GuiInventory) {
               this.delayedOpenPacket = null;
               this.legitInventorySession = false;
               e.setCanceled(true);
               return;
            }

            if (this.delayedOpenPacket != null) {
               this.releaseDelayedOpenPacket();
            }

            boolean pendingLegitClick = !this.legitPackets.isEmpty();
            boolean legitInventoryClose = this.isLegitInventoryMode() && (mc.currentScreen instanceof GuiInventory || this.legitInventorySession);
            if (!legitInventoryClose && !pendingLegitClick && this.legitClosePacket == null) {
               this.legitInventorySession = false;
               if (this.canBlink()) {
                  if (this.inventory.getInput() == 3.0) {
                     PacketUtils.sendPacketNoEvent(new C16PacketClientStatus(EnumState.OPEN_INVENTORY_ACHIEVEMENT));
                  }

                  this.releasePackets();
               }
            } else {
               boolean activeMovementRelease = this.movementReleaseTicks > 0;
               if (!pendingLegitClick && !activeMovementRelease) {
                  this.releaseCloseActionKeys();
               } else {
                  if (pendingLegitClick) {
                     this.movementReleaseTicks = Math.max(this.movementReleaseTicks, this.getMovementReleaseTicks());
                  }

                  this.releaseMovementKeys();
               }

               this.restoreMovementAfterLegitClose = true;
               if (this.legitClosePacket == null) {
                  this.legitClosePacket = e.getPacket();
                  this.legitCloseReleaseTicks = pendingLegitClick ? 1 : 0;
               }

               e.setCanceled(true);
            }
         }
      }
   }

   private boolean isWatchdogAMode() {
      return this.mode.getInput() == 1.0;
   }

   private boolean isWatchdogBMode() {
      return this.mode.getInput() == 2.0;
   }

   private void reset() {
      this.ticks = 0;
      this.setMotion = false;
      this.movementReleaseTicks = 0;
      this.clickStopTicks = 0;
   }

   private void syncMode() {
      int selected = (int)this.mode.getInput();
      if (selected != this.previousMode) {
         this.onDisable();
         this.previousMode = selected;
      }
   }

   private boolean watchdogScreen() {
      if (mc.currentScreen == null || mc.currentScreen instanceof GuiChat) {
         return false;
      } else if (mc.currentScreen instanceof ClickGui) {
         return this.watchdogClickGui.isToggled();
      } else if (!this.watchdogScreenCheck.isToggled()) {
         return true;
      } else {
         return mc.currentScreen instanceof GuiInventory
            ? this.watchdogInventory.isToggled()
            : mc.currentScreen instanceof GuiContainer && this.watchdogChests.isToggled();
      }
   }

   public boolean suppressWatchdogSprint() {
      if (!this.isEnabled()) {
         return false;
      } else if (this.isWatchdogAMode()) {
         return this.watchdog.suppressSprint();
      } else {
         return Utils.nullCheck() && this.guiCheck()
            ? this.shouldReleaseMovement() || this.isSneakRequested() || this.shouldApplyAllowSettings() && !this.allowSprinting.isToggled()
            : false;
      }
   }

   public boolean isWatchdogBlinkless() {
      return this.isEnabled() && this.isWatchdogAMode();
   }

   private boolean guiCheck() {
      if (mc.currentScreen != null && Utils.nullCheck()) {
         if (Settings.inInventory()) {
            if (this.inventory.getInput() == -1.0) {
               return false;
            }
         } else if (this.chestAndOthers.getInput() == -1.0 && !(mc.currentScreen instanceof ClickGui) || mc.currentScreen instanceof GuiChat) {
            return false;
         }

         return true;
      } else {
         return false;
      }
   }

   private boolean canBlink() {
      if (mc.currentScreen == null && this.inventory.getInput() != 3.0) {
         return false;
      } else {
         return (!(mc.currentScreen instanceof GuiInventory) || this.inventory.getInput() != 2.0)
               && (this.inventory.getInput() != 3.0 || mc.currentScreen != null)
            ? this.chestAndOthers.getInput() == 1.0 && !(mc.currentScreen instanceof ClickGui) && !(mc.currentScreen instanceof GuiChat)
            : true;
      }
   }

   private boolean isLegitInventoryMode() {
      return this.inventory.getInput() == 1.0;
   }

   private boolean shouldDelayOpenPacket() {
      return this.isLegitInventoryMode() && this.delayOpenPacket.isToggled();
   }

   private boolean shouldApplyAllowSettings() {
      return !(mc.currentScreen instanceof GuiInventory) || !this.shouldDelayOpenPacket() || this.delayedOpenPacket == null;
   }

   private int getMovementReleaseTicks() {
      return (int)(this.interactDelay.getInput() / 50.0);
   }

   public boolean isCloseInventoryMode() {
      return !this.isWatchdogAMode() && this.inventory.getInput() == 3.0;
   }

   private boolean shouldReleaseMovement() {
      return this.shouldApplyAllowSettings() && !this.allowMidair.isToggled() && !mc.thePlayer.onGround
         || this.isWatchdogBMode() && this.clickStopTicks > 0
         || mc.currentScreen instanceof GuiInventory
            && this.isLegitInventoryMode()
            && (this.movementReleaseTicks > 0 || mc.thePlayer.inventory.getItemStack() != null);
   }

   private boolean isSneakRequested() {
      return (!this.shouldApplyAllowSettings() || this.allowSneak.isToggled())
         && (Utils.isBindDown(mc.gameSettings.keyBindSneak) || mc.thePlayer.movementInput.sneak);
   }

   private void restoreMovementKeys() {
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), Utils.isBindDown(mc.gameSettings.keyBindForward));
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindBack.getKeyCode(), Utils.isBindDown(mc.gameSettings.keyBindBack));
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindRight.getKeyCode(), Utils.isBindDown(mc.gameSettings.keyBindRight));
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindLeft.getKeyCode(), Utils.isBindDown(mc.gameSettings.keyBindLeft));
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(), Utils.jumpDown());
      boolean applyAllowSettings = this.shouldApplyAllowSettings();
      boolean sneak = (mc.currentScreen == null || !applyAllowSettings || this.allowSneak.isToggled()) && Utils.isBindDown(mc.gameSettings.keyBindSneak);
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), sneak);
      boolean sprint = (mc.currentScreen == null || !applyAllowSettings || this.allowSprinting.isToggled() && !sneak)
         && Utils.isBindDown(mc.gameSettings.keyBindSprint);
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindSprint.getKeyCode(), sprint);
   }

   private void releaseMovementKeys() {
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), false);
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindBack.getKeyCode(), false);
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindRight.getKeyCode(), false);
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindLeft.getKeyCode(), false);
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(), false);
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), false);
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindSprint.getKeyCode(), false);
      if (mc.thePlayer != null && mc.thePlayer.movementInput != null) {
         mc.thePlayer.movementInput.moveForward = 0.0F;
         mc.thePlayer.movementInput.moveStrafe = 0.0F;
         mc.thePlayer.movementInput.jump = false;
         mc.thePlayer.movementInput.sneak = false;
         mc.thePlayer.setSprinting(false);
      }
   }

   private void releaseCloseActionKeys() {
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), Utils.isBindDown(mc.gameSettings.keyBindForward));
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindBack.getKeyCode(), Utils.isBindDown(mc.gameSettings.keyBindBack));
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindRight.getKeyCode(), Utils.isBindDown(mc.gameSettings.keyBindRight));
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindLeft.getKeyCode(), Utils.isBindDown(mc.gameSettings.keyBindLeft));
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(), Utils.jumpDown());
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), false);
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindSprint.getKeyCode(), false);
      if (mc.thePlayer != null && mc.thePlayer.movementInput != null) {
         mc.thePlayer.movementInput.sneak = false;
         mc.thePlayer.setSprinting(false);
      }
   }

   private void releasePackets() {
      boolean netHandler = mc.getNetHandler() != null && mc.getNetHandler().getNetworkManager().isChannelOpen();

      Packet packet;
      while ((packet = this.blinkedPackets.poll()) != null) {
         if (netHandler) {
            PacketUtils.sendPacketNoEvent(packet);
         }
      }
   }

   private void releaseLegitPackets() {
      boolean netHandler = mc.getNetHandler() != null && mc.getNetHandler().getNetworkManager().isChannelOpen();

      Packet packet;
      while ((packet = this.legitPackets.poll()) != null) {
         if (netHandler) {
            PacketUtils.sendPacketNoEvent(packet);
         }
      }
   }

   private void releaseDelayedOpenPacket() {
      C16PacketClientStatus packet = this.delayedOpenPacket;
      if (packet != null) {
         this.delayedOpenPacket = null;
         if (mc.getNetHandler() != null && mc.getNetHandler().getNetworkManager().isChannelOpen()) {
            PacketUtils.sendPacketNoEvent(packet);
         }
      }
   }

   private boolean releaseLegitClosePacket() {
      Packet packet = this.legitClosePacket;
      if (packet == null) {
         return false;
      }

      this.legitClosePacket = null;
      this.legitCloseReleaseTicks = 0;
      this.legitInventorySession = false;
      if (mc.getNetHandler() != null && mc.getNetHandler().getNetworkManager().isChannelOpen()) {
         PacketUtils.sendPacketNoEvent(packet);
      }

      return true;
   }
}
