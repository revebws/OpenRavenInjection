package keystrokesmod.module.impl.movement.archmc;

import keystrokesmod.module.impl.movement.Fly;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.utility.PacketUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.client.C03PacketPlayer;

public final class ArchMcFly {
   private final Minecraft mc = Minecraft.getMinecraft();
   private final Fly owner;
   private final ButtonSetting autoJump = new ButtonSetting("Auto jump", true);
   private final ButtonSetting onGroundPacket = new ButtonSetting("OnGround packet", true);
   private final ButtonSetting autoWalkJump = new ButtonSetting("AutoWalkJump", false);
   private final Setting[] settings = new Setting[]{this.autoJump, this.onGroundPacket, this.autoWalkJump};
   private boolean jumpHeld;
   private boolean manualJump;

   public ArchMcFly(Fly fly) {
      this.owner = fly;

      for (Setting setting : this.settings) {
         fly.registerSetting(setting);
      }
   }

   public void visible(boolean flag) {
      for (Setting setting : this.settings) {
         setting.setVisible(flag, this.owner);
      }
   }

   public boolean manualJump() {
      return this.manualJump;
   }

   public void enable() {
      this.jumpHeld = false;
      this.manualJump = false;
   }

   public void disable() {
      this.jumpHeld = false;
      this.manualJump = false;
   }

   public void preUpdate() {
      if (this.mc.thePlayer != null) {
         if (this.mc.thePlayer.onGround) {
            this.manualJump = false;
         }

         boolean flag = this.mc.gameSettings.keyBindJump.isKeyDown();
         boolean flag2 = flag && !this.jumpHeld;
         this.jumpHeld = flag;
         if (flag2) {
            this.manualJump = true;
            if (!this.mc.thePlayer.onGround) {
               this.jump();
            }
         } else if (!flag) {
            if (this.autoWalkJump.isToggled()) {
               this.manualJump = false;
               if (this.mc.thePlayer.onGround) {
                  this.jump();
               }
            } else {
               if (this.autoJump.isToggled() && !this.mc.thePlayer.onGround && this.mc.thePlayer.motionY < -0.44) {
                  this.manualJump = false;
                  this.jump();
               }
            }
         }
      }
   }

   private void jump() {
      this.mc.thePlayer.jump();
      if (this.onGroundPacket.isToggled()) {
         PacketUtils.sendPacketNoEvent(new C03PacketPlayer(true));
      }
   }
}
