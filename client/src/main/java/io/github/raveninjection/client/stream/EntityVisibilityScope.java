package io.github.raveninjection.client.stream;

import io.github.raveninjection.client.platform.ReflectionAccess;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.ClassInheritanceMultiMap;
import net.minecraft.world.chunk.Chunk;

final class EntityVisibilityScope implements AutoCloseable {
   private final Field map = ReflectionAccess.findField(ClassInheritanceMultiMap.class, "map", "field_180218_a");
   private final Field values = ReflectionAccess.findField(ClassInheritanceMultiMap.class, "values", "field_181745_e");
   private final Field knownKeys = ReflectionAccess.findField(ClassInheritanceMultiMap.class, "knownKeys", "field_180216_b");
   private final IdentityHashMap<Object, Boolean> hidden = new IdentityHashMap<>();
   private final IdentityHashMap<List<?>, RenderListScope<Object>> scopes = new IdentityHashMap<>();
   private final IdentityHashMap<Class<?>, List<?>> keys = new IdentityHashMap<>();
   private final ArrayList<RenderListScope<Object>> entered = new ArrayList<>();
   private Object bucket;
   private Map<Class<?>, List<Object>> types;
   private List<Object> all;
   private Set<Class<?>> known;
   private boolean active;

   void begin(WorldClient world, Entity entity) throws Exception {
      if (this.active) {
         throw new IllegalStateException("Nested clean entity scope");
      }

      if (world != null && entity != null && entity.worldObj == world) {
         Object current = null;
         if (entity.addedToChunk) {
            Chunk chunk = world.getChunkFromChunkCoords(entity.chunkCoordX, entity.chunkCoordZ);
            ClassInheritanceMultiMap<Entity>[] groups = chunk.getEntityLists();
            int section = Math.max(0, Math.min(groups.length - 1, entity.chunkCoordY));
            current = groups[section];
         }

         this.beginLists(world.loadedEntityList, world.playerEntities, current, entity);
      }
   }

   void beginLists(List<?> loaded, List<?> players, Object current, Object entity) throws Exception {
      if (this.active) {
         throw new IllegalStateException("Nested clean entity scope");
      }

      if (this.bucket != current) {
         this.scopes.clear();
         this.bucket = current;
      }

      this.hidden.clear();
      this.hidden.put(entity, Boolean.TRUE);
      this.keys.clear();
      this.entered.clear();
      this.active = true;

      try {
         this.enter((List<Object>)loaded);
         this.enter((List<Object>)players);
         if (current != null) {
            this.types = (Map<Class<?>, List<Object>>)this.map.get(current);
            this.all = (List<Object>)this.values.get(current);
            this.known = (Set<Class<?>>)this.knownKeys.get(current);

            for (Entry<Class<?>, List<Object>> entry : this.types.entrySet()) {
               this.keys.put(entry.getKey(), entry.getValue());
            }

            this.enter(this.all);

            for (List<Object> list : this.types.values()) {
               this.enter(list);
            }
         }
      } catch (Throwable failure) {
         this.close();
         throw failure;
      }
   }

   private void enter(List<Object> list) {
      boolean present = false;

      for (int index = 0; index < list.size(); index++) {
         if (this.hidden.containsKey(list.get(index))) {
            present = true;
            break;
         }
      }

      if (present) {
         RenderListScope<Object> scope = this.scopes.get(list);
         if (scope == null) {
            scope = new RenderListScope<>();
            this.scopes.put(list, scope);
         }

         if (!this.entered.contains(scope)) {
            scope.begin(list, this.hidden);
            this.entered.add(scope);
         }
      }
   }

   @Override
   public void close() {
      if (this.active) {
         try {
            for (int index = this.entered.size() - 1; index >= 0; index--) {
               this.entered.get(index).close();
            }

            if (this.types != null) {
               for (Class<?> type : this.known) {
                  if (!this.keys.containsKey(type)) {
                     List<Object> list = this.types.get(type);
                     if (list != null) {
                        list.clear();
                     }

                     for (int index = 0; index < this.all.size(); index++) {
                        Object value = this.all.get(index);
                        if (type.isInstance(value)) {
                           if (list == null) {
                              list = new ArrayList<>();
                              this.types.put(type, list);
                           }

                           list.add(value);
                        }
                     }
                  }
               }
            }
         } finally {
            this.active = false;
            this.hidden.clear();
            this.entered.clear();
            this.keys.clear();
            this.types = null;
            this.all = null;
            this.known = null;
         }
      }
   }

   void reset() {
      this.close();
      this.scopes.clear();
      this.bucket = null;
   }
}
