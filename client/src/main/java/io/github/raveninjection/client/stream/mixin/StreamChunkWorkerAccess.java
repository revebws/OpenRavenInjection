package io.github.raveninjection.client.stream.mixin;

import net.minecraft.client.renderer.chunk.ChunkCompileTaskGenerator;
import net.minecraft.client.renderer.chunk.ChunkRenderWorker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChunkRenderWorker.class)
public interface StreamChunkWorkerAccess {
   @Invoker("processTask")
   void ravenstream$process(ChunkCompileTaskGenerator chunkCompileTaskGenerator) throws InterruptedException;
}
