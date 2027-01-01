package keystrokesmod.module.impl.minigames;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.ClientChatReceivedEvent;
import io.github.raveninjection.client.event.game.TickEvent.ClientTickEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.module.setting.impl.StringListSetting;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.hypixel.HypixelLocation;
import keystrokesmod.utility.hypixel.HypixelQueue;
import net.minecraft.world.World;

public class AutoMapDodge extends Module {
   private final SliderSetting delay;
   private final StringListSetting blacklist;
   private World handledWorld;

   public AutoMapDodge() {
      super("AutoMapDodge", category.minigames);
      this.registerSetting(new DescriptionSetting("Requeues when a Bed Wars game is on a blacklisted map. * matches any text."));
      this.registerSetting(this.delay = new SliderSetting("Delay", "ms", 1500.0, 0.0, 10000.0, 100.0));
      this.registerSetting(this.blacklist = new StringListSetting("Map blacklist", "Map name", 64));
      this.closetModule = true;
   }

   @Override
   public void onDisable() {
      HypixelQueue.INSTANCE.cancel(this);
      this.handledWorld = null;
   }

   @SubscribeEvent
   public void onClientTick(ClientTickEvent clientTickEvent) {
      if (clientTickEvent.phase == Phase.END) {
         HypixelQueue hypixelQueue = HypixelQueue.INSTANCE;
         hypixelQueue.tick(clientTickEvent);
         HypixelLocation hypixelLocation = hypixelQueue.location();
         if (Utils.nullCheck()
            && hypixelQueue.world() != null
            && this.handledWorld != hypixelQueue.world()
            && !hypixelQueue.inMatch()
            && hypixelLocation != null
            && hypixelLocation.isBedwarsGame()
            && HypixelLocation.mapMatches(this.blacklist.getEntries(), hypixelLocation.map)) {
            this.handledWorld = hypixelQueue.world();
            if (hypixelQueue.schedule(this, hypixelLocation.playCommand(), (long)this.delay.getInput())) {
               Utils.sendMessage("Skipping blacklisted map &f" + hypixelLocation.map + "&7.");
            }
         }
      }
   }

   @SubscribeEvent(receiveCanceled = true)
   public void onChat(ClientChatReceivedEvent clientChatReceivedEvent) {
      HypixelQueue.INSTANCE.receive(clientChatReceivedEvent);
   }
}
