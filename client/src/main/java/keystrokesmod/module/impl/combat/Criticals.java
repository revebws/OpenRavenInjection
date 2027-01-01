package keystrokesmod.module.impl.combat;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import io.github.raveninjection.client.runtime.ParticleRuntime;
import keystrokesmod.event.AttackEvent;
import keystrokesmod.event.JumpEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.PacketUtils;
import net.minecraft.entity.Entity;
import net.minecraft.network.play.client.C03PacketPlayer.C04PacketPlayerPosition;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S27PacketExplosion;

public class Criticals extends Module {
   private static final String[] MODES = new String[]{"Packet", "Edit", "No Ground", "Vulcan", "Watchdog", "Verus"};
   private static final int PACKET = 0;
   private static final int EDIT = 1;
   private static final int NO_GROUND = 2;
   private static final int VULCAN = 3;
   private static final int WATCHDOG = 4;
   private static final int VERUS = 5;
   private static boolean forceSafeWalk;
   private final SliderSetting mode;
   private final SliderSetting delay;
   private long lastCritical;
   private boolean pending;
   private int critTicks;
   private int idleTicks;
   private int groundTicks;
   private int velocityTicks = Integer.MAX_VALUE;
   private float fallDistance;
   private boolean stepLowered;

   public Criticals() {
      super("Criticals", category.combat);
      this.registerSetting(this.mode = new SliderSetting("Mode", 0, MODES));
      this.registerSetting(this.delay = new SliderSetting("Delay", "ms", 500.0, 0.0, 1000.0, 50.0));
   }

   public static boolean forcesSafeWalk() {
      return forceSafeWalk;
   }

   @Override
   public void guiUpdate() {
      int selected = (int)this.mode.getInput();
      this.delay.setVisible(selected == 0 || selected == 1 || selected == 4 || selected == 5, this);
   }

   @Override
   public void onEnable() {
      this.reset();
   }

   @Override
   public void onDisable() {
      this.reset();
   }

   @SubscribeEvent
   public void onAttack(AttackEvent event) {
      if (event.attacker == mc.thePlayer && event.target != null && this.delayPassed()) {
         switch ((int)this.mode.getInput()) {
            case 0:
               if (this.groundTicks > 0) {
                  this.sendOffsets(event.target, 0.42, 0.0);
               }
               break;
            case 1:
            case 4:
               if (mc.thePlayer.onGround && !mc.thePlayer.isOnLadder()) {
                  ParticleRuntime.critical(mc.thePlayer, event.target);
                  this.lastCritical = System.currentTimeMillis();
                  this.pending = true;
               }
            case 2:
            case 3:
            default:
               break;
            case 5:
               if (this.groundTicks > 2 && mc.thePlayer.hurtTime != 0) {
                  this.sendOffsets(event.target, 0.0625, 0.0);
               }
         }
      }
   }

   private void sendOffsets(Entity target, double... offsets) {
      for (double offset : offsets) {
         PacketUtils.sendPacketNoEvent(new C04PacketPlayerPosition(mc.thePlayer.posX, mc.thePlayer.posY + offset, mc.thePlayer.posZ, false));
      }

      ParticleRuntime.critical(mc.thePlayer, target);
      this.lastCritical = System.currentTimeMillis();
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onPreMotion(PreMotionEvent event) {
      if ((int)this.mode.getInput() != 4) {
         forceSafeWalk = false;
         this.setStep(0.6F);
      }

      this.groundTicks = mc.thePlayer.onGround ? this.groundTicks + 1 : 0;
      if (this.velocityTicks < Integer.MAX_VALUE) {
         this.velocityTicks++;
      }

      double drop = mc.thePlayer.lastTickPosY - mc.thePlayer.posY;
      if (drop > 0.0) {
         this.fallDistance += (float)drop;
      }

      if (event.isOnGround()) {
         this.fallDistance = 0.0F;
      }

      switch ((int)this.mode.getInput()) {
         case 1:
            this.edit(event);
            break;
         case 2:
            event.setOnGround(false);
            break;
         case 3:
            if (this.velocityTicks <= 18 && this.fallDistance < 1.8) {
               event.setOnGround(false);
            }
            break;
         case 4:
            this.watchdog(event);
      }
   }

   private void edit(PreMotionEvent event) {
      if (mc.thePlayer.onGround && this.pending) {
         this.critTicks++;
         if (this.critTicks == 1) {
            event.setPosY(event.getPosY() + 5.0E-4);
         } else if (this.critTicks == 2) {
            event.setPosY(event.getPosY() + 1.0E-4);
            this.pending = false;
         }

         event.setOnGround(false);
      } else {
         this.pending = false;
         this.critTicks = 0;
      }
   }

   private void watchdog(PreMotionEvent event) {
      if (mc.thePlayer.onGround && this.pending) {
         this.setStep(0.1F);
         this.critTicks++;
         this.idleTicks = this.critTicks > 2 ? 1 : 0;
         if (this.critTicks == 1) {
            event.setPosY(event.getPosY() + 0.001);
         } else if (this.critTicks == 2) {
            this.pending = false;
         }

         event.setOnGround(false);
         if (this.critTicks > 4) {
            this.setStep(0.6F);
         }

         forceSafeWalk = this.critTicks < 6;
      } else {
         this.idleTicks++;
         if (this.idleTicks > 4) {
            this.setStep(0.6F);
         }

         forceSafeWalk = this.idleTicks < 5 && mc.thePlayer.onGround && this.critTicks < 6;
         this.pending = false;
         this.critTicks = 0;
      }
   }

   private void setStep(float height) {
      if (height < 0.6F) {
         mc.thePlayer.stepHeight = height;
         this.stepLowered = true;
      } else if (this.stepLowered) {
         mc.thePlayer.stepHeight = height;
         this.stepLowered = false;
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void onJump(JumpEvent event) {
      if (event.entity == mc.thePlayer && (int)this.mode.getInput() == 4 && this.critTicks <= 4 && this.idleTicks <= 4 && this.groundTicks > 2) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   public void onReceivePacket(ReceivePacketEvent event) {
      if (mc.thePlayer != null) {
         if (event.getPacket() instanceof S12PacketEntityVelocity velocity && velocity.getEntityID() == mc.thePlayer.getEntityId()) {
            this.velocityTicks = 0;
         } else if (event.getPacket() instanceof S27PacketExplosion explosion
            && explosion.func_149149_c() != 0.0F
            && explosion.func_149144_d() != 0.0F
            && explosion.func_149147_e() != 0.0F) {
            this.velocityTicks = 0;
         }
      }
   }

   @SubscribeEvent
   public void onEntityJoinWorld(EntityJoinWorldEvent event) {
      if (event.entity == mc.thePlayer) {
         this.reset();
      }
   }

   private boolean delayPassed() {
      return System.currentTimeMillis() - this.lastCritical >= (long)this.delay.getInput();
   }

   private void reset() {
      this.pending = false;
      this.critTicks = 0;
      this.idleTicks = 0;
      this.groundTicks = 0;
      this.velocityTicks = Integer.MAX_VALUE;
      this.fallDistance = 0.0F;
      forceSafeWalk = false;
      if (this.stepLowered && mc.thePlayer != null) {
         mc.thePlayer.stepHeight = 0.6F;
      }

      this.stepLowered = false;
   }
}
