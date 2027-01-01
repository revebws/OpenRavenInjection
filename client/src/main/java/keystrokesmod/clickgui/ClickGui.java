package keystrokesmod.clickgui;

import io.github.raveninjection.client.gui.ClientScreen;
import java.util.ArrayList;
import keystrokesmod.clickgui.components.impl.CategoryComponent;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.client.Slinky;

public final class ClickGui extends ClientScreen {
   public static final ArrayList<CategoryComponent> categories = new ArrayList<>();

   public ClickGui() {
      super(categories);
      if (categories.isEmpty()) {
         for (Module.category category : Module.category.values()) {
            categories.add(new CategoryComponent(category, false));
         }

         this.resetPositions();
      }
   }

   @Override
   public void initGui() {
      if (Slinky.isActive()) {
         ModuleManager.slinky.openGui();
      } else {
         super.initGui();
      }
   }
}
