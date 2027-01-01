package keystrokesmod.helper;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.event.GameTickEvent;
import keystrokesmod.event.JumpEvent;
import keystrokesmod.event.PostPlayerInputEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.StrafeEvent;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.client.Settings;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;

public class RotationHelper {
   private static RotationHelper INSTANCE = new RotationHelper();
   private Float serverYaw = null;
   private Float serverPitch = null;
   private boolean setRotations = false;
   private boolean serverRelativeMovement;
   private Object rotationOwner;
   public boolean forceMovementFix = false;
   private float savedYaw;
   private float savedPitch;
   private float savedPrevYaw;
   private float savedPrevPitch;
   private float savedHeadYaw;
   private float savedPrevHeadYaw;
   private boolean swappedHead;
   public boolean swappedForMouseOver;
   private boolean rotationsUpdatedThisTick = false;
   private boolean needsArmYawUpdate = false;
   private Minecraft mc = Minecraft.getMinecraft();

   public static float unwrapYaw(float yaw, float prevYaw) {
      return prevYaw + (((yaw - prevYaw + 180.0F) % 360.0F + 360.0F) % 360.0F - 180.0F);
   }

   public float[] getRotationsToTarget(Entity target, ClientRotationEvent e, float smoothingFactor) {
      if (target != null && this.mc.thePlayer != null) {
         float baseYaw = e.yaw != null ? e.yaw : RotationUtils.serverRotations[0];
         float basePitch = e.pitch != null ? e.pitch : RotationUtils.serverRotations[1];
         float[] rot = RotationUtils.getRotations(target, baseYaw, basePitch);
         if (rot == null) {
            return null;
         }

         float factor = Math.max(1.0F, smoothingFactor);
         float yaw = baseYaw + MathHelper.wrapAngleTo180_float(rot[0] - baseYaw) / factor;
         float pitch = basePitch + (rot[1] - basePitch) / factor;
         return new float[]{yaw, pitch};
      } else {
         return null;
      }
   }

   public float[] getRotationsToTarget(Entity target, float smoothingFactor) {
      if (target != null && this.mc.thePlayer != null) {
         float baseYaw = this.mc.thePlayer.rotationYaw;
         float basePitch = this.mc.thePlayer.rotationPitch;
         float[] rot = RotationUtils.getRotations(target, baseYaw, basePitch);
         if (rot == null) {
            return null;
         }

         float factor = Math.max(1.0F, smoothingFactor);
         float yaw = baseYaw + MathHelper.wrapAngleTo180_float(rot[0] - baseYaw) / factor;
         float pitch = basePitch + (rot[1] - basePitch) / factor;
         return new float[]{yaw, pitch};
      } else {
         return null;
      }
   }

   public float[] getRotationsToTarget(Entity target, ClientRotationEvent e, int speed) {
      return this.getRotationsToTarget(target, e, speed, 0.0, 0.0, 0.0F);
   }

   public float[] getRotationsToTarget(
      Entity target, ClientRotationEvent e, int speed, double horizontalMultipoint, double verticalMultipoint, float randomizationPercent
   ) {
      return this.getRotationsToTarget(target, e, speed, horizontalMultipoint, verticalMultipoint, randomizationPercent, false, 10.0);
   }

   public float[] getRotationsToTarget(
      Entity target,
      ClientRotationEvent e,
      int speed,
      double horizontalMultipoint,
      double verticalMultipoint,
      float randomizationPercent,
      boolean useBackupPoints,
      double range
   ) {
      return this.getRotationsToTarget(target, e, speed, horizontalMultipoint, verticalMultipoint, randomizationPercent, useBackupPoints, range, false, true);
   }

   public float[] getRotationsToTarget(
      Entity target,
      ClientRotationEvent e,
      int speed,
      double horizontalMultipoint,
      double verticalMultipoint,
      float randomizationPercent,
      boolean useBackupPoints,
      double range,
      boolean allowThroughBlocks,
      boolean allowThroughEntities
   ) {
      return this.getRotationsToTarget(
         target,
         e,
         speed,
         horizontalMultipoint,
         verticalMultipoint,
         randomizationPercent,
         useBackupPoints,
         range,
         allowThroughBlocks,
         allowThroughEntities,
         false
      );
   }

