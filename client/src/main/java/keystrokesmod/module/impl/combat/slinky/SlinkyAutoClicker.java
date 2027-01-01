package keystrokesmod.module.impl.combat.slinky;

import io.github.raveninjection.client.mixin.ContainerAccess;
import java.util.Arrays;
import java.util.List;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.combat.slinky.SlinkyRandom.Gaussian;
import keystrokesmod.module.impl.combat.slinky.SlinkyRandom.Smooth;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

public final class SlinkyAutoClicker {
   private final Minecraft mc = Minecraft.getMinecraft();
   private final SlinkyRandom random = SlinkyRandom.SHARED;
   private final SliderSetting pattern;
   private final SliderSetting cps;
   private final ButtonSetting randomize;
   private final ButtonSetting allowBlockBreak;
   private final ButtonSetting allowInventory;
   private final ButtonSetting inventoryRandomize;
   private final ButtonSetting exhaust;
   private final ButtonSetting notUsing;
   private final ButtonSetting weapon;
   private final List<Setting> settings;
   private double remaining;
   private double previousInterval;
   private int adjustmentCount;
   private int hitKind;
   private int previousSlot = -1;
   private boolean secondary;
   private boolean modifier;
   private boolean inventoryWasPressed;
   private boolean quick;
   private boolean lastAdjusted;
   private float previousYaw;
   private float previousPitch;
   private double previousFrame;
   private final Smooth inventoryGate = new Smooth();
   private final Smooth inventoryDelay = new Smooth();
   private final Smooth amplitude = new Smooth();
   private final Smooth slow = new Smooth();
   private final Smooth medium = new Smooth();
   private final Smooth fast = new Smooth();
   private final Smooth quickGate = new Smooth();
   private final Smooth exhaustGate = new Smooth();
   private final Smooth exhaustCount = new Smooth();
   private final Gaussian wave = new Gaussian();
   private final Gaussian exhaustWave = new Gaussian();

   public SlinkyAutoClicker(ButtonSetting buttonSetting, ButtonSetting buttonSetting2, ButtonSetting buttonSetting3) {
      this.exhaust = buttonSetting;
      this.notUsing = buttonSetting2;
      this.weapon = buttonSetting3;
      this.pattern = new SliderSetting("Click pattern", 0, new String[]{"Jitter", "Butterfly"});
      this.cps = new SliderSetting("Slinky CPS", " CPS", 12.0, 8.0, 22.0, 0.1);
      this.randomize = new ButtonSetting("Randomize", true);
      this.allowBlockBreak = new ButtonSetting("Allow breaking blocks", false);
      this.allowInventory = new ButtonSetting("Click in inventory", false);
      this.inventoryRandomize = new ButtonSetting("Randomize speed", true);
      this.settings = Arrays.asList(this.pattern, this.cps, this.randomize, this.allowBlockBreak, this.allowInventory, this.inventoryRandomize);
   }

   public List<Setting> settings() {
      return this.settings;
   }

   public void guiUpdate(Module module, boolean flag) {
      for (Setting setting : this.settings) {
         setting.setVisible(flag, module);
      }

      this.inventoryRandomize.setVisible(flag && this.allowInventory.isToggled(), module);
   }

   public String info() {
      double input = this.cps.getInput();
      return input == Math.rint(input) ? Integer.toString((int)input) : Double.toString(Utils.round(input, 1));
   }

   public void onMouseOver() {
      this.secondary = this.mc.gameSettings.keyBindAttack.getKeyCode() == -99;
      if (this.inputReady()) {
         this.previousYaw = this.mc.thePlayer.rotationYaw;
         this.previousPitch = this.mc.thePlayer.rotationPitch;
         ((IAccessorMinecraft)this.mc).setLeftClickCounter(0);
      }
   }

   public void onTick() {
      if (this.inputReady()) {
         this.hitKind = hitKind(this.mc.objectMouseOver);
      }
   }

