package io.github.raveninjection.client.runtime;

import io.github.raveninjection.client.render.RenderBackend;

public final class StreamSpoofRuntime {
   private static volatile boolean available;
   private static volatile boolean requested;
   private static volatile boolean active;
   private static volatile boolean compatibility;
   private static StreamSpoofRuntime.Backend backend;

   private StreamSpoofRuntime() {
   }

   public static void prepare() {
      available = true;
   }

   public static void prepareCompatibility() {
      compatibility = true;
      available = true;
   }

   public static boolean available() {
      return available && (compatibility || !RenderBackend.usesCompatibilityRenderer());
   }

   public static boolean requested() {
      return requested;
   }

   public static boolean active() {
      return active;
   }

   public static void bind(StreamSpoofRuntime.Backend value) {
      backend = value;
   }

   public static void request(boolean value) {
      if (value && !available()) {
         throw new IllegalStateException("StreamProof is unavailable with this build or renderer");
      }

      requested = value;
   }

   public static void apply() throws Exception {
      StreamSpoofRuntime.Backend value = backend;
      boolean enabled = requested;
      if (value != null && enabled != active) {
         if (enabled) {
            value.start();
         } else {
            value.stop();
         }

         active = enabled;
      }
   }

   public static void reset() {
      active = false;
      requested = false;
      compatibility = false;
      available = false;
      backend = null;
   }

   public interface Backend {
      void start() throws Exception;

      void stop() throws Exception;
   }
}
