package keystrokesmod.module.impl.movement.rewound;

import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.StrafeEvent;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.movement.Speed;
import keystrokesmod.module.impl.player.Scaffold;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.ModuleUtils;
import keystrokesmod.utility.rewound.RewoundMovement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.network.play.server.S12PacketEntityVelocity;

public final class RewoundSpeed {
   private final Speed owner;
   private final SliderSetting jumpMotion = new SliderSetting("Jump motion", 0.4, 0.4, 0.42, 0.01);
   private final SliderSetting groundSpeed = new SliderSetting("Ground speed", 1.75, 0.1, 2.5, 0.05);
   private final SliderSetting bunnySlope = new SliderSetting("Bunny slope", 0.66, 0.0, 1.0, 0.01);
   private final SliderSetting timer = new SliderSetting("Timer", 1.0, 0.1, 10.0, 0.05);
   private final ButtonSetting damageBoost = new ButtonSetting("Damage boost", true);
   private final ButtonSetting customBoost = new ButtonSetting("Custom boost", false);
   private final SliderSetting boostSpeed = new SliderSetting("Boost speed", 0.8, 0.1, 9.5, 0.1);
   private final ButtonSetting lowHop = new ButtonSetting("Low hop", false);
   private final ButtonSetting yPort = new ButtonSetting("Y-port hop", false);
   private final SliderSetting hurtTime = new SliderSetting("Hurt time", 6.0, 1.0, 10.0, 1.0);
   private final Setting[] settings = new Setting[]{
      this.jumpMotion,
      this.groundSpeed,
      this.bunnySlope,
      this.timer,
      this.damageBoost,
      this.customBoost,
      this.boostSpeed,
      this.lowHop,
      this.yPort,
      this.hurtTime
   };
   private boolean stopped;
   private double speed;

   public RewoundSpeed(Speed owner) {
      this.owner = owner;

      for (Setting setting : this.settings) {
         owner.registerSetting(setting);
      }
   }

   public void visible(boolean visible) {
      for (Setting setting : this.settings) {
         setting.setVisible(visible, this.owner);
      }

      this.boostSpeed.setVisible(visible && this.customBoost.isToggled(), this.owner);
      this.hurtTime.setVisible(visible && this.customBoost.isToggled(), this.owner);
   }

   public void enable() {
      this.speed = 0.0;
      this.stopped = false;
   }

   public void disable() {
      this.speed = 0.0;
      RewoundMovement.timer(1.0F);
   }

   public void teleport() {
      this.speed = 0.0;
   }

   public void receive(ReceivePacketEvent event) {
      EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
      if (this.damageBoost.isToggled() && event.getPacket() instanceof S12PacketEntityVelocity velocity && velocity.getEntityID() == player.getEntityId()) {
         this.speed = Math.hypot(velocity.getMotionX() / 8000.0, velocity.getMotionZ() / 8000.0);
      }
   }

   public void strafe(StrafeEvent event) {
      EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
      Scaffold scaffolding = (Scaffold)ModuleManager.getModule(Scaffold.class);
      boolean scaffold = scaffolding != null && scaffolding.isHandlingJump();
      if (!scaffold && this.lowHop.isToggled() && ModuleUtils.inAirTicks == 4) {
         player.motionY = -0.09800000190734864;
      }

      if (!scaffold && this.yPort.isToggled() && ModuleUtils.inAirTicks == 5 && Math.abs(player.motionY - 0.09800000190734864) < 0.12) {
         player.motionY = -0.09800000190734864;
      }

      if (this.customBoost.isToggled() && player.hurtTime <= (int)this.hurtTime.getInput()) {
         this.speed = this.boostSpeed.getInput();
      }

      double allowed = RewoundMovement.allowedDistance();
      if (RewoundMovement.moving()) {
         switch (ModuleUtils.inAirTicks) {
            case 0:
               float configured = (float)this.jumpMotion.getInput();
               float jump = player.isCollidedHorizontally ? 0.42F : (configured == 0.4F ? configured : 0.42F);
               if (!scaffold) {
                  player.motionY = RewoundMovement.jumpMotion(jump);
               }

               this.speed = allowed * this.groundSpeed.getInput();
               break;
            case 1:
               this.speed = this.speed - this.bunnySlope.getInput() * (this.speed - allowed);
               break;
            default:
               this.speed = this.speed - this.speed / 159.9F;
         }

         RewoundMovement.timer((float)this.timer.getInput());
         this.stopped = false;
      } else if (!this.stopped) {
         this.speed = allowed;
         RewoundMovement.timer(1.0F);
         this.stopped = true;
      }

      if (player.isCollidedHorizontally) {
         this.speed = allowed;
      }

      RewoundMovement.strafe(event, Math.max(this.speed, allowed), Math.random() / 2000.0);
   }
}
