package keystrokesmod.event;

import io.github.raveninjection.client.event.Event;
import keystrokesmod.script.model.MovementInput;

public class PrePlayerInputEvent extends Event {
   private float forward;
   private float strafe;
   private boolean jump;
   private boolean sneak;
   private double sneakSlowDownMultiplier;
   private boolean forwardPressed;
   private boolean backwardPressed;
   private boolean sprintPressed;

   public PrePlayerInputEvent(float forward, float strafe, boolean jump, boolean sneak, double sneakSlowDownMultiplier) {
      this(forward, strafe, jump, sneak, sneakSlowDownMultiplier, forward > 0.0F, forward < 0.0F, false);
   }

   public PrePlayerInputEvent(
      float forward,
      float strafe,
      boolean jump,
      boolean sneak,
      double sneakSlowDownMultiplier,
      boolean forwardPressed,
      boolean backwardPressed,
      boolean sprintPressed
   ) {
      this.forward = forward;
      this.strafe = strafe;
      this.jump = jump;
      this.sneak = sneak;
      this.sneakSlowDownMultiplier = sneakSlowDownMultiplier;
      this.forwardPressed = forwardPressed;
      this.backwardPressed = backwardPressed;
      this.sprintPressed = sprintPressed;
   }

   public boolean isForwardPressed() {
      return this.forwardPressed;
   }

   public boolean isBackwardPressed() {
      return this.backwardPressed;
   }

   public boolean isSprintPressed() {
      return this.sprintPressed;
   }

   public void setForwardPressed(boolean pressed) {
      this.forwardPressed = pressed;
      this.forward = this.forwardPressed == this.backwardPressed ? 0.0F : (this.forwardPressed ? 1.0F : -1.0F);
   }

   public void setSprintPressed(boolean pressed) {
      this.sprintPressed = pressed;
   }

   public float getForward() {
      return this.forward;
   }

   public void setForward(float forward) {
      this.forward = forward;
   }

   public float getStrafe() {
      return this.strafe;
   }

   public void setStrafe(float strafe) {
      this.strafe = strafe;
   }

   public boolean isJump() {
      return this.jump;
   }

   public void setJump(boolean jump) {
      this.jump = jump;
   }

   public boolean isSneak() {
      return this.sneak;
   }

   public void setSneak(boolean sneak) {
      this.sneak = sneak;
   }

   public double getSneakSlowDownMultiplier() {
      return this.sneakSlowDownMultiplier;
   }

   public void setSneakSlowDownMultiplier(double sneakSlowDownMultiplier) {
      this.sneakSlowDownMultiplier = sneakSlowDownMultiplier;
   }

   public boolean isEquals(MovementInput e) {
      return e.sneak == this.sneak && e.jump == this.jump && e.forward == this.forward && e.strafe == this.strafe;
   }
}
