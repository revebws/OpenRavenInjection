package io.github.raveninjection.client.stream;

import io.github.raveninjection.client.runtime.WeatherRuntime;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldInfo;

final class ServerWeatherTracker implements WeatherRuntime.Observer, AutoCloseable {
   private final Minecraft mc;
   private final Map<World, ServerWeatherTracker.Binding> worlds = new IdentityHashMap<>();
   private final Map<WorldInfo, ServerWeatherTracker.Binding> infos = new IdentityHashMap<>();
   private final ThreadLocal<ServerWeatherTracker.Binding> updating = new ThreadLocal<>();
   private volatile boolean active;
   private volatile boolean closed;
   private volatile Throwable failure;
   private MinecraftServer observedServer;
   private WorldClient observedClient;
   private WeatherVisualState visual;

   ServerWeatherTracker(Minecraft mc) {
      this.mc = mc;
   }

   void attach(WeatherVisualState value) {
      this.visual = value;
   }

   void healthy() {
      if (this.failure != null) {
         throw new IllegalStateException("Independent server weather stopped", this.failure);
      }
   }

   @Override
   public void failed(Throwable value) {
      if (!this.closed) {
         this.failure = value;
         StreamRenderer.viewFailed(value);
      }
   }

   private ServerWeatherTracker.Binding find(World world) {
      if (this.active && !this.closed) {
         synchronized (this.worlds) {
            return this.worlds.get(world);
         }
      } else {
         return null;
      }
   }

   @Override
   public void beforeServerRain(WorldServer world) throws Exception {
      if (!this.closed) {
         if (!this.mc.isCallingFromMinecraftThread()) {
            throw new IllegalStateException("Weather activation must originate on the client thread");
         }

         this.clientTick();
         MinecraftServer server = this.mc.getIntegratedServer();
         WorldClient client = this.mc.theWorld;
         if (server != null && client != null && world.getMinecraftServer() == server) {
            ServerWeatherTracker.Binding binding = this.find(world);
            if (binding == null) {
               AtomicReference<ServerWeatherTracker.Binding> created = new AtomicReference<>();
               Future<?> task = server.addScheduledTask(() -> {
                  try {
                     if (this.closed) {
                        return;
                     }

                     ServerWeatherProjection projection = new ServerWeatherProjection(world);
                     ServerWeatherTracker.Binding value = new ServerWeatherTracker.Binding(this, world, server, client, projection, Thread.currentThread());
                     synchronized (this.worlds) {
                        if (this.closed) {
                           projection.close();
                           return;
                        }

                        this.worlds.put(world, value);
                        synchronized (this.infos) {
                           this.infos.put(world.getWorldInfo(), value);
                        }

                        this.active = true;
                     }

                     created.set(value);
                  } catch (Throwable error) {
                     this.failed(error);
                  }
               });

               try {
                  task.get(2L, TimeUnit.SECONDS);
               } catch (Exception error) {
                  task.cancel(false);
                  throw error;
               }

               this.healthy();
               binding = created.get();
               if (binding == null) {
                  if (this.closed) {
                     return;
                  }

                  throw new IllegalStateException("The server did not capture its original weather");
               }
            }

            binding.client = client;
            this.apply(binding);
         }
      }
   }

   void clientTick() {
      MinecraftServer server = this.mc.getIntegratedServer();
      WorldClient client = this.mc.theWorld;
      if (server != null && server.isServerStopped()) {
         server = null;
      }

      if (server != this.observedServer || client != this.observedClient) {
         this.observedServer = server;
         this.observedClient = client;
         ArrayList<ServerWeatherTracker.Binding> removed = new ArrayList<>();
         synchronized (this.worlds) {
            Iterator<ServerWeatherTracker.Binding> iterator = this.worlds.values().iterator();

            while (iterator.hasNext()) {
               ServerWeatherTracker.Binding value = iterator.next();
               boolean retained = false;
               if (server == value.server && server != null && server.worldServers != null) {
                  for (WorldServer candidate : server.worldServers) {
                     if (candidate == value.world) {
                        retained = true;
                        break;
                     }
                  }
               }

               if (!retained) {
                  iterator.remove();
                  removed.add(value);
               }
            }

            synchronized (this.infos) {
               for (ServerWeatherTracker.Binding value : removed) {
                  this.infos.remove(value.world.getWorldInfo());
               }
            }

            this.active = !this.worlds.isEmpty();
         }

         for (ServerWeatherTracker.Binding value : removed) {
            value.projection.close();
         }
      }
   }

