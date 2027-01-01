package keystrokesmod.module.impl.combat;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.GuiOpenEvent;
import io.github.raveninjection.client.event.game.TickEvent.ClientTickEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import io.github.raveninjection.client.runtime.ArcadicClickTiming;
import keystrokesmod.event.PrePlayerInteractEvent;
import keystrokesmod.event.RunGameLoopEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorKeyBinding;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.player.AutoLadder;
import keystrokesmod.module.impl.player.Scaffold;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ItemListSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.world.World;
import org.lwjgl.opengl.Display;

public final class RightClicker extends Module {
   public final SliderSetting minimumCps;
   public final SliderSetting maximumCps;
   public final SliderSetting startDelay;
   public final SliderSetting randomization;
   public final ButtonSetting holdToClick;
   public final ButtonSetting jitter;
   public final ButtonSetting useItemWhitelist;
   public final ItemListSetting itemWhitelist;
   private final ArcadicClickTiming timing = new ArcadicClickTiming();
   private long activationAt;
   private long nextPressAt;
   private long releaseAt;
   private boolean activated;
   private boolean controlling;
   private boolean pressed;
   private KeyBinding controlledKey;
   private World activeWorld;
   private EntityPlayerSP activePlayer;
   private double horizontalJitter;
   private double verticalJitter;
   private double jitterSteps;
   private double remainingJitterSteps;
   private float pendingYaw;
   private float pendingPitch;

   public RightClicker() {
      super("RightClicker", category.combat);
      this.registerSetting(this.holdToClick = new ButtonSetting("Hold to click", true));
      this.registerSetting(this.minimumCps = new SliderSetting("Minimum CPS", 7.0, 1.0, 20.0, 1.0));
      this.registerSetting(this.maximumCps = new SliderSetting("Maximum CPS", 13.0, 1.0, 20.0, 1.0));
      this.registerSetting(this.startDelay = new SliderSetting("Start Delay", "ms", 0.0, 0.0, 1000.0, 1.0));
      this.registerSetting(this.randomization = new SliderSetting("Randomization", 2, new String[]{"Normal", "Extra", "Extra+"}));
      this.registerSetting(this.jitter = new ButtonSetting("Jitter", false));
      this.registerSetting(this.useItemWhitelist = new ButtonSetting("Use item whitelist", false));
      this.registerSetting(this.itemWhitelist = new ItemListSetting("Item whitelist"));
      this.itemWhitelist.addItem("@category:block");
      this.closetModule = this.liteModule = true;
   }

   @Override
   public String getInfo() {
      int minimum = (int)Math.min(this.minimumCps.getInput(), this.maximumCps.getInput());
      int maximum = (int)Math.max(this.minimumCps.getInput(), this.maximumCps.getInput());
      return (minimum == maximum ? Integer.toString(minimum) : minimum + "-" + maximum) + "cps";
   }

   @Override
   public void guiUpdate() {
      this.itemWhitelist.setVisible(this.useItemWhitelist.isToggled(), this);
   }

   @Override
   public void onSlide(SliderSetting setting) {
      if (!(this.minimumCps.getInput() <= this.maximumCps.getInput())) {
         if (setting == this.minimumCps) {
            this.maximumCps.setValue(this.minimumCps.getInput());
         } else if (setting == this.maximumCps) {
            this.minimumCps.setValue(this.maximumCps.getInput());
         }
      }
   }

   @Override
   public void onEnable() {
      this.reset(false);
   }

   @Override
   public void onDisable() {
      this.reset(this.gameActive());
   }

   @SubscribeEvent
   public void onLoop(RunGameLoopEvent event) {
      this.update();
   }

   @SubscribeEvent
   public void onInteract(PrePlayerInteractEvent event) {
      this.update();
   }

   private boolean gameActive() {
      return mc.thePlayer != null && mc.theWorld != null && mc.currentScreen == null && mc.inGameHasFocus && Display.isActive();
   }

   private void update() {
      boolean active = this.gameActive();
      boolean held = active && (!this.holdToClick.isToggled() || Utils.isBindDown(mc.gameSettings.keyBindUseItem));
      boolean allowed = active && (!this.useItemWhitelist.isToggled() || this.itemWhitelist.matches(mc.thePlayer.getHeldItem()));
      AutoLadder ladder = (AutoLadder)ModuleManager.getModule(AutoLadder.class);
      if (ladder != null && ladder.isControllingUse()) {
         allowed = false;
      }

      if (Scaffold.instance != null && Scaffold.instance.isControllingUse()) {
         allowed = false;
      }

      this.update(System.nanoTime(), System.currentTimeMillis(), active, held, allowed);
   }

