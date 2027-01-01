package keystrokesmod;

import io.github.raveninjection.client.alt.AltMenuButton;
import io.github.raveninjection.client.command.ClientCommands;
import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import io.github.raveninjection.client.event.game.TickEvent;
import io.github.raveninjection.client.runtime.InputCompatibilityDiagnostics;
import io.github.raveninjection.client.runtime.ModuleRuntime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import keystrokesmod.clickgui.ClickGui;
import keystrokesmod.command.CommandManager;
import keystrokesmod.event.PostProfileLoadEvent;
import keystrokesmod.event.PostSetSliderEvent;
import keystrokesmod.helper.DebugHelper;
import keystrokesmod.helper.MouseHelper;
import keystrokesmod.helper.PingHelper;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.keystroke.KeyStrokeCommand;
import keystrokesmod.keystroke.KeyStrokeConfigGui;
import keystrokesmod.keystroke.KeyStrokeRenderer;
import keystrokesmod.lag.handler.UnifiedLagHandler;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.script.ScriptDefaults;
import keystrokesmod.script.ScriptManager;
import keystrokesmod.script.model.Entity;
import keystrokesmod.script.model.NetworkPlayer;
import keystrokesmod.utility.BlockHighlightSharedHandler;
import keystrokesmod.utility.FrozenEntitySync;
import keystrokesmod.utility.ModuleUtils;
import keystrokesmod.utility.PacketsHandler;
import keystrokesmod.utility.PlayerRelationsManager;
import keystrokesmod.utility.ReflectionUtils;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.astralis.HypixelServerContext;
import keystrokesmod.utility.profile.Profile;
import keystrokesmod.utility.profile.ProfileManager;
import net.minecraft.client.Minecraft;

public class Raven {
   public static boolean DEBUG = false;
   public static final String NAME = "RavenInjection";
   public static final String VERSION = "1.2.15+build.17.rev.10";
   public static final String BUILD = "261231-6";
   public static Minecraft mc = Minecraft.getMinecraft();
   private static KeyStrokeRenderer keyStrokeRenderer;
   private static boolean isKeyStrokeConfigGuiToggled;
   private static final ScheduledExecutorService scheduledExecutor = Executors.newScheduledThreadPool(2);
   private static final ExecutorService cachedExecutor = Executors.newCachedThreadPool();
   private static final List<Thread> shutdownHooks = new ArrayList<>();
   public static ModuleManager moduleManager;
   public static ClickGui clickGui;
   public static ProfileManager profileManager;
   public static ScriptManager scriptManager;
   public static CommandManager commandManager;
   public static PlayerRelationsManager playerRelationsManager;
   public static Profile currentProfile;
   public static PacketsHandler packetsHandler;
   public static UnifiedLagHandler lagHandler;
   private static boolean firstLoad;

   public Raven() {
      moduleManager = new ModuleManager();
   }

   public void init() {
      for (Thread hook : new Thread[]{new Thread(scheduledExecutor::shutdown), new Thread(cachedExecutor::shutdown)}) {
         Runtime.getRuntime().addShutdownHook(hook);
         shutdownHooks.add(hook);
      }

      ClientCommands.instance.registerCommand(new KeyStrokeCommand());
      NativeEvents.EVENT_BUS.register(this);
      NativeEvents.EVENT_BUS.register(new DebugHelper());
      NativeEvents.EVENT_BUS.register(new MouseHelper());
      NativeEvents.EVENT_BUS.register(RotationHelper.get());
      NativeEvents.EVENT_BUS.register(new KeyStrokeRenderer());
      NativeEvents.EVENT_BUS.register(new PingHelper());
      NativeEvents.EVENT_BUS.register(packetsHandler = new PacketsHandler());
      NativeEvents.EVENT_BUS.register(HypixelServerContext.INSTANCE);
      NativeEvents.EVENT_BUS.register(new ModuleUtils());
      NativeEvents.EVENT_BUS.register(lagHandler = new UnifiedLagHandler());
      NativeEvents.EVENT_BUS.register(new AltMenuButton());
      ReflectionUtils.setupFields();
      playerRelationsManager = new PlayerRelationsManager();
      playerRelationsManager.load();
      moduleManager.register();
      NativeEvents.EVENT_BUS.register(new BlockHighlightSharedHandler());
      scriptManager = new ScriptManager();
      keyStrokeRenderer = new KeyStrokeRenderer();
      clickGui = new ClickGui();
      profileManager = new ProfileManager();
      ScriptDefaults.reloadModules();
      scriptManager.loadScripts();
      profileManager.loadProfiles(true);
      ReflectionUtils.setKeyBindings();
      commandManager = new CommandManager();
   }