   public void onFrame(boolean flag) {
      double amount = SlinkyRandom.now();
      if (this.previousFrame != 0.0 && Utils.nullCheck()) {
         double amount2 = amount - this.previousFrame;
         if (!(0.002 > amount2)) {
            this.previousFrame = amount;
            if (flag) {
               this.clear();
            } else {
               float timer = ((IAccessorMinecraft)this.mc).getTimer().timerSpeed;
               this.advance(timer, amount2, amount);
            }
         }
      } else {
         this.previousFrame = amount;
      }
   }

   public void clear() {
      this.restore();
      this.cleanup(0.0);
      this.previousInterval = 0.0;
      this.adjustmentCount = 0;
      this.hitKind = 0;
      this.inventoryWasPressed = false;
      this.quick = false;
      this.lastAdjusted = false;
   }

   public void reset() {
      this.clear();
      this.previousFrame = 0.0;
   }

   private boolean inputReady() {
      return Utils.nullCheck() && this.mc.inGameHasFocus;
   }

   private static int hitKind(MovingObjectPosition movingObjectPosition) {
      if (movingObjectPosition != null && movingObjectPosition.typeOfHit != MovingObjectType.MISS) {
         return movingObjectPosition.typeOfHit == MovingObjectType.BLOCK ? 1 : 2;
      } else {
         return 0;
      }
   }

   private boolean hardware(int index) {
      return Mouse.isButtonDown(index == 1 ? 0 : 1);
   }

   private boolean shift() {
      return Keyboard.isKeyDown(42) || Keyboard.isKeyDown(54);
   }

   private Slot hovered() {
      return this.mc.currentScreen instanceof GuiContainer ? ((ContainerAccess)this.mc.currentScreen).raveninjection$hoveredSlot() : null;
   }

   private void emit(int index, boolean flag) {
      if (this.mc.currentScreen instanceof GuiContainer) {
         if (flag) {
            GuiContainer currentScreen2 = (GuiContainer)this.mc.currentScreen;
            Slot slot = this.hovered();
            if (slot != null && this.mc.playerController != null && this.mc.thePlayer != null) {
               this.mc.playerController.windowClick(currentScreen2.inventorySlots.windowId, slot.slotNumber, index == 1 ? 0 : 1, this.shift() ? 1 : 0, this.mc.thePlayer);
            }
         }
      } else {
         int index2 = index == 1 ? -100 : -99;
         KeyBinding.setKeyBindState(index2, flag);
         if (flag) {
            KeyBinding.onTick(index2);
         }
      }
   }

   private float sample(Smooth smooth, float value, float value2, double amount, double amount2) {
      return smooth.sample(value, value2, amount, amount2, this.random);
   }

   private void cleanup(double amount) {
      this.remaining = amount;
      this.previousSlot = -1;
   }

   private void restore() {
      if (this.modifier) {
         this.emit(this.secondary ? 0 : 1, this.hardware(this.secondary ? 0 : 1));
      }

      this.modifier = false;
   }

   private float adjust(float value, float value2, boolean flag, double amount) {
      this.lastAdjusted = false;
      int adjustmentCount2 = this.adjustmentCount;
      if (adjustmentCount2 < 1) {
         if (!flag || !this.exhaustGate.gate((float)(0.02 + value2), (float)(value2 + 0.04), 300.0, amount, this.random)) {
            return value;
         }

         float value3 = this.random.interval(0.0F, 1.0F);
         float value4 = this.sample(this.exhaustCount, 0.03F, 0.06F, 120.0, amount);
         adjustmentCount2 = 3;
         if (!(value4 > value3)) {
            adjustmentCount2 = (this.sample(this.exhaustCount, 0.12F, 0.15F, 120.0, amount) > value3 ? 1 : 0) + 1;
         }
      }

      this.adjustmentCount = adjustmentCount2 - 1;
      this.lastAdjusted = true;
      double amount2 = this.exhaustWave.sample(this.random) * 0.01 + 0.02;
      return (float)(value + amount2);
   }

