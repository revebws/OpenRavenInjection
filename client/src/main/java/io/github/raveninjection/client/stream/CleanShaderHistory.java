package io.github.raveninjection.client.stream;

import io.github.raveninjection.client.platform.ReflectionAccess;
import io.github.raveninjection.client.stream.mixin.StreamShaderAccess;
import io.github.raveninjection.client.stream.mixin.StreamShaderManagerAccess;
import io.github.raveninjection.client.stream.mixin.StreamShaderUniformAccess;
import java.lang.reflect.Field;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Map.Entry;
import keystrokesmod.mixin.impl.accessor.IAccessorShaderGroup;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.client.shader.Shader;
import net.minecraft.client.shader.ShaderGroup;
import net.minecraft.client.shader.ShaderManager;
import net.minecraft.client.shader.ShaderUniform;
import net.minecraft.client.util.JsonBlendingMode;
import org.lwjgl.opengl.ARBFramebufferObject;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

final class CleanShaderHistory implements AutoCloseable {
   private static final CleanShaderHistory.Access MIXINS = new CleanShaderHistory.Access() {
      @Override
      public List<Shader> passes(ShaderGroup value) {
         return ((IAccessorShaderGroup)value).getListShaders();
      }

      @Override
      public List<Object> auxiliary(Shader value) {
         return ((StreamShaderAccess)value).ravenstream$getAuxiliary();
      }

      @Override
      public List<ShaderUniform> uniforms(ShaderManager value) {
         return ((StreamShaderManagerAccess)value).ravenstream$getUniforms();
      }

      @Override
      public Map<String, Object> samplers(ShaderManager value) {
         return ((StreamShaderManagerAccess)value).ravenstream$getSamplers();
      }

      @Override
      public FloatBuffer floats(ShaderUniform value) {
         return ((StreamShaderUniformAccess)value).ravenstream$getFloats();
      }

      @Override
      public IntBuffer integers(ShaderUniform value) {
         return ((StreamShaderUniformAccess)value).ravenstream$getInts();
      }

      @Override
      public void dirty(ShaderUniform value) {
         ((StreamShaderUniformAccess)value).ravenstream$setDirty(true);
      }
   };
   private final CleanShaderHistory.Access access;
   private final ArrayList<CleanShaderHistory.Frame> frames = new ArrayList<>();
   private final ArrayList<CleanShaderHistory.Auxiliary> auxiliary = new ArrayList<>();
   private final ArrayList<RenderMapSnapshot> samplers = new ArrayList<>();
   private final ArrayList<ShaderManager> managers = new ArrayList<>();
   private final ArrayList<ShaderUniform> uniforms = new ArrayList<>();
   private ShaderGroup group;
   private Framebuffer main;
   private Shader[] passes;
   private RenderSnapshot.Group state;
   private boolean active;
   private int mainTexture = -1;
   private Integer mainBinding;
   private final GlSnapshot transferGl = new GlSnapshot();
   private final RenderSnapshot.Group transferState = new RenderSnapshot.Group();
   private final Field time = ReflectionAccess.findField(ShaderGroup.class, "time", "field_148036_j");
   private final Field stamp = ReflectionAccess.findField(ShaderGroup.class, "lastStamp", "field_148037_k");
   private float cleanTime;
   private float cleanStamp;
   private boolean sourceCurrent;
   private boolean independent;
   private boolean temporal;

   CleanShaderHistory() {
      this(MIXINS);
   }

   CleanShaderHistory(CleanShaderHistory.Access access) {
      this.access = access;

      try {
         this.transferState.statics(GlStateManager.class, true);
      } catch (IllegalAccessException failure) {
         throw new IllegalStateException("Could not preserve shader transfer state", failure);
      }
   }

