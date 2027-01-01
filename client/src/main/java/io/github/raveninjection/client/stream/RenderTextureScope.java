package io.github.raveninjection.client.stream;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;

final class RenderTextureScope {
   private final Object target;
   private final RenderSnapshot original;
   private final RenderSnapshot replacement;
   private final int[] pixels;
   private final int[] saved;
   private final Field[] pixelReferences;
   private boolean active;

   RenderTextureScope(Object target, Object replacement, Class<?> type, int[] pixels) {
      this.target = target;
      this.original = new RenderSnapshot(target, type);
      this.replacement = new RenderSnapshot(replacement, type);
      this.pixels = pixels;
      this.saved = new int[pixels.length];
      ArrayList arrayList = new ArrayList();

      try {
         for (Class type2 = type; type2 != null && type2 != Object.class; type2 = type2.getSuperclass()) {
            for (Field field : type2.getDeclaredFields()) {
               if (field.getType() == int[].class && !Modifier.isStatic(field.getModifiers()) && !Modifier.isFinal(field.getModifiers())) {
                  field.setAccessible(true);
                  if (field.get(target) == pixels) {
                     arrayList.add(field);
                  }
               }
            }
         }
      } catch (IllegalAccessException exception) {
         throw new IllegalStateException("Cannot preserve the texture pixel buffer", exception);
      }

      this.pixelReferences = (Field[])arrayList.toArray(new Field[0]);
   }

   void enter() throws IllegalAccessException {
      if (this.active) {
         throw new IllegalStateException("A private texture replacement is already active");
      }

      this.original.save();
      this.replacement.save();
      System.arraycopy(this.pixels, 0, this.saved, 0, this.pixels.length);
      this.active = true;
      this.replacement.restoreTo(this.target);

      for (Field field : this.pixelReferences) {
         field.set(this.target, this.pixels);
      }
   }

   void restore() throws IllegalAccessException {
      if (this.active) {
         try {
            this.original.restore();
         } finally {
            System.arraycopy(this.saved, 0, this.pixels, 0, this.pixels.length);
            this.active = false;
         }
      }
   }
}
