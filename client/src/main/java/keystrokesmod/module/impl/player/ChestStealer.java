package keystrokesmod.module.impl.player;

import com.google.gson.JsonObject;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import io.github.raveninjection.client.event.game.GuiOpenEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import java.util.Arrays;
import java.util.Locale;
import java.util.Random;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.player.ChestStealerItems.CachedStack;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityEnderChest;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import net.minecraft.world.World;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class ChestStealer extends Module {
   private static final Logger LOGGER = LogManager.getLogger("RavenInjection/ChestStealer");
   private static final String[] MENUS = new String[]{
      "menu",
      "selector",
      "game",
      "shop",
      "server",
      "teleport",
      "lobby",
      "hub",
      "profile",
      "setting",
      "play",
      "vault",
      "collectible",
      "bountique",
      "choisir",
      "choose",
      "recipe"
   };
   final ButtonSetting instant;
   final ButtonSetting stealTrash;
   final ButtonSetting autoClose;
   final ButtonSetting autoDisable;
   final ButtonSetting distanceScaling;
   final ButtonSetting positionScaling;
   final ButtonSetting missClick;
   final ButtonSetting upgradeOnly;
   final ButtonSetting slotDistanceScaling;
   final ButtonSetting debug;
   final SliderSetting stealDelay;
   final SliderSetting minDelay;
   final SliderSetting maxDelay;
   final SliderSetting closeDelay;
   final SliderSetting distanceMultiplier;
   final SliderSetting positionMultiplier;
   final SliderSetting missChance;
   final SliderSetting recoveryMin;
   final SliderSetting recoveryMax;
   final SliderSetting slotMultiplier;
   private final ChestStealerItems items = new ChestStealerItems();
   private final Random random = new Random();
   private final int[] sessionGear = new int[9];
   private final int[] ownedGear = new int[9];
   private final int[] bestGear = new int[9];
   private final CachedStack[] playerStacks = caches(40);
   private CachedStack[] chestStacks = caches(0);
   private ItemStack[] claimed = new ItemStack[0];
   private ItemStack[] seen = new ItemStack[0];
   private int[] emptySlots = new int[0];
   private ContainerChest container;
   private ContainerChest checkedContainer;
   private boolean checkedTitle;
   private EntityPlayerSP player;
   private World world;
   private BlockPos chestPosition;
   private int windowId;
   private int ticksInChest;
   private int targetSlot = -1;
   private int decidedDelay = -1;
   private int lastStealSlot = -1;
   private int missRecovery;
   private long sessionStarted;
   private long started;
   private long lastSteal;
   private long missAt;
   private long closeAt;
   private long nextErrorLog;
   private boolean gotItems;
   private boolean wasEmpty;
   private boolean missPending;
   private boolean missDone;
   private boolean closePending;
   private boolean clickedThisTick;
   private boolean loggedChest;
   private int suffixDelay = -1;
   private String suffix;

   public ChestStealer() {
      super("Chest Stealer", category.player);
      this.registerSetting(this.instant = new ButtonSetting("Instant", false));
      this.registerSetting(this.stealDelay = new ChestStealer.DelaySetting("Steal Delay", "ms", 50.0, 0.0, 1000.0, 25.0));
      this.registerSetting(this.minDelay = new ChestStealer.DelaySetting("Min Delay", "ms", 5.0, 0.0, 1000.0, 25.0));
      this.registerSetting(this.maxDelay = new ChestStealer.DelaySetting("Max Delay", "ms", 5.0, 0.0, 1000.0, 25.0));
      this.registerSetting(this.stealTrash = new ButtonSetting("Steal Trash Items", false));
      this.registerSetting(this.autoClose = new ButtonSetting("Auto Close", true));
      this.registerSetting(this.closeDelay = new ChestStealer.DelaySetting("Close Delay", "ms", 150.0, 0.0, 1000.0, 25.0));
      this.registerSetting(this.autoDisable = new ButtonSetting("Auto Disable", false));
      this.registerSetting(this.distanceScaling = new ButtonSetting("Distance Scaling", false));
      this.registerSetting(this.distanceMultiplier = new ChestStealer.DelaySetting("Distance Multiplier", "ms/b", 15.0, 0.0, 100.0, 5.0));
      this.registerSetting(this.positionScaling = new ButtonSetting("Position Scaling", false));
      this.registerSetting(this.positionMultiplier = new ChestStealer.DelaySetting("Position Multiplier", "ms", 5.0, 0.0, 50.0, 5.0));
      this.registerSetting(this.missClick = new ButtonSetting("Miss Click", false));
      this.registerSetting(this.missChance = new ChestStealer.DelaySetting("Miss Click Chance", "%", 15.0, 0.0, 100.0, 5.0));
      this.registerSetting(this.recoveryMin = new ChestStealer.DelaySetting("Miss Recovery Min", "ms", 80.0, 0.0, 1000.0, 25.0));
      this.registerSetting(this.recoveryMax = new ChestStealer.DelaySetting("Miss Recovery Max", "ms", 220.0, 0.0, 1000.0, 25.0));
      this.registerSetting(this.upgradeOnly = new ButtonSetting("Upgrade Only", true));
      this.registerSetting(this.slotDistanceScaling = new ButtonSetting("Slot Distance Scaling", false));
      this.registerSetting(this.slotMultiplier = new ChestStealer.DelaySetting("Slot Distance Multiplier", "ms/slot", 3.0, 0.0, 50.0, 1.0));
      this.registerSetting(this.debug = new ButtonSetting("Debug", false));
      this.closetModule = this.liteModule = true;
      this.reset();
      this.guiUpdate();
   }

   @Override
   public String getInfo() {
      if (this.instant.isToggled()) {
         return "Instant";
      }

      int delay = (int)this.maxDelay.getInput();
      if (delay != this.suffixDelay) {
         this.suffixDelay = delay;
         this.suffix = delay + "ms";
      }

      return this.suffix;
   }

   @Override
   public void guiUpdate() {
      boolean delayed = !this.instant.isToggled();
      this.stealDelay.setVisible(delayed, this);
      this.minDelay.setVisible(delayed, this);
      this.maxDelay.setVisible(delayed, this);
      this.closeDelay.setVisible(this.autoClose.isToggled(), this);
      this.distanceMultiplier.setVisible(this.distanceScaling.isToggled(), this);
      this.positionMultiplier.setVisible(this.positionScaling.isToggled(), this);
      this.missChance.setVisible(delayed && this.missClick.isToggled(), this);
      this.recoveryMin.setVisible(delayed && this.missClick.isToggled(), this);
      this.recoveryMax.setVisible(delayed && this.missClick.isToggled(), this);
      this.slotMultiplier.setVisible(this.slotDistanceScaling.isToggled(), this);
   }

   @Override
   public void onEnable() {
      this.reset();
   }

   @Override
   public void onDisable() {
      this.reset();
   }

   @SubscribeEvent
   public void onMotion(PreMotionEvent event) {
      long now = System.nanoTime() / 1000000L;

      try {
         this.update(now);
      } catch (RuntimeException failure) {
         this.reset();
         if (now >= this.nextErrorLog) {
            this.nextErrorLog = now + 10000L;
            LOGGER.warn("Chest transfer stopped", failure);
         }
      }
   }

   @SubscribeEvent
   public void onGuiOpen(GuiOpenEvent event) {
      this.reset();
   }

   @SubscribeEvent
   public void onWorldUnload(Unload event) {
      this.reset();
   }

   @SubscribeEvent
   public void onJoin(EntityJoinWorldEvent event) {
      if (event.entity == mc.thePlayer && this.autoDisable.isToggled()) {
         this.disable();
      }
   }

   static boolean validTitle(String title) {
      if (title == null) {
         return false;
      }

      String lower = title.toLowerCase(Locale.ROOT);

      for (String menu : MENUS) {
         if (lower.contains(menu)) {
            return false;
         }
      }

      return true;
   }

   private ContainerChest currentChest() {
      if (mc.currentScreen instanceof GuiChest screen
         && mc.thePlayer != null
         && mc.playerController != null
         && mc.thePlayer.openContainer instanceof ContainerChest chest
         && screen.inventorySlots == chest) {
         if (chest != this.checkedContainer) {
            this.checkedContainer = chest;
            IInventory inventory = chest.getLowerChestInventory();
            this.checkedTitle = inventory.getSizeInventory() > 0 && validTitle(inventory.getDisplayName().getUnformattedText());
         }

         return this.checkedTitle ? chest : null;
      } else {
         return null;
      }
   }

   private boolean ownsWindow() {
      return this.container != null
         && this.player == mc.thePlayer
         && this.world == mc.theWorld
         && this.container.windowId == this.windowId
         && this.currentChest() == this.container;
   }

   void update(long now) {
      if (this.isEnabled()) {
         if (mc.thePlayer != null && mc.theWorld != null && mc.thePlayer.ticksExisted > 60) {
            ContainerChest open = this.currentChest();
            if (open == null) {
               if (this.container != null) {
                  this.reset();
               }
            } else {
               int size = open.getLowerChestInventory().getSizeInventory();
               if (open != this.container
                  || open.windowId != this.windowId
                  || this.player != mc.thePlayer
                  || this.world != mc.theWorld
                  || size != this.chestStacks.length) {
                  this.bind(open, size, now);
               }

               if (this.chestPosition != null && this.distance() > 6.0) {
                  Arrays.fill(this.claimed, null);
                  Arrays.fill(this.seen, null);
                  Arrays.fill(this.sessionGear, -1);
                  this.wasEmpty = false;
                  this.sessionStarted = now;
                  this.restart(now);
               } else {
                  this.clickedThisTick = false;
                  int occupied = 0;
                  boolean changed = false;

                  for (int i = 0; i < size; i++) {
                     this.chestStacks[i].update(this.container.getLowerChestInventory().getStackInSlot(i), this.items);
                     ItemStack stack = this.chestStacks[i].snapshot;
                     if (stack != null) {
                        occupied++;
                        if (!ChestStealerItems.sameFingerprint(stack, this.seen[i]) && !this.isClaimed(i)) {
                           changed = true;
                        }
                     }
                  }

                  if ((!this.wasEmpty || occupied <= 0) && now - this.sessionStarted <= 30000L) {
                     if (changed) {
                        this.restart(now);
                     }
                  } else {
                     Arrays.fill(this.claimed, null);
                     Arrays.fill(this.sessionGear, -1);
                     this.sessionStarted = now;
                     this.restart(now);
                  }

                  this.wasEmpty = occupied == 0;

                  for (int i = 0; i < size; i++) {
                     this.seen[i] = this.chestStacks[i].snapshot;
                  }

                  this.ticksInChest = Math.min(100000, this.ticksInChest + 1);
                  this.scanGear();
                  if (this.debug.isToggled() && !this.loggedChest) {
                     this.loggedChest = true;
                     LOGGER.info(
                        "Chest window {}: {} slots, upgrades={}, instant={}",
                        new Object[]{this.windowId, size, this.upgradeOnly.isToggled(), this.instant.isToggled()}
                     );

                     for (int i = 0; i < size; i++) {
                        CachedStack stack = this.chestStacks[i];
                        if (stack.snapshot != null) {
                           LOGGER.info(
                              "Slot {}: item={}, count={}, gear={}, score={}, owned={}, eligible={}",
                              new Object[]{
                                 i,
                                 stack.snapshot.getDisplayName(),
                                 stack.snapshot.stackSize,
                                 stack.gear,
                                 stack.score,
                                 stack.gear < 0 ? -1 : this.ownedGear[stack.gear],
                                 this.canSteal(i)
                              }
                           );
                        }
                     }
                  }

                  if (this.instant.isToggled()) {
                     boolean tookAny = false;

                     for (int i = 0; i < size && this.ownsWindow(); i++) {
                        if (this.canSteal(i) && this.hasRoom(this.chestStacks[i].snapshot)) {
                           tookAny |= this.transfer(i, now);
                        }
                     }

                     if (tookAny) {
                        this.requestClose(now);
                     }
                  } else if (now - this.started >= this.stealDelay.getInput()) {
                     this.delayed(now);
                  }

                  if (this.ownsWindow() && this.autoClose.isToggled() && this.closePending && !this.clickedThisTick && now >= this.closeAt) {
                     this.player.closeScreen();
                  }
               }
            }
         } else {
            if (this.container != null) {
               this.reset();
            }
         }
      }
   }

   private void bind(ContainerChest chest, int size, long now) {
      this.reset();
      this.container = chest;
      this.windowId = chest.windowId;
      this.player = mc.thePlayer;
      this.world = mc.theWorld;
      this.checkedContainer = chest;
      this.checkedTitle = true;
      if (this.chestStacks.length != size) {
         this.chestStacks = caches(size);
         this.claimed = new ItemStack[size];
         this.seen = new ItemStack[size];
         this.emptySlots = new int[size];
      }

      this.sessionStarted = now;
      this.chestPosition = this.locateChest();
      this.restart(now);
   }

   private void restart(long now) {
      this.started = this.lastSteal = now;
      this.gotItems = this.missPending = this.missDone = this.closePending = this.loggedChest = false;
      this.ticksInChest = 0;
      this.targetSlot = this.lastStealSlot = -1;
      this.decidedDelay = -1;
   }

   private void reset() {
      this.container = null;
      this.player = null;
      this.world = null;
      this.chestPosition = null;
      this.checkedContainer = null;
      this.checkedTitle = false;
      Arrays.fill(this.claimed, null);
      Arrays.fill(this.seen, null);
      Arrays.fill(this.sessionGear, -1);

      for (CachedStack stack : this.chestStacks) {
         stack.update(null, this.items);
      }

      for (CachedStack stack : this.playerStacks) {
         stack.update(null, this.items);
      }

      this.restart(0L);
      this.wasEmpty = this.clickedThisTick = false;
   }

   private void scanGear() {
      System.arraycopy(this.sessionGear, 0, this.ownedGear, 0, this.sessionGear.length);
      Arrays.fill(this.bestGear, -1);

      for (int i = 0; i < this.playerStacks.length; i++) {
         CachedStack cached = this.playerStacks[i];
         cached.update(this.player.inventory.getStackInSlot(i), this.items);
         if (cached.snapshot != null && cached.gear >= 0) {
            this.ownedGear[cached.gear] = Math.max(this.ownedGear[cached.gear], cached.score);
         }
      }

      if (this.upgradeOnly.isToggled() && this.ticksInChest >= 2) {
         for (int i = 0; i < this.chestStacks.length; i++) {
            CachedStack cached = this.chestStacks[i];
            if (cached.snapshot != null && cached.gear >= 0 && cached.score > this.ownedGear[cached.gear]) {
               int previous = this.bestGear[cached.gear];
               if (previous == -1 || cached.score > this.chestStacks[previous].score) {
                  this.bestGear[cached.gear] = i;
               }
            }
         }
      }
   }

   private boolean isClaimed(int slot) {
      return ChestStealerItems.sameFingerprint(this.chestStacks[slot].snapshot, this.claimed[slot]);
   }

   private boolean canSteal(int slot) {
      CachedStack cached = this.chestStacks[slot];
      if (cached.snapshot != null && !this.isClaimed(slot)) {
         boolean upgrades = this.upgradeOnly.isToggled();
         return !this.stealTrash.isToggled() && !cached.allowed(upgrades, cached.gear < 0 ? -1 : this.ownedGear[cached.gear])
            ? false
            : (!upgrades || cached.gear < 0 || this.bestGear[cached.gear] == slot) && this.container.getSlot(slot).canTakeStack(this.player);
      } else {
         return false;
      }
   }

   private boolean hasRoom(ItemStack stack) {
      for (int i = 0; i < 36; i++) {
         ItemStack owned = this.player.inventory.getStackInSlot(i);
         if (owned == null) {
            return true;
         }

         if (owned.stackSize < Math.min(owned.getMaxStackSize(), this.player.inventory.getInventoryStackLimit())
            && ItemStack.areItemsEqual(stack, owned)
            && ItemStack.areItemStackTagsEqual(stack, owned)) {
            return true;
         }
      }

      return false;
   }

   private boolean transfer(int slot, long now) {
      if (this.ownsWindow() && this.canSteal(slot)) {
         CachedStack cached = this.chestStacks[slot];
         ItemStack before = cached.snapshot;
         mc.playerController.windowClick(this.windowId, slot, 0, 1, this.player);
         this.clickedThisTick = true;
         ItemStack after = this.container == null ? before : this.container.getLowerChestInventory().getStackInSlot(slot);
         if (ChestStealerItems.sameFingerprint(before, after)) {
            return false;
         }

         if (!this.ownsWindow()) {
            return false;
         }

         this.claimed[slot] = before;
         this.gotItems = true;
         this.lastStealSlot = slot;
         this.lastSteal = now;
         if (this.upgradeOnly.isToggled() && cached.gear >= 0) {
            this.sessionGear[cached.gear] = Math.max(this.sessionGear[cached.gear], cached.score);
            this.ownedGear[cached.gear] = Math.max(this.ownedGear[cached.gear], cached.score);
         }

         return true;
      } else {
         return false;
      }
   }

   private void delayed(long now) {
      int next = -1;

      for (int i = 0; i < this.chestStacks.length; i++) {
         if (this.canSteal(i) && this.hasRoom(this.chestStacks[i].snapshot)) {
            next = i;
            break;
         }
      }

      if (next == -1) {
         if (this.gotItems && this.ticksInChest > 3) {
            this.requestClose(now);
         }

         this.targetSlot = -1;
         this.missPending = this.missDone = false;
         this.decidedDelay = -1;
      } else {
         if (this.targetSlot != next) {
            this.targetSlot = next;
            this.decidedDelay = -1;
            this.missPending = this.missDone = false;
         }

         if (this.decidedDelay < 0) {
            this.decidedDelay = this.dynamicDelay(this.between(this.minDelay, this.maxDelay), this.targetSlot);
         }

         if (this.missClick.isToggled() && !this.missDone && !this.missPending) {
            if (this.random.nextDouble() * 100.0 < this.missChance.getInput()) {
               int empty = 0;

               for (int i = 0; i < this.chestStacks.length; i++) {
                  if (i != this.targetSlot && this.chestStacks[i].snapshot == null) {
                     this.emptySlots[empty++] = i;
                  }
               }

               if (empty > 0 && this.ownsWindow()) {
                  mc.playerController.windowClick(this.windowId, this.emptySlots[this.random.nextInt(empty)], 0, 1, this.player);
                  this.clickedThisTick = true;
                  this.missPending = true;
                  this.missAt = now;
                  this.missRecovery = this.between(this.recoveryMin, this.recoveryMax);
                  return;
               }
            }

            this.missDone = true;
         }

         if (this.missPending) {
            if (now - this.missAt < this.missRecovery) {
               return;
            }

            this.missPending = false;
            this.missDone = true;
         }

         if (now - this.lastSteal >= this.decidedDelay) {
            this.transfer(this.targetSlot, now);
            this.targetSlot = -1;
            this.decidedDelay = -1;
            this.missDone = false;
         }
      }
   }

   int dynamicDelay(int base, int slot) {
      long delay = base;
      if (this.slotDistanceScaling.isToggled() && this.lastStealSlot >= 0) {
         delay += Math.round(Math.abs(slot - this.lastStealSlot) * this.slotMultiplier.getInput());
      }

      if (this.distanceScaling.isToggled()) {
         delay += Math.round(this.distance() * this.distanceMultiplier.getInput());
      }

      if (this.positionScaling.isToggled()) {
         delay += Math.round(slot * this.positionMultiplier.getInput());
      }

      return (int)Math.min(2147483647L, Math.max(0L, delay));
   }

   private int between(SliderSetting a, SliderSetting b) {
      int minimum = (int)Math.min(a.getInput(), b.getInput());
      int maximum = (int)Math.max(a.getInput(), b.getInput());
      return minimum + this.random.nextInt(maximum - minimum + 1);
   }

   private void requestClose(long now) {
      if (this.autoClose.isToggled() && this.gotItems) {
         if (!this.closePending) {
            this.closePending = true;
            this.closeAt = now + (long)this.closeDelay.getInput();
         }
      } else {
         this.closePending = false;
      }
   }

   private double distance() {
      return this.chestPosition != null && this.player != null
         ? this.player.getDistance(this.chestPosition.getX() + 0.5, this.chestPosition.getY() + 0.5, this.chestPosition.getZ() + 0.5)
         : 0.0;
   }

   private BlockPos locateChest() {
      if (mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == MovingObjectType.BLOCK) {
         BlockPos pos = mc.objectMouseOver.getBlockPos();
         if (chestTile(this.world.getTileEntity(pos))) {
            return pos;
         }
      }

      BlockPos closest = null;
      double distance = Double.POSITIVE_INFINITY;

      for (TileEntity tile : this.world.loadedTileEntityList) {
         if (chestTile(tile)) {
            BlockPos pos = tile.getPos();
            double candidate = this.player.getDistanceSq(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            if (candidate < distance) {
               closest = pos;
               distance = candidate;
            }
         }
      }

      return closest;
   }

   private static boolean chestTile(TileEntity tile) {
      return tile instanceof TileEntityChest || tile instanceof TileEntityEnderChest;
   }

   private static CachedStack[] caches(int size) {
      CachedStack[] caches = new CachedStack[size];

      for (int i = 0; i < size; i++) {
         caches[i] = new CachedStack();
      }

      return caches;
   }

   private static final class DelaySetting extends SliderSetting {
      private final double minimum;
      private final double maximum;

      DelaySetting(String name, String suffix, double value, double minimum, double maximum, double step) {
         super(name, suffix, value, minimum, maximum, step);
         this.minimum = minimum;
         this.maximum = maximum;
      }

      @Override
      public void loadProfile(JsonObject data) {
         if (data.has(this.getProfileKey()) && data.get(this.getProfileKey()).isJsonPrimitive()) {
            try {
               double value = data.get(this.getProfileKey()).getAsDouble();
               if (Double.isFinite(value)) {
                  this.setValueRaw(Math.max(this.minimum, Math.min(this.maximum, value)));
               }
            } catch (RuntimeException exception) {
            }
         }
      }
   }
}
