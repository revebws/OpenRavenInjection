package io.github.raveninjection.client.stream;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.Buffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.IdentityHashMap;

final class RenderSnapshot {
   private final Object target;
   private final Field[] fields;
   private final long[] values;
   private final Object[] references;
   private final char[] kinds;

   RenderSnapshot(Object target, Class<?> type) {
      this.target = target;
      ArrayList<Field> selected = new ArrayList<>();

      for (Class<?> owner = type; owner != null && owner != Object.class; owner = owner.getSuperclass()) {
         for (Field field : owner.getDeclaredFields()) {
            int flags = field.getModifiers();
            if (!Modifier.isFinal(flags) && Modifier.isStatic(flags) == (target == null)) {
               field.setAccessible(true);
               selected.add(field);
            }
         }
      }

      this.fields = selected.toArray(new Field[0]);
      this.kinds = new char[this.fields.length];
      this.values = new long[this.fields.length];
      this.references = new Object[this.fields.length];

      for (int index = 0; index < this.fields.length; index++) {
         Class<?> value = this.fields[index].getType();
         this.kinds[index] = (char)(value == boolean.class
            ? 90
            : (
               value == byte.class
                  ? 66
                  : (
                     value == char.class
                        ? 67
                        : (
                           value == short.class
                              ? 83
                              : (value == int.class ? 73 : (value == long.class ? 74 : (value == float.class ? 70 : (value == double.class ? 68 : 76))))
                        )
                  )
            ));
      }
   }

   void save() throws IllegalAccessException {
      for (int index = 0; index < this.fields.length; index++) {
         Field field = this.fields[index];
         switch (this.kinds[index]) {
            case 'D':
               this.values[index] = Double.doubleToRawLongBits(field.getDouble(this.target));
               break;
            case 'F':
               this.values[index] = Float.floatToRawIntBits(field.getFloat(this.target));
               break;
            case 'L':
               this.references[index] = field.get(this.target);
               break;
            case 'Z':
               this.values[index] = field.getBoolean(this.target) ? 1L : 0L;
               break;
            default:
               this.values[index] = field.getLong(this.target);
         }
      }
   }

   void restore() throws IllegalAccessException {
      this.restoreTo(this.target);
   }

   void restoreTo(Object target) throws IllegalAccessException {
      for (int index = 0; index < this.fields.length; index++) {
         Field field = this.fields[index];
         long value = this.values[index];
         switch (this.kinds[index]) {
            case 'B':
               field.setByte(target, (byte)value);
               break;
            case 'C':
               field.setChar(target, (char)value);
               break;
            case 'D':
               field.setDouble(target, Double.longBitsToDouble(value));
               break;
            case 'E':
            case 'G':
            case 'H':
            case 'K':
            case 'L':
            case 'M':
            case 'N':
            case 'O':
            case 'P':
            case 'Q':
            case 'R':
            case 'T':
            case 'U':
            case 'V':
            case 'W':
            case 'X':
            case 'Y':
            default:
               field.set(target, this.references[index]);
               break;
            case 'F':
               field.setFloat(target, Float.intBitsToFloat((int)value));
               break;
            case 'I':
               field.setInt(target, (int)value);
               break;
            case 'J':
               field.setLong(target, value);
               break;
            case 'S':
               field.setShort(target, (short)value);
               break;
            case 'Z':
               field.setBoolean(target, value != 0L);
         }
      }
   }

   private static final class BufferState {
      private final Object buffer;
      private final float[] floats;
      private final int[] integers;
      private int position;
      private int limit;

      BufferState(Object buffer) {
         this.buffer = buffer;
         this.floats = buffer instanceof FloatBuffer ? new float[((FloatBuffer)buffer).capacity()] : null;
         this.integers = buffer instanceof IntBuffer ? new int[((IntBuffer)buffer).capacity()] : null;
      }

