package keystrokesmod.module.impl.movement;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import java.util.Locale;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.event.PostPlayerInputEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.lag.api.EnumLagDirection;
import keystrokesmod.mixin.interfaces.IPlayerInputState;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.combat.KillAura;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.Utils;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemAppleGold;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.client.C07PacketPlayerDigging.Action;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

public class NoSlow extends Module {
   public static SliderSetting mode;
   public static SliderSetting slowed;
   public static ButtonSetting disableBow;
   public static ButtonSetting disablePotions;
   public static ButtonSetting swordOnly;
   public static ButtonSetting vanillaSword;
   private final DescriptionSetting defaultDescription;
   private final DescriptionSetting duelDescription;
   private final SliderSetting duelReleaseOffset;
   private final SliderSetting duelRespawnTimeout;
   private final GroupSetting duelHudGroup;
   private final SliderSetting duelIndicatorStyle;
   private final SliderSetting duelReadoutUnit;
   private final SliderSetting duelColorMode;
   private final SliderSetting duelBarWidth;
   private final SliderSetting duelBarHeight;
   private final SliderSetting duelOffsetX;
   private final SliderSetting duelOffsetY;
   private final ButtonSetting duelShowIndicator;
   private final ButtonSetting duelShowStatusLabel;
   private final ButtonSetting duelShowBackground;
   private final ColorSetting duelEatColor;
   private final ColorSetting duelActiveColor;
   private final String[] NOSLOW_MODES = new String[]{"Vanilla", "Beta", "Watchdog", "Hypixel", "Hypixel Duels", "Universal"};
   private static final int UNIVERSAL = 5;
   final WatchdogPredictionNoSlow prediction;
   private int activeMode;
   public boolean noSlowing;
   private boolean setJump;
   private int duelState;
   private int duelTickCount;
   private int duelOffsetTicks;
   private int duelBlockTicks;
   private boolean duelPrevUse;
   private int duelDisplayTick;
   private int duelPrevDisplayTick;
   private int duelRedBase = 32;
   private boolean duelTimerVisible;
   private int duelCooldownTicks;
   private long duelShownAt;
   private long duelHiddenAt;
   private volatile boolean duelPendingSetback;

   public NoSlow() {
      super("NoSlow", category.movement, 0);
      this.registerSetting(this.defaultDescription = new DescriptionSetting("Default is 80% motion reduction."));
      this.registerSetting(this.duelDescription = new DescriptionSetting("Disable Backtrack while using for better reliability."));
      this.registerSetting(
         mode = new SliderSetting("Mode", 0, this.NOSLOW_MODES) {
            @Override
            public boolean setSelectedOption(String option) {
               if ("Hypixel Duel".equalsIgnoreCase(option) || "HypixelDuels".equalsIgnoreCase(option)) {
                  return super.setSelectedOption("Hypixel Duels");
               } else {
                  return !"Watchdog Prediction".equalsIgnoreCase(option) && !"WatchdogPrediction".equalsIgnoreCase(option)
                     ? super.setSelectedOption(option)
                     : super.setSelectedOption("Watchdog");
               }
            }
         }
      );
      this.registerSetting(slowed = new SliderSetting("Slow %", 80.0, 0.0, 80.0, 1.0));
      this.registerSetting(this.duelReleaseOffset = new SliderSetting("Release offset", "ms", 200.0, 50.0, 250.0, 5.0));
      this.registerSetting(this.duelRespawnTimeout = new SliderSetting("Respawn timeout", "s", 3.0, 0.0, 10.0, 0.5));
      this.registerSetting(disableBow = new ButtonSetting("Disable bow", false));
      this.registerSetting(disablePotions = new ButtonSetting("Disable potions", false));
      this.registerSetting(swordOnly = new ButtonSetting("Sword only", false));
      this.registerSetting(vanillaSword = new ButtonSetting("Vanilla sword", false));
      this.registerSetting(this.duelHudGroup = new GroupSetting("Indicator"));
      this.registerSetting(
         this.duelIndicatorStyle = new SliderSetting(this.duelHudGroup, "Style", 0, new String[]{"Modern bar", "Split bar", "Ring", "Compact"})
      );
      this.registerSetting(this.duelReadoutUnit = new SliderSetting(this.duelHudGroup, "Readout", 1, new String[]{"None", "Ticks", "Seconds", "Percent"}));
      this.registerSetting(this.duelColorMode = new SliderSetting(this.duelHudGroup, "Color mode", 0, new String[]{"Theme", "Custom"}));
      this.registerSetting(this.duelBarWidth = new SliderSetting(this.duelHudGroup, "Width", "px", 64.0, 36.0, 120.0, 2.0));
      this.registerSetting(this.duelBarHeight = new SliderSetting(this.duelHudGroup, "Height", "px", 4.0, 2.0, 10.0, 1.0));
      this.registerSetting(this.duelOffsetX = new SliderSetting(this.duelHudGroup, "X offset", "px", 0.0, -200.0, 200.0, 2.0));
      this.registerSetting(this.duelOffsetY = new SliderSetting(this.duelHudGroup, "Y offset", "px", -24.0, -200.0, 200.0, 2.0));
      this.registerSetting(this.duelShowIndicator = new ButtonSetting(this.duelHudGroup, "Show indicator", true));
      this.registerSetting(this.duelShowStatusLabel = new ButtonSetting(this.duelHudGroup, "Show status label", true));
      this.registerSetting(this.duelShowBackground = new ButtonSetting(this.duelHudGroup, "Background", true));
      this.registerSetting(this.duelEatColor = new ColorSetting(this.duelHudGroup, "Eat color", 255, 255, 255));
      this.registerSetting(this.duelActiveColor = new ColorSetting(this.duelHudGroup, "Active color", 255, 72, 72));
      this.prediction = new WatchdogPredictionNoSlow(this);
      this.guiUpdate();
   }

