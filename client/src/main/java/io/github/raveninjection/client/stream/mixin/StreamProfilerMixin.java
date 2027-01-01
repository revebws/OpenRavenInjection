package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.stream.StreamRenderer;
import io.github.raveninjection.hook.StreamBridge;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.profiler.Profiler;
import net.minecraft.profiler.Profiler.Result;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Minecraft.class)
public abstract class StreamProfilerMixin {
   @WrapMethod(method = "displayDebugInfo")
   private void ravenstream$profiler(long nanos, Operation<Void> original) {
      if (!StreamBridge.clean()) {
         StreamRenderer.beforeProfiler(nanos);
      }

      original.call(new Object[]{nanos});
   }

   @Redirect(
      method = "displayDebugInfo",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/profiler/Profiler;getProfilingData(Ljava/lang/String;)Ljava/util/List;")
   )
   private List<Result> ravenstream$profilerData(Profiler profiler, String section) {
      return StreamBridge.clean()
         ? StreamRenderer.profilerResults(profiler, section, null)
         : StreamRenderer.profilerResults(profiler, section, profiler.getProfilingData(section));
   }
}
