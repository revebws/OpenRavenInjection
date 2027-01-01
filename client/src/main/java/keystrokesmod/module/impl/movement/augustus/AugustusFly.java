package keystrokesmod.module.impl.movement.augustus;

import java.util.Set;
import keystrokesmod.Raven;
import keystrokesmod.event.CollisionEvent;
import keystrokesmod.event.PlayerMoveEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.lag.api.EnumLagDirection;
import keystrokesmod.lag.api.LagRequest;
import keystrokesmod.lag.timeout.AbstractTimeout;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.movement.Fly;
import keystrokesmod.module.impl.movement.augustus.AugustusFlyModes.AirJump;
import keystrokesmod.module.impl.movement.augustus.AugustusFlyModes.AirPlace;
import keystrokesmod.module.impl.movement.augustus.AugustusFlyModes.BedwarsPractice;
import keystrokesmod.module.impl.movement.augustus.AugustusFlyModes.CubeCraft;
import keystrokesmod.module.impl.movement.augustus.AugustusFlyModes.Grim;
import keystrokesmod.module.impl.movement.augustus.AugustusFlyModes.GroundCollision;
import keystrokesmod.module.impl.movement.augustus.AugustusFlyModes.IntaveBoat;
import keystrokesmod.module.impl.movement.augustus.AugustusFlyModes.Minemora1;
import keystrokesmod.module.impl.movement.augustus.AugustusFlyModes.Minemora2;
import keystrokesmod.module.impl.movement.augustus.AugustusFlyModes.OldGomme;
import keystrokesmod.module.impl.movement.augustus.AugustusFlyModes.OldVerus;
import keystrokesmod.module.impl.movement.augustus.AugustusFlyModes.UniversoCraft;
import keystrokesmod.module.impl.movement.augustus.AugustusFlyModes.Vanilla1;
import keystrokesmod.module.impl.movement.augustus.AugustusFlyModes.Vanilla2;
import keystrokesmod.module.impl.movement.augustus.AugustusFlyModes.Verus1;
import keystrokesmod.module.impl.movement.augustus.AugustusFlyModes.Verus2;
import keystrokesmod.module.impl.movement.augustus.AugustusFlyModes.Verus3;
import keystrokesmod.module.impl.movement.augustus.AugustusFlyModes.VerusCombined;
import keystrokesmod.module.impl.movement.augustus.AugustusFlyModes.Vulcan;
import keystrokesmod.module.impl.movement.augustus.AugustusPolarFly.Polar1;
import keystrokesmod.module.impl.movement.augustus.AugustusPolarFly.Polar2;
import keystrokesmod.module.impl.movement.augustus.AugustusPolarFly.Polar3;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.PacketUtils;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.rewound.RewoundMovement;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.network.play.client.C03PacketPlayer.C04PacketPlayerPosition;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovementInput;

