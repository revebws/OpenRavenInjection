package io.github.raveninjection.client.stream;

import io.github.raveninjection.client.platform.ReflectionAccess;
import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.achievement.GuiAchievement;

final class AchievementVisualState implements AutoCloseable {
   private final Minecraft mc;
   private final Field notification = ReflectionAccess.findField(GuiAchievement.class, "theAchievement");
   private final Field started = ReflectionAccess.findField(GuiAchievement.class, "notificationTime");
   private GuiAchievement source;
   private RenderSnapshot before;
   private RenderSnapshot current;
   private boolean valid;
   private boolean clockRecorded;
   private boolean replaying;
   private long frameTime;

   AchievementVisualState(Minecraft mc) {
      this.mc = mc;
   }

   void beforeOriginal(GuiAchievement value) throws Exception {
      if (value == this.mc.guiAchievement) {
         this.valid = false;
         this.clockRecorded = false;
         if (this.mc.thePlayer != null && this.notification.get(value) != null && this.started.getLong(value) != 0L) {
            if (this.source != value) {
               this.source = value;
               this.before = new RenderSnapshot(value, value.getClass());
               this.current = new RenderSnapshot(value, value.getClass());
            }

            this.before.save();
            this.valid = true;
         }
      }
   }

   long time(GuiAchievement value, long actual, boolean clean) {
      if (!this.valid || value != this.source) {
         return actual;
      } else if (!clean) {
         this.frameTime = actual;
         this.clockRecorded = true;
         return actual;
      } else {
         return this.replaying && this.clockRecorded ? this.frameTime : actual;
      }
   }

   void render() throws Exception {
      if (this.valid && this.clockRecorded) {
         if (this.replaying) {
            throw new IllegalStateException("Nested achievement replay");
         }

         this.current.save();
         this.replaying = true;

         try {
            this.before.restore();
            this.source.updateAchievementWindow();
         } finally {
            try {
               this.current.restore();
            } finally {
               this.replaying = false;
            }
         }
      }
   }

   void finishFrame() {
      this.valid = this.clockRecorded = false;
   }

   @Override
   public void close() {
      this.valid = this.clockRecorded = this.replaying = false;
      this.source = null;
      this.before = this.current = null;
   }
}
