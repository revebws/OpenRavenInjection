package io.github.raveninjection.client.stream.mixin;

import net.minecraft.client.renderer.InventoryEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(InventoryEffectRenderer.class)
public interface StreamInventoryEffectsAccess {
   @Invoker("updateActivePotionEffects")
   void ravenstream$refreshPotionLayout();
}
