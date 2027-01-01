package keystrokesmod.module.impl.movement.rewound;

import keystrokesmod.event.StrafeEvent;
import keystrokesmod.module.impl.movement.LongJump;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.ModuleUtils;
import keystrokesmod.utility.rewound.RewoundMovement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;

public final class RewoundLongJump {
   private final LongJump owner;
   private final SliderSetting bunnyFriction = new SliderSetting("Bunny friction", 159.0, 59.0, 259.0, 1.0);
   private final SliderSetting groundSpeed = new SliderSetting("Ground speed", 0.4, 0.1, 3.0, 0.1);
   private final SliderSetting jumpSpeed = new SliderSetting("Jump speed", 1.4, 0.0, 3.0, 0.1);
   private final SliderSetting glide = new SliderSetting("Glide", 0.0, 0.0, 3.0, 0.5);
   private final SliderSetting timer = new SliderSetting("Timer", 1.0, 0.1, 10.0, 0.1);
   private final ButtonSetting autoDisable = new ButtonSetting("Auto disable", true);
   private final ButtonSetting fakeDamage = new ButtonSetting("Fake damage", false);
   private final Setting[] settings = new Setting[]{
      this.bunnyFriction, this.groundSpeed, this.jumpSpeed, this.glide, this.timer, this.autoDisable, this.fakeDamage
   };
   private boolean stopped;
   private boolean leftGround;
   private double speed;

   public RewoundLongJump(LongJump owner) {
      this.owner = owner;

      for (Setting setting : this.settings) {
         owner.registerSetting(setting);
      }
   }

   public void visible(boolean visible) {
      for (Setting setting : this.settings) {
         setting.setVisible(visible, this.owner);
      }
   }

   public void enable() {
      this.speed = 0.0;
      this.stopped = this.leftGround = false;
      EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
      if (player != null && this.fakeDamage.isToggled() && player.ticksExisted > 1) {
         player.handleStatusUpdate((byte)2);
      }
   }

   public void disable() {
      RewoundMovement.stop();
      RewoundMovement.timer(1.0F);
      this.speed = 0.0;
      this.leftGround = false;
   }

   public void teleport() {
      this.speed = 0.0;
   }

   public void motion() {
      EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
      if (this.autoDisable.isToggled() && this.leftGround && player.onGround) {
         this.owner.disable();
      } else {
         this.leftGround = !player.onGround;
      }
   }

   public void strafe(StrafeEvent event) {
      EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
      double allowed = RewoundMovement.allowedDistance();
      if (RewoundMovement.moving()) {
         switch (ModuleUtils.inAirTicks) {
            case 0:
               player.motionY = RewoundMovement.jumpMotion(0.42F) + 0.017;
               this.speed = this.groundSpeed.getInput();
               break;
            case 1:
               this.speed = this.jumpSpeed.getInput();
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

      if (player.fallDistance > 0.0F) {
         player.motionY = player.motionY + (float)this.glide.getInput() / 100.0F;
      }

      if (player.isCollidedHorizontally) {
         this.speed = allowed;
      }

      RewoundMovement.strafe(event, Math.max(this.speed, allowed), Math.random() / 2000.0);
   }
}
