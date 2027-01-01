package keystrokesmod.module.impl.minigames.opsec;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import keystrokesmod.module.impl.minigames.Opsec;
import keystrokesmod.module.impl.minigames.opsec.OpsecStore.Account;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

public final class QuickBuySetup {
   private static final long BASE_TIMEOUT_MS = 8000L;
   private static final long MIN_CONFIRM_WAIT_MS = 1000L;
   private static final long CONFIRM_MARGIN_MS = 750L;
   private static final long MAX_LATENCY_MS = 5000L;
   private static final long CLICK_INTERVAL_MS = 175L;
   private static final String CATALOGUE_MARKER = "click to add this item to your quick";
   private static final String FIRST_PAGE = "right-click for first page";
   private static final String NEXT_PAGE = "left-click for next page";
   private final Opsec opsec;
   private final OpsecStore store;
   private final Minecraft mc = Minecraft.getMinecraft();
   private final Map<String, Integer> cataloguePages = new LinkedHashMap<>();
   private QuickBuySetup.Stage stage = QuickBuySetup.Stage.IDLE;
   private GuiScreen parentScreen;
   private String sourceName = "";
   private List<String> requested = Collections.emptyList();
   private List<String> preview = Collections.emptyList();
   private List<String> target = Collections.emptyList();
   private List<String> original = Collections.emptyList();
   private List<Integer> gridSlots = Collections.emptyList();
   private long stageDeadline;
   private long nextClickAt;
   private boolean awaitingResponse;
   private long confirmAt;
   private int clickedWindowId;
   private String clickedSignature = "";
   private int cataloguePage;
   private int slotIndex;
   private int pagesRemaining;
   private boolean changingServer;
   private boolean restoring;
   private boolean reopenAfterRestore;
   private boolean larp;
   private String restoreMessage = "";

   public QuickBuySetup(Opsec opsec, OpsecStore opsecStore) {
      this.opsec = opsec;
      this.store = opsecStore;
   }

   public void begin(GuiScreen guiScreen, String text, List<String> list, boolean flag) {
      if (!this.isActive()) {
         this.prepare(guiScreen, text, list);
         this.larp = flag;
         this.target = Collections.emptyList();
         this.original = Collections.emptyList();
         this.changingServer = false;
         this.restoring = false;
         this.reopenAfterRestore = false;
         this.restoreMessage = "";
         this.open();
      }
   }

   public void beginRestore(GuiScreen guiScreen, String text, List<String> list, List<String> list2) {
      if (!this.isActive()) {
         this.prepare(guiScreen, text, list);
         this.target = QuickBuyLayout.copy(list2);
         this.original = QuickBuyLayout.copy(list2);
         this.changingServer = true;
         this.restoring = true;
         this.reopenAfterRestore = true;
         this.restoreMessage = "Interrupted Quick Buy restored. Review the preview and press Apply again.";
         this.open();
      }
   }

   private void prepare(GuiScreen guiScreen, String text, List<String> list) {
      this.parentScreen = guiScreen;
      this.sourceName = text == null ? "" : text.trim();
      this.requested = QuickBuyLayout.copy(list);
      this.preview = QuickBuyLayout.copy(list);
      this.gridSlots = Collections.emptyList();
      this.cataloguePages.clear();
      this.cataloguePage = 0;
      this.slotIndex = 0;
   }

   private void open() {
      this.mc.displayGuiScreen(null);
      this.mc.thePlayer.sendChatMessage("/settings");
      this.enter(QuickBuySetup.Stage.WAIT_SETTINGS);
   }

