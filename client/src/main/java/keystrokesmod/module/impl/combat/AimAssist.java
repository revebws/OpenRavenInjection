package keystrokesmod.module.impl.combat;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.TickEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.combat.slinky.SlinkyAimAssist;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import org.lwjgl.input.Mouse;

public class AimAssist extends Module {
   private SliderSetting mode;
   private SliderSetting ravenMode;
   private SliderSetting aimAxis;
   private SliderSetting speed;
   private SliderSetting verticalSpeed;
   private SliderSetting multipointHorizontal;
   private SliderSetting multipointVertical;
   private SliderSetting randomization;
   private SliderSetting fov;
   private SliderSetting range;
   private SliderSetting sortMode;
   private ButtonSetting aimInvis;
   private ButtonSetting ignoreManualAim;
   private ButtonSetting clickAim;
   private ButtonSetting ignoreTeammates;
   private ButtonSetting ignoreBehindWalls;
   private ButtonSetting ignoreBehindEntities;
   private ButtonSetting stopWhenBreaking;
   private SliderSetting hoverDelay;
   private ButtonSetting weaponOnly;
   private ButtonSetting separateVerticalSpeed;
   private final SlinkyAimAssist slinky;
   private long miningStartTime = -1L;
   private boolean normalAimRunning;
   private boolean cameraInitialized;
   private EntityPlayerSP cameraPlayer;
   private float cameraYaw;
   private float cameraPitch;
   private float prevCameraYaw;
   private float prevCameraPitch;
   private String[] AIM_MODES = new String[]{"Raven", "Slinky"};
   private String[] RAVEN_MODES = new String[]{"Normal", "Silent"};
   private String[] AIM_AXIS_MODES = new String[]{"Both", "Vertical", "Horizontal"};
   private String[] SORT_MODES = new String[]{"Health", "Angle", "Hurt time", "Distance"};

   public AimAssist() {
      super("Aim Assist", category.combat);
      this.liteModule = true;
      this.registerSetting(this.mode = new SliderSetting("Mode", 0, this.AIM_MODES));
      this.registerSetting(this.ravenMode = new SliderSetting("Raven mode", 0, this.RAVEN_MODES, "Mode"));
      this.registerSetting(this.aimAxis = new SliderSetting("Axis", 0, this.AIM_AXIS_MODES));
      this.registerSetting(this.speed = new SliderSetting("Speed", 10.0, 1.0, 30.0, 1.0));
      this.registerSetting(this.verticalSpeed = new SliderSetting("Vertical speed", 10.0, 1.0, 30.0, 1.0));
      this.registerSetting(this.multipointHorizontal = new SliderSetting("Multipoint horizontal", "%", 0.0, 0.0, 100.0, 1.0));
      this.registerSetting(this.multipointVertical = new SliderSetting("Multipoint vertical", "%", 0.0, 0.0, 100.0, 1.0));
      this.registerSetting(this.randomization = new SliderSetting("Randomization", "%", 50.0, 0.0, 100.0, 1.0));
      this.registerSetting(this.fov = new SliderSetting("FOV", 90.0, 15.0, 360.0, 1.0));
      this.registerSetting(this.range = new SliderSetting("Range", 4.5, 0.0, 5.0, 0.1));
      this.registerSetting(this.hoverDelay = new SliderSetting("Hover delay", " ms", 100.0, 0.0, 500.0, 10.0));
      this.registerSetting(this.sortMode = new SliderSetting("Sort", 1, this.SORT_MODES));
      this.registerSetting(this.ignoreManualAim = new ButtonSetting("Ignore manual aim", false));
      this.registerSetting(this.ignoreBehindWalls = new ButtonSetting("Ignore behind walls", false));
      this.registerSetting(this.ignoreBehindEntities = new ButtonSetting("Ignore behind entities", false));
      this.registerSetting(this.aimInvis = new ButtonSetting("Aim invis", false));
      this.registerSetting(this.clickAim = new ButtonSetting("Require mouse", true));
      this.registerSetting(this.ignoreTeammates = new ButtonSetting("Ignore teammates", true));
      this.registerSetting(this.stopWhenBreaking = new ButtonSetting("Stop when breaking", false));
      this.registerSetting(this.weaponOnly = new ButtonSetting("Weapon only", false));
      this.registerSetting(this.separateVerticalSpeed = new ButtonSetting("Separate vertical speed", false));
      this.slinky = new SlinkyAimAssist(this.ignoreTeammates);

      for (Setting setting : this.slinky.settings()) {
         this.registerSetting(setting);
      }

      this.guiUpdate();
   }

