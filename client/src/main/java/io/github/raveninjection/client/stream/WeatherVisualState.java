package io.github.raveninjection.client.stream;

import io.github.raveninjection.client.platform.ReflectionAccess;
import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.Iterator;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.world.Weather;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.network.play.server.S03PacketTimeUpdate;
import net.minecraft.network.play.server.S2BPacketChangeGameState;
import net.minecraft.world.World;
import net.minecraft.world.storage.WorldInfo;

final class WeatherVisualState implements AutoCloseable {
   private final Minecraft mc;
   final RainParticleState particles;
   private final Field rain = ReflectionAccess.findField(World.class, "rainingStrength", "field_73004_o");
   private final Field previousRain = ReflectionAccess.findField(World.class, "prevRainingStrength", "field_73003_n");
   private final Field thunder = ReflectionAccess.findField(World.class, "thunderingStrength", "field_73017_q");
   private final Field previousThunder = ReflectionAccess.findField(World.class, "prevThunderingStrength", "field_73018_p");
   private final Field skylight = ReflectionAccess.findField(World.class, "skylightSubtracted", "field_73008_k");
   private final Field moduleWorld;
   private final Field savedTime;
   private final IdentityHashMap<Entity, Boolean> beforeLightning = new IdentityHashMap<>();
   private final IdentityHashMap<Entity, Boolean> privateLightning = new IdentityHashMap<>();
   private final RenderListScope<Entity> lightningScope = new RenderListScope<>();
   private WorldClient world;
   private WorldClient scopedWorld;
   private WorldInfo scopedInfo;
   private boolean initialized;
   private boolean timeChanged;
   private boolean rainChanged;
   private boolean lightningChanged;
   private boolean captureLightning;
   private boolean baselineCycle;
   private boolean baselineRaining;
   private boolean baselineThundering;
   private boolean scoped;
   private long baselineTime;
   private long baselineTotal;
   private long privateTime;
   private float baselineRain;
   private float baselinePreviousRain;
   private float baselineThunder;
   private float baselinePreviousThunder;
   private float privateRain;
   private float privatePreviousRain;
   private float privateThunder;
   private float privatePreviousThunder;
   private boolean privateRaining;
   private boolean privateThundering;
   private int privateSkylight;
   private int baselineFlash;
   private int privateFlash;
   private EntityLightningBolt updatingBolt;
   private ServerWeatherTracker server;
   private long serverTotal;

   WeatherVisualState(Minecraft mc) throws Exception {
      this.mc = mc;
      this.moduleWorld = Weather.class.getDeclaredField("weatherWorld");
      this.savedTime = Weather.class.getDeclaredField("savedTime");
      this.moduleWorld.setAccessible(true);
      this.savedTime.setAccessible(true);
      this.particles = new RainParticleState(mc, this);
   }

   private void sync() throws Exception {
      if (this.world != this.mc.theWorld) {
         if (this.scoped) {
            throw new IllegalStateException("The world changed during clean weather rendering");
         }

         this.world = this.mc.theWorld;
         this.initialized = this.timeChanged = this.rainChanged = this.lightningChanged = this.captureLightning = false;
         this.beforeLightning.clear();
         this.privateLightning.clear();
         this.updatingBolt = null;
         this.particles.reset();
      }

      if (!this.initialized && this.world != null) {
         this.baselineTime = this.world.getWorldTime();
         this.baselineTotal = this.world.getTotalWorldTime();
         this.baselineCycle = this.world.getGameRules().getBoolean("doDaylightCycle");
         this.readRain();
         this.baselineFlash = this.world.getLastLightningBolt();
         this.initialized = true;
      }
   }

   private void readRain() throws Exception {
      this.baselineRaining = this.world.getWorldInfo().isRaining();
      this.baselineThundering = this.world.getWorldInfo().isThundering();
      this.baselineRain = this.rain.getFloat(this.world);
      this.baselinePreviousRain = this.previousRain.getFloat(this.world);
      this.baselineThunder = this.thunder.getFloat(this.world);
      this.baselinePreviousThunder = this.previousThunder.getFloat(this.world);
   }

   void prepareParticleState() throws Exception {
      this.sync();
   }

   void serverTracker(ServerWeatherTracker value) {
      this.server = value;
   }

   void serverSnapshot(WorldClient expected, ServerWeatherProjection.Snapshot value, long total) throws Exception {
      this.sync();
      if (this.world != null && this.world == expected) {
         this.baselineRaining = value.raining;
         this.baselineThundering = value.thundering;
         this.baselineRain = this.baselinePreviousRain = value.rain;
         this.baselineThunder = this.baselinePreviousThunder = value.thunder;
         this.serverTotal = total;
         this.rainChanged = true;
      }
   }

