package io.github.raveninjection.client.stream;

import io.github.raveninjection.client.platform.ReflectionAccess;
import io.github.raveninjection.hook.StreamBridge;
import java.lang.reflect.Field;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.player.Freecam;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.util.BlockPos;

final class CameraVisualState implements AutoCloseable {
   private final Minecraft mc;
   private final WeatherVisualState weather;
   private final Field[] fields = new Field[]{
      ReflectionAccess.findField(EntityRenderer.class, "fovModifierHand"),
      ReflectionAccess.findField(EntityRenderer.class, "fovModifierHandPrev"),
      ReflectionAccess.findField(EntityRenderer.class, "fogColor1"),
      ReflectionAccess.findField(EntityRenderer.class, "fogColor2")
   };
   private final float[] baseline = new float[8];
   private final float[] saved = new float[8];
   private final float[] tickSaved = new float[4];
   private final EntityVisibilityScope entities = new EntityVisibilityScope();
   private final EntityVisibilityScope dummyEntities = new EntityVisibilityScope();
   private final ClientEntityVisibility scriptEntities;
   private EntityPlayerSP player;
   private EntityRenderer renderer;
   private WorldClient world;
   private RenderSnapshot playerState;
   private Entity projected;
   private Entity previousProjection;
   private boolean tracking;
   private boolean bodyTracking;
   private boolean playerTick;
   private boolean rendererTick;
   private boolean scoped;

   CameraVisualState(Minecraft mc, WeatherVisualState weather) throws Exception {
      this.mc = mc;
      this.weather = weather;
      this.scriptEntities = new ClientEntityVisibility();
   }

   static boolean freecam(Minecraft mc) {
      return Freecam.freeEntity != null && Freecam.freeEntity.worldObj == mc.theWorld;
   }

   private Entity privateDummy() {
      Entity entity = ModuleManager.debug == null ? null : ModuleManager.debug.fakeEntity;
      return this.player != null && this.world != null && entity != null && entity.worldObj == this.world ? entity : null;
   }

   boolean projectsEntities() {
      return freecam(this.mc) || this.privateDummy() != null || this.scriptEntities.active(this.mc.theWorld);
   }

   boolean scriptEntity(Object entity) {
      return this.scriptEntities.contains(entity);
   }

   boolean privateEntity(Entity entity) {
      return entity == Freecam.freeEntity || ModuleManager.debug != null && entity == ModuleManager.debug.fakeEntity || this.scriptEntities.contains(entity);
   }

   Entity projection() {
      return this.projected;
   }

   Entity projectPlayer() {
      Entity previous = this.projected;
      if (freecam(this.mc)) {
         this.projected = this.mc.thePlayer;
      }

      return previous;
   }

   void restoreProjection(Entity previous) {
      this.projected = previous;
   }

   private void sync() {
      if (this.player != this.mc.thePlayer || this.world != this.mc.theWorld || this.renderer != this.mc.entityRenderer) {
         if (this.scoped) {
            throw new IllegalStateException("The camera owner changed during clean rendering");
         }

         this.dummyEntities.reset();
         this.entities.reset();
         this.scriptEntities.reset();
         this.player = this.mc.thePlayer;
         this.world = this.mc.theWorld;
         this.renderer = this.mc.entityRenderer;
         this.tracking = this.bodyTracking = this.playerTick = this.rendererTick = false;
         this.playerState = null;
         this.projected = null;
      }
   }

   private void initialize() throws Exception {
      this.sync();
      if (!this.tracking && this.player != null && this.world != null && (freecam(this.mc) || this.weather != null && this.weather.requiresReplay())) {
         this.read(this.baseline);
         this.tracking = true;
      }

      if (this.tracking && !this.bodyTracking) {
         this.readArms(this.baseline);
         this.baseline[4] = this.fields[0].getFloat(this.renderer);
         this.baseline[5] = this.fields[1].getFloat(this.renderer);
         if (freecam(this.mc)) {
            this.playerState = new RenderSnapshot(this.player, this.player.getClass());
            this.bodyTracking = true;
         }
      }
   }

   void beforeOverlay() throws Exception {
      this.initialize();
      if (this.tracking && !freecam(this.mc)) {
         boolean weatherActive = this.weather != null && this.weather.requiresReplay();
         if (this.bodyTracking || !weatherActive) {
            this.read(this.saved);
            if (this.bodyTracking && this.equal(6)) {
               this.bodyTracking = false;
               this.playerState = null;
            }

            if (!weatherActive && this.equal(8)) {
               this.tracking = this.bodyTracking = false;
               this.playerState = null;
            }
         }
      }
   }

   boolean requiresReplay() throws Exception {
      this.initialize();
      return this.tracking || this.privateDummy() != null || this.scriptEntities.active(this.world);
   }

   private void readArms(float[] target) {
      target[0] = this.player.renderArmYaw;
      target[1] = this.player.prevRenderArmYaw;
      target[2] = this.player.renderArmPitch;
      target[3] = this.player.prevRenderArmPitch;
   }

   private void writeArms(float[] source) {
      this.player.renderArmYaw = source[0];
      this.player.prevRenderArmYaw = source[1];
      this.player.renderArmPitch = source[2];
      this.player.prevRenderArmPitch = source[3];
   }

   private void read(float[] target) throws Exception {
      this.readArms(target);

      for (int index = 0; index < this.fields.length; index++) {
         target[index + 4] = this.fields[index].getFloat(this.renderer);
      }
   }

