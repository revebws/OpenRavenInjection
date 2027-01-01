package keystrokesmod.module.impl.world;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.ClientChatReceivedEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import io.github.raveninjection.client.event.game.WorldEvent;
import io.github.raveninjection.client.platform.NativeSymbols;
import io.github.raveninjection.client.runtime.ChatMessageRuntime;
import java.util.HashMap;
import java.util.IdentityHashMap;
import keystrokesmod.Raven;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.player.Freecam;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Chat;
import keystrokesmod.utility.Utils;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.event.HoverEvent;
import net.minecraft.event.HoverEvent.Action;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Team;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatStyle;

public class AntiBot extends Module {
   private static final HashMap<EntityPlayer, Long> entities = new HashMap<>();
   private static final IdentityHashMap<EntityPlayer, Boolean> delayedResults = new IdentityHashMap<>();
   private static final IdentityHashMap<EntityPlayer, Boolean> plainResults = new IdentityHashMap<>();
   private static int cachedTick = Integer.MIN_VALUE;
   private static Object cachedWorld;
   private static Object cachedPlayer;
   private static SliderSetting spawnDelay;
   private static SliderSetting respawnDelay;
   private static SliderSetting pitSpawn;
   private static ButtonSetting tablist;
   private ButtonSetting printWorldJoin;
   private static long respawnTime;

   public AntiBot() {
      super("Anti Bot", category.world);
      this.registerSetting(spawnDelay = new SliderSetting("Delay (spawn)", true, -1.0, 0.5, 15.0, 0.5, "Delay"));
      spawnDelay.setSuffix(" second");
      this.registerSetting(respawnDelay = new SliderSetting("Delay (respawn)", " second", true, -1.0, 0.5, 15.0, 0.5));
      this.registerSetting(pitSpawn = new SliderSetting("Pit spawn", true, -1.0, 70.0, 120.0, 1.0));
      this.registerSetting(tablist = new ButtonSetting("Tab list", false));
      this.registerSetting(this.printWorldJoin = new ButtonSetting("Print world join", false));
      this.closetModule = true;
      this.liteModule = true;
   }

   @SubscribeEvent
   public void onEntityJoin(EntityJoinWorldEvent e) {
      if ((e.entity instanceof EntityPlayer || Raven.DEBUG) && e.entity != mc.thePlayer) {
         if (spawnDelay.getInput() != -1.0 && e.entity instanceof EntityPlayer) {
            entities.put((EntityPlayer)e.entity, System.currentTimeMillis());
            delayedResults.remove(e.entity);
         }

         if (this.printWorldJoin.isToggled()) {
            this.printJoin((EntityPlayer)e.entity, false);
         }
      }
   }

   @SubscribeEvent
   public void onChat(ClientChatReceivedEvent e) {
      if (e.type != 2 && Utils.nullCheck() && respawnDelay.getInput() != -1.0) {
         if (Utils.stripColor(e.message.getUnformattedText()).equals("You have respawned!")) {
            respawnTime = System.currentTimeMillis();
            clearCache();
         }
      }
   }

   @SubscribeEvent
   public void onWorldUnload(WorldEvent.Unload e) {
      if (e.world == mc.theWorld) {
         entities.clear();
         respawnTime = 0L;
         clearCache();
      }
   }

   @Override
   public void onUpdate() {
      if (spawnDelay.getInput() != -1.0 && !entities.isEmpty()) {
         long cutoff = System.currentTimeMillis() - (long)(spawnDelay.getInput() * 1000.0);
         entities.values().removeIf(n -> n <= cutoff);
      }
   }

   @Override
   public void onDisable() {
      entities.clear();
      respawnTime = 0L;
      clearCache();
   }

   private static void clearCache() {
      delayedResults.clear();
      plainResults.clear();
      cachedTick = Integer.MIN_VALUE;
      cachedWorld = null;
      cachedPlayer = null;
   }

   public static boolean isBot(Entity entity) {
      return isBot(entity, true);
   }

   public static boolean isBot(Entity entity, boolean useDelays) {
      if (!ModuleManager.antiBot.isEnabled()) {
         return false;
      } else if (Freecam.freeEntity != null && Freecam.freeEntity == entity) {
         return true;
      } else if (!(entity instanceof EntityPlayer entityPlayer)) {
         return true;
      } else if (mc.isCallingFromMinecraftThread() && mc.thePlayer != null) {
         if (cachedTick != mc.thePlayer.ticksExisted || cachedWorld != mc.theWorld || cachedPlayer != mc.thePlayer) {
            cachedTick = mc.thePlayer.ticksExisted;
            cachedWorld = mc.theWorld;
            cachedPlayer = mc.thePlayer;
            delayedResults.clear();
            plainResults.clear();
         }

         IdentityHashMap identityHashMap = useDelays ? delayedResults : plainResults;
         Boolean boolean2 = (Boolean)identityHashMap.get(entityPlayer);
         if (boolean2 != null) {
            return boolean2;
         }

         boolean bot = computeBot(entityPlayer, useDelays);
         identityHashMap.put(entityPlayer, bot);
         return bot;
      } else {
         return computeBot(entityPlayer, useDelays);
      }
   }

