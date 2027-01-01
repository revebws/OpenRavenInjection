package io.github.raveninjection.bootstrap;

import java.io.IOException;
import java.lang.instrument.Instrumentation;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

public final class IsolatedEntry {
   private static final List<ClassLoader> sessions = new ArrayList<>();

   private IsolatedEntry() {
   }

   public static void premain(String text, Instrumentation instrumentation) throws Exception {
      agentmain(text, instrumentation);
   }

   public static synchronized void agentmain(String text, Instrumentation instrumentation) throws Exception {
      String text2 = null;

      for (String text3 : Files.readAllLines(Paths.get(text), StandardCharsets.UTF_8)) {
         if (text3.startsWith("agent=")) {
            text2 = text3.substring(6);
         }
      }

      if (text2 == null) {
         throw new IllegalArgumentException("The current agent payload was not specified");
      }

      ClassLoader classLoader;
      try {
         classLoader = (ClassLoader)ClassLoader.class.getMethod("getPlatformClassLoader").invoke(null);
      } catch (NoSuchMethodException exception) {
         classLoader = ClassLoader.getSystemClassLoader().getParent();
      }

      IsolatedEntry.SessionLoader sessionLoader = new IsolatedEntry.SessionLoader(new URL[]{Paths.get(text2).toUri().toURL()}, classLoader);
      synchronized (sessions) {
         sessions.add(sessionLoader);
      }

      Thread thread = Thread.currentThread();
      ClassLoader contextClassLoader = thread.getContextClassLoader();

      try {
         thread.setContextClassLoader(sessionLoader);
         Class type = sessionLoader.loadClass("io.github.raveninjection.agent.RavenAgent");
         type.getMethod("configureRelease", Runnable.class).invoke(null, (Runnable)() -> release(sessionLoader));
         type.getMethod("agentmain", String.class, Instrumentation.class).invoke(null, text, instrumentation);
         if (!Boolean.TRUE.equals(type.getMethod("resident").invoke(null))) {
            release(sessionLoader);
         }
      } catch (Throwable exception2) {
         release(sessionLoader);
         throw exception2;
      } finally {
         thread.setContextClassLoader(contextClassLoader);
      }
   }

   private static void release(IsolatedEntry.SessionLoader sessionLoader) {
      synchronized (sessions) {
         sessions.remove(sessionLoader);
      }

      try {
         sessionLoader.close();
      } catch (IOException exception) {
         throw new IllegalStateException("Could not close the injection session", exception);
      }
   }

   private static final class SessionLoader extends URLClassLoader {
      SessionLoader(URL[] urls, ClassLoader classLoader) {
         super(urls, classLoader);
      }

      @Override
      protected Class<?> loadClass(String text, boolean flag) throws ClassNotFoundException {
         synchronized (this.getClassLoadingLock(text)) {
            Class loadedClass = this.findLoadedClass(text);
            if (loadedClass == null
               && (
                  text.startsWith("org.spongepowered.")
                     || text.startsWith("com.llamalad7.")
                     || text.startsWith("io.github.raveninjection.agent.")
                     || text.startsWith("io.github.raveninjection.asm.")
                     || text.startsWith("com.google.gson.")
               )) {
               try {
                  loadedClass = this.findClass(text);
               } catch (ClassNotFoundException exception) {
               }
            }

            if (loadedClass == null) {
               loadedClass = super.loadClass(text, false);
            }

            if (flag) {
               this.resolveClass(loadedClass);
            }

            return loadedClass;
         }
      }
   }
}
