package keystrokesmod.module.impl.combat.slinky;

import java.util.Arrays;
import java.util.List;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.mixin.impl.accessor.IAccessorEntityOtherPlayerMP;
import keystrokesmod.module.Module;
import keystrokesmod.module.impl.combat.slinky.SlinkyRandom.Smooth;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import org.lwjgl.input.Mouse;

public final class SlinkyAimAssist {
   private static final String[] MODES = new String[]{"Regular", "Linear", "Lock-on", "Silent"};
   private static final int LINEAR = 1;
   private static final int LOCK_ON = 2;
   private static final int SILENT = 3;
   private final Minecraft mc = Minecraft.getMinecraft();
   private final SlinkyRandom random = SlinkyRandom.SHARED;
   private final SliderSetting mode;
   private final ButtonSetting lockOnVertical;
   private final ButtonSetting keepMoveDirection;
   private final ButtonSetting silentIgnoreManualAim;
   private final SliderSetting horizontalSpeed;
   private final SliderSetting verticalSpeed;
   private final SliderSetting predict;
   private final SliderSetting aimRandomization;
   private final SliderSetting horizontalHitbox;
   private final SliderSetting verticalHitbox;
   private final SliderSetting targetMode;
   private final SliderSetting sortBy;
   private final ButtonSetting increasedFov;
   private final SliderSetting minimumRange;
   private final SliderSetting maximumRange;
   private final SliderSetting minimumFov;
   private final SliderSetting maximumFov;
   private final ButtonSetting requireSprint;
   private final ButtonSetting mousePressed;
   private final ButtonSetting mouseMoved;
   private final ButtonSetting disableWhileBreaking;
   private final ButtonSetting holdingWeapon;
   private final ButtonSetting ignoreInvisibles;
   private final ButtonSetting notBehindBlocks;
   private final ButtonSetting ignoreTeammates;
   private final List<Setting> settings;
   private final Smooth pitchDamping = new Smooth();
   private final Smooth pitchNoise = new Smooth();
   private final Smooth horizontalFactor = new Smooth();
   private final Smooth verticalFactor = new Smooth();
   private final Smooth speedFactor = new Smooth();
   private EntityPlayer target;
   private boolean targetActive;
   private boolean silent;
   private boolean silentArmed;
   private float silentYaw;
   private float silentPitch;
   private Vec3 previousAim = new Vec3(0.0, 0.0, 0.0);
   private Vec3 currentAim = this.previousAim;
   private int graceTicks;
   private long tieCounter;
   private float pendingYaw;
   private float pendingPitch;
   private float manualYaw;
   private float manualPitch;
   private float displayYaw;
   private float displayPitch;
   private boolean displayValid;
   private boolean added;
   private boolean tickedSinceFrame;
   private double previousFrame;

