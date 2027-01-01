package io.github.raveninjection.client.event.game;

import io.github.raveninjection.client.event.Event;
import net.minecraft.client.renderer.RenderGlobal;

public final class RenderWorldLastEvent extends Event {
   public final RenderGlobal context;
   public final float partialTicks;

   public RenderWorldLastEvent(RenderGlobal context, float partialTicks) {
      this.context = context;
      this.partialTicks = partialTicks;
   }
}