   @Override
   public String getInfo() {
      return this.isSlinky() ? this.slinky.info() : this.RAVEN_MODES[(int)this.ravenMode.getInput()];
   }

   @Override
   public void guiUpdate() {
      boolean flag = this.isRavenMode(0);
      boolean normalMode = this.isSlinky();
      if (!flag) {
         this.stopNormalAim();
      }

      if (!normalMode) {
         this.slinky.reset();
      }

      this.ravenMode.setVisible(!normalMode, this);

      for (Setting setting : new Setting[]{
         this.aimAxis,
         this.speed,
         this.multipointHorizontal,
         this.multipointVertical,
         this.randomization,
         this.fov,
         this.range,
         this.sortMode,
         this.ignoreBehindWalls,
         this.ignoreBehindEntities,
         this.aimInvis,
         this.clickAim,
         this.stopWhenBreaking,
         this.weaponOnly
      }) {
         setting.setVisible(!normalMode, this);
      }

      this.ignoreManualAim.setVisible(flag, this);
      this.hoverDelay.setVisible(!normalMode && this.stopWhenBreaking.isToggled(), this);
      boolean verticalEnabled = !normalMode && this.aimAxis.getInput() != 2.0;
      this.separateVerticalSpeed.setVisible(verticalEnabled, this);
      this.verticalSpeed.setVisible(this.separateVerticalSpeed.isToggled() && verticalEnabled, this);
      this.slinky.guiUpdate(this, normalMode);
   }

   @Override
   public void onSlide(SliderSetting sliderSetting) {
      if (sliderSetting == this.mode || sliderSetting == this.ravenMode || sliderSetting == this.aimAxis) {
         this.guiUpdate();
      }

      this.slinky.onSlide(sliderSetting);
   }

   private boolean isSlinky() {
      return this.mode.getInput() == 1.0;
   }

   private boolean isRavenMode(int index) {
      return !this.isSlinky() && (int)this.ravenMode.getInput() == index;
   }

   private boolean slinkyBlocked() {
      return ModuleManager.bedAura != null && ModuleManager.bedAura.shouldOverrideMouseOver()
         || ModuleManager.killAura != null && ModuleManager.killAura.isEnabled() && KillAura.target != null;
   }

   public EntityPlayer getSlinkyTarget() {
      return this.isEnabled() && this.isSlinky() ? this.slinky.currentTarget() : null;
   }

   @SubscribeEvent
   public void onClientTick(TickEvent.ClientTickEvent clientTickEvent) {
      if (clientTickEvent.phase == TickEvent.Phase.END && this.isSlinky()) {
         this.slinky.onTick(this.slinkyBlocked());
      }
   }

   @SubscribeEvent
   public void onRenderTick(TickEvent.RenderTickEvent renderTickEvent) {
      if (renderTickEvent.phase == TickEvent.Phase.END && this.isSlinky()) {
         this.slinky.onFrame(renderTickEvent.renderTickTime);
      }
   }

   @Override
   public void onDisable() {
      this.slinky.reset();
      this.stopNormalAim();
      this.miningStartTime = -1L;
   }

   @Override
   public void guiButtonToggled(ButtonSetting setting) {
      if (setting == this.ignoreManualAim && !this.ignoreManualAim.isToggled()) {
         this.releaseDetachedCamera();
      }

      if (setting == this.separateVerticalSpeed || setting == this.stopWhenBreaking) {
         this.guiUpdate();
      }
   }