   public float[] getRotationsToTarget(
      Entity target,
      ClientRotationEvent e,
      int speed,
      double horizontalMultipoint,
      double verticalMultipoint,
      float randomizationPercent,
      boolean useBackupPoints,
      double range,
      boolean allowThroughBlocks,
      boolean allowThroughEntities,
      boolean ignoreOpenFenceGates
   ) {
      return this.getRotationsToTarget(
         target,
         e,
         speed,
         speed,
         horizontalMultipoint,
         verticalMultipoint,
         randomizationPercent,
         useBackupPoints,
         range,
         allowThroughBlocks,
         allowThroughEntities,
         ignoreOpenFenceGates
      );
   }

   public float[] getRotationsToTarget(Entity target, ClientRotationEvent e, int speed, int verticalSpeed) {
      return this.getRotationsToTarget(target, e, speed, verticalSpeed, 0.0, 0.0, 0.0F);
   }

   public float[] getRotationsToTarget(
      Entity target, ClientRotationEvent e, int speed, int verticalSpeed, double horizontalMultipoint, double verticalMultipoint, float randomizationPercent
   ) {
      return this.getRotationsToTarget(target, e, speed, verticalSpeed, horizontalMultipoint, verticalMultipoint, randomizationPercent, false, 10.0);
   }

   public float[] getRotationsToTarget(
      Entity target,
      ClientRotationEvent e,
      int speed,
      int verticalSpeed,
      double horizontalMultipoint,
      double verticalMultipoint,
      float randomizationPercent,
      boolean useBackupPoints,
      double range
   ) {
      return this.getRotationsToTarget(
         target, e, speed, verticalSpeed, horizontalMultipoint, verticalMultipoint, randomizationPercent, useBackupPoints, range, false, true
      );
   }

   public float[] getRotationsToTarget(
      Entity target,
      ClientRotationEvent e,
      int speed,
      int verticalSpeed,
      double horizontalMultipoint,
      double verticalMultipoint,
      float randomizationPercent,
      boolean useBackupPoints,
      double range,
      boolean allowThroughBlocks,
      boolean allowThroughEntities
   ) {
      return this.getRotationsToTarget(
         target,
         e,
         speed,
         verticalSpeed,
         horizontalMultipoint,
         verticalMultipoint,
         randomizationPercent,
         useBackupPoints,
         range,
         allowThroughBlocks,
         allowThroughEntities,
         false
      );
   }

   public float[] getRotationsToTarget(
      Entity target,
      ClientRotationEvent e,
      int speed,
      int verticalSpeed,
      double horizontalMultipoint,
      double verticalMultipoint,
      float randomizationPercent,
      boolean useBackupPoints,
      double range,
      boolean allowThroughBlocks,
      boolean allowThroughEntities,
      boolean ignoreOpenFenceGates
   ) {
      if (target != null && this.mc.thePlayer != null) {
         float baseYaw = e.yaw != null ? e.yaw : RotationUtils.serverRotations[0];
         float basePitch = e.pitch != null ? e.pitch : RotationUtils.serverRotations[1];
         float[] rot = useBackupPoints
            ? RotationUtils.getRotationsWithBackup(
               target, horizontalMultipoint, verticalMultipoint, baseYaw, basePitch, range, allowThroughBlocks, allowThroughEntities, ignoreOpenFenceGates
            )
            : RotationUtils.getRotations(target, horizontalMultipoint, verticalMultipoint, baseYaw, basePitch);
         return rot == null ? null : smoothRotations(baseYaw, basePitch, rot[0], rot[1], speed, verticalSpeed, randomizationPercent);
      } else {
         return null;
      }
   }

   public float[] getRotationsToTarget(Entity target, int speed) {
      return this.getRotationsToTarget(target, speed, 0.0, 0.0, 0.0F);
   }

