package io.github.raveninjection.client.stream;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import keystrokesmod.script.ClientEntityManager;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.ClassInheritanceMultiMap;

final class ClientEntityVisibility implements AutoCloseable {
   private final Map<?, ?> managed;
   private final IdentityHashMap<Object, Boolean> hidden = new IdentityHashMap<>();
   private final IdentityHashMap<Entity, ClientEntityVisibility.Entry> entries = new IdentityHashMap<>();
   private final ArrayList<EntityVisibilityScope> entered = new ArrayList<>();
   private final RenderListScope<Object> loaded = new RenderListScope<>();
   private final RenderListScope<Object> players = new RenderListScope<>();
   private boolean scoped;

   ClientEntityVisibility() throws Exception {
      Field field = ClientEntityManager.class.getDeclaredField("clientEntities");
      field.setAccessible(true);
      this.managed = (Map<?, ?>)field.get(null);
   }

   boolean contains(Object entity) {
      return this.managed.containsKey(entity);
   }

   boolean active(WorldClient world) {
      if (world != null && !this.managed.isEmpty()) {
         for (Object value : this.managed.keySet()) {
            if (((Entity)value).worldObj == world) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   void begin(WorldClient world) throws Exception {
      if (this.scoped) {
         throw new IllegalStateException("Nested script entity visibility scope");
      }

      this.hidden.clear();
      this.entered.clear();
      if (world != null) {
         for (Object value : this.managed.keySet()) {
            if (((Entity)value).worldObj == world) {
               this.hidden.put(value, Boolean.TRUE);
            }
         }
      }

      if (this.hidden.isEmpty()) {
         this.prune();
      } else {
         this.scoped = true;

         try {
            this.loaded.begin((List)world.loadedEntityList, (Map)this.hidden);
            this.players.begin((List)world.playerEntities, (Map)this.hidden);

            for (Object value : this.hidden.keySet()) {
               Entity entity = (Entity)value;
               ClientEntityVisibility.Entry entry = this.entries.get(entity);
               if (entry == null) {
                  entry = new ClientEntityVisibility.Entry();
                  this.entries.put(entity, entry);
               }

               Object bucket = null;
               if (entity.addedToChunk) {
                  ClassInheritanceMultiMap<Entity>[] groups = world.getChunkFromChunkCoords(entity.chunkCoordX, entity.chunkCoordZ).getEntityLists();
                  bucket = groups[Math.max(0, Math.min(groups.length - 1, entity.chunkCoordY))];
               }

               entry.scope.beginLists(Collections.emptyList(), Collections.emptyList(), bucket, entity);
               this.entered.add(entry.scope);
            }
         } catch (Throwable failure) {
            this.close();
            throw failure;
         }
      }
   }

   private void prune() {
      Iterator<Map.Entry<Entity, ClientEntityVisibility.Entry>> iterator = this.entries.entrySet().iterator();

      while (iterator.hasNext()) {
         Map.Entry<Entity, ClientEntityVisibility.Entry> value = iterator.next();
         if (!this.managed.containsKey(value.getKey())) {
            value.getValue().scope.reset();
            iterator.remove();
         }
      }
   }

   @Override
   public void close() {
      if (this.scoped) {
         try {
            for (int i = this.entered.size() - 1; i >= 0; i--) {
               this.entered.get(i).close();
            }
         } finally {
            try {
               this.players.close();
            } finally {
               this.loaded.close();
               this.scoped = false;
               this.entered.clear();
               this.hidden.clear();
               this.prune();
            }
         }
      }
   }

   void reset() {
      this.close();

      for (ClientEntityVisibility.Entry entry : this.entries.values()) {
         entry.scope.reset();
      }

      this.entries.clear();
      this.hidden.clear();
   }

   private static final class Entry {
      final EntityVisibilityScope scope = new EntityVisibilityScope();

      Entry() {
      }
   }
}