   public boolean handleMouseInput(EntityPlayerSP player, float yaw, float pitch) {
      if (!this.shouldIgnoreManualAim()) {
         this.releaseDetachedCamera();
         return false;
      }

      if (!this.cameraInitialized || this.cameraPlayer != player) {
         this.cameraPlayer = player;
         this.cameraYaw = player.rotationYaw;
         this.cameraPitch = player.rotationPitch;
         this.prevCameraYaw = player.prevRotationYaw;
         this.prevCameraPitch = player.prevRotationPitch;
         this.cameraInitialized = true;
      }

      float aimYaw = player.rotationYaw;
      float aimPitch = player.rotationPitch;
      float prevAimYaw = player.prevRotationYaw;
      float prevAimPitch = player.prevRotationPitch;
      player.rotationYaw = this.cameraYaw;
      player.rotationPitch = this.cameraPitch;
      player.prevRotationYaw = this.prevCameraYaw;
      player.prevRotationPitch = this.prevCameraPitch;
      player.setAngles(yaw, pitch);
      this.cameraYaw = player.rotationYaw;
      this.cameraPitch = player.rotationPitch;
      this.prevCameraYaw = player.prevRotationYaw;
      this.prevCameraPitch = player.prevRotationPitch;
      player.rotationYaw = aimYaw;
      player.rotationPitch = aimPitch;
      player.prevRotationYaw = prevAimYaw;
      player.prevRotationPitch = prevAimPitch;
      return true;
   }

   public boolean isDetachedCameraActive() {
      return this.shouldIgnoreManualAim() && this.cameraInitialized && this.cameraPlayer == mc.thePlayer && mc.getRenderViewEntity() == this.cameraPlayer;
   }

   public float getCameraYaw() {
      return this.cameraYaw;
   }

   public float getCameraPitch() {
      return this.cameraPitch;
   }

   public float getPrevCameraYaw() {
      return this.prevCameraYaw;
   }

   public float getPrevCameraPitch() {
      return this.prevCameraPitch;
   }

   private boolean shouldIgnoreManualAim() {
      return this.isEnabled() && this.normalAimRunning && this.isRavenMode(0) && this.ignoreManualAim.isToggled();
   }

   private void beginNormalAim() {
      this.normalAimRunning = true;
      if (this.ignoreManualAim.isToggled() && mc.thePlayer != null && (!this.cameraInitialized || this.cameraPlayer != mc.thePlayer)) {
         this.cameraPlayer = mc.thePlayer;
         this.cameraYaw = this.cameraPlayer.rotationYaw;
         this.cameraPitch = this.cameraPlayer.rotationPitch;
         this.prevCameraYaw = this.cameraPlayer.prevRotationYaw;
         this.prevCameraPitch = this.cameraPlayer.prevRotationPitch;
         this.cameraInitialized = true;
      }
   }

   private void stopNormalAim() {
      this.normalAimRunning = false;
      this.releaseDetachedCamera();
   }

   private void releaseDetachedCamera() {
      this.cameraInitialized = false;
      this.cameraPlayer = null;
   }

   public Entity getAimAssistTarget() {
      if (Utils.nullCheck() && (ModuleManager.bedAura == null || !ModuleManager.bedAura.shouldOverrideMouseOver())) {
         if (ModuleManager.killAura != null && ModuleManager.killAura.isEnabled() && KillAura.target != null) {
            return null;
         } else if (this.isSlinky()) {
            return this.slinky.targetActive() ? this.slinky.currentTarget() : null;
         } else {
            return !this.conditionsMet() ? null : this.getEnemy(this.isRavenMode(1));
         }
      } else {
         return null;
      }
   }

