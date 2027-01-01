package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.SubscribeEvent;
import keystrokesmod.event.PlayerTeleportEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;

public class NoRotate extends Module {
   private static volatile long lastSetback;
   private float prevPitch = 0.0F;
   private float prevYaw = 0.0F;

   public NoRotate() {
      super("NoRotate", category.player);
   }

   public static boolean sinceSetback(long ms) {
      return lastSetback > 0L && System.currentTimeMillis() - lastSetback < ms;
   }

   public static void resetSetback() {
      lastSetback = 0L;
   }

   @SubscribeEvent
   public void onPrePlayerTeleport(PlayerTeleportEvent event) {
      if (this.isEnabled()) {
         if (mc.thePlayer != null && mc.thePlayer.rotationPitch != 0.0F) {
            this.prevPitch = mc.thePlayer.rotationPitch % 360.0F;
            this.prevYaw = mc.thePlayer.rotationYaw % 360.0F;
         }
      }
   }

   public void handlePlayerPosLook(S08PacketPlayerPosLook packet) {
      if (mc.thePlayer != null && packet != null && packet.getPitch() != 0.0F) {
         lastSetback = System.currentTimeMillis();
      }

      if (this.isEnabled()) {
         if (packet.getPitch() != 0.0F && mc.thePlayer != null) {
            mc.thePlayer.prevRotationYaw = this.prevYaw;
            mc.thePlayer.prevRotationPitch = this.prevPitch;
            mc.thePlayer.rotationPitch = this.prevPitch;
            mc.thePlayer.rotationYaw = this.prevYaw;
         }
      }
   }
}
