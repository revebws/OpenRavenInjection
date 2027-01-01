package keystrokesmod.module;

import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.runtime.ModuleRuntime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import keystrokesmod.Raven;
import keystrokesmod.helper.MouseHelper;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.module.impl.client.Slinky;
import keystrokesmod.module.impl.combat.AntiKnockback;
import keystrokesmod.module.impl.player.ToggleSounds;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.script.Script;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

public class Module {
   protected ArrayList<Setting> settings;
   private String moduleName;
   private Module.category moduleCategory;
   private volatile boolean enabled;
   private static final AtomicLong activationSequence = new AtomicLong();
   private transient long activationOrder;
   private int keycode;
   protected static Minecraft mc;
   private boolean isToggled = false;
   public boolean canBeEnabled = true;
   public boolean ignoreOnSave = false;
   public boolean globalSettings = false;
   public boolean hidden = false;
   public Script script = null;
   public boolean closetModule = false;
   public boolean liteModule = false;
   public boolean alwaysOn = false;
   public String lastInfo;
   private String hudName;
   private String hudSuffix;
   private String hudLabel;
   private String displaySource;
   private String displayName;
   private boolean hudLowercase;
   private boolean hudRemoveSpaces;
   private Locale hudLocale;
   public static boolean sort;
   public static List<String> categoriesString = new ArrayList<>();

   public Module(String moduleName, Module.category moduleCategory, int keycode) {
      this.moduleName = moduleName;
      this.moduleCategory = moduleCategory;
      this.keycode = keycode;
      this.enabled = false;
      mc = Minecraft.getMinecraft();
      this.settings = new ArrayList<>();
   }

   public static Module getModule(Class<? extends Module> a) {
      return ModuleManager.getModule(a);
   }

   public Module(String name, Module.category moduleCategory) {
      this.moduleName = name;
      this.moduleCategory = moduleCategory;
      this.keycode = 0;
      this.enabled = false;
      mc = Minecraft.getMinecraft();
      this.settings = new ArrayList<>();
   }

   public Module(Script script) {
      this.enabled = false;
      this.moduleName = script.name;
      this.script = script;
      this.keycode = 0;
      this.moduleCategory = Module.category.scripts;
      this.settings = new ArrayList<>();
   }

   public void onKeyBind() {
      if (this.keycode != 0) {
         try {
            if (!this.isToggled && this.isKeyDown()) {
               this.toggle();
               this.isToggled = true;
            } else if (!this.isKeyDown()) {
               this.isToggled = false;
            }
         } catch (Exception e) {
            e.printStackTrace();
            Utils.sendMessage("&cFailed to check keybinding. Setting to none");
            this.keycode = 0;
         }
      }
   }

   public void syncKeyBindState() {
      if (this.keycode != 0) {
         try {
            this.isToggled = this.isKeyDown();
         } catch (Exception e) {
            e.printStackTrace();
            Utils.sendMessage("&cFailed to check keybinding. Setting to none");
            this.keycode = 0;
            this.isToggled = false;
         }
      }
   }

   private boolean isKeyDown() {
      return this.keycode >= 1000
         ? (this.keycode != 1069 && this.keycode != 1070 ? Mouse.isButtonDown(this.keycode - 1000) : MouseHelper.isScrollDown(this.keycode))
         : Keyboard.isKeyDown(this.keycode);
   }

   public boolean canBeEnabled() {
      return this.script != null && this.script.error ? false : this.canBeEnabled;
   }

   public boolean isHidden() {
      return this.hidden;
   }

   public void setHidden(boolean hidden) {
      this.hidden = hidden;
   }

   public void enable() {
      if (this.canBeEnabled() && !this.isEnabled()) {
         this.setEnabled(true);
         ModuleManager.organizedModules.add(this);
         if (ModuleManager.hud != null && ModuleManager.hud.isEnabled()) {
            ModuleManager.sort();
         }

         if (this.script != null) {
            Raven.scriptManager.onEnable(this.script);
         } else {
            if (!this.alwaysOn) {
               NativeEvents.EVENT_BUS.register(this);
            }

            this.onEnable();
         }
      }
   }

   public void disable() {
      if (this.isEnabled()) {
         this.setEnabled(false);
         ModuleManager.organizedModules.remove(this);
         if (this.script != null) {
            Raven.scriptManager.onDisable(this.script);
         } else {
            if (!this.alwaysOn) {
               NativeEvents.EVENT_BUS.unregister(this);
            }

            this.onDisable();
         }
      }
   }

