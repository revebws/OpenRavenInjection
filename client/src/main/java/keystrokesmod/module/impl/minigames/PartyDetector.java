package keystrokesmod.module.impl.minigames;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.ClientChatReceivedEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import io.github.raveninjection.client.event.game.TickEvent.ClientTickEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.hypixel.HypixelSession;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

public class PartyDetector extends Module {
   private final ButtonSetting pingSound;
   private final ButtonSetting showMissed;
   private final ButtonSetting twos;
   private final ButtonSetting threes;
   private final ButtonSetting fours;
   private final ButtonSetting fourVsFour;
   private World world;
   private HypixelSession session = HypixelSession.NONE;
   private int sessionTicks;
   private int playerCounter;
   private long lastJoinTime;
   private boolean countingPlayers;
   private int alertTicks;
   private int alertSize;
   private int missedCounter;
   private boolean alertedMissed;
   private int missedTicks;
   private boolean gameStarted;

   public PartyDetector() {
      super("PartyDetector", category.minigames);
      this.registerSetting(new DescriptionSetting("Detects when a party joins your Bed Wars lobby."));
      this.registerSetting(this.pingSound = new ButtonSetting("Ping sound", true));
      this.registerSetting(this.showMissed = new ButtonSetting("Show missed players", true));
      this.registerSetting(this.twos = new ButtonSetting("Bedwars 2s", true));
      this.registerSetting(this.threes = new ButtonSetting("Bedwars 3s", true));
      this.registerSetting(this.fours = new ButtonSetting("Bedwars 4s", true));
      this.registerSetting(this.fourVsFour = new ButtonSetting("Bedwars 4v4", true));
      this.closetModule = true;
   }

   @Override
   public void onDisable() {
      this.reset();
      this.world = null;
   }

   private void reset() {
      this.session = HypixelSession.NONE;
      this.sessionTicks = 0;
      this.playerCounter = 0;
      this.lastJoinTime = 0L;
      this.countingPlayers = false;
      this.alertTicks = 0;
      this.alertSize = 0;
      this.missedCounter = 0;
      this.alertedMissed = false;
      this.missedTicks = 0;
      this.gameStarted = false;
   }

   @SubscribeEvent
   public void onClientTick(ClientTickEvent clientTickEvent) {
      if (clientTickEvent.phase == Phase.END && Utils.nullCheck()) {
         if (mc.theWorld != this.world) {
            this.world = mc.theWorld;
            this.reset();
         }

         if (++this.sessionTicks >= 10) {
            this.sessionTicks = 0;
            this.session = HypixelSession.current();
         }

         if (this.alertTicks > 0 && --this.alertTicks == 0 && !this.gameStarted) {
            this.alert(this.alertSize);
         }

         if (this.session.bedwarsPreGame && this.showMissed.isToggled() && !this.alertedMissed && ++this.missedTicks >= 10) {
            for (EntityPlayer entityPlayer : mc.theWorld.playerEntities) {
               if (entityPlayer != null && entityPlayer != mc.thePlayer && entityPlayer.getUniqueID().version() == 2) {
                  this.missedCounter++;
               }
            }

            if (this.missedCounter != 0) {
               Utils.sendMessage("Missed players: &e" + this.missedCounter);
            }

            this.alertedMissed = true;
         }
      }
   }

   @SubscribeEvent
   public void onEntityJoinWorld(EntityJoinWorldEvent entityJoinWorldEvent) {
      if (entityJoinWorldEvent.entity instanceof EntityPlayer && entityJoinWorldEvent.entity != mc.thePlayer && this.session.bedwarsPreGame) {
         int index = this.partySize(this.session);
         if (index != 0) {
            long time = System.currentTimeMillis();
            if (!this.countingPlayers) {
               this.lastJoinTime = time;
            }

            if (time - this.lastJoinTime <= 1000L) {
               this.playerCounter++;
               this.countingPlayers = true;
            } else {
               this.countingPlayers = false;
               this.lastJoinTime = 0L;
               this.playerCounter = 0;
            }

            if (this.playerCounter != 0 && this.playerCounter >= index) {
               this.alertSize = index;
               this.alertTicks = 1;
               this.playerCounter = 0;
               this.lastJoinTime = 0L;
               this.countingPlayers = false;
            }
         }
      }
   }

   @SubscribeEvent
   public void onChat(ClientChatReceivedEvent clientChatReceivedEvent) {
      if (clientChatReceivedEvent.type != 2 && clientChatReceivedEvent.message != null) {
         if (clientChatReceivedEvent.message.getUnformattedText().contains("The game starts in 1 second!")) {
            this.gameStarted = true;
         }
      }
   }

   private void alert(int index) {
      if (Utils.nullCheck()) {
         Utils.sendMessage("&cWarning: &e" + index + "&f players joined! &8(&9Party&8)");
         if (this.pingSound.isToggled()) {
            mc.thePlayer.playSound("random.orb", 1.0F, 0.2F);
         }
      }
   }

   int partySize(HypixelSession hypixelSession) {
      if (hypixelSession.fourVsFour && this.fourVsFour.isToggled()) {
         return 4;
      } else if (hypixelSession.fours && this.fours.isToggled()) {
         return 4;
      } else if (hypixelSession.threes && this.threes.isToggled()) {
         return 3;
      } else {
         return hypixelSession.doubles && this.twos.isToggled() ? 2 : 0;
      }
   }
}