   void update(long now, long nowMillis, boolean active, boolean held, boolean allowed) {
      if (active
         && held
         && mc.gameSettings.keyBindUseItem.getKeyCode() != 0
         && (this.activeWorld == null || this.activeWorld == mc.theWorld && this.activePlayer == mc.thePlayer)) {
         this.activeWorld = mc.theWorld;
         this.activePlayer = mc.thePlayer;
         if (!this.activated) {
            this.activated = true;
            this.activationAt = now;
            this.nextPressAt = now;
         }

         if (now - this.activationAt >= (50L + (long)this.startDelay.getInput()) * 1000000L) {
            if (!allowed) {
               this.releaseControl(true);
               this.clearJitter();
            } else {
               KeyBinding key = mc.gameSettings.keyBindUseItem;
               if (this.controlledKey != null && this.controlledKey != key) {
                  this.releaseControl(true);
               }

               this.controlledKey = key;
               this.controlling = true;
               if (this.pressed && now >= this.releaseAt) {
                  this.pressed = false;
               }

               if (now >= this.nextPressAt) {
                  long cycle = this.timing
                        .nextDelay((int)this.randomization.getInput(), (int)this.minimumCps.getInput(), (int)this.maximumCps.getInput(), nowMillis)
                     - 5L;
                  if (cycle <= 50L) {
                     cycle = 45L;
                  }

                  double fraction = this.timing.nextReleaseFraction(cycle);
                  long hold = (long)(cycle * (1.0 - fraction));
                  long release = (long)(cycle * fraction);
                  this.pressed = true;
                  this.releaseAt = now + hold * 1000000L;
                  this.nextPressAt = now + (hold + release + 5L) * 1000000L;
                  KeyBinding.onTick(key.getKeyCode());
                  this.generateJitter();
               }

               ((IAccessorKeyBinding)key).setPressedState(this.pressed);
            }
         }
      } else {
         this.reset(active);
      }
   }

   private void releaseControl(boolean restorePhysical) {
      if (this.controlling && this.controlledKey != null) {
         IAccessorKeyBinding state = (IAccessorKeyBinding)this.controlledKey;
         state.setPressedState(restorePhysical && Utils.isBindDown(this.controlledKey));
         state.setPressTime(0);
      }

      this.controlling = this.pressed = false;
      this.controlledKey = null;
   }

   private void reset(boolean restorePhysical) {
      this.releaseControl(restorePhysical);
      this.activated = false;
      this.activationAt = this.nextPressAt = this.releaseAt = 0L;
      this.activeWorld = null;
      this.activePlayer = null;
      this.clearJitter();
   }

   private void clearJitter() {
      this.remainingJitterSteps = this.pendingYaw = this.pendingPitch = 0.0F;
   }

   private void generateJitter() {
      if (this.jitter.isToggled()) {
         this.horizontalJitter = this.timing.nextJitterOffset();
         this.verticalJitter = this.timing.nextJitterOffset();
         this.remainingJitterSteps = this.jitterSteps = (Math.abs(this.horizontalJitter) + Math.abs(this.verticalJitter)) * 0.45;
      }
   }

   @SubscribeEvent
   public void onTick(ClientTickEvent event) {
      if (event.phase == Phase.START && this.jitter.isToggled()) {
         if (this.gameActive() && this.activated && this.controlling) {
            if (this.remainingJitterSteps > 0.0) {
               this.pendingYaw = this.pendingYaw + (float)(this.horizontalJitter / this.jitterSteps);
               this.pendingPitch = this.pendingPitch + (float)(this.verticalJitter / this.jitterSteps);
               this.remainingJitterSteps--;
            } else {
               this.pendingYaw = this.pendingPitch = 0.0F;
            }
         } else {
            this.clearJitter();
         }
      }
   }

   @SubscribeEvent
   public void onRender(RenderTickEvent event) {
      if (event.phase == Phase.START && this.jitter.isToggled() && this.gameActive()) {
         if (this.pendingYaw != 0.0F || this.pendingPitch != 0.0F) {
            float sensitivity = mc.gameSettings.mouseSensitivity * 0.6F + 0.2F;
            float scale = sensitivity * sensitivity * sensitivity * 8.0F;
            mc.thePlayer.setAngles((int)this.pendingYaw * scale, (int)(-this.pendingPitch) * scale);
            this.pendingYaw = this.pendingPitch = 0.0F;
         }
      }
   }

   @SubscribeEvent
   public void onGui(GuiOpenEvent event) {
      if (event.gui != null) {
         this.reset(false);
      }
   }

   @SubscribeEvent
   public void onWorldUnload(Unload event) {
      this.reset(false);
   }
}
