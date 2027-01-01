package keystrokesmod.module.impl.combat;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import java.util.concurrent.ThreadLocalRandom;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorKeyBinding;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.SmoothRandom;
import keystrokesmod.utility.Utils;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

public class SprintReset extends Module {
   private static final String[] MODES = new String[]{"WTap", "Sneak", "NoStop", "ZestTap"};
   private final SliderSetting mode;
   private final SliderSetting delay;
   private final SliderSetting duration;
   private final ButtonSetting randomize;
   private final ButtonSetting waitForDamage;
   private final ButtonSetting requireWeapon;
   private final ZestTap zestTap;
   private final SmoothRandom delayRandom = new SmoothRandom();
   private final SmoothRandom durationRandom = new SmoothRandom();
   private final SmoothRandom gateRandom = new SmoothRandom();
   private KeyBinding heldKey;
   private int phase;
   private int sampleCount;
   private float timer;
   private double lastSampleTime;
   private boolean haveState;
   private int activeMode = -1;

   public SprintReset() {
      super("SprintReset", category.combat);
      this.registerSetting(this.mode = new SliderSetting("Mode", 0, MODES));
      this.registerSetting(this.delay = new SliderSetting("Delay", "ms", 200.0, 0.0, 400.0, 10.0));
      this.registerSetting(this.duration = new SliderSetting("Stop duration", "ms", 100.0, 50.0, 300.0, 10.0));
      this.registerSetting(this.randomize = new ButtonSetting("Randomize", true));
      this.registerSetting(this.waitForDamage = new ButtonSetting("Damaged", false));
      this.registerSetting(this.requireWeapon = new ButtonSetting("Holding weapon", false));
      this.zestTap = new ZestTap(this);
      this.guiUpdate();
   }

   @Override
   public void guiUpdate() {
      int input = (int)this.mode.getInput();
      boolean flag = input == 3;

      for (Setting setting : new Setting[]{this.delay, this.duration, this.randomize, this.waitForDamage, this.requireWeapon}) {
         setting.setVisible(!flag, this);
      }

      this.zestTap.visibility(flag);
      if (this.isEnabled()) {
         this.syncMode(input);
      }
   }

   @Override
   public void onSlide(SliderSetting sliderSetting) {
      if (sliderSetting == this.mode || this.zestTap.owns(sliderSetting)) {
         this.guiUpdate();
      }
   }

   @Override
   public void guiButtonToggled(ButtonSetting buttonSetting) {
      if (this.zestTap.owns(buttonSetting)) {
         this.guiUpdate();
      }
   }

   @Override
   public String getInfo() {
      return this.isZestTap() ? this.zestTap.info() : MODES[(int)this.mode.getInput()];
   }

   @Override
   public void onEnable() {
      this.activeMode = -1;
      this.reset();
      this.syncMode((int)this.mode.getInput());
   }

   @Override
   public void onDisable() {
      this.reset();
      this.zestTap.disable();
      this.activeMode = -1;
   }

   @SubscribeEvent
   public void onWorldUnload(Unload unload) {
      if (this.isZestTap()) {
         this.zestTap.onWorldUnload();
      }
   }

