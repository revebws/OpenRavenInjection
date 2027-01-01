package keystrokesmod.mixin.impl.entity;

import com.mojang.authlib.GameProfile;
import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.protocol.InClientVia;
import keystrokesmod.event.PostMotionEvent;
import keystrokesmod.event.PostUpdateEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.PreMovementPacketEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.PushOutOfBlocksEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.mixin.interfaces.IPlayerInputState;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.movement.NoSlow;
import keystrokesmod.module.impl.movement.Sprint;
import keystrokesmod.module.impl.movement.Timer;
import keystrokesmod.module.impl.player.Freecam;
import keystrokesmod.module.impl.player.Scaffold;
import keystrokesmod.utility.ModuleUtils;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.client.C03PacketPlayer.C04PacketPlayerPosition;
import net.minecraft.network.play.client.C03PacketPlayer.C05PacketPlayerLook;
import net.minecraft.network.play.client.C03PacketPlayer.C06PacketPlayerPosLook;
import net.minecraft.network.play.client.C0BPacketEntityAction.Action;
import net.minecraft.potion.Potion;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovementInput;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = EntityPlayerSP.class, priority = 900)
public abstract class MixinEntityPlayerSP extends AbstractClientPlayer {
   @Shadow
   public int sprintingTicksLeft;
   @Shadow
   protected int sprintToggleTimer;
   @Shadow
   public float prevTimeInPortal;
   @Shadow
   public float timeInPortal;
   @Shadow
   protected Minecraft mc;
   @Shadow
   public MovementInput movementInput;
   @Shadow
   private int horseJumpPowerCounter;
   @Shadow
   private float horseJumpPower;
   @Shadow
   private boolean serverSprintState;
   @Shadow
   @Final
   public NetHandlerPlayClient sendQueue;
   @Shadow
   private boolean serverSneakState;
   @Shadow
   private double lastReportedPosX;
   @Shadow
   private double lastReportedPosY;
   @Shadow
   private double lastReportedPosZ;
   @Shadow
   private float lastReportedYaw;
   @Shadow
   private float lastReportedPitch;
   @Shadow
   private int positionUpdateTicks;

   public MixinEntityPlayerSP(World p_i45074_1_, GameProfile p_i45074_2_) {
      super(p_i45074_1_, p_i45074_2_);
   }

   @Shadow
   @Override
   public abstract void setSprinting(boolean flag);

   @Shadow
   @Override
   public abstract void sendPlayerAbilities();

   @Shadow
   protected abstract boolean isCurrentViewEntity();

   @Shadow
   public abstract boolean isRidingHorse();

   @Shadow
   protected abstract void sendHorseJump();

   @Shadow
   @Override
   public abstract boolean isSneaking();

   @Inject(method = "onUpdate", at = @At("HEAD"), cancellable = true)
   private void onUpdatePre(CallbackInfo c) {
      if (!Utils.isLocalPlayerSubUpdate() && Timer.shouldSkipBaseLocalUpdate()) {
         this.syncPrevRenderStateToCurrent();
         c.cancel();
      } else if (!Utils.isLocalPlayerSubUpdate()) {
         if (this.worldObj.isBlockLoaded(new BlockPos(this.posX, 0.0, this.posZ))) {
            RotationUtils.prevRenderPitch = RotationUtils.renderPitch;
            RotationUtils.prevRenderYaw = RotationUtils.renderYaw;
            NativeEvents.EVENT_BUS.post(new PreUpdateEvent());
         }
      }
   }

   @Inject(method = "onUpdate", at = @At("RETURN"))
   private void onUpdatePost(CallbackInfo c) {
      if (!Utils.isLocalPlayerSubUpdate()) {
         if (this.worldObj.isBlockLoaded(new BlockPos(this.posX, 0.0, this.posZ))) {
            NativeEvents.EVENT_BUS.post(new PostUpdateEvent());
         }

         int extraUpdates = Timer.consumeExtraLocalUpdatesForBaseTick();
         if (extraUpdates > 0) {
            MixinEntityPlayerSP.InterpolationState interpolationState = this.captureInterpolationState();

            for (int i = 0; i < extraUpdates; i++) {
               Utils.beginLocalPlayerSubUpdate();

               try {
                  this.onUpdate();
               } finally {
                  Utils.endLocalPlayerSubUpdate();
               }
            }

            this.restoreInterpolationState(interpolationState);
         }
      }
   }

