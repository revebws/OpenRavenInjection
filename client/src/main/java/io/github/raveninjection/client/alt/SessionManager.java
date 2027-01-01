package io.github.raveninjection.client.alt;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Session;

public final class SessionManager {
   private static volatile Session launchSession;

   private SessionManager() {
   }

   public static void captureLaunchSession() {
      if (launchSession == null) {
         Minecraft mc = Minecraft.getMinecraft();
         if (mc != null) {
            Session current = mc.getSession();
            if (current != null) {
               launchSession = current;
            }
         }
      }
   }

   public static Session get() {
      Minecraft mc = Minecraft.getMinecraft();
      return mc == null ? null : mc.getSession();
   }

   public static Session getLaunchSession() {
      return launchSession;
   }

   public static boolean isUsingLaunchSession() {
      return sameSession(get(), launchSession);
   }

   public static boolean restoreLaunchSession() {
      if (launchSession == null) {
         return false;
      }

      set(launchSession);
      return true;
   }

   public static void set(Session session) {
      if (session == null) {
         throw new IllegalArgumentException("Session cannot be null");
      }

      Minecraft mc = Minecraft.getMinecraft();

      for (Class<?> owner = mc.getClass(); owner != null; owner = owner.getSuperclass()) {
         for (Field field : owner.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) && field.getType() == Session.class) {
               try {
                  field.setAccessible(true);
                  field.set(mc, session);
                  return;
               } catch (ReflectiveOperationException | RuntimeException failure) {
                  throw new IllegalStateException("Could not switch the game session", failure);
               }
            }
         }
      }

      throw new IllegalStateException("The game session field was not found");
   }

   private static boolean sameSession(Session left, Session right) {
      if (left == right) {
         return true;
      } else {
         return left != null && right != null
            ? Objects.equals(left.getUsername(), right.getUsername())
               && Objects.equals(normalize(left.getPlayerID()), normalize(right.getPlayerID()))
               && Objects.equals(left.getToken(), right.getToken())
               && Objects.equals(left.getSessionType(), right.getSessionType())
            : false;
      }
   }

   private static String normalize(String id) {
      return id == null ? null : id.replace("-", "");
   }
}
