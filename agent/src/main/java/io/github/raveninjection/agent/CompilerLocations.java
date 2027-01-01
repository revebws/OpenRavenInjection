package io.github.raveninjection.agent;

import javax.tools.StandardLocation;
import javax.tools.JavaFileManager.Location;

public final class CompilerLocations {
   private CompilerLocations() {
   }

   public static Location get(String text) {
      try {
         return StandardLocation.valueOf(text);
      } catch (IllegalArgumentException exception) {
         return StandardLocation.locationFor(text);
      }
   }

   public static boolean moduleOriented(Location location) {
      try {
         return (Boolean)Location.class.getMethod("isModuleOrientedLocation").invoke(location);
      } catch (NoSuchMethodException exception) {
         return location.getName().contains("MODULE");
      } catch (ReflectiveOperationException exception2) {
         throw new IllegalStateException("Could not inspect compiler location", exception2);
      }
   }
}