   void beforeModules() throws Exception {
      if (this.server != null) {
         this.server.clientTick();
      }

      this.sync();
      if (this.world != null) {
         if (!this.timeChanged) {
            this.baselineTime = this.world.getWorldTime();
            this.baselineTotal = this.world.getTotalWorldTime();
            this.baselineCycle = this.world.getGameRules().getBoolean("doDaylightCycle");
         }

         if (!this.rainChanged) {
            this.readRain();
         }

         this.beforeLightning.clear();
         Weather module = ModuleManager.weather;
         this.captureLightning = module != null && module.isEnabled() && module.lightning.getInput() != 0.0;
         if (this.captureLightning || !this.privateLightning.isEmpty()) {
            for (Entity entity : this.world.weatherEffects) {
               this.beforeLightning.put(entity, Boolean.TRUE);
            }
         }

         if (this.lightningChanged) {
            this.pruneLightning();
         }
      }
   }

   void afterModules() throws Exception {
      this.sync();
      Weather module = ModuleManager.weather;
      if (this.world != null && this.captureLightning) {
         for (Entity entity : this.world.weatherEffects) {
            if (entity instanceof EntityLightningBolt && !this.beforeLightning.containsKey(entity)) {
               this.privateLightning.put(entity, Boolean.TRUE);
               this.lightningChanged = true;
            }
         }
      }

      this.captureLightning = false;
      this.beforeLightning.clear();
      if (this.world != null && module != null && module.isEnabled()) {
         if (module.time.getInput() != 0.0) {
            this.timeChanged = true;
         }

         if (module.rain.isToggled()) {
            this.rainChanged = true;
         }
      }
   }

   void appliedTime(S03PacketTimeUpdate packet) throws Exception {
      this.sync();
      if (this.world != null) {
         this.baselineTime = packet.getWorldTime() < 0L ? -packet.getWorldTime() : packet.getWorldTime();
         this.baselineCycle = packet.getWorldTime() >= 0L;
         this.baselineTotal = packet.getTotalWorldTime();
      }
   }

   void consumedTime(WorldClient expectedWorld, long total, long time) throws Exception {
      this.sync();
      Weather module = ModuleManager.weather;
      if (this.world == expectedWorld
         && this.world != null
         && module != null
         && module.isEnabled()
         && module.time.getInput() != 0.0
         && this.moduleWorld.get(module) == this.world
         && this.savedTime.getLong(module) == time
         && this.world.getTotalWorldTime() == total) {
         this.baselineTime = time < 0L ? -time : time;
         this.baselineCycle = time >= 0L;
         this.baselineTotal = total;
      }
   }

   void appliedRain(S2BPacketChangeGameState packet) throws Exception {
      this.sync();
      if (this.world != null) {
         if (this.server == null || !this.server.owns(this.world)) {
            int type = packet.getGameState();
            if (type == 1 || type == 2) {
               this.baselineRaining = this.world.getWorldInfo().isRaining();
               this.baselineRain = this.rain.getFloat(this.world);
               this.baselinePreviousRain = this.previousRain.getFloat(this.world);
            } else if (type == 7) {
               this.baselineRain = this.rain.getFloat(this.world);
               this.baselinePreviousRain = this.previousRain.getFloat(this.world);
            } else if (type == 8) {
               this.baselineThunder = this.thunder.getFloat(this.world);
               this.baselinePreviousThunder = this.previousThunder.getFloat(this.world);
            }
         }
      }
   }

   private long time() {
      long elapsed = this.world.getTotalWorldTime() - this.baselineTotal;
      return this.baselineTime + (this.baselineCycle && elapsed > 0L ? elapsed : 0L);
   }

   EntityLightningBolt lightningTick(EntityLightningBolt next) throws Exception {
      this.sync();
      EntityLightningBolt previous = this.updatingBolt;
      this.updatingBolt = next;
      return previous;
   }

   void flash(World candidate, int value) throws Exception {
      this.sync();
      if (candidate == this.world && this.world != null) {
         if (this.updatingBolt != null && this.privateLightning.containsKey(this.updatingBolt)) {
            this.lightningChanged = true;
         } else if (this.updatingBolt == null && value >= 0 && value == this.world.getLastLightningBolt() - 1) {
            this.baselineFlash = Math.max(0, this.baselineFlash - 1);
         } else {
            this.baselineFlash = value;
         }
      }
   }

