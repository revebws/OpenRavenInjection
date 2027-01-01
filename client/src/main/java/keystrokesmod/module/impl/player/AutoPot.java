package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.SubscribeEvent;
import java.util.List;
import keystrokesmod.event.AttackEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.mixin.impl.accessor.IAccessorPlayerControllerMP;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

public class AutoPot extends Module {
   private final SliderSetting health;
   private final SliderSetting minDelay;
   private final SliderSetting maxDelay;
   private int idleTicks;
   private int groundTicks;
   private long lastThrow;
   private long nextDelay;

   public AutoPot() {
      super("AutoPot", category.player);
      this.registerSetting(this.health = new SliderSetting("Health", 15.0, 1.0, 20.0, 1.0));
      this.registerSetting(this.minDelay = new SliderSetting("Delay min", "ms", 500.0, 50.0, 5000.0, 50.0));
      this.registerSetting(this.maxDelay = new SliderSetting("Delay max", "ms", 1000.0, 50.0, 5000.0, 50.0));
   }

   @Override
   public void guiUpdate() {
      Utils.correctValue(this.minDelay, this.maxDelay);
   }

   @Override
   public void onEnable() {
      this.idleTicks = 0;
      this.groundTicks = 0;
      this.lastThrow = 0L;
      this.nextDelay = 0L;
   }

   @SubscribeEvent
   public void onAttack(AttackEvent event) {
      if (event.attacker == mc.thePlayer) {
         this.idleTicks = 0;
      }
   }

   @SubscribeEvent
   public void onPreUpdate(PreUpdateEvent event) {
      this.idleTicks++;
      this.groundTicks = mc.thePlayer.onGround ? this.groundTicks + 1 : 0;
      if (mc.currentScreen != null) {
         this.idleTicks = 0;
      }

      if (this.groundTicks > 1 && System.currentTimeMillis() - this.lastThrow >= this.nextDelay && this.idleTicks >= 10) {
         Module scaffold = ModuleManager.getModule(Scaffold.class);
         if (scaffold == null || !scaffold.isEnabled()) {
            for (int slot = 0; slot < 9; slot++) {
               ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
               if (this.usable(stack)) {
                  RotationHelper.get().setRotations((float)(mc.thePlayer.rotationYaw + (Math.random() - 0.5) * 3.0), (float)(87.0 + Math.random() * 3.0));
                  if (!(RotationUtils.serverRotations[1] <= 85.0F) && !mc.thePlayer.isUsingItem()) {
                     this.throwPotion(slot, stack);
                     this.nextDelay = Math.round(this.minDelay.getInput() + Math.random() * (this.maxDelay.getInput() - this.minDelay.getInput()));
                     this.lastThrow = System.currentTimeMillis();
                     return;
                  }

                  return;
               }
            }
         }
      }
   }

   private boolean usable(ItemStack stack) {
      if (stack != null && stack.getItem() instanceof ItemPotion potion && ItemPotion.isSplash(stack.getMetadata())) {
         List<PotionEffect> effects = potion.getEffects(stack);
         if (effects != null && !effects.isEmpty()) {
            PotionEffect effect = effects.get(0);
            int id = effect.getPotionID();
            if (id < 0 || id >= Potion.potionTypes.length || Potion.potionTypes[id] == null || Potion.potionTypes[id].isBadEffect()) {
               return false;
            }

            if ((id == Potion.heal.id || id == Potion.regeneration.id) && mc.thePlayer.getHealth() > this.health.getInput()) {
               return false;
            }

            PotionEffect active = mc.thePlayer.getActivePotionEffect(Potion.potionTypes[id]);
            return active == null || active.getDuration() == 0;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private void throwPotion(int slot, ItemStack stack) {
      int previous = mc.thePlayer.inventory.currentItem;
      IAccessorPlayerControllerMP controller = (IAccessorPlayerControllerMP)mc.playerController;
      mc.thePlayer.inventory.currentItem = slot;
      controller.callSyncCurrentPlayItem();
      mc.playerController.sendUseItem(mc.thePlayer, mc.theWorld, stack);
      mc.thePlayer.inventory.currentItem = previous;
      controller.callSyncCurrentPlayItem();
   }
}
