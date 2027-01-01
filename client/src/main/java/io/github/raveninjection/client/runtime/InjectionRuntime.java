package io.github.raveninjection.client.runtime;

import io.github.raveninjection.client.platform.NativeRuntime;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;
import keystrokesmod.Raven;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import org.apache.logging.log4j.LogManager;

public final class InjectionRuntime {
   private static final Map<String, Object> STARTUP = new LinkedHashMap<>();
   private static volatile Callable<?> detachAction;
   private static final AtomicBoolean detaching = new AtomicBoolean();

   private InjectionRuntime() {
   }

   public static void initialize() throws Exception {
      if (!NativeRuntime.injected()) {
         throw new IllegalStateException("The injected runtime has not been configured");
      }

      if (!Lifecycle.initialized()) {
         Minecraft mc = Minecraft.getMinecraft();
         long phase = System.nanoTime();
         STARTUP.put("startupClientResourceManager", String.valueOf(mc.getResourceManager() == null ? null : mc.getResourceManager().getClass().getName()));
         boolean flag = InjectionResources.install();
         STARTUP.put("startupClientResourcesRefreshed", flag);
         STARTUP.put("startupClientResourcePackMs", (System.nanoTime() - phase) / 1000000.0);
         if (!flag) {
            InjectionResources.registerLanguage(mc);
            InjectionResources.registerSounds(mc);
         }

         STARTUP.put("startupClientResourcesMs", (System.nanoTime() - phase) / 1000000.0);
         phase = System.nanoTime();
         GuiKeyBinding.register(mc.gameSettings, new File(mc.mcDataDir, "options.txt"));
         STARTUP.put("startupClientKeysMs", (System.nanoTime() - phase) / 1000000.0);
         ViewRuntime.prepare();
         phase = System.nanoTime();
         ClientBootstrap.request();
         ClientBootstrap.initializeWhenReady();
         STARTUP.put("startupClientBootstrapMs", (System.nanoTime() - phase) / 1000000.0);
         phase = System.nanoTime();
         Lifecycle.worldChanged(mc);
         STARTUP.put("startupClientWorldMs", (System.nanoTime() - phase) / 1000000.0);
      }
   }

   public static Map<String, Object> startupTimings() {
      return Collections.unmodifiableMap(STARTUP);
   }

   public static void configureDetach(Callable<?> action) {
      detachAction = action;
   }

   public static Object detach() throws Exception {
      Callable<?> action = detachAction;
      if (action == null) {
         throw new IllegalStateException("This client has no active injection session");
      } else {
         return action.call();
      }
   }

   public static boolean requestDetach() {
      if (detachAction == null) {
         return false;
      }

      if (!detaching.compareAndSet(false, true)) {
         return true;
      }

      Thread worker = new Thread(() -> {
         try {
            detach();
         } catch (Throwable failure) {
            LogManager.getLogger("RavenInjection").error("Unload failed", failure);
            Minecraft.getMinecraft().addScheduledTask(() -> Utils.sendMessage("&cUnload failed. See the game log."));
         } finally {
            detaching.set(false);
         }
      }, "Raven Injection unload");
      worker.setDaemon(true);
      worker.setContextClassLoader(ClassLoader.getSystemClassLoader().getParent());
      worker.start();
      return true;
   }

   public static List<String> shutdown() {
      return InjectionShutdown.run();
   }

   public static AutoCloseable verifyFrames(int frames, Runnable completed) {
      return InjectionFrameVerification.start(frames, completed);
   }

   public static void startStreamSpoofQa() throws Exception {
      if (StreamSpoofRuntime.available()) {
         Path game = Minecraft.getMinecraft().mcDataDir.toPath().toRealPath();
         Path marker = game.resolve(".raven-injection-qa");
         if (game.toString().contains(File.separator + ".cache" + File.separator) && Files.isRegularFile(marker)) {
            if (new String(Files.readAllBytes(marker), StandardCharsets.UTF_8).equals("raven-injection-qa-v1\n")) {
               ModuleManager.streamSpoof.enable();
               StreamSpoofRuntime.apply();
            }
         }
      }
   }

   public static int moduleCount() {
      return ModuleManager.modules.size();
   }

   public static void openGui() {
      Minecraft mc = Minecraft.getMinecraft();
      mc.displayGuiScreen(Raven.clickGui);
      Raven.clickGui.initMain();
   }
}
