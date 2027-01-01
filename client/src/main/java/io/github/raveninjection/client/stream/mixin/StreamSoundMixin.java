package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.hook.StreamBridge;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundHandler;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(SoundHandler.class)
public abstract class StreamSoundMixin {
   @WrapMethod(method = "playSound")
   private void ravenstream$sound(ISound sound, Operation<Void> original) {
      if (!StreamBridge.clean()) {
         original.call(new Object[]{sound});
      }
   }

   @WrapMethod(method = "playDelayedSound")
   private void ravenstream$delayed(ISound sound, int delay, Operation<Void> original) {
      if (!StreamBridge.clean()) {
         original.call(new Object[]{sound, delay});
      }
   }
}