public final class AugustusFly {
   static final String[] MODES = new String[]{
      "AirJump",
      "Vanilla1",
      "Vanilla2",
      "GroundCollision",
      "Minemora1",
      "Minemora2",
      "OldVerus",
      "Verus1",
      "Verus2",
      "Verus3",
      "VerusCombined",
      "UniversoCraft",
      "CubeCraft",
      "OldGomme",
      "GrimFly",
      "Vulcan",
      "IntaveBoat",
      "BedwarsPractice",
      "AirPlace",
      "PolarFly",
      "PolarFly2",
      "PolarFly3"
   };
   private static final String[] BLINK_MODES = new String[]{"None", "Only incoming", "Only outgoing", "Both"};
   final Minecraft mc = Minecraft.getMinecraft();
   final Fly owner;
   final SliderSetting mode = new SliderSetting("Augustus mode", 0, MODES);
   final ButtonSetting waitForDamage = new ButtonSetting("Wait for damage", true);
   final ButtonSetting autoJump = new ButtonSetting("Auto jump", true);
   final ButtonSetting onGroundPacket = new ButtonSetting("OnGround packet", true);
   final SliderSetting vanillaSpeed = new SliderSetting("Vanilla speed", 1.0, 0.1, 9.0, 0.1);
   final SliderSetting vanillaSpeedHorizontal = new SliderSetting("Vanilla horizontal speed", 1.0, 0.1, 9.0, 0.1);
   final SliderSetting vanillaSpeedVertical = new SliderSetting("Vanilla vertical speed", 0.4, 0.1, 9.0, 0.1);
   final SliderSetting verusSpeed = new SliderSetting("Verus speed", 1.0, 0.1, 9.0, 0.1);
   final ButtonSetting onlyOnGround = new ButtonSetting("Only on ground", true);
   final SliderSetting verusSpeedCombined = new SliderSetting("Combined Verus speed", 1.0, 0.1, 9.0, 0.1);
   final SliderSetting cubeCraftSpeed = new SliderSetting("CubeCraft speed", 3.0, 0.0, 5.0, 0.01);
   final SliderSetting cubeCraftStopDuration = new SliderSetting("CubeCraft stop duration", 4.0, 0.1, 5.0, 0.1);
   final SliderSetting collisionY = new SliderSetting("Collision Y", 1.0, 0.0, 1.0, 0.01);
   final SliderSetting height = new SliderSetting("Height", 1.0, 1.0, 8.0, 0.01);
   final SliderSetting boost = new SliderSetting("Boost", 1.0, 1.0, 8.0, 0.01);
   final ButtonSetting onWater = new ButtonSetting("On water", true);
   final ButtonSetting onWeb = new ButtonSetting("On web", true);
   final ButtonSetting helpMessage = new ButtonSetting("Help message", true);
   final SliderSetting vulcanCollisionY = new SliderSetting("Vulcan collision Y", 1.0, 0.0, 1.0, 0.01);
   final ButtonSetting timer = new ButtonSetting("Timer", true);
   final SliderSetting timerSpeed = new SliderSetting("Timer speed", 5.0, 0.2, 10.0, 0.01);
   final SliderSetting timerSpeedEnd = new SliderSetting("Timer speed end", 1.0, 0.2, 50.0, 0.01);
   private final ButtonSetting disableAura = new ButtonSetting("Disable aura", false);
   private final ButtonSetting cancelS08 = new ButtonSetting("Cancel S08", false);
   private final SliderSetting blinkMode = new SliderSetting("Blink mode", 0, BLINK_MODES);
   private final ButtonSetting disableAtSetback = new ButtonSetting("Disable at setback", false);
   private final ButtonSetting spigotKickBypass = new ButtonSetting("Spigot kick bypass", false);
   private final Setting[] settings = new Setting[]{
      this.mode,
      this.waitForDamage,
      this.autoJump,
      this.onGroundPacket,
      this.vanillaSpeed,
      this.vanillaSpeedHorizontal,
      this.vanillaSpeedVertical,
      this.verusSpeed,
      this.onlyOnGround,
      this.verusSpeedCombined,
      this.cubeCraftSpeed,
      this.cubeCraftStopDuration,
      this.collisionY,
      this.height,
      this.boost,
      this.onWater,
      this.onWeb,
      this.helpMessage,
      this.vulcanCollisionY,
      this.timer,
      this.timerSpeed,
      this.timerSpeedEnd,
      this.disableAura,
      this.cancelS08,
      this.blinkMode,
      this.disableAtSetback,
      this.spigotKickBypass
   };
   private final AugustusFlyMode[] modes;
   private volatile AugustusFlyMode active;
   private int selected = -1;
   private AugustusFly.Hold inbound;
   private AugustusFly.Hold outbound;
   private int originalSlot = -1;
   private Module suspendedAura;
   private long lastKickBypass;
   double lastGroundY;
   int airTicks;
   int groundTicks;

   public AugustusFly(Fly owner) {
      this.owner = owner;

      for (Setting setting : this.settings) {
         owner.registerSetting(setting);
      }

      this.modes = new AugustusFlyMode[]{
         new AirJump(this),
         new Vanilla1(this),
         new Vanilla2(this),
         new GroundCollision(this),
         new Minemora1(this),
         new Minemora2(this),
         new OldVerus(this),
         new Verus1(this),
         new Verus2(this),
         new Verus3(this),
         new VerusCombined(this),
         new UniversoCraft(this),
         new CubeCraft(this),
         new OldGomme(this),
         new Grim(this),
         new Vulcan(this),
         new IntaveBoat(this),
         new BedwarsPractice(this),
         new AirPlace(this),
         new Polar1(this),
         new Polar2(this),
         new Polar3(this)
      };
   }