   private void pruneLightning() {
      Iterator<Entity> iterator = this.privateLightning.keySet().iterator();

      while (iterator.hasNext()) {
         if (!this.beforeLightning.containsKey(iterator.next())) {
            iterator.remove();
         }
      }

      if (this.privateLightning.isEmpty() && this.baselineFlash == 0 && this.world.getLastLightningBolt() == 0) {
         this.lightningChanged = false;
      }
   }

   boolean requiresReplay() throws Exception {
      this.sync();
      if (this.world == null) {
         return false;
      }

      if (this.particles.active()) {
         return true;
      }

      if (!this.lightningChanged || this.privateLightning.isEmpty() && this.baselineFlash == this.world.getLastLightningBolt()) {
         if (!this.timeChanged && !this.rainChanged) {
            return false;
         } else {
            return this.timeChanged && this.time() != this.world.getWorldTime()
               ? true
               : this.rainChanged
                  && (
                     this.baselineRaining != this.world.getWorldInfo().isRaining()
                        || this.baselineThundering != this.world.getWorldInfo().isThundering()
                        || this.baselineRain != this.rain.getFloat(this.world)
                        || this.baselinePreviousRain != this.previousRain.getFloat(this.world)
                        || this.baselineThunder != this.thunder.getFloat(this.world)
                        || this.baselinePreviousThunder != this.previousThunder.getFloat(this.world)
                  );
         }
      } else {
         return true;
      }
   }

   void begin(float partial) throws Exception {
      this.sync();
      if (this.scoped) {
         throw new IllegalStateException("Nested clean weather scope");
      }

      if (this.world != null && (this.timeChanged || this.rainChanged || this.lightningChanged || this.particles.active())) {
         this.scopedWorld = this.world;
         this.scopedInfo = this.world.getWorldInfo();
         this.privateTime = this.scopedInfo.getWorldTime();
         this.privateRain = this.rain.getFloat(this.world);
         this.privatePreviousRain = this.previousRain.getFloat(this.world);
         this.privateThunder = this.thunder.getFloat(this.world);
         this.privatePreviousThunder = this.previousThunder.getFloat(this.world);
         this.privateRaining = this.scopedInfo.isRaining();
         this.privateThundering = this.scopedInfo.isThundering();
         this.privateSkylight = this.skylight.getInt(this.world);
         this.privateFlash = this.world.getLastLightningBolt();
         this.scoped = true;

         try {
            this.particles.beginRender();
            if (this.lightningChanged) {
               this.lightningScope.begin(this.world.weatherEffects, this.privateLightning);
               this.world.setLastLightningBolt(this.baselineFlash);
            }

            if (this.timeChanged) {
               this.scopedInfo.setWorldTime(this.time());
            }

            if (this.rainChanged) {
               this.scopedInfo.setRaining(this.baselineRaining);
               this.scopedInfo.setThundering(this.baselineThundering);
               this.rain.setFloat(this.world, this.baselineRain);
               this.previousRain.setFloat(this.world, this.baselinePreviousRain);
               this.thunder.setFloat(this.world, this.baselineThunder);
               this.previousThunder.setFloat(this.world, this.baselinePreviousThunder);
            }

            if (this.timeChanged || this.rainChanged) {
               this.skylight.setInt(this.world, this.world.calculateSkylightSubtracted(partial));
            }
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
               this.lightningScope.close();
            } finally {
               this.scopedWorld.setLastLightningBolt(this.privateFlash);
               this.scopedInfo.setWorldTime(this.privateTime);
               this.scopedInfo.setRaining(this.privateRaining);
               this.scopedInfo.setThundering(this.privateThundering);
               this.rain.setFloat(this.scopedWorld, this.privateRain);
               this.previousRain.setFloat(this.scopedWorld, this.privatePreviousRain);
               this.thunder.setFloat(this.scopedWorld, this.privateThunder);
               this.previousThunder.setFloat(this.scopedWorld, this.privatePreviousThunder);
               this.skylight.setInt(this.scopedWorld, this.privateSkylight);
            }
         } finally {
            try {
               this.particles.endRender();
            } finally {
               this.scoped = false;
               this.scopedWorld = null;
               this.scopedInfo = null;
            }
         }
      }
   }

   boolean rainParticlesDiffer() throws Exception {
      this.sync();
      return this.world != null && this.rainChanged && this.baselineRain != this.rain.getFloat(this.world);
   }

   @Override
   public void close() {
      try {
         this.restore();
      } catch (Exception failure) {
         throw new IllegalStateException("Could not restore private weather", failure);
      } finally {
         this.particles.close();
         this.world = null;
         this.initialized = this.timeChanged = this.rainChanged = this.lightningChanged = this.captureLightning = false;
         this.privateLightning.clear();
         this.beforeLightning.clear();
         this.updatingBolt = null;
      }
   }
}