   @SubscribeEvent
   public void onTick(TickEvent.ClientTickEvent e) {
      if (e.phase == TickEvent.Phase.START) {
         MouseHelper.clearWheelCache();
      } else {
         if (Utils.nullCheck()) {
            if (mc.thePlayer.ticksExisted % 6000 == 0) {
               Entity.clearCache();
               NetworkPlayer.clearCache();
            }

            if (ReflectionUtils.ERROR) {
               Utils.sendMessage("&cRavenInjection could not initialize input fields.");
               ReflectionUtils.ERROR = false;
            }

            MouseHelper.updateWheelCache();
            ModuleRuntime.tick();
            if (mc.currentScreen instanceof ClickGui) {
               if (this.applyKillAuraRangeConstraints()) {
                  clickGui.onSliderChange();
               }

               if (mc.thePlayer.getHealth() <= 0.0F) {
                  mc.displayGuiScreen(null);
               }
            }
         }

         if (isKeyStrokeConfigGuiToggled) {
            isKeyStrokeConfigGuiToggled = false;
            mc.displayGuiScreen(new KeyStrokeConfigGui());
         }
      }
   }

   @SubscribeEvent
   public void onPostProfileLoad(PostProfileLoadEvent e) {
      this.applyKillAuraRangeConstraints();
      clickGui.onSliderChange();
      InputCompatibilityDiagnostics.profileLoaded();
   }

   @SubscribeEvent
   public void onPostSetSlider(PostSetSliderEvent e) {
      this.applyKillAuraRangeConstraints();
      clickGui.onSliderChange();
   }

   @SubscribeEvent
   public void onEntityJoinWorld(EntityJoinWorldEvent e) {
      if (e.entity == mc.thePlayer) {
         if (!firstLoad) {
            firstLoad = true;
            scriptManager.loadScripts();
            profileManager.loadProfiles(false);
         }

         Entity.clearCache();
         NetworkPlayer.clearCache();
         FrozenEntitySync.get().clearAll();
         if (DebugHelper.BACKGROUND) {
            Utils.sendMessage("&enew world&7, clearing script caches. (&dEntity&7, &dNetworkPlayer&7)");
         }
      }
   }

   public static void shutdown() {
      scheduledExecutor.shutdownNow();
      cachedExecutor.shutdownNow();

      for (Thread hook : shutdownHooks) {
         try {
            Runtime.getRuntime().removeShutdownHook(hook);
         } catch (IllegalStateException exception) {
         }
      }

      shutdownHooks.clear();
   }

   public static ModuleManager getModuleManager() {
      return moduleManager;
   }

   public static ScheduledExecutorService getScheduledExecutor() {
      return scheduledExecutor;
   }

   public static ExecutorService getCachedExecutor() {
      return cachedExecutor;
   }

   public static KeyStrokeRenderer getKeyStrokeRenderer() {
      return keyStrokeRenderer;
   }

   public static void toggleKeyStrokeConfigGui() {
      isKeyStrokeConfigGuiToggled = true;
   }

   public static void handleFrozenKeybinds() {
      if (Utils.nullCheck()) {
         MouseHelper.updateWheelCache();
         if (mc.currentScreen == null) {
            for (Module module : getModuleManager().getModules()) {
               if (module.canBeEnabled()) {
                  module.onKeyBind();
               }
            }

            for (Module module : scriptManager.scripts.values()) {
               module.onKeyBind();
            }
         } else if (mc.currentScreen instanceof ClickGui) {
            for (Module module : getModuleManager().getModules()) {
               module.guiUpdate();
               module.syncKeyBindState();
            }

            for (Module module : scriptManager.scripts.values()) {
               module.syncKeyBindState();
            }
         } else {
            for (Module module : getModuleManager().getModules()) {
               module.syncKeyBindState();
            }

            for (Module module : scriptManager.scripts.values()) {
               module.syncKeyBindState();
            }
         }

         if (isKeyStrokeConfigGuiToggled) {
            isKeyStrokeConfigGuiToggled = false;
            mc.displayGuiScreen(new KeyStrokeConfigGui());
         }
      }
   }

   private boolean applyKillAuraRangeConstraints() {
      if (ModuleManager.killAura == null) {
         return false;
      }

      SliderSetting attackRange = ModuleManager.killAura.getAttackRangeSetting();
      SliderSetting swingRange = ModuleManager.killAura.getSwingRangeSetting();
      SliderSetting aimRange = ModuleManager.killAura.getAimRangeSetting();
      if (attackRange != null && swingRange != null && aimRange != null) {
         boolean changed = false;
         double attack = attackRange.getInput();
         double swing = swingRange.getInput();
         double aim = aimRange.getInput();
         if (swing < attack) {
            swingRange.setValue(attack);
            swing = swingRange.getInput();
            changed = true;
         }

         if (aim < swing) {
            aimRange.setValue(swing);
            changed = true;
         }

         return changed;
      } else {
         return false;
      }
   }
}