   @Override
   public void onDisable() {
      this.noSlowing = false;
      this.prediction.reset(true);
      this.resetDuel(true);
   }

   @Override
   public void onEnable() {
      this.activeMode = (int)mode.getInput();
      this.prediction.reset(false);
      this.resetDuel(false);
   }

   private void syncActiveMode() {
      int selected = (int)mode.getInput();
      if (this.activeMode != selected) {
         this.prediction.reset(true);
         this.resetDuel(true);
         this.activeMode = selected;
      }
   }

   private boolean predictionMode() {
      this.syncActiveMode();
      return this.activeMode == 2;
   }

   private boolean duelMode() {
      this.syncActiveMode();
      return this.activeMode == 4;
   }

   @Override
   public void guiUpdate() {
      boolean rise = mode.getInput() == 2.0;
      boolean duelSelected = mode.getInput() == 4.0;
      boolean standard = !rise && !duelSelected && mode.getInput() != 5.0;
      this.defaultDescription.setVisible(standard, this);
      this.duelDescription.setVisible(duelSelected, this);
      slowed.setVisible(standard, this);
      disableBow.setVisible(standard, this);
      disablePotions.setVisible(standard, this);
      swordOnly.setVisible(standard, this);
      vanillaSword.setVisible(standard, this);
      this.prediction.visible(this, rise);
      this.duelReleaseOffset.setVisible(duelSelected, this);
      this.duelRespawnTimeout.setVisible(duelSelected, this);
      boolean hudEnabled = duelSelected && this.duelShowIndicator.isToggled();
      int style = (int)this.duelIndicatorStyle.getInput();
      this.duelHudGroup.setVisible(duelSelected, this);
      this.duelIndicatorStyle.setVisible(hudEnabled, this);
      this.duelReadoutUnit.setVisible(hudEnabled, this);
      this.duelColorMode.setVisible(hudEnabled, this);
      this.duelBarWidth.setVisible(hudEnabled && (style == 0 || style == 1), this);
      this.duelBarHeight.setVisible(hudEnabled && (style == 0 || style == 1), this);
      this.duelOffsetX.setVisible(hudEnabled, this);
      this.duelOffsetY.setVisible(hudEnabled, this);
      this.duelShowIndicator.setVisible(duelSelected, this);
      this.duelShowStatusLabel.setVisible(hudEnabled, this);
      this.duelShowBackground.setVisible(hudEnabled && style != 2, this);
      this.duelEatColor.setVisible(hudEnabled && this.duelColorMode.getInput() == 1.0, this);
      this.duelActiveColor.setVisible(hudEnabled && this.duelColorMode.getInput() == 1.0, this);
   }

   @Override
   public void guiButtonToggled(ButtonSetting b) {
      this.guiUpdate();
   }

   @Override
   public void onSlide(SliderSetting setting) {
      this.guiUpdate();
   }

