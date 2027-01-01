package keystrokesmod.module.impl.minigames;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.ClientChatReceivedEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.scoreboard.ScorePlayerTeam;

public class AutoWho extends Module {
   private ButtonSetting artifical;
   private ButtonSetting hideMessage;
   private ButtonSetting removeBots;
   private int lastTrackedGameStatus = Integer.MIN_VALUE;

   public AutoWho() {
      super("Auto Who", category.minigames);
      this.registerSetting(new DescriptionSetting("Automatically execute /who."));
      this.registerSetting(new DescriptionSetting(Utils.formatColor("Use '&enick [nick]&r' when nicked.")));
      this.registerSetting(this.artifical = new ButtonSetting("Artificial", false));
      this.registerSetting(this.hideMessage = new ButtonSetting("Hide message", false));
      this.registerSetting(this.removeBots = new ButtonSetting("Remove bots", true));
   }

   @Override
   public void onDisable() {
      this.lastTrackedGameStatus = Integer.MIN_VALUE;
   }

   @Override
   public void onUpdate() {
      if (!Utils.nullCheck()) {
         this.lastTrackedGameStatus = Integer.MIN_VALUE;
      } else {
         int trackedGameStatus = this.getTrackedGameStatus();
         if (trackedGameStatus == 2 && this.lastTrackedGameStatus != 2) {
            this.artificial();
         }

         this.lastTrackedGameStatus = trackedGameStatus;
      }
   }

   @SubscribeEvent
   public void onChatReceive(ClientChatReceivedEvent e) {
      if (e.type != 2 && Utils.nullCheck()) {
         String r = Utils.stripColor(e.message.getUnformattedText());
         if (!r.isEmpty()) {
            if (this.hideMessage.isToggled() && r.startsWith("ONLINE: ")) {
               e.setCanceled(true);
               Utils.log.info("[CHAT] " + r);
            }
         }
      }
   }

   private int getTrackedGameStatus() {
      int bedwarsStatus = Utils.getBedwarsStatus();
      if (bedwarsStatus != -1) {
         return bedwarsStatus;
      }

      int skywarsStatus = Utils.getSkyWarsStatus();
      return skywarsStatus != -1 ? skywarsStatus : 0;
   }

   private void artificial() {
      if (this.artifical.isToggled()) {
         String online = this.hideMessage.isToggled() ? "ONLINE: " : "&b&lONLINE: &r";

         for (NetworkPlayerInfo networkPlayerInfo : Utils.getTablist(true)) {
            if (!this.removeBots.isToggled() || networkPlayerInfo.getResponseTime() <= 1) {
               if (this.hideMessage.isToggled()) {
                  online = online + networkPlayerInfo.getGameProfile().getName() + ", ";
               } else {
                  online = online + ScorePlayerTeam.formatPlayerName(networkPlayerInfo.getPlayerTeam(), networkPlayerInfo.getGameProfile().getName()) + "�7, ";
               }
            }
         }

         if (this.hideMessage.isToggled()) {
            Utils.log.info("[CHAT] " + online + mc.thePlayer.getName());
            return;
         }

         Utils.sendRawMessage(online + mc.thePlayer.getDisplayName().getFormattedText());
      } else {
         mc.thePlayer.sendChatMessage("/who");
      }
   }
}
