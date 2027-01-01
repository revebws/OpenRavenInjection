package keystrokesmod.mixin.impl.render;

import keystrokesmod.lazify.LazifyClient;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.minigames.Denick;
import keystrokesmod.module.impl.other.NameHider;
import net.minecraft.client.gui.GuiPlayerTabOverlay;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GuiPlayerTabOverlay.class)
public class MixinGuiPlayerTabOverlay {
   @Inject(method = "renderPlayerlist", at = @At("HEAD"), cancellable = true)
   private void overlay$renderTable(int width, Scoreboard scoreboard, ScoreObjective objective, CallbackInfo callback) {
      if (LazifyClient.renderTable(width, scoreboard, objective)) {
         callback.cancel();
      }
   }

   @Inject(method = "getPlayerName", at = @At("RETURN"), cancellable = true)
   private void nameHider$hideTabName(NetworkPlayerInfo networkPlayerInfoIn, CallbackInfoReturnable<String> cir) {
      String name = (String)cir.getReturnValue();
      if (ModuleManager.nameHider != null && ModuleManager.nameHider.isEnabled()) {
         name = NameHider.getTabName(networkPlayerInfoIn, name);
      }

      name = Denick.tabName(networkPlayerInfoIn, name);
      cir.setReturnValue(name);
   }
}
