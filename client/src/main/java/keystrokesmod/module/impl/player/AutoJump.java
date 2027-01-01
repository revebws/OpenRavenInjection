package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.SubscribeEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.utility.SimulatedPlayer;
import keystrokesmod.utility.Utils;

public class AutoJump extends Module {
   public AutoJump() {
      super("Auto Jump", category.player);
   }

   @SubscribeEvent
   public void onPrePlayerInput(PrePlayerInputEvent e) {
      if (Utils.nullCheck() && mc.currentScreen == null && !mc.thePlayer.capabilities.isFlying) {
         if (mc.thePlayer.onGround) {
            SimulatedPlayer sim = SimulatedPlayer.fromClientPlayer(mc.thePlayer.movementInput);
            sim.tick();
            if (!sim.onGround && !e.isJump()) {
               e.setJump(true);
            }
         }
      }
   }
}
