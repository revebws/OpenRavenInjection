package keystrokesmod.lazify;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import keystrokesmod.Raven;
import keystrokesmod.lazify.bridge.LazifyGui;
import keystrokesmod.lazify.bridge.LazifyCommandTree.CommandDispatcher;
import keystrokesmod.lazify.bridge.LazifyCommandTree.CommandSource;
import keystrokesmod.lazify.bridge.LazifyPlatform.Component;
import keystrokesmod.mixin.impl.accessor.IAccessorGuiPlayerTabOverlay;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.minigames.Opsec;
import keystrokesmod.module.impl.minigames.Overlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.inventory.Slot;
import net.minecraft.potion.Potion;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.IChatComponent;
import org.lwjgl.input.Keyboard;

public final class LazifyClient {
   private static LazifyClient instance;
   private final LazifyConfig config = new LazifyConfig();
   private final PlayerStatsService statsService = new PlayerStatsService();
   private final BedwarsMonitor monitor = new BedwarsMonitor();
   private final CommandDispatcher<CommandSource> commands = new CommandDispatcher<>();
   private final ResourceTimers resources = new ResourceTimers();
   private boolean settingsDown;

   private LazifyClient() {
      this.config.load();
      LazifyCommands.register(this.commands, this.config, this.monitor, this.statsService, LazifyClient::openSettingsDeferred);
   }

   private static synchronized LazifyClient get() {
      if (instance == null) {
         instance = new LazifyClient();
      }

      return instance;
   }

   public static boolean enabled() {
      Module module = ModuleManager.getModule(Overlay.class);
      return module != null && module.isEnabled();
   }

   public static void start() {
      LazifyClient client = get();
      client.monitor.onWorldChange();
      client.statsService.clear();
      client.resources.clear();
      client.settingsDown = false;
   }

   public static void stop() {
      if (instance != null) {
         instance.monitor.onWorldChange();
         instance.statsService.clear();
         instance.resources.clear();
         instance.settingsDown = false;
      }
   }

   public static synchronized void shutdown() {
      if (instance != null) {
         stop();
         instance.statsService.close();
         instance = null;
      }
   }

   public static void tick() {
      if (enabled()) {
         LazifyClient client = get();
         Minecraft game = keystrokesmod.lazify.bridge.LazifyPlatform.Minecraft.nativeGame();
         boolean input = game.inGameHasFocus && game.currentScreen == null;
         boolean overlayDown = input && Keyboard.isCreated() && Keyboard.isKeyDown(38);
         if (overlayDown && !client.settingsDown) {
            openSettings();
         }

         client.settingsDown = overlayDown;
         client.monitor.tick(keystrokesmod.lazify.bridge.LazifyPlatform.Minecraft.getInstance(), client.config, client.statsService);
         if (client.monitor.inBedwars() && !client.monitor.isLobby() && game.theWorld != null) {
            client.resources.update(sidebarLines(game), footerText(game));
         } else {
            client.resources.clear();
         }

         if (game.thePlayer != null && client.config.getBoolean("antiDebuff")) {
            game.thePlayer.removePotionEffectClient(Potion.confusion.id);
            game.thePlayer.removePotionEffectClient(Potion.blindness.id);
         }
      }
   }

   public static void openSettings() {
      keystrokesmod.lazify.bridge.LazifyPlatform.Minecraft client = keystrokesmod.lazify.bridge.LazifyPlatform.Minecraft.getInstance();
      client.setScreenAndShow(new LazifySettingsScreen(client.gui.screen(), get().config));
   }

   private static void openSettingsDeferred() {
      Raven.getScheduledExecutor()
         .schedule(
            () -> keystrokesmod.lazify.bridge.LazifyPlatform.Minecraft.nativeGame()
               .addScheduledTask(
                  () -> {
                     keystrokesmod.lazify.bridge.LazifyPlatform.Minecraft client = keystrokesmod.lazify.bridge.LazifyPlatform.Minecraft.getInstance();
                     LazifyGui.Screen parent = keystrokesmod.lazify.bridge.LazifyPlatform.Minecraft.nativeGame().currentScreen instanceof GuiChat
                        ? null
                        : client.gui.screen();
                     client.setScreenAndShow(new LazifySettingsScreen(parent, get().config));
                  }
               ),
            50L,
            TimeUnit.MILLISECONDS
         );
   }

   public static void refresh() {
      get().statsService.clear();
      get().monitor.refreshNow();
   }