   public void tick() {
      if (this.isActive()) {
         long time = System.currentTimeMillis();
         if (!Utils.nullCheck()) {
            this.fail("Setup interrupted by disconnect; recovery is still required.");
         } else if (time > this.stageDeadline) {
            this.handleFailure("Timed out while " + this.stage.label + ".");
         } else {
            ContainerChest containerChest = this.openChest();
            if (this.awaitingResponse) {
               if (containerChest == null) {
                  return;
               }

               boolean flag = containerChest.windowId != this.clickedWindowId || !this.signature(containerChest).equals(this.clickedSignature);
               boolean flag2 = this.stage == QuickBuySetup.Stage.WAIT_PREFLIGHT_GRID || this.stage == QuickBuySetup.Stage.WAIT_FINAL_GRID;
               if (!flag && (!flag2 || time < this.confirmAt)) {
                  return;
               }

               this.awaitingResponse = false;
            }

            switch (this.stage) {
               case WAIT_SETTINGS:
                  this.clickMenu(containerChest, "Bed Wars Settings", Item.getItemFromBlock(Blocks.bed), QuickBuySetup.Stage.WAIT_BEDWARS_SETTINGS);
                  break;
               case WAIT_BEDWARS_SETTINGS:
                  this.clickMenu(containerChest, "Edit Quick Buy", Items.nether_star, QuickBuySetup.Stage.WAIT_INITIAL_GRID);
                  break;
               case WAIT_INITIAL_GRID:
                  this.initialGrid(containerChest);
                  break;
               case WAIT_PREFLIGHT_CATALOGUE:
                  this.preflightCatalogue(containerChest);
                  break;
               case CRAWL_CATALOGUE:
                  this.crawlCatalogue(containerChest);
                  break;
               case WAIT_PREFLIGHT_GRID:
                  this.preflightGrid(containerChest);
                  break;
               case PLACE_AT_GRID:
                  this.placeAtGrid(containerChest);
                  break;
               case WAIT_PLACE_CATALOGUE:
                  this.placeCatalogue(containerChest);
                  break;
               case NAVIGATE_CATALOGUE:
                  this.navigateCatalogue(containerChest);
                  break;
               case WAIT_PLACED_GRID:
                  this.placedGrid(containerChest);
                  break;
               case WAIT_FINAL_CATALOGUE:
                  this.finalCatalogue(containerChest);
                  break;
               case WAIT_FINAL_GRID:
                  this.finalGrid(containerChest);
            }
         }
      }
   }

   public boolean isActive() {
      return this.stage != QuickBuySetup.Stage.IDLE;
   }

   public String progressText() {
      int index = Math.min(this.slotIndex + 1, 21);
      if (this.restoring) {
         return "Restoring... (" + index + "/21)";
      } else {
         return this.changingServer ? "Setting up... (" + index + "/21)" : "Finding Quick Buy...";
      }
   }

   public void cancel() {
      if (this.isActive()) {
         if (!this.restoring) {
            if (this.changingServer) {
               this.restore("Setup cancelled; the original Quick Buy was restored.");
            } else {
               this.reset();
               this.closeScreen();
               this.opsec.sendFailure("Setup cancelled before any changes were made.");
            }
         }
      }
   }

   public void stop() {
      if (this.isActive()) {
         this.fail(
            this.changingServer
               ? "Setup stopped because the module was disabled; recovery remains pending."
               : "Setup cancelled before any server-side changes were made."
         );
      }
   }

   private void initialGrid(ContainerChest containerChest) {
      List editorSlots = QuickBuyGrid.findEditorSlots(containerChest);
      if (editorSlots.size() == 21) {
         this.gridSlots = QuickBuyLayout.copySlots(editorSlots);
         List items = QuickBuyGrid.readItems(containerChest, this.gridSlots);
         if (items.size() == 21) {
            if (this.restoring && !this.cataloguePages.isEmpty()) {
               this.target = this.original;
               this.slotIndex = 0;
               this.enter(QuickBuySetup.Stage.PLACE_AT_GRID);
            } else {
               if (!this.restoring) {
                  this.original = QuickBuyLayout.copy(items);
               }

               if (this.click(containerChest, this.gridSlots.get(0), 0)) {
                  this.enter(QuickBuySetup.Stage.WAIT_PREFLIGHT_CATALOGUE);
               }
            }
         }
      }
   }

   private void preflightCatalogue(ContainerChest containerChest) {
      if (this.isCatalogue(containerChest)) {
         int byTooltip = this.findByTooltip(containerChest, "right-click for first page");
         this.cataloguePages.clear();
         this.cataloguePage = 0;
         if (byTooltip < 0) {
            this.enter(QuickBuySetup.Stage.CRAWL_CATALOGUE);
         } else if (this.click(containerChest, byTooltip, 1)) {
            this.enter(QuickBuySetup.Stage.CRAWL_CATALOGUE);
         }
      }
   }

