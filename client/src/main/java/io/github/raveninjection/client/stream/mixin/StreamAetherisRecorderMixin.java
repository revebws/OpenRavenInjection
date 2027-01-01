package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.stream.StreamRenderer;
import io.github.raveninjection.hook.StreamBridge;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

@Pseudo
@Mixin(targets = "dev.aetheris.mc189.replay.Recorder", remap = false)
public abstract class StreamAetherisRecorderMixin {
   @Shadow(remap = false)
   public static boolean isWriting() {
      throw new AssertionError();
   }

   @WrapMethod(method = "frame(Lnet/minecraft/client/Minecraft;F)V")
   private static void ravenstream$recordFrame(Minecraft mc, float partial, Operation<Void> original) throws Exception {
      if (!StreamBridge.clean()) {
         if (!isWriting()) {
            original.call(new Object[]{mc, partial});
         } else {
            AutoCloseable scope = StreamRenderer.beginReplayRecording(partial);

            try {
               original.call(new Object[]{mc, partial});
            } finally {
               if (scope != null) {
                  scope.close();
               }
            }
         }
      }
   }

   @WrapMethod(method = "tickEnd(Lnet/minecraft/client/Minecraft;)V")
   private static void ravenstream$recordTick(Minecraft mc, Operation<Void> original) throws Exception {
      AutoCloseable scope = StreamRenderer.beginReplayRecording(1.0F);

      try {
         original.call(new Object[]{mc});
      } finally {
         if (scope != null) {
            scope.close();
         }
      }
   }
}
