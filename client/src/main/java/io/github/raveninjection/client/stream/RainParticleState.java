package io.github.raveninjection.client.stream;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.runtime.ParticleRuntime.Observer;
import io.github.raveninjection.client.stream.mixin.StreamParticleAccess;
import io.github.raveninjection.client.stream.mixin.StreamRendererAccess;
import io.github.raveninjection.hook.StreamBridge;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.particle.EntityParticleEmitter;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.entity.Entity;

final class RainParticleState implements Observer, AutoCloseable {
   private final Minecraft mc;
   private final WeatherVisualState weather;
   private final List<EntityFX>[][] baseline;
   private final IdentityHashMap<EntityFX, Boolean> privateTicked = new IdentityHashMap<>();
   private final IdentityHashMap<EntityFX, Boolean> dead = new IdentityHashMap<>();
   private final IdentityHashMap<EntityFX, Boolean> privateParticles = new IdentityHashMap<>();
   private final IdentityHashMap<EntityParticleEmitter, Boolean> privateEmitters = new IdentityHashMap<>();
   private final Random cleanRandom = new Random(0L);
   private WorldClient world;
   private EffectRenderer renderer;
   private EffectRenderer scopedRenderer;
   private List<EntityFX>[][] privateLayers;
   private boolean active;
   private boolean privateRain;
   private boolean updating;
   private boolean scoped;
   private int cleanSoundCounter;
   private int privateSourceDepth;

   RainParticleState(Minecraft mc, WeatherVisualState weather) {
      this.mc = mc;
      this.weather = weather;
      this.baseline = new List[4][2];

      for (int layer = 0; layer < 4; layer++) {
         for (int alpha = 0; alpha < 2; alpha++) {
            this.baseline[layer][alpha] = new ArrayList<>();
         }
      }
   }

   private StreamParticleAccess access() {
      return (StreamParticleAccess)this.renderer;
   }

   private void sync() {
      try {
         this.weather.prepareParticleState();
      } catch (Exception failure) {
         throw new IllegalStateException("Cannot retain natural particle state", failure);
      }

      if (this.world != this.mc.theWorld || this.renderer != this.mc.effectRenderer) {
         if (this.scoped) {
            throw new IllegalStateException("The particle renderer changed during clean rendering");
         }

         this.reset();
         this.world = this.mc.theWorld;
         this.renderer = this.mc.effectRenderer;
      }
   }

   void reset() {
      this.endRender();

      for (List<EntityFX>[] layer : this.baseline) {
         for (List<EntityFX> particles : layer) {
            particles.clear();
         }
      }

      this.privateTicked.clear();
      this.dead.clear();
      this.privateParticles.clear();
      this.privateEmitters.clear();
      this.active = this.privateRain = this.updating = false;
      this.world = null;
      this.renderer = null;
      this.privateSourceDepth = 0;
   }

   void cleared(EffectRenderer source) {
      int depth = this.privateSourceDepth;
      boolean rainSource = this.privateRain;
      this.reset();
      this.world = this.mc.theWorld;
      this.renderer = source;
      if (this.world != null && (depth != 0 || rainSource)) {
         this.activate(this.mc.entityRenderer);
         this.privateSourceDepth = depth;
         this.privateRain = rainSource;
      }
   }

   boolean active() {
      this.sync();
      return this.active;
   }

   boolean tracking() {
      return this.active;
   }

   boolean beforeRain(EntityRenderer source) throws Exception {
      this.sync();
      if (this.world == null || this.renderer == null || source != this.mc.entityRenderer) {
         return false;
      }

      if (!this.active && this.mc.gameSettings.particleSetting == 2) {
         return false;
      }

      if (!this.active && (this.weather.rainParticlesDiffer() || CameraVisualState.freecam(this.mc))) {
         this.activate(source);
      }

      if (!this.active) {
         return false;
      }

      if (this.privateRain) {
         throw new IllegalStateException("Nested private rain-particle generation");
      }

      this.privateRain = true;
      return true;
   }

   private void activate(EntityRenderer source) {
      List<EntityFX>[][] actual = this.access().ravenstream$getLayers();

      for (int layer = 0; layer < 4; layer++) {
         for (int alpha = 0; alpha < 2; alpha++) {
            List<EntityFX> target = this.baseline[layer][alpha];
            List<EntityFX> values = actual[layer][alpha];
            target.clear();

            for (int index = 0; index < values.size(); index++) {
               target.add(values.get(index));
            }
         }
      }

      this.cleanSoundCounter = ((StreamRendererAccess)source).ravenstream$getRainSoundCounter();
      this.active = true;
   }