   public String getInfo() {
      if (this.script != null) {
         String suffix = this.script.getString("getSuffix");
         return suffix == null ? "" : suffix;
      } else {
         return "";
      }
   }

   public String getInfoUpdate() {
      String info = this.getInfo();
      if (!Objects.equals(info, this.lastInfo)) {
         sort = true;
      }

      this.lastInfo = info;
      return info;
   }

   public String hudLabel(String name, String suffix, boolean lowercase) {
      return this.hudLabel(name, suffix, lowercase, false);
   }

   public String hudLabel(String name, String suffix, boolean lowercase, boolean removeSpaces) {
      Locale locale = Locale.getDefault();
      if (this.hudLabel == null
         || this.hudLowercase != lowercase
         || this.hudRemoveSpaces != removeSpaces
         || !Objects.equals(this.hudName, name)
         || !Objects.equals(this.hudSuffix, suffix)
         || !locale.equals(this.hudLocale)) {
         this.hudName = name;
         this.hudSuffix = suffix;
         this.hudLowercase = lowercase;
         this.hudRemoveSpaces = removeSpaces;
         this.hudLocale = locale;
         String label = removeSpaces ? name.replace(" ", "") : name;
         this.hudLabel = suffix.isEmpty() ? label : label + " §7" + suffix;
         if (lowercase) {
            this.hudLabel = this.hudLabel.toLowerCase(locale);
         }
      }

      return this.hudLabel;
   }

   public void setEnabled(boolean enabled) {
      boolean changed = this.enabled != enabled;
      if (changed && enabled) {
         this.activationOrder = activationSequence.incrementAndGet();
      }

      this.enabled = enabled;
      ModuleRuntime.refresh();
      if (changed) {
         ToggleSounds.changed(this, enabled);
      }

      if (changed) {
         Slinky.stateChanged(this, enabled);
      }
   }

   public String getName() {
      return this.moduleName;
   }

   public String getDisplayName() {
      String name = this.moduleName;
      if (this.script == null && name != null) {
         if (!name.equals(this.displaySource)) {
            this.displaySource = name;
            this.displayName = spaced(name);
         }

         return this.displayName;
      } else {
         return name;
      }
   }

   public static String spaced(String name) {
      StringBuilder result = new StringBuilder(name.length() + 4);

      for (int i = 0; i < name.length(); i++) {
         char c = name.charAt(i);
         if (i > 0 && Character.isUpperCase(c)) {
            char previous = name.charAt(i - 1);
            boolean word = i + 1 < name.length() && Character.isLowerCase(name.charAt(i + 1));
            if (Character.isLowerCase(previous) || Character.isDigit(previous) || Character.isUpperCase(previous) && word) {
               result.append(' ');
            }
         }

         result.append(c);
      }

      return result.toString();
   }

   public String getNameInHud() {
      return this instanceof AntiKnockback ? "Velocity" : this.getDisplayName();
   }

   public ArrayList<Setting> getSettings() {
      return this.settings;
   }

   public void registerSetting(Setting Setting) {
      this.settings.add(Setting);
   }

   public Module.category moduleCategory() {
      return this.moduleCategory;
   }

   public boolean isEnabled() {
      return this.enabled;
   }

   public long activationOrder() {
      return this.activationOrder;
   }

   public void onEnable() {
   }

   public void onDisable() {
   }

   public void toggle() {
      if (this.isEnabled()) {
         this.disable();
      } else {
         this.enable();
      }

      if (Raven.currentProfile != null && !(this instanceof Gui)) {
         Raven.currentProfile.getModule().saved = false;
      }
   }

   public void onUpdate() {
   }

   public void guiUpdate() {
   }

   public void guiButtonToggled(ButtonSetting b) {
   }

   public void onSlide(SliderSetting setting) {
   }

   public int getKeycode() {
      return this.keycode;
   }

   public void setBind(int keybind) {
      this.keycode = keybind;
      ModuleRuntime.refresh();
   }

   static {
      for (Module.category cat : Module.category.values()) {
         categoriesString.add(cat.name());
      }
   }

   public enum category {
      combat,
      movement,
      player,
      world,
      network,
      render,
      minigames,
      other,
      client,
      profiles,
      scripts;
   }
}
