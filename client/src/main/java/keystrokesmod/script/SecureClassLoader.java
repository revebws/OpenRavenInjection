package keystrokesmod.script;

import io.github.raveninjection.client.platform.NativeRuntime;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.security.CodeSource;
import java.security.cert.Certificate;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import keystrokesmod.Raven;

public class SecureClassLoader extends URLClassLoader {
   private static final List<String> WHITELISTED_PACKAGES = Arrays.asList("sun.reflect", "keystrokesmod", "java.lang", "java.util", "java.awt");
   private static final Set<String> BLOCKED_CLASSES = Collections.unmodifiableSet(
      new HashSet<>(
         Arrays.asList(
            "java.lang.Runtime",
            "java.lang.Process",
            "java.lang.ProcessBuilder",
            "java.lang.ProcessHandle",
            "java.lang.System",
            "java.lang.Class",
            "java.lang.ClassLoader",
            "java.lang.Thread",
            "java.lang.ThreadGroup",
            "java.lang.SecurityManager",
            "java.lang.Compiler",
            "java.lang.Package",
            "java.lang.Module",
            "java.awt.Desktop",
            "java.awt.Robot",
            "java.awt.Toolkit"
         )
      )
   );

   public SecureClassLoader(URL[] urls, ClassLoader parent) {
      super(urls, parent);
   }

   @Override
   protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
      boolean bridge = NativeRuntime.injected() && name.equals("io.github.raveninjection.hook.LinkBridge");
      if (!bridge && !this.isClassSafe(NativeRuntime.scriptPolicyName(name))) {
         throw new ClassNotFoundException("Unsafe class detected: " + name);
      } else {
         return super.loadClass(name, resolve);
      }
   }

   @Override
   protected Class<?> findClass(String name) throws ClassNotFoundException {
      if (!NativeRuntime.injected()) {
         return super.findClass(name);
      }

      URL resource = this.findResource(name.replace('.', '/') + ".class");
      if (resource == null) {
         throw new ClassNotFoundException(name);
      }

      try (
         InputStream input = resource.openStream();
         ByteArrayOutputStream output = new ByteArrayOutputStream();
      ) {
         byte[] buffer = new byte[8192];

         int length;
         while ((length = input.read(buffer)) >= 0) {
            output.write(buffer, 0, length);
         }

         byte[] bytes = NativeRuntime.scriptClass(output.toByteArray());
         return this.defineClass(name, bytes, 0, bytes.length, new CodeSource(this.getURLs()[0], (Certificate[])null));
      } catch (IOException failure) {
         throw new ClassNotFoundException(name, failure);
      }
   }

   private boolean isClassSafe(String name) {
      boolean hasAllowedSuffix = name.endsWith("Exception") || name.endsWith("Throwable");
      boolean isAllowedImport = Raven.scriptManager
         .imports
         .stream()
         .anyMatch(prefix -> name.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT)));
      boolean isScriptClass = name.startsWith("sc_") && !name.contains(".");
      boolean isWhitelistedPackage = WHITELISTED_PACKAGES.stream().anyMatch(name::startsWith);
      return this.matchesClassOrNested(name, BLOCKED_CLASSES) ? false : hasAllowedSuffix || isAllowedImport || isScriptClass || isWhitelistedPackage;
   }

   private boolean matchesClassOrNested(String name, Set<String> classes) {
      for (String allowed : classes) {
         if (name.equals(allowed) || name.startsWith(allowed + "$")) {
            return true;
         }
      }

      return false;
   }
}
