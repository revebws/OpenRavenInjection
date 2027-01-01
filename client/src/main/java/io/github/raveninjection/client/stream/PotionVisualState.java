package io.github.raveninjection.client.stream;

import io.github.raveninjection.client.platform.ReflectionAccess;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Map;
import keystrokesmod.lazify.LazifyClient;
import keystrokesmod.module.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

final class PotionVisualState implements AutoCloseable {
   private final Minecraft mc;
   private final Field active = ReflectionAccess.findField(EntityLivingBase.class, "activePotionsMap", "field_70713_bf");
   private final Field duration = ReflectionAccess.findField(PotionEffect.class, "duration", "field_76460_b");
   private final Field splash = ReflectionAccess.findField(PotionEffect.class, "isSplashPotion");
   private final Field portal = ReflectionAccess.findField(Entity.class, "inPortal", "field_71087_bX");
   private final int[] ids = new int[]{Potion.confusion.id, Potion.blindness.id};
   private final PotionEffect[] pending = new PotionEffect[2];
   private final PotionEffect[] shadow = new PotionEffect[2];
   private final PotionEffect[] view = new PotionEffect[2];
   private final int[] captured = new int[2];
   private EntityPlayerSP owner;
   private EntityPlayerSP scopedOwner;
   private WorldClient world;
   private Map<Integer, PotionEffect> scopedEffects;
   private boolean captureOpen;
   private boolean trackingPortal;
   private boolean projectedTick;
   private boolean controlledTick;
   private boolean scoped;
   private final boolean[] inserted = new boolean[2];
   private float cleanPortal;
   private float cleanPrevious;
   private float privatePortal;
   private float privatePrevious;

   PotionVisualState(Minecraft mc) {
      this.mc = mc;
   }

   private void sync() {
      if (this.owner != this.mc.thePlayer || this.world != this.mc.theWorld) {
         if (this.scoped) {
            throw new IllegalStateException("The player changed during clean potion rendering");
         }

         Arrays.fill(this.pending, null);
         Arrays.fill(this.shadow, null);
         Arrays.fill(this.view, null);
         this.owner = this.mc.thePlayer;
         this.world = this.mc.theWorld;
         this.captureOpen = this.trackingPortal = this.projectedTick = this.controlledTick = false;
      }
   }

   private Map<Integer, PotionEffect> effects() throws IllegalAccessException {
      return (Map<Integer, PotionEffect>)this.active.get(this.owner);
   }

   private int index(int id) {
      return id == this.ids[0] ? 0 : (id == this.ids[1] ? 1 : -1);
   }

   private int remaining(int index) {
      PotionEffect effect = this.shadow[index];
      int left = effect != null && this.owner != null ? PortalVisualTiming.remaining(effect.getDuration(), this.captured[index], this.owner.ticksExisted) : 0;
      if (left == 0) {
         this.shadow[index] = null;
         this.view[index] = null;
      }

      return left;
   }

   private PotionEffect copy(PotionEffect effect) throws IllegalAccessException {
      PotionEffect result = new PotionEffect(effect);
      result.setPotionDurationMax(effect.getIsPotionDurationMax());
      result.setSplashPotion(this.splash.getBoolean(effect));
      return result;
   }

   void captureBeforeModules() throws Exception {
      this.sync();
      this.captureOpen = true;
      Arrays.fill(this.pending, null);
      if (this.owner != null && this.world != null && LazifyClient.antiDebuffEnabled()) {
         Map<Integer, PotionEffect> effects = this.effects();

         for (int index = 0; index < this.ids.length; index++) {
            PotionEffect effect = effects.get(this.ids[index]);
            if (effect != null) {
               this.pending[index] = this.copy(effect);
            }
         }
      }
   }

   void captureAfterModules() throws Exception {
      this.sync();

      try {
         if (this.owner == null || this.world == null) {
            return;
         }

         if (this.pending[0] != null || this.pending[1] != null || this.shadow[0] != null || this.shadow[1] != null) {
            Map<Integer, PotionEffect> effects = this.effects();

            for (int index = 0; index < this.ids.length; index++) {
               if (this.pending[index] != null && !effects.containsKey(this.ids[index])) {
                  this.shadow[index] = this.pending[index];
                  this.view[index] = this.copy(this.pending[index]);
                  this.captured[index] = this.owner.ticksExisted;
               } else if (effects.containsKey(this.ids[index])) {
                  this.shadow[index] = null;
                  this.view[index] = null;
               }

               this.remaining(index);
            }

            return;
         }
      } finally {
         this.captureOpen = false;
         Arrays.fill(this.pending, null);
      }
   }

   void effectAdded(EntityLivingBase entity, PotionEffect effect) throws Exception {
      this.sync();
      if (entity == this.owner && effect != null) {
         int index = this.index(effect.getPotionID());
         if (index >= 0) {
            this.shadow[index] = this.view[index] = this.pending[index] = null;
            if (this.captureOpen && LazifyClient.antiDebuffEnabled()) {
               PotionEffect current = this.effects().get(this.ids[index]);
               if (current != null) {
                  this.pending[index] = this.copy(current);
               }
            }
         }
      }
   }

   void serverRemoved(int entityId, int potionId) {
      this.sync();
      if (this.owner != null && this.owner.getEntityId() == entityId) {
         int index = this.index(potionId);
         if (index >= 0) {
            this.shadow[index] = this.view[index] = this.pending[index] = null;
         }
      }
   }

