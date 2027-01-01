package keystrokesmod.mixin.impl.client;

import io.github.raveninjection.client.event.NativeEvents;
import keystrokesmod.event.PostPlayerInputEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.mixin.interfaces.IPlayerInputState;
import keystrokesmod.module.impl.player.Freecam;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.util.MovementInput;
import net.minecraft.util.MovementInputFromOptions;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MovementInputFromOptions.class, priority = 900)
public class MixinMovementInputFromOptions extends MovementInput implements IPlayerInputState {
   @Unique
   private boolean raveninjection$forwardPressed;
   @Unique
   private boolean raveninjection$backwardPressed;
   @Unique
   private boolean raveninjection$sprintPressed;
   @Shadow
   @Final
   private GameSettings gameSettings;

   @Override
   public boolean raveninjection$isForwardPressed() {
      return this.raveninjection$forwardPressed;
   }

   @Override
   public boolean raveninjection$isBackwardPressed() {
      return this.raveninjection$backwardPressed;
   }

   @Override
   public boolean raveninjection$isSprintPressed() {
      return this.raveninjection$sprintPressed;
   }

   @Overwrite
   @Override
   public void updatePlayerMoveState() {
      this.moveStrafe = 0.0F;
      this.moveForward = 0.0F;
      if (this.gameSettings.keyBindForward.isKeyDown()) {
         this.moveForward++;
      }

      if (this.gameSettings.keyBindBack.isKeyDown()) {
         this.moveForward--;
      }

      if (this.gameSettings.keyBindLeft.isKeyDown()) {
         this.moveStrafe++;
      }

      if (this.gameSettings.keyBindRight.isKeyDown()) {
         this.moveStrafe--;
      }

      this.jump = this.gameSettings.keyBindJump.isKeyDown();
      this.sneak = this.gameSettings.keyBindSneak.isKeyDown();
      PrePlayerInputEvent moveInputEvent = new PrePlayerInputEvent(
         this.moveForward,
         this.moveStrafe,
         this.jump,
         this.sneak,
         0.3,
         this.gameSettings.keyBindForward.isKeyDown(),
         this.gameSettings.keyBindBack.isKeyDown(),
         this.gameSettings.keyBindSprint.isKeyDown()
      );
      NativeEvents.EVENT_BUS.post(moveInputEvent);
      this.raveninjection$forwardPressed = moveInputEvent.isForwardPressed();
      this.raveninjection$backwardPressed = moveInputEvent.isBackwardPressed();
      this.raveninjection$sprintPressed = moveInputEvent.isSprintPressed();
      double sneakMultiplier = moveInputEvent.getSneakSlowDownMultiplier();
      this.moveForward = moveInputEvent.getForward();
      this.moveStrafe = moveInputEvent.getStrafe();
      this.jump = moveInputEvent.isJump();
      this.sneak = moveInputEvent.isSneak();
      if (this.sneak) {
         this.moveStrafe = (float)(this.moveStrafe * sneakMultiplier);
         this.moveForward = (float)(this.moveForward * sneakMultiplier);
      }
   }

   @Inject(method = "updatePlayerMoveState", at = @At("RETURN"))
   private void onUpdatePlayerMoveState(CallbackInfo ci) {
      NativeEvents.EVENT_BUS.post(new PostPlayerInputEvent());
      if (Freecam.freeEntity != null) {
         this.moveForward = 0.0F;
         this.moveStrafe = 0.0F;
         this.jump = false;
         this.sneak = false;
      }
   }
}
