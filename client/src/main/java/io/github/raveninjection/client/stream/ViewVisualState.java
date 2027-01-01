package io.github.raveninjection.client.stream;

import io.github.raveninjection.client.platform.ReflectionAccess;
import io.github.raveninjection.client.runtime.ViewRuntime;
import io.github.raveninjection.client.runtime.ViewRuntime.Observer;
import io.github.raveninjection.hook.StreamBridge;
import java.lang.reflect.Field;
import keystrokesmod.module.Module;
import keystrokesmod.module.impl.player.Freecam;
import keystrokesmod.module.impl.render.Freelook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.shader.ShaderGroup;
import net.minecraft.client.shader.ShaderManager;
import net.minecraft.client.util.JsonBlendingMode;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

final class ViewVisualState implements Observer {
   static final int ENTITY = 1;
   static final int NEXT = 2;
   static final int STOP = 3;
   static final int TOGGLE = 4;
   static final int LOAD = 5;
   static final int RELOAD = 6;
   static final int RESIZE = 7;
   final CleanShaderHistory history = new CleanShaderHistory();
   final CameraDistanceState distance;
   private final Minecraft mc;
   private final Field group = ReflectionAccess.findField(EntityRenderer.class, "theShaderGroup");
   private final Field use = ReflectionAccess.findField(EntityRenderer.class, "useShader");
   private final Field index = ReflectionAccess.findField(EntityRenderer.class, "shaderIndex");
   private final GlSnapshot operationGl = new GlSnapshot();
   private final RenderSnapshot.Group operationState = new RenderSnapshot.Group();
   private RenderContext context;
   private EntityRenderer renderer;
   private WorldClient world;
   private ShaderGroup natural;
   private boolean naturalUse;
   private boolean shaderChanged;
   private boolean perspectiveChanged;
   private boolean fovChanged;
   private boolean owned;
   private boolean manual;
   private boolean scoped;
   private boolean unloading;
   private int naturalIndex;
   private int naturalPerspective;
   private int privatePerspective;
   private int depth;
   private int busy;
   private float naturalFov;
   private float privateFov;
   private Throwable failure;

   ViewVisualState(Minecraft mc) throws Exception {
      this.mc = mc;
      this.distance = new CameraDistanceState(() -> mc.entityRenderer);
      this.operationState.statics(GlStateManager.class, true);
      this.operationState.statics(ShaderManager.class, false);
      this.operationState.statics(JsonBlendingMode.class, false);
      this.sync();
   }

   private void capture() throws Exception {
      this.natural = (ShaderGroup)this.group.get(this.renderer);
      this.naturalUse = this.use.getBoolean(this.renderer);
      this.naturalIndex = this.index.getInt(this.renderer);
      this.owned = false;
      this.history.seed(this.natural, this.mc.getFramebuffer());
   }

   private void sync() throws Exception {
      if (this.renderer != this.mc.entityRenderer || this.world != this.mc.theWorld || this.context == null || !this.context.current()) {
         if (this.scoped || this.depth != 0 || this.busy != 0) {
            throw new IllegalStateException("The view owner changed during a private transition");
         }

         this.release(false);
         this.renderer = this.mc.entityRenderer;
         this.world = this.mc.theWorld;
         this.context = new RenderContext();
         this.shaderChanged = this.perspectiveChanged = this.fovChanged = this.manual = false;
         if (this.renderer != null) {
            this.capture();
         }
      }

      if (this.renderer != null) {
         if (!this.shaderChanged) {
            this.capture();
         }

         if (!this.perspectiveChanged) {
            this.naturalPerspective = this.mc.gameSettings.thirdPersonView;
         }

         if (!this.fovChanged) {
            this.naturalFov = this.mc.gameSettings.fovSetting;
         }
      }
   }

   @Override
   public void before(Module module, int perspective, boolean changesShader) throws Exception {
      this.sync();
      this.history.prepareIndependent(this.natural, this.mc.getFramebuffer());
      if (!(module instanceof Freecam)) {
         this.perspectiveChanged = true;
      }

      if (module instanceof Freelook) {
         this.fovChanged = true;
      }

      this.shaderChanged = true;
      if (changesShader) {
         this.protect();
      }

      this.depth++;
   }

   @Override
   public void after(Module module) {
      if (this.depth > 0) {
         this.depth--;
      }
   }

   @Override
   public void failed(Throwable problem) {
      this.failure = problem;
      StreamRenderer.viewFailed(problem);
   }

   @Override
   public void beforeDistance(EntityRenderer renderer) throws Exception {
      this.distance.beforeSourceWrite(renderer);
   }

   @Override
   public void afterDistance(EntityRenderer renderer) throws Exception {
      this.distance.afterSourceWrite(renderer);
   }

   void healthy() {
      if (this.failure != null) {
         throw new IllegalStateException("Original view preservation failed", this.failure);
      }
   }

   private void protect() throws Exception {
      if (this.natural != null && this.group.get(this.renderer) == this.natural) {
         this.group.set(this.renderer, null);
         this.owned = true;
      }
   }

