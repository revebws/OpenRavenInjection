package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.stream.StreamRenderer;
import io.github.raveninjection.hook.StreamBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.achievement.GuiAchievement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(GuiAchievement.class)
public abstract class StreamAchievementMixin {
   @WrapMethod(method = "updateAchievementWindow")
   private void ravenstream$achievement(Operation<Void> original) {
      if (!StreamBridge.clean()) {
         StreamRenderer.beforeAchievement((GuiAchievement)(Object)this);
      }

      original.call(new Object[0]);
   }

   @Redirect(method = "updateAchievementWindow", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;getSystemTime()J"))
   private long ravenstream$achievementClock() {
      return StreamRenderer.achievementClock((GuiAchievement)(Object)this, Minecraft.getSystemTime());
   }
}
