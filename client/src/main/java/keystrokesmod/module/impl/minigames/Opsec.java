package keystrokesmod.module.impl.minigames;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.TickEvent.ClientTickEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import io.github.raveninjection.client.runtime.ClientPaths;
import java.io.File;
import java.util.List;
import java.util.UUID;
import keystrokesmod.Raven;
import keystrokesmod.event.GameTickEvent;
import keystrokesmod.lag.api.EnumLagDirection;
import keystrokesmod.lag.api.LagRequest;
import keystrokesmod.lag.timeout.AbstractTimeout;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.minigames.opsec.OpsecStore;
import keystrokesmod.module.impl.minigames.opsec.QuickBuyEditCooldown;
import keystrokesmod.module.impl.minigames.opsec.QuickBuyGrid;
import keystrokesmod.module.impl.minigames.opsec.QuickBuyItems;
import keystrokesmod.module.impl.minigames.opsec.QuickBuyLayout;
import keystrokesmod.module.impl.minigames.opsec.QuickBuyScreen;
import keystrokesmod.module.impl.minigames.opsec.QuickBuySetup;
import keystrokesmod.module.impl.minigames.opsec.QuickBuyView;
import keystrokesmod.module.impl.minigames.opsec.OpsecStore.Account;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.scoreboard.ScoreObjective;

public class Opsec extends Module {
   private static final int LOBBY = 0;
   private static final int NOT_LOBBY = 1;
   private static final int UNKNOWN = 2;
   private static final long WARNING_DELAY_MS = 500L;
   private static final long REFRESH_INTERVAL_MS = 50L;
   public static Slot drawingSlot;
   private final ButtonSetting antiQuickbuyIdentify;
   private final ButtonSetting antiPingIdentify;
   private final SliderSetting pingBoost;
   private final OpsecStore store = new OpsecStore(new File(ClientPaths.directory(), "opsec.json"));
   private final QuickBuySetup setup = new QuickBuySetup(this, this.store);
   private final QuickBuyEditCooldown editCooldown = new QuickBuyEditCooldown();
   private LagRequest pingHold;
   private WorldClient pingHoldWorld;
   private boolean inBedwarsLobby;
   private QuickBuyView view;
   private int warnedWindowId = Integer.MIN_VALUE;
   private int lastWindowId = Integer.MIN_VALUE;
   private long windowOpenedAt;

   public Opsec() {
      super("Opsec", category.minigames);
      this.registerSetting(new DescriptionSetting("Hide identifying server-side Bed Wars layouts."));
      this.registerSetting(this.antiQuickbuyIdentify = new ButtonSetting("Anti Quickbuy Identify", true));
      this.registerSetting(this.antiPingIdentify = new ButtonSetting("Anti Ping Identify", false));
      this.registerSetting(this.pingBoost = new SliderSetting("Ping Boost", "ms", 100.0, 50.0, 1000.0, 50.0));
      this.registerSetting(new ButtonSetting("Setup", () -> this.openSetupScreen(mc.currentScreen, null, null, null)));
      this.pingBoost.visible = false;
   }

   @Override
   public void onEnable() {
      this.updatePingHold();
   }

   @Override
   public void onDisable() {
      this.inBedwarsLobby = false;
      this.releasePingHold();
      this.view = null;
      this.editCooldown.reset();
      if (this.setup.isActive()) {
         this.setup.stop();
      }
   }

   @Override
   public void guiUpdate() {
      this.pingBoost.setVisible(this.antiPingIdentify.isToggled(), this);
   }

   @Override
   public void guiButtonToggled(ButtonSetting buttonSetting) {
      if (buttonSetting == this.antiPingIdentify) {
         this.guiUpdate();
         this.updatePingHold();
      }

      if (buttonSetting == this.antiQuickbuyIdentify && !this.antiQuickbuyIdentify.isToggled()) {
         this.view = null;
         this.editCooldown.reset();
         if (this.setup.isActive()) {
            this.setup.stop();
         }
      }
   }

   @SubscribeEvent
   public void onClientTick(ClientTickEvent clientTickEvent) {
      if (clientTickEvent.phase == Phase.END) {
         this.setup.tick();
         this.updatePingHold();
         this.releaseDelayedPackets();
      }
   }