   ShaderGroup shader() throws Exception {
      this.sync();
      this.healthy();
      return this.natural;
   }

   boolean useShader() {
      return this.naturalUse;
   }

   void beforeFrame(boolean finishedWorldReusable) throws Exception {
      this.sync();
      if (!finishedWorldReusable) {
         this.history.prepareIndependent(this.natural, this.mc.getFramebuffer());
      }
   }

   void originalFrame() throws Exception {
      this.sync();
      this.history.originalFrame(this.natural);
   }

   boolean temporalReplayNeeded() {
      return this.history.needsIndependentHistory();
   }

   void unloading() {
      this.unloading = true;
   }

   boolean cameraDiffers() throws Exception {
      this.sync();
      return this.naturalPerspective != (this.scoped ? this.privatePerspective : this.mc.gameSettings.thirdPersonView)
         || Float.floatToIntBits(this.naturalFov) != Float.floatToIntBits(this.scoped ? this.privateFov : this.mc.gameSettings.fovSetting);
   }

   boolean requiresReplay() throws Exception {
      this.sync();
      this.healthy();
      return this.distance.differs()
         || this.cameraDiffers()
         || this.natural != this.group.get(this.renderer)
         || this.naturalUse != this.use.getBoolean(this.renderer)
         || this.naturalIndex != this.index.getInt(this.renderer);
   }

   void begin() throws Exception {
      this.sync();
      this.healthy();
      if (this.scoped) {
         throw new IllegalStateException("Nested original view scope");
      }

      this.privatePerspective = this.mc.gameSettings.thirdPersonView;
      this.privateFov = this.mc.gameSettings.fovSetting;
      this.scoped = true;
      this.mc.gameSettings.thirdPersonView = this.naturalPerspective;
      this.mc.gameSettings.fovSetting = this.naturalFov;
      this.distance.begin();
   }

   void restore() {
      if (this.scoped) {
         try {
            this.distance.restore();
         } catch (Exception failure) {
            throw new IllegalStateException("Could not restore private camera distance", failure);
         } finally {
            this.mc.gameSettings.thirdPersonView = this.privatePerspective;
            this.mc.gameSettings.fovSetting = this.privateFov;
            this.scoped = false;
         }
      }
   }

   Entity naturalEntity(Entity actual) {
      return actual == Freecam.freeEntity ? this.mc.thePlayer : actual;
   }

   void shader(EntityRenderer source, int kind, ViewVisualState.Action actual, ViewVisualState.Action baseline) throws Exception {
      if (source == this.mc.entityRenderer && this.busy == 0 && !StreamBridge.clean()) {
         this.sync();
         this.healthy();
         if (this.depth == 0 && !this.manual) {
            if (kind == 6 && this.unloading && this.natural != null) {
               this.reloadForUnload(actual);
            } else {
               boolean separate = this.requiresReplay();
               if (separate && kind != 4 && kind != 7) {
                  this.protect();
               }

               ShaderGroup previous = this.natural;
               this.busy++;

               try {
                  actual.run();
                  if (!separate) {
                     this.natural = (ShaderGroup)this.group.get(this.renderer);
                     this.naturalUse = this.use.getBoolean(this.renderer);
                     this.naturalIndex = this.index.getInt(this.renderer);
                     this.owned = false;
                     if (kind == 7) {
                        this.history.resized(this.natural, this.mc.getFramebuffer());
                     } else if (previous != this.natural) {
                        this.history.seed(this.natural, this.mc.getFramebuffer());
                     }
                  } else if (kind == 7 && this.natural == this.group.get(this.renderer)) {
                     this.history.resized(this.natural, this.mc.getFramebuffer());
                  } else {
                     this.applyNatural(kind, baseline);
                  }
               } finally {
                  this.busy--;
               }
            }
         } else {
            if (kind != 4 && kind != 7) {
               this.protect();
            }

            this.busy++;

            try {
               actual.run();
            } finally {
               this.busy--;
            }
         }
      } else {
         actual.run();
      }
   }

   private void reloadForUnload(ViewVisualState.Action actual) throws Exception {
      this.history.prepareIndependent(this.natural, this.mc.getFramebuffer());
      ShaderGroup previous = this.natural;
      String resource = previous.getShaderGroupName();
      boolean enabled = this.naturalUse;
      int selected = this.naturalIndex;
      this.protect();
      this.shaderChanged = true;
      this.busy++;

      try {
         actual.run();
         ShaderGroup current = (ShaderGroup)this.group.get(this.renderer);
         ShaderGroup replacement = current;
         this.operationState.save();
         this.operationGl.save();

         try {
            if (replacement == null || !replacement.getShaderGroupName().equals(resource)) {
               replacement = new ShaderGroup(
                  this.mc.getTextureManager(), this.mc.getResourceManager(), this.mc.getFramebuffer(), new ResourceLocation(resource)
               );
               replacement.createBindFramebuffers(this.mc.displayWidth, this.mc.displayHeight);
            }

            this.history.retarget(replacement, this.mc.getFramebuffer());
            this.natural = replacement;
            this.naturalUse = enabled;
            this.naturalIndex = selected;
            this.owned = this.natural != current;
            if (previous != this.natural && previous != current) {
               previous.deleteShaderGroup();
            }
         } finally {
            try {
               this.operationState.restore();
            } finally {
               this.operationGl.restore();
            }
         }
      } finally {
         this.busy--;
      }
   }