   private void write(float[] source) throws Exception {
      this.writeArms(source);

      for (int index = 0; index < this.fields.length; index++) {
         this.fields[index].setFloat(this.renderer, source[index + 4]);
      }
   }

   private boolean equal(int length) {
      for (int index = 0; index < length; index++) {
         if (Float.floatToIntBits(this.saved[index]) != Float.floatToIntBits(this.baseline[index])) {
            return false;
         }
      }

      return true;
   }

   void beforePlayer(EntityPlayerSP source) throws Exception {
      this.initialize();
      this.playerTick = this.bodyTracking && source == this.player;
   }

   void afterPlayer(EntityPlayerSP source) throws Exception {
      if (this.playerTick && source == this.player) {
         this.playerTick = false;
         this.playerState.save();
         Entity previous = this.projected;
         StreamBridge.beginClean();

         try {
            this.projected = this.player;
            this.writeArms(this.baseline);
            this.player.updateEntityActionState();
            this.readArms(this.baseline);
         } finally {
            try {
               this.playerState.restore();
            } finally {
               this.projected = previous;
               StreamBridge.endClean();
            }
         }
      }
   }

   void beforeRenderer(EntityRenderer source) throws Exception {
      this.initialize();
      this.rendererTick = this.tracking && source == this.renderer;
   }

   void afterRenderer(EntityRenderer source) throws Exception {
      if (this.rendererTick && source == this.renderer) {
         this.rendererTick = false;

         for (int index = 0; index < this.fields.length; index++) {
            this.tickSaved[index] = this.fields[index].getFloat(this.renderer);
         }

         Entity previous = this.projected;
         StreamBridge.beginClean();

         try {
            if (this.bodyTracking) {
               this.projected = this.player;
            }

            if (this.weather != null) {
               this.weather.begin(1.0F);
            }

            if (this.bodyTracking) {
               float target = this.player.getFovModifier();
               this.baseline[5] = this.baseline[4];
               this.baseline[4] = this.baseline[4] + (target - this.baseline[4]) * 0.5F;
               if (this.baseline[4] > 1.5F) {
                  this.baseline[4] = 1.5F;
               }

               if (this.baseline[4] < 0.1F) {
                  this.baseline[4] = 0.1F;
               }
            } else {
               this.readArms(this.baseline);
               this.baseline[4] = this.tickSaved[0];
               this.baseline[5] = this.tickSaved[1];
            }

            this.baseline[7] = this.baseline[6];
            float light = this.world.getLightBrightness(new BlockPos(this.mc.getRenderViewEntity()));
            float distance = this.mc.gameSettings.renderDistanceChunks / 32.0F;
            this.baseline[6] = this.baseline[6] + (light * (1.0F - distance) + distance - this.baseline[6]) * 0.1F;
         } finally {
            try {
               if (this.weather != null) {
                  this.weather.restore();
               }
            } finally {
               try {
                  for (int index = 0; index < this.fields.length; index++) {
                     this.fields[index].setFloat(this.renderer, this.tickSaved[index]);
                  }
               } finally {
                  this.projected = previous;
                  StreamBridge.endClean();
               }
            }
         }
      }
   }

   void begin() throws Exception {
      this.initialize();
      Entity dummy = this.privateDummy();
      if (this.tracking || dummy != null || this.scriptEntities.active(this.world)) {
         if (this.scoped) {
            throw new IllegalStateException("Nested clean camera scope");
         }

         this.read(this.saved);
         this.previousProjection = this.projected;
         this.scoped = true;

         try {
            if (this.tracking) {
               this.write(this.baseline);
            }

            if (freecam(this.mc)) {
               this.projected = this.player;
            }

            this.entities.begin(this.world, Freecam.freeEntity);
            this.dummyEntities.begin(this.world, dummy);
            this.scriptEntities.begin(this.world);
         } catch (Throwable failure) {
            this.restore();
            throw failure;
         }
      }
   }

   void restore() throws Exception {
      if (this.scoped) {
         try {
            try {
               this.scriptEntities.close();
            } finally {
               try {
                  this.dummyEntities.close();
               } finally {
                  this.entities.close();
               }
            }
         } finally {
            try {
               this.write(this.saved);
            } finally {
               this.projected = this.previousProjection;
               this.previousProjection = null;
               this.scoped = false;
            }
         }
      }
   }

   @Override
   public void close() {
      try {
         this.restore();
         if (this.tracking
            && this.player != null
            && this.player == this.mc.thePlayer
            && this.world != null
            && this.world == this.mc.theWorld
            && this.renderer != null
            && this.renderer == this.mc.entityRenderer) {
            if (this.bodyTracking) {
               this.writeArms(this.baseline);
            }

            for (int index = this.bodyTracking ? 0 : 2; index < this.fields.length; index++) {
               this.fields[index].setFloat(this.renderer, this.baseline[index + 4]);
            }
         }
      } catch (Exception failure) {
         throw new IllegalStateException("Cannot hand back natural camera state", failure);
      } finally {
         this.scriptEntities.reset();
         this.dummyEntities.reset();
         this.entities.reset();
         this.tracking = this.bodyTracking = this.playerTick = this.rendererTick = false;
         this.player = null;
         this.world = null;
         this.renderer = null;
         this.playerState = null;
         this.projected = null;
      }
   }
}
