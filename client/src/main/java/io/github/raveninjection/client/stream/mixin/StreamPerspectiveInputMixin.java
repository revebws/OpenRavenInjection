package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.raveninjection.client.stream.StreamRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Minecraft.class, priority = 1100)
public abstract class StreamPerspectiveInputMixin {
   @WrapOperation(method = "runTick", at = @At(value = "FIELD", target = "Lnet/minecraft/client/settings/GameSettings;thirdPersonView:I", opcode = 181))
   private void ravenstream$perspective(GameSettings settings, int value, Operation<Void> original) {
      StreamRenderer.manualPerspective(value);
      original.call(new Object[]{settings, value});
   }

   @Inject(method = "runTick", at = @At("RETURN"))
   private void ravenstream$end(CallbackInfo callback) {
      StreamRenderer.endViewTick();
   }
}