   private void crawlCatalogue(ContainerChest containerChest) {
      if (this.isCatalogue(containerChest)) {
         int byName = this.findByName(containerChest, "Go Back", null);
         if (byName >= 0) {
            this.indexPage(containerChest, this.cataloguePage);
            int byTooltip = this.findByTooltip(containerChest, "left-click for next page");
            if (byTooltip >= 0) {
               if (this.click(containerChest, byTooltip, 0)) {
                  this.cataloguePage++;
                  this.enter(QuickBuySetup.Stage.CRAWL_CATALOGUE);
               }
            } else if (this.click(containerChest, byName, 0)) {
               this.enter(QuickBuySetup.Stage.WAIT_PREFLIGHT_GRID);
            }
         }
      }
   }

   private void preflightGrid(ContainerChest containerChest) {
      List editorSlots = QuickBuyGrid.findEditorSlots(containerChest);
      if (editorSlots.size() != 21) {
         this.returnToEditor(containerChest);
      } else {
         this.gridSlots = QuickBuyLayout.copySlots(editorSlots);
         List items2 = QuickBuyGrid.readItems(containerChest, this.gridSlots);
         if (this.restoring) {
            this.target = this.original;
            this.slotIndex = 0;
            this.enter(QuickBuySetup.Stage.PLACE_AT_GRID);
         } else {
            List list = QuickBuyLayout.build(this.requested, items2, new LinkedHashSet<>(this.cataloguePages.keySet()));
            if (!QuickBuyLayout.isValid(list)) {
               this.handleFailure("The live editor did not contain 21 usable unique Quick Buy items.");
            } else if (!list.equals(this.requested)) {
               this.reset();
               this.opsec.openSetupScreen(this.parentScreen, this.sourceName, list, "Live editor fallbacks changed the preview. Review and press Apply again.");
            } else {
               if (this.larp) {
                  this.target = QuickBuyLayout.copy(list);
                  this.preview = QuickBuyLayout.copy(this.larpView(this.target));
               } else {
                  this.preview = QuickBuyLayout.copy(list);
                  this.target = QuickBuyLayout.copy(QuickBuyLayout.shuffle(this.preview));
               }

               if (!this.store.markDirty(this.playerId(), this.original)) {
                  this.handleFailure("Could not persist the recovery snapshot; no server-side changes were made.");
               } else {
                  this.changingServer = true;
                  this.slotIndex = 0;
                  this.enter(QuickBuySetup.Stage.PLACE_AT_GRID);
               }
            }
         }
      }
   }

   private List<String> larpView(List<String> list) {
      Account account2 = this.store.account(this.playerId());
      if (account2 != null && !account2.dirty() && QuickBuyLayout.isValid(account2.desired()) && QuickBuyLayout.sameItems(account2.desired(), list)) {
         return account2.desired();
      } else {
         return QuickBuyLayout.sameItems(this.original, list) ? this.original : list;
      }
   }

   private void placeAtGrid(ContainerChest containerChest) {
      List editorSlots = QuickBuyGrid.findEditorSlots(containerChest);
      if (editorSlots.size() == 21) {
         this.gridSlots = QuickBuyLayout.copySlots(editorSlots);
         List items = QuickBuyGrid.readItems(containerChest, this.gridSlots);
         if (items.size() == 21) {
            while (this.slotIndex < 21 && this.target.get(this.slotIndex).equals(items.get(this.slotIndex))) {
               this.slotIndex++;
            }

            if (this.slotIndex >= 21) {
               if (this.click(containerChest, this.gridSlots.get(0), 0)) {
                  this.enter(QuickBuySetup.Stage.WAIT_FINAL_CATALOGUE);
               }
            } else {
               String text = this.target.get(this.slotIndex);
               int index = this.gridSlots.get(this.slotIndex);
               if (text.isEmpty()) {
                  if (this.click(containerChest, index, 1)) {
                     this.enter(QuickBuySetup.Stage.WAIT_PLACED_GRID);
                  }
               } else if (!this.cataloguePages.containsKey(text)) {
                  this.handleFailure("The editor catalogue no longer contains " + text + ".");
               } else if (this.click(containerChest, index, 0)) {
                  this.enter(QuickBuySetup.Stage.WAIT_PLACE_CATALOGUE);
               }
            }
         }
      }
   }

