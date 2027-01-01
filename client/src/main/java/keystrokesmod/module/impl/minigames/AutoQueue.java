package keystrokesmod.module.impl.minigames;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.ClientChatReceivedEvent;
import io.github.raveninjection.client.event.game.TickEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorGuiIngame;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.hypixel.HypixelLocation;
import keystrokesmod.utility.hypixel.HypixelQueue;
import net.minecraft.world.World;

public class AutoQueue extends Module {
   private final SliderSetting delay;
   private final ButtonSetting onWin;
   private final ButtonSetting onLose;
   private World handledWorld;

   public AutoQueue() {
      super("AutoQueue", category.minigames);
      this.registerSetting(new DescriptionSetting("Queues the next Bed Wars game when yours ends."));
      this.registerSetting(this.delay = new SliderSetting("Delay", "ms", 2000.0, 0.0, 10000.0, 100.0));
      this.registerSetting(this.onWin = new ButtonSetting("On win", true));
      this.registerSetting(this.onLose = new ButtonSetting("On lose", true));
      this.closetModule = true;
   }

   @Override
   public void onDisable() {
      HypixelQueue.INSTANCE.cancel(this);
      this.handledWorld = null;
   }

   @SubscribeEvent
   public void onClientTick(TickEvent.ClientTickEvent clientTickEvent) {
      if (clientTickEvent.phase == TickEvent.Phase.END) {
         HypixelQueue.INSTANCE.tick(clientTickEvent);
         if (Utils.nullCheck() && mc.ingameGUI instanceof IAccessorGuiIngame iAccessorGuiIngame) {
            this.gameEnd(iAccessorGuiIngame.getDisplayedTitle());
         }
      }
   }

   @SubscribeEvent(receiveCanceled = true)
   public void onChat(ClientChatReceivedEvent clientChatReceivedEvent) {
      HypixelQueue.INSTANCE.receive(clientChatReceivedEvent);
      if (clientChatReceivedEvent.type != 2 && clientChatReceivedEvent.message != null) {
         this.gameEnd(clientChatReceivedEvent.message.getUnformattedText());
      }
   }

   void gameEnd(String text) {
      HypixelQueue hypixelQueue = HypixelQueue.INSTANCE;
      HypixelLocation hypixelLocation = hypixelQueue.location();
      if (text != null && hypixelQueue.world() != null && this.handledWorld != hypixelQueue.world() && hypixelQueue.inMatch() && hypixelLocation != null && hypixelLocation.isBedwarsGame()) {
         String text2 = HypixelLocation.plain(text);
         boolean flag = text2.equals("VICTORY!");
         boolean flag2 = text2.equals("GAME OVER!") || text2.equals("GAME OVER");
         if (flag && this.onWin.isToggled() || flag2 && this.onLose.isToggled()) {
            this.handledWorld = hypixelQueue.world();
            hypixelQueue.schedule(this, hypixelLocation.playCommand(), (long)this.delay.getInput());
         }
      }
   }
}