   void seed(ShaderGroup value, Framebuffer target) throws Exception {
      if (this.active) {
         throw new IllegalStateException("Cannot seed active clean shader history");
      }

      if (value == null) {
         this.close();
      } else if (this.changed(value, target)) {
         this.transferState.save();
         this.transferGl.save();

         try {
            this.rebuild(value, target);

            for (CleanShaderHistory.Frame frame : this.frames) {
               frame.prepare();
               copy(frame.original, frame.image);
            }

            this.sourceCurrent = true;
         } finally {
            try {
               this.transferState.restore();
            } finally {
               this.transferGl.restore();
            }
         }
      }
   }

   void publish() throws Exception {
      if (this.active) {
         throw new IllegalStateException("Cannot publish active clean shader history");
      }

      if (!this.sourceCurrent) {
         this.transferState.save();
         this.transferGl.save();

         try {
            for (CleanShaderHistory.Frame frame : this.frames) {
               if (frame.image != null && frame.context.current()) {
                  copy(frame.image, frame.original);
               }
            }

            if (this.group != null) {
               this.time.setFloat(this.group, this.cleanTime);
               this.stamp.setFloat(this.group, this.cleanStamp);
            }
         } finally {
            try {
               this.transferState.restore();
            } finally {
               this.transferGl.restore();
            }
         }
      }
   }

   void resized(ShaderGroup value, Framebuffer target) throws Exception {
      boolean keepTime = this.group == value && !this.sourceCurrent;
      float previousTime = this.cleanTime;
      float previousStamp = this.cleanStamp;
      this.close();
      this.seed(value, target);
      if (keepTime) {
         this.cleanTime = previousTime;
         this.cleanStamp = previousStamp;
         this.sourceCurrent = false;
         this.independent = true;
      }
   }

   void retarget(ShaderGroup value, Framebuffer target) throws Exception {
      if (this.active) {
         throw new IllegalStateException("Cannot replace active clean shader history");
      }

      if (this.group != value) {
         Field names = ReflectionAccess.findField(ShaderGroup.class, "mapFramebuffers");
         Map<String, Framebuffer> previous = this.group == null ? Collections.emptyMap() : (Map)names.get(this.group);
         CleanShaderHistory replacement = new CleanShaderHistory(this.access);
         this.transferState.save();
         this.transferGl.save();

         try {
            replacement.seed(value, target);
            Map<String, Framebuffer> next = (Map<String, Framebuffer>)names.get(value);

            for (Entry<String, Framebuffer> entry : next.entrySet()) {
               Framebuffer old = previous.get(entry.getKey());

               for (CleanShaderHistory.Frame from : this.frames) {
                  if (from.original == old && from.image != null) {
                     for (CleanShaderHistory.Frame to : replacement.frames) {
                        if (to.original == entry.getValue()) {
                           copy(from.image, to.image);
                        }
                     }
                  }
               }
            }

            float previousTime = this.sourceCurrent && this.group != null ? this.time.getFloat(this.group) : this.cleanTime;
            float previousStamp = this.sourceCurrent && this.group != null ? this.stamp.getFloat(this.group) : this.cleanStamp;
            this.close();
            this.group = replacement.group;
            this.main = replacement.main;
            this.passes = replacement.passes;
            this.state = replacement.state;
            this.frames.addAll(replacement.frames);
            this.auxiliary.addAll(replacement.auxiliary);
            this.samplers.addAll(replacement.samplers);
            this.managers.addAll(replacement.managers);
            this.uniforms.addAll(replacement.uniforms);
            this.cleanTime = previousTime;
            this.cleanStamp = previousStamp;
            this.temporal = replacement.temporal;
            this.independent = true;
            this.sourceCurrent = false;
         } catch (Throwable failure) {
            replacement.close();
            throw failure;
         } finally {
            try {
               this.transferState.restore();
            } finally {
               this.transferGl.restore();
            }
         }
      }
   }

   void originalFrame(ShaderGroup value) {
      if (this.group == value) {
         this.sourceCurrent = true;
         this.independent = false;
      }
   }

   boolean needsIndependentHistory() {
      return this.independent && this.temporal;
   }