   public SlinkyAimAssist(ButtonSetting buttonSetting) {
      this.ignoreTeammates = buttonSetting;
      this.mode = new SliderSetting("Slinky mode", 0, MODES);
      this.lockOnVertical = new ButtonSetting("Lock-on vertical", false);
      this.keepMoveDirection = new ButtonSetting("Keep move direction", true);
      this.silentIgnoreManualAim = new ButtonSetting("Silent ignore manual aim", false);
      this.horizontalSpeed = new SliderSetting("Horizontal aim speed", 15.0, 0.0, 30.0, 0.1);
      this.verticalSpeed = new SliderSetting("Vertical aim speed", 0.0, 0.0, 30.0, 0.1);
      this.predict = new SliderSetting("Predict", "%", 0.0, 0.0, 100.0, 1.0);
      this.aimRandomization = new SliderSetting("Aim randomization", "%", 50.0, 0.0, 100.0, 1.0);
      this.horizontalHitbox = new SliderSetting("Horizontal hitbox", "%", 0.0, 0.0, 100.0, 1.0);
      this.verticalHitbox = new SliderSetting("Vertical hitbox", "%", 100.0, 0.0, 100.0, 1.0);
      this.targetMode = new SliderSetting("Target mode", 0, new String[]{"Single", "Switch"});
      this.sortBy = new SliderSetting("Sort by", 0, new String[]{"Distance", "Health", "Hurt time", "Aim angle"});
      this.increasedFov = new ButtonSetting("Increased FOV while locked", false);
      this.minimumRange = new SliderSetting("Minimum range", " blocks", 1.0, 0.0, 10.0, 0.1);
      this.maximumRange = new SliderSetting("Maximum range", " blocks", 4.0, 0.0, 10.0, 0.1);
      this.minimumFov = new SliderSetting("Minimum FOV", "°", 4.0, 0.0, 180.0, 1.0);
      this.maximumFov = new SliderSetting("Maximum FOV", "°", 60.0, 0.0, 180.0, 1.0);
      this.requireSprint = new ButtonSetting("Sprinting", false);
      this.mousePressed = new ButtonSetting("Mouse pressed", false);
      this.mouseMoved = new ButtonSetting("Mouse moved", false);
      this.disableWhileBreaking = new ButtonSetting("Disable while breaking blocks", false);
      this.holdingWeapon = new ButtonSetting("Holding weapon", false);
      this.ignoreInvisibles = new ButtonSetting("Ignore invisibles", true);
      this.notBehindBlocks = new ButtonSetting("Not behind blocks", true);
      this.settings = Arrays.asList(
         this.mode,
         this.lockOnVertical,
         this.keepMoveDirection,
         this.silentIgnoreManualAim,
         this.horizontalSpeed,
         this.verticalSpeed,
         this.predict,
         this.aimRandomization,
         this.horizontalHitbox,
         this.verticalHitbox,
         this.targetMode,
         this.sortBy,
         this.increasedFov,
         this.minimumRange,
         this.maximumRange,
         this.minimumFov,
         this.maximumFov,
         this.requireSprint,
         this.mousePressed,
         this.mouseMoved,
         this.disableWhileBreaking,
         this.holdingWeapon,
         this.ignoreInvisibles,
         this.notBehindBlocks
      );
   }

   public List<Setting> settings() {
      return this.settings;
   }

   public String info() {
      return MODES[this.mode()];
   }

   public void guiUpdate(Module module, boolean flag) {
      for (Setting setting : this.settings) {
         setting.setVisible(flag, module);
      }

      if (flag) {
         int index = this.mode();
         this.lockOnVertical.setVisible(index == 2, module);
         this.horizontalSpeed.setVisible(index != 2, module);
         this.verticalSpeed.setVisible(index != 2, module);
         this.keepMoveDirection.setVisible(index == 3, module);
         this.silentIgnoreManualAim.setVisible(index == 3, module);
         this.requireSprint.setVisible(index != 3, module);
         this.sortBy.setVisible((int)this.targetMode.getInput() == 1, module);
         this.increasedFov.setVisible((int)this.targetMode.getInput() == 0, module);
      }
   }

   public void onSlide(SliderSetting sliderSetting) {
      if (this.minimumRange.getInput() > this.maximumRange.getInput()) {
         if (sliderSetting == this.minimumRange) {
            this.maximumRange.setValue(this.minimumRange.getInput());
         } else if (sliderSetting == this.maximumRange) {
            this.minimumRange.setValue(this.maximumRange.getInput());
         }
      }

      if (this.minimumFov.getInput() > this.maximumFov.getInput()) {
         if (sliderSetting == this.minimumFov) {
            this.maximumFov.setValue(this.minimumFov.getInput());
         } else if (sliderSetting == this.maximumFov) {
            this.minimumFov.setValue(this.maximumFov.getInput());
         }
      }
   }

   public EntityPlayer currentTarget() {
      return this.target;
   }

   public boolean targetActive() {
      return this.targetActive;
   }

   public void reset() {
      this.clearTarget();
      this.silent = false;
      this.silentArmed = false;
      this.graceTicks = 0;
      this.pendingYaw = this.pendingPitch = 0.0F;
      this.manualYaw = this.manualPitch = 0.0F;
      this.displayValid = false;
      this.added = false;
      this.previousFrame = 0.0;
   }

   private int mode() {
      return (int)this.mode.getInput();
   }

