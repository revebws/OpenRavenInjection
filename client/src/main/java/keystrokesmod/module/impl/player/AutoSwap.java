package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import keystrokesmod.event.PrePlayerInteractEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorPlayerControllerMP;
import keystrokesmod.module.Module;
import keystrokesmod.module.setting.impl.BlockListSetting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.BlockUtils;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.scaffold.ScaffoldSupport;
import net.minecraft.block.Block;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.server.S2FPacketSetSlot;
import net.minecraft.network.play.server.S30PacketWindowItems;

public class AutoSwap extends Module {
   private static final String[] ALLOWED_TYPES = new String[]{"Exact", "Variants", "Full", "Any"};
   private static final int EXACT = 0;
   private static final int VARIANTS = 1;
   private static final int FULL = 2;
   private static final int ANY = 3;
   private final SliderSetting allowedTypes;
   private final ButtonSetting swapOnRmb;
   private final ButtonSetting syncStackSize;
   private final ButtonSetting useBlockWhitelist;
   private final BlockListSetting blockWhitelist;
   private ItemStack trackedStack;
   private volatile int lastPlaceSlot = -1;
   private int lastSwapSlot = -1;
   private volatile int serverStackSize = -1;
   private long lastSwapTime;

   public AutoSwap() {
      super("Auto Swap", Module.category.player);
      this.liteModule = true;
      this.registerSetting(this.allowedTypes = new SliderSetting("Allowed types", 0, ALLOWED_TYPES));
      this.registerSetting(this.swapOnRmb = new ButtonSetting("Swap on RMB", true));
      this.registerSetting(this.syncStackSize = new ButtonSetting("Sync stack size", true));
      this.registerSetting(this.useBlockWhitelist = new ButtonSetting("Use block whitelist", false));
      this.registerSetting(this.blockWhitelist = new BlockListSetting("Whitelisted blocks", "Blocks", "Blocks.Block whitelist", "Blocks.Whitelisted blocks"));
      this.blockWhitelist.visible = false;
      this.closetModule = true;
      this.alwaysOn = true;
      NativeEvents.EVENT_BUS.register(this);
   }

   @Override
   public void guiUpdate() {
      this.blockWhitelist.setVisible(this.useBlockWhitelist.isToggled(), this);
   }

   @Override
   public void onEnable() {
      if (!this.scaffoldSwapEnabled()) {
         this.resetState();
      }
   }

   @Override
   public void onDisable() {
      if (!this.scaffoldSwapEnabled()) {
         this.resetState();
      }
   }

   @SubscribeEvent
   public void onSendPacket(SendPacketEvent e) {
      if ((this.isEnabled() || this.scaffoldSwapEnabled()) && Utils.nullCheck() && e.getPacket() instanceof C08PacketPlayerBlockPlacement) {
         C08PacketPlayerBlockPlacement packet = (C08PacketPlayerBlockPlacement)e.getPacket();
         if (packet.getPlacedBlockDirection() != 255) {
            ItemStack stack = packet.getStack();
            if (stack != null && stack.getItem() instanceof ItemBlock) {
               this.trackStack(stack, Scaffold.serverSlot(mc.thePlayer.inventory.currentItem));
            }
         }
      }
   }

   private void trackStack(ItemStack stack, int slot) {
      boolean continuingStack = this.lastPlaceSlot == slot && this.isSameStack(stack, this.trackedStack);
      if (!continuingStack) {
         this.serverStackSize = -1;
      }

      this.trackedStack = stack.copy();
      this.trackedStack.stackSize = 1;
      this.lastPlaceSlot = slot;
   }

   @SubscribeEvent
   public void onReceivePacket(ReceivePacketEvent e) {
      if (this.isEnabled() || this.scaffoldSwapEnabled()) {
         int hotbarSlot = this.lastPlaceSlot;
         if (hotbarSlot != -1) {
            int inventorySlot = 36 + hotbarSlot;
            if (e.getPacket() instanceof S2FPacketSetSlot) {
               S2FPacketSetSlot packet = (S2FPacketSetSlot)e.getPacket();
               if (packet.func_149175_c() == 0 && packet.func_149173_d() == inventorySlot) {
                  this.updateServerStackSize(packet.func_149174_e());
               }
            } else if (e.getPacket() instanceof S30PacketWindowItems) {
               S30PacketWindowItems packet = (S30PacketWindowItems)e.getPacket();
               ItemStack[] stacks = packet.getItemStacks();
               if (packet.func_148911_c() == 0 && inventorySlot < stacks.length) {
                  this.updateServerStackSize(stacks[inventorySlot]);
               }
            }
         }
      }
   }

   @SubscribeEvent
   public void onPrePlayerInteract(PrePlayerInteractEvent e) {
      if (this.isEnabled() && !this.scaffoldSwapEnabled()) {
         this.trySwap(false);
      }
   }

   public boolean swapForScaffold() {
      return this.scaffoldSwapEnabled() && this.trySwap(true);
   }

