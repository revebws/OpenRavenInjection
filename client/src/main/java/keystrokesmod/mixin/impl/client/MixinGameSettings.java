package keystrokesmod.mixin.impl.client;

import io.github.raveninjection.client.runtime.GuiKeyBinding;
import java.io.File;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.player.SafeWalk;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = GameSettings.class, priority = 900)
public class MixinGameSettings {
   @Shadow
   private File optionsFile;

   @Inject(method = "loadOptions", at = @At("HEAD"))
   private void raveninjection$registerGuiKey(CallbackInfo ci) {
      GuiKeyBinding.register((GameSettings)(Object)this, this.optionsFile);
   }

   @Inject(method = "isKeyDown", at = @At("HEAD"), cancellable = true)
   private static void raven$virtualSneak(KeyBinding key, CallbackInfoReturnable<Boolean> ci) {
      SafeWalk safewalk = ModuleManager.safeWalk;
      if (key == Minecraft.getMinecraft().gameSettings.keyBindSneak
         && safewalk != null
         && safewalk.isEnabled()
         && safewalk.sneak.isToggled()
         && safewalk.isSneaking) {
         ci.setReturnValue(true);
      }
   }
}
