package keystrokesmod.module.impl.combat;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import io.github.raveninjection.client.event.game.TickEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.event.PostMotionEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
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

public class AutoBow extends Module {
   private final SliderSetting horizontalSpeed;
   private final SliderSetting verticalSpeed;
   private final SliderSetting releaseChance;
   private final SliderSetting fov;
   private final SliderSetting range;
   private final SliderSetting ping;
   private final ButtonSetting bowAimbot;
   private final ButtonSetting autoRelease;
   private final ButtonSetting autoPing;
   private final ButtonSetting ignoreInvisible;
   private final ButtonSetting ignoreTeammates;
   private final ButtonSetting showPrediction;
   private final SliderSetting clearance;
   private final SliderSetting zoneRadius;
   private final ButtonSetting autoDodge;
   private final ButtonSetting silentFlick;
   private final ButtonSetting strafeShooters;
   private final ButtonSetting stopUsingItem;
   private final ButtonSetting dodgeZone;
   private final ButtonSetting arrowTrails;
   private final BowAimbotEngine aimbot = new BowAimbotEngine();
   private final AutoDodgeEngine dodge = new AutoDodgeEngine();
   private volatile double statsSentMs = -1.0;
   private volatile double measuredRawPing = -1.0;
   private double nextProbeMs;
   private volatile boolean pendingReset;
   private volatile boolean pendingCancelRelease;

   public AutoBow() {
      super("AutoBow", category.combat);
      this.liteModule = true;
      this.closetModule = true;
      GroupSetting groupSetting = new GroupSetting("Bow Aimbot");
      groupSetting.setOpened(true);
      this.registerSetting(groupSetting);
      this.registerSetting(this.horizontalSpeed = new SliderSetting(groupSetting, "Horizontal speed", 15.0, 1.0, 30.0, 0.5));
      this.registerSetting(this.verticalSpeed = new SliderSetting(groupSetting, "Vertical speed", 15.0, 1.0, 30.0, 0.5));
      this.registerSetting(this.releaseChance = new SliderSetting(groupSetting, "Release chance", "%", 60.0, 20.0, 95.0, 5.0));
      this.registerSetting(this.fov = new SliderSetting(groupSetting, "FOV", "°", 45.0, 5.0, 180.0, 5.0));
      this.registerSetting(this.range = new SliderSetting(groupSetting, "Range", " blocks", 50.0, 5.0, 80.0, 1.0));
      this.registerSetting(this.ping = new SliderSetting(groupSetting, "Ping", "ms", 100.0, 0.0, 260.0, 10.0));
      this.registerSetting(this.bowAimbot = new ButtonSetting(groupSetting, "Bow Aimbot", true));
      this.registerSetting(this.autoRelease = new ButtonSetting(groupSetting, "Auto release", true));
      this.registerSetting(this.autoPing = new ButtonSetting(groupSetting, "Auto ping", true));
      this.registerSetting(this.ignoreInvisible = new ButtonSetting(groupSetting, "Ignore invis", true));
      this.registerSetting(this.ignoreTeammates = new ButtonSetting(groupSetting, "Ignore teammates", true));
      this.registerSetting(this.showPrediction = new ButtonSetting(groupSetting, "Show prediction", true));
      GroupSetting groupSetting2 = new GroupSetting("Auto Dodge");
      groupSetting2.setOpened(true);
      this.registerSetting(groupSetting2);
      this.registerSetting(this.clearance = new SliderSetting(groupSetting2, "Clearance", " blocks", 0.4, 0.1, 0.8, 0.05));
      this.registerSetting(this.zoneRadius = new SliderSetting(groupSetting2, "Zone radius", " blocks", 20.0, 5.0, 40.0, 1.0));
      this.registerSetting(this.autoDodge = new ButtonSetting(groupSetting2, "Auto Dodge", true));
      this.registerSetting(this.silentFlick = new ButtonSetting(groupSetting2, "Silent flick", true));
      this.registerSetting(this.strafeShooters = new ButtonSetting(groupSetting2, "Strafe close shooters", true));
      this.registerSetting(this.stopUsingItem = new ButtonSetting(groupSetting2, "Stop using item", true));
      this.registerSetting(this.dodgeZone = new ButtonSetting(groupSetting2, "Dodge zone", true));
      this.registerSetting(this.arrowTrails = new ButtonSetting(groupSetting2, "Arrow trails", true));
      this.guiUpdate();
   }

   @Override
   public String getInfo() {
      boolean flag = this.bowAimbot.isToggled();
      boolean flag2 = this.autoDodge.isToggled();
      if (flag && flag2) {
         return "Neural + Dodge";
      } else if (flag) {
         return "Neural";
      } else {
         return flag2 ? "Dodge" : "";
      }
   }

   @Override
   public void guiUpdate() {
      this.releaseChance.setVisible(this.autoRelease.isToggled(), this);
      this.zoneRadius.setVisible(this.dodgeZone.isToggled(), this);
   }

   @Override
   public void guiButtonToggled(ButtonSetting buttonSetting) {
      if (buttonSetting == this.bowAimbot && !this.bowAimbot.isToggled()) {
         this.aimbot.reset(this.dodge.isReleasing());
         RotationHelper.get().releaseRotations(this);
      } else if (buttonSetting == this.autoDodge && !this.autoDodge.isToggled()) {
         this.dodge.reset(this.aimbot.isReleasing());
         RotationHelper.get().releaseRotations(this);
      }

      this.guiUpdate();
   }

   @Override
   public void onSlide(SliderSetting sliderSetting) {
      this.guiUpdate();
   }

   @Override
   public void onEnable() {
      this.reset();
      BowAimbotEngine.loadAsync();
   }

   @Override
   public void onDisable() {
      this.reset();
   }

