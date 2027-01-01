package io.github.raveninjection.client.stream;

import com.google.gson.internal.UnsafeAllocator;
import io.github.raveninjection.client.platform.ReflectionAccess;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.lang.reflect.Field;
import java.util.Random;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;

final class ServerWeatherProjection implements AutoCloseable {
   private static final Field RANDOM = ReflectionAccess.findField(World.class, "rand", "field_73012_v");
   private static final Field PROVIDER = ReflectionAccess.findField(World.class, "provider", "field_73011_w");
   private static final Field RAIN = ReflectionAccess.findField(World.class, "rainingStrength", "field_73004_o");
   private static final Field PREVIOUS_RAIN = ReflectionAccess.findField(World.class, "prevRainingStrength", "field_73003_n");
   private static final Field THUNDER = ReflectionAccess.findField(World.class, "thunderingStrength", "field_73017_q");
   private static final Field PREVIOUS_THUNDER = ReflectionAccess.findField(World.class, "prevThunderingStrength", "field_73018_p");
   private ServerWeatherProjection.WeatherWorld mirror;
   private Thread owner;
   private volatile ServerWeatherProjection.Snapshot latest;
   private long sequence;

   ServerWeatherProjection(World source) throws Exception {
      if (source.isRemote) {
         throw new IllegalArgumentException("Server weather needs a server world");
      }

      if (source.rand.getClass() != Random.class) {
         throw new IllegalArgumentException("Server weather cannot isolate this random implementation");
      }

      ServerWeatherProjection.WeatherWorld created = UnsafeAllocator.INSTANCE.newInstance(ServerWeatherProjection.WeatherWorld.class);
      created.initialize(new WorldInfo(source.getWorldInfo()));
      RANDOM.set(created, copy(source.rand));
      PROVIDER.set(created, source.provider);
      RAIN.setFloat(created, RAIN.getFloat(source));
      PREVIOUS_RAIN.setFloat(created, PREVIOUS_RAIN.getFloat(source));
      THUNDER.setFloat(created, THUNDER.getFloat(source));
      PREVIOUS_THUNDER.setFloat(created, PREVIOUS_THUNDER.getFloat(source));
      this.mirror = created;
      this.latest = new ServerWeatherProjection.Snapshot(created, this.sequence);
   }

   private static Random copy(Random source) throws Exception {
      ByteArrayOutputStream bytes = new ByteArrayOutputStream(128);

      try (ObjectOutputStream output = new ObjectOutputStream(bytes)) {
         output.writeObject(source);
      }

      try (ObjectInputStream objectInputStream = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
         Object result = objectInputStream.readObject();
         if (result.getClass() != Random.class) {
            throw new IllegalStateException("The server random snapshot has an unexpected type");
         } else {
            return (Random)result;
         }
      }
   }

   private void requireOwner() {
      if (this.mirror == null) {
         throw new IllegalStateException("Server weather projection is closed");
      }

      Thread current = Thread.currentThread();
      if (this.owner == null) {
         this.owner = current;
      } else if (this.owner != current) {
         throw new IllegalStateException("Server weather updates belong to another thread");
      }
   }

   synchronized void advance() throws Exception {
      this.requireOwner();
      this.mirror.advance();
      this.latest = new ServerWeatherProjection.Snapshot(this.mirror, ++this.sequence);
   }

   synchronized void authoritative(WorldInfo source) throws Exception {
      this.authoritative(source, 0);
   }

   synchronized void authoritative(WorldInfo source, int kind) throws Exception {
      this.requireOwner();
      if (kind >= 0 && kind <= 5) {
         WorldInfo target = this.mirror.getWorldInfo();
         if (kind == 0 || kind == 1) {
            target.setRaining(source.isRaining());
         }

         if (kind == 0 || kind == 2) {
            target.setThundering(source.isThundering());
         }

         if (kind == 0 || kind == 3) {
            target.setRainTime(source.getRainTime());
         }

         if (kind == 0 || kind == 4) {
            target.setThunderTime(source.getThunderTime());
         }

         if (kind == 0 || kind == 5) {
            target.setCleanWeatherTime(source.getCleanWeatherTime());
         }

         this.latest = new ServerWeatherProjection.Snapshot(this.mirror, this.sequence);
      } else {
         throw new IllegalArgumentException("Unknown server weather field");
      }
   }

   ServerWeatherProjection.Snapshot snapshot() {
      return this.latest;
   }

   @Override
   public synchronized void close() {
      this.mirror = null;
      this.owner = null;
   }

   static final class Snapshot {
      final long sequence;
      final int clearTicks;
      final int rainTicks;
      final int thunderTicks;
      final boolean raining;
      final boolean thundering;
      final float previousRain;
      final float rain;
      final float previousThunder;
      final float thunder;

      Snapshot(ServerWeatherProjection.WeatherWorld world, long sequence) throws IllegalAccessException {
         WorldInfo info = world.getWorldInfo();
         this.sequence = sequence;
         this.clearTicks = info.getCleanWeatherTime();
         this.rainTicks = info.getRainTime();
         this.thunderTicks = info.getThunderTime();
         this.raining = info.isRaining();
         this.thundering = info.isThundering();
         this.previousRain = ServerWeatherProjection.PREVIOUS_RAIN.getFloat(world);
         this.rain = ServerWeatherProjection.RAIN.getFloat(world);
         this.previousThunder = ServerWeatherProjection.PREVIOUS_THUNDER.getFloat(world);
         this.thunder = ServerWeatherProjection.THUNDER.getFloat(world);
      }
   }

   private static final class WeatherWorld extends World {
      private WeatherWorld() {
         super(null, null, null, null, false);
         throw new IllegalStateException("The weather mirror must not construct a world");
      }

      void initialize(WorldInfo value) {
         this.worldInfo = value;
      }

      void advance() {
         super.updateWeather();
      }

      @Override
      protected IChunkProvider createChunkProvider() {
         throw new IllegalStateException("The weather mirror cannot create chunks");
      }

      @Override
      protected int getRenderDistanceChunks() {
         throw new IllegalStateException("The weather mirror cannot render chunks");
      }
   }
}
