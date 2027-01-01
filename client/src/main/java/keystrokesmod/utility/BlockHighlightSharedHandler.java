package keystrokesmod.utility;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import io.github.raveninjection.client.event.game.TickEvent.ClientTickEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.module.ModuleManager;
import net.minecraft.client.Minecraft;

public final class BlockHighlightSharedHandler {
   private static final Minecraft mc = Minecraft.getMinecraft();

   @SubscribeEvent
   public void onReceivePacket(ReceivePacketEvent e) {
      SharedBlockHighlightCache.get().handleReceivePacket(e);
   }

   @SubscribeEvent
   public void onClientTick(ClientTickEvent e) {
      if (e.phase == Phase.END && Utils.nullCheck()) {
         SharedBlockHighlightCache cache = SharedBlockHighlightCache.get();
         if (cache.anyConsumerActive()) {
            int budget = 0;
            if (ModuleManager.blockESP != null) {
               budget = Math.max(budget, ModuleManager.blockESP.getScanSpeedBudget());
            }

            if (ModuleManager.bedESP != null) {
               budget = Math.max(budget, ModuleManager.bedESP.getScanSpeedBudget());
            }

            if (budget > 0) {
               cache.tickScan(budget);
            }
         }
      }
   }

   @SubscribeEvent
   public void onEntityJoinWorld(EntityJoinWorldEvent e) {
      if (e.entity == mc.thePlayer) {
         SharedBlockHighlightCache cache = SharedBlockHighlightCache.get();
         if (cache.anyConsumerActive()) {
            cache.clear();
            cache.enqueueLoadedChunks();
         }
      }
   }
}