   private boolean focused() {
      return Utils.nullCheck() && this.mc.inGameHasFocus && this.mc.currentScreen == null;
   }

   private void clearTarget() {
      this.target = null;
      this.targetActive = false;
   }

   private float controlledYaw() {
      return this.silentArmed ? this.silentYaw : this.mc.thePlayer.rotationYaw;
   }

   private float controlledPitch() {
      return this.silentArmed ? this.silentPitch : this.mc.thePlayer.rotationPitch;
   }

   public void onClientRotation(ClientRotationEvent clientRotationEvent) {
      if (this.silentArmed && Utils.nullCheck()) {
         boolean flag = this.keepMoveDirection.isToggled();
         clientRotationEvent.claimExactRotations(this.silentYaw, this.silentPitch, !flag, this);
         if (flag) {
            RotationHelper.get().forceMovementFix = true;
         }
      }
   }

   public void onTick(boolean flag) {
      this.tickedSinceFrame = true;
      this.updateTarget(flag);
      if (!Utils.nullCheck()) {
         this.silent = false;
         this.silentArmed = false;
      } else {
         if (this.silent && !this.silentArmed) {
            this.silentYaw = this.mc.thePlayer.rotationYaw;
            this.silentPitch = this.mc.thePlayer.rotationPitch;
            this.silentArmed = true;
            this.displayValid = false;
         } else if (!this.silent && this.silentArmed) {
            this.silentArmed = false;
         }
      }
   }

   public void onFrame(float value) {
      double amount = SlinkyRandom.now();
      if (this.previousFrame != 0.0 && Utils.nullCheck()) {
         double amount2 = amount - this.previousFrame;
         if (!(0.002 > amount2)) {
            this.previousFrame = amount;
            if (!this.added || this.tickedSinceFrame) {
               this.pendingYaw = 0.0F;
               this.pendingPitch = 0.0F;
            }

            this.added = false;
            this.tickedSinceFrame = false;
            float value2 = this.controlledYaw();
            float value3 = this.controlledPitch();
            if (this.displayValid) {
               float value4 = value2 - this.displayYaw;
               float value5 = value3 - this.displayPitch;
               if (value4 != 0.0F || value5 != 0.0F) {
                  this.manualYaw += value4;
                  this.manualPitch += value5;
               }
            }

            this.rotate(value, (float)amount2);
            this.applyPending();
            this.displayYaw = this.controlledYaw();
            this.displayPitch = this.controlledPitch();
            this.displayValid = true;
         }
      } else {
         this.previousFrame = amount;
         this.displayValid = false;
      }
   }

   private void add(float value, float value2) {
      this.pendingYaw += value;
      this.pendingPitch += value2;
      this.added = true;
   }

   private void applyPending() {
      float value = this.mc.gameSettings.mouseSensitivity * 0.6F + 0.2F;
      float value2 = value * value * value * 8.0F * 0.15F;
      if (value2 != 0.0F) {
         float value3 = quantize(this.pendingYaw, value2);
         float value4 = quantize(this.pendingPitch, value2);
         this.pendingYaw -= value3;
         this.pendingPitch -= value4;
         if (value3 != 0.0F || value4 != 0.0F) {
            float value5 = value3 + this.controlledYaw();
            float value6 = clamp(-90.0F, 90.0F, value4 + this.controlledPitch());
            if (this.silentArmed) {
               this.silentYaw = value5;
               this.silentPitch = value6;
            } else {
               this.mc.thePlayer.rotationYaw = value5;
               this.mc.thePlayer.rotationPitch = value6;
               this.mc.thePlayer.prevRotationYaw = value5;
               this.mc.thePlayer.prevRotationPitch = value6;
            }
         }
      }
   }

   private static float quantize(float value, float value2) {
      if (value2 == 0.0F || !(-value2 >= value) && !(value >= value2)) {
         return 0.0F;
      }

      float value3 = value / value2;
      return (float)((long)value3) * value2;
   }

