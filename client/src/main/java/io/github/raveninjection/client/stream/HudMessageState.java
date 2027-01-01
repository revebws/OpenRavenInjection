package io.github.raveninjection.client.stream;

import io.github.raveninjection.client.platform.ReflectionAccess;
import io.github.raveninjection.client.runtime.HudMessageRuntime.Observer;
import java.lang.reflect.Field;
import net.minecraft.client.gui.GuiIngame;

final class HudMessageState implements Observer, AutoCloseable {
   private final Field text = ReflectionAccess.findField(GuiIngame.class, "recordPlaying");
   private final Field ticks = ReflectionAccess.findField(GuiIngame.class, "recordPlayingUpFor");
   private final Field playing = ReflectionAccess.findField(GuiIngame.class, "recordIsPlaying");
   private final Field[] titleFields = new Field[]{
      ReflectionAccess.findField(GuiIngame.class, "displayedTitle"),
      ReflectionAccess.findField(GuiIngame.class, "displayedSubTitle"),
      ReflectionAccess.findField(GuiIngame.class, "titlesTimer"),
      ReflectionAccess.findField(GuiIngame.class, "titleFadeIn"),
      ReflectionAccess.findField(GuiIngame.class, "titleDisplayTime"),
      ReflectionAccess.findField(GuiIngame.class, "titleFadeOut")
   };
   private final TitleMessageState naturalTitle = new TitleMessageState();
   private final TitleMessageState savedTitle = new TitleMessageState();
   private GuiIngame owner;
   private String naturalText;
   private String savedText;
   private int naturalTicks;
   private int savedTicks;
   private int privateDepth;
   private boolean naturalPlaying;
   private boolean savedPlaying;
   private boolean scoped;

   private void sync(GuiIngame hud) throws Exception {
      if (this.owner != hud) {
         if (this.scoped) {
            throw new IllegalStateException("The HUD changed during message replay");
         }

         this.owner = hud;
         this.capture();
         this.readTitle(this.naturalTitle);
      }
   }

   private void capture() throws Exception {
      this.naturalText = (String)this.text.get(this.owner);
      this.naturalTicks = this.ticks.getInt(this.owner);
      this.naturalPlaying = this.playing.getBoolean(this.owner);
   }

   private void readTitle(TitleMessageState state) throws Exception {
      state.title = (String)this.titleFields[0].get(this.owner);
      state.subtitle = (String)this.titleFields[1].get(this.owner);
      state.ticks = this.titleFields[2].getInt(this.owner);
      state.fadeIn = this.titleFields[3].getInt(this.owner);
      state.duration = this.titleFields[4].getInt(this.owner);
      state.fadeOut = this.titleFields[5].getInt(this.owner);
   }

   private void writeTitle(TitleMessageState state) throws Exception {
      this.titleFields[0].set(this.owner, state.title);
      this.titleFields[1].set(this.owner, state.subtitle);
      this.titleFields[2].setInt(this.owner, state.ticks);
      this.titleFields[3].setInt(this.owner, state.fadeIn);
      this.titleFields[4].setInt(this.owner, state.duration);
      this.titleFields[5].setInt(this.owner, state.fadeOut);
   }

   @Override
   public void beginPrivate(GuiIngame hud) {
      try {
         this.sync(hud);
         this.privateDepth++;
      } catch (Exception failure) {
         throw new IllegalStateException("Cannot retain natural HUD messages", failure);
      }
   }

   @Override
   public void endPrivate() {
      if (this.privateDepth <= 0) {
         throw new IllegalStateException("Unbalanced private HUD message");
      }

      this.privateDepth--;
   }

   void beforeSet(GuiIngame hud) throws Exception {
      this.sync(hud);
   }

   void afterSet(GuiIngame hud) throws Exception {
      this.sync(hud);
      if (this.privateDepth == 0 && !this.scoped) {
         this.capture();
      }
   }

   void serverRecord(GuiIngame hud, String message) throws Exception {
      this.sync(hud);
      this.naturalText = message;
      this.naturalTicks = 60;
      this.naturalPlaying = false;
   }

   void title(GuiIngame hud, String title, String subtitle, int fadeIn, int duration, int fadeOut) throws Exception {
      this.sync(hud);
      if (this.privateDepth == 0 && !this.scoped) {
         this.naturalTitle.display(title, subtitle, fadeIn, duration, fadeOut);
      }
   }

   void titleDefaults(GuiIngame hud) throws Exception {
      this.sync(hud);
      if (this.privateDepth == 0 && !this.scoped) {
         this.naturalTitle.fadeIn = this.titleFields[3].getInt(this.owner);
         this.naturalTitle.duration = this.titleFields[4].getInt(this.owner);
         this.naturalTitle.fadeOut = this.titleFields[5].getInt(this.owner);
      }
   }

   void tick(GuiIngame hud) throws Exception {
      this.sync(hud);
      if (!this.scoped) {
         if (this.naturalTicks > 0) {
            this.naturalTicks--;
         }

         this.naturalTitle.tick();
      }
   }

   void begin(GuiIngame hud) throws Exception {
      this.sync(hud);
      if (this.scoped) {
         throw new IllegalStateException("Nested HUD message replay");
      }

      this.savedText = (String)this.text.get(this.owner);
      this.savedTicks = this.ticks.getInt(this.owner);
      this.savedPlaying = this.playing.getBoolean(this.owner);
      this.readTitle(this.savedTitle);
      this.scoped = true;

      try {
         this.text.set(this.owner, this.naturalText);
         this.ticks.setInt(this.owner, this.naturalTicks);
         this.playing.setBoolean(this.owner, this.naturalPlaying);
         this.writeTitle(this.naturalTitle);
      } catch (Throwable failure) {
         this.restore();
         throw failure;
      }
   }

   void restore() throws Exception {
      if (this.scoped) {
         try {
            try {
               this.text.set(this.owner, this.savedText);
            } finally {
               try {
                  this.ticks.setInt(this.owner, this.savedTicks);
               } finally {
                  this.playing.setBoolean(this.owner, this.savedPlaying);
               }
            }
         } finally {
            try {
               this.writeTitle(this.savedTitle);
            } finally {
               this.scoped = false;
               this.savedText = null;
            }
         }
      }
   }

   @Override
   public void close() {
      try {
         this.restore();
         if (this.owner != null) {
            this.text.set(this.owner, this.naturalText);
            this.ticks.setInt(this.owner, this.naturalTicks);
            this.playing.setBoolean(this.owner, this.naturalPlaying);
            this.writeTitle(this.naturalTitle);
         }
      } catch (Exception failure) {
         throw new IllegalStateException("Cannot release natural HUD messages", failure);
      } finally {
         this.owner = null;
         this.naturalText = this.savedText = this.naturalTitle.title = this.naturalTitle.subtitle = this.savedTitle.title = this.savedTitle.subtitle = null;
         this.privateDepth = 0;
      }
   }
}
