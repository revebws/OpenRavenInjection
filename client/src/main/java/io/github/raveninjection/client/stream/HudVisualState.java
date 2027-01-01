package io.github.raveninjection.client.stream;

import io.github.raveninjection.client.platform.ReflectionAccess;
import java.lang.reflect.Field;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngame;

final class HudVisualState implements AutoCloseable {
   private final Minecraft mc;
   private final Field vignette = ReflectionAccess.findField(GuiIngame.class, "prevVignetteBrightness");
   private final Field[] health = new Field[]{
      ReflectionAccess.findField(GuiIngame.class, "playerHealth"),
      ReflectionAccess.findField(GuiIngame.class, "lastPlayerHealth"),
      ReflectionAccess.findField(GuiIngame.class, "lastSystemTime"),
      ReflectionAccess.findField(GuiIngame.class, "healthUpdateCounter")
   };
   private final long[] naturalHealth = new long[4];
   private final long[] frameHealth = new long[4];
   private final long[] privateHealth = new long[4];
   private final long[] savedHealth = new long[4];
   private final long[] scratchHealth = new long[4];
   private final long[] clocks = new long[4];
   private int clockCount;
   private int clockMask;
   private GuiIngame owner;
   private float natural;
   private float frameBefore;
   private float privateAfter;
   private float saved;
   private boolean knownPrivate;
   private boolean scoped;
   private boolean authoritative;

   HudVisualState(Minecraft mc) {
      this.mc = mc;
   }

   private void sync() throws Exception {
      if (this.owner != this.mc.ingameGUI) {
         if (this.scoped) {
            throw new IllegalStateException("The HUD changed during clean projection");
         }

         this.owner = this.mc.ingameGUI;
         this.knownPrivate = false;
         this.clockCount = this.clockMask = 0;
         if (this.owner != null) {
            this.natural = this.frameBefore = this.vignette.getFloat(this.owner);
            this.readHealth(this.naturalHealth);
            System.arraycopy(this.naturalHealth, 0, this.frameHealth, 0, 4);
         }
      }
   }

   void beforeOriginal(GuiIngame hud, float partial) throws Exception {
      this.sync();
      if (hud == this.owner && this.owner != null) {
         float actual = this.vignette.getFloat(this.owner);
         if (!this.knownPrivate || Float.floatToIntBits(actual) != Float.floatToIntBits(this.privateAfter)) {
            this.natural = actual;
         }

         this.frameBefore = this.natural;
         this.readHealth(this.scratchHealth);
         if (!this.knownPrivate || !Arrays.equals(this.scratchHealth, this.privateHealth)) {
            System.arraycopy(this.scratchHealth, 0, this.naturalHealth, 0, 4);
         }

         System.arraycopy(this.naturalHealth, 0, this.frameHealth, 0, 4);
         this.clockCount = this.clockMask = 0;
      }
   }

   void afterOriginal(GuiIngame hud) throws Exception {
      if (hud == this.owner && this.owner != null) {
         this.privateAfter = this.vignette.getFloat(this.owner);
         this.readHealth(this.privateHealth);
         this.knownPrivate = true;
      }
   }

   private void readHealth(long[] values) throws Exception {
      for (int i = 0; i < this.health.length; i++) {
         values[i] = this.health[i].getLong(this.owner);
      }
   }

   private void writeHealth(long[] values) throws Exception {
      for (int i = 0; i < this.health.length; i++) {
         if (i < 2) {
            this.health[i].setInt(this.owner, (int)values[i]);
         } else {
            this.health[i].setLong(this.owner, values[i]);
         }
      }
   }

   long time(long actual, boolean clean, int site) {
      if (clean) {
         if (!this.scoped || this.clockMask == 0) {
            return actual;
         } else {
            return (this.clockMask & 1 << site) != 0
               ? this.clocks[site]
               : this.clocks[(this.clockMask & 4) != 0 ? 2 : Integer.numberOfTrailingZeros(this.clockMask)];
         }
      } else {
         this.clocks[site] = actual;
         this.clockMask |= 1 << site;
         this.clockCount = this.clocks.length;
         return actual;
      }
   }

   void begin(boolean advance) throws Exception {
      this.sync();
      if (this.owner != null) {
         if (this.scoped) {
            throw new IllegalStateException("Nested HUD projection");
         }

         this.saved = this.vignette.getFloat(this.owner);
         this.readHealth(this.savedHealth);
         this.scoped = true;
         this.authoritative = advance;

         try {
            this.vignette.setFloat(this.owner, this.frameBefore);
            this.writeHealth(this.frameHealth);
         } catch (Throwable failure) {
            this.authoritative = false;
            this.restore();
            throw failure;
         }
      }
   }

   boolean projecting() {
      return this.scoped;
   }

   boolean advancing() {
      return this.scoped && this.authoritative;
   }

   void restore() throws Exception {
      if (this.scoped) {
         try {
            if (this.authoritative) {
               this.natural = this.vignette.getFloat(this.owner);
               this.readHealth(this.naturalHealth);
            }
         } finally {
            try {
               try {
                  this.vignette.setFloat(this.owner, this.saved);
               } finally {
                  this.writeHealth(this.savedHealth);
               }
            } finally {
               this.scoped = this.authoritative = false;
            }
         }
      }
   }

   @Override
   public void close() {
      try {
         this.restore();
      } catch (Exception failure) {
         throw new IllegalStateException("Cannot restore private HUD history", failure);
      } finally {
         this.owner = null;
         this.knownPrivate = false;
         this.clockCount = this.clockMask = 0;
      }
   }
}
