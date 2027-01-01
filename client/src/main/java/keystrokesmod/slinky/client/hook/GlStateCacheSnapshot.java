package keystrokesmod.slinky.client.hook;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.client.renderer.GlStateManager;

public final class GlStateCacheSnapshot {
   private static volatile GlStateCacheSnapshot.Slot[] layout;
   private final GlStateCacheSnapshot.Slot[] fields;
   private final long[] values;

   private GlStateCacheSnapshot(GlStateCacheSnapshot.Slot[] slots) throws IllegalAccessException {
      this.fields = slots;
      this.values = new long[slots.length];

      for (int i = 0; i < slots.length; i++) {
         this.values[i] = slots[i].read();
      }
   }

   public static GlStateCacheSnapshot capture() {
      GlStateCacheSnapshot.Slot[] fields = layout;
      if (fields == null) {
         layout = fields = discover();
      }

      try {
         return new GlStateCacheSnapshot(fields);
      } catch (ReflectiveOperationException exception) {
         throw new IllegalStateException("Cannot snapshot Minecraft's GL state cache", exception);
      }
   }

   private static GlStateCacheSnapshot.Slot[] discover() {
      List<GlStateCacheSnapshot.Slot> found = new ArrayList<>();
      Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<>());

      try {
         for (Field field : GlStateManager.class.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers())) {
               field.setAccessible(true);
               if (field.getType().isPrimitive()) {
                  if (!Modifier.isFinal(field.getModifiers())) {
                     found.add(new GlStateCacheSnapshot.Slot(field, null));
                  }
               } else {
                  captureObject(field.get(null), visited, found);
               }
            }
         }
      } catch (ReflectiveOperationException exception) {
         throw new IllegalStateException("Cannot snapshot Minecraft's GL state cache", exception);
      }

      if (found.isEmpty()) {
         throw new IllegalStateException("Minecraft's GL cache layout is unsupported");
      } else {
         return found.toArray(new GlStateCacheSnapshot.Slot[0]);
      }
   }

   private static void captureObject(Object object, Set<Object> set, List<GlStateCacheSnapshot.Slot> list) throws IllegalAccessException {
      if (object != null && set.add(object)) {
         Class type = object.getClass();
         if (!type.isArray()) {
            if (type.getName().startsWith(GlStateManager.class.getName() + "$")) {
               for (Field field : type.getDeclaredFields()) {
                  if (!Modifier.isStatic(field.getModifiers())) {
                     field.setAccessible(true);
                     if (field.getType().isPrimitive()) {
                        if (!Modifier.isFinal(field.getModifiers())) {
                           list.add(new GlStateCacheSnapshot.Slot(field, object));
                        }
                     } else {
                        captureObject(field.get(object), set, list);
                     }
                  }
               }
            }
         } else if (!type.getComponentType().isPrimitive()) {
            for (int i = 0; i < Array.getLength(object); i++) {
               captureObject(Array.get(object, i), set, list);
            }
         }
      }
   }

   public int valueCount() {
      return this.values.length;
   }

   public void restore() {
      try {
         for (int exception = 0; exception < this.fields.length; exception++) {
            this.fields[exception].restore(this.values[exception]);
         }
      } catch (IllegalAccessException exception) {
         throw new IllegalStateException("Cannot restore Minecraft's GL state cache", exception);
      }
   }

   private static final class Slot {
      final Field field;
      final Object owner;
      final Class<?> type;

      Slot(Field field, Object object) {
         this.field = field;
         this.owner = object;
         this.type = field.getType();
      }

      long read() throws IllegalAccessException {
         if (this.type == boolean.class) {
            return this.field.getBoolean(this.owner) ? 1L : 0L;
         } else if (this.type == float.class) {
            return Float.floatToRawIntBits(this.field.getFloat(this.owner));
         } else {
            return this.type == double.class ? Double.doubleToRawLongBits(this.field.getDouble(this.owner)) : this.field.getLong(this.owner);
         }
      }

      void restore(long time) throws IllegalAccessException {
         if (this.type == boolean.class) {
            this.field.setBoolean(this.owner, time != 0L);
         } else if (this.type == float.class) {
            this.field.setFloat(this.owner, Float.intBitsToFloat((int)time));
         } else if (this.type == double.class) {
            this.field.setDouble(this.owner, Double.longBitsToDouble(time));
         } else if (this.type == int.class) {
            this.field.setInt(this.owner, (int)time);
         } else if (this.type == long.class) {
            this.field.setLong(this.owner, time);
         } else if (this.type == byte.class) {
            this.field.setByte(this.owner, (byte)time);
         } else if (this.type == short.class) {
            this.field.setShort(this.owner, (short)time);
         } else if (this.type == char.class) {
            this.field.setChar(this.owner, (char)time);
         }
      }
   }
}
