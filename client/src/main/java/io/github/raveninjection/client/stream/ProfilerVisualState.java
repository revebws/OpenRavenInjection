package io.github.raveninjection.client.stream;

import io.github.raveninjection.client.platform.ReflectionAccess;
import io.github.raveninjection.client.stream.mixin.StreamMinecraftAccess;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.profiler.Profiler;
import net.minecraft.profiler.Profiler.Result;

final class ProfilerVisualState implements AutoCloseable {
   private final Minecraft mc;
   private final Field selected = ReflectionAccess.findField(Minecraft.class, "debugProfilerName");
   private final List<Result> recorded = new ArrayList<>();
   private final List<Result> replay = new ArrayList<>();
   private long frameNanos;
   private String path;
   private boolean valid;
   private boolean replaying;

   ProfilerVisualState(Minecraft mc) {
      this.mc = mc;
   }

   void beforeOriginal(long nanos) throws Exception {
      this.valid = false;
      this.frameNanos = nanos;
      this.path = (String)this.selected.get(this.mc);
   }

   List<Result> results(Profiler source, String name, List<Result> actual, boolean clean) {
      if (source != this.mc.mcProfiler) {
         return actual;
      }

      if (clean) {
         if (this.valid && this.replaying) {
            this.replay.clear();
            this.replay.addAll(this.recorded);
            return this.replay;
         } else {
            throw new IllegalStateException("Profiler replay has no original frame results");
         }
      } else {
         if (actual == null) {
            return null;
         }

         while (this.recorded.size() < actual.size()) {
            this.recorded.add(new Result("", 0.0, 0.0));
         }

         while (this.recorded.size() > actual.size()) {
            this.recorded.remove(this.recorded.size() - 1);
         }

         for (int index = 0; index < actual.size(); index++) {
            Result from = actual.get(index);
            Result to = this.recorded.get(index);
            to.field_76331_c = from.field_76331_c;
            to.field_76332_a = from.field_76332_a;
            to.field_76330_b = from.field_76330_b;
         }

         this.valid = true;
         return actual;
      }
   }

   void render() throws Exception {
      if (this.valid) {
         if (this.replaying) {
            throw new IllegalStateException("Nested profiler overlay replay");
         }

         boolean enabled = this.mc.mcProfiler.profilingEnabled;
         Object privatePath = this.selected.get(this.mc);
         this.replaying = true;

         try {
            this.mc.mcProfiler.profilingEnabled = true;
            this.selected.set(this.mc, this.path);
            ((StreamMinecraftAccess)this.mc).ravenstream$displayDebugInfo(this.frameNanos);
         } finally {
            try {
               this.selected.set(this.mc, privatePath);
            } finally {
               this.mc.mcProfiler.profilingEnabled = enabled;
               this.replaying = false;
            }
         }
      }
   }

   void finishFrame() {
      this.valid = false;
      this.replay.clear();
   }

   @Override
   public void close() {
      this.valid = this.replaying = false;
      this.recorded.clear();
      this.replay.clear();
      this.path = null;
   }
}