   void prepareIndependent(ShaderGroup value, Framebuffer target) throws Exception {
      this.seed(value, target);
      if (value != null && this.sourceCurrent) {
         this.transferState.save();
         this.transferGl.save();

         try {
            for (CleanShaderHistory.Frame frame : this.frames) {
               frame.prepare();
               copy(frame.original, frame.image);
            }

            this.cleanTime = this.time.getFloat(value);
            this.cleanStamp = this.stamp.getFloat(value);
            this.sourceCurrent = false;
            this.independent = true;
         } finally {
            try {
               this.transferState.restore();
            } finally {
               this.transferGl.restore();
            }
         }
      }
   }

   private static void copy(Framebuffer source, Framebuffer target) {
      boolean core = GLContext.getCapabilities().OpenGL30;
      if (core) {
         GL30.glBindFramebuffer(36008, source.framebufferObject);
         GL30.glBindFramebuffer(36009, target.framebufferObject);
      } else {
         ARBFramebufferObject.glBindFramebuffer(36008, source.framebufferObject);
         ARBFramebufferObject.glBindFramebuffer(36009, target.framebufferObject);
      }

      GL11.glDisable(3089);
      GL11.glDisable(36281);
      GL11.glReadBuffer(36064);
      GL11.glDrawBuffer(36064);
      int mask = 16384 | (source.useDepth && target.useDepth ? 256 : 0);
      if (core) {
         GL30.glBlitFramebuffer(
            0,
            0,
            source.framebufferTextureWidth,
            source.framebufferTextureHeight,
            0,
            0,
            target.framebufferTextureWidth,
            target.framebufferTextureHeight,
            mask,
            9728
         );
      } else {
         ARBFramebufferObject.glBlitFramebuffer(
            0,
            0,
            source.framebufferTextureWidth,
            source.framebufferTextureHeight,
            0,
            0,
            target.framebufferTextureWidth,
            target.framebufferTextureHeight,
            mask,
            9728
         );
      }
   }

   private boolean changed(ShaderGroup value, Framebuffer target) {
      if (this.group == value && this.main == target) {
         List<Shader> current = this.access.passes(value);
         if (current.size() != this.passes.length) {
            return true;
         }

         for (int index = 0; index < this.passes.length; index++) {
            if (current.get(index) != this.passes[index]) {
               return true;
            }
         }

         for (CleanShaderHistory.Auxiliary values : this.auxiliary) {
            if (values.changed()) {
               return true;
            }
         }

         return false;
      } else {
         return true;
      }
   }

   private void rebuild(ShaderGroup value, Framebuffer target) throws Exception {
      this.close();
      this.group = value;
      this.main = target;
      this.cleanTime = this.time.getFloat(value);
      this.cleanStamp = this.stamp.getFloat(value);
      this.passes = this.access.passes(value).toArray(new Shader[0]);
      IdentityHashMap<Framebuffer, Boolean> written = new IdentityHashMap<>();
      written.put(target, Boolean.TRUE);
      this.temporal = false;

      for (Shader shader : this.passes) {
         if (shader.framebufferIn != null && !written.containsKey(shader.framebufferIn)) {
            this.temporal = true;
         }

         for (Object input : this.access.auxiliary(shader)) {
            if (input instanceof Framebuffer && !written.containsKey(input)) {
               this.temporal = true;
            }
         }

         written.put(shader.framebufferOut, Boolean.TRUE);
      }

      this.state = new RenderSnapshot.Group();
      this.state.statics(ShaderManager.class, false);
      this.state.statics(JsonBlendingMode.class, false);
      this.state.add(value);
      IdentityHashMap<Framebuffer, Boolean> seenFrames = new IdentityHashMap<>();
      IdentityHashMap<ShaderManager, Boolean> seenManagers = new IdentityHashMap<>();

      for (Shader shader : this.passes) {
         this.state.add(shader);
         this.addFrame(shader.framebufferIn, seenFrames);
         this.addFrame(shader.framebufferOut, seenFrames);
         CleanShaderHistory.Auxiliary inputs = new CleanShaderHistory.Auxiliary(this.access.auxiliary(shader));
         this.auxiliary.add(inputs);

         for (Object input : inputs.original) {
            if (input instanceof Framebuffer) {
               this.addFrame((Framebuffer)input, seenFrames);
            }
         }

         ShaderManager manager = shader.getShaderManager();
         if (seenManagers.put(manager, Boolean.TRUE) == null) {
            this.managers.add(manager);
            this.samplers.add(new RenderMapSnapshot(this.access.samplers(manager)));
            this.state.add(manager);

            for (ShaderUniform uniform : this.access.uniforms(manager)) {
               this.uniforms.add(uniform);
               this.state.add(uniform);
               this.state.buffer(this.access.floats(uniform));
               this.state.buffer(this.access.integers(uniform));
            }
         }
      }
   }