   @Inject(method = "pushOutOfBlocks", at = @At("HEAD"), cancellable = true)
   private void raven$pushOutOfBlocks(double x, double y, double z, CallbackInfoReturnable<Boolean> callback) {
      if ((Object)this == Minecraft.getMinecraft().thePlayer && NativeEvents.EVENT_BUS.listening(PushOutOfBlocksEvent.class)) {
         PushOutOfBlocksEvent event = new PushOutOfBlocksEvent();
         NativeEvents.EVENT_BUS.post(event);
         if (event.isCanceled()) {
            callback.setReturnValue(false);
         }
      }
   }

   @Overwrite
   public void onUpdateWalkingPlayer() {
      PreMotionEvent.setRotations = false;
      PreMotionEvent.setRenderYaw(false);
      RotationUtils.setFakeRotations = false;
      PreMotionEvent preMotionEvent = new PreMotionEvent(
         this.posX, this.getEntityBoundingBox().minY, this.posZ, this.rotationYaw, this.rotationPitch, this.onGround, this.isSprinting(), this.isSneaking()
      );
      NativeEvents.EVENT_BUS.post(preMotionEvent);
      RotationUtils.serverRotations = new float[]{preMotionEvent.getYaw(), preMotionEvent.getPitch()};
      boolean flag = preMotionEvent.isSprinting();
      if (flag != this.serverSprintState) {
         if (flag) {
            this.sendQueue.addToSendQueue(new C0BPacketEntityAction(this, Action.START_SPRINTING));
         } else {
            this.sendQueue.addToSendQueue(new C0BPacketEntityAction(this, Action.STOP_SPRINTING));
         }

         this.serverSprintState = flag;
      }

      boolean flag1 = preMotionEvent.isSneaking();
      if (flag1 != this.serverSneakState) {
         if (flag1) {
            this.sendQueue.addToSendQueue(new C0BPacketEntityAction(this, Action.START_SNEAKING));
         } else {
            this.sendQueue.addToSendQueue(new C0BPacketEntityAction(this, Action.STOP_SNEAKING));
         }

         this.serverSneakState = flag1;
      }

      NativeEvents.EVENT_BUS.post(new PreMovementPacketEvent());
      InClientVia.setHorizontalCollision(this.isCollidedHorizontally);
      if (this.isCurrentViewEntity() || Freecam.freeEntity != null) {
         if (PreMotionEvent.setRenderYaw()) {
            RotationUtils.setRenderYaw(preMotionEvent.getYaw());
         }

         RotationUtils.renderPitch = preMotionEvent.getPitch();
         RotationUtils.renderYaw = preMotionEvent.getYaw();
         if (RotationUtils.setFakeRotations) {
            RotationUtils.renderPitch = RotationUtils.fakeRotations[1];
            RotationUtils.renderYaw = RotationUtils.fakeRotations[0];
            RotationUtils.setRenderYaw(RotationUtils.renderYaw);
         }

         RotationUtils.setFakeRotations = false;
         double d0 = preMotionEvent.getPosX() - this.lastReportedPosX;
         double d1 = preMotionEvent.getPosY() - this.lastReportedPosY;
         double d2 = preMotionEvent.getPosZ() - this.lastReportedPosZ;
         double d3 = preMotionEvent.getYaw() - this.lastReportedYaw;
         double d4 = preMotionEvent.getPitch() - this.lastReportedPitch;
         boolean flag2 = preMotionEvent.isForcePosition() || d0 * d0 + d1 * d1 + d2 * d2 > 9.0E-4 || this.positionUpdateTicks >= 20;
         boolean flag3 = d3 != 0.0 || d4 != 0.0;
         if (this.ridingEntity == null) {
            if (flag2 && flag3) {
               this.sendQueue
                  .addToSendQueue(
                     new C06PacketPlayerPosLook(
                        preMotionEvent.getPosX(),
                        preMotionEvent.getPosY(),
                        preMotionEvent.getPosZ(),
                        preMotionEvent.getYaw(),
                        preMotionEvent.getPitch(),
                        preMotionEvent.isOnGround()
                     )
                  );
            } else if (flag2) {
               this.sendQueue
                  .addToSendQueue(
                     new C04PacketPlayerPosition(preMotionEvent.getPosX(), preMotionEvent.getPosY(), preMotionEvent.getPosZ(), preMotionEvent.isOnGround())
                  );
            } else if (flag3) {
               this.sendQueue.addToSendQueue(new C05PacketPlayerLook(preMotionEvent.getYaw(), preMotionEvent.getPitch(), preMotionEvent.isOnGround()));
            } else {
               this.sendQueue.addToSendQueue(new C03PacketPlayer(preMotionEvent.isOnGround()));
            }
         } else {
            this.sendQueue
               .addToSendQueue(
                  new C06PacketPlayerPosLook(
                     this.motionX, -999.0, this.motionZ, preMotionEvent.getYaw(), preMotionEvent.getPitch(), preMotionEvent.isOnGround()
                  )
               );
            flag2 = false;
         }

         this.positionUpdateTicks++;
         if (flag2) {
            this.lastReportedPosX = preMotionEvent.getPosX();
            this.lastReportedPosY = preMotionEvent.getPosY();
            this.lastReportedPosZ = preMotionEvent.getPosZ();
            this.positionUpdateTicks = 0;
         }

         if (flag3) {
            this.lastReportedYaw = preMotionEvent.getYaw();
            this.lastReportedPitch = preMotionEvent.getPitch();
         }
      }

      NativeEvents.EVENT_BUS.post(new PostMotionEvent());
   }

