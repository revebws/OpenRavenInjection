package io.github.raveninjection.client.runtime;

import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.game.TickEvent.ClientTickEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.WorldEvent.Load;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import keystrokesmod.Raven;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.client.Rise;
import keystrokesmod.utility.PacketUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.world.World;
import org.apache.logging.log4j.LogManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.Display;

public final class Lifecycle {
   private static boolean ready;
   private static boolean requestedGui;
   private static World world;
   private static long lastKeyTime = Long.MIN_VALUE;
   private static int lastKey;
   private static boolean lastKeyState;
   private static final boolean TRACE_INPUT = Boolean.getBoolean("raveninjection.traceInput");

   private Lifecycle() {
   }

   public static void ready() {
      ready = true;
      ModuleRuntime.refresh();
      LogManager.getLogger("RavenInjection").info("Native client ready with {} modules", new Object[]{ModuleManager.modules.size()});
   }

   public static boolean initialized() {
      return ready;
   }

   public static void stop() {
      requestedGui = false;
      ready = false;
      world = null;
      lastKeyTime = Long.MIN_VALUE;
      lastKey = 0;
      lastKeyState = false;
   }

   public static void requestGui() {
      requestedGui = true;
   }

   public static void openGui(Minecraft minecraft) {
      if (ready && Display.isActive()) {
         if (Rise.isActive()) {
            ModuleManager.rise.openGui();
         } else {
            minecraft.displayGuiScreen(Raven.clickGui);
            Raven.clickGui.initMain();
         }
      }
   }

   public static void beforeWorldChange(Minecraft mc, World next) {
      if (ready && mc.theWorld != next) {
         GamePackets.invalidate();
         PacketUtils.clearEventSkips();
         if (mc.theWorld != null) {
            NativeEvents.EVENT_BUS.post(new Unload(mc.theWorld));
         }

         world = null;
      }
   }

   public static void worldChanged(Minecraft mc) {
      if (ready && mc.theWorld != world) {
         if (world != null) {
            NativeEvents.EVENT_BUS.post(new Unload(world));
         }

         world = mc.theWorld;
         if (world != null) {
            NativeEvents.EVENT_BUS.post(new Load(world));
         }
      }
   }

   public static void tick(Minecraft mc, Phase phase) {
      if (ready) {
         if (phase == Phase.START) {
            worldChanged(mc);
         }

         NativeEvents.EVENT_BUS.post(new ClientTickEvent(phase));
         if (phase == Phase.END && requestedGui) {
            requestedGui = false;
            openGui(mc);
         }
      }
   }

   public static void keyboard() {
      long time = Keyboard.getEventNanoseconds();
      int key = Keyboard.getEventKey();
      boolean down = Keyboard.getEventKeyState();
      if (time != lastKeyTime || key != lastKey || down != lastKeyState) {
         lastKeyTime = time;
         lastKey = key;
         lastKeyState = down;
         if (TRACE_INPUT && down) {
            Minecraft mc = Minecraft.getMinecraft();
            LogManager.getLogger("RavenInjection")
               .info(
                  "Input key {}: ready={}, focused={}, screen={}",
                  new Object[]{key, ready, Display.isActive(), mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getName()}
               );
         }

         if (ready && !Keyboard.isRepeatEvent() && Display.isActive()) {
            ModuleRuntime.key(Keyboard.getEventKey(), Keyboard.getEventKeyState());
         }
      }
   }
}
