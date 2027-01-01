package keystrokesmod.module.impl.combat;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.event.PrePlayerInteractEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.PacketUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.network.play.client.C16PacketClientStatus.EnumState;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S14PacketEntity;
import net.minecraft.network.play.server.S18PacketEntityTeleport;
import net.minecraft.network.play.server.S37PacketStatistics;
import net.minecraft.network.play.server.S40PacketDisconnect;

public class AutoRod extends Module {
   private final SliderSetting throwDelay;
   private final SliderSetting minimumChance;
   private final SliderSetting horizontalSpeed;
   private final SliderSetting verticalSpeed;
   private final SliderSetting ping;
   private final SliderSetting fov;
   private final SliderSetting closest;
   private final SliderSetting furthest;
   private final ButtonSetting onlyWithWeapon;
   private final ButtonSetting autoPing;
   private final ButtonSetting ignoreInvisible;
   private final ButtonSetting ignoreTeammates;
   private final ButtonSetting showPrediction;
   private final RodAimbotEngine engine = new RodAimbotEngine();
   private volatile double statsSentMs = -1.0;
   private volatile double measuredPing = -1.0;
   private double nextProbeMs;
   private volatile boolean pendingReset;
   private volatile boolean pendingCancelCast;

   public AutoRod() {
      super("AutoRod", category.combat);
      this.liteModule = true;
      this.closetModule = true;
      this.registerSetting(this.throwDelay = new SliderSetting("Throw delay", "ms", 0.0, 0.0, 1000.0, 50.0));
      this.registerSetting(this.minimumChance = new SliderSetting("Minimum chance", "%", 20.0, 0.0, 95.0, 5.0));
      this.registerSetting(this.horizontalSpeed = new SliderSetting("Horizontal speed", 15.0, 5.0, 30.0, 0.5));
      this.registerSetting(this.verticalSpeed = new SliderSetting("Vertical speed", 15.0, 5.0, 30.0, 0.5));
      this.registerSetting(this.ping = new SliderSetting("Ping", "ms", 100.0, 0.0, 260.0, 10.0));
      this.registerSetting(this.fov = new SliderSetting("FOV", "°", 60.0, 5.0, 180.0, 5.0));
      this.registerSetting(this.closest = new SliderSetting("Closest", " blocks", 3.5, 0.0, 8.0, 0.5));
      this.registerSetting(this.furthest = new SliderSetting("Furthest", " blocks", 10.0, 3.0, 15.0, 0.5));
      this.registerSetting(this.onlyWithWeapon = new ButtonSetting("Only with weapon", true));
      this.registerSetting(this.autoPing = new ButtonSetting("Auto ping", true));
      this.registerSetting(this.ignoreInvisible = new ButtonSetting("Ignore invis", true));
      this.registerSetting(this.ignoreTeammates = new ButtonSetting("Ignore teammates", true));
      this.registerSetting(this.showPrediction = new ButtonSetting("Show prediction", true));
   }

   @Override
   public String getInfo() {
      return "Neural";
   }

   @Override
   public void guiUpdate() {
      Utils.correctValue(this.closest, this.furthest);
   }

   @Override
   public void onSlide(SliderSetting sliderSetting) {
      Utils.correctValue(this.closest, this.furthest);
   }

   @Override
   public void onEnable() {
      this.reset(false);
      RodAimbotEngine.loadAsync();
   }

   @Override
   public void onDisable() {
      this.reset(true);
   }

   private void reset(boolean flag) {
      this.pendingReset = false;
      this.pendingCancelCast = false;
      this.statsSentMs = -1.0;
      this.measuredPing = -1.0;
      this.nextProbeMs = 0.0;
      this.engine.reset(flag, this.throwDelay.getInput());
      RotationHelper.get().releaseRotations(this);
   }

   @SubscribeEvent
   public void onWorldUnload(Unload unload) {
      if (unload.world == mc.theWorld) {
         this.reset(false);
      }
   }