   @SubscribeEvent
   public void onPreUpdate(PreUpdateEvent event) {
      int input = this.syncMode((int)this.mode.getInput());
      if (input == 3) {
         this.zestTap.onPreUpdate();
      } else {
         boolean ready = Utils.nullCheck() && mc.inGameHasFocus && mc.currentScreen == null;
         if (!ready) {
            this.reset();
         } else {
            double now = SmoothRandom.now();
            if (now - this.lastSampleTime >= 0.5 && mc.thePlayer.ticksExisted == mc.thePlayer.getLastAttackerTime()) {
               this.lastSampleTime = now;
               this.haveState = true;
            }

            this.sampleCount++;
            if (mc.thePlayer.hurtTime == 10) {
               this.sampleCount = 0;
            }

            if (this.timer > 0.0F) {
               this.timer--;
               if (this.timer > 0.0F) {
                  if (this.phase == 2) {
                     this.apply(true);
                  }

                  return;
               }
            }

            if (this.phase == 2) {
               this.apply(false);
               this.phase = 0;
            } else if (this.phase == 1) {
               this.apply(true);
               this.phase = 2;
               this.haveState = false;
               float stop = (float)(this.duration.getInput() / 50.0);
               if (this.randomize.isToggled()) {
                  stop = Math.max(0.0F, stop - this.durationRandom.sample(0.0F, 1.0F, 30.0, now));
                  if (this.gateRandom.gate(0.05F, 0.1F, 30.0, now)) {
                     stop += 1.0F + ThreadLocalRandom.current().nextFloat();
                  }
               }

               this.timer += stop;
            } else {
               float wait = (float)(this.delay.getInput() / 50.0);
               if (this.randomize.isToggled()) {
                  wait += this.delayRandom.sample(0.0F, 2.0F, 5.0, now);
               }

               boolean weaponAllowed = !this.requireWeapon.isToggled() || Utils.holdingWeapon();
               if (this.haveState && (!this.waitForDamage.isToggled() || this.sampleCount == 0) && weaponAllowed) {
                  this.timer += wait;
                  this.phase = 1;
               }
            }
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void onPrePlayerInput(PrePlayerInputEvent prePlayerInputEvent) {
      if (this.isZestTap()) {
         this.zestTap.onPrePlayerInput(prePlayerInputEvent);
      }
   }

   @SubscribeEvent
   public void onSendPacket(SendPacketEvent sendPacketEvent) {
      if (this.isZestTap()) {
         this.zestTap.onSendPacket(sendPacketEvent);
      }
   }

   @SubscribeEvent
   public void onReceivePacket(ReceivePacketEvent receivePacketEvent) {
      if (this.isZestTap()) {
         this.zestTap.onReceivePacket(receivePacketEvent);
      }
   }

   public boolean suppressSprint() {
      return this.isEnabled() && this.isZestTap() && this.zestTap.suppressesSprint();
   }

   private boolean isZestTap() {
      return (int)this.mode.getInput() == 3;
   }

   private int syncMode(int index) {
      if (index == this.activeMode) {
         return index;
      }

      int activeMode2 = this.activeMode;
      this.activeMode = index;
      if (activeMode2 == 3) {
         this.zestTap.disable();
      } else if (index == 3) {
         this.reset();
         this.zestTap.enable();
      }

      return index;
   }

   private void apply(boolean active) {
      int selected = (int)this.mode.getInput();
      GameSettings keys = mc.gameSettings;
      KeyBinding key = selected == 2 ? keys.keyBindSprint : (selected == 1 ? keys.keyBindSneak : keys.keyBindForward);
      if (this.heldKey != null && this.heldKey != key) {
         restore(this.heldKey);
         this.heldKey = null;
      }

      if (selected == 2 && mc.thePlayer != null) {
         mc.thePlayer.setSprinting(!active);
      }

      if (active) {
         ((IAccessorKeyBinding)key).setPressedState(selected == 1);
         this.heldKey = key;
      } else {
         restore(key);
         this.heldKey = null;
      }
   }

   private void reset() {
      if (this.phase == 2 && mc.gameSettings != null) {
         this.apply(false);
      }

      this.phase = 0;
      this.haveState = false;
      this.timer = 0.0F;
      if (this.heldKey != null) {
         restore(this.heldKey);
         this.heldKey = null;
      }
   }

   static void restore(KeyBinding key) {
      int code = key.getKeyCode();
      boolean down = code < 0 ? Mouse.isButtonDown(code + 100) : code > 0 && code < 256 && Keyboard.isKeyDown(code);
      ((IAccessorKeyBinding)key).setPressedState(down);
   }
}
