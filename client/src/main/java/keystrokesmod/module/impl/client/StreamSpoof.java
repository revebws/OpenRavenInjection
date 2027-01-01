package keystrokesmod.module.impl.client;

import io.github.raveninjection.client.runtime.StreamSpoofRuntime;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.DescriptionSetting;

public final class StreamSpoof extends Module {
   public StreamSpoof() {
      super("StreamProof", category.client);
      this.liteModule = true;
      this.registerSetting(new DescriptionSetting("Hide HUD, GUI and visuals from supported captures."));
   }

   @Override
   public void onEnable() {
      StreamSpoofRuntime.request(true);
   }

   @Override
   public void onDisable() {
      StreamSpoofRuntime.request(false);
   }

   @Override
   public boolean canBeEnabled() {
      return super.canBeEnabled() && StreamSpoofRuntime.available();
   }
}