   private void updateTarget(boolean flag) {
      this.manualYaw = this.manualPitch = 0.0F;
      if (this.focused() && !flag) {
         if (this.requireSprint.isToggled() && this.mode() != 3 && !this.mc.thePlayer.isSprinting()) {
            this.targetActive = false;
         } else {
            int keyCode = this.mc.gameSettings.keyBindAttack.getKeyCode();
            boolean flag2 = Mouse.isButtonDown(keyCode == -99 ? 1 : 0);
            if (this.mousePressed.isToggled()) {
               if (!flag2) {
                  this.graceTicks = (this.random.chance(0.5F) ? 1 : 0) + 1;
                  this.clearTarget();
                  return;
               }

               if (this.graceTicks != 0 && this.mode() < 2) {
                  this.graceTicks--;
                  this.clearTarget();
                  return;
               }
            }

            MovingObjectPosition objectMouseOver2 = this.mc.objectMouseOver;
            if (this.disableWhileBreaking.isToggled() && flag2 && objectMouseOver2 != null && objectMouseOver2.typeOfHit == MovingObjectType.BLOCK) {
               this.targetActive = false;
            } else if (this.holdingWeapon.isToggled() && !Utils.holdingWeapon()) {
               this.clearTarget();
            } else {
               Vec3 vec3 = new Vec3(this.mc.thePlayer.posX, this.mc.thePlayer.posY + 1.62, this.mc.thePlayer.posZ);
               float rotationYaw2 = this.mc.thePlayer.rotationYaw;
               SlinkyAimAssist.Score score = new SlinkyAimAssist.Score((float)this.maximumRange.getInput(), (float)this.maximumFov.getInput());
               SlinkyAimAssist.Candidate candidate = new SlinkyAimAssist.Candidate();
               if ((int)this.targetMode.getInput() == 0 && this.target != null) {
                  if (this.consider(this.target, vec3, rotationYaw2, true, score, candidate)) {
                     this.previousAim = this.currentAim;
                     this.currentAim = candidate.point;
                     return;
                  }

                  this.clearTarget();
               }

               EntityPlayer entityPlayer = null;

               for (int i = 0; i < this.mc.theWorld.playerEntities.size(); i++) {
                  EntityPlayer entityPlayer2 = this.mc.theWorld.playerEntities.get(i);
                  if (entityPlayer2 != this.mc.thePlayer) {
                     SlinkyAimAssist.Candidate candidate2 = new SlinkyAimAssist.Candidate();
                     if (this.consider(entityPlayer2, vec3, rotationYaw2, false, score, candidate2)) {
                        entityPlayer = entityPlayer2;
                        candidate = candidate2;
                     }
                  }
               }

               if (entityPlayer == null) {
                  this.clearTarget();
               } else {
                  this.previousAim = this.target == entityPlayer ? this.currentAim : candidate.point;
                  this.currentAim = candidate.point;
                  this.targetActive = candidate.enabled;
                  this.target = entityPlayer;
               }
            }
         }
      } else {
         this.clearTarget();
      }
   }

   private boolean excluded(EntityPlayer entityPlayer) {
      return Utils.isFriended(entityPlayer) || this.ignoreTeammates.isToggled() && Utils.isTeammate(entityPlayer) || AntiBot.isBot(entityPlayer);
   }