      void save() {
         if (this.floats != null) {
            FloatBuffer value = (FloatBuffer)this.buffer;
            this.position = value.position();
            this.limit = value.limit();
            FloatBuffer floatBuffer = (FloatBuffer)((Buffer)value).limit(value.capacity());

            for (int index = 0; index < this.floats.length; index++) {
               this.floats[index] = value.get(index);
            }

            floatBuffer = (FloatBuffer)((Buffer)value).limit(this.limit);
         } else {
            IntBuffer value = (IntBuffer)this.buffer;
            this.position = value.position();
            this.limit = value.limit();
            IntBuffer intBuffer = (IntBuffer)((Buffer)value).limit(value.capacity());

            for (int index = 0; index < this.integers.length; index++) {
               this.integers[index] = value.get(index);
            }

            intBuffer = (IntBuffer)((Buffer)value).limit(this.limit);
         }
      }

      void restore() {
         if (this.floats != null) {
            FloatBuffer value = (FloatBuffer)this.buffer;
            FloatBuffer floatBuffer = (FloatBuffer)((Buffer)value).limit(value.capacity());

            for (int index = 0; index < this.floats.length; index++) {
               value.put(index, this.floats[index]);
            }

            floatBuffer = (FloatBuffer)((Buffer)value).limit(this.limit);
            floatBuffer = (FloatBuffer)((Buffer)value).position(this.position);
         } else {
            IntBuffer value = (IntBuffer)this.buffer;
            IntBuffer intBuffer2 = (IntBuffer)((Buffer)value).limit(value.capacity());

            for (int index = 0; index < this.integers.length; index++) {
               value.put(index, this.integers[index]);
            }

            intBuffer2 = (IntBuffer)((Buffer)value).limit(this.limit);
            intBuffer2 = (IntBuffer)((Buffer)value).position(this.position);
         }
      }
   }

   static final class Group {
      private final ArrayList<RenderSnapshot> fields = new ArrayList<>();
      private final ArrayList<RenderSnapshot.BufferState> buffers = new ArrayList<>();
      private final IdentityHashMap<Object, Boolean> visited = new IdentityHashMap<>();

      void add(Object value) {
         if (value != null && this.visited.put(value, Boolean.TRUE) == null) {
            this.fields.add(new RenderSnapshot(value, value.getClass()));
         }
      }

      void buffer(Object value) {
         if (value != null && this.visited.put(value, Boolean.TRUE) == null) {
            if (!(value instanceof FloatBuffer) && !(value instanceof IntBuffer)) {
               throw new IllegalArgumentException("Unsupported shader value buffer");
            }

            this.buffers.add(new RenderSnapshot.BufferState(value));
         }
      }

      void statics(Class<?> type, boolean nested) throws IllegalAccessException {
         this.fields.add(new RenderSnapshot(null, type));

         for (Field field : type.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) && !field.getType().isPrimitive()) {
               field.setAccessible(true);
               Object value = field.get(null);
               if (value instanceof FloatBuffer || value instanceof IntBuffer) {
                  this.buffers.add(new RenderSnapshot.BufferState(value));
               } else if (nested) {
                  this.nested(value, type.getName());
               }
            }
         }
      }

      private void nested(Object value, String prefix) throws IllegalAccessException {
         if (value != null && this.visited.put(value, Boolean.TRUE) == null) {
            if (!(value instanceof Object[])) {
               if (value.getClass().getName().startsWith(prefix + "$")) {
                  this.fields.add(new RenderSnapshot(value, value.getClass()));

                  for (Field field : value.getClass().getDeclaredFields()) {
                     if (!Modifier.isStatic(field.getModifiers()) && !field.getType().isPrimitive()) {
                        field.setAccessible(true);
                        this.nested(field.get(value), prefix);
                     }
                  }
               }
            } else {
               for (Object item : (Object[])value) {
                  this.nested(item, prefix);
               }
            }
         }
      }

      void save() throws IllegalAccessException {
         for (RenderSnapshot value : this.fields) {
            value.save();
         }

         for (RenderSnapshot.BufferState value : this.buffers) {
            value.save();
         }
      }

      void restore() throws IllegalAccessException {
         for (int index = this.fields.size() - 1; index >= 0; index--) {
            this.fields.get(index).restore();
         }

         for (RenderSnapshot.BufferState value : this.buffers) {
            value.restore();
         }
      }
   }
}
