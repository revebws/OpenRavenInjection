package io.github.raveninjection.client.stream.mixin;

import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.gui.ScaledResolution;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GuiIngame.class)
public interface StreamHudAccess {
   @Invoker("renderVignette")
   void ravenstream$renderVignette(float value, ScaledResolution scaledResolution);

   @Invoker("renderPlayerStats")
   void ravenstream$renderPlayerStats(ScaledResolution scaledResolution);
}
