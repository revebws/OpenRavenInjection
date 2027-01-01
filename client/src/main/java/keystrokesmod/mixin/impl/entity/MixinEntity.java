package keystrokesmod.mixin.impl.entity;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.runtime.MouseRotationScope;
import keystrokesmod.event.ClientLookEvent;
import keystrokesmod.event.PlayerMoveEvent;
import keystrokesmod.event.StepHeightEvent;
import keystrokesmod.event.StrafeEvent;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.combat.Criticals;
import keystrokesmod.module.impl.player.Freecam;
import keystrokesmod.module.impl.player.SafeWalk;
import keystrokesmod.module.impl.player.Tower;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Entity.class, priority = 900)
public abstract class MixinEntity {
   @Shadow
   public double motionX;
   @Shadow
   public double motionZ;
   @Shadow
   public float rotationYaw;

   @ModifyExpressionValue(method = "moveEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;isSneaking()Z"))
   private boolean injectSafeWalk(boolean flag) {
      Entity entity = (Entity)(Object)this;
      Minecraft mc = Minecraft.getMinecraft();
      return entity == null || entity != mc.thePlayer || !entity.onGround || !SafeWalk.canSafeWalk() && !Criticals.forcesSafeWalk() ? flag : true;
   }

   @Inject(method = "setAngles", at = @At("HEAD"), cancellable = true)
   private void raven$captureMouseAngles(float yaw, float pitch, CallbackInfo ci) {
      Minecraft mc = Minecraft.getMinecraft();
      if ((Object)this == mc.thePlayer && MouseRotationScope.consume()) {
         if (Freecam.freeEntity != null) {
            Freecam.freeEntity.setAngles(yaw, pitch);
            Freecam.freeEntity.rotationYawHead = Freecam.freeEntity.rotationYaw;
            Freecam.freeEntity.prevRotationYawHead = Freecam.freeEntity.rotationYaw;
            ci.cancel();
         } else if (ModuleManager.aimAssist != null && ModuleManager.aimAssist.handleMouseInput(mc.thePlayer, yaw, pitch)) {
            ci.cancel();
         }
      }
   }

   @Inject(method = "moveFlying", at = @At("HEAD"), cancellable = true)
   private void raven$modifiedMoveFlying(float strafe, float forward, float friction, CallbackInfo ci) {
      float yaw = this.rotationYaw;
      if ((Object)this == Minecraft.getMinecraft().thePlayer && NativeEvents.EVENT_BUS.listening(StrafeEvent.class)) {
         StrafeEvent strafeEvent = new StrafeEvent(strafe, forward, friction, yaw);
         NativeEvents.EVENT_BUS.post(strafeEvent);
         if (Float.compare(strafe, strafeEvent.getStrafe()) != 0
            || Float.compare(forward, strafeEvent.getForward()) != 0
            || Float.compare(friction, strafeEvent.getFriction()) != 0
            || Float.compare(yaw, strafeEvent.getYaw()) != 0) {
            strafe = strafeEvent.getStrafe();
            forward = strafeEvent.getForward();
            friction = strafeEvent.getFriction();
            yaw = strafeEvent.getYaw();
            float f = strafe * strafe + forward * forward;
            if (f >= 1.0E-4F) {
               float value = MathHelper.sqrt_float(f);
               if (value < 1.0F) {
                  value = 1.0F;
               }

               float value2 = friction / value;
               strafe *= value2;
               forward *= value2;
               float f1 = MathHelper.sin(yaw * (float) Math.PI / 180.0F);
               float f2 = MathHelper.cos(yaw * (float) Math.PI / 180.0F);
               this.motionX += strafe * f2 - forward * f1;
               this.motionZ += forward * f2 + strafe * f1;
            }

            if ((Object)this == Minecraft.getMinecraft().thePlayer) {
               Tower.handleMoveFlying();
            }

            ci.cancel();
         }
      }
   }

   @Inject(method = "moveFlying", at = @At("RETURN"))
   private void raven$afterMoveFlying(float strafe, float forward, float friction, CallbackInfo ci) {
      if ((Object)this == Minecraft.getMinecraft().thePlayer) {
         Tower.handleMoveFlying();
      }
   }

   @Redirect(method = "moveEntity", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;stepHeight:F", opcode = 180, ordinal = 0))
   private float redirectStepHeight(Entity instance) {
      if (!NativeEvents.EVENT_BUS.listening(StepHeightEvent.class)) {
         return instance.stepHeight;
      }

      StepHeightEvent stepHeightEvent = new StepHeightEvent(instance, instance.stepHeight);
      NativeEvents.EVENT_BUS.post(stepHeightEvent);
      return stepHeightEvent.stepHeight;
   }

   @Inject(method = "getVectorForRotation", at = @At("HEAD"), cancellable = true)
   private void raven$modifiedLookVector(float pitch, float yaw, CallbackInfoReturnable<Vec3> ci) {
      if (NativeEvents.EVENT_BUS.listening(ClientLookEvent.class)) {
         ClientLookEvent event = new ClientLookEvent(yaw, pitch);
         NativeEvents.EVENT_BUS.post(event);
         if (Float.compare(pitch, event.pitch) != 0 || Float.compare(yaw, event.yaw) != 0) {
            pitch = event.pitch;
            yaw = event.yaw;
            float value = MathHelper.cos(-yaw * (float) (Math.PI / 180.0) - (float) Math.PI);
            float f1 = MathHelper.sin(-yaw * (float) (Math.PI / 180.0) - (float) Math.PI);
            float f2 = -MathHelper.cos(-pitch * (float) (Math.PI / 180.0));
            float f3 = MathHelper.sin(-pitch * (float) (Math.PI / 180.0));
            ci.setReturnValue(new Vec3(f1 * f2, f3, value * f2));
         }
      }
   }

   @WrapMethod(method = "moveEntity")
   private void injectPlayerMoveEvent(double x, double y, double z, Operation<Void> original) {
      if ((Object)this == Minecraft.getMinecraft().thePlayer && NativeEvents.EVENT_BUS.listening(PlayerMoveEvent.class)) {
         PlayerMoveEvent event = new PlayerMoveEvent(x, y, z);
         NativeEvents.EVENT_BUS.post(event);
         x = event.x;
         y = event.y;
         z = event.z;
      }

      original.call(new Object[]{x, y, z});
   }
}
