package keystrokesmod.slinky.inject;

import java.io.InputStream;
import keystrokesmod.slinky.resources.EmbeddedResources;

public final class Platform {
   public static InputStream resource(String path) {
      return EmbeddedResources.open(path);
   }

   private Platform() {
   }
}