   Object begin(World world) throws Exception {
      ServerWeatherTracker.Binding binding = this.find(world);
      if (binding == null) {
         return null;
      }

      if (Thread.currentThread() != binding.owner) {
         throw new IllegalStateException("Server weather moved to another thread");
      }

      if (this.updating.get() != null) {
         throw new IllegalStateException("Nested source weather update");
      }

      this.updating.set(binding);

      try {
         binding.projection.advance();
         binding.latest = new ServerWeatherTracker.Frame(binding.projection.snapshot(), world.getTotalWorldTime());
         return binding;
      } catch (Throwable error) {
         this.updating.remove();
         throw error;
      }
   }

   void end(Object token) {
      if (token != null) {
         ServerWeatherTracker.Binding binding = (ServerWeatherTracker.Binding)token;

         try {
            if (this.updating.get() != binding) {
               throw new IllegalStateException("Server weather scope changed");
            }

            this.publish(binding);
         } finally {
            this.updating.remove();
         }
      }
   }

   static void finish(Object token) {
      ServerWeatherTracker.Binding binding = (ServerWeatherTracker.Binding)token;

      try {
         binding.tracker.end(token);
      } catch (Throwable error) {
         binding.tracker.failed(error);
      }
   }

   void authoritative(WorldInfo info, int kind) throws Exception {
      if (this.active && !this.closed) {
         ServerWeatherTracker.Binding binding;
         synchronized (this.infos) {
            binding = this.infos.get(info);
         }

         if (binding != null && Thread.currentThread() == binding.owner && this.updating.get() != binding) {
            binding.projection.authoritative(info, kind);
         }
      }
   }

   private void publish(ServerWeatherTracker.Binding binding) {
      if (!this.closed && binding.queued.compareAndSet(false, true)) {
         this.mc.addScheduledTask(() -> {
            binding.queued.set(false);
            if (!this.closed && this.find(binding.world) == binding) {
               try {
                  this.apply(binding);
               } catch (Throwable error) {
                  this.failed(error);
               }
            }
         });
      }
   }

   private void apply(ServerWeatherTracker.Binding binding) throws Exception {
      if (!this.closed && this.visual != null && this.mc.theWorld == binding.client) {
         ServerWeatherTracker.Frame frame = binding.latest;
         this.visual.serverSnapshot(binding.client, frame.snapshot, frame.serverTotal);
      }
   }

   boolean owns(WorldClient client) {
      if (this.active && !this.closed) {
         synchronized (this.worlds) {
            for (ServerWeatherTracker.Binding value : this.worlds.values()) {
               if (value.client == client) {
                  return true;
               }
            }

            return false;
         }
      } else {
         return false;
      }
   }

   @Override
   public void close() {
      ArrayList<ServerWeatherTracker.Binding> removed;
      synchronized (this.worlds) {
         if (this.closed) {
            return;
         }

         this.closed = true;
         this.active = false;
         removed = new ArrayList<>(this.worlds.values());
         this.worlds.clear();
         synchronized (this.infos) {
            this.infos.clear();
         }
      }

      WeatherRuntime.observe(null);

      for (ServerWeatherTracker.Binding value : removed) {
         value.projection.close();
      }

      this.visual = null;
      this.observedClient = null;
      this.observedServer = null;
   }

   private static final class Binding {
      final ServerWeatherTracker tracker;
      final WorldServer world;
      final MinecraftServer server;
      final ServerWeatherProjection projection;
      final Thread owner;
      final AtomicBoolean queued = new AtomicBoolean();
      volatile WorldClient client;
      volatile ServerWeatherTracker.Frame latest;

      Binding(ServerWeatherTracker tracker, WorldServer world, MinecraftServer server, WorldClient client, ServerWeatherProjection projection, Thread owner) {
         this.tracker = tracker;
         this.world = world;
         this.server = server;
         this.client = client;
         this.projection = projection;
         this.owner = owner;
         this.latest = new ServerWeatherTracker.Frame(projection.snapshot(), world.getTotalWorldTime());
      }
   }

   private static final class Frame {
      final ServerWeatherProjection.Snapshot snapshot;
      final long serverTotal;

      Frame(ServerWeatherProjection.Snapshot snapshot, long serverTotal) {
         this.snapshot = snapshot;
         this.serverTotal = serverTotal;
      }
   }
}