   @SubscribeEvent
   public void onPreUpdate(PreUpdateEvent e) {
      if (this.predictionMode()) {
         this.prediction.update();
      } else if (this.duelMode()) {
         this.updateDuelTimer();
      } else if (Utils.nullCheck()) {
         if (!isSwapAutoBlockActive() || !Utils.holdingSword()) {
            if (!vanillaSword.isToggled() || !Utils.holdingSword()) {
               boolean apply = getSlowed() != 0.2F;
               if (apply && mc.thePlayer.isUsingItem()) {
                  switch ((int)mode.getInput()) {
                     case 1:
                        mc.thePlayer.sendQueue.addToSendQueue(new C09PacketHeldItemChange(mc.thePlayer.inventory.currentItem % 8 + 1));
                        mc.thePlayer.sendQueue.addToSendQueue(new C09PacketHeldItemChange(mc.thePlayer.inventory.currentItem));
                        mc.thePlayer.sendQueue.addToSendQueue(new C07PacketPlayerDigging(Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
                        break;
                     case 3:
                        mc.thePlayer.sendQueue.addToSendQueue(new C07PacketPlayerDigging(Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
                        mc.thePlayer.sendQueue.addToSendQueue(new C09PacketHeldItemChange(mc.thePlayer.inventory.currentItem % 8 + 1));
                        mc.thePlayer.sendQueue.addToSendQueue(new C09PacketHeldItemChange(mc.thePlayer.inventory.currentItem));
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent
   public void onPostPlayerInput(PostPlayerInputEvent e) {
      if (this.setJump) {
         mc.thePlayer.movementInput.jump = true;
         this.setJump = false;
      }
   }

   public static float getSlowed() {
      if (Utils.nullCheck() && mc.thePlayer.getHeldItem() != null && ModuleManager.noSlow != null && ModuleManager.noSlow.isEnabled()) {
         if (mode.getInput() == 2.0) {
            return ModuleManager.noSlow.prediction.slowdown();
         } else if (mode.getInput() == 3.0) {
            return 1.0F;
         } else if (mode.getInput() == 4.0 || mode.getInput() == 5.0) {
            return 0.2F;
         } else if (swordOnly.isToggled() && !(mc.thePlayer.getHeldItem().getItem() instanceof ItemSword)) {
            return 0.2F;
         } else if (mc.thePlayer.getHeldItem().getItem() instanceof ItemBow && disableBow.isToggled()) {
            return 0.2F;
         } else {
            return mc.thePlayer.getHeldItem().getItem() instanceof ItemPotion
                  && !ItemPotion.isSplash(mc.thePlayer.getHeldItem().getItemDamage())
                  && disablePotions.isToggled()
               ? 0.2F
               : (100.0F - (float)slowed.getInput()) / 100.0F;
         }
      } else {
         return 0.2F;
      }
   }

   static boolean isSwapAutoBlockActive() {
      return ModuleManager.autoblock != null && ModuleManager.autoblock.isWatchdogMode() && ModuleManager.autoblock.isActive();
   }

   public static boolean stopsSprintWhileUsing() {
      if (Utils.nullCheck() && mc.thePlayer.getHeldItem() != null && ModuleManager.noSlow != null && ModuleManager.noSlow.isEnabled()) {
         int selected = (int)mode.getInput();
         if (selected == 4 || selected == 5) {
            return true;
         } else {
            return selected == 2 ? ModuleManager.noSlow.prediction.slowdown() == 0.2F : slowed.getInput() == 80.0;
         }
      } else {
         return true;
      }
   }

   public static void applyUniversalSprint() {
      if (Utils.nullCheck() && ModuleManager.noSlow != null && ModuleManager.noSlow.isEnabled() && mode.getInput() == 5.0) {
         if (usingOrBlocking() && mc.thePlayer.movementInput.moveForward > 0.0F && !backwardPressed()) {
            if (Utils.holdingSword()) {
               EntityLivingBase target2 = KillAura.target;
               if (ModuleManager.killAura == null
                  || !ModuleManager.killAura.isEnabled()
                  || target2 == null
                  || ModuleManager.keepSprint == null
                  || !ModuleManager.keepSprint.keepsSprint(mc.thePlayer)
                  || ModuleManager.autoblock == null
                  || RotationUtils.distanceFromEyeToClosestOnAABB(target2) > ModuleManager.autoblock.getRange()) {
                  return;
               }
            }

            mc.thePlayer.setSprinting(true);
         }
      }
   }

   private static boolean usingOrBlocking() {
      if (mc.thePlayer.isUsingItem()) {
         return true;
      } else {
         return !Utils.holdingSword()
            ? false
            : mc.gameSettings.keyBindUseItem.isKeyDown() || ModuleManager.autoblock != null && ModuleManager.autoblock.isActive();
      }
   }

   private static boolean backwardPressed() {
      return mc.thePlayer.movementInput instanceof IPlayerInputState
         ? ((IPlayerInputState)mc.thePlayer.movementInput).raveninjection$isBackwardPressed()
         : mc.gameSettings.keyBindBack.isKeyDown();
   }

   public static void applyPredictionSprint() {
      if (ModuleManager.noSlow != null && ModuleManager.noSlow.isEnabled() && mode.getInput() == 2.0) {
         ModuleManager.noSlow.prediction.sprint();
      }
   }

   @SubscribeEvent
   public void onMotion(PreMotionEvent event) {
      if (this.predictionMode()) {
         this.prediction.motion(event);
      }
   }

   @SubscribeEvent
   public void onRotations(ClientRotationEvent event) {
      if (this.predictionMode()) {
         this.prediction.rotations(event);
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onPredictionInput(PrePlayerInputEvent event) {
      if (this.predictionMode()) {
         this.prediction.input(event);
      }
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onSend(SendPacketEvent event) {
      if (mode.getInput() == 2.0 && !event.isCanceled() && this.prediction.buffer(event.getPacket(), EnumLagDirection.OUTBOUND)) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onReceive(ReceivePacketEvent event) {
      if (mode.getInput() == 4.0) {
         if (event.getPacket() instanceof S08PacketPlayerPosLook) {
            this.duelPendingSetback = true;
         }
      } else if (mode.getInput() == 2.0) {
         if (event.getPacket() instanceof S08PacketPlayerPosLook) {
            this.prediction.teleport();
         }

         if (!event.isCanceled() && this.prediction.buffer(event.getPacket(), EnumLagDirection.INBOUND)) {
            event.setCanceled(true);
         }
      }
   }

   @SubscribeEvent
   public void onEntityJoin(EntityJoinWorldEvent event) {
      if (this.duelMode() && mc.thePlayer != null && event != null && event.entity == mc.thePlayer) {
         this.resetDuel(false);
      }
   }

   @SubscribeEvent
   public void onRenderTick(RenderTickEvent event) {
      if (event.phase == io.github.raveninjection.client.event.game.TickEvent.Phase.END && this.duelMode()) {
         this.renderDuelIndicator(event.renderTickTime);
      }
   }

   @SubscribeEvent
   public void onWorldUnload(Unload event) {
      this.prediction.reset(false);
      this.resetDuel(false);
   }

   @Override
   public String getInfo() {
      return this.NOSLOW_MODES[(int)mode.getInput()];
   }

   private void resetDuel(boolean releaseUse) {
      if (releaseUse && mc.gameSettings != null) {
         this.setUsePressed(false);
      }

      if (this.duelTimerVisible) {
         this.duelHiddenAt = System.currentTimeMillis();
      }

      this.duelState = 0;
      this.duelTickCount = 0;
      this.duelPrevUse = false;
      this.duelDisplayTick = 0;
      this.duelPrevDisplayTick = 0;
      this.duelTimerVisible = false;
      this.duelCooldownTicks = 0;
      this.duelPendingSetback = false;
   }

   private boolean isUseHeld() {
      if (mc.gameSettings != null && mc.currentScreen == null && mc.inGameHasFocus) {
         int code = mc.gameSettings.keyBindUseItem.getKeyCode();
         if (code < 0) {
            return Mouse.isCreated() && Mouse.isButtonDown(code + 100);
         } else {
            return code > 0 ? Keyboard.isCreated() && Keyboard.isKeyDown(code) : Mouse.isCreated() && Mouse.isButtonDown(1);
         }
      } else {
         return false;
      }
   }

   private void setUsePressed(boolean pressed) {
      if (mc.gameSettings != null) {
         KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), pressed);
      }
   }

   private boolean holdingGoldenApple() {
      if (mc.thePlayer == null) {
         return false;
      }

      ItemStack held = mc.thePlayer.getHeldItem();
      return held != null && held.stackSize > 0 && held.getItem() instanceof ItemAppleGold;
   }

   private void updateDuelTimer() {
      if (Utils.nullCheck() && mc.gameSettings != null) {
         if (this.duelPendingSetback) {
            this.duelPendingSetback = false;
            if (this.duelTimerVisible) {
               this.duelHiddenAt = System.currentTimeMillis();
            }

            this.duelState = 0;
            this.duelTickCount = 0;
            this.duelDisplayTick = 0;
            this.duelPrevDisplayTick = 0;
            this.duelTimerVisible = false;
            this.duelPrevUse = false;
            this.duelCooldownTicks = (int)(this.duelRespawnTimeout.getInput() * 20.0);
         }

         if (this.duelCooldownTicks <= 0) {
            if (this.duelState == 0) {
               if (!this.holdingGoldenApple()) {
                  if (this.duelTimerVisible) {
                     this.duelHiddenAt = System.currentTimeMillis();
                  }

                  this.duelTickCount = 0;
                  this.duelDisplayTick = 0;
                  this.duelPrevDisplayTick = 0;
                  this.duelTimerVisible = false;
                  this.duelPrevUse = false;
                  return;
               }

               if (!this.isUseHeld() && mc.gameSettings.keyBindUseItem.isKeyDown()) {
                  this.setUsePressed(false);
               }

               boolean curUse = mc.gameSettings.keyBindUseItem.isKeyDown();
               if (!this.duelPrevUse && curUse) {
                  this.duelOffsetTicks = (int)Math.ceil(this.duelReleaseOffset.getInput() / 50.0);
                  this.duelBlockTicks = Math.max(0, 32 - this.duelOffsetTicks);
                  this.duelRedBase = 32;
                  this.duelDisplayTick = 0;
                  this.duelPrevDisplayTick = 0;
                  this.duelTimerVisible = true;
                  this.duelShownAt = System.currentTimeMillis();
               }

               if (curUse) {
                  this.duelPrevDisplayTick = this.duelDisplayTick;
                  this.duelTickCount++;
                  this.duelDisplayTick++;
                  if (this.duelTickCount >= 32 + this.duelOffsetTicks) {
                     this.setUsePressed(false);
                     this.duelTickCount = 0;
                     this.duelRedBase = this.duelDisplayTick;
                     this.duelState = 1;
                  }
               } else {
                  if (this.duelTimerVisible) {
                     this.duelHiddenAt = System.currentTimeMillis();
                  }

                  this.duelTickCount = 0;
                  this.duelDisplayTick = 0;
                  this.duelPrevDisplayTick = 0;
                  this.duelTimerVisible = false;
               }

               this.duelPrevUse = curUse;
            } else if (this.duelState == 1) {
               this.setUsePressed(false);
               this.duelPrevUse = false;
               if (!this.holdingGoldenApple()) {
                  if (this.duelTimerVisible) {
                     this.duelHiddenAt = System.currentTimeMillis();
                  }

                  this.duelState = 0;
                  this.duelTickCount = 0;
                  this.duelDisplayTick = 0;
                  this.duelPrevDisplayTick = 0;
                  this.duelTimerVisible = false;
                  return;
               }

               if (mc.gameSettings.keyBindUseItem.isKeyDown()) {
                  if (this.duelTimerVisible) {
                     this.duelHiddenAt = System.currentTimeMillis();
                  }

                  this.duelTimerVisible = false;
               }

               this.duelPrevDisplayTick = this.duelDisplayTick++;
               this.duelTickCount++;
               if (this.duelTickCount >= this.duelBlockTicks) {
                  if (this.duelTimerVisible) {
                     this.duelHiddenAt = System.currentTimeMillis();
                  }

                  this.duelState = 0;
                  this.duelTickCount = 0;
                  this.duelDisplayTick = 0;
                  this.duelPrevDisplayTick = 0;
                  this.duelTimerVisible = false;
                  if (this.holdingGoldenApple() && this.isUseHeld()) {
                     this.setUsePressed(true);
                  }
               }
            }
         } else {
            this.duelCooldownTicks--;
            if (this.duelCooldownTicks == 0) {
               if (this.holdingGoldenApple() && this.isUseHeld()) {
                  this.setUsePressed(true);
                  this.duelPrevUse = false;
               } else {
                  this.duelPrevUse = mc.gameSettings.keyBindUseItem.isKeyDown();
               }
            }
         }
      }
   }

   private void renderDuelIndicator(float partialTicks) {
      if (Utils.nullCheck() && !mc.gameSettings.showDebugInfo && mc.currentScreen == null && this.duelShowIndicator.isToggled()) {
         long now = System.currentTimeMillis();
         long age = now - (this.duelTimerVisible ? this.duelShownAt : this.duelHiddenAt);
         int alpha = (int)(245.0 * (this.duelTimerVisible ? Math.min(1.0, age / 125.0) : Math.max(0.0, 1.0 - age / 125.0)));
         if (alpha > 4) {
            float smoothTick = this.duelTimerVisible
               ? this.duelPrevDisplayTick + (this.duelDisplayTick - this.duelPrevDisplayTick) * MathHelper.clamp_float(partialTicks, 0.0F, 1.0F)
               : this.duelDisplayTick;
            boolean inRelease = this.duelState == 1 || this.duelDisplayTick >= 32 + this.duelOffsetTicks;
            float eatFill = clamp01(smoothTick / 32.0F);
            float windowTicks = Math.max(1.0F, Math.max(1, this.duelBlockTicks));
            float releaseFill = smoothTick > this.duelRedBase ? clamp01((smoothTick - this.duelRedBase) / windowTicks) : 0.0F;
            int primaryRgb = this.duelColorMode.getInput() == 0.0 ? Theme.getGradient(Theme.DEFAULT_THEME_INDEX, 0.0) & 16777215 : this.duelEatColor.getRGB();
            int accentRgb = this.duelColorMode.getInput() == 0.0 ? 16730972 : this.duelActiveColor.getRGB();
            int activeRgb = inRelease ? accentRgb : primaryRgb;
            String label = this.duelShowStatusLabel.isToggled() ? (inRelease ? "NoSlow" : "Eating") : null;
            String readout = this.formatDuelReadout(smoothTick, inRelease ? releaseFill : eatFill);
            ScaledResolution resolution = new ScaledResolution(mc);
            float cx = resolution.getScaledWidth() / 2.0F + (float)this.duelOffsetX.getInput();
            float cy = resolution.getScaledHeight() / 2.0F + (float)this.duelOffsetY.getInput();
            int style = (int)this.duelIndicatorStyle.getInput();
            boolean blend = GL11.glIsEnabled(3042);
            boolean texture = GL11.glIsEnabled(3553);
            boolean alphaTest = GL11.glIsEnabled(3008);
            boolean lineSmooth = GL11.glIsEnabled(2848);
            float lineWidth = GL11.glGetFloat(2849);
            int srcRgb = GL11.glGetInteger(32969);
            int dstRgb = GL11.glGetInteger(32968);
            int srcAlpha = GL11.glGetInteger(32971);
            int dstAlpha = GL11.glGetInteger(32970);
            GlStateManager.pushMatrix();

            try {
               GlStateManager.enableBlend();
               GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
               if (style == 0) {
                  this.renderModernBar(cx, cy, alpha, inRelease, eatFill, releaseFill, primaryRgb, accentRgb, label, readout);
               } else if (style == 1) {
                  this.renderSplitBar(cx, cy, alpha, inRelease, eatFill, releaseFill, primaryRgb, accentRgb, label, readout);
               } else if (style == 2) {
                  this.renderRing(cx, cy, alpha, inRelease ? releaseFill : eatFill, activeRgb, label, readout);
               } else {
                  this.renderCompact(cx, cy, alpha, activeRgb, label, readout);
               }
            } finally {
               GL11.glLineWidth(lineWidth);
               if (lineSmooth) {
                  GL11.glEnable(2848);
               } else {
                  GL11.glDisable(2848);
               }

               if (texture) {
                  GlStateManager.enableTexture2D();
               } else {
                  GlStateManager.disableTexture2D();
               }

               if (alphaTest) {
                  GlStateManager.enableAlpha();
               } else {
                  GlStateManager.disableAlpha();
               }

               GlStateManager.tryBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
               if (blend) {
                  GlStateManager.enableBlend();
               } else {
                  GlStateManager.disableBlend();
               }

               GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
               GlStateManager.popMatrix();
            }
         }
      }
   }

   private void renderModernBar(
      float cx, float cy, int alpha, boolean inRelease, float eatFill, float releaseFill, int primaryRgb, int accentRgb, String label, String readout
   ) {
      float w = (float)this.duelBarWidth.getInput();
      float h = (float)this.duelBarHeight.getInput();
      float padX = 6.0F;
      float padY = 4.0F;
      boolean hasText = label != null || readout != null;
      float topLineH = hasText ? mc.fontRendererObj.FONT_HEIGHT + 3.0F : 0.0F;
      float cardW = Math.max(w + padX * 2.0F, this.computeRowWidth(label, readout, 10.0F) + padX * 2.0F);
      float cardH = h + topLineH + padY * 2.0F;
      float left = cx - cardW / 2.0F;
      float top = cy - cardH / 2.0F;
      if (this.duelShowBackground.isToggled()) {
         int bgColor = Utils.mergeAlpha(856087, (int)(alpha * 0.72F));
         int borderColor = Utils.mergeAlpha(inRelease ? accentRgb : primaryRgb, (int)(alpha * 0.35F));
         RenderUtils.drawRoundedRectangle(left - 0.5F, top - 0.5F, left + cardW + 0.5F, top + cardH + 0.5F, 4.5F, borderColor);
         RenderUtils.drawRoundedRectangle(left, top, left + cardW, top + cardH, 4.0F, bgColor);
      }

      if (hasText) {
         float textY = top + padY;
         if (label != null && readout != null) {
            mc.fontRendererObj.drawStringWithShadow(label, left + padX, textY, Utils.mergeAlpha(inRelease ? accentRgb : 15987958, alpha));
            int rw = mc.fontRendererObj.getStringWidth(readout);
            mc.fontRendererObj.drawStringWithShadow(readout, left + cardW - padX - rw, textY, Utils.mergeAlpha(15067115, alpha));
         } else {
            String single = label != null ? label : readout;
            int sw = mc.fontRendererObj.getStringWidth(single);
            mc.fontRendererObj.drawStringWithShadow(single, cx - sw / 2.0F, textY, Utils.mergeAlpha(inRelease ? accentRgb : 15987958, alpha));
         }
      }

      float barLeft = cx - w / 2.0F;
      float barTop = top + padY + topLineH;
      float radius = Math.min(2.5F, h / 2.0F);
      RenderUtils.drawRoundedRectangle(barLeft, barTop, barLeft + w, barTop + h, radius, Utils.mergeAlpha(16777215, (int)(alpha * 0.16F)));
      float fill = inRelease ? releaseFill : eatFill;
      if (fill > 0.01F) {
         float fillW = Math.max(radius * 2.0F, w * fill);
         fillW = Math.min(w, fillW);
         RenderUtils.drawRoundedRectangle(barLeft, barTop, barLeft + fillW, barTop + h, radius, Utils.mergeAlpha(inRelease ? accentRgb : primaryRgb, alpha));
      }
   }

   private void renderSplitBar(
      float cx, float cy, int alpha, boolean inRelease, float eatFill, float releaseFill, int primaryRgb, int accentRgb, String label, String readout
   ) {
      float w = (float)this.duelBarWidth.getInput();
      float h = (float)this.duelBarHeight.getInput();
      float half = w / 2.0F;
      float barLeft = cx - half;
      float barTop = cy - h / 2.0F;
      if (this.duelShowBackground.isToggled()) {
         RenderUtils.drawRect(barLeft - 1.5F, barTop - 1.5F, barLeft + w + 1.5F, barTop + h + 1.5F, Utils.mergeAlpha(724500, (int)(alpha * 0.65F)));
      }

      RenderUtils.drawRect(barLeft, barTop, barLeft + half, barTop + h, Utils.mergeAlpha(primaryRgb, (int)(alpha * 0.25F)));
      RenderUtils.drawRect(barLeft + half, barTop, barLeft + w, barTop + h, Utils.mergeAlpha(accentRgb, (int)(alpha * 0.25F)));
      if (eatFill > 0.0F) {
         RenderUtils.drawRect(barLeft, barTop, barLeft + half * eatFill, barTop + h, Utils.mergeAlpha(primaryRgb, alpha));
      }

      if (releaseFill > 0.0F) {
         RenderUtils.drawRect(barLeft + half, barTop, barLeft + half + half * releaseFill, barTop + h, Utils.mergeAlpha(accentRgb, alpha));
      }

      if (label != null) {
         int lw = mc.fontRendererObj.getStringWidth(label);
         mc.fontRendererObj
            .drawStringWithShadow(
               label, cx - lw / 2.0F, barTop - mc.fontRendererObj.FONT_HEIGHT - 3.0F, Utils.mergeAlpha(inRelease ? accentRgb : primaryRgb, alpha)
            );
      }

      if (readout != null) {
         int rw = mc.fontRendererObj.getStringWidth(readout);
         mc.fontRendererObj.drawStringWithShadow(readout, cx - rw / 2.0F, barTop + h + 3.0F, Utils.mergeAlpha(inRelease ? accentRgb : 16777215, alpha));
      }
   }

   private void renderRing(float cx, float cy, int alpha, float ratio, int activeRgb, String label, String readout) {
      float radius = 11.0F;
      float thickness = 2.8F;
      float alphaFloat = alpha / 255.0F;
      RenderUtils.draw2DCircle(cx, cy, radius, 80, thickness, 0.0F, 0.0F, 0.0F, alphaFloat * 0.45F);
      if (ratio >= 0.999F) {
         float r = (activeRgb >> 16 & 0xFF) / 255.0F;
         float g = (activeRgb >> 8 & 0xFF) / 255.0F;
         float b = (activeRgb & 0xFF) / 255.0F;
         RenderUtils.draw2DCircle(cx, cy, radius, 80, thickness, r, g, b, alphaFloat);
      } else if (ratio > 0.005F) {
         float start = 90.0F;
         float end = start + ratio * 360.0F + 0.5F;
         RenderUtils.draw2DCircleArc(cx, cy, radius, start, end, thickness, Utils.mergeAlpha(activeRgb, alpha));
      }

      if (readout != null) {
         int rw = mc.fontRendererObj.getStringWidth(readout);
         mc.fontRendererObj.drawStringWithShadow(readout, cx - rw / 2.0F, cy - mc.fontRendererObj.FONT_HEIGHT / 2.0F + 0.5F, Utils.mergeAlpha(16777215, alpha));
      }

      if (label != null) {
         int lw = mc.fontRendererObj.getStringWidth(label);
         mc.fontRendererObj.drawStringWithShadow(label, cx - lw / 2.0F, cy + radius + 4.0F, Utils.mergeAlpha(activeRgb, alpha));
      }
   }

   private void renderCompact(float cx, float cy, int alpha, int activeRgb, String label, String readout) {
      String combined;
      if (label != null && readout != null) {
         combined = label + " · " + readout;
      } else if (label != null) {
         combined = label;
      } else {
         if (readout == null) {
            return;
         }

         combined = readout;
      }

      int w = mc.fontRendererObj.getStringWidth(combined);
      int h = mc.fontRendererObj.FONT_HEIGHT;
      float padX = 5.0F;
      float padY = 2.5F;
      float left = cx - w / 2.0F - padX;
      float top = cy - h / 2.0F - padY;
      if (this.duelShowBackground.isToggled()) {
         RenderUtils.drawRoundedRectangle(left, top, left + w + padX * 2.0F, top + h + padY * 2.0F, 3.0F, Utils.mergeAlpha(856087, (int)(alpha * 0.72F)));
      }

      mc.fontRendererObj.drawStringWithShadow(combined, cx - w / 2.0F, cy - h / 2.0F, Utils.mergeAlpha(activeRgb, alpha));
   }

   private float computeRowWidth(String label, String readout, float gap) {
      if (label != null && readout != null) {
         return mc.fontRendererObj.getStringWidth(label) + gap + mc.fontRendererObj.getStringWidth(readout);
      } else if (label != null) {
         return mc.fontRendererObj.getStringWidth(label);
      } else {
         return readout != null ? mc.fontRendererObj.getStringWidth(readout) : 0.0F;
      }
   }

   private String formatDuelReadout(float smoothTick, float progressRatio) {
      int unit = (int)this.duelReadoutUnit.getInput();
      if (unit == 1) {
         return this.duelDisplayTick + "t";
      } else if (unit == 2) {
         return String.format(Locale.US, "%.2fs", smoothTick / 20.0F);
      } else {
         return unit == 3 ? Math.round(progressRatio * 100.0F) + "%" : null;
      }
   }

   private static float clamp01(float value) {
      return value < 0.0F ? 0.0F : Math.min(1.0F, value);
   }
}
