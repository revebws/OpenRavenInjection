package io.github.raveninjection.client.runtime;

import net.minecraft.world.WorldServer;

public final class WeatherRuntime {
   private static volatile WeatherRuntime.Observer observer;

   private WeatherRuntime() {
   }

   public static void observe(WeatherRuntime.Observer value) {
      observer = value;
   }

   public static void beforeServerRain(WorldServer world) {
      WeatherRuntime.Observer value = observer;
      if (value != null) {
         try {
            value.beforeServerRain(world);
         } catch (Throwable failure) {
            value.failed(failure);
         }
      }
   }

   public interface Observer {
      void beforeServerRain(WorldServer worldServer) throws Exception;

      void failed(Throwable throwable);
   }
}