   public float[] getRotationsToTarget(Entity target, int speed, double horizontalMultipoint, double verticalMultipoint, float randomizationPercent) {
      return this.getRotationsToTarget(target, speed, horizontalMultipoint, verticalMultipoint, randomizationPercent, false, 10.0);
   }

   public float[] getRotationsToTarget(
      Entity target, int speed, double horizontalMultipoint, double verticalMultipoint, float randomizationPercent, boolean useBackupPoints, double range
   ) {
      return this.getRotationsToTarget(target, speed, horizontalMultipoint, verticalMultipoint, randomizationPercent, useBackupPoints, range, false, true);
   }

   public float[] getRotationsToTarget(
      Entity target,
      int speed,
      double horizontalMultipoint,
      double verticalMultipoint,
      float randomizationPercent,
      boolean useBackupPoints,
      double range,
      boolean allowThroughBlocks,
      boolean allowThroughEntities
   ) {
      return this.getRotationsToTarget(
         target, speed, horizontalMultipoint, verticalMultipoint, randomizationPercent, useBackupPoints, range, allowThroughBlocks, allowThroughEntities, false
      );
   }

   public float[] getRotationsToTarget(
      Entity target,
      int speed,
      double horizontalMultipoint,
      double verticalMultipoint,
      float randomizationPercent,
      boolean useBackupPoints,
      double range,
      boolean allowThroughBlocks,
      boolean allowThroughEntities,
      boolean ignoreOpenFenceGates
   ) {
      return this.getRotationsToTarget(
         target,
         speed,
         speed,
         horizontalMultipoint,
         verticalMultipoint,
         randomizationPercent,
         useBackupPoints,
         range,
         allowThroughBlocks,
         allowThroughEntities,
         ignoreOpenFenceGates
      );
   }

   public float[] getRotationsToTarget(Entity target, int speed, int verticalSpeed) {
      return this.getRotationsToTarget(target, speed, verticalSpeed, 0.0, 0.0, 0.0F);
   }

   public float[] getRotationsToTarget(
      Entity target, int speed, int verticalSpeed, double horizontalMultipoint, double verticalMultipoint, float randomizationPercent
   ) {
      return this.getRotationsToTarget(target, speed, verticalSpeed, horizontalMultipoint, verticalMultipoint, randomizationPercent, false, 10.0);
   }

   public float[] getRotationsToTarget(
      Entity target,
      int speed,
      int verticalSpeed,
      double horizontalMultipoint,
      double verticalMultipoint,
      float randomizationPercent,
      boolean useBackupPoints,
      double range
   ) {
      return this.getRotationsToTarget(
         target, speed, verticalSpeed, horizontalMultipoint, verticalMultipoint, randomizationPercent, useBackupPoints, range, false, true
      );
   }

   public float[] getRotationsToTarget(
      Entity target,
      int speed,
      int verticalSpeed,
      double horizontalMultipoint,
      double verticalMultipoint,
      float randomizationPercent,
      boolean useBackupPoints,
      double range,
      boolean allowThroughBlocks,
      boolean allowThroughEntities
   ) {
      return this.getRotationsToTarget(
         target,
         speed,
         verticalSpeed,
         horizontalMultipoint,
         verticalMultipoint,
         randomizationPercent,
         useBackupPoints,
         range,
         allowThroughBlocks,
         allowThroughEntities,
         false
      );
   }

   public float[] getRotationsToTarget(
      Entity target,
      int speed,
      int verticalSpeed,
      double horizontalMultipoint,
      double verticalMultipoint,
      float randomizationPercent,
      boolean useBackupPoints,
      double range,
      boolean allowThroughBlocks,
      boolean allowThroughEntities,
      boolean ignoreOpenFenceGates
   ) {
      if (target != null && this.mc.thePlayer != null) {
         float baseYaw = this.mc.thePlayer.rotationYaw;
         float basePitch = this.mc.thePlayer.rotationPitch;
         float[] rot = useBackupPoints
            ? RotationUtils.getRotationsWithBackup(
               target, horizontalMultipoint, verticalMultipoint, baseYaw, basePitch, range, allowThroughBlocks, allowThroughEntities, ignoreOpenFenceGates
            )
            : RotationUtils.getRotations(target, horizontalMultipoint, verticalMultipoint, baseYaw, basePitch);
         return rot == null ? null : smoothRotations(baseYaw, basePitch, rot[0], rot[1], speed, verticalSpeed, randomizationPercent);
      } else {
         return null;
      }
   }

