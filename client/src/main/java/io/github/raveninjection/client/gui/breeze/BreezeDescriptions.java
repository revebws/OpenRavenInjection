package io.github.raveninjection.client.gui.breeze;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import keystrokesmod.module.Module;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.DescriptionSetting;

public final class BreezeDescriptions {
   private static final Map<String, String> TEXT = new HashMap<>();
   private static final Map<Module, String> CACHE = new IdentityHashMap<>();

   private BreezeDescriptions() {
   }

   private static void put(String name, String text) {
      TEXT.put(key(name), text);
   }

   private static String key(String name) {
      StringBuilder builder = new StringBuilder(name.length());

      for (int i = 0; i < name.length(); i++) {
         char c = name.charAt(i);
         if (Character.isLetterOrDigit(c)) {
            builder.append(Character.toLowerCase(c));
         }
      }

      return builder.toString();
   }

   static String of(Module module) {
      String cached = CACHE.get(module);
      if (cached != null) {
         return cached;
      }

      String text = TEXT.get(key(module.getName()));
      if (text == null) {
         for (Setting setting : module.getSettings()) {
            if (setting instanceof DescriptionSetting description) {
               String desc = description.getDesc();
               if (desc != null && !desc.trim().isEmpty() && desc.length() < 90) {
                  text = desc.trim();
                  break;
               }
            }
         }
      }

      if (text == null) {
         text = fallback(module);
      }

      CACHE.put(module, text);
      return text;
   }

   public static String describe(Module module) {
      String text = of(module);
      return text.equals(fallback(module)) ? null : text;
   }

   static void invalidate() {
      CACHE.clear();
   }

   private static String fallback(Module module) {
      return switch (module.moduleCategory()) {
         case combat -> "Combat utility for fights.";
         case movement -> "Changes how you move.";
         case player -> "Automates actions for your player.";
         case world -> "Changes how you interact with the world.";
         case network -> "Changes how packets are sent.";
         case render -> "Changes what you see on screen.";
         case minigames -> "Tools for server minigames.";
         case client -> "Client configuration.";
         case profiles -> "Saved profile. Enable it to load the configuration.";
         case scripts -> "Custom script module.";
         default -> module.getName().toLowerCase(Locale.ROOT) + " module.";
      };
   }