   private void placeCatalogue(ContainerChest containerChest) {
      if (this.isCatalogue(containerChest)) {
         this.pagesRemaining = this.cataloguePages.get(this.target.get(this.slotIndex));
         int byTooltip = this.findByTooltip(containerChest, "right-click for first page");
         if (byTooltip < 0) {
            this.enter(QuickBuySetup.Stage.NAVIGATE_CATALOGUE);
         } else if (this.click(containerChest, byTooltip, 1)) {
            this.enter(QuickBuySetup.Stage.NAVIGATE_CATALOGUE);
         }
      }
   }

   private void navigateCatalogue(ContainerChest containerChest) {
      if (this.isCatalogue(containerChest) && this.findByName(containerChest, "Go Back", null) >= 0) {
         if (this.pagesRemaining > 0) {
            int byTooltip = this.findByTooltip(containerChest, "left-click for next page");
            if (byTooltip >= 0 && this.click(containerChest, byTooltip, 0)) {
               this.pagesRemaining = Math.max(0, this.pagesRemaining - 1);
               this.enter(QuickBuySetup.Stage.NAVIGATE_CATALOGUE);
            }
         } else {
            int catalogueItem = this.findCatalogueItem(containerChest, this.target.get(this.slotIndex));
            if (catalogueItem >= 0 && this.click(containerChest, catalogueItem, 0)) {
               this.enter(QuickBuySetup.Stage.WAIT_PLACED_GRID);
            }
         }
      }
   }

   private void placedGrid(ContainerChest containerChest) {
      List editorSlots = QuickBuyGrid.findEditorSlots(containerChest);
      if (editorSlots.size() == 21) {
         this.gridSlots = QuickBuyLayout.copySlots(editorSlots);
         List items = QuickBuyGrid.readItems(containerChest, this.gridSlots);
         if (items.size() == 21) {
            if (!QuickBuyGrid.itemAt(items, this.slotIndex, this.target.get(this.slotIndex))) {
               this.handleFailure("Hypixel did not confirm the replacement for Quick Buy position " + (this.slotIndex + 1) + ".");
            } else {
               this.slotIndex++;
               this.enter(QuickBuySetup.Stage.PLACE_AT_GRID);
            }
         }
      }
   }

   private void finalCatalogue(ContainerChest containerChest) {
      if (this.isCatalogue(containerChest)) {
         int byName = this.findByName(containerChest, "Go Back", null);
         if (byName >= 0 && this.click(containerChest, byName, 0)) {
            this.enter(QuickBuySetup.Stage.WAIT_FINAL_GRID);
         }
      }
   }

   private void finalGrid(ContainerChest containerChest) {
      List editorSlots = QuickBuyGrid.findEditorSlots(containerChest);
      if (editorSlots.size() != 21) {
         this.returnToEditor(containerChest);
      } else {
         this.gridSlots = QuickBuyLayout.copySlots(editorSlots);
         this.verify(QuickBuyGrid.readItems(containerChest, this.gridSlots));
      }
   }

   private void returnToEditor(ContainerChest containerChest) {
      if (containerChest != null) {
         if (this.isCatalogue(containerChest)) {
            int byName = this.findByName(containerChest, "Go Back", null);
            if (byName >= 0) {
               this.click(containerChest, byName, 0);
            }
         } else {
            int byName2 = this.findByName(containerChest, "Edit Quick Buy", Items.nether_star);
            if (byName2 >= 0) {
               this.click(containerChest, byName2, 0);
            } else {
               int byName3 = this.findByName(containerChest, "Bed Wars Settings", Item.getItemFromBlock(Blocks.bed));
               if (byName3 >= 0) {
                  this.click(containerChest, byName3, 0);
               }
            }
         }
      }
   }

