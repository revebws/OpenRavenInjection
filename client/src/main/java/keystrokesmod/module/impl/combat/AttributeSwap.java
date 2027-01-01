package keystrokesmod.module.impl.combat;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import keystrokesmod.event.GameTickEvent;
import keystrokesmod.event.RunGameLoopEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorPlayerControllerMP;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C02PacketUseEntity.Action;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;

public class AttributeSwap extends Module {
   private final ButtonSetting onlyWhileDisplacing;
   private final ButtonSetting rightMouseHeld;
   private final ButtonSetting swapBackToSword;
   private final SliderSetting swapDelay;
   private final SliderSetting holdTicks;
   private int previousSwordSlot = -1;
   private long restoreAt = -1L;
   private int holdTicksRemaining;
   private boolean swapInFlight;

   public AttributeSwap() {
      super("Attribute Swap", category.combat);
      this.registerSetting(this.onlyWhileDisplacing = new ButtonSetting("Only while displacing", false));
      this.registerSetting(this.rightMouseHeld = new ButtonSetting("Right mouse held", false));
      this.registerSetting(this.swapBackToSword = new ButtonSetting("Swap back to sword", true));
      this.registerSetting(this.swapDelay = new SliderSetting("Swap delay", "ms", 0.0, 0.0, 500.0, 1.0));
      this.registerSetting(this.holdTicks = new SliderSetting("Hold ticks", 1.0, 0.0, 10.0, 1.0));
   }

   @Override
   public void onEnable() {
      this.previousSwordSlot = -1;
      this.restoreAt = -1L;
      this.holdTicksRemaining = 0;
      this.swapInFlight = false;
   }

   @Override
   public void onDisable() {
      this.restorePreviousSlot(true);
      this.holdTicksRemaining = 0;
      this.swapInFlight = false;
   }

   @SubscribeEvent
   public void onGameTick(GameTickEvent event) {
      if (!Utils.nullCheck()) {
         this.previousSwordSlot = -1;
         this.restoreAt = -1L;
         this.holdTicksRemaining = 0;
         this.swapInFlight = false;
      } else {
         if (this.holdTicksRemaining > 0) {
            this.holdTicksRemaining--;
         }
      }
   }

   @SubscribeEvent
   public void onGameLoop(RunGameLoopEvent event) {
      if (this.previousSwordSlot >= 0 && this.holdTicksRemaining <= 0 && System.nanoTime() >= this.restoreAt) {
         this.restorePreviousSlot(false);
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onSendPacket(SendPacketEvent event) {
      if (!this.swapInFlight && !event.isCanceled()) {
         if (event.getPacket() instanceof C02PacketUseEntity use) {
            if (use.getAction() == Action.ATTACK) {
               if (Utils.nullCheck()) {
                  if (this.holdingSword()) {
                     MovingObjectPosition objectMouseOver2 = mc.objectMouseOver;
                     if (objectMouseOver2 != null && objectMouseOver2.typeOfHit == MovingObjectType.ENTITY) {
                        if (!this.onlyWhileDisplacing.isToggled() || ModuleManager.displace != null && ModuleManager.displace.isEnabled()) {
                           if (!this.rightMouseHeld.isToggled() || mc.gameSettings.keyBindUseItem.isKeyDown()) {
                              int index = this.bestKnockbackSlot();
                              if (index >= 0 && index != mc.thePlayer.inventory.currentItem) {
                                 this.previousSwordSlot = mc.thePlayer.inventory.currentItem;
                                 this.restoreAt = System.nanoTime() + (long)(this.swapDelay.getInput() * 1000000.0);
                                 this.holdTicksRemaining = (int)this.holdTicks.getInput();
                                 this.swapInFlight = true;

                                 try {
                                    mc.thePlayer.inventory.currentItem = index;
                                    ((IAccessorPlayerControllerMP)mc.playerController).callSyncCurrentPlayItem();
                                 } finally {
                                    this.swapInFlight = false;
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void restorePreviousSlot(boolean flag) {
      int previousSwordSlot2 = this.previousSwordSlot;
      this.previousSwordSlot = -1;
      this.restoreAt = -1L;
      this.holdTicksRemaining = 0;
      if (flag || this.swapBackToSword.isToggled()) {
         if (previousSwordSlot2 >= 0 && previousSwordSlot2 <= 8 && Utils.nullCheck() && mc.playerController != null) {
            if (mc.thePlayer.inventory.currentItem != previousSwordSlot2) {
               this.swapInFlight = true;

               try {
                  mc.thePlayer.inventory.currentItem = previousSwordSlot2;
                  ((IAccessorPlayerControllerMP)mc.playerController).callSyncCurrentPlayItem();
               } finally {
                  this.swapInFlight = false;
               }
            }
         }
      }
   }

   private boolean holdingSword() {
      ItemStack heldItem = mc.thePlayer.getHeldItem();
      return heldItem != null && heldItem.getItem() instanceof ItemSword;
   }

   private int bestKnockbackSlot() {
      int index = -1;
      double amount = Double.NEGATIVE_INFINITY;

      for (int i = 0; i < 9; i++) {
         ItemStack stackInSlot = mc.thePlayer.inventory.getStackInSlot(i);
         if (stackInSlot != null) {
            int enchantmentLevel = EnchantmentHelper.getEnchantmentLevel(Enchantment.knockback.effectId, stackInSlot);
            boolean item = stackInSlot.getItem() == Items.golden_pickaxe;
            boolean item2 = stackInSlot.getItem() instanceof ItemSword;
            if ((enchantmentLevel > 0 || item) && (!item2 || enchantmentLevel > 0)) {
               double amount2 = enchantmentLevel * 100.0 + (item ? 50.0 : 0.0) + (item2 ? -5.0 : 0.0);
               if (amount2 > amount) {
                  amount = amount2;
                  index = i;
               }
            }
         }
      }

      return index;
   }
}