   public static boolean isCommand(String message) {
      if (message != null && message.startsWith("/") && ModuleManager.getModule(Overlay.class) != null) {
         String root = message.substring(1).split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
         return root.equals("ov") || root.equals("overlay") || root.equals("lazify");
      } else {
         return false;
      }
   }

   public static boolean handleCommand(String message) {
      if (!isCommand(message)) {
         return false;
      }

      try {
         get().commands.execute(message.substring(1), new CommandSource());
      } catch (IllegalArgumentException failure) {
         new CommandSource().sendFeedback(Component.literal("[Lazify] Use /ov help for Overlay commands."));
      }

      return true;
   }

   public static boolean message(String text) {
      if (!enabled()) {
         return false;
      }

      get().monitor.onMessage(text);
      return get().monitor.shouldHideMessage(text);
   }

   public static void playerJoined(String name) {
      if (enabled()) {
         get().monitor.onPartyDetectorPlayerJoin(name);
      }
   }

   public static void worldChanged() {
      if (instance != null) {
         instance.monitor.onWorldChange();
         instance.statsService.clear();
         instance.resources.clear();
      }
   }

   static BedwarsMonitor monitor() {
      return get().monitor;
   }

   public static boolean noHurtCamEnabled() {
      return enabled() && instance != null && instance.config.getBoolean("noHurtCam");
   }

   public static boolean antiDebuffEnabled() {
      return enabled() && instance != null && instance.config.getBoolean("antiDebuff");
   }

   public static boolean inBedwars() {
      return enabled() && instance != null && instance.monitor.inBedwars();
   }

   public static String hypixelApiKey() {
      return instance == null ? "" : instance.config.hypixelApiKey();
   }

   public static void endHud() {
      if (enabled() && instance != null) {
         instance.renderScoreboardResources();
      }
   }

