package keystrokesmod.slinky.module;

import io.github.raveninjection.client.platform.NativeRuntime;
import io.github.raveninjection.client.runtime.InjectionRuntime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import keystrokesmod.Raven;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.slinky.client.ClientContext;
import keystrokesmod.slinky.client.KeyNames;
import keystrokesmod.slinky.client.SemanticEvent;
import keystrokesmod.slinky.client.render.GuiAppearance;
import keystrokesmod.slinky.client.render.ProfileServices.Host;
import keystrokesmod.slinky.client.render.ProfileServices.RavenHost;
import keystrokesmod.slinky.module.impl.GuiModule;
import keystrokesmod.slinky.module.impl.NotificationsModule;
import keystrokesmod.slinky.setting.Setting;

public final class ModuleManager {
   private final ClientContext context = new ClientContext();
   private final GuiModule gui = new GuiModule(this);
   private final NotificationsModule notifications = new NotificationsModule(this);
   private final Map<Module, keystrokesmod.module.Module> hosts = new IdentityHashMap<>();
   private final Map<keystrokesmod.module.Module, Module> views = new IdentityHashMap<>();
   private final Host profiles = new RavenHost(this);

   public ModuleManager() {
      GuiAppearance.configureMissing(this.gui);

      for (Setting<?> setting : this.notifications.getSettings()) {
         setting.parseAndSet(setting.getKey().equals("hide_ingame") ? "false" : "true");
         setting.saveCurrent();
      }
   }

   public GuiModule gui() {
      return this.gui;
   }

   public NotificationsModule notifications() {
      return this.notifications;
   }

   public ClientContext context() {
      return this.context;
   }

   public ModuleManager input() {
      return this;
   }

   public Host profiles() {
      return this.profiles;
   }

   public ModuleManager configurationSession() {
      return this;
   }

   public void controlChanged() {
      if (Raven.currentProfile != null) {
         Raven.currentProfile.getModule().saved = false;
      }
   }

   public void persist() {
      this.controlChanged();
   }

   public void bind(Module view, keystrokesmod.module.Module host) {
      this.hosts.put(view, host);
      this.views.put(host, view);
      view.setBinding(KeyNames.toNative(host.getKeycode()));
   }

   public Module view(keystrokesmod.module.Module host) {
      Module existing = this.views.get(host);
      if (existing == null) {
         existing = new NativeModule(host);
         this.views.put(host, existing);
         this.hosts.put(existing, host);
      }

      return existing;
   }

   public List<Module> all() {
      List<Module> result = new ArrayList<>();

      for (keystrokesmod.module.Module host : new ArrayList<>(keystrokesmod.module.ModuleManager.modules)) {
         if (host.moduleCategory() != category.profiles && Gui.shouldShowModule(host)) {
            result.add(this.view(host));
         }
      }

      return Collections.unmodifiableList(result);
   }

   public Module find(String id) {
      if ("gui".equalsIgnoreCase(id)) {
         return this.gui;
      }

      if ("notifications".equalsIgnoreCase(id)) {
         return this.notifications;
      }

      for (Module module : this.all()) {
         if (module.getId().equalsIgnoreCase(id)) {
            return module;
         }
      }

      return null;
   }

   public void requestEnabled(Module module, boolean enabled) {
      keystrokesmod.module.Module host = this.hosts.get(module);
      if (host != null) {
         if (enabled) {
            host.enable();
         } else {
            host.disable();
         }
      } else {
         this.activate(module, enabled);
      }
   }

   public void activate(Module module, boolean enabled) {
      module.setEnabledInternal(enabled, this.context);
      SemanticEvent event = new SemanticEvent(5);
      event.module = module;
      event.enabled = enabled;
      if (this.notifications.isEnabled()) {
         this.notifications.onEvent(this.context, event);
      }
   }

   public void toggle(Module module) {
      this.requestEnabled(module, !module.isEnabled());
      this.persist();
   }

   public void setBinding(Module module, int key) {
      module.setBinding(key);
      keystrokesmod.module.Module host = this.hosts.get(module);
      if (host != null) {
         host.setBind(KeyNames.toGame(key));
      }
   }

   public void changed(keystrokesmod.module.Module module, boolean enabled) {
      if (this.notifications.isEnabled()) {
         this.notifications.stateChanged(this.view(module), enabled);
      }
   }

   public void dispatch(SemanticEvent event) {
      if (this.notifications.isEnabled() && this.notifications.listens(event.type)) {
         this.notifications.onEvent(this.context, event);
      }
   }

   public void shutdown() {
      if (!NativeRuntime.injected() || !InjectionRuntime.requestDetach()) {
         if (keystrokesmod.module.ModuleManager.slinky != null) {
            keystrokesmod.module.ModuleManager.slinky.disable();
         }
      }
   }
}