   @Overwrite
   @Override
   public void onLivingUpdate() {
      if (this.sprintingTicksLeft > 0) {
         this.sprintingTicksLeft--;
         if (this.sprintingTicksLeft == 0) {
            this.setSprinting(false);
         }
      }

      if (this.sprintToggleTimer > 0) {
         this.sprintToggleTimer--;
      }

      this.prevTimeInPortal = this.timeInPortal;
      if (this.inPortal) {
         if (this.mc.currentScreen != null && !this.mc.currentScreen.doesGuiPauseGame()) {
            this.mc.displayGuiScreen(null);
         }

         if (this.timeInPortal == 0.0F) {
            this.mc.getSoundHandler().playSound(PositionedSoundRecord.create(new ResourceLocation("portal.trigger"), this.rand.nextFloat() * 0.4F + 0.8F));
         }

         this.timeInPortal += 0.0125F;
         if (this.timeInPortal >= 1.0F) {
            this.timeInPortal = 1.0F;
         }

         this.inPortal = false;
      } else if (this.isPotionActive(Potion.confusion)
         && this.getActivePotionEffect(Potion.confusion).getDuration() > 60
         && (ModuleManager.antiDebuff == null || !ModuleManager.antiDebuff.canRemoveNausea(Potion.confusion))) {
         this.timeInPortal += 0.006666667F;
         if (this.timeInPortal > 1.0F) {
            this.timeInPortal = 1.0F;
         }
      } else {
         if (this.timeInPortal > 0.0F) {
            this.timeInPortal -= 0.05F;
         }

         if (this.timeInPortal < 0.0F) {
            this.timeInPortal = 0.0F;
         }
      }

      if (this.timeUntilPortal > 0) {
         this.timeUntilPortal--;
      }

      boolean flag = this.movementInput.jump;
      boolean flag1 = this.movementInput.sneak;
      float f = 0.8F;
      boolean flag2 = this.movementInput.moveForward >= f;
      this.movementInput.updatePlayerMoveState();
      boolean stopSprint = NoSlow.stopsSprintWhileUsing();
      boolean watchdogVisualOnly = ModuleManager.autoblock != null && ModuleManager.autoblock.isWatchdogClientVisualOnly();
      boolean usingItem = this.isUsingItem() && !watchdogVisualOnly;
      if (usingItem && !this.isRiding()) {
         MovementInput movementInput2 = this.movementInput;
         float slowed = NoSlow.getSlowed();
         movementInput2.moveStrafe *= slowed;
         movementInput2 = this.movementInput;
         movementInput2.moveForward *= slowed;
         if (stopSprint) {
            this.sprintToggleTimer = 0;
         }
      }

      this.pushOutOfBlocks(this.posX - this.width * 0.35, this.getEntityBoundingBox().minY + 0.5, this.posZ + this.width * 0.35);
      this.pushOutOfBlocks(this.posX - this.width * 0.35, this.getEntityBoundingBox().minY + 0.5, this.posZ - this.width * 0.35);
      this.pushOutOfBlocks(this.posX + this.width * 0.35, this.getEntityBoundingBox().minY + 0.5, this.posZ - this.width * 0.35);
      this.pushOutOfBlocks(this.posX + this.width * 0.35, this.getEntityBoundingBox().minY + 0.5, this.posZ + this.width * 0.35);
      boolean flag3 = this.getFoodStats().getFoodLevel() > 6.0F || this.capabilities.allowFlying;
      Scaffold scaffold = (Scaffold)ModuleManager.getModule(Scaffold.class);
      boolean scaffoldSprint = scaffold != null
         && scaffold.isAlwaysSprinting()
         && !this.movementInput.sneak
         && (this.movementInput.moveForward != 0.0F || this.movementInput.moveStrafe != 0.0F);
      boolean scaffoldAllowsSprint = scaffold == null || scaffold.canSprint();
      boolean sprintDirectionAllowed = scaffoldAllowsSprint && (this.movementInput.moveForward >= f || scaffoldSprint);
      boolean inventoryAllowsSprint = ModuleManager.invmove == null || !ModuleManager.invmove.suppressWatchdogSprint();
      boolean allowSprint = inventoryAllowsSprint && (ModuleManager.sprintReset == null || !ModuleManager.sprintReset.suppressSprint());
      boolean sprintKey = (
               ModuleManager.invmove != null && ModuleManager.invmove.isWatchdogBlinkless()
                  || ModuleManager.keepSprint != null && ModuleManager.keepSprint.usesInputSprintState()
            )
            && this.movementInput instanceof IPlayerInputState
         ? ((IPlayerInputState)this.movementInput).raveninjection$isSprintPressed()
         : this.mc.gameSettings.keyBindSprint.isKeyDown();
      boolean effectiveSprintKeyDown = allowSprint && (sprintKey || scaffoldSprint || scaffold != null && scaffold.requestsLegitSprint());
      if (allowSprint
         && scaffoldAllowsSprint
         && this.onGround
         && !flag1
         && !flag2
         && this.movementInput.moveForward >= f
         && !this.isSprinting()
         && flag3
         && (!usingItem || !stopSprint)
         && !this.isPotionActive(Potion.blindness)) {
         if (this.sprintToggleTimer <= 0 && !effectiveSprintKeyDown) {
            this.sprintToggleTimer = 7;
         } else {
            this.setSprinting(true);
         }
      }

      if (!this.isSprinting()
         && effectiveSprintKeyDown
         && (this.movementInput.moveForward != 0.0F || this.movementInput.moveStrafe != 0.0F)
         && sprintDirectionAllowed
         && flag3
         && (!usingItem && (watchdogVisualOnly || !this.mc.thePlayer.isBlocking()) || !stopSprint)
         && !this.isPotionActive(Potion.blindness)) {
         this.setSprinting(true);
      }

      if (this.isSprinting()
         && (
            !allowSprint
               || !sprintDirectionAllowed
               || !flag3
               || this.isCollidedHorizontally
               || ModuleUtils.setSlow
               || this.movementInput.moveForward == 0.0F && this.movementInput.moveStrafe == 0.0F
               || this.mc.gameSettings.keyBindSneak.isKeyDown()
         )) {
         this.setSprinting(false);
      }

      Sprint sprintMod = ModuleManager.sprint;
      if (allowSprint
         && scaffoldAllowsSprint
         && !RotationHelper.get().ownsServerRelativeMovement()
         && !this.isSprinting()
         && sprintMod != null
         && sprintMod.isEnabled()
         && !this.isCollidedHorizontally
         && (this.movementInput.moveForward != 0.0F || this.movementInput.moveStrafe != 0.0F)
         && !this.mc.gameSettings.keyBindSneak.isKeyDown()
         && !this.isPotionActive(Potion.blindness)) {
         boolean movingBackwards = this.movementInput.moveForward < 0.0F;
         boolean movingSideways = this.movementInput.moveForward == 0.0F && this.movementInput.moveStrafe != 0.0F;
         boolean directionAllowed = !movingBackwards && !movingSideways
            || movingBackwards && sprintMod.allowWhileBackwards()
            || movingSideways && sprintMod.allowWhileSideways();
         boolean usingItemAllowed = !usingItem || sprintMod.allowWhileUsingItem();
         boolean needsOverride = movingBackwards || movingSideways || usingItem;
         if (directionAllowed && usingItemAllowed && needsOverride) {
            this.setSprinting(true);
         }
      }

      NoSlow.applyUniversalSprint();
      if (this.capabilities.allowFlying) {
         if (this.mc.playerController.isSpectatorMode()) {
            if (!this.capabilities.isFlying) {
               this.capabilities.isFlying = true;
               this.sendPlayerAbilities();
            }
         } else if (!flag && this.movementInput.jump) {
            if (this.flyToggleTimer == 0) {
               this.flyToggleTimer = 7;
            } else {
               this.capabilities.isFlying = !this.capabilities.isFlying;
               this.sendPlayerAbilities();
               this.flyToggleTimer = 0;
            }
         }
      }

      if (this.capabilities.isFlying && this.isCurrentViewEntity()) {
         if (this.movementInput.sneak) {
            this.motionY = this.motionY - this.capabilities.getFlySpeed() * 3.0F;
         }

         if (this.movementInput.jump) {
            this.motionY = this.motionY + this.capabilities.getFlySpeed() * 3.0F;
         }
      }

      if (this.isRidingHorse()) {
         if (this.horseJumpPowerCounter < 0) {
            this.horseJumpPowerCounter++;
            if (this.horseJumpPowerCounter == 0) {
               this.horseJumpPower = 0.0F;
            }
         }

         if (flag && !this.movementInput.jump) {
            this.horseJumpPowerCounter = -10;
            this.sendHorseJump();
         } else if (!flag && this.movementInput.jump) {
            this.horseJumpPowerCounter = 0;
            this.horseJumpPower = 0.0F;
         } else if (flag) {
            this.horseJumpPowerCounter++;
            if (this.horseJumpPowerCounter < 10) {
               this.horseJumpPower = this.horseJumpPowerCounter * 0.1F;
            } else {
               this.horseJumpPower = 0.8F + 2.0F / (this.horseJumpPowerCounter - 9) * 0.1F;
            }
         }
      } else {
         this.horseJumpPower = 0.0F;
      }

      NoSlow.applyPredictionSprint();
      super.onLivingUpdate();
      if (this.onGround && this.capabilities.isFlying && !this.mc.playerController.isSpectatorMode()) {
         this.capabilities.isFlying = false;
         this.sendPlayerAbilities();
      }
   }