   private static boolean computeBot(EntityPlayer entityPlayer, boolean flag) {
      if (flag && spawnDelay.getInput() != -1.0 && !entities.isEmpty() && entities.containsKey(entityPlayer)) {
         return true;
      }

      if (flag && respawnDelay.getInput() != -1.0 && respawnTime != 0L && System.currentTimeMillis() - respawnTime < respawnDelay.getInput() * 1000.0) {
         return true;
      }

      if (entityPlayer.isDead) {
         return true;
      }

      if (Utils.removeFormatCodes(entityPlayer.getName()).trim().isEmpty()) {
         return true;
      }

      if (tablist.isToggled() && !inTablist(entityPlayer.getName())) {
         return true;
      }

      if (entityPlayer.getHealth() != 20.0F && entityPlayer.getName().startsWith("§c")) {
         return true;
      }

      if (pitSpawn.getInput() != -1.0 && entityPlayer.posY >= pitSpawn.getInput()) {
         return true;
      }

      if (entityPlayer.maxHurtTime == 0) {
         if (entityPlayer.getHealth() == 20.0F) {
            String unformattedText = entityPlayer.getDisplayName().getUnformattedText();
            if (unformattedText.length() == 10 && unformattedText.charAt(0) != 167) {
               return true;
            }

            if (unformattedText.length() == 12 && entityPlayer.isPlayerSleeping() && unformattedText.charAt(0) == 167) {
               return true;
            }

            if (unformattedText.length() >= 7 && unformattedText.charAt(2) == '[' && unformattedText.charAt(3) == 'N' && unformattedText.charAt(6) == ']') {
               return true;
            }

            if (entityPlayer.getName().contains(" ")) {
               return true;
            }
         } else if (entityPlayer.isInvisible()) {
            String unformattedText2 = entityPlayer.getDisplayName().getUnformattedText();
            if (unformattedText2.length() >= 3 && unformattedText2.charAt(0) == 167 && unformattedText2.charAt(1) == 'c') {
               return true;
            }
         }
      }

      return false;
   }

   private static boolean inTablist(String name) {
      NetHandlerPlayClient handler = mc.getNetHandler();
      NetworkPlayerInfo self = handler.getPlayerInfo(mc.thePlayer.getUniqueID());

      for (NetworkPlayerInfo info : handler.getPlayerInfoMap()) {
         if (info != null && info != self && name.equals(info.getGameProfile().getName())) {
            return true;
         }
      }

      return false;
   }

   public void printJoin(EntityPlayer p, boolean watchdog) {
      String s = "&7Entity &b" + p.getEntityId() + " &7joined: &r" + p.getDisplayName().getUnformattedText() + (watchdog ? " &7(&cwatchdog&7)" : "");

      try {
         ChatComponentText text = new ChatComponentText(Chat.color("&7[&dR&7]&r " + s));
         String hover = "&ename: &r"
            + p.getName()
            + "\n&edisplay name: &r"
            + p.getDisplayName().getUnformattedText()
            + "\n&estripped: &r"
            + Chat.strip(p.getDisplayName().getUnformattedText())
            + "\n&euuid: &7"
            + p.getUniqueID()
            + "\n&ex: &7"
            + p.posX
            + "\n&ey: &7"
            + p.posY
            + "\n&ez: &7"
            + p.posZ
            + "\n&eyaw: &7"
            + p.rotationYaw
            + "\n&epitch: &7"
            + p.rotationPitch
            + "\n&ehealth: &7"
            + p.getHealth()
            + "\n&ehurt time: &7"
            + p.hurtTime
            + "/"
            + p.maxHurtTime
            + "\n&einvisible: &7"
            + p.isInvisible()
            + "\n&eitem: &7"
            + (p.getHeldItem() == null ? "null" : p.getHeldItem().getDisplayName())
            + (watchdog ? "" : "\n&ebot: &7" + isBot(p, false));
         Team team = p.getTeam();
         if (team != null) {
            hover = hover + "\n&eteam: &7" + team.getRegisteredName();
         } else {
            hover = hover + "\n&eteam: &7null";
         }

         NetworkPlayerInfo info = Utils.info(p);
         if (info != null) {
            hover = hover + "\n&etablist: &7true";
            ScorePlayerTeam t = info.getPlayerTeam();
            hover = hover + "\n&enetwork team: &7" + (t == null ? "null" : t.getTeamName()) + "\n&eping: &7" + info.getResponseTime();
         } else {
            hover = hover + "\ntablist: false";
         }

         ChatStyle style = new ChatStyle();
         style.setChatHoverEvent(new HoverEvent(Action.SHOW_TEXT, new ChatComponentText(Chat.color(hover))));
         text.setChatStyle(style);
         ChatMessageRuntime.message(mc.thePlayer, text);
      } catch (Exception ex) {
         Chat.moduleMessage(this, s + " &7(&c" + NativeSymbols.simpleName(ex.getClass()) + "&7)");
      }
   }
}