   private void menu(int index, int index2, double amount) {
      if (index2 == 1) {
         this.emit(this.secondary ? 0 : 1, (index & 1) == 0);
         this.modifier = false;
      }

      if (this.mc.currentScreen == null) {
         this.cleanup(0.01);
      } else {
         boolean flag = this.hardware(1) && (!this.modifier || this.secondary);
         if (flag && this.inventoryWasPressed) {
            Slot slot = this.hovered();
            int index3 = slot == null ? -1 : slot.slotNumber;
            boolean flag2 = this.mc.thePlayer == null || this.mc.thePlayer.inventory.getItemStack() != null;
            if (this.allowInventory.isToggled() && this.shift() && index3 != -1 && !flag2 && index3 != this.previousSlot) {
               this.previousSlot = index3;
               boolean hasStack = slot.getHasStack();
               if (!hasStack && this.inventoryGate.gate(0.6F, 0.8F, 10.0, amount, this.random)) {
                  this.idleMenu();
               } else {
                  this.emit(1, true);
                  if (this.inventoryRandomize.isToggled()) {
                     boolean flag3 = this.inventoryDelay.gate(0.04F, 0.08F, 10.0, amount, this.random);
                     this.remaining = (flag3 ? this.random.interval(0.15F, 0.25F) : this.random.interval(0.06F, 0.075F)) + this.remaining;
                  } else {
                     this.remaining += 0.001;
                  }
               }
            } else {
               this.idleMenu();
            }
         } else {
            this.inventoryWasPressed = flag;
            this.idleMenu();
         }
      }
   }

   private void idleMenu() {
      this.remaining = (this.inventoryRandomize.isToggled() ? 0.05 : 0.001) + this.remaining;
   }

   private void advance(float value, double amount, double amount2) {
      double amount3 = this.remaining - value * amount;
      this.remaining = -0.2 > amount3 ? -0.2 : amount3;
      if (0.0 >= this.remaining) {
         boolean flag = this.hardware(this.secondary ? 0 : 1);
         int index = (flag ^ this.modifier ? 1 : 0) | (this.modifier ? 2 : 0);
         int index2 = this.modifier ? 1 : 0;

         while (this.inputReady()) {
            if (((index | index2) & 1) == 0) {
               this.cleanup(0.01);
               return;
            }

            boolean flag2 = this.hitKind == 1 && this.allowBlockBreak.isToggled()
               || this.weapon.isToggled() && !Utils.holdingWeapon()
               || this.notUsing.isToggled() && (this.mc.thePlayer.isUsingItem() || (index & index2 & 1) != 0);
            if (flag2) {
               if (index2 != 1) {
                  this.cleanup(0.0);
                  return;
               }

               this.emit(this.secondary ? 0 : 1, (index & 1) == 0);
               this.modifier = false;
               this.cleanup(0.0);
               return;
            }

            if (!this.notUsing.isToggled() && (index & index2 & 1) != 0) {
               this.emit(this.secondary ? 0 : 1, false);
               this.modifier = false;
               this.cleanup(0.0);
               return;
            }

            if ((index & 1) != 0) {
               this.emit(this.secondary ? 0 : 1, false);
               this.remaining = this.previousInterval + this.remaining;
            } else {
               this.emit(this.secondary ? 0 : 1, true);
               float input = (float)this.cps.getInput();
               if (this.randomize.isToggled()) {
                  float value2 = this.sample(this.amplitude, 0.2F, 0.3F, 30.0, amount2);
                  float value3 = this.slow.sample(-0.1F, 0.1F, 120.0, amount2, this.random);
                  float value4 = this.medium.sample(-0.1F, 0.1F, 30.0, amount2, this.random);
                  float value5 = this.sample(this.fast, -0.05F, 0.05F, 5.0, amount2);
                  input *= value3 + 1.0F + value4 + value5;
                  input *= this.wave.sample(this.random) * value2 + 1.0F;
               }

               boolean input2 = (int)this.pattern.getInput() == 1;
               float value6;
               if (input2 && this.quick) {
                  value6 = 0.014F;
                  this.quick = false;
               } else {
                  value6 = input2 ? (float)(1.0 / input - 0.014) : 0.5F / input;
                  float value7 = (float)Math.sqrt(
                     sq(this.mc.thePlayer.rotationYaw - this.previousYaw) + sq(this.mc.thePlayer.rotationPitch - this.previousPitch)
                  );
                  float value8 = value7 / 20.0F;
                  double amount4 = this.targetDistanceSquared();
                  if (amount4 < 0.0 || amount4 > 25.0) {
                     value8 = (float)(value8 + 0.08);
                  }

                  value6 = this.adjust(value6, value8, this.exhaust.isToggled(), amount2);
                  if (input2 && !this.lastAdjusted) {
                     boolean flag3 = this.quickGate.gate(0.94F, 0.97F, 30.0, amount2, this.random);
                     this.quick = this.random.chance(flag3 ? 1.0F : 0.0F);
                  }
               }

               this.remaining += value6;
               this.previousInterval = value6;
            }

            index ^= 1;
            index2 ^= 1;
            this.modifier = index2 != 0;
            if (!(0.0 >= this.remaining)) {
               return;
            }
         }

         this.menu(index, index2, amount2);
      }
   }