   void beginPrivateSource() {
      this.sync();
      if (!this.active) {
         this.activate(this.mc.entityRenderer);
      }

      this.privateSourceDepth++;
   }

   void endPrivateSource() {
      if (this.privateSourceDepth > 0) {
         this.privateSourceDepth--;
      }
   }

   boolean emitterTicked(EntityParticleEmitter emitter, boolean privateTarget) {
      this.sync();
      if (this.world != null
         && this.renderer != null
         && (privateTarget || this.privateRain || this.privateSourceDepth != 0 || this.privateEmitters.containsKey(emitter))) {
         this.beginPrivateSource();
         this.privateEmitters.put(emitter, true);
         if (this.updating) {
            this.privateTicked.put(emitter, true);
         }

         return true;
      } else {
         return false;
      }
   }

   @Override
   public boolean beginPrivate(EffectRenderer source) {
      this.sync();
      if (this.world != null && source == this.renderer && this.mc.isCallingFromMinecraftThread() && !StreamBridge.clean()) {
         this.beginPrivateSource();
         return true;
      } else {
         return false;
      }
   }

   @Override
   public void endPrivate() {
      this.endPrivateSource();
   }

   void endPrivateRain() {
      this.privateRain = false;
   }

   void replayRain(EntityRenderer source, Operation<Void> original) throws Exception {
      if (this.active && source == this.mc.entityRenderer) {
         StreamRendererAccess view = (StreamRendererAccess)source;
         Random random = view.ravenstream$getRandom();
         int sound = view.ravenstream$getRainSoundCounter();
         StreamBridge.beginClean();
         Entity previousCamera = StreamRenderer.pushPlayerCamera();

         try {
            this.weather.begin(1.0F);
            view.ravenstream$setRandom(this.cleanRandom);
            view.ravenstream$setRainSoundCounter(this.cleanSoundCounter);
            original.call(new Object[0]);
            this.cleanSoundCounter = view.ravenstream$getRainSoundCounter();
         } finally {
            try {
               view.ravenstream$setRandom(random);
               view.ravenstream$setRainSoundCounter(sound);
            } finally {
               try {
                  this.weather.restore();
               } finally {
                  StreamRenderer.popPlayerCamera(previousCamera);
                  StreamBridge.endClean();
               }
            }
         }
      }
   }

   void beginRender() {
      this.sync();
      if (this.active) {
         if (this.scoped) {
            throw new IllegalStateException("Nested clean particle scope");
         }

         this.scopedRenderer = this.renderer;
         this.privateLayers = this.access().ravenstream$getLayers();
         this.scoped = true;
         this.access().ravenstream$setLayers(this.baseline);
      }
   }

   void endRender() {
      if (this.scoped) {
         try {
            ((StreamParticleAccess)this.scopedRenderer).ravenstream$setLayers(this.privateLayers);
         } finally {
            this.scoped = false;
            this.privateLayers = null;
            this.scopedRenderer = null;
         }
      }
   }

   void added(EffectRenderer source, EntityFX particle) {
      if (this.active && source == this.renderer && particle != null) {
         if (this.privateRain || this.privateSourceDepth != 0) {
            this.privateParticles.put(particle, true);
            if (this.updating) {
               this.privateTicked.put(particle, true);
            }
         } else if (!this.privateParticles.containsKey(particle)) {
            StreamBridge.beginClean();

            try {
               this.beginRender();
               source.addEffect(particle);
            } finally {
               try {
                  this.endRender();
               } finally {
                  StreamBridge.endClean();
               }
            }
         }
      }
   }

   void moved(EffectRenderer source, EntityFX particle, int from, int to) {
      if (this.active && !this.privateRain && this.privateSourceDepth == 0 && source == this.renderer && !this.privateParticles.containsKey(particle)) {
         StreamBridge.beginClean();

         try {
            this.beginRender();
            this.access().ravenstream$moveParticle(particle, from, to);
         } finally {
            try {
               this.endRender();
            } finally {
               StreamBridge.endClean();
            }
         }
      }
   }