   private MixinEntityPlayerSP.InterpolationState captureInterpolationState() {
      return new MixinEntityPlayerSP.InterpolationState(
         this.prevPosX,
         this.prevPosY,
         this.prevPosZ,
         this.lastTickPosX,
         this.lastTickPosY,
         this.lastTickPosZ,
         this.prevRotationYaw,
         this.prevRotationPitch,
         this.prevRotationYawHead,
         this.prevRenderYawOffset,
         this.prevCameraYaw,
         this.prevCameraPitch,
         this.prevDistanceWalkedModified,
         this.prevLimbSwingAmount,
         this.prevSwingProgress,
         this.prevChasingPosX,
         this.prevChasingPosY,
         this.prevChasingPosZ
      );
   }

   private void restoreInterpolationState(MixinEntityPlayerSP.InterpolationState state) {
      if (state != null) {
         this.prevPosX = state.prevPosX;
         this.prevPosY = state.prevPosY;
         this.prevPosZ = state.prevPosZ;
         this.lastTickPosX = state.lastTickPosX;
         this.lastTickPosY = state.lastTickPosY;
         this.lastTickPosZ = state.lastTickPosZ;
         this.prevRotationYaw = state.prevRotationYaw;
         this.prevRotationPitch = state.prevRotationPitch;
         this.prevRotationYawHead = state.prevRotationYawHead;
         this.prevRenderYawOffset = state.prevRenderYawOffset;
         this.prevCameraYaw = state.prevCameraYaw;
         this.prevCameraPitch = state.prevCameraPitch;
         this.prevDistanceWalkedModified = state.prevDistanceWalkedModified;
         this.prevLimbSwingAmount = state.prevLimbSwingAmount;
         this.prevSwingProgress = state.prevSwingProgress;
         this.prevChasingPosX = state.prevChasingPosX;
         this.prevChasingPosY = state.prevChasingPosY;
         this.prevChasingPosZ = state.prevChasingPosZ;
      }
   }

