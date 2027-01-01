package keystrokesmod.script;

import io.github.raveninjection.client.platform.ReflectionAccess;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.World;

public final class ClientEntityManager {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static final Map<Entity, ClientEntityManager.ClientEntity> clientEntities = new IdentityHashMap<>();
   private static final Map<String, String> aliases = new HashMap<>();
   private static int nextEntityId = -1;
   private static volatile boolean accepting = true;

   private ClientEntityManager() {
   }

   public static keystrokesmod.script.model.Entity spawnMob(String type, double x, double y, double z) {
      return !accepting ? null : callOnClientThread(() -> spawnMobNow(type, x, y, z), null);
   }

   public static boolean removeClientEntity(keystrokesmod.script.model.Entity entity) {
      return callOnClientThread(() -> removeClientEntityNow(entity), false);
   }

   public static void clearClientEntities() {
      callOnClientThread(() -> {
         clearClientEntitiesNow();
         return true;
      }, false);
   }

   public static void shutdown() {
      accepting = false;
      if (mc.isCallingFromMinecraftThread()) {
         clearClientEntitiesNow();
      } else {
         try {
            mc.addScheduledTask(() -> {
               clearClientEntitiesNow();
               return true;
            }).get();
         } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Client entity cleanup was interrupted", failure);
         } catch (Exception failure) {
            throw new IllegalStateException("Client entity cleanup failed", failure);
         }
      }
   }

   private static keystrokesmod.script.model.Entity spawnMobNow(String type, double x, double y, double z) {
      WorldClient world = mc.theWorld;
      String entityName = resolveEntityName(type);
      if (accepting && world != null && entityName != null) {
         Entity entity = EntityList.createEntityByName(entityName, world);
         if (!(entity instanceof EntityLivingBase)) {
            return null;
         }

         int entityId = allocateEntityId(world);
         entity.setPositionAndRotation(x, y, z, 0.0F, 0.0F);
         world.addEntityToWorld(entityId, entity);
         clientEntities.put(entity, new ClientEntityManager.ClientEntity(world, entity, entityId));
         return keystrokesmod.script.model.Entity.convert(entity);
      } else {
         return null;
      }
   }

   private static boolean removeClientEntityNow(keystrokesmod.script.model.Entity entity) {
      if (entity != null && entity.entity != null) {
         ClientEntityManager.ClientEntity clientEntity = clientEntities.remove(entity.entity);
         if (clientEntity == null) {
            return false;
         }

         removeFromWorld(clientEntity);
         return true;
      } else {
         return false;
      }
   }

   private static void clearClientEntitiesNow() {
      List<ClientEntityManager.ClientEntity> entities = new ArrayList<>(clientEntities.values());
      clientEntities.clear();

      for (ClientEntityManager.ClientEntity entity : entities) {
         removeFromWorld(entity);
      }

      nextEntityId = -1;
   }

   private static void removeFromWorld(ClientEntityManager.ClientEntity clientEntity) {
      Entity entity = clientEntity.entity;
      if (clientEntity.world.getEntityByID(clientEntity.entityId) == clientEntity.entity) {
         clientEntity.world.removeEntityFromWorld(clientEntity.entityId);
      }

      int originalId = entity.getEntityId();

      try {
         for (String name : new String[]{"entityList", "entitySpawnQueue"}) {
            Object value = ReflectionAccess.findField(WorldClient.class, name).get(clientEntity.world);
            removeIdentity((Collection<?>)value, entity);
         }

         Object pending = ReflectionAccess.findField(World.class, "unloadedEntityList").get(clientEntity.world);
         removeIdentity((Collection<?>)pending, entity);
         if (clientEntity.world.getEntityByID(originalId) != null) {
            int temporary;
            do {
               temporary = allocateEntityId(clientEntity.world);
            } while (loadedId(clientEntity.world, temporary));

            entity.setEntityId(temporary);
         }

         clientEntity.world.removePlayerEntityDangerously(entity);
      } catch (IllegalAccessException failure) {
         throw new IllegalStateException("Cannot remove a client-created entity", failure);
      } finally {
         entity.setEntityId(originalId);
      }
   }

   private static void removeIdentity(Collection<?> values, Object entity) {
      Iterator<?> iterator = values.iterator();

      while (iterator.hasNext()) {
         if (iterator.next() == entity) {
            iterator.remove();
         }
      }
   }

   private static boolean loadedId(WorldClient world, int id) {
      for (Entity entity : world.loadedEntityList) {
         if (entity.getEntityId() == id) {
            return true;
         }
      }

      return false;
   }

   private static int allocateEntityId(WorldClient world) {
      while (world.getEntityByID(nextEntityId) != null) {
         decrementEntityId();
      }

      int entityId = nextEntityId;
      decrementEntityId();
      return entityId;
   }

   private static void decrementEntityId() {
      nextEntityId = nextEntityId == Integer.MIN_VALUE ? -1 : nextEntityId - 1;
   }

   private static String resolveEntityName(String type) {
      if (type != null && !type.trim().isEmpty()) {
         String normalizedType = normalize(type);
         String alias = aliases.get(normalizedType);
         if (alias != null) {
            return alias;
         }

         for (String entityName : EntityList.stringToClassMapping.keySet()) {
            if (normalize(entityName).equals(normalizedType)) {
               return entityName;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private static String normalize(String value) {
      String normalized = value.trim().toLowerCase(Locale.ROOT);
      if (normalized.startsWith("minecraft:")) {
         normalized = normalized.substring("minecraft:".length());
      }

      return normalized.replace("_", "").replace("-", "").replace(" ", "");
   }

   private static <T> T callOnClientThread(Callable<T> callable, T fallback) {
      try {
         return (T)(mc.isCallingFromMinecraftThread() ? callable.call() : mc.addScheduledTask(callable).get());
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
         return fallback;
      } catch (Exception e) {
         return fallback;
      }
   }

   static {
      aliases.put("wither", "WitherBoss");
      aliases.put("irongolem", "VillagerGolem");
      aliases.put("snowgolem", "SnowMan");
      aliases.put("mooshroom", "MushroomCow");
      aliases.put("zombiepigman", "PigZombie");
      aliases.put("magmacube", "LavaSlime");
      aliases.put("ocelot", "Ozelot");
      aliases.put("horse", "EntityHorse");
   }

   private static final class ClientEntity {
      private final WorldClient world;
      private final Entity entity;
      private final int entityId;

      ClientEntity(WorldClient world, Entity entity, int entityId) {
         this.world = world;
         this.entity = entity;
         this.entityId = entityId;
      }
   }
}