   boolean beforeUpdate(EffectRenderer source) {
      this.sync();
      if (!this.active || source != this.renderer) {
         return false;
      }

      if (this.updating) {
         throw new IllegalStateException("Nested private particle update");
      }

      this.privateTicked.clear();
      this.updating = true;
      return true;
   }

   boolean ticked(EffectRenderer source, EntityFX particle) {
      if (this.updating && source == this.renderer) {
         this.privateTicked.put(particle, Boolean.TRUE);
      }

      if (source == this.renderer && this.privateParticles.containsKey(particle)) {
         this.privateSourceDepth++;
         return true;
      } else {
         return false;
      }
   }

   void afterUpdate(EffectRenderer source, boolean completed) throws Exception {
      if (this.updating && source == this.renderer) {
         try {
            if (!completed) {
               return;
            }

            StreamBridge.beginClean();

            try {
               this.weather.begin(1.0F);

               for (List<EntityFX>[] layer : this.baseline) {
                  for (List<EntityFX> particles : layer) {
                     this.dead.clear();

                     for (int index = 0; index < particles.size(); index++) {
                        EntityFX particle = particles.get(index);
                        if (!this.privateTicked.containsKey(particle)) {
                           this.access().ravenstream$tickParticle(particle);
                        }

                        if (particle.isDead) {
                           this.dead.put(particle, Boolean.TRUE);
                        }
                     }

                     if (!this.dead.isEmpty()) {
                        int shown = 0;

                        for (int index = 0; index < particles.size(); index++) {
                           EntityFX particle = particles.get(index);
                           if (!this.dead.containsKey(particle)) {
                              particles.set(shown++, particle);
                           }
                        }

                        for (int index = particles.size() - 1; index >= shown; index--) {
                           particles.remove(index);
                        }
                     }
                  }
               }
            } finally {
               try {
                  this.weather.restore();
               } finally {
                  StreamBridge.endClean();
               }
            }

            Iterator<EntityFX> particles = this.privateParticles.keySet().iterator();

            while (particles.hasNext()) {
               EntityFX particle = particles.next();
               if (particle.isDead || !this.privateTicked.containsKey(particle)) {
                  particles.remove();
               }
            }

            Iterator<EntityParticleEmitter> emitters = this.privateEmitters.keySet().iterator();

            while (emitters.hasNext()) {
               EntityParticleEmitter emitter = emitters.next();
               if (emitter.isDead || !this.privateTicked.containsKey(emitter)) {
                  emitters.remove();
               }
            }

            if (this.privateEmitters.isEmpty() && !this.weather.rainParticlesDiffer() && !CameraVisualState.freecam(this.mc) && this.sameLayers()) {
               for (List<EntityFX>[] layer : this.baseline) {
                  for (List<EntityFX> layerParticles : layer) {
                     layerParticles.clear();
                  }
               }

               this.active = false;
               this.privateParticles.clear();
            }
         } finally {
            this.updating = false;
            this.privateTicked.clear();
            this.dead.clear();
         }
      }
   }

   private boolean sameLayers() {
      List<EntityFX>[][] actual = this.access().ravenstream$getLayers();

      for (int layer = 0; layer < 4; layer++) {
         for (int alpha = 0; alpha < 2; alpha++) {
            List<EntityFX> left = actual[layer][alpha];
            List<EntityFX> right = this.baseline[layer][alpha];
            if (left.size() != right.size()) {
               return false;
            }

            for (int index = 0; index < left.size(); index++) {
               if (left.get(index) != right.get(index)) {
                  return false;
               }
            }
         }
      }

      return true;
   }

   @Override
   public void close() {
      this.endRender();
      if (this.active && this.world == this.mc.theWorld && this.renderer == this.mc.effectRenderer) {
         Iterator<EntityParticleEmitter> iterator = this.access().ravenstream$getEmitters().iterator();

         while (iterator.hasNext()) {
            if (this.privateEmitters.containsKey(iterator.next())) {
               iterator.remove();
            }
         }

         List<EntityFX>[][] actual = this.access().ravenstream$getLayers();

         for (int layer = 0; layer < 4; layer++) {
            for (int alpha = 0; alpha < 2; alpha++) {
               actual[layer][alpha].clear();
               actual[layer][alpha].addAll(this.baseline[layer][alpha]);
            }
         }
      }

      this.reset();
   }
}
