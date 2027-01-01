package io.github.raveninjection.client.stream.mixin;

import io.github.raveninjection.client.stream.CleanArgentumWorker;
import io.github.raveninjection.hook.StreamBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.impl.render.chunk.compile.executor.ChunkBuilder", remap = false)
public abstract class StreamArgentumBuilderMixin {
   @ModifyArg(
      method = "<init>",
      at = @At(value = "INVOKE", target = "Lorg/embeddedt/embeddium/impl/render/chunk/compile/executor/ChunkBuilder;getThreadCount(I)I", remap = false),
      index = 0,
      remap = false
   )
   private int ravenstream$workers(int count) {
      return StreamBridge.clean() ? 1 : count;
   }

   @ModifyArg(
      method = "<init>",
      at = @At(
         value = "INVOKE",
         target = "Lorg/embeddedt/embeddium/impl/render/chunk/compile/executor/ChunkBuilder$WorkerThread;<init>(Ljava/lang/Runnable;Ljava/lang/String;Lorg/embeddedt/embeddium/impl/render/chunk/compile/ChunkBuildContext;)V",
         remap = false
      ),
      index = 0,
      remap = false
   )
   private Runnable ravenstream$worker(Runnable original) {
      return StreamBridge.clean() ? new CleanArgentumWorker(original) : original;
   }
}
