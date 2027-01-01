package keystrokesmod.module.impl.render;

import keystrokesmod.module.Module;
import keystrokesmod.module.impl.client.Slinky;
import keystrokesmod.slinky.ModuleSettings;
import keystrokesmod.slinky.client.KeyNames;
import keystrokesmod.slinky.module.ModuleManager;

public final class GuiModule extends Module {
   private final Slinky owner;
   private final ModuleManager bridge;

   public GuiModule(Slinky owner, ModuleManager bridge) {
      super("GUI", Module.category.render, KeyNames.toGame(bridge.gui().getBinding()));
      this.owner = owner;
      this.bridge = bridge;
      this.hidden = true;
      ModuleSettings.expose(bridge.gui(), this);
      bridge.bind(bridge.gui(), this);
   }

   @Override
   public boolean canBeEnabled() {
      return this.owner.isEnabled() && super.canBeEnabled();
   }

   @Override
   public void toggle() {
      if (this.isEnabled()) {
         this.disable();
      } else {
         this.owner.requestOpenGui();
      }
   }

   @Override
   public void onEnable() {
      this.bridge.activate(this.bridge.gui(), true);
   }

   @Override
   public void onDisable() {
      this.bridge.activate(this.bridge.gui(), false);
   }

   @Override
   public void setBind(int key) {
      super.setBind(key);
      this.bridge.gui().setBinding(KeyNames.toNative(key));
   }
}
