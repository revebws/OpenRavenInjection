package io.github.raveninjection.client.stream;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPlayerTabOverlay;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.network.NetworkPlayerInfo;

final class TabVisualState implements AutoCloseable {
   private final Minecraft mc;
   private final IdentityHashMap<NetworkPlayerInfo, TabVisualState.Entry> entries = new IdentityHashMap<>();
   private final ArrayList<TabVisualState.Entry> roster = new ArrayList<>();
   private NetHandlerPlayClient handler;
   private GuiPlayerTabOverlay owner;
   private NetworkPlayerInfo current;
   private int generation;
   private boolean prepared;
   private boolean scoped;
   private boolean authoritative;
   private long frameTime;

   TabVisualState(Minecraft mc) {
      this.mc = mc;
   }

   void beforeHud() {
      this.prepared = false;
      this.current = null;
   }

   private void prepare(GuiPlayerTabOverlay tab) {
      NetHandlerPlayClient next = this.mc.getNetHandler();
      if (this.handler != next || this.owner != tab) {
         if (this.scoped) {
            throw new IllegalStateException("The Tab owner changed during replay");
         }

         this.entries.clear();
         this.roster.clear();
         this.handler = next;
         this.owner = tab;
      }

      this.roster.clear();
      this.generation++;
      this.frameTime = Minecraft.getSystemTime();
      if (this.handler != null) {
         for (NetworkPlayerInfo info : this.handler.getPlayerInfoMap()) {
            TabVisualState.Entry entry = this.entries.get(info);
            if (entry == null) {
               entry = new TabVisualState.Entry(info);
               this.entries.put(info, entry);
            }

            entry.seen = this.generation;
            entry.prepare();
            this.roster.add(entry);
         }
      }

      Iterator<Map.Entry<NetworkPlayerInfo, TabVisualState.Entry>> it = this.entries.entrySet().iterator();

      while (it.hasNext()) {
         if (it.next().getValue().seen != this.generation) {
            it.remove();
         }
      }

      this.prepared = true;
   }

   void beforeOriginal(GuiPlayerTabOverlay tab) {
      this.prepare(tab);
   }

   void afterOriginal() {
      for (int i = 0; i < this.roster.size(); i++) {
         TabVisualState.Entry entry = this.roster.get(i);
         entry.read(entry.after);
         entry.known = true;
      }
   }

   void begin(GuiPlayerTabOverlay tab, boolean advance) {
      if (this.scoped) {
         throw new IllegalStateException("Nested Tab replay");
      }

      if (!this.prepared || this.owner != tab) {
         this.prepare(tab);
      }

      this.authoritative = advance;
      this.scoped = true;

      try {
         for (int i = 0; i < this.roster.size(); i++) {
            TabVisualState.Entry entry = this.roster.get(i);
            entry.read(entry.saved);
         }

         for (int i = 0; i < this.roster.size(); i++) {
            TabVisualState.Entry entry = this.roster.get(i);
            entry.write(entry.before);
         }
      } catch (Throwable failure) {
         this.authoritative = false;
         this.restore();
         throw failure;
      }
   }

   void restore() {
      if (this.scoped) {
         try {
            if (this.authoritative) {
               for (int i = 0; i < this.roster.size(); i++) {
                  TabVisualState.Entry entry = this.roster.get(i);
                  entry.read(entry.natural);
               }
            }
         } finally {
            try {
               for (int i = 0; i < this.roster.size(); i++) {
                  TabVisualState.Entry entry = this.roster.get(i);
                  entry.write(entry.saved);
               }
            } finally {
               this.scoped = this.authoritative = false;
               this.current = null;
            }
         }
      }
   }

   NetworkPlayerInfo enter(NetworkPlayerInfo info) {
      NetworkPlayerInfo previous = this.current;
      this.current = info;
      return previous;
   }

   void leave(NetworkPlayerInfo previous) {
      this.current = previous;
   }

   long time(long actual, boolean clean, int site) {
      TabVisualState.Entry entry = this.entries.get(this.current);
      if (entry == null) {
         return actual;
      }

      if (clean) {
         if (!this.scoped) {
            return actual;
         } else if ((entry.clockMask & 1 << site) != 0) {
            return entry.clocks[site];
         } else {
            return (entry.clockMask & 4) != 0 ? entry.clocks[2] : this.frameTime;
         }
      } else {
         entry.clocks[site] = actual;
         entry.clockMask |= 1 << site;
         return actual;
      }
   }

   @Override
   public void close() {
      this.restore();
      this.entries.clear();
      this.roster.clear();
      this.handler = null;
      this.owner = null;
      this.current = null;
      this.prepared = false;
   }

   private static final class Entry {
      final NetworkPlayerInfo info;
      final long[] natural = new long[5];
      final long[] before = new long[5];
      final long[] after = new long[5];
      final long[] saved = new long[5];
      final long[] scratch = new long[5];
      final long[] clocks = new long[4];
      boolean known;
      int seen;
      int clockMask;

      Entry(NetworkPlayerInfo info) {
         this.info = info;
         this.read(this.natural);
      }

      void read(long[] values) {
         values[0] = this.info.func_178835_l();
         values[1] = this.info.func_178860_m();
         values[2] = this.info.func_178847_n();
         values[3] = this.info.func_178858_o();
         values[4] = this.info.func_178855_p();
      }

      void write(long[] values) {
         this.info.func_178836_b((int)values[0]);
         this.info.func_178857_c((int)values[1]);
         this.info.func_178846_a(values[2]);
         this.info.func_178844_b(values[3]);
         this.info.func_178843_c(values[4]);
      }

      void prepare() {
         this.read(this.scratch);
         if (!this.known || !Arrays.equals(this.scratch, this.after)) {
            System.arraycopy(this.scratch, 0, this.natural, 0, 5);
         }

         System.arraycopy(this.natural, 0, this.before, 0, 5);
         this.clockMask = 0;
      }
   }
}
