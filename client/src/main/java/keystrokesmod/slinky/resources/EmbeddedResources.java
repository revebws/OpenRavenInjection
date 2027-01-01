package keystrokesmod.slinky.resources;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Base64;
import java.util.zip.GZIPInputStream;

public final class EmbeddedResources {
   public static InputStream open(String name) {
      String prefix = "/assets/slinkysemantic/";
      if (!name.startsWith(prefix)) {
         return null;
      }

      String[] data;
      switch (name.substring(prefix.length())) {
         case "RenderConstants.json":
            data = Resource0.data();
            break;
         case "NumericConstants.json":
            data = Resource1.data();
            break;
         case "MetadataCatalog.json":
            data = Resource2.data();
            break;
         case "ModuleDescriptors.json":
            data = Resource3.data();
            break;
         case "ModuleUi.json":
            data = Resource4.data();
            break;
         case "WidgetMetadata.json":
            data = Resource5.data();
            break;
         case "ItemCatalog.json":
            data = Resource6.data();
            break;
         case "KeyNames.json":
            data = Resource7.data();
            break;
         case "ProfileLabels.json":
            data = Resource8.data();
            break;
         case "profile-icon-coverage.bin":
            data = Resource9.data();
            break;
         case "fonts/Inter-Medium.ttf":
            data = Resource10.data();
            break;
         case "fonts/InterSemiBold.ttf":
            data = Resource11.data();
            break;
         default:
            return null;
      }

      try {
         return new GZIPInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(String.join("", data))));
      } catch (IOException error) {
         throw new IllegalStateException("Invalid bundled Slinky resource: " + name, error);
      }
   }

   private EmbeddedResources() {
   }
}