   @SubscribeEvent(priority = EventPriority.NORMAL)
   public void onClientRotation(ClientRotationEvent e) {
      if (ModuleManager.bedAura == null || !ModuleManager.bedAura.shouldOverrideMouseOver()) {
         if (ModuleManager.killAura == null || !ModuleManager.killAura.isEnabled() || KillAura.target == null) {
            if (this.isSlinky()) {
               this.slinky.onClientRotation(e);
            } else if (this.isRavenMode(1) && this.conditionsMet()) {
               Entity en = this.getEnemy(true);
               if (en != null) {
                  int speedVal = (int)this.speed.getInput();
                  int vSpeedVal = this.separateVerticalSpeed.isToggled() ? (int)this.verticalSpeed.getInput() : speedVal;
                  double multipointH = this.multipointHorizontal.getInput();
                  double multipointV = this.multipointVertical.getInput();
                  float randomizationPercent = (float)this.randomization.getInput();
                  boolean useBackup = this.ignoreBehindWalls.isToggled() || this.ignoreBehindEntities.isToggled();
                  float[] rot = RotationHelper.get()
                     .getRotationsToTarget(
                        en,
                        e,
                        speedVal,
                        vSpeedVal,
                        multipointH,
                        multipointV,
                        randomizationPercent,
                        useBackup,
                        this.range.getInput(),
                        !this.ignoreBehindWalls.isToggled(),
                        !this.ignoreBehindEntities.isToggled()
                     );
                  if (rot != null) {
                     int aimAxisMode = (int)this.aimAxis.getInput();
                     if (aimAxisMode != 1) {
                        RotationHelper.get().forceMovementFix = true;
                        e.yaw = rot[0];
                     }

                     if (aimAxisMode != 2) {
                        e.pitch = rot[1];
                     }
                  }
               }
            }
         }
      }
   }

   @Override
   public void onUpdate() {
      if (ModuleManager.killAura != null && ModuleManager.killAura.isEnabled() && KillAura.target != null) {
         this.stopNormalAim();
      } else if (this.isRavenMode(0) && this.conditionsMet()) {
         Entity en = this.getEnemy(false);
         if (en == null) {
            this.stopNormalAim();
         } else {
            int speedVal = (int)this.speed.getInput();
            int vSpeedVal = this.separateVerticalSpeed.isToggled() ? (int)this.verticalSpeed.getInput() : speedVal;
            double multipointH = this.multipointHorizontal.getInput();
            double multipointV = this.multipointVertical.getInput();
            float randomizationPercent = (float)this.randomization.getInput();
            boolean useBackup = this.ignoreBehindWalls.isToggled() || this.ignoreBehindEntities.isToggled();
            float[] rot = RotationHelper.get()
               .getRotationsToTarget(
                  en,
                  speedVal,
                  vSpeedVal,
                  multipointH,
                  multipointV,
                  randomizationPercent,
                  useBackup,
                  this.range.getInput(),
                  !this.ignoreBehindWalls.isToggled(),
                  !this.ignoreBehindEntities.isToggled()
               );
            if (rot == null) {
               this.stopNormalAim();
            } else {
               this.beginNormalAim();
               int aimAxisMode = (int)this.aimAxis.getInput();
               if (aimAxisMode != 1) {
                  mc.thePlayer.rotationYaw = rot[0];
               }

               if (aimAxisMode != 2) {
                  mc.thePlayer.rotationPitch = rot[1];
               }
            }
         }
      } else {
         this.stopNormalAim();
      }
   }

