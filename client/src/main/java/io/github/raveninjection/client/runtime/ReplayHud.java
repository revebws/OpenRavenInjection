package io.github.raveninjection.client.runtime;

import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

public final class ReplayHud {
   private static final String AETHERIS_SCREEN = "dev.aetheris.mc189.gui.ReplayScreen";
   private static final String AETHERIS_REPLAY = "dev.aetheris.mc189.replay.Replay";
   private static Class<?> screenType;
   private static Method inGame;

   private ReplayHud() {
   }

   public static boolean blocksHud(GuiScreen guiScreen) {
      return guiScreen != null && !showsHud(guiScreen);
   }

   static boolean showsHud(GuiScreen guiScreen) {
      Class type = guiScreen.getClass();
      if ("dev.aetheris.mc189.gui.ReplayScreen".equals(type.getName()) && !Minecraft.getMinecraft().gameSettings.hideGUI) {
         if (screenType != type) {
            screenType = type;
            inGame = null;

            try {
               inGame = Class.forName("dev.aetheris.mc189.replay.Replay", false, type.getClassLoader()).getMethod("inGame");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            }
         }

         if (inGame == null) {
            return false;
         }

         try {
            return Boolean.TRUE.equals(inGame.invoke(null));
         } catch (ReflectiveOperationException | LinkageError | RuntimeException exception2) {
            inGame = null;
            return false;
         }
      } else {
         return false;
      }
   }
}