   private void addFrame(Framebuffer value, IdentityHashMap<Framebuffer, Boolean> seen) {
      if (value != null && value != this.main && seen.put(value, Boolean.TRUE) == null) {
         this.frames.add(new CleanShaderHistory.Frame(value));
      }
   }

   void begin(ShaderGroup value, Framebuffer target, int privateMainTexture) throws Exception {
      if (this.active) {
         throw new IllegalStateException("A clean shader pass is already active");
      }

      if (this.changed(value, target)) {
         this.rebuild(value, target);
      }

      for (CleanShaderHistory.Frame frame : this.frames) {
         frame.prepare();
      }

      this.state.save();

      for (RenderMapSnapshot map : this.samplers) {
         map.save();
      }

      this.active = true;
      this.sourceCurrent = false;
      this.independent = true;

      try {
         this.time.setFloat(this.group, this.cleanTime);
         this.stamp.setFloat(this.group, this.cleanStamp);

         for (CleanShaderHistory.Frame frame : this.frames) {
            frame.enter();
         }

         if (this.mainTexture != this.main.framebufferTexture) {
            this.mainTexture = this.main.framebufferTexture;
            this.mainBinding = this.mainTexture;
         }

         for (CleanShaderHistory.Auxiliary inputs : this.auxiliary) {
            for (int index = 0; index < inputs.original.length; index++) {
               Object input = inputs.original[index];
               if (input instanceof Integer) {
                  int texture = (Integer)input;
                  if (texture == privateMainTexture) {
                     inputs.values.set(index, this.mainBinding);
                  } else {
                     for (CleanShaderHistory.Frame frame : this.frames) {
                        if (frame.sourceTexture == texture) {
                           inputs.values.set(index, frame.binding);
                           break;
                        }
                     }
                  }
               }
            }
         }
      } catch (Throwable failure) {
         this.restore();
         throw failure;
      }
   }

   void restore() throws Exception {
      if (this.active) {
         try {
            this.cleanTime = this.time.getFloat(this.group);
            this.cleanStamp = this.stamp.getFloat(this.group);

            for (CleanShaderHistory.Auxiliary inputs : this.auxiliary) {
               inputs.restore();
            }

            for (RenderMapSnapshot map : this.samplers) {
               map.restore();
            }

            this.state.restore();
         } finally {
            try {
               for (int index = this.frames.size() - 1; index >= 0; index--) {
                  this.frames.get(index).restore();
               }
            } finally {
               this.active = false;

               for (ShaderUniform uniform : this.uniforms) {
                  this.access.dirty(uniform);
               }

               for (ShaderManager manager : this.managers) {
                  manager.markDirty();
               }
            }
         }
      }
   }

   @Override
   public void close() throws Exception {
      try {
         this.restore();
      } finally {
         for (CleanShaderHistory.Frame frame : this.frames) {
            frame.close();
         }

         this.frames.clear();
         this.auxiliary.clear();
         this.samplers.clear();
         this.managers.clear();
         this.uniforms.clear();
         this.group = null;
         this.main = null;
         this.passes = null;
         this.state = null;
         this.mainTexture = -1;
         this.mainBinding = null;
         this.sourceCurrent = this.independent = this.temporal = false;
      }
   }

