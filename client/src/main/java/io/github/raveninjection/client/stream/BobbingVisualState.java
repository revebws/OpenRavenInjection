package io.github.raveninjection.client.stream;

import java.lang.reflect.Field;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.render.ExtraBobbing;
import keystrokesmod.module.impl.render.Tracers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.player.EntityPlayer;

final class BobbingVisualState implements AutoCloseable {
   private final Minecraft mc;
   private final ExtraBobbing extra;
   private final Tracers tracers;
   private final Field extraSetting;
   private final Field tracerSetting;
   private EntityPlayerSP player;
   private EntityPlayerSP scopedPlayer;
   private WorldClient world;
   private boolean knownSetting;
   private boolean baselineSetting;
   private boolean stickySetting;
   private boolean tracking;
   private boolean scoped;
   private boolean scopedYaw;
   private boolean privateSetting;
   private float baselineYaw;
   private float baselinePrevious;
   private float privateYaw;
   private float privatePrevious;
   private long extraOrder;
   private long tracerOrder;
   private boolean closed;
   private boolean restorePreference;
   private boolean pendingPreference;

   BobbingVisualState(Minecraft mc) throws Exception {
      this.mc = mc;
      this.extra = (ExtraBobbing)ModuleManager.getModule(ExtraBobbing.class);
      this.tracers = (Tracers)ModuleManager.getModule(Tracers.class);
      this.extraSetting = ExtraBobbing.class.getDeclaredField("viewBobbingEnabled");
      this.extraSetting.setAccessible(true);
      this.tracerSetting = Tracers.class.getDeclaredField("viewBobbingEnabled");
      this.tracerSetting.setAccessible(true);
   }

   private boolean extraEnabled() {
      return this.extra != null && this.extra.isEnabled();
   }

   private void sync() throws Exception {
      if (this.player != this.mc.thePlayer || this.world != this.mc.theWorld) {
         if (this.scoped) {
            throw new IllegalStateException("The bobbing owner changed during clean rendering");
         }

         this.player = this.mc.thePlayer;
         this.world = this.mc.theWorld;
         this.tracking = false;
      }

      boolean activeExtra = this.extraEnabled();
      boolean activeTracers = this.tracers != null && this.tracers.isEnabled();
      boolean sameGroup = activeExtra && this.extraOrder == this.extra.activationOrder() || activeTracers && this.tracerOrder == this.tracers.activationOrder();
      if ((activeExtra || activeTracers) && (!this.knownSetting || !sameGroup)) {
         this.baselineSetting = !activeExtra || activeTracers && this.extra.activationOrder() >= this.tracers.activationOrder()
            ? this.tracerSetting.getBoolean(this.tracers)
            : this.extraSetting.getBoolean(this.extra);
         this.knownSetting = true;
         this.stickySetting = false;
      }

      if (activeExtra && activeTracers) {
         this.stickySetting = true;
      }

      this.extraOrder = activeExtra ? this.extra.activationOrder() : 0L;
      this.tracerOrder = activeTracers ? this.tracers.activationOrder() : 0L;
      if (this.player != null && this.world != null && activeExtra && !this.tracking) {
         this.baselineYaw = this.player.cameraYaw;
         this.baselinePrevious = this.player.prevCameraYaw;
         this.tracking = true;
      }

      if (!activeExtra && !activeTracers && this.knownSetting && (!this.stickySetting || this.mc.gameSettings.viewBobbing == this.baselineSetting)) {
         this.knownSetting = this.stickySetting = false;
      }
   }

   void beforeModules() throws Exception {
      this.sync();
   }

   void target(EntityPlayer source, float amount) throws Exception {
      this.sync();
      if (this.tracking && source == this.player && this.world != null) {
         this.baselinePrevious = this.baselineYaw;
         this.baselineYaw = this.baselineYaw + (amount - this.baselineYaw) * 0.4F;
      }
   }

   void ridden(EntityPlayer source) throws Exception {
      this.sync();
      if (this.tracking && source == this.player && this.world != null) {
         this.baselinePrevious = this.baselineYaw;
         this.baselineYaw = 0.0F;
      }
   }

   void afterPlayer(EntityPlayerSP source) throws Exception {
      this.sync();
      if (this.tracking && source == this.player && !this.extraEnabled()) {
         if (Float.floatToIntBits(this.baselineYaw) == Float.floatToIntBits(this.player.cameraYaw)
            && Float.floatToIntBits(this.baselinePrevious) == Float.floatToIntBits(this.player.prevCameraYaw)) {
            this.tracking = false;
         }
      }
   }

   void optionChanged() {
      this.baselineSetting = this.mc.gameSettings.viewBobbing;
      this.knownSetting = true;
      this.stickySetting = this.extraEnabled() || this.tracers != null && this.tracers.isEnabled();
   }

   boolean requiresReplay() throws Exception {
      this.sync();
      return this.tracking || this.knownSetting && this.baselineSetting != this.mc.gameSettings.viewBobbing;
   }

   void begin() throws Exception {
      this.sync();
      if (this.scoped) {
         throw new IllegalStateException("Nested clean bobbing scope");
      }

      if (this.tracking || this.knownSetting) {
         this.scopedPlayer = this.player;
         this.privateSetting = this.mc.gameSettings.viewBobbing;
         this.scoped = true;
         this.scopedYaw = this.tracking;
         if (this.knownSetting) {
            this.mc.gameSettings.viewBobbing = this.baselineSetting;
         }

         if (this.tracking) {
            this.privateYaw = this.player.cameraYaw;
            this.privatePrevious = this.player.prevCameraYaw;
            this.player.cameraYaw = this.baselineYaw;
            this.player.prevCameraYaw = this.baselinePrevious;
         }
      }
   }

   void restore() {
      if (this.scoped) {
         this.mc.gameSettings.viewBobbing = this.privateSetting;
         if (this.scopedYaw && this.scopedPlayer != null) {
            this.scopedPlayer.cameraYaw = this.privateYaw;
            this.scopedPlayer.prevCameraYaw = this.privatePrevious;
         }

         this.scoped = this.scopedYaw = false;
         this.scopedPlayer = null;
      }
   }

   @Override
   public void close() {
      if (!this.closed) {
         try {
            this.restore();
            this.sync();
            this.restorePreference = this.knownSetting;
            this.pendingPreference = this.baselineSetting;
            if (this.tracking && this.player != null && this.player == this.mc.thePlayer && this.world != null && this.world == this.mc.theWorld) {
               this.player.cameraYaw = this.baselineYaw;
               this.player.prevCameraYaw = this.baselinePrevious;
            }
         } catch (Exception failure) {
            throw new IllegalStateException("Cannot hand back natural bobbing state", failure);
         } finally {
            this.closed = true;
            this.tracking = this.knownSetting = this.stickySetting = false;
            this.extraOrder = this.tracerOrder = 0L;
            this.player = null;
            this.world = null;
         }
      }
   }

   void finish() {
      try {
         if (this.restorePreference) {
            this.mc.gameSettings.viewBobbing = this.pendingPreference;
         }
      } finally {
         this.restorePreference = false;
      }
   }
}