   private boolean consider(EntityPlayer entityPlayer, Vec3 vec3, float value, boolean flag, SlinkyAimAssist.Score score, SlinkyAimAssist.Candidate candidate) {
      if (entityPlayer.isDead || entityPlayer.isPlayerSleeping()) {
         return false;
      }

      if (this.ignoreInvisibles.isToggled() && entityPlayer.isInvisibleToPlayer(this.mc.thePlayer)) {
         return false;
      }

      if (this.excluded(entityPlayer)) {
         return false;
      }

      Vec3 vec32 = new Vec3(entityPlayer.posX, entityPlayer.posY, entityPlayer.posZ);
      float input = (float)(this.predict.getInput() / 100.0);
      if (input > 0.0F && entityPlayer instanceof EntityOtherPlayerMP) {
         IAccessorEntityOtherPlayerMP iAccessorEntityOtherPlayerMP = (IAccessorEntityOtherPlayerMP)entityPlayer;
         Vec3 vec33 = new Vec3(iAccessorEntityOtherPlayerMP.getOtherPlayerMPX(), iAccessorEntityOtherPlayerMP.getOtherPlayerMPY(), iAccessorEntityOtherPlayerMP.getOtherPlayerMPZ());
         vec32 = interpolate(vec32, vec33, input);
      }

      AxisAlignedBB entityBoundingBox = entityPlayer.getEntityBoundingBox().expand(0.1, 0.1, 0.1);
      Vec3 vec34 = new Vec3(clamp(entityBoundingBox.minX, entityBoundingBox.maxX, vec3.xCoord), clamp(entityBoundingBox.minY, entityBoundingBox.maxY, vec3.yCoord), clamp(entityBoundingBox.minZ, entityBoundingBox.maxZ, vec3.zCoord));
      double amount = distance(vec3, vec34);
      boolean flag2 = !((float)this.minimumRange.getInput() > amount);
      if (amount > score.distance) {
         return false;
      }

      Vec3 vec35 = aimPoint(
         vec3,
         vec32,
         vec34,
         amount,
         (float)(this.horizontalHitbox.getInput() / 100.0),
         (float)(this.verticalHitbox.getInput() / 100.0),
         (float)(this.aimRandomization.getInput() / 100.0)
      );
      float value2 = Math.abs(wrap(angles(vec3, vec35)[0] - value));
      if (value2 > score.angle) {
         if (!flag) {
            return false;
         }

         flag2 = this.increasedFov.isToggled();
      }

      float health2 = entityPlayer.getHealth();
      if (Float.isNaN(health2)) {
         health2 = 20.0F;
      }

      if (health2 > score.health || entityPlayer.hurtTime > score.hurtTime) {
         return false;
      }

      if (this.notBehindBlocks.isToggled() && this.mc.theWorld.rayTraceBlocks(vec3, vec35, false, true, true) != null) {
         return false;
      }

      if ((int)this.targetMode.getInput() != 0) {
         switch ((int)this.sortBy.getInput()) {
            case 0:
               score.distance = amount;
               break;
            case 1:
               score.health = health2;
               break;
            case 2:
               int entityId = tieHash(entityPlayer.getEntityId(), this.tieCounter++);
               if (entityPlayer.hurtTime == score.hurtTime && Integer.compareUnsigned(entityId, score.tieBreak) < 0) {
                  return false;
               }

               score.hurtTime = entityPlayer.hurtTime;
               score.tieBreak = entityId;
               break;
            default:
               score.angle = value2;
         }
      } else {
         score.angle = value2;
      }

      candidate.point = vec35;
      candidate.enabled = flag2;
      if (flag) {
         this.targetActive = flag2;
      }

      return true;
   }

   private static Vec3 aimPoint(Vec3 vec3, Vec3 vec32, Vec3 vec33, double amount, float value, float value2, float value3) {
      Vec3 vec34 = new Vec3(vec32.xCoord, vec32.yCoord + 1.62, vec32.zCoord);
      double xCoord2 = vec34.xCoord;
      double zCoord2 = vec34.zCoord;
      if (value > 0.0F) {
         float value4 = amount < 3.5 ? (float)(value * (amount / 3.5)) : value;
         Vec3 vec35 = interpolate(vec34, vec33, value4);
         xCoord2 = vec35.xCoord;
         zCoord2 = vec35.zCoord;
      }

      double amount2 = vec34.yCoord + (vec33.yCoord - vec34.yCoord) * value2;
      double amount3 = vec3.xCoord + vec3.yCoord;
      amount3 += vec3.zCoord;
      amount3 += xCoord2;
      amount3 += amount2;
      amount3 += zCoord2;
      float value5 = (float)(amount3 * 0.1);
      double amount4 = SlinkyAimNoise.sample(value5) * 0.5;
      double amount5 = SlinkyAimNoise.sample(10000.0F + value5) * 0.5;
      double amount6 = SlinkyAimNoise.sample(20000.0F + value5) * 0.5;
      float value6 = value3;
      if (amount < 3.5) {
         value6 = (float)(value3 * (amount / 3.5 * 0.9 + 0.1));
      }

      return new Vec3(xCoord2 + value6 * amount4, amount2 + value6 * amount5, zCoord2 + value6 * amount6);
   }

