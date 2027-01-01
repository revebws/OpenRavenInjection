package io.github.raveninjection.client.stream;

import io.github.raveninjection.client.platform.ReflectionAccess;
import java.lang.reflect.Field;
import java.util.function.Supplier;
import net.minecraft.client.renderer.EntityRenderer;

final class CameraDistanceState implements AutoCloseable {
   private final Supplier<EntityRenderer> currentRenderer;
   private final Field distance = ReflectionAccess.findField(EntityRenderer.class, "thirdPersonDistance");
   private final Field previous = ReflectionAccess.findField(EntityRenderer.class, "thirdPersonDistanceTemp");
   private EntityRenderer renderer;
   private float natural;
   private float naturalPrevious;
   private float expected;
   private float expectedPrevious;
   private float saved;
   private float savedPrevious;
   private float tickPrevious;
   private boolean owned;
   private boolean scoped;
   private boolean ticking;

   CameraDistanceState(Supplier<EntityRenderer> currentRenderer) {
      this.currentRenderer = currentRenderer;
   }

   private static boolean same(float first, float second) {
      return Float.floatToIntBits(first) == Float.floatToIntBits(second);
   }

   private void sync(EntityRenderer value) throws Exception {
      if (this.renderer != value) {
         if (!this.scoped && !this.ticking) {
            this.renderer = value;
            this.owned = false;
            if (value != null) {
               this.natural = this.expected = this.distance.getFloat(value);
               this.naturalPrevious = this.expectedPrevious = this.previous.getFloat(value);
            }
         } else {
            throw new IllegalStateException("Camera distance owner changed during a scope");
         }
      }
   }

   private void observe() throws Exception {
      this.sync(this.currentRenderer.get());
      if (this.renderer != null && !this.scoped && !this.ticking) {
         float current = this.distance.getFloat(this.renderer);
         float old = this.previous.getFloat(this.renderer);
         if (!this.owned || !same(current, this.expected)) {
            this.natural = current;
         }

         if (!this.owned || !same(old, this.expectedPrevious)) {
            this.naturalPrevious = old;
         }

         this.expected = current;
         this.expectedPrevious = old;
      }
   }

   void beforeSourceWrite(EntityRenderer value) throws Exception {
      if (value != this.currentRenderer.get()) {
         throw new IllegalArgumentException("The module wrote to an inactive camera renderer");
      }

      this.observe();
      this.owned = true;
   }

   void afterSourceWrite(EntityRenderer value) throws Exception {
      if (this.renderer == value && !this.scoped) {
         this.expected = this.distance.getFloat(value);
         this.expectedPrevious = this.previous.getFloat(value);
      } else {
         throw new IllegalStateException("Camera distance scope changed during a module write");
      }
   }

   void beforeTick(EntityRenderer value) throws Exception {
      this.observe();
      if (this.renderer == value && this.owned) {
         if (this.ticking) {
            throw new IllegalStateException("Nested camera distance tick");
         }

         this.tickPrevious = this.distance.getFloat(value);
         this.naturalPrevious = this.natural;
         this.ticking = true;
      }
   }

   void afterTick(EntityRenderer value) throws Exception {
      if (this.ticking) {
         try {
            if (this.renderer != value) {
               throw new IllegalStateException("Camera distance tick moved to another renderer");
            }

            float current = this.distance.getFloat(value);
            float old = this.previous.getFloat(value);
            if (!same(current, this.expected)) {
               this.natural = current;
            }

            if (!same(old, this.tickPrevious)) {
               this.naturalPrevious = old;
            }

            this.expected = current;
            this.expectedPrevious = old;
         } finally {
            this.ticking = false;
         }
      }
   }

   boolean differs() throws Exception {
      this.observe();
      return this.owned
         && (
            !same(this.natural, this.scoped ? this.saved : this.expected)
               || !same(this.naturalPrevious, this.scoped ? this.savedPrevious : this.expectedPrevious)
         );
   }

   void begin() throws Exception {
      this.observe();
      if (this.owned && this.renderer != null) {
         if (this.scoped) {
            throw new IllegalStateException("Nested camera distance projection");
         }

         this.saved = this.distance.getFloat(this.renderer);
         this.savedPrevious = this.previous.getFloat(this.renderer);
         this.scoped = true;

         try {
            this.distance.setFloat(this.renderer, this.natural);
            this.previous.setFloat(this.renderer, this.naturalPrevious);
         } catch (Throwable failure) {
            this.restore();
            throw failure;
         }
      }
   }

   void restore() throws Exception {
      if (this.scoped) {
         try {
            this.distance.setFloat(this.renderer, this.saved);
            this.previous.setFloat(this.renderer, this.savedPrevious);
         } finally {
            this.scoped = false;
         }
      }
   }

   @Override
   public void close() throws Exception {
      try {
         this.restore();
      } finally {
         this.renderer = null;
         this.owned = this.ticking = false;
      }
   }
}