   public void visible(boolean visible) {
      String name = MODES[(int)this.mode.getInput()];
      this.mode.setVisible(visible, this.owner);
      this.waitForDamage.setVisible(visible && (name.equals("Vanilla1") || name.equals("Vanilla2")), this.owner);
      this.autoJump.setVisible(visible && name.equals("AirJump"), this.owner);
      this.onGroundPacket.setVisible(visible && name.equals("AirJump"), this.owner);
      this.vanillaSpeed.setVisible(visible && name.equals("Vanilla1"), this.owner);
      this.vanillaSpeedHorizontal.setVisible(visible && name.equals("Vanilla2"), this.owner);
      this.vanillaSpeedVertical.setVisible(visible && name.equals("Vanilla2"), this.owner);
      this.verusSpeed.setVisible(visible && name.equals("OldVerus"), this.owner);
      this.onlyOnGround.setVisible(visible && name.equals("OldVerus"), this.owner);
      this.verusSpeedCombined.setVisible(visible && name.equals("VerusCombined"), this.owner);
      this.cubeCraftSpeed.setVisible(visible && name.equals("CubeCraft"), this.owner);
      this.cubeCraftStopDuration.setVisible(visible && name.equals("CubeCraft"), this.owner);
      this.collisionY.setVisible(visible && name.equals("GroundCollision"), this.owner);
      this.height.setVisible(visible && name.equals("OldGomme"), this.owner);
      this.boost.setVisible(visible && name.equals("OldGomme"), this.owner);
      this.onWater.setVisible(visible && name.equals("GroundCollision"), this.owner);
      this.onWeb.setVisible(visible && name.equals("GroundCollision"), this.owner);
      this.helpMessage.setVisible(visible && name.equals("IntaveBoat"), this.owner);
      this.vulcanCollisionY.setVisible(visible && name.equals("Vulcan"), this.owner);
      this.timer.setVisible(visible && name.equals("Vulcan"), this.owner);
      this.timerSpeed.setVisible(visible && name.equals("Vulcan") && this.timer.isToggled(), this.owner);
      this.timerSpeedEnd.setVisible(visible && name.equals("Vulcan") && this.timer.isToggled(), this.owner);

      for (Setting setting : new Setting[]{this.disableAura, this.cancelS08, this.blinkMode, this.disableAtSetback, this.spigotKickBypass}) {
         setting.setVisible(visible, this.owner);
      }
   }

   public String name() {
      return MODES[(int)this.mode.getInput()];
   }

   public void enable() {
      RewoundMovement.timer(1.0F);
      this.lastKickBypass = System.currentTimeMillis();
      this.airTicks = this.groundTicks = 0;
      if (this.mc.thePlayer != null) {
         this.lastGroundY = this.mc.thePlayer.posY;
      }

      this.selected = (int)this.mode.getInput();
      this.active = this.modes[this.selected];
      if (this.mc.thePlayer != null) {
         this.active.enable();
      }

      this.refresh();
   }

   public void disable() {
      RewoundMovement.timer(1.0F);
      AugustusFlyMode current = this.active;
      this.active = null;
      this.selected = -1;
      if (current != null && this.mc.thePlayer != null) {
         current.disable();
      }

      RewoundMovement.timer(1.0F);
      this.inbound = this.hold(this.inbound, false, EnumLagDirection.ONLY_INBOUND);
      this.outbound = this.hold(this.outbound, false, EnumLagDirection.ONLY_OUTBOUND);
      this.restoreSlot();
      if (this.suspendedAura != null) {
         Module aura = this.suspendedAura;
         this.suspendedAura = null;
         aura.enable();
      }
   }

   private AugustusFlyMode current() {
      int index = (int)this.mode.getInput();
      if (this.active != null && index != this.selected) {
         this.active.disable();
         RewoundMovement.timer(1.0F);
         this.restoreSlot();
         this.selected = index;
         this.active = this.modes[index];
         this.active.enable();
      }

      return this.active;
   }

   public void preUpdate() {
      AugustusFlyMode current = this.current();
      if (current != null) {
         if (this.mc.thePlayer.onGround) {
            this.groundTicks++;
            this.airTicks = 0;
            this.lastGroundY = this.mc.thePlayer.posY;
         } else {
            this.airTicks++;
            this.groundTicks = 0;
         }

         current.preUpdate();
         this.kickBypass();
         this.refresh();
      }
   }