   void beforePlayerUpdate(EntityPlayerSP player) throws Exception {
      this.sync();
      if (player == this.owner && this.world != null) {
         if (this.trackingPortal || this.shadow[0] != null || ModuleManager.antiDebuff != null && ModuleManager.antiDebuff.canRemoveNausea(Potion.confusion)) {
            Map<Integer, PotionEffect> effects = this.effects();
            PotionEffect actual = effects.get(this.ids[0]);
            int nausea = actual == null ? this.remaining(0) : actual.getDuration();
            this.controlledTick = actual == null && nausea > 0
               || ModuleManager.antiDebuff != null && ModuleManager.antiDebuff.canRemoveNausea(Potion.confusion);
            this.projectedTick = this.controlledTick || this.trackingPortal;
            if (this.projectedTick) {
               if (!this.trackingPortal) {
                  this.cleanPortal = this.owner.timeInPortal;
               }

               this.cleanPrevious = this.cleanPortal;
               this.cleanPortal = PortalVisualTiming.next(this.cleanPortal, this.portal.getBoolean(this.owner), nausea);
               this.trackingPortal = true;
            }
         } else {
            this.projectedTick = this.controlledTick = false;
         }
      }
   }

   void afterPlayerUpdate(EntityPlayerSP player) {
      this.sync();
      if (player == this.owner && this.world != null) {
         if (!this.projectedTick) {
            this.cleanPrevious = this.owner.prevTimeInPortal;
            this.cleanPortal = this.owner.timeInPortal;
         } else if (!this.controlledTick && this.cleanPrevious == this.owner.prevTimeInPortal && this.cleanPortal == this.owner.timeInPortal) {
            this.trackingPortal = false;
         }
      }
   }

   boolean requiresReplay() throws Exception {
      this.sync();
      if (this.owner != null && this.world != null) {
         if (!this.trackingPortal || this.cleanPrevious == this.owner.prevTimeInPortal && this.cleanPortal == this.owner.timeInPortal) {
            if (this.shadow[0] == null && this.shadow[1] == null) {
               return false;
            }

            Map<Integer, PotionEffect> effects = this.effects();

            for (int index = 0; index < this.ids.length; index++) {
               if (this.remaining(index) > 0 && !effects.containsKey(this.ids[index])) {
                  return true;
               }
            }

            return false;
         } else {
            return true;
         }
      } else {
         return false;
      }
   }

   void begin() throws Exception {
      this.sync();
      if (this.scoped) {
         throw new IllegalStateException("Nested clean potion scope");
      }

      if (this.owner != null && this.world != null) {
         if (this.trackingPortal || this.shadow[0] != null || this.shadow[1] != null) {
            this.scopedOwner = this.owner;
            this.scopedEffects = this.effects();
            this.privatePrevious = this.owner.prevTimeInPortal;
            this.privatePortal = this.owner.timeInPortal;
            Arrays.fill(this.inserted, false);
            this.scoped = true;

            try {
               for (int index = 0; index < this.ids.length; index++) {
                  int left = this.remaining(index);
                  if (left > 0 && !this.scopedEffects.containsKey(this.ids[index])) {
                     this.duration.setInt(this.view[index], left);
                     this.scopedEffects.put(this.ids[index], this.view[index]);
                     this.inserted[index] = true;
                  }
               }

               if (this.trackingPortal) {
                  this.owner.prevTimeInPortal = this.cleanPrevious;
                  this.owner.timeInPortal = this.cleanPortal;
               }
            } catch (Throwable failure) {
               this.restore();
               throw failure;
            }
         }
      }
   }

   void restore() {
      if (this.scoped) {
         try {
            for (int index = 0; index < this.ids.length; index++) {
               if (this.inserted[index]) {
                  this.scopedEffects.remove(this.ids[index]);
               }
            }

            this.scopedOwner.prevTimeInPortal = this.privatePrevious;
            this.scopedOwner.timeInPortal = this.privatePortal;
         } finally {
            this.scoped = false;
            this.scopedOwner = null;
            this.scopedEffects = null;
            Arrays.fill(this.inserted, false);
         }
      }
   }

   @Override
   public void close() {
      try {
         this.restore();
         if (this.owner != null && this.owner == this.mc.thePlayer && this.world != null && this.world == this.mc.theWorld) {
            Map<Integer, PotionEffect> effects = this.effects();

            for (int index = 0; index < this.ids.length; index++) {
               int left = this.remaining(index);
               if (left > 0 && !effects.containsKey(this.ids[index])) {
                  PotionEffect effect = this.copy(this.shadow[index]);
                  this.duration.setInt(effect, left);
                  effects.put(this.ids[index], effect);
               }
            }

            if (this.trackingPortal) {
               this.owner.prevTimeInPortal = this.cleanPrevious;
               this.owner.timeInPortal = this.cleanPortal;
            }
         }
      } catch (IllegalAccessException failure) {
         throw new IllegalStateException("Cannot hand back natural potion state", failure);
      } finally {
         Arrays.fill(this.pending, null);
         Arrays.fill(this.shadow, null);
         Arrays.fill(this.view, null);
         this.owner = null;
         this.world = null;
         this.captureOpen = this.trackingPortal = this.projectedTick = this.controlledTick = false;
      }
   }
}
