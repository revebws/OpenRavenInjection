package io.github.raveninjection.agent.weave;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;

public final class WeaveContext {
   public static volatile WeaveContext current;
   public final ClassLoader game;
   public final Map<String, byte[]> classes = new HashMap<>();
   public final Map<String, byte[]> resources = new HashMap<>();
   public Function<String, byte[]> classSource;
   public volatile BiConsumer<String, byte[]> reads;

   public WeaveContext(ClassLoader classLoader) {
      this.game = classLoader;
   }

   public byte[] bytecode(String text) {
      byte[] byteValues = this.classes.get(text);
      if (byteValues == null && this.classSource != null) {
         byteValues = this.classSource.apply(text);
         if (byteValues != null) {
            this.classes.put(text, byteValues);
         }
      }

      BiConsumer reads2 = this.reads;
      if (reads2 != null) {
         reads2.accept("class:" + text, byteValues);
      }

      return byteValues;
   }

   InputStream resource(String text) {
      BiConsumer reads2 = this.reads;
      byte[] byteValues = this.resources.get(text);
      if (byteValues != null) {
         if (reads2 != null) {
            reads2.accept("resource:" + text, byteValues);
         }

         return new ByteArrayInputStream(byteValues);
      } else {
         String text2 = text.endsWith(".class") ? text.substring(0, text.length() - 6) : null;
         if (text2 != null) {
            byteValues = this.bytecode(text2);
            if (byteValues != null) {
               return new ByteArrayInputStream(byteValues);
            }
         }

         InputStream resourceAsStream = WeaveContext.class.getClassLoader().getResourceAsStream(text);
         if (resourceAsStream == null) {
            resourceAsStream = this.game.getResourceAsStream(text);
         }

         if (reads2 == null) {
            return resourceAsStream;
         }

         try {
            byteValues = resourceAsStream == null ? null : readAll(resourceAsStream);
         } catch (IOException exception) {
            throw new UncheckedIOException(exception);
         }

         reads2.accept("resource:" + text, byteValues);
         return byteValues == null ? null : new ByteArrayInputStream(byteValues);
      }
   }

   public byte[] readResource(String text) throws IOException {
      try (InputStream inputStream = this.resource(text)) {
         return inputStream == null ? null : readAll(inputStream);
      }
   }

   private static byte[] readAll(InputStream inputStream) throws IOException {
      try (InputStream inputStream2 = inputStream) {
         ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
         byte[] byteValues = new byte[8192];

         int index;
         while ((index = inputStream2.read(byteValues)) >= 0) {
            byteArrayOutputStream.write(byteValues, 0, index);
         }

         return byteArrayOutputStream.toByteArray();
      }
   }
}
