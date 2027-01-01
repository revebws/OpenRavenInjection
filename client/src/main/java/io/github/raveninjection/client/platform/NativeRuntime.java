package io.github.raveninjection.client.platform;

import java.io.File;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

public final class NativeRuntime {
   private static volatile Map<String, String> injectedClasses;
   private static volatile Map<String, Map<String, String>> injectedFields;
   private static JavaCompiler injectedCompiler;
   private static UnaryOperator<byte[]> scriptMapper;
   private static List<String> scriptOptions;
   private static volatile String scriptClasspath;
   private static Supplier<String> scriptCacheContext;
   private static BiFunction<byte[], String[], byte[]> scriptCacheRenamer;
   private static Supplier<String> scriptDependencyContext;
   private static Function<byte[], String> scriptAbi;
   private static Consumer<byte[]> scriptHierarchy;

   private NativeRuntime() {
   }

   public static void configureInjection(Map<String, String> classes, Map<String, Map<String, String>> fields) {
      if (classes != null && fields != null) {
         injectedFields = fields;
         injectedClasses = classes;
      } else {
         throw new IllegalArgumentException("Injection mappings are required");
      }
   }

   public static boolean injected() {
      return injectedClasses != null;
   }

   public static Map<String, String> injectedClassAliases() {
      return injectedClasses;
   }

   public static Map<String, Map<String, String>> injectedFieldAliases() {
      return injectedFields;
   }

   public static boolean development() {
      return !injected() && NativeRuntime.FabricState.development();
   }

   public static boolean modLoaded(String id) {
      if (!injected()) {
         return NativeRuntime.FabricState.modLoaded(id);
      }

      try {
         Class<?> api = Class.forName("net.fabricmc.loader.api.FabricLoader", false, classLoader());
         Object loader = api.getMethod("getInstance").invoke(null);
         return (Boolean)api.getMethod("isModLoaded", String.class).invoke(loader, id);
      } catch (ClassNotFoundException unavailable) {
         return false;
      } catch (ReflectiveOperationException failure) {
         throw new IllegalStateException("Could not inspect optional mod " + id, failure);
      }
   }

   public static ClassLoader classLoader() {
      return NativeRuntime.class.getClassLoader();
   }

   public static String pathOf(Class<?> type) {
      try {
         return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
      } catch (URISyntaxException failure) {
         throw new IllegalStateException(failure);
      }
   }

   public static String compilerClasspath() {
      if (scriptClasspath != null) {
         return scriptClasspath;
      }

      String separator = File.pathSeparator;
      return System.getProperty("java.class.path") + separator + pathOf(NativeRuntime.class) + separator + pathOf(Minecraft.class);
   }

   public static void configureScriptSupport(JavaCompiler compiler, String classpath, UnaryOperator<byte[]> mapper, List<String> options) {
      if (compiler != null && classpath != null && mapper != null && options != null) {
         injectedCompiler = compiler;
         scriptMapper = mapper;
         scriptOptions = List.copyOf(options);
         scriptClasspath = classpath;
      } else {
         throw new IllegalArgumentException("Script runtime configuration is incomplete");
      }
   }

   public static JavaCompiler javaCompiler() {
      return scriptClasspath == null ? ToolProvider.getSystemJavaCompiler() : injectedCompiler;
   }

   public static List<String> compilerOptions() {
      return scriptClasspath == null ? Collections.singletonList("-XDuseUnsharedTable") : scriptOptions;
   }

   public static byte[] scriptClass(byte[] bytes) {
      return scriptClasspath == null ? bytes : scriptMapper.apply(bytes);
   }

   public static void configureScriptCache(Supplier<String> context, BiFunction<byte[], String[], byte[]> renamer) {
      scriptCacheRenamer = renamer;
      scriptCacheContext = context;
   }

   public static String scriptCacheContext() {
      return scriptCacheContext == null ? null : scriptCacheContext.get();
   }

   public static void configureScriptDependencies(Supplier<String> supplier, Function<byte[], String> function) {
      scriptDependencyContext = supplier;
      scriptAbi = function;
   }

   public static String scriptDependencyContext() {
      return scriptDependencyContext != null && scriptAbi != null ? scriptDependencyContext.get() : null;
   }

   public static String scriptAbi(byte[] bytes) {
      return scriptAbi == null ? null : scriptAbi.apply(bytes);
   }

   public static byte[] renameCachedScript(byte[] bytes, String[] names) {
      return scriptCacheRenamer.apply(bytes, names);
   }

   public static void configureScriptHierarchy(Consumer<byte[]> register) {
      scriptHierarchy = register;
   }

   public static void registerScriptHierarchy(byte[] bytes) {
      if (scriptHierarchy != null) {
         scriptHierarchy.accept(bytes);
      }
   }

   public static String scriptPolicyName(String name) {
      return injected() ? injectedClasses.getOrDefault(name, name) : name;
   }

   private static final class FabricState {
      private static boolean development() {
         return FabricLoader.getInstance().isDevelopmentEnvironment();
      }

      private static boolean modLoaded(String id) {
         return FabricLoader.getInstance().isModLoaded(id);
      }
   }
}
