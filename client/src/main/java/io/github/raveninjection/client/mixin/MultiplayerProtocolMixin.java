package io.github.raveninjection.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.protocol.ViaProxyConnect;
import keystrokesmod.module.impl.network.ProtocolChanger;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.multiplayer.ServerData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiMultiplayer.class)
public abstract class MultiplayerProtocolMixin {
   private static final int RAVEN_PROTOCOL_BUTTON = 731337;

   @Inject(method = "createButtons", at = @At("TAIL"))
   private void raveninjection$addButton(CallbackInfo ci) {
      ProtocolChanger changer = ProtocolChanger.instance;
      String label = changer == null ? "Protocol: OFF" : changer.buttonLabel();
      int x = ((GuiScreen)(Object)this).width - 124;
      ((GuiScreenButtonAccess)(Object)this).raveninjection$buttonList().add(new GuiButton(731337, x, 4, 120, 20, label));
   }

   @WrapMethod(method = "connectToServer")
   private void raveninjection$connectToServer(ServerData server, Operation<Void> original) {
      String restore = ViaProxyConnect.disguise(server);

      try {
         original.call(new Object[]{server});
      } finally {
         ViaProxyConnect.restore(server, restore);
      }
   }

   @Inject(method = "actionPerformed", at = @At("HEAD"), cancellable = true)
   private void raveninjection$handleButton(GuiButton button, CallbackInfo ci) {
      if (button.id == 731337) {
         ProtocolChanger changer = ProtocolChanger.instance;
         if (changer != null) {
            changer.cycle();
            button.displayString = changer.buttonLabel();
         }

         ci.cancel();
      }
   }
}
