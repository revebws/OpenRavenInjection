package keystrokesmod.helper;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.MouseEvent;
import io.github.raveninjection.client.runtime.ClickRateWindow;
import keystrokesmod.Raven;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import org.lwjgl.input.Mouse;

public class MouseHelper {
   private static Minecraft mc = Minecraft.getMinecraft();
   private static final ClickRateWindow a = new ClickRateWindow();
   private static final ClickRateWindow b = new ClickRateWindow();
   public static long LL = 0L;
   public static long LR = 0L;
   private static int cachedWheelDelta = 0;
   private static boolean wheelDeltaCached = false;

   public static void updateWheelCache() {
      cachedWheelDelta = Mouse.getDWheel();
      wheelDeltaCached = true;
   }

   public static boolean isScrollDown(int key) {
      if (!wheelDeltaCached) {
         cachedWheelDelta = Mouse.getDWheel();
         wheelDeltaCached = true;
      }

      if (cachedWheelDelta != 0) {
         if (key == 1069) {
            return cachedWheelDelta > 0;
         }

         if (key == 1070) {
            return cachedWheelDelta < 0;
         }
      }

      return false;
   }

   public static void clearWheelCache() {
      wheelDeltaCached = false;
      cachedWheelDelta = 0;
   }

   @SubscribeEvent
   public void onMouse(MouseEvent e) {
      if (e.buttonstate) {
         if (e.button != 0) {
            if (e.button == 1) {
               aR();
            } else if (e.button == 2
               && ModuleManager.relationships != null
               && ModuleManager.relationships.isEnabled()
               && ModuleManager.relationships.middleClickFriends.isToggled()) {
               EntityLivingBase g = Utils.raytrace(200);
               if (g != null && !AntiBot.isBot(g)) {
                  String n = g.getName();
                  if (Utils.addFriend(n)) {
                     Utils.sendMessage("&7Added &afriend&7: &b" + n);
                  } else if (Utils.removeFriend(n)) {
                     Utils.sendMessage("&7Removed &afriend&7: &b" + n);
                  }
               }
            }
         } else {
            aL();
            boolean debugAttacked = ModuleManager.debug == null || ModuleManager.debug.shouldDebugAttacked();
            if (Raven.DEBUG && debugAttacked && mc.objectMouseOver != null) {
               Entity en = mc.objectMouseOver.entityHit;
               if (en == null || !(en instanceof EntityLivingBase)) {
                  return;
               }

               Utils.printInfo((EntityLivingBase)en);
            }
         }
      }
   }

   public static void aL() {
      a.record(LL = System.currentTimeMillis());
   }

   public static void aR() {
      b.record(LR = System.currentTimeMillis());
   }

   public static int f() {
      return a.count(System.currentTimeMillis());
   }

   public static int i() {
      return b.count(System.currentTimeMillis());
   }
}