   public void postUpdate() {
      AugustusFlyMode current = this.current();
      if (current != null) {
         current.postUpdate();
      }
   }

   public void earlyTick() {
      AugustusFlyMode current = this.current();
      if (current != null) {
         current.earlyTick();
         if (this.active != null) {
            int slot = current.slot();
            if (this.active != null) {
               if (slot >= 0) {
                  if (this.originalSlot < 0) {
                     this.originalSlot = this.mc.thePlayer.inventory.currentItem;
                  }

                  this.mc.thePlayer.inventory.currentItem = slot;
               } else {
                  this.restoreSlot();
               }

               this.refresh();
            }
         }
      }
   }

   public void clicks() {
      AugustusFlyMode current = this.current();
      if (current != null) {
         for (int i = current.clicks(); i > 0 && this.active == current; i--) {
            ((IAccessorMinecraft)this.mc).callRightClickMouse();
         }
      }
   }

   public boolean blocksClicks() {
      AugustusFlyMode current = this.active;
      return current != null && current.blocksClicks();
   }

   public void motion(PreMotionEvent event) {
      AugustusFlyMode current = this.current();
      if (current != null) {
         current.motion(event);
         if (current.lookDown()) {
            event.setPitch(90.0F);
         }
      }
   }

   public void move(PlayerMoveEvent event) {
      AugustusFlyMode current = this.current();
      if (current != null) {
         current.move(event);
      }
   }

   public void input(PrePlayerInputEvent event) {
      AugustusFlyMode current = this.current();
      if (current != null) {
         current.input(event);
      }
   }

   public void collision(CollisionEvent event) {
      AugustusFlyMode current = this.current();
      if (current != null) {
         current.collision(event);
      }
   }

   public void receive(ReceivePacketEvent event) {
      AugustusFlyMode current = this.active;
      if (current != null && this.mc.thePlayer != null) {
         boolean setback = event.getPacket() instanceof S08PacketPlayerPosLook;
         if (setback && this.disableAtSetback.isToggled()) {
            this.stop();
         }

         current.receive(event);
         if (setback && this.cancelS08.isToggled()) {
            event.setCanceled(true);
         }
      }
   }

   void stop() {
      this.mc.addScheduledTask(() -> {
         if (this.owner.isEnabled()) {
            this.owner.disable();
         }
      });
   }

   void message(String text) {
      Utils.sendMessage("&bAugustus Fly &7" + text);
   }

   private void refresh() {
      AugustusFlyMode current = this.active;
      if (current != null) {
         int blink = (int)this.blinkMode.getInput();
         this.inbound = this.hold(this.inbound, blink == 1 || blink == 3 || current.delayInbound(), EnumLagDirection.ONLY_INBOUND);
         this.outbound = this.hold(this.outbound, blink == 2 || blink == 3, EnumLagDirection.ONLY_OUTBOUND);
         Module aura = ModuleManager.killAura;
         if (this.disableAura.isToggled() && aura != null && aura.isEnabled() && this.suspendedAura == null) {
            aura.disable();
            this.suspendedAura = aura;
         } else if (!this.disableAura.isToggled() && this.suspendedAura != null) {
            Module previous = this.suspendedAura;
            this.suspendedAura = null;
            previous.enable();
         }
      }
   }

   private AugustusFly.Hold hold(AugustusFly.Hold hold, boolean wanted, Set<EnumLagDirection> directions) {
      if (wanted && hold == null) {
         hold = new AugustusFly.Hold();
         Raven.lagHandler.requestLag(new LagRequest(directions, hold));
      } else if (!wanted && hold != null) {
         hold.forceTimeOut();
         hold = null;
      }

      return hold;
   }

   private void restoreSlot() {
      if (this.originalSlot >= 0 && this.mc.thePlayer != null) {
         this.mc.thePlayer.inventory.currentItem = this.originalSlot;
      }

      this.originalSlot = -1;
   }