   public static boolean renderTable(int index, Scoreboard scoreboard, ScoreObjective scoreObjective) {
      Overlay overlay2 = overlay();
      if (overlay2 != null && overlay2.isEnabled() && overlay2.tableEnabled() && instance != null && instance.monitor.inBedwars()) {
         Minecraft minecraft = keystrokesmod.lazify.bridge.LazifyPlatform.Minecraft.nativeGame();
         if (minecraft.getNetHandler() != null && minecraft.thePlayer != null) {
            String text = overlay2.resourceLocation() == 1 && !instance.monitor.isLobby()
               ? ResourceTimers.line(instance.resources.current(), overlay2.showDiamonds(), overlay2.showEmeralds(), false)
               : "";
            ScaledResolution scaledResolution = new ScaledResolution(minecraft);
            GlStateManager.pushMatrix();

            try {
               StatsTable.render(
                  index,
                  scaledResolution.getScaledHeight(),
                  scoreboard,
                  scoreObjective,
                  minecraft.getNetHandler().getPlayerInfoMap(),
                  instance.monitor.players(),
                  overlay2.tableStyle(text)
               );
            } finally {
               GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
               GlStateManager.enableTexture2D();
               GlStateManager.popMatrix();
            }

            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private void renderScoreboardResources() {
      Overlay overlay2 = overlay();
      if (overlay2 != null && overlay2.resourceLocation() == 2 && this.monitor.inBedwars() && !this.monitor.isLobby()) {
         Minecraft minecraft = keystrokesmod.lazify.bridge.LazifyPlatform.Minecraft.nativeGame();
         if (minecraft.theWorld != null && minecraft.thePlayer != null && !minecraft.gameSettings.showDebugInfo) {
            String text = ResourceTimers.line(this.resources.current(), overlay2.showDiamonds(), overlay2.showEmeralds(), true);
            if (!text.isEmpty()) {
               Scoreboard scoreboard = minecraft.theWorld.getScoreboard();
               ScoreObjective scoreObjective = sidebarObjective(minecraft, scoreboard);
               if (scoreObjective != null) {
                  FontRenderer fontRendererObj2 = minecraft.fontRendererObj;
                  List<Score> list = sidebarScores(scoreboard, scoreObjective);
                  int displayName = fontRendererObj2.getStringWidth(scoreObjective.getDisplayName());

                  for (Score score : list) {
                     String playerName = ScorePlayerTeam.formatPlayerName(scoreboard.getPlayersTeam(score.getPlayerName()), score.getPlayerName());
                     displayName = Math.max(displayName, fontRendererObj2.getStringWidth(playerName + ": §c" + score.getScorePoints()));
                  }

                  ScaledResolution scaledResolution = new ScaledResolution(minecraft);
                  int index = list.size() * fontRendererObj2.FONT_HEIGHT;
                  int scaledHeight = scaledResolution.getScaledHeight() / 2 + index / 3;
                  int index2 = scaledHeight - index - fontRendererObj2.FONT_HEIGHT - 1;
                  int scaledWidth = scaledResolution.getScaledWidth() - 1;
                  int stringWidth = fontRendererObj2.getStringWidth(text);
                  int scaledWidth2 = Math.min(scaledResolution.getScaledWidth() - displayName - 5, scaledWidth - stringWidth - 4);
                  Gui.drawRect(scaledWidth2, index2 - fontRendererObj2.FONT_HEIGHT - 2, scaledWidth, index2 - 1, 1342177280);
                  fontRendererObj2.drawStringWithShadow(text, scaledWidth - 2 - stringWidth, index2 - fontRendererObj2.FONT_HEIGHT - 1, 16777215);
                  GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
               }
            }
         }
      }
   }

   private static Overlay overlay() {
      return ModuleManager.getModule(Overlay.class) instanceof Overlay overlay2 ? overlay2 : null;
   }

   private static ScoreObjective sidebarObjective(Minecraft minecraft, Scoreboard scoreboard) {
      ScorePlayerTeam name = scoreboard.getPlayersTeam(minecraft.thePlayer.getName());
      if (name != null && name.getChatFormat().getColorIndex() >= 0) {
         ScoreObjective objectiveInDisplaySlot = scoreboard.getObjectiveInDisplaySlot(3 + name.getChatFormat().getColorIndex());
         if (objectiveInDisplaySlot != null) {
            return objectiveInDisplaySlot;
         }
      }

      return scoreboard.getObjectiveInDisplaySlot(1);
   }

   private static List<Score> sidebarScores(Scoreboard scoreboard, ScoreObjective scoreObjective) {
      ArrayList arrayList = new ArrayList();

      for (Score score : scoreboard.getSortedScores(scoreObjective)) {
         if (score.getPlayerName() != null && !score.getPlayerName().startsWith("#")) {
            arrayList.add(score);
         }
      }

      return arrayList.size() > 15 ? new ArrayList<>(arrayList.subList(arrayList.size() - 15, arrayList.size())) : arrayList;
   }

   private static List<String> sidebarLines(Minecraft minecraft) {
      ArrayList arrayList = new ArrayList();
      Scoreboard scoreboard = minecraft.theWorld.getScoreboard();
      ScoreObjective scoreObjective = minecraft.thePlayer == null ? scoreboard.getObjectiveInDisplaySlot(1) : sidebarObjective(minecraft, scoreboard);
      if (scoreObjective == null) {
         return arrayList;
      }

      for (Score score : sidebarScores(scoreboard, scoreObjective)) {
         arrayList.add(ScorePlayerTeam.formatPlayerName(scoreboard.getPlayersTeam(score.getPlayerName()), score.getPlayerName()));
      }

      return arrayList;
   }

   private static String footerText(Minecraft minecraft) {
      if (minecraft.ingameGUI != null && minecraft.ingameGUI.getTabList() != null) {
         IChatComponent footer = ((IAccessorGuiPlayerTabOverlay)minecraft.ingameGUI.getTabList()).getFooter();
         return footer == null ? "" : footer.getFormattedText();
      } else {
         return "";
      }
   }

   public static boolean middleClickShop(GuiContainer screen, Slot slot, int button) {
      Minecraft game = keystrokesmod.lazify.bridge.LazifyPlatform.Minecraft.nativeGame();
      if (inBedwars()
         && instance.config.getBoolean("middleClickShop")
         && (button == 0 || button == 1)
         && !game.gameSettings.keyBindSneak.isKeyDown()
         && slot != null
         && slot.getHasStack()
         && game.thePlayer != null
         && game.playerController != null
         && !screen.inventorySlots.inventorySlots.isEmpty()) {
         String title = screen.inventorySlots.getSlot(0).inventory.getDisplayName().getUnformattedText().toLowerCase(Locale.ROOT);
         boolean shop = false;

         for (String name : new String[]{"quick buy", "blocks", "melee", "armor", "tools", "ranged", "potions", "utility", "shop"}) {
            if (title.contains(name)) {
               shop = true;
               break;
            }
         }

         if (!shop) {
            return false;
         }

         int index = Opsec.shopSlot(slot.slotNumber);
         if (index >= 0) {
            game.playerController.windowClick(screen.inventorySlots.windowId, index, 2, 0, game.thePlayer);
         }

         return true;
      } else {
         return false;
      }
   }
}
