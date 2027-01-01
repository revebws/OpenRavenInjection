package io.github.raveninjection.client.stream;

import io.github.raveninjection.client.platform.ReflectionAccess;
import io.github.raveninjection.client.runtime.EntityRenderRuntime.Observer;
import java.lang.reflect.Field;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.entity.boss.BossStatus;

final class BossVisualState implements Observer, AutoCloseable {
   private final Minecraft mc;
   private final Predicate<Object> managed;
   private final Field tint = ReflectionAccess.findField(EntityRenderer.class, "bossColorModifier");
   private final Field previous = ReflectionAccess.findField(EntityRenderer.class, "bossColorModifierPrev");
   private final BossVisualState.State natural = new BossVisualState.State();
   private final BossVisualState.State before = new BossVisualState.State();
   private final BossVisualState.State saved = new BossVisualState.State();
   private EntityRenderer owner;
   private float color;
   private float oldColor;
   private float savedColor;
   private float savedOld;
   private boolean scoped;
   private Thread privateOwner;
   private int privateDepth;

   BossVisualState(Minecraft mc, Predicate<Object> managed) throws Exception {
      this.mc = mc;
      this.managed = managed;
      this.natural.read();
      this.before.copy(this.natural);
      this.sync();
   }

   private void sync() throws Exception {
      if (this.owner != this.mc.entityRenderer) {
         if (this.scoped) {
            throw new IllegalStateException("The boss-color renderer changed during replay");
         }

         this.owner = this.mc.entityRenderer;
         this.color = this.tint.getFloat(this.owner);
         this.oldColor = this.previous.getFloat(this.owner);
      }
   }

   void frame() {
      this.before.copy(this.natural);
   }

   void set(Object boss) {
      if (!this.scoped && (this.privateOwner != Thread.currentThread() || this.privateDepth <= 0) && !this.managed.test(boss)) {
         for (ClassLoader loader = boss.getClass().getClassLoader(); loader != null; loader = loader.getParent()) {
            if (loader == BossVisualState.class.getClassLoader()) {
               return;
            }
         }

         this.natural.read();
         this.before.copy(this.natural);
      }
   }

   @Override
   public void beginPrivate() {
      Thread thread = Thread.currentThread();
      if (this.privateOwner != null && this.privateOwner != thread) {
         throw new IllegalStateException("Concurrent private entity rendering");
      }

      this.privateOwner = thread;
      this.privateDepth++;
   }

   @Override
   public void endPrivate() {
      if (this.privateOwner == Thread.currentThread() && this.privateDepth > 0) {
         if (--this.privateDepth == 0) {
            this.privateOwner = null;
         }
      } else {
         throw new IllegalStateException("Unbalanced private entity rendering");
      }
   }

   void tick(EntityRenderer renderer) throws Exception {
      this.sync();
      if (renderer == this.owner) {
         this.oldColor = this.color;
         if (this.natural.color) {
            this.color += 0.05F;
            if (this.color > 1.0F) {
               this.color = 1.0F;
            }

            this.natural.color = false;
         } else if (this.color > 0.0F) {
            this.color -= 0.0125F;
         }
      }
   }

   boolean requiresReplay() throws Exception {
      this.sync();
      return Float.floatToIntBits(Math.max(0.0F, this.color)) != Float.floatToIntBits(Math.max(0.0F, this.tint.getFloat(this.owner)))
         || Float.floatToIntBits(Math.max(0.0F, this.oldColor)) != Float.floatToIntBits(Math.max(0.0F, this.previous.getFloat(this.owner)));
   }

   void begin() throws Exception {
      this.sync();
      if (this.scoped) {
         throw new IllegalStateException("Nested boss replay");
      }

      this.saved.read();
      this.savedColor = this.tint.getFloat(this.owner);
      this.savedOld = this.previous.getFloat(this.owner);
      this.scoped = true;

      try {
         this.before.write();
         this.tint.setFloat(this.owner, this.color);
         this.previous.setFloat(this.owner, this.oldColor);
      } catch (Throwable failure) {
         this.restore();
         throw failure;
      }
   }

   void commit() {
      if (this.scoped) {
         this.natural.read();
      }
   }

   void restore() throws Exception {
      if (this.scoped) {
         try {
            this.saved.write();
            this.tint.setFloat(this.owner, this.savedColor);
            this.previous.setFloat(this.owner, this.savedOld);
         } finally {
            this.scoped = false;
         }
      }
   }

   @Override
   public void close() {
      try {
         this.restore();
         this.natural.write();
         if (this.owner == this.mc.entityRenderer) {
            this.tint.setFloat(this.owner, this.color);
            this.previous.setFloat(this.owner, this.oldColor);
         }
      } catch (Exception failure) {
         throw new IllegalStateException("Cannot release natural boss state", failure);
      } finally {
         this.owner = null;
         this.natural.name = this.before.name = this.saved.name = null;
      }
   }

   private static final class State {
      float health;
      int time;
      String name;
      boolean color;

      State() {
      }

      void read() {
         this.health = BossStatus.healthScale;
         this.time = BossStatus.statusBarTime;
         this.name = BossStatus.bossName;
         this.color = BossStatus.hasColorModifier;
      }

      void write() {
         BossStatus.healthScale = this.health;
         BossStatus.statusBarTime = this.time;
         BossStatus.bossName = this.name;
         BossStatus.hasColorModifier = this.color;
      }

      void copy(BossVisualState.State value) {
         this.health = value.health;
         this.time = value.time;
         this.name = value.name;
         this.color = value.color;
      }
   }
}