   private boolean scaffoldSwapEnabled() {
      return Scaffold.instance != null && Scaffold.instance.isEnabled();
   }

   @SubscribeEvent
   public void onWorldUnload(Unload e) {
      if (e.world == mc.theWorld) {
         this.resetState();
      }
   }

   private boolean trySwap(boolean scaffold) {
      if (!Utils.nullCheck()) {
         this.resetState();
         return false;
      }

      if (mc.inGameHasFocus && mc.currentScreen == null && (!this.swapOnRmb.isToggled() || Utils.isBindDown(mc.gameSettings.keyBindUseItem))) {
         int currentSlot = mc.thePlayer.inventory.currentItem;
         ItemStack held = mc.thePlayer.getHeldItem();
         ItemStack reference;
         if (scaffold) {
            reference = held != null && held.getItem() instanceof ItemBlock
               ? held
               : (held == null && currentSlot == this.lastPlaceSlot ? this.trackedStack : null);
            if (ScaffoldSupport.ItemUtils.isScaffoldBlock(held)) {
               this.trackStack(held, currentSlot);
            }
         } else {
            if (this.trackedStack == null || currentSlot != this.lastPlaceSlot || held != null && !this.isSameStack(held, this.trackedStack)) {
               return false;
            }

            reference = this.trackedStack;
         }

         boolean clientStackEmpty = held == null || held.stackSize <= 0;
         boolean serverStackEmpty = this.syncStackSize.isToggled()
            && !mc.playerController.isInCreativeMode()
            && currentSlot == this.lastPlaceSlot
            && this.isSameStack(reference, this.trackedStack)
            && this.serverStackSize == 0;
         if (!clientStackEmpty && !serverStackEmpty && (!scaffold || ScaffoldSupport.ItemUtils.isScaffoldBlock(held))) {
            return false;
         }

         if (reference != null && !this.isWhitelistedBlock(reference)) {
            return false;
         }

         long now = System.currentTimeMillis();

         for (int slot = 8; slot >= 0; slot--) {
            if (slot != currentSlot && (slot != this.lastSwapSlot || now - this.lastSwapTime >= 300L)) {
               ItemStack candidate = mc.thePlayer.inventory.getStackInSlot(slot);
               if (this.matchesStack(candidate, reference)
                  && (reference != null || this.isWhitelistedBlock(candidate))
                  && (!scaffold || ScaffoldSupport.ItemUtils.isScaffoldBlock(candidate))) {
                  this.swapToSlot(slot);
                  if (scaffold) {
                     this.trackStack(candidate, slot);
                  }

                  this.lastSwapSlot = slot;
                  this.lastSwapTime = now;
                  return true;
               }
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private boolean isWhitelistedBlock(ItemStack stack) {
      if (!this.useBlockWhitelist.isToggled()) {
         return true;
      }

      if (stack != null && stack.getItem() instanceof ItemBlock) {
         Block block = ((ItemBlock)stack.getItem()).getBlock();
         Object registryName = Block.blockRegistry.getNameForObject(block);
         if (block != null && registryName != null) {
            String registryId = registryName.toString();
            int meta = stack.getMetadata();
            String storageId = meta != 0 ? registryId + ":" + meta : registryId;
            return this.blockWhitelist.contains(storageId) || this.blockWhitelist.contains(registryId);
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private boolean isSameStack(ItemStack first, ItemStack second) {
      return first != null
         && second != null
         && first.getItem() == second.getItem()
         && first.getMetadata() == second.getMetadata()
         && ItemStack.areItemStackTagsEqual(first, second);
   }

   private void updateServerStackSize(ItemStack stack) {
      this.serverStackSize = stack == null ? 0 : stack.stackSize;
   }

   private boolean matchesStack(ItemStack stack, ItemStack reference) {
      if (stack != null && stack.stackSize > 0 && stack.getItem() instanceof ItemBlock) {
         int allowedType = (int)this.allowedTypes.getInput();
         if (allowedType != 0 && allowedType != 1) {
            Block block = ((ItemBlock)stack.getItem()).getBlock();
            if (block == null) {
               return false;
            } else {
               return allowedType == 2 ? block.isFullBlock() : allowedType == 3 && !BlockUtils.isInteractable(block);
            }
         } else if (reference == null) {
            return true;
         } else if (stack.getItem() != reference.getItem()) {
            return false;
         } else {
            return allowedType == 0 && stack.getMetadata() != reference.getMetadata() ? false : ItemStack.areItemStackTagsEqual(stack, reference);
         }
      } else {
         return false;
      }
   }

   private void swapToSlot(int slot) {
      if (slot != -1 && slot != mc.thePlayer.inventory.currentItem) {
         mc.thePlayer.inventory.currentItem = slot;
         ((IAccessorPlayerControllerMP)mc.playerController).callSyncCurrentPlayItem();
      }
   }

   private void resetState() {
      this.trackedStack = null;
      this.lastPlaceSlot = -1;
      this.lastSwapSlot = -1;
      this.serverStackSize = -1;
      this.lastSwapTime = 0L;
   }
}