   @SubscribeEvent
   public void onGameTick(GameTickEvent gameTickEvent) {
      this.releaseDelayedPackets();
   }

   @SubscribeEvent
   public void onRenderTick(RenderTickEvent renderTickEvent) {
      this.releaseDelayedPackets();
   }

   private void releaseDelayedPackets() {
      if (this.pingHold != null) {
         long input = (long)this.pingBoost.getInput();
         Raven.lagHandler.releaseExpiredPackets(EnumLagDirection.INBOUND, input);
         Raven.lagHandler.releaseExpiredPackets(EnumLagDirection.OUTBOUND, input);
      }
   }

   private void updatePingHold() {
      if (this.isEnabled() && this.antiPingIdentify.isToggled()) {
         if (this.pingHold != null && (this.pingHoldWorld != mc.theWorld || this.pingHold.getTimeout().isTimedOut())) {
            this.releasePingHold();
         }

         this.inBedwarsLobby = this.gameState() == 0;
         if (!this.inBedwarsLobby || mc.getNetHandler() == null || mc.theWorld == null) {
            this.releasePingHold();
         } else if (this.pingHold == null) {
            this.pingHold = new LagRequest(EnumLagDirection.BIDIRECTIONAL, new AbstractTimeout() {
               @Override
               protected boolean shouldHaveTimedOut() {
                  return !Opsec.this.isEnabled() || !Opsec.this.antiPingIdentify.isToggled() || !Opsec.this.inBedwarsLobby;
               }
            });
            this.pingHoldWorld = mc.theWorld;
            Raven.lagHandler.requestLag(this.pingHold);
         }
      } else {
         this.inBedwarsLobby = false;
         this.releasePingHold();
      }
   }

   private void releasePingHold() {
      if (this.pingHold != null) {
         this.pingHold.getTimeout().forceTimeOut();
         this.pingHold = null;
         this.pingHoldWorld = null;
      }
   }

   public long pingBoost() {
      return this.pingHold != null ? Math.max(0L, (long)this.pingBoost.getInput()) : 0L;
   }

   public long ownPing() {
      if (Utils.nullCheck() && mc.getNetHandler() != null) {
         NetworkPlayerInfo uniqueID = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
         return uniqueID == null ? 0L : Math.max(0L, uniqueID.getResponseTime());
      } else {
         return 0L;
      }
   }

   private int gameState() {
      if (!Utils.nullCheck()) {
         return 2;
      }

      if (Utils.isHypixel() && !Utils.isBedwarsPracticeOrReplay()) {
         int bedwarsStatus = Utils.getBedwarsStatus();
         if (bedwarsStatus == 0) {
            return 0;
         }

         if (bedwarsStatus != 1 && bedwarsStatus != 2) {
            ScoreObjective scoreboard = mc.theWorld.getScoreboard() == null ? null : mc.theWorld.getScoreboard().getObjectiveInDisplaySlot(1);
            if (scoreboard == null) {
               return 2;
            } else {
               return Utils.stripString(scoreboard.getDisplayName()).contains("BED WARS") ? 2 : 1;
            }
         } else {
            return 1;
         }
      } else {
         return 1;
      }
   }

   public static ItemStack displayStack(Slot slot, ItemStack itemStack) {
      Opsec opsec = active();
      return opsec == null ? itemStack : opsec.virtualStack(slot, itemStack);
   }

   public static boolean handleClick(Slot slot, int index, int index2, int index3) {
      Opsec opsec = active();
      return opsec != null && opsec.remapClick(slot, index, index2, index3);
   }

   public static int shopSlot(int index) {
      Opsec opsec = active();
      return opsec == null ? index : opsec.remapSlot(index);
   }

   public static boolean handleKey(int index) {
      Opsec opsec = active();
      if (opsec != null && opsec.setup.isActive() && index == 1) {
         opsec.setup.cancel();
         return true;
      } else {
         return false;
      }
   }

   public static boolean blocksInventoryInput() {
      Opsec opsec = active();
      return opsec != null && opsec.setup.isActive();
   }