   static {
      put("Aim Assist", "Automatically aims at the target.");
      put("AntiKnockback", "Reduces the knockback you take from hits.");
      put("Attribute Swap", "Hits with your sword and swaps to a knockback stick for the knockback.");
      put("Auto Block", "Blocks with your sword while fighting.");
      put("Auto Clicker", "Clicks for you while the attack key is held.");
      put("ClickAssist", "Adds extra clicks to the ones you make.");
      put("Displace", "Shifts your position slightly during fights.");
      put("Hit Select", "Times your hits for the best trades.");
      put("Hitboxes", "Expands the hitboxes of other players.");
      put("KillAura", "Automatically attacks entities around you.");
      put("Knockback Delay", "Delays received knockback for a short time.");
      put("Piercing", "Hits targets through other entities.");
      put("Raw Input", "Reads mouse input directly from the device.");
      put("Reach", "Extends your attack and interaction range.");
      put("Criticals", "Makes your hits land as critical hits.");
      put("Reduce", "Lowers the knockback you receive.");
      put("RightClicker", "Right clicks for you while the use key is held.");
      put("AutoBow", "Silently aims your bow at where enemies will be when the arrow arrives and can sidestep incoming arrows.");
      put("AutoRod", "Predicts where nearby enemies will move, silently throws your rod there and swaps back to your sword.");
      put("ReviveAura", "Silently aims at and clicks the head of downed players.");
      put("TPAura", "Teleports to targets to attack them.");
      put("Velocity", "Changes how much velocity you take.");
      put("SprintReset", "Resets your sprint state after hits to deal more knockback.");
      put("TimerRange", "Uses timer lag to close the distance to your target and hit first.");
      put("Auto Requeue", "Joins the next game when a match ends.");
      put("Auto Who", "Runs /who when a game starts.");
      put("Bed Wars", "Helpful information and tools for Bed Wars.");
      put("Bridge Info", "Shows details while playing The Bridge.");
      put("Duels Stats", "Shows the stats of your duel opponents.");
      put("Murder Mystery", "Reveals the murderer and the detective.");
      put("Overlay", "Displays player stats over the tab list.");
      put("Sky Wars", "Helpful information and tools for Sky Wars.");
      put("Speed Builders", "Helps you copy the build faster.");
      put("Sumo Fences", "Shows the edges of the sumo platform.");
      put("WoolWars", "Helpful information and tools for Wool Wars.");
      put("45 Jump", "Jumps at a 45 degree angle for extra speed.");
      put("BHop", "Bunny hops to move faster.");
      put("Boost", "Gives you a short burst of speed.");
      put("Dolphin", "Swims faster and smoother through water.");
      put("Fly", "Allows you to fly in survival.");
      put("Instant Stop", "Stops your movement immediately.");
      put("InvMove", "Lets you move while a container is open.");
      put("Keep Sprint", "Keeps your sprint when attacking.");
      put("Long Jump", "Jumps much further than normal.");
      put("Movement Fix", "Corrects movement for server side rotations.");
      put("NoSlow", "Removes the slowdown from using items.");
      put("Null Move", "Prevents opposite keys from cancelling.");
      put("Phase", "Moves you through blocks.");
      put("Speed", "Increases your movement speed.");
      put("Step", "Walks up full blocks without jumping.");
      put("Target Strafe", "Circles around your KillAura target.");
      put("Sprint", "Automatically sprints for you.");
      put("Stasis", "Freezes your movement in place.");
      put("Stop Motion", "Stops all of your motion instantly.");
      put("Teleport", "Teleports you to where you are looking.");
      put("Timer", "Changes the speed of the game timer.");
      put("Disabler", "Changes packets for specific server checks.");
      put("VClip", "Teleports you up or down through blocks.");
      put("Backtrack", "Hits players at their previous positions.");
      put("Blink", "Holds back your packets to teleport.");
      put("Fake Lag", "Simulates a laggy connection.");
      put("Freeze", "Freezes your position on the server.");
      put("Lag Range", "Lags you in only when targets are close.");
      put("Limbo", "Sends you to limbo safely.");
      put("AntiCheat", "Detects suspicious behaviour from players.");
      put("AntiCheat Detect", "Detects the anticheat of the server.");
      put("Chat Bypass", "Bypasses simple chat filters.");
      put("Debug", "Shows debugging information.");
      put("Fake Chat", "Sends fake messages to your own chat.");
      put("Hit Particles", "Shows extra particles on every hit.");
      put("Latency Alerts", "Alerts you when your connection lags.");
      put("Name Hider", "Hides your name on screen.");
      put("View Packets", "Shows the packets you send and receive.");
      put("Anti Fireball", "Deflects incoming fireballs.");
      put("AntiPearl", "Fires a fireball to intercept ender pearls in flight.");
      put("AntiAFK", "Prevents you from being kicked for idling.");
      put("Auto Jump", "Jumps automatically while moving.");
      put("Auto Swap", "Swaps to the next stack when one runs out.");
      put("Auto Tool", "Automatically selects the best tool for the block you are breaking.");
      put("AutoBedDef", "Defends your bed with blocks automatically.");
      put("AutoBlockin", "Surrounds you with blocks automatically.");
      put("AutoHeadHitter", "Jumps and builds a block ceiling ahead of you for head hitting.");
      put(
         "AutoPlace",
         "Telly, Speed Telly and Diagonal Speed Telly bridging. Walk forward to an edge for Speed or Diagonal; for Telly, walk toward an edge holding back with left or right."
      );
      put("AutoLadder", "Climbs ladders faster.");
      put("BedAura", "Breaks nearby beds automatically.");
      put("BetterDefense", "Improves your bed defense placements.");
      put("Bridge Assist", "Sneaks at block edges while bridging.");
      put("Chest Stealer", "Takes items from chests automatically.");
      put("Clutch", "Places a block under you when falling.");
      put("Delay Remover", "Removes the delay between hits.");
      put("Fast Mine", "Breaks blocks faster.");
      put("Fast Place", "Allows placing blocks faster.");
      put("Freecam", "Moves your camera freely around the world.");
      put("Ghost Hand", "Interacts with blocks through walls.");
      put("Hide Window", "Hides the game window with a key.");
      put("InvManager", "Sorts and cleans your inventory.");
      put("NoFall", "Prevents you from taking fall damage.");
      put("AntiVoid", "Brings you back when you fall into the void.");
      put("AutoPot", "Throws splash potions when you need them.");
      put("NoRotate", "Ignores rotations sent by the server.");
      put("SafeWalk", "Stops you from walking off edges.");
      put("Scaffold", "Places blocks under you while moving.");
      put("ToggleSounds", "Plays a sound when you toggle modules.");
      put("Tower", "Builds straight up quickly.");
      put("Water Bucket", "Places water before you hit the ground.");
      put("Anti Debuff", "Removes the visual effects of debuffs.");
      put("Anti Shuffle", "Removes scrambled text in chat.");
      put("Arrows", "Points arrows towards nearby players.");
      put("BedESP", "Highlights beds through walls.");
      put("Block Overlay", "Outlines the block you are looking at.");
      put("BlockESP", "Highlights chosen blocks through walls.");
      put("BreakProgress", "Shows how far a block is broken.");
      put("Chams", "Renders players through walls.");
      put("ChestESP", "Highlights chests through walls.");
      put("Damage Tags", "Shows damage numbers when you hit.");
      put("Damage Tint", "Tints the screen when you take damage.");
      put("ExtendCamera", "Pulls the third person camera further back.");
      put("Extra Bobbing", "Adds extra view bobbing while walking.");
      put("Fall View", "Shows where you will land.");
      put("Free Look", "Looks around without turning your player.");
      put("GUI", "Changes how the game interface looks.");
      put("HUD", "Displays your enabled modules on screen.");
      put("Opsec", "Hides identifying Bed Wars details: masks your server-side Quick Buy layout and adds ping in Bed Wars lobbies.");
      put("Denick", "Tells you the real name of nicked players who use their own skin and tags nicked players in tab.");
      put("PartyDetector", "Warns you when a full party joins your Bed Wars lobby at once.");
      put("AutoQueue", "Queues the next Bed Wars game after you win or lose.");
      put("AutoMapDodge", "Requeues when a Bed Wars game starts on a blacklisted map.");
      put("Hold Look", "Locks your view while a key is held.");
      put("Indicators", "Shows indicators for nearby threats.");
      put("Item Physics", "Makes dropped items lie flat.");
      put("ItemESP", "Highlights dropped items through walls.");
      put("MobESP", "Highlights mobs through walls.");
      put("Nametags", "Shows detailed nametags above players.");
      put("NoCameraClip", "Stops the camera clipping into blocks.");
      put("NoHurtCam", "Removes the camera shake when hurt.");
      put("Notifications", "Shows notifications for client events.");
      put("PlayerESP", "Highlights players through walls.");
      put("Potion HUD", "Displays your active potion effects.");
      put("Radar", "Shows nearby players on a small radar.");
      put("Saturation", "Shows your hidden saturation level.");
      put("TNT Timer", "Shows when primed TNT will explode.");
      put("TargetHUD", "Shows information about your target.");
      put("Tracers", "Draws lines to nearby players.");
      put("Trajectories", "Shows where projectiles will land.");
      put("Xray", "Shows ores through blocks.");
      put("Anti Bot", "Stops modules from targeting or attacking bots.");
      put("Weather", "Changes the weather you see.");
      put("Chat Commands", "Runs client commands from the chat.");
      put("Command line", "Opens the command console in the GUI.");
      put("Gui", "Opens and configures this click GUI.");
      put("Relationships", "Manages your friends and enemies.");
      put("Rise", "Switches to the Rise interface.");
      put("Settings", "General client settings.");
      put("Slinky", "Switches to the Slinky interface.");
      put("Unload", "Removes the client from the game.");
      put("Manager", "Loads and manages your scripts.");
      put("ArmorHUD", "Displays your equipped armor and held item.");
      put("AutoCrystal", "Automatically places and attacks end crystals.");
      put("AutoTotem", "Automatically replenishes the totem in hand.");
   }
}