   private static double sq(float value) {
      return (double)value * value;
   }

   private double targetDistanceSquared() {
      Vec3 vec3 = new Vec3(this.mc.thePlayer.posX, this.mc.thePlayer.posY + 1.62, this.mc.thePlayer.posZ);
      EntityPlayer entityPlayer = null;
      MovingObjectPosition objectMouseOver2 = this.mc.objectMouseOver;
      if (objectMouseOver2 != null && objectMouseOver2.typeOfHit == MovingObjectType.ENTITY && objectMouseOver2.entityHit instanceof EntityOtherPlayerMP) {
         EntityPlayer entityHit2 = (EntityPlayer)objectMouseOver2.entityHit;
         if (hostile(entityHit2) && !(0.0F >= entityHit2.getHealth())) {
            entityPlayer = entityHit2;
         }
      }

      if (entityPlayer == null && ModuleManager.aimAssist != null) {
         entityPlayer = ModuleManager.aimAssist.getSlinkyTarget();
      }

      if (entityPlayer != null) {
         return boxDistance(vec3, entityPlayer);
      }

      double amount = 225.0;
      boolean flag = false;

      for (EntityPlayer entityPlayer2 : this.mc.theWorld.playerEntities) {
         if (entityPlayer2 != this.mc.thePlayer && hostile(entityPlayer2) && !(0.0F >= entityPlayer2.getHealth()) && !entityPlayer2.isPlayerSleeping()) {
            double amount2 = boxDistance(vec3, entityPlayer2);
            if (!(amount2 > amount)) {
               float[] values = SlinkyAimAssist.angles(vec3, new Vec3(entityPlayer2.posX, entityPlayer2.posY, entityPlayer2.posZ));
               float value = SlinkyAimAssist.wrap(values[0] - this.mc.thePlayer.rotationYaw);
               float value2 = values[1] - this.mc.thePlayer.rotationPitch;
               float value3 = value * value;
               value3 += value2;
               value3 += value2;
               if (!(value3 > 4900.0F)) {
                  amount = amount2;
                  flag = true;
               }
            }
         }
      }

      return flag ? amount : -1.0;
   }

   static boolean hostile(Entity entity) {
      return !(entity instanceof EntityPlayer entityPlayer) ? true : !Utils.isFriended(entityPlayer) && !Utils.isTeammate(entityPlayer) && !AntiBot.isBot(entityPlayer);
   }

   static double boxDistance(Vec3 vec3, Entity entity) {
      AxisAlignedBB entityBoundingBox = entity.getEntityBoundingBox().expand(0.1, 0.1, 0.1);
      double amount = SlinkyAimAssist.clamp(entityBoundingBox.minX, entityBoundingBox.maxX, vec3.xCoord) - vec3.xCoord;
      double amount2 = SlinkyAimAssist.clamp(entityBoundingBox.minY, entityBoundingBox.maxY, vec3.yCoord) - vec3.yCoord;
      double amount3 = SlinkyAimAssist.clamp(entityBoundingBox.minZ, entityBoundingBox.maxZ, vec3.zCoord) - vec3.zCoord;
      return amount3 * amount3 + (amount * amount + amount2 * amount2);
   }
}