   public static void drawSetupText() {
      Opsec opsec = active();
      if (opsec != null && opsec.setup.isActive()) {
         String text = opsec.setup.progressText();
         int stringWidth = mc.fontRendererObj.getStringWidth(text);
         int index = (new ScaledResolution(mc).getScaledWidth() - stringWidth) / 2;
         mc.fontRendererObj.drawStringWithShadow(text, index, 8.0F, -1);
      }
   }

   private static Opsec active() {
      Module module = Module.getModule(Opsec.class);
      return module instanceof Opsec && module.isEnabled() ? (Opsec)module : null;
   }

   private ItemStack virtualStack(Slot slot, ItemStack itemStack) {
      QuickBuyView quickBuyView = this.currentView();
      if (quickBuyView != null && slot != null) {
         int index = quickBuyView.liveSlots.indexOf(slot.slotNumber);
         if (index < 0) {
            return itemStack;
         }

         ItemStack itemStack2 = quickBuyView.stackAt(index);
         return itemStack2 == null ? itemStack : itemStack2;
      } else {
         return itemStack;
      }
   }

   private boolean remapClick(Slot slot, int index, int index2, int index3) {
      QuickBuyView quickBuyView = this.currentView();
      if (quickBuyView != null && slot != null) {
         int index4 = quickBuyView.liveSlots.indexOf(index);
         if (index4 < 0) {
            return false;
         }

         int index5 = index3 == 6 ? 0 : index3;
         if (index5 != 0 && index5 != 2 && index5 != 3) {
            this.warnOnce("&cYou cannot edit whilst Opsec is enabled!");
            return true;
         }

         int index6 = this.remapSlot(index);
         if (index6 < 0) {
            return true;
         }

         mc.playerController.windowClick(quickBuyView.container.windowId, index6, index2, index5, mc.thePlayer);
         return true;
      } else {
         return false;
      }
   }

   private int remapSlot(int index) {
      QuickBuyView quickBuyView = this.currentView();
      if (quickBuyView == null) {
         return index;
      }

      int index2 = quickBuyView.liveSlots.indexOf(index);
      if (index2 < 0) {
         return index;
      }

      int index3 = QuickBuyLayout.indexOf(quickBuyView.live, quickBuyView.desired.get(index2));
      if (index3 < 0) {
         return -1;
      }

      this.editCooldown.start(quickBuyView.windowId, System.currentTimeMillis());
      return quickBuyView.liveSlots.get(index3);
   }

   private QuickBuyView currentView() {
      if (this.antiQuickbuyIdentify.isToggled()
         && !this.setup.isActive()
         && Utils.nullCheck()
         && Utils.getBedwarsStatus() == 2
         && mc.currentScreen instanceof GuiChest
         && mc.thePlayer.openContainer instanceof ContainerChest containerChest) {
         String unformattedText = QuickBuyItems.strip(containerChest.getLowerChestInventory().getDisplayName().getUnformattedText()).trim();
         if (!"Quick Buy".equals(unformattedText)) {
            this.view = null;
            this.editCooldown.reset();
            return null;
         }

         if (this.lastWindowId != containerChest.windowId) {
            this.lastWindowId = containerChest.windowId;
            this.windowOpenedAt = System.currentTimeMillis();
            this.warnedWindowId = Integer.MIN_VALUE;
            this.editCooldown.reset();
         }

         if (this.view != null && this.view.container == containerChest && this.view.windowId == containerChest.windowId) {
            long time = System.currentTimeMillis();
            if (time - this.view.refreshedAt() < 50L) {
               return this.view;
            }

            this.view.markRefreshed(time);
            List items2 = QuickBuyGrid.readItems(containerChest, this.view.liveSlots, this.view.live);
            if (items2.equals(this.view.live)) {
               this.view.refreshStacks();
               if (this.editCooldown.editSynced(containerChest.windowId, time)) {
                  this.editCooldown.reset();
               }

               return this.view;
            }

            if (this.editCooldown.active(containerChest.windowId, time)) {
               this.editCooldown.observeEdit(containerChest.windowId, time);
               return this.view;
            }
         }

         UUID uuid = this.playerId();
         Account account2 = this.store.account(uuid);
         if (account2 == null) {
            this.view = null;
            return null;
         }

         if (!account2.dirty() && QuickBuyLayout.isValid(account2.desired()) && QuickBuyLayout.isValid(account2.randomized())) {
            List list = QuickBuyGrid.shopSlots(containerChest);
            List items3 = QuickBuyGrid.readItems(containerChest, list, account2.randomized());
            if (list.size() != 21) {
               this.view = null;
               this.warnInactive(containerChest.windowId, "The recorded 7x3 live Quick Buy grid is unavailable.", true);
               return null;
            } else if (!items3.equals(account2.randomized())) {
               this.view = null;
               this.warnInactive(containerChest.windowId, "The live shop items do not match the verified server-side layout.", true);
               return null;
            } else if (!QuickBuyLayout.sameItems(account2.desired(), items3)) {
               this.view = null;
               this.warnInactive(containerChest.windowId, "The verified layout does not preserve the desired item set.", true);
               return null;
            } else {
               this.view = new QuickBuyView(containerChest, list, account2.desired(), items3);
               this.editCooldown.reset();
               return this.view;
            }
         } else {
            this.view = null;
            this.warnInactive(containerChest.windowId, "Setup is interrupted or invalid.", false);
            return null;
         }
      } else {
         this.view = null;
         this.editCooldown.reset();
         return null;
      }
   }

