package io.github.raveninjection.client.platform;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.MappingResolver;

public final class NativeSymbols {
   private static final ClassValue<String> NAMES = new ClassValue<String>() {
      protected String computeValue(Class<?> type) {
         if (NativeRuntime.injected()) {
            return NativeSymbols.Names.CLASSES.getOrDefault(type.getName(), type.getName());
         } else {
            return !type.getName().startsWith("net.minecraft.") ? type.getName() : NativeSymbols.Names.CLASSES.getOrDefault(type.getName(), type.getName());
         }
      }
   };
   private static final ClassValue<String> SIMPLE = new ClassValue<String>() {
      protected String computeValue(Class<?> type) {
         String named = NativeSymbols.NAMES.get(type);
         if (named.equals(type.getName()) && !type.getName().startsWith("net.minecraft.")) {
            return type.getSimpleName();
         }

         int last = Math.max(named.lastIndexOf(46), named.lastIndexOf(36));
         return named.substring(last + 1);
      }
   };

   private NativeSymbols() {
   }

   public static String simpleName(Class<?> type) {
      return SIMPLE.get(type);
   }

   public static String className(Class<?> type) {
      return NAMES.get(type);
   }

   private static final class FabricNames {
      private static Map<String, String> load() {
         Map<String, String> names = new HashMap<>();
         MappingResolver mappings = FabricLoader.getInstance().getMappingResolver();

         try (InputStream stream = NativeSymbols.class.getResourceAsStream("/META-INF/raveninjection/classes.tsv.gz")) {
            if (stream == null) {
               throw new IllegalStateException("Runtime class aliases are missing");
            }

            String line;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(new GZIPInputStream(stream), StandardCharsets.UTF_8))) {
               while ((line = reader.readLine()) != null) {
                  int tab = line.indexOf(9);
                  String named = line.substring(0, tab).replace('/', '.');
                  String runtime = mappings.mapClassName("intermediary", line.substring(tab + 1).replace('/', '.'));
                  names.put(runtime, named);
               }
            }

            return names;
         } catch (IOException failure) {
            throw new IllegalStateException("Cannot load class aliases", failure);
         }
      }
   }

   private static final class Names {
      private static final Map<String, String> CLASSES = NativeRuntime.injected() ? NativeRuntime.injectedClassAliases() : NativeSymbols.FabricNames.load();
   }
}
