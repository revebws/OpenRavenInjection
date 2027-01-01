package io.github.raveninjection.agent;

import java.lang.invoke.MethodHandle;
import java.lang.ref.WeakReference;

public final class StateSlots {
   private final MethodHandle factory;
   private final MethodHandle initializer;
   private WeakReference<Object>[] keys;
   private Object[] values;
   private int[] hashes;
   private int used;
   private int size;
   private final ThreadLocal<StateSlots.Cache> cache = new ThreadLocal<StateSlots.Cache>() {
      protected StateSlots.Cache initialValue() {
         return new StateSlots.Cache();
      }
   };

   StateSlots(MethodHandle methodHandle, MethodHandle methodHandle2) {
      this.factory = methodHandle;
      this.initializer = methodHandle2;
      this.keys = new WeakReference[16];
      this.values = new Object[16];
      this.hashes = new int[16];
   }

   public Object get(Object object) {
      if (object == null) {
         throw new NullPointerException("Raven state owner");
      } else {
         StateSlots.Cache cache2 = this.cache.get();
         if (cache2.first != null && cache2.first.get() == object) {
            return cache2.firstValue;
         } else {
            return cache2.second != null && cache2.second.get() == object ? cache2.secondValue : this.find(object, cache2);
         }
      }
   }

   private synchronized Object find(Object object, StateSlots.Cache cache) {
      int index = System.identityHashCode(object) & 2147483647 | 2;
      int index2 = this.hashes.length - 1;
      int index3 = -1;
      int index4 = index & index2;

      while (true) {
         int index5 = this.hashes[index4];
         if (index5 == 0) {
            if (index3 < 0) {
               index3 = index4;
            }

            Object value;
            try {
               value = (Object)this.factory.invokeExact();
            } catch (Throwable exception) {
               throw new IllegalStateException("Could not initialize Raven instance state", exception);
            }

            if (this.hashes[index3] == 0) {
               this.used++;
            }

            this.hashes[index3] = index;
            this.keys[index3] = new WeakReference<>(object);
            this.values[index3] = value;
            this.size++;
            cached(cache, this.keys[index3], value);
            if (this.initializer != null) {
               try {
                  this.initializer.invokeExact((Object)object);
               } catch (Throwable exception2) {
                  throw new IllegalStateException("Could not initialize Raven state fields", exception2);
               }
            }

            if (this.used * 3 >= this.hashes.length * 2) {
               this.resize(this.size * 3 >= this.hashes.length ? this.hashes.length * 2 : this.hashes.length);
            }

            return value;
         }

         if (index5 == 1) {
            if (index3 < 0) {
               index3 = index4;
            }
         } else {
            Object object2 = this.keys[index4].get();
            if (object2 == object) {
               return cached(cache, this.keys[index4], this.values[index4]);
            }

            if (object2 == null) {
               this.hashes[index4] = 1;
               this.keys[index4] = null;
               this.values[index4] = null;
               this.size--;
               if (index3 < 0) {
                  index3 = index4;
               }
            }
         }

         index4 = index4 + 1 & index2;
      }
   }

   private static Object cached(StateSlots.Cache cache, WeakReference<Object> weakReference, Object object) {
      cache.second = cache.first;
      cache.secondValue = cache.firstValue;
      cache.firstValue = object;
      cache.first = weakReference;
      return object;
   }

   private void resize(int index) {
      WeakReference[] keys2 = this.keys;
      Object[] values2 = this.values;
      int[] hashes2 = this.hashes;
      this.keys = new WeakReference[index];
      this.values = new Object[index];
      this.hashes = new int[index];
      this.used = 0;
      this.size = 0;

      for (int i = 0; i < keys2.length; i++) {
         if (hashes2[i] >= 2 && keys2[i].get() != null) {
            int index2 = hashes2[i] & index - 1;

            while (this.hashes[index2] != 0) {
               index2 = index2 + 1 & index - 1;
            }

            this.keys[index2] = keys2[i];
            this.values[index2] = values2[i];
            this.hashes[index2] = hashes2[i];
            this.used++;
            this.size++;
         }
      }
   }

   private static final class Cache {
      WeakReference<Object> first;
      WeakReference<Object> second;
      Object firstValue;
      Object secondValue;

      private Cache() {
      }
   }
}