   private void syncPrevRenderStateToCurrent() {
      this.prevPosX = this.posX;
      this.prevPosY = this.posY;
      this.prevPosZ = this.posZ;
      this.lastTickPosX = this.posX;
      this.lastTickPosY = this.posY;
      this.lastTickPosZ = this.posZ;
      this.prevRotationYaw = this.rotationYaw;
      this.prevRotationPitch = this.rotationPitch;
      this.prevRotationYawHead = this.rotationYawHead;
      this.prevRenderYawOffset = this.renderYawOffset;
      this.prevCameraYaw = this.cameraYaw;
      this.prevCameraPitch = this.cameraPitch;
      this.prevDistanceWalkedModified = this.distanceWalkedModified;
      this.prevLimbSwingAmount = this.limbSwingAmount;
      this.prevSwingProgress = this.swingProgress;
      this.prevChasingPosX = this.chasingPosX;
      this.prevChasingPosY = this.chasingPosY;
      this.prevChasingPosZ = this.chasingPosZ;
      this.prevTimeInPortal = this.timeInPortal;
   }

   private static class InterpolationState {
      private final double prevPosX;
      private final double prevPosY;
      private final double prevPosZ;
      private final double lastTickPosX;
      private final double lastTickPosY;
      private final double lastTickPosZ;
      private final float prevRotationYaw;
      private final float prevRotationPitch;
      private final float prevRotationYawHead;
      private final float prevRenderYawOffset;
      private final float prevCameraYaw;
      private final float prevCameraPitch;
      private final float prevDistanceWalkedModified;
      private final float prevLimbSwingAmount;
      private final float prevSwingProgress;
      private final double prevChasingPosX;
      private final double prevChasingPosY;
      private final double prevChasingPosZ;