   private void reset() {
      this.pendingReset = false;
      this.pendingCancelRelease = false;
      this.statsSentMs = -1.0;
      this.measuredRawPing = -1.0;
      this.nextProbeMs = 0.0;
      this.dodge.reset(false);
      this.aimbot.reset(false);
      RotationHelper.get().releaseRotations(this);
   }

   @SubscribeEvent
   public void onWorldUnload(Unload unload) {
      if (unload.world == mc.theWorld) {
         this.reset();
      }
   }

   @SubscribeEvent
   public void onReceivePacket(ReceivePacketEvent receivePacketEvent) {
      Packet packet = receivePacketEvent.getPacket();
      if (packet != null) {
         if (packet instanceof S01PacketJoinGame || packet instanceof S07PacketRespawn || packet instanceof S40PacketDisconnect) {
            this.pendingReset = true;
         } else if (packet instanceof S08PacketPlayerPosLook) {
            this.pendingCancelRelease = true;
         } else {
            if (packet instanceof S14PacketEntity || packet instanceof S18PacketEntityTeleport) {
               this.aimbot.onMovementPacket();
            } else if (packet instanceof S37PacketStatistics) {
               double statsSentMs2 = this.statsSentMs;
               if (statsSentMs2 >= 0.0) {
                  double amount = Math.max(0.0, nowMs() - statsSentMs2);
                  this.statsSentMs = -1.0;
                  this.measuredRawPing = this.measuredRawPing < 0.0 ? amount : this.measuredRawPing * 0.7 + amount * 0.3;
               }
            }
         }
      }
   }

   @SubscribeEvent
   public void onPreUpdate(PreUpdateEvent preUpdateEvent) {
      if (this.pendingReset) {
         this.reset();
      } else if (this.pendingCancelRelease) {
         this.pendingCancelRelease = false;
         this.aimbot.cancelRelease();
      }

      if (Utils.nullCheck()) {
         boolean flag = this.bowAimbot.isToggled();
         boolean flag2 = this.autoDodge.isToggled();
         if (flag || flag2) {
            this.probePing();
            if (flag2) {
               this.dodge
                  .onPreUpdate(
                     true,
                     this,
                     this.dodgePingMs(),
                     this.clearance.getInput(),
                     this.silentFlick.isToggled(),
                     this.strafeShooters.isToggled(),
                     this.stopUsingItem.isToggled(),
                     this.ignoreTeammates.isToggled(),
                     this.aimbot.isReleasing()
                  );
            }

            if (flag) {
               this.aimbot
                  .onPreUpdate(
                     true,
                     this.autoRelease.isToggled(),
                     this.aimbotPingMs(),
                     this.fov.getInput(),
                     this.range.getInput(),
                     this.ignoreInvisible.isToggled(),
                     this.ignoreTeammates.isToggled(),
                     this.dodge.isReleasing()
                  );
            }
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onClientRotation(ClientRotationEvent event) {
      if (this.bowAimbot.isToggled() && !this.pendingReset && !this.pendingCancelRelease) {
         this.aimbot
            .onClientRotation(
               event,
               this,
               this.autoRelease.isToggled(),
               this.releaseChance.getInput(),
               this.horizontalSpeed.getInput(),
               this.verticalSpeed.getInput(),
               this.dodge.isReleasing()
            );
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void onPrePlayerInput(PrePlayerInputEvent prePlayerInputEvent) {
      if (this.autoDodge.isToggled()) {
         this.dodge.onPrePlayerInput(prePlayerInputEvent);
      }
   }

   @SubscribeEvent
   public void onPostMotion(PostMotionEvent event) {
      this.dodge.onPostMotion();
   }

   @SubscribeEvent
   public void onRenderTick(TickEvent.RenderTickEvent renderTickEvent) {
      if (renderTickEvent.phase == TickEvent.Phase.END && this.bowAimbot.isToggled()) {
         this.aimbot.onRenderTick();
      }
   }

   @SubscribeEvent
   public void onRenderWorld(RenderWorldLastEvent event) {
      if (Utils.nullCheck()) {
         if (this.bowAimbot.isToggled()) {
            this.aimbot.onRenderWorld(event.partialTicks, this.showPrediction.isToggled());
         }

         if (this.autoDodge.isToggled()) {
            this.dodge
               .onRenderWorld(
                  event.partialTicks, this.dodgeZone.isToggled(), this.zoneRadius.getInput(), this.arrowTrails.isToggled(), this.ignoreTeammates.isToggled()
               );
         }
      }
   }

   private void probePing() {
      if (this.autoPing.isToggled() && !mc.isSingleplayer() && mc.getNetHandler() != null) {
         double amount = nowMs();
         if (!(amount < this.nextProbeMs)) {
            this.nextProbeMs = amount + (this.measuredRawPing < 0.0 ? 1000.0 : 4000.0);
            this.statsSentMs = amount;
            PacketUtils.sendPacketNoEvent(new C16PacketClientStatus(EnumState.REQUEST_STATS));
         }
      }
   }

   private double aimbotPingMs() {
      if (mc.isSingleplayer()) {
         return 0.0;
      } else {
         return this.autoPing.isToggled() && this.measuredRawPing >= 0.0 ? Math.min(Math.max(0.0, this.measuredRawPing - 25.0), 260.0) : this.ping.getInput();
      }
   }

   private double dodgePingMs() {
      if (mc.isSingleplayer()) {
         return 0.0;
      } else {
         return this.autoPing.isToggled() && this.measuredRawPing >= 0.0 ? Math.min(this.measuredRawPing, 500.0) : this.ping.getInput();
      }
   }

   private static double nowMs() {
      return System.nanoTime() / 1000000.0;
   }
}