   private void rotate(float value, float value2) {
      if (this.focused()) {
         float value3 = this.controlledYaw() + this.pendingYaw;
         float value4 = this.controlledPitch() + this.pendingPitch;
         float rotationYaw2 = this.mc.thePlayer.rotationYaw;
         float rotationPitch2 = this.mc.thePlayer.rotationPitch;
         if (!this.targetActive) {
            if (this.silent) {
               if (this.silentArmed) {
                  float value5 = wrap(rotationYaw2 - value3);
                  float value6 = rotationPitch2 - value4;
                  if (magnitude(value5, value6) < 10.0F) {
                     this.silent = false;
                  }

                  this.applyStep(value5, value6, value2);
               } else {
                  this.silent = false;
               }
            }
         } else {
            if (!this.silent && this.mode() == 3) {
               this.silent = true;
            }

            if (!this.silent || this.silentArmed) {
               Vec3 vec3 = new Vec3(this.mc.thePlayer.prevPosX, this.mc.thePlayer.prevPosY, this.mc.thePlayer.prevPosZ);
               Vec3 vec32 = new Vec3(this.mc.thePlayer.posX, this.mc.thePlayer.posY, this.mc.thePlayer.posZ);
               Vec3 vec33 = interpolate(vec3, vec32, value).addVector(0.0, 1.62, 0.0);
               float[] values = angles(vec33, interpolate(this.previousAim, this.currentAim, value));
               float value7 = wrap(values[0] - value3);
               float value8 = values[1] - value4;
               if (this.mode() == 3 && !this.silentIgnoreManualAim.isToggled()) {
                  float value9 = wrap(rotationYaw2 - value3);
                  float value10 = rotationPitch2 - value4;
                  float value11 = wrap(values[0] - rotationYaw2);
                  float value12 = values[1] - rotationPitch2;
                  if (magnitude(value9, value10) < 10.0F && magnitude(value11, value12) < magnitude(value7, value8)) {
                     this.add(value9, value10);
                     return;
                  }
               }

               this.applyStep(value7, value8, value2);
            }
         }
      }
   }

   private void applyStep(float value, float value2, float value3) {
      float[] values = this.aimStep(value, value2, value3, SlinkyRandom.now(), this.manualYaw, this.manualPitch);
      if (this.mouseMoved.isToggled()) {
         this.manualYaw = this.manualPitch = 0.0F;
      }

      this.add(values[0], values[1]);
   }