      InterpolationState(
         double prevPosX,
         double prevPosY,
         double prevPosZ,
         double lastTickPosX,
         double lastTickPosY,
         double lastTickPosZ,
         float prevRotationYaw,
         float prevRotationPitch,
         float prevRotationYawHead,
         float prevRenderYawOffset,
         float prevCameraYaw,
         float prevCameraPitch,
         float prevDistanceWalkedModified,
         float prevLimbSwingAmount,
         float prevSwingProgress,
         double prevChasingPosX,
         double prevChasingPosY,
         double prevChasingPosZ
      ) {
         this.prevPosX = prevPosX;
         this.prevPosY = prevPosY;
         this.prevPosZ = prevPosZ;
         this.lastTickPosX = lastTickPosX;
         this.lastTickPosY = lastTickPosY;
         this.lastTickPosZ = lastTickPosZ;
         this.prevRotationYaw = prevRotationYaw;
         this.prevRotationPitch = prevRotationPitch;
         this.prevRotationYawHead = prevRotationYawHead;
         this.prevRenderYawOffset = prevRenderYawOffset;
         this.prevCameraYaw = prevCameraYaw;
         this.prevCameraPitch = prevCameraPitch;
         this.prevDistanceWalkedModified = prevDistanceWalkedModified;
         this.prevLimbSwingAmount = prevLimbSwingAmount;
         this.prevSwingProgress = prevSwingProgress;
         this.prevChasingPosX = prevChasingPosX;
         this.prevChasingPosY = prevChasingPosY;
         this.prevChasingPosZ = prevChasingPosZ;
      }
   }
}