   @SubscribeEvent
   public void onReceivePacket(ReceivePacketEvent receivePacketEvent) {
      Packet packet = receivePacketEvent.getPacket();
      if (packet != null) {
         if (packet instanceof S01PacketJoinGame || packet instanceof S07PacketRespawn || packet instanceof S40PacketDisconnect) {
            this.pendingReset = true;
         } else if (packet instanceof S08PacketPlayerPosLook) {
            this.pendingCancelCast = true;
         } else {
            if (packet instanceof S14PacketEntity || packet instanceof S18PacketEntityTeleport) {
               this.engine.onMovementPacket();
            } else if (packet instanceof S37PacketStatistics) {
               double statsSentMs2 = this.statsSentMs;
               if (statsSentMs2 >= 0.0) {
                  double amount = Math.max(0.0, nowMs() - statsSentMs2 - 25.0);
                  this.statsSentMs = -1.0;
                  this.measuredPing = this.measuredPing < 0.0 ? amount : this.measuredPing * 0.75 + amount * 0.25;
               }
            }
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onClientRotation(ClientRotationEvent event) {
      if (!this.pendingReset && !this.pendingCancelCast) {
         this.engine
            .onClientRotation(
               event,
               this,
               this.minimumChance.getInput(),
               this.pingMs(),
               this.horizontalSpeed.getInput(),
               this.verticalSpeed.getInput(),
               this.onlyWithWeapon.isToggled()
            );
      }
   }

   @SubscribeEvent
   public void onPrePlayerInteract(PrePlayerInteractEvent prePlayerInteractEvent) {
      if (!this.pendingReset && !this.pendingCancelCast) {
         this.engine.onPrePlayerInteract(this.minimumChance.getInput(), this.pingMs(), this.onlyWithWeapon.isToggled());
      }
   }

   @SubscribeEvent
   public void onPreUpdate(PreUpdateEvent preUpdateEvent) {
      if (this.pendingReset) {
         this.reset(false);
      } else if (this.pendingCancelCast) {
         this.pendingCancelCast = false;
         this.engine.cancelCast();
      }

      if (Utils.nullCheck()) {
         this.probePing();
         this.engine
            .onPreUpdate(
               this.throwDelay.getInput(),
               this.pingMs(),
               this.fov.getInput(),
               this.closest.getInput(),
               this.furthest.getInput(),
               this.onlyWithWeapon.isToggled(),
               this.ignoreInvisible.isToggled(),
               this.ignoreTeammates.isToggled()
            );
      }
   }

   @SubscribeEvent
   public void onRenderTick(RenderTickEvent renderTickEvent) {
      if (renderTickEvent.phase == Phase.END) {
         this.engine.onRenderTick();
      }
   }

   @SubscribeEvent
   public void onRenderWorld(RenderWorldLastEvent event) {
      if (Utils.nullCheck()) {
         this.engine.onRenderWorld(event.partialTicks, this.showPrediction.isToggled());
      }
   }

   private void probePing() {
      if (this.autoPing.isToggled() && !mc.isSingleplayer() && mc.getNetHandler() != null) {
         double amount = nowMs();
         if (!(amount < this.nextProbeMs)) {
            this.nextProbeMs = amount + (this.measuredPing < 0.0 ? 1000.0 : 8000.0);
            this.statsSentMs = amount;
            PacketUtils.sendPacketNoEvent(new C16PacketClientStatus(EnumState.REQUEST_STATS));
         }
      }
   }

   private double pingMs() {
      if (mc.isSingleplayer()) {
         return 0.0;
      } else {
         return this.autoPing.isToggled() && this.measuredPing >= 0.0 ? Math.min(this.measuredPing, 260.0) : this.ping.getInput();
      }
   }

   private static double nowMs() {
      return System.nanoTime() / 1000000.0;
   }
}
