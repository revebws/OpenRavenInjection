package keystrokesmod.mixin.impl.render;

import keystrokesmod.lazify.LazifyClient;
import net.minecraft.client.gui.GuiIngame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiIngame.class)
public abstract class MixinLazifyHud {
   @Inject(method = "renderGameOverlay", at = @At("RETURN"))
   private void lazify$end(float partial, CallbackInfo callback) {
      LazifyClient.endHud();
   }
}
