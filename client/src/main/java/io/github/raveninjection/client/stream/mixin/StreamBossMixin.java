package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.stream.StreamRenderer;
import io.github.raveninjection.hook.StreamBridge;
import net.minecraft.entity.boss.BossStatus;
import net.minecraft.entity.boss.IBossDisplayData;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(BossStatus.class)
public abstract class StreamBossMixin {
   @WrapMethod(method = "setBossStatus")
   private static void ravenstream$boss(IBossDisplayData boss, boolean color, Operation<Void> original) {
      boolean clean = StreamBridge.clean();
      original.call(new Object[]{boss, color});
      if (!clean) {
         StreamRenderer.bossSet(boss);
      }
   }
}