   private void applyNatural(int kind, ViewVisualState.Action action) throws Exception {
      ShaderGroup privateGroup = (ShaderGroup)this.group.get(this.renderer);
      boolean privateUse = this.use.getBoolean(this.renderer);
      int privateIndex = this.index.getInt(this.renderer);
      int perspective = this.mc.gameSettings.thirdPersonView;
      float fov = this.mc.gameSettings.fovSetting;
      ShaderGroup previous = this.natural;
      this.operationState.save();
      this.operationGl.save();
      Entity projection = StreamRenderer.pushPlayerCamera();
      boolean clean = false;

      try {
         if (!StreamBridge.clean()) {
            StreamBridge.beginClean();
            clean = true;
         }

         this.group.set(this.renderer, this.natural == privateGroup && kind != 4 && kind != 7 ? null : this.natural);
         this.use.setBoolean(this.renderer, this.naturalUse);
         this.index.setInt(this.renderer, this.naturalIndex);
         this.mc.gameSettings.thirdPersonView = this.naturalPerspective;
         this.mc.gameSettings.fovSetting = this.naturalFov;
         action.run();
         this.natural = (ShaderGroup)this.group.get(this.renderer);
         this.naturalUse = this.use.getBoolean(this.renderer);
         this.naturalIndex = this.index.getInt(this.renderer);
         this.owned = this.natural != null && this.natural != privateGroup;
         if (kind == 7) {
            this.history.resized(this.natural, this.mc.getFramebuffer());
         } else if (previous != this.natural) {
            this.history.seed(this.natural, this.mc.getFramebuffer());
         }
      } finally {
         try {
            this.group.set(this.renderer, privateGroup);
            this.use.setBoolean(this.renderer, privateUse);
            this.index.setInt(this.renderer, privateIndex);
            this.mc.gameSettings.thirdPersonView = perspective;
            this.mc.gameSettings.fovSetting = fov;
         } finally {
            try {
               this.operationState.restore();
            } finally {
               try {
                  this.operationGl.restore();
               } finally {
                  StreamRenderer.popPlayerCamera(projection);
                  if (clean) {
                     StreamBridge.endClean();
                  }
               }
            }
         }
      }
   }

   void manualPerspective(int value) throws Exception {
      if (value != 0 && this.depth == 0 && !StreamBridge.clean()) {
         this.sync();
         boolean separate = this.requiresReplay();
         this.naturalPerspective = (this.naturalPerspective + 1) % 3;
         if (separate) {
            this.manual = true;
            if (this.naturalPerspective == 0 || this.naturalPerspective == 1) {
               this.busy++;

               try {
                  this.applyNatural(
                     1, () -> this.renderer.loadEntityShader(this.naturalPerspective == 0 ? this.naturalEntity(this.mc.getRenderViewEntity()) : null)
                  );
               } finally {
                  this.busy--;
               }
            }
         }
      }
   }

   void endTick() {
      this.manual = false;
   }

   void manualFov(float value) {
      this.naturalFov = value;
   }

   private void release(boolean handoff) throws Exception {
      if (this.renderer != null) {
         if (this.context != null && this.context.current()) {
            this.operationState.save();
            this.operationGl.save();

            try {
               if (handoff) {
                  this.history.publish();
                  ShaderGroup current = (ShaderGroup)this.group.get(this.renderer);
                  if (current != null && current != this.natural) {
                     current.deleteShaderGroup();
                  }

                  this.group.set(this.renderer, this.natural);
                  this.use.setBoolean(this.renderer, this.naturalUse);
                  this.index.setInt(this.renderer, this.naturalIndex);
                  if (this.perspectiveChanged) {
                     this.mc.gameSettings.thirdPersonView = this.naturalPerspective;
                  }

                  if (this.fovChanged) {
                     this.mc.gameSettings.fovSetting = this.naturalFov;
                  }

                  this.owned = false;
               }

               if (this.owned && this.natural != null && this.group.get(this.renderer) != this.natural) {
                  this.natural.deleteShaderGroup();
               }

               this.history.close();
            } finally {
               try {
                  this.operationState.restore();
               } finally {
                  this.operationGl.restore();
               }
            }
         } else {
            this.history.close();
         }

         this.natural = null;
         this.renderer = null;
         this.world = null;
         this.context = null;
         this.owned = false;
      }
   }

   void finish() throws Exception {
      try {
         this.restore();
         ViewRuntime.observe(null);
         ViewRuntime.prepareWith(null);
         this.release(true);
      } finally {
         this.distance.close();
      }
   }

   interface Action {
      void run() throws Exception;
   }
}