   private void kickBypass() {
      if (this.spigotKickBypass.isToggled() && System.currentTimeMillis() - this.lastKickBypass >= 1000L) {
         EntityPlayerSP player = this.mc.thePlayer;
         double floor = 0.0;

         for (int y = (int)player.posY; y > 0; y--) {
            Block block = this.mc.theWorld.getBlockState(new BlockPos(player.posX, y, player.posZ)).getBlock();
            if (block.isFullBlock()) {
               floor = y + block.getBlockBoundsMaxY();
               break;
            }
         }

         for (double y = player.posY; y > floor; y -= 8.0) {
            this.position(y);
         }

         this.position(floor);

         for (double y = floor; y < player.posY; y += 8.0) {
            this.position(y);
         }

         this.position(player.posY);
         this.lastKickBypass = System.currentTimeMillis();
      }
   }

   private void position(double y) {
      PacketUtils.sendPacketNoEvent(new C04PacketPlayerPosition(this.mc.thePlayer.posX, y, this.mc.thePlayer.posZ, true));
   }

   boolean moving() {
      EntityPlayerSP player = this.mc.thePlayer;
      return player.moveForward != 0.0F || player.moveStrafing != 0.0F && !player.isCollidedHorizontally;
   }

   double speed() {
      EntityPlayerSP player = this.mc.thePlayer;
      return Math.sqrt(player.motionX * player.motionX + player.motionZ * player.motionZ);
   }

   double direction() {
      MovementInput input = this.mc.thePlayer.movementInput;
      float yaw = this.mc.thePlayer.rotationYaw;
      if (input.moveForward < 0.0F) {
         yaw += 180.0F;
      }

      float factor = input.moveForward < 0.0F ? -0.5F : (input.moveForward > 0.0F ? 0.5F : 1.0F);
      if (input.moveStrafe > 0.0F) {
         yaw -= 90.0F * factor;
      }

      if (input.moveStrafe < 0.0F) {
         yaw += 90.0F * factor;
      }

      return Math.toRadians(yaw);
   }

   void setSpeed(double speed) {
      double direction = this.direction();
      this.mc.thePlayer.motionX = -(Math.sin(direction) * speed);
      this.mc.thePlayer.motionZ = Math.cos(direction) * speed;
   }

   void addMotion(double amount) {
      float angle = (float)this.direction();
      this.mc.thePlayer.motionX = this.mc.thePlayer.motionX - MathHelper.sin(angle) * amount;
      this.mc.thePlayer.motionZ = this.mc.thePlayer.motionZ + MathHelper.cos(angle) * amount;
   }

   void strafe() {
      if (this.moving()) {
         double speed = this.speed();
         double direction = this.direction();
         this.mc.thePlayer.motionX = -Math.sin(direction) * speed;
         this.mc.thePlayer.motionZ = Math.cos(direction) * speed;
      }
   }

   void motionWithOffset(double speed, double offset, float yaw) {
      MovementInput input = this.mc.thePlayer.movementInput;
      float strafe = input.moveStrafe;
      float forward = input.moveForward;
      float amount = (float)speed;
      if (strafe != 0.0F && forward != 0.0F) {
         yaw = (float)(strafe > 0.0F ? (forward > 0.0F ? yaw - offset : yaw + offset) : (forward > 0.0F ? yaw + offset : yaw - offset));
         strafe = 0.0F;
      }

      float sin = MathHelper.sin(yaw * (float) Math.PI / 180.0F);
      float cos = MathHelper.cos(yaw * (float) Math.PI / 180.0F);
      this.mc.thePlayer.motionX = strafe * amount * cos - forward * amount * sin;
      this.mc.thePlayer.motionZ = forward * amount * cos + strafe * amount * sin;
   }

   void damageSelf() {
      EntityPlayerSP player = this.mc.thePlayer;
      PacketUtils.sendPacketNoEvent(new C04PacketPlayerPosition(player.posX, player.posY + 3.001, player.posZ, false));
      PacketUtils.sendPacketNoEvent(new C04PacketPlayerPosition(player.posX, player.posY, player.posZ, false));
      PacketUtils.sendPacketNoEvent(new C04PacketPlayerPosition(player.posX, player.posY, player.posZ, true));
   }

   final class Hold extends AbstractTimeout {
      @Override
      protected boolean shouldHaveTimedOut() {
         return !AugustusFly.this.owner.isEnabled() || AugustusFly.this.active == null;
      }
   }
}
