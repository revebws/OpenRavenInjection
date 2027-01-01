package io.github.raveninjection.client.stream.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface StreamMinecraftAccess {
   @Accessor("renderViewEntity")
   void ravenstream$setView(Entity entity);

   @Invoker("displayDebugInfo")
   void ravenstream$displayDebugInfo(long time);
}
