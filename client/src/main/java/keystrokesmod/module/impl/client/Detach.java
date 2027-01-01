package keystrokesmod.module.impl.client;

import io.github.raveninjection.client.gui.ClientScreen;
import io.github.raveninjection.client.runtime.InjectionRuntime;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.utility.Utils;

public final class Detach extends Module {
   public Detach() {
      super("Unload", category.client);
      this.registerSetting(new DescriptionSetting("Unloads the injected client."));
      this.registerSetting(new ButtonSetting("Unload now", this::enable));
      this.canBeEnabled = false;
      this.liteModule = this.closetModule = this.ignoreOnSave = true;
   }

   @Override
   public void enable() {
      if (!(mc.currentScreen instanceof ClientScreen screen && screen.requestUnloadConfirmation())) {
         if (!InjectionRuntime.requestDetach()) {
            Utils.sendMessage("&cUnload is available after injection.");
         }
      }
   }

   @Override
   public void toggle() {
      this.enable();
   }
}
