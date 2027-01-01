package keystrokesmod.module.impl.movement.augustus;

import keystrokesmod.event.CollisionEvent;
import keystrokesmod.event.PlayerMoveEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.ReceivePacketEvent;
import net.minecraft.client.Minecraft;

abstract class AugustusFlyMode {
   final Minecraft mc = Minecraft.getMinecraft();
   final AugustusFly fly;

   AugustusFlyMode(AugustusFly fly) {
      this.fly = fly;
   }

   void enable() {
   }

   void disable() {
   }

   void preUpdate() {
   }

   void postUpdate() {
   }

   void earlyTick() {
   }

   int clicks() {
      return 0;
   }

   int slot() {
      return -1;
   }

   boolean lookDown() {
      return false;
   }

   boolean delayInbound() {
      return false;
   }

   boolean blocksClicks() {
      return false;
   }

   void motion(PreMotionEvent event) {
   }

   void move(PlayerMoveEvent event) {
   }

   void input(PrePlayerInputEvent event) {
   }

   void collision(CollisionEvent event) {
   }

   void receive(ReceivePacketEvent event) {
   }
}