   private void verify(List<String> list) {
      if (!list.equals(this.target)) {
         this.handleFailure("Final Quick Buy verification did not match the requested layout.");
      } else {
         UUID uuid = this.playerId();
         if (this.restoring) {
            if (!this.store.clearDirty(uuid)) {
               this.fail("Quick Buy was restored, but its recovery marker could not be cleared.");
            } else {
               String text = this.restoreMessage.isEmpty() ? "Setup cancelled and restored." : this.restoreMessage;
               boolean reopenAfterRestore2 = this.reopenAfterRestore;
               GuiScreen parentScreen2 = this.parentScreen;
               String sourceName2 = this.sourceName;
               List requested2 = this.requested;
               this.reset();
               if (reopenAfterRestore2) {
                  this.opsec.openSetupScreen(parentScreen2, sourceName2, requested2, text);
               } else {
                  this.closeScreen();
                  this.opsec.sendFailure(text);
               }
            }
         } else {
            if (this.larp ? !QuickBuyLayout.sameItems(this.preview, this.target) : !QuickBuyLayout.isDerangement(this.preview, this.target)) {
               this.handleFailure(this.larp ? "Larp Quick Buy did not preserve the displayed item set." : "Generated Quick Buy was not a complete derangement.");
            } else if (!this.store.markVerified(uuid, this.sourceName, this.preview, this.target)) {
               this.fail("Quick Buy was changed, but verified state could not be saved; recovery remains pending.");
            } else {
               this.reset();
               this.closeScreen();
               this.opsec.onSetupVerified();
            }
         }
      }
   }

   private void restore(String text) {
      if (!this.restoring && this.original.size() == 21) {
         this.restoring = true;
         this.restoreMessage = text;
         this.target = this.original;
         this.slotIndex = 0;
         this.changingServer = true;
         this.awaitingResponse = false;
         this.closeScreen();
         if (Utils.nullCheck() && Utils.getBedwarsStatus() == 0) {
            this.mc.thePlayer.sendChatMessage("/settings");
            this.enter(QuickBuySetup.Stage.WAIT_SETTINGS);
         } else {
            this.fail("Could not restore now; recovery remains pending for the next Setup.");
         }
      } else {
         this.fail(text);
      }
   }

   private void handleFailure(String text) {
      boolean flag = Utils.nullCheck() && Utils.getBedwarsStatus() == 0;
      if (this.restoring || this.changingServer && !flag) {
         this.fail((this.restoring ? "Rollback failed: " : "") + text + " Recovery remains pending.");
      } else if (this.changingServer) {
         this.restore(text + " The original layout was restored.");
      } else {
         this.reset();
         this.closeScreen();
         this.opsec.sendFailure(text);
      }
   }

   private void fail(String text) {
      this.reset();
      this.closeScreen();
      this.opsec.sendFailure(text);
   }

   private void clickMenu(ContainerChest containerChest, String text, Item item, QuickBuySetup.Stage stage) {
      int byName = this.findByName(containerChest, text, item);
      if (byName >= 0 && this.click(containerChest, byName, 0)) {
         this.enter(stage);
      }
   }

   private int findByName(ContainerChest containerChest, String text, Item item) {
      if (containerChest == null) {
         return -1;
      }

      IInventory lowerChestInventory = containerChest.getLowerChestInventory();

      for (int i = 0; i < lowerChestInventory.getSizeInventory(); i++) {
         ItemStack stackInSlot = lowerChestInventory.getStackInSlot(i);
         if (stackInSlot != null && (item == null || stackInSlot.getItem() == item) && text.equalsIgnoreCase(QuickBuyItems.cleanName(stackInSlot))) {
            return i;
         }
      }

      return -1;
   }

   private int findByTooltip(ContainerChest containerChest, String text) {
      if (containerChest == null) {
         return -1;
      }

      IInventory lowerChestInventory = containerChest.getLowerChestInventory();

      for (int i = 0; i < lowerChestInventory.getSizeInventory(); i++) {
         if (QuickBuyItems.tooltipContains(lowerChestInventory.getStackInSlot(i), text)) {
            return i;
         }
      }

      return -1;
   }

   private int findCatalogueItem(ContainerChest containerChest, String text) {
      if (containerChest == null) {
         return -1;
      }

      IInventory lowerChestInventory = containerChest.getLowerChestInventory();

      for (int i = 0; i < lowerChestInventory.getSizeInventory(); i++) {
         ItemStack stackInSlot = lowerChestInventory.getStackInSlot(i);
         if (QuickBuyItems.tooltipContains(stackInSlot, "click to add this item to your quick") && text.equals(QuickBuyItems.itemId(stackInSlot))) {
            return i;
         }
      }

      return -1;
   }