   private static float[] smoothRotations(
      float baseYaw, float basePitch, float targetYaw, float targetPitch, int speed, int verticalSpeed, float randomizationPercent
   ) {
      if (speed == verticalSpeed) {
         return RotationUtils.smoothRotation(baseYaw, basePitch, targetYaw, targetPitch, speed, randomizationPercent);
      }

      float yaw = RotationUtils.smoothRotation(baseYaw, basePitch, targetYaw, basePitch, speed, randomizationPercent)[0];
      float pitch = RotationUtils.smoothRotation(baseYaw, basePitch, baseYaw, targetPitch, verticalSpeed, randomizationPercent)[1];
      return new float[]{yaw, pitch};
   }

   public void updateServerRotations() {
      if (this.mc.thePlayer != null) {
         if (!this.rotationsUpdatedThisTick) {
            this.rotationsUpdatedThisTick = true;
            ClientRotationEvent event = new ClientRotationEvent(this.serverYaw, this.serverPitch);
            NativeEvents.EVENT_BUS.post(event);
            this.serverYaw = event.yaw;
            this.serverPitch = event.pitch;
            this.serverRelativeMovement = event.hasServerRelativeMovement();
            this.rotationOwner = event.getRotationOwner();
            if (this.serverYaw != null || this.serverPitch != null) {
               if (!event.hasExactRotations()) {
                  if (this.serverYaw != null && Math.abs(this.serverYaw - this.mc.thePlayer.rotationYaw) >= 1.0F) {
                     int randomFactor = (int)Settings.randomYawFactor.getInput();
                     if (randomFactor != 0) {
                        int n13 = randomFactor * 100 + Utils.randomizeInt(-30, 30);
                        this.serverYaw = this.serverYaw + Utils.randomizeInt(-n13, n13) / 100.0F;
                     }
                  }

                  float[] fixed = RotationUtils.fixRotation(
                     this.serverYaw == null ? this.mc.thePlayer.rotationYaw : this.serverYaw,
                     this.serverPitch == null ? this.mc.thePlayer.rotationPitch : this.serverPitch,
                     RotationUtils.serverRotations[0],
                     RotationUtils.serverRotations[1]
                  );
                  this.serverYaw = fixed[0];
                  this.serverPitch = fixed[1];
               }

               if (this.serverYaw != this.mc.thePlayer.rotationYaw && (event.yaw == null || !event.yaw.isNaN())) {
                  this.setRotations = true;
               }

               if (this.serverPitch != this.mc.thePlayer.rotationPitch && (event.pitch == null || !event.pitch.isNaN())) {
                  this.setRotations = true;
               }
            }
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onPreUpdate(PreUpdateEvent e) {
      this.updateServerRotations();
   }

   @SubscribeEvent
   public void onPreMotion(PreMotionEvent e) {
      if (this.setRotations) {
         if (this.serverYaw != null && !this.serverYaw.isNaN()) {
            e.setYaw(this.serverYaw);
         }

         if (this.serverPitch != null && !this.serverPitch.isNaN()) {
            e.setPitch(this.serverPitch);
         }
      }
   }

   @SubscribeEvent
   public void onRunTick(GameTickEvent e) {
      if (this.setRotations && this.serverYaw != null && this.mc.thePlayer != null) {
         float serverYawVal = RotationUtils.serverRotations[0];
         float unwrapped = unwrapYaw(MathHelper.wrapAngleTo180_float(this.mc.thePlayer.rotationYaw), serverYawVal);
         this.mc.thePlayer.rotationYaw = unwrapped;
         this.mc.thePlayer.prevRotationYaw = unwrapped;
      }

      this.serverYaw = this.serverPitch = null;
      this.setRotations = this.forceMovementFix = false;
      this.serverRelativeMovement = false;
      this.rotationOwner = null;
      this.rotationsUpdatedThisTick = false;
      this.swappedForMouseOver = false;
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onRenderWorld(RenderWorldLastEvent e) {
      if (this.setRotations && this.mc.thePlayer != null) {
         this.mc.thePlayer.prevRenderArmYaw = this.mc.thePlayer.rotationYaw;
         this.mc.thePlayer.renderArmYaw = this.mc.thePlayer.rotationYaw;
      }
   }

   public boolean isActive() {
      return this.setRotations && (this.serverYaw != null || this.serverPitch != null);
   }

   public boolean changesRenderedArm() {
      return this.setRotations;
   }

   public void beginSwap(Entity e, float yaw, float pitch, boolean swapPitch) {
      this.savedYaw = e.rotationYaw;
      this.savedPrevYaw = e.prevRotationYaw;
      this.savedPitch = e.rotationPitch;
      this.savedPrevPitch = e.prevRotationPitch;
      e.rotationYaw = yaw;
      e.prevRotationYaw = yaw;
      this.swappedHead = e instanceof EntityLivingBase;
      if (e instanceof EntityLivingBase living) {
         this.savedHeadYaw = living.rotationYawHead;
         this.savedPrevHeadYaw = living.prevRotationYawHead;
         living.rotationYawHead = living.prevRotationYawHead = yaw;
      }

      if (swapPitch) {
         e.rotationPitch = pitch;
         e.prevRotationPitch = pitch;
      }
   }

   public void endSwap(Entity e) {
      e.rotationYaw = this.savedYaw;
      e.prevRotationYaw = this.savedPrevYaw;
      e.rotationPitch = this.savedPitch;
      e.prevRotationPitch = this.savedPrevPitch;
      if (this.swappedHead && e instanceof EntityLivingBase living) {
         living.rotationYawHead = this.savedHeadYaw;
         living.prevRotationYawHead = this.savedPrevHeadYaw;
      }

      this.swappedHead = false;
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onPostInput(PostPlayerInputEvent event) {
      if (this.fixMovement() && !this.serverRelativeMovement) {
         float yaw = this.serverYaw;
         float forward = this.mc.thePlayer.movementInput.moveForward;
         float strafe = this.mc.thePlayer.movementInput.moveStrafe;
         float inputScale = Math.max(Math.abs(forward), Math.abs(strafe));
         if (forward != 0.0F || strafe != 0.0F) {
            double angle = Math.toDegrees(getDirection(this.mc.thePlayer.rotationYaw, forward, strafe));
            float closestForward = 0.0F;
            float closestStrafe = 0.0F;
            float closestDifference = Float.MAX_VALUE;

            for (float pfRaw = -1.0F; pfRaw <= 1.0F; pfRaw++) {
               for (float psRaw = -1.0F; psRaw <= 1.0F; psRaw++) {
                  if (pfRaw != 0.0F || psRaw != 0.0F) {
                     float predictedForward = pfRaw * inputScale;
                     float predictedStrafe = psRaw * inputScale;
                     double predictedAngle = Math.toDegrees(getDirection(yaw, predictedForward, predictedStrafe));
                     double difference = Math.abs(MathHelper.wrapAngleTo180_double(angle - predictedAngle));
                     if (difference < closestDifference) {
                        closestDifference = (float)difference;
                        closestForward = predictedForward;
                        closestStrafe = predictedStrafe;
                     }
                  }
               }
            }

            this.mc.thePlayer.movementInput.moveForward = closestForward;
            this.mc.thePlayer.movementInput.moveStrafe = closestStrafe;
         }
      }
   }

   @SubscribeEvent
   public void onStrafe(StrafeEvent e) {
      if (this.fixMovement()) {
         e.setYaw(this.serverYaw);
      }
   }

   @SubscribeEvent
   public void onJump(JumpEvent e) {
      if (e.entity == this.mc.thePlayer && this.fixMovement()) {
         e.setYaw(this.serverYaw);
      }
   }

   public boolean fixMovement() {
      return this.serverRelativeMovement
         || (ModuleManager.movementFix != null && ModuleManager.movementFix.isEnabled() || this.forceMovementFix) && this.setRotations;
   }

   public boolean ownsServerRelativeMovement() {
      return this.serverRelativeMovement;
   }

   public void releaseServerRelativeMovement() {
      this.serverRelativeMovement = false;
   }

   public static double getDirection(float rotationYaw, double moveForward, double moveStrafing) {
      if (moveForward < 0.0) {
         rotationYaw += 180.0F;
      }

      float forward = 1.0F;
      if (moveForward < 0.0) {
         forward = -0.5F;
      } else if (moveForward > 0.0) {
         forward = 0.5F;
      }

      if (moveStrafing > 0.0) {
         rotationYaw -= 90.0F * forward;
      }

      if (moveStrafing < 0.0) {
         rotationYaw += 90.0F * forward;
      }

      return Math.toRadians(rotationYaw);
   }

   public static RotationHelper get() {
      return INSTANCE;
   }

   public void setRotations(float yaw, float pitch) {
      this.serverRelativeMovement = false;
      this.rotationOwner = null;
      this.serverYaw = yaw;
      this.serverPitch = pitch;
      this.setRotations = true;
   }

   public void claimRotations(Object owner, float yaw, float pitch, boolean correctedInput) {
      this.setRotations(yaw, pitch);
      this.rotationOwner = owner;
      this.serverRelativeMovement = correctedInput;
   }

   public boolean ownsRotations(Object owner) {
      return this.rotationOwner == owner && this.serverYaw != null;
   }

   public void releaseRotations(Object owner) {
      if (this.rotationOwner == owner) {
         this.rotationOwner = null;
         this.serverYaw = this.serverPitch = null;
         this.setRotations = this.forceMovementFix = this.serverRelativeMovement = false;
      }
   }

   public static void correctInput(PrePlayerInputEvent input, float visibleYaw, float movementYaw) {
      float forward = input.getForward();
      float strafe = input.getStrafe();
      if (forward != 0.0F || strafe != 0.0F) {
         float scale = Math.max(Math.abs(forward), Math.abs(strafe));
         double angle = Math.toDegrees(getDirection(visibleYaw, forward, strafe));
         float bestForward = 0.0F;
         float bestStrafe = 0.0F;
         double bestDifference = Double.POSITIVE_INFINITY;

         for (int f = -1; f <= 1; f++) {
            for (int s = -1; s <= 1; s++) {
               if (f != 0 || s != 0) {
                  double predicted = Math.toDegrees(getDirection(movementYaw, f, s));
                  double difference = Math.abs(MathHelper.wrapAngleTo180_double(angle - predicted));
                  if (difference < bestDifference) {
                     bestDifference = difference;
                     bestForward = f * scale;
                     bestStrafe = s * scale;
                  }
               }
            }
         }

         input.setForward(bestForward);
         input.setStrafe(bestStrafe);
      }
   }

   public void withRotations(float yaw, float pitch, Runnable action) {
      Float previousYaw = this.serverYaw;
      Float previousPitch = this.serverPitch;
      boolean previousSetRotations = this.setRotations;
      boolean previousServerRelativeMovement = this.serverRelativeMovement;
      Object previousOwner = this.rotationOwner;
      this.setRotations(yaw, pitch);

      try {
         action.run();
      } finally {
         this.serverYaw = previousYaw;
         this.serverPitch = previousPitch;
         this.setRotations = previousSetRotations;
         this.serverRelativeMovement = previousServerRelativeMovement;
         this.rotationOwner = previousOwner;
      }
   }

   public void setYaw(float yaw) {
      this.serverRelativeMovement = false;
      this.rotationOwner = null;
      this.serverYaw = yaw;
      this.setRotations = true;
   }

   public void setPitch(float pitch) {
      this.serverRelativeMovement = false;
      this.rotationOwner = null;
      this.serverPitch = pitch;
      this.setRotations = true;
   }

   public Float getServerYaw() {
      return this.serverYaw;
   }

   public Float getServerPitch() {
      return this.serverPitch;
   }
}