   interface Access {
      List<Shader> passes(ShaderGroup shaderGroup);

      List<Object> auxiliary(Shader shader);

      List<ShaderUniform> uniforms(ShaderManager shaderManager);

      Map<String, Object> samplers(ShaderManager shaderManager);

      FloatBuffer floats(ShaderUniform shaderUniform);

      IntBuffer integers(ShaderUniform shaderUniform);

      void dirty(ShaderUniform shaderUniform);
   }

   private static final class Auxiliary {
      final List<Object> values;
      final Object[] original;

      Auxiliary(List<Object> values) {
         this.values = values;
         this.original = values.toArray();
      }

      boolean changed() {
         if (this.values.size() != this.original.length) {
            return true;
         }

         for (int index = 0; index < this.original.length; index++) {
            if (!Objects.equals(this.values.get(index), this.original[index])) {
               return true;
            }
         }

         return false;
      }

      void restore() {
         for (int index = 0; index < this.original.length; index++) {
            this.values.set(index, this.original[index]);
         }
      }
   }

   private static final class Frame {
      final Framebuffer original;
      final RenderSnapshot before;
      Framebuffer image;
      RenderSnapshot replacement;
      RenderContext context;
      Integer binding;
      int sourceObject = -1;
      int sourceTexture = -1;
      int sourceDepth = -1;
      boolean active;

      Frame(Framebuffer original) {
         this.original = original;
         this.before = new RenderSnapshot(original, Framebuffer.class);
      }

      void prepare() {
         if (this.image == null
            || this.sourceObject != this.original.framebufferObject
            || this.sourceTexture != this.original.framebufferTexture
            || this.sourceDepth != this.original.depthBuffer
            || this.image.framebufferTextureWidth != this.original.framebufferTextureWidth
            || this.image.framebufferTextureHeight != this.original.framebufferTextureHeight
            || this.image.useDepth != this.original.useDepth) {
            this.close();
            this.context = new RenderContext();
            this.image = new Framebuffer(this.original.framebufferTextureWidth, this.original.framebufferTextureHeight, this.original.useDepth);
            this.image.framebufferWidth = this.original.framebufferWidth;
            this.image.framebufferHeight = this.original.framebufferHeight;
            this.image
               .setFramebufferColor(
                  this.original.framebufferColor[0], this.original.framebufferColor[1], this.original.framebufferColor[2], this.original.framebufferColor[3]
               );
            this.image.framebufferClear();
            this.replacement = new RenderSnapshot(this.image, Framebuffer.class);
            this.binding = this.image.framebufferTexture;
            this.sourceObject = this.original.framebufferObject;
            this.sourceTexture = this.original.framebufferTexture;
            this.sourceDepth = this.original.depthBuffer;
         }

         this.context.requireCurrent();
         if (this.image.framebufferFilter != this.original.framebufferFilter) {
            this.image.setFramebufferFilter(this.original.framebufferFilter);
         }

         this.image.framebufferWidth = this.original.framebufferWidth;
         this.image.framebufferHeight = this.original.framebufferHeight;
         this.image
            .setFramebufferColor(
               this.original.framebufferColor[0], this.original.framebufferColor[1], this.original.framebufferColor[2], this.original.framebufferColor[3]
            );
      }

      void enter() throws IllegalAccessException {
         this.before.save();
         this.replacement.save();
         this.active = true;
         this.replacement.restoreTo(this.original);
      }

      void restore() throws IllegalAccessException {
         if (this.active) {
            try {
               this.before.restore();
            } finally {
               this.active = false;
            }
         }
      }

      void close() {
         if (this.image != null) {
            if (this.context.current()) {
               this.image.deleteFramebuffer();
            }

            this.image = null;
         }
      }
   }
}