   private void warnInactive(int index, String text, boolean flag) {
      if (!flag || System.currentTimeMillis() - this.windowOpenedAt >= 500L) {
         if (this.warnedWindowId != index) {
            this.warnedWindowId = index;
            Utils.sendMessage("&cAnti Quickbuy Identify inactive: &7" + text);
         }
      }
   }

   private void warnOnce(String text) {
      int index = Utils.nullCheck() && mc.thePlayer.openContainer != null ? mc.thePlayer.openContainer.windowId : Integer.MIN_VALUE;
      if (this.warnedWindowId != index) {
         this.warnedWindowId = index;
         Utils.sendMessage(text);
      }
   }

   public boolean canStartSetup() {
      return Utils.nullCheck() && Utils.getBedwarsStatus() == 0 && !this.setup.isActive() && mc.thePlayer.openContainer == mc.thePlayer.inventoryContainer;
   }

   public Account account() {
      return this.store.account(this.playerId());
   }

   public boolean startSetup(GuiScreen guiScreen, String text, List<String> list, boolean flag) {
      if (this.canStartSetup() && (list.isEmpty() || QuickBuyLayout.isValid(list))) {
         if (flag && list.isEmpty()) {
            return false;
         }

         if (!this.isEnabled()) {
            this.enable();
         }

         this.view = null;
         this.editCooldown.reset();
         Account account2 = this.store.account(this.playerId());
         if (account2 == null || !account2.dirty()) {
            this.setup.begin(guiScreen, text, list, flag);
            return true;
         } else if (account2.recoveryLayout().size() != 21) {
            this.sendFailure("Interrupted setup has no valid recovery snapshot.");
            return false;
         } else {
            this.setup.beginRestore(guiScreen, text, list, account2.recoveryLayout());
            return true;
         }
      } else {
         return false;
      }
   }

   public void openSetupScreen(GuiScreen guiScreen, String text, List<String> list, String text2) {
      if (Utils.nullCheck() && mc.thePlayer.openContainer != mc.thePlayer.inventoryContainer) {
         mc.thePlayer.closeScreen();
      }

      mc.displayGuiScreen(new QuickBuyScreen(guiScreen, this, text, list, text2));
   }

   public void onSetupVerified() {
      this.view = null;
      this.editCooldown.reset();
      Utils.sendMessage("&aAnti Quickbuy Identify setup verified.");
   }

   public void sendFailure(String text) {
      this.view = null;
      this.editCooldown.reset();
      Utils.sendMessage("&c" + text);
   }

   private UUID playerId() {
      if (Utils.nullCheck()) {
         return mc.thePlayer.getUniqueID();
      } else {
         return mc.getSession() != null && mc.getSession().getProfile() != null ? mc.getSession().getProfile().getId() : null;
      }
   }
}