   private Entity getEnemy(boolean silentMode) {
      int fovVal = (int)this.fov.getInput();
      float viewYaw = mc.thePlayer.rotationYaw;
      if (silentMode) {
         Float serverYaw = RotationHelper.get().getServerYaw();
         if (serverYaw != null) {
            viewYaw = serverYaw;
         }
      }

      boolean visibilityCheck = this.ignoreBehindWalls.isToggled() || this.ignoreBehindEntities.isToggled();
      List<EntityPlayer> candidates = visibilityCheck ? new ArrayList<>() : null;
      EntityPlayer best = null;
      double bestPriority = 0.0;
      double bestDistance = 0.0;
      int ordering = (int)this.sortMode.getInput();

      for (EntityPlayer entityPlayer : mc.theWorld.playerEntities) {
         if (entityPlayer != mc.thePlayer
            && entityPlayer.deathTime == 0
            && !Utils.isFriended(entityPlayer)
            && (!this.ignoreTeammates.isToggled() || !Utils.isTeammate(entityPlayer))
            && (this.aimInvis.isToggled() || !entityPlayer.isInvisible())
            && !(RotationUtils.distanceSqFromEyeToClosestOnAABB(entityPlayer) > this.range.getInput() * this.range.getInput())
            && !AntiBot.isBot(entityPlayer)) {
            if (fovVal != 360) {
               float angleToEntity = RotationUtils.angle(entityPlayer.posX, entityPlayer.posZ);
               if (!Utils.inFov(viewYaw, fovVal, angleToEntity)) {
                  continue;
               }
            }

            if (visibilityCheck) {
               candidates.add(entityPlayer);
            } else {
               double distance = mc.thePlayer.getDistanceSqToEntity(entityPlayer);
               double priority = this.targetPriority(entityPlayer, ordering, distance);
               int comparison = Double.compare(priority, bestPriority);
               if (best == null || comparison < 0 || comparison == 0 && Double.compare(distance, bestDistance) < 0) {
                  best = entityPlayer;
                  bestPriority = priority;
                  bestDistance = distance;
               }
            }
         }
      }

      if (!visibilityCheck) {
         return best;
      }

      if (candidates.isEmpty()) {
         return null;
      }

      candidates.sort((switch ((int)this.sortMode.getInput()) {
         case 0 -> Comparator.<EntityPlayer>comparingDouble(p -> p.getHealth() + p.getAbsorptionAmount());
         case 1 -> Comparator.<EntityPlayer>comparingDouble(p -> {
            double yawDelta = Math.abs(Utils.aimDifference(p, false));
            double pitchDelta = Math.abs(Utils.pitchDifference(p, false));
            return yawDelta + pitchDelta;
         });
         case 2 -> Comparator.<EntityPlayer>comparingInt(p -> p.hurtTime);
         case 3 -> Comparator.<EntityPlayer>comparingDouble(p -> mc.thePlayer.getDistanceSqToEntity(p));
         default -> Comparator.<EntityPlayer>comparingDouble(p -> {
            double yawDelta = Math.abs(Utils.aimDifference(p, false));
            double pitchDelta = Math.abs(Utils.pitchDifference(p, false));
            return yawDelta + pitchDelta;
         });
      }).thenComparingDouble(p -> mc.thePlayer.getDistanceSqToEntity(p)));
      if (!this.ignoreBehindWalls.isToggled() && !this.ignoreBehindEntities.isToggled()) {
         return candidates.get(0);
      }

      double multipointH = this.multipointHorizontal.getInput();
      double multipointV = this.multipointVertical.getInput();
      double rangeVal = this.range.getInput();
      boolean allowThroughBlocks = !this.ignoreBehindWalls.isToggled();
      boolean allowThroughEntities = !this.ignoreBehindEntities.isToggled();

      for (EntityPlayer candidate : candidates) {
         if (RotationUtils.hasValidAimPoint(candidate, multipointH, multipointV, rangeVal, allowThroughBlocks, allowThroughEntities)) {
            return candidate;
         }
      }

      return null;
   }

   private double targetPriority(EntityPlayer player, int ordering, double distance) {
      return switch (ordering) {
         case 0 -> player.getHealth() + player.getAbsorptionAmount();
         default -> Math.abs(Utils.aimDifference(player, false)) + Math.abs(Utils.pitchDifference(player, false));
         case 2 -> player.hurtTime;
         case 3 -> distance;
      };
   }

   private boolean conditionsMet() {
      if (mc.currentScreen != null || !mc.inGameHasFocus) {
         return false;
      }

      if (this.weaponOnly.isToggled() && !Utils.holdingWeapon()) {
         return false;
      }

      if (this.clickAim.isToggled() && !Mouse.isButtonDown(0)) {
         return false;
      }

      if (this.stopWhenBreaking.isToggled() && Utils.isMining()) {
         if (this.miningStartTime == -1L) {
            this.miningStartTime = System.currentTimeMillis();
         }

         long elapsed = System.currentTimeMillis() - this.miningStartTime;
         if (elapsed >= this.hoverDelay.getInput()) {
            return false;
         }
      } else {
         this.miningStartTime = -1L;
      }

      return true;
   }
}