   private float[] aimStep(float value, float value2, float value3, double amount, float value4, float value5) {
      float input = (float)this.minimumFov.getInput();
      value = value > 0.0F ? Math.max(value - input, 0.0F) : Math.min(value + input, 0.0F);
      value2 = value2 > 0.0F ? Math.max(value2 - input, 0.0F) : Math.min(input + value2, 0.0F);
      int index = this.mode();
      if (index != 2) {
         float value6 = this.pitchDamping.sample(40.0F, 120.0F, 5.0, amount, this.random);
         double amount2 = -1.0 / value6;
         float value7 = Math.max((float)(amount2 * Math.abs(value) + 1.0), 0.0F);
         value2 *= value7;
      }

      if (index == 2) {
         if (!this.lockOnVertical.isToggled()) {
            value2 = 0.0F;
         }
      } else {
         float input2 = (float)this.horizontalSpeed.getInput();
         float input3 = (float)this.verticalSpeed.getInput();
         if (index == 3) {
            input2 = Math.max(5.0F, input2);
            if (5.0F > input3) {
               input3 = 5.0F;
            }
         }

         float value8 = input2 * 0.5F;
         float value9 = this.horizontalFactor.sample(0.9F, 1.1F, 1.0, amount, this.random) * (value8 * value8);
         float value10 = input3 * 0.5F;
         float value11 = this.verticalFactor.sample(0.9F, 1.1F, 1.0, amount, this.random) * (value10 * value10);
         float value12 = this.speedFactor.sample(0.95F, 1.05F, 60.0, amount, this.random);
         if (index == 1) {
            value9 *= 5.0F;
            value9 *= value12;
            float value13 = value9 * value3;
            value = clamp(-value13, value13, value);
            value11 *= 5.0F;
            value11 *= value12;
            float value14 = value11 * value3;
            value2 = clamp(-value14, value14, value2);
         } else {
            float value15 = value9 * value;
            float value16 = value11 * value2;
            value15 *= value12;
            value16 *= value12;
            value15 *= value3;
            value16 *= value3;
            if (!(Math.abs(value15) > Math.abs(value))) {
               value = value15;
            }

            if (!(Math.abs(value16) > Math.abs(value2))) {
               value2 = value16;
            }
         }

         float value17 = (float)(Math.abs(value) * 0.1);
         value2 += this.pitchNoise.sample(-value17, value17, 1.0, amount, this.random);
      }

      if (this.mouseMoved.isToggled()) {
         float value18 = Math.abs(value);
         float value19 = Math.abs(value2);
         float value20 = Math.abs(value4);
         float value21 = Math.abs(value5);
         boolean flag = value20 < value18 && value != 0.0F;
         float value22 = value20 / value18 * value;
         if (value21 < value19 && value2 != 0.0F) {
            value2 *= value21 / value19;
         }

         if (flag) {
            value = value22;
         }
      }

      return new float[]{value, value2};
   }

   static float[] angles(Vec3 vec3, Vec3 vec32) {
      double amount = vec32.xCoord - vec3.xCoord;
      double amount2 = vec32.yCoord - vec3.yCoord;
      double amount3 = vec32.zCoord - vec3.zCoord;
      double amount4 = Math.sqrt(amount * amount + amount3 * amount3);
      float value = (float)(Math.atan2(amount3, amount) * 180.0 / Math.PI - 90.0);
      float value2 = (float)(Math.atan2(amount2, amount4) * -180.0 / Math.PI);
      return new float[]{value, value2};
   }

   static float wrap(float value) {
      float value2 = value % 360.0F;
      if (value2 >= 180.0F) {
         value2 -= 360.0F;
      } else if (value2 < -180.0F) {
         value2 += 360.0F;
      }

      return value2;
   }

   static double clamp(double amount, double amount2, double amount3) {
      return amount3 < amount ? amount : Math.min(amount2, amount3);
   }

   private static float clamp(float value, float value2, float value3) {
      return value3 < value ? value : Math.min(value2, value3);
   }

   private static Vec3 interpolate(Vec3 vec3, Vec3 vec32, double amount) {
      return new Vec3(
         amount * (vec32.xCoord - vec3.xCoord) + vec3.xCoord,
         amount * (vec32.yCoord - vec3.yCoord) + vec3.yCoord,
         (vec32.zCoord - vec3.zCoord) * amount + vec3.zCoord
      );
   }

   private static double distance(Vec3 vec3, Vec3 vec32) {
      double amount = vec3.xCoord - vec32.xCoord;
      double amount2 = vec3.yCoord - vec32.yCoord;
      double amount3 = vec3.zCoord - vec32.zCoord;
      return Math.sqrt(amount3 * amount3 + (amount * amount + amount2 * amount2));
   }

   private static float magnitude(float value, float value2) {
      return (float)Math.sqrt((double)value * value + (double)value2 * value2);
   }

   private static int tieHash(int index, long time) {
      int index2 = index + (int)time;
      index2 ^= index2 >>> 16;
      index2 *= 73244475;
      index2 ^= index2 >>> 16;
      index2 *= 73244475;
      return index2 ^ index2 >>> 16;
   }

   private static final class Candidate {
      Vec3 point;
      boolean enabled;

      Candidate() {
      }
   }

   private static final class Score {
      double distance;
      float health = Float.MAX_VALUE;
      float angle;
      int hurtTime = Integer.MAX_VALUE;
      int tieBreak;

      Score(double amount, float value) {
         this.distance = amount;
         this.angle = value;
      }
   }
}
