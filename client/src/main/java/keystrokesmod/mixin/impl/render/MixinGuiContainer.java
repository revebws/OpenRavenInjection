package keystrokesmod.mixin.impl.render;

import keystrokesmod.lazify.LazifyClient;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.minigames.Opsec;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiContainer.class)
public class MixinGuiContainer {
   @Shadow
   protected int guiLeft;
   @Shadow
   protected int guiTop;
   @Shadow
   private Slot theSlot;

   @Inject(method = "drawSlot", at = @At("HEAD"))
   private void raven$captureDrawSlot(Slot slot, CallbackInfo callbackInfo) {
      Opsec.drawingSlot = slot;
   }

   @Inject(method = "drawSlot", at = @At("RETURN"))
   private void raven$releaseDrawSlot(Slot slot, CallbackInfo callbackInfo) {
      Opsec.drawingSlot = null;
   }

   @ModifyArg(
      method = "drawSlot",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/RenderItem;renderItemAndEffectIntoGUI(Lnet/minecraft/item/ItemStack;II)V"),
      index = 0
   )
   private ItemStack raven$quickBuyIcon(ItemStack original) {
      return Opsec.displayStack(Opsec.drawingSlot, original);
   }

   @ModifyArg(
      method = "drawSlot",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/entity/RenderItem;renderItemOverlayIntoGUI(Lnet/minecraft/client/gui/FontRenderer;Lnet/minecraft/item/ItemStack;IILjava/lang/String;)V"
      ),
      index = 1
   )
   private ItemStack raven$quickBuyOverlay(ItemStack original) {
      return Opsec.displayStack(Opsec.drawingSlot, original);
   }

   @ModifyArg(
      method = "drawScreen",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/inventory/GuiContainer;renderToolTip(Lnet/minecraft/item/ItemStack;II)V"),
      index = 0
   )
   private ItemStack raven$quickBuyTooltip(ItemStack original) {
      return Opsec.displayStack(this.theSlot, original);
   }

   @Inject(method = "drawScreen", at = @At("RETURN"))
   private void raven$drawQuickBuySetup(int mouseX, int mouseY, float partialTicks, CallbackInfo callbackInfo) {
      Opsec.drawSetupText();
   }

   @Inject(method = "keyTyped", at = @At("HEAD"), cancellable = true)
   private void raven$cancelQuickBuySetup(char typedChar, int keyCode, CallbackInfo callbackInfo) {
      if (Opsec.handleKey(keyCode)) {
         callbackInfo.cancel();
      }
   }

   @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
   private void raven$cancelManagedInventoryMouseClick(int mouseX, int mouseY, int mouseButton, CallbackInfo callbackInfo) {
      if (shouldCancelManualInventoryInput()) {
         callbackInfo.cancel();
      } else {
         if (LazifyClient.inBedwars()) {
            GuiContainer screen = (GuiContainer)(Object)this;

            for (Slot slot : screen.inventorySlots.inventorySlots) {
               int x = this.guiLeft + slot.xDisplayPosition;
               int y = this.guiTop + slot.yDisplayPosition;
               if (mouseX >= x - 1 && mouseX < x + 17 && mouseY >= y - 1 && mouseY < y + 17 && LazifyClient.middleClickShop(screen, slot, mouseButton)) {
                  callbackInfo.cancel();
                  return;
               }
            }
         }
      }
   }

   @Inject(method = "mouseClickMove", at = @At("HEAD"), cancellable = true)
   private void raven$cancelManagedInventoryMouseDrag(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick, CallbackInfo callbackInfo) {
      if (shouldCancelManualInventoryInput()) {
         callbackInfo.cancel();
      }
   }

   @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
   private void raven$cancelManagedInventoryMouseRelease(int mouseX, int mouseY, int state, CallbackInfo callbackInfo) {
      if (shouldCancelManualInventoryInput()) {
         callbackInfo.cancel();
      }
   }

   @Inject(method = "handleMouseClick", at = @At("HEAD"), cancellable = true)
   private void raven$cancelManagedInventoryWindowClick(Slot slotIn, int slotId, int clickedButton, int clickType, CallbackInfo callbackInfo) {
      if (shouldCancelManualInventoryInput() || Opsec.handleClick(slotIn, slotId, clickedButton, clickType)) {
         callbackInfo.cancel();
      }
   }

   private static boolean shouldCancelManualInventoryInput() {
      return ModuleManager.inventory != null && ModuleManager.inventory.shouldCancelManualInventoryInput() || Opsec.blocksInventoryInput();
   }
}
