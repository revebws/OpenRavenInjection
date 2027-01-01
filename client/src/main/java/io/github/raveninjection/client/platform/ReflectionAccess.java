package io.github.raveninjection.client.platform;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.MappingResolver;

public final class ReflectionAccess {
   private ReflectionAccess() {
   }

   public static Field findField(Class<?> type, String... names) {
      for (Class<?> owner = type; owner != null; owner = owner.getSuperclass()) {
         for (String name : names) {
            try {
               Field field = owner.getDeclaredField(name);
               field.setAccessible(true);
               return field;
            } catch (NoSuchFieldException exception) {
            }
         }

         Map<String, String> aliases = ReflectionAccess.Symbols.FIELDS.get(owner.getName());
         if (aliases != null) {
            for (String name : names) {
               String mapped = aliases.get(name);
               if (mapped != null) {
                  try {
                     Field field = owner.getDeclaredField(mapped);
                     field.setAccessible(true);
                     return field;
                  } catch (NoSuchFieldException exception2) {
                  }
               }
            }
         }
      }

      throw new IllegalArgumentException("Cannot resolve field on " + type.getName() + ": " + String.join(", ", names));
   }

   public static <T, E> T getPrivateValue(Class<? super E> type, E owner, String... names) {
      try {
         return (T)findField(type, names).get(owner);
      } catch (IllegalAccessException failure) {
         throw new IllegalStateException(failure);
      }
   }

   private static final class FabricFields {
      private static Map<String, Map<String, String>> read() {
         Map<String, Map<String, String>> result = new HashMap<>();
         MappingResolver mappings = FabricLoader.getInstance().getMappingResolver();

         try (InputStream input = ReflectionAccess.class.getResourceAsStream("/META-INF/raveninjection/fields.tsv.gz")) {
            if (input == null) {
               throw new IllegalStateException("Runtime field mappings are missing");
            }

            String line;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(new GZIPInputStream(input), StandardCharsets.UTF_8))) {
               while ((line = reader.readLine()) != null) {
                  String[] parts = line.split("\t");
                  String owner = mappings.mapClassName("intermediary", parts[0].replace('/', '.'));
                  String name = mappings.mapFieldName("intermediary", parts[0].replace('/', '.'), parts[1], parts[2]);
                  Map<String, String> fields = result.computeIfAbsent(owner, ignored -> new HashMap<>());
                  fields.put(parts[3], name);
                  fields.put(parts[4], name);
               }
            }

            return result;
         } catch (IOException failure) {
            throw new IllegalStateException("Cannot load runtime field mappings", failure);
         }
      }
   }

   private static final class Symbols {
      private static final Map<String, Map<String, String>> FIELDS = NativeRuntime.injected()
         ? NativeRuntime.injectedFieldAliases()
         : ReflectionAccess.FabricFields.read();
   }
}
