package io.github.raveninjection.client.stream.mixin;

import java.util.concurrent.BlockingQueue;
import net.minecraft.client.renderer.RegionRenderCacheBuilder;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import net.minecraft.client.renderer.chunk.ChunkRenderWorker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChunkRenderDispatcher.class)
public interface StreamChunkDispatcherAccess {
   @Accessor("renderWorker")
   ChunkRenderWorker ravenstream$getWorker();

   @Accessor("queueFreeRenderBuilders")
   BlockingQueue<RegionRenderCacheBuilder> ravenstream$getFreeBuilders();
}
