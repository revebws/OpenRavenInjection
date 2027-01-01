package keystrokesmod.module.impl.movement;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import keystrokesmod.event.PostPlayerInputEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C03PacketPlayer.C05PacketPlayerLook;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;

public class Stasis extends Module {
   private final SliderSetting pulse;
   private boolean frozen;
   private double savedX;
   private double savedY;
   private double savedZ;
   private int frozenAt;
   private int delay;

   public Stasis() {
      super("Stasis", category.movement);
      this.registerSetting(new DescriptionSetting("Hangs the player midair."));
      this.registerSetting(this.pulse = new SliderSetting("Pulse", " ticks", "§cDisabled", 65.0, 2.0, 85.0, 1.0));
   }

   @Override
   public void onEnable() {
      this.delay = 2;
   }

   @Override
   public void onDisable() {
      this.freeze(false);
      this.delay = 0;
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onPreUpdate(PreUpdateEvent e) {
      if (Utils.nullCheck()) {
         if (this.delay > 0 && --this.delay == 0) {
            this.freeze(true);
         }

         if (this.frozen) {
            mc.thePlayer.motionX = 0.0;
            mc.thePlayer.motionY = 0.0;
            mc.thePlayer.motionZ = 0.0;
            if (this.pulse.getInput() != this.pulse.getMin() && mc.thePlayer.ticksExisted - this.frozenAt >= (int)this.pulse.getInput()) {
               this.freeze(false);
               this.delay = 1;
            }
         }
      }
   }

   @SubscribeEvent
   public void onSendPacket(SendPacketEvent e) {
      if (Utils.nullCheck() && this.frozen && e.getPacket() instanceof C03PacketPlayer) {
         if (Utils.isHypixel() && !(e.getPacket() instanceof C05PacketPlayerLook)) {
            mc.thePlayer.sendQueue.addToSendQueue(new C05PacketPlayerLook(mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch, mc.thePlayer.onGround));
            e.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onReceivePacket(ReceivePacketEvent e) {
      if (Utils.nullCheck() && this.frozen) {
         if (e.getPacket() instanceof S08PacketPlayerPosLook) {
            this.freeze(false);
            this.delay = 3;
         } else if (e.getPacket() instanceof S12PacketEntityVelocity && ((S12PacketEntityVelocity)e.getPacket()).getEntityID() == mc.thePlayer.getEntityId()) {
            this.freeze(false);
            this.delay = 4;
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onPostPlayerInput(PostPlayerInputEvent e) {
      if (Utils.nullCheck() && (this.frozen || this.delay == 1)) {
         mc.thePlayer.movementInput.moveForward = 0.0F;
         mc.thePlayer.movementInput.moveStrafe = 0.0F;
      }
   }

   private void freeze(boolean freeze) {
      if (!Utils.nullCheck()) {
         this.frozen = false;
      } else {
         if (freeze) {
            this.savedX = mc.thePlayer.motionX;
            this.savedY = mc.thePlayer.motionY;
            this.savedZ = mc.thePlayer.motionZ;
            this.frozenAt = mc.thePlayer.ticksExisted;
         } else {
            mc.thePlayer.motionX = this.savedX;
            mc.thePlayer.motionY = this.savedY;
            mc.thePlayer.motionZ = this.savedZ;
         }

         this.frozen = freeze;
      }
   }
}
