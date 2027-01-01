package com.tires.mixin;

import com.tires.EngineManager;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiMainMenu.class)
public abstract class MixinMainMenu extends GuiScreen {
   @Inject(method = "drawScreen", at = @At("TAIL"))
   private void tires$drawStatus(int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
      EngineManager manager = EngineManager.getInstance();
      boolean running = manager.isInitialized();
      String text = manager.statusText();
      int color = running ? 5635962 : 11184810;
      int x = 2;
      int y = this.height - 21;
      this.mc.fontRendererObj.drawStringWithShadow(text, x, y, color);
   }
}