   private void indexPage(ContainerChest containerChest, int index) {
      IInventory lowerChestInventory = containerChest.getLowerChestInventory();

      for (int i = 0; i < lowerChestInventory.getSizeInventory(); i++) {
         ItemStack stackInSlot = lowerChestInventory.getStackInSlot(i);
         if (QuickBuyItems.tooltipContains(stackInSlot, "click to add this item to your quick")) {
            String text = QuickBuyItems.itemId(stackInSlot);
            if (!text.isEmpty() && !this.cataloguePages.containsKey(text)) {
               this.cataloguePages.put(text, index);
            }
         }
      }
   }

   private boolean isCatalogue(ContainerChest containerChest) {
      return this.findByTooltip(containerChest, "click to add this item to your quick") >= 0;
   }

   private boolean click(ContainerChest containerChest, int index, int index2) {
      long time = System.currentTimeMillis();
      if (containerChest != null && time >= this.nextClickAt && index >= 0 && index < containerChest.getLowerChestInventory().getSizeInventory()) {
         this.clickedWindowId = containerChest.windowId;
         this.clickedSignature = this.signature(containerChest);
         this.awaitingResponse = true;
         this.confirmAt = time + Math.max(1000L, this.latency() + 750L);
         this.mc.playerController.windowClick(containerChest.windowId, index, index2, 0, this.mc.thePlayer);
         this.nextClickAt = time + 175L;
         return true;
      } else {
         return false;
      }
   }

   private long latency() {
      return Math.max(0L, Math.min(5000L, this.opsec.ownPing())) + Math.max(0L, Math.min(5000L, this.opsec.pingBoost()));
   }

   private ContainerChest openChest() {
      return this.mc.currentScreen instanceof GuiChest && this.mc.thePlayer.openContainer instanceof ContainerChest
         ? (ContainerChest)this.mc.thePlayer.openContainer
         : null;
   }

   private String signature(ContainerChest containerChest) {
      StringBuilder stringBuilder = new StringBuilder().append(containerChest.windowId).append('|');
      IInventory lowerChestInventory = containerChest.getLowerChestInventory();

      for (int i = 0; i < lowerChestInventory.getSizeInventory(); i++) {
         ItemStack stackInSlot = lowerChestInventory.getStackInSlot(i);
         stringBuilder.append(QuickBuyItems.itemId(stackInSlot)).append(':').append(QuickBuyItems.cleanName(stackInSlot)).append(';');
      }

      return stringBuilder.toString();
   }

   private UUID playerId() {
      return Utils.nullCheck() ? this.mc.thePlayer.getUniqueID() : null;
   }

   private void closeScreen() {
      if (Utils.nullCheck() && this.mc.thePlayer.openContainer != this.mc.thePlayer.inventoryContainer) {
         this.mc.thePlayer.closeScreen();
      } else {
         this.mc.displayGuiScreen(null);
      }
   }

   private void enter(QuickBuySetup.Stage stage) {
      this.stage = stage;
      this.stageDeadline = System.currentTimeMillis() + 8000L + this.latency() * 4L;
   }

   private void reset() {
      this.stage = QuickBuySetup.Stage.IDLE;
      this.awaitingResponse = false;
      this.confirmAt = 0L;
      this.nextClickAt = 0L;
      this.cataloguePages.clear();
      this.changingServer = false;
      this.restoring = false;
      this.reopenAfterRestore = false;
      this.larp = false;
   }

   private enum Stage {
      IDLE("idle"),
      WAIT_SETTINGS("waiting for Settings"),
      WAIT_BEDWARS_SETTINGS("opening Bed Wars Settings"),
      WAIT_INITIAL_GRID("opening Edit Quick Buy"),
      WAIT_PREFLIGHT_CATALOGUE("opening the item catalogue"),
      CRAWL_CATALOGUE("indexing the item catalogue"),
      WAIT_PREFLIGHT_GRID("returning to the editor"),
      PLACE_AT_GRID("selecting a destination"),
      WAIT_PLACE_CATALOGUE("opening a destination catalogue"),
      NAVIGATE_CATALOGUE("navigating the item catalogue"),
      WAIT_PLACED_GRID("verifying a replacement"),
      WAIT_FINAL_CATALOGUE("reopening the catalogue for final verification"),
      WAIT_FINAL_GRID("verifying the complete Quick Buy layout");

      private final String label;

      Stage(String nullxx) {
         this.label = nullxx;
      }
   }
}
