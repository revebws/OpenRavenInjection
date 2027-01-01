package io.github.raveninjection.client.runtime;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

public final class ParticleRuntime {
   private static volatile ParticleRuntime.Observer observer;

   private ParticleRuntime() {
   }

   public static void observe(ParticleRuntime.Observer value) {
      observer = value;
   }

   public static ParticleRuntime.Observer begin(EffectRenderer renderer) {
      ParticleRuntime.Observer value = observer;
      return value != null && value.beginPrivate(renderer) ? value : null;
   }

   public static void end(ParticleRuntime.Observer value) {
      if (value != null) {
         value.endPrivate();
      }
   }

   public static void critical(EntityPlayer player, Entity target) {
      ParticleRuntime.Observer value = begin(Minecraft.getMinecraft().effectRenderer);

      try {
         player.onCriticalHit(target);
      } finally {
         end(value);
      }
   }

   public interface Observer {
      boolean beginPrivate(EffectRenderer effectRenderer);

      void endPrivate();
   }
}
