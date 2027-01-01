package keystrokesmod.module.impl.render;

import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.client.Slinky;
import keystrokesmod.slinky.ModuleSettings;
import keystrokesmod.slinky.module.ModuleManager;

public final class NotificationsModule extends Module {
   private final Slinky owner;
   private final ModuleManager bridge;

   public NotificationsModule(Slinky owner, ModuleManager bridge) {
      super("Notifications", category.render);
      this.owner = owner;
      this.bridge = bridge;
      this.hidden = true;
      ModuleSettings.expose(bridge.notifications(), this);
      bridge.bind(bridge.notifications(), this);
   }

   @Override
   public boolean canBeEnabled() {
      return this.owner.isEnabled() && super.canBeEnabled();
   }

   @Override
   public void onEnable() {
      this.bridge.activate(this.bridge.notifications(), true);
   }

   @Override
   public void onDisable() {
      this.bridge.activate(this.bridge.notifications(), false);
      this.bridge.notifications().queue().clearAll();
   }
}
