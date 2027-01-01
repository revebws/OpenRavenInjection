package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.raveninjection.client.stream.CleanWorldView;
import io.github.raveninjection.hook.StreamBridge;
import java.util.concurrent.BlockingQueue;
import net.minecraft.client.renderer.chunk.ChunkCompileTaskGenerator;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ChunkRenderDispatcher.class)
public abstract class StreamChunkDispatcherMixin {
   @ModifyConstant(method = "<init>()V", constant = @Constant(intValue = 2), require = 0)
   private int ravenstream$workers(int value) {
      return StreamBridge.clean() ? 0 : value;
   }

   @ModifyConstant(method = "<init>()V", constant = @Constant(intValue = 5, ordinal = 1), require = 0)
   private int ravenstream$builders(int value) {
      return StreamBridge.clean() ? 0 : value;
   }

   @ModifyExpressionValue(method = "<init>(I)V", at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(II)I", ordinal = 1), require = 0)
   private int ravenstream$sizedWorkers(int value) {
      return StreamBridge.clean() ? 0 : value;
   }

   @WrapOperation(method = {"<init>()V", "<init>(I)V"}, at = @At(value = "INVOKE", target = "Ljava/lang/Thread;start()V"), require = 0)
   private void ravenstream$startWorker(Thread worker, Operation<Void> original) {
      if (!StreamBridge.clean()) {
         original.call(new Object[]{worker});
      }
   }

   @Redirect(
      method = {"updateChunkLater", "updateTransparencyLater"},
      at = @At(value = "INVOKE", target = "Ljava/util/concurrent/BlockingQueue;offer(Ljava/lang/Object;)Z")
   )
   private boolean ravenstream$chunk(BlockingQueue<ChunkCompileTaskGenerator> queue, Object task) {
      return StreamBridge.clean()
         ? CleanWorldView.process((ChunkRenderDispatcher)(Object)this, queue, (ChunkCompileTaskGenerator)task)
         : queue.offer((ChunkCompileTaskGenerator)task);
   }

   @WrapMethod(method = "stopChunkUpdates")
   private void ravenstream$stop(Operation<Void> original) {
      if (!CleanWorldView.stopIfOwned((ChunkRenderDispatcher)(Object)this)) {
         original.call(new Object[0]);
      }
   }

   @WrapMethod(method = "clearChunkUpdates")
   private void ravenstream$clear(Operation<Void> original) {
      if (!CleanWorldView.stopIfOwned((ChunkRenderDispatcher)(Object)this)) {
         original.call(new Object[0]);
      }
   }
}
