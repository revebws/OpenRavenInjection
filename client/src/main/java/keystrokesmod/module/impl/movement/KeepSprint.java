package keystrokesmod.module.impl.movement;

import io.github.raveninjection.client.event.SubscribeEvent;
import keystrokesmod.event.AttackEvent;
import keystrokesmod.event.NoEventPacketEvent;
import keystrokesmod.event.PreEntityVelocityEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.mixin.interfaces.IPlayerInputState;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.combat.KillAura;
import keystrokesmod.module.impl.combat.Velocity;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.util.Vec3;

public class KeepSprint extends Module {
   public static final int NORMAL = 0;
   public static final int HYPIXEL = 1;
   private final DescriptionSetting normalDescription;
   private final ButtonSetting stopOnKnockback;
   private final ButtonSetting onlyInAir;
   private boolean stopSprintInput;
   private boolean swungSinceMovement;
   public static SliderSetting mode;
   public static SliderSetting slow;
   public static ButtonSetting stopSprint;
   public static ButtonSetting disableWhileJump;
   public static ButtonSetting reduceReachHits;

   public KeepSprint() {
      super("Keep Sprint", category.movement, 0);
      this.registerSetting(mode = new SliderSetting("Mode", 0, new String[]{"Normal", "Hypixel"}) {
         @Override
         public boolean setSelectedOption(String option) {
            return super.setSelectedOption("Universal".equalsIgnoreCase(option) ? "Hypixel" : option);
         }
      });
      this.registerSetting(this.onlyInAir = new ButtonSetting("Only in Air", false));
      this.registerSetting(this.stopOnKnockback = new ButtonSetting("Stop sprint on KB", false));
      this.registerSetting(this.normalDescription = new DescriptionSetting("Default is 40% motion reduction."));
      this.registerSetting(slow = new SliderSetting("Slow %", 40.0, 0.0, 40.0, 1.0));
      this.registerSetting(stopSprint = new ButtonSetting("Stop Sprint", true));
      this.registerSetting(disableWhileJump = new ButtonSetting("Disable while jumping", false));
      this.registerSetting(reduceReachHits = new ButtonSetting("Only reduce reach hits", false));
   }

   public static void keepSprint(Entity en) {
      keepSprint(mc.thePlayer, en);
   }

   public static void keepSprint(EntityPlayer attacker, Entity en) {
      if (ModuleManager.keepSprint != null && !ModuleManager.keepSprint.appliesTo(attacker)) {
         Velocity.applyAttackSlowdown(attacker, 0.6, 0.6);
         attacker.setSprinting(false);
      } else if (mode.getInput() == 1.0) {
         if (attacker == mc.thePlayer) {
            attacker.setSprinting(true);
         } else {
            Velocity.applyAttackSlowdown(attacker, 0.6, 0.6);
            attacker.setSprinting(false);
         }
      } else {
         boolean vanilla = false;
         if (disableWhileJump.isToggled() && !mc.thePlayer.onGround) {
            vanilla = true;
         } else if (reduceReachHits.isToggled() && !mc.thePlayer.capabilities.isCreativeMode) {
            double distance = -1.0;
            Vec3 getPositionEyes = mc.thePlayer.getPositionEyes(1.0F);
            if (ModuleManager.killAura != null && ModuleManager.killAura.isEnabled() && KillAura.target != null) {
               distance = getPositionEyes.distanceTo(KillAura.target.getPositionEyes(1.0F));
            } else if (ModuleManager.reach != null && ModuleManager.reach.isEnabled()) {
               distance = getPositionEyes.distanceTo(mc.objectMouseOver.hitVec);
            }

            if (distance != -1.0 && distance <= 3.0) {
               vanilla = true;
            }
         }

         if (vanilla) {
            Velocity.applyAttackSlowdown(mc.thePlayer, 0.6, 0.6);
         } else {
            float mult = (100.0F - (float)slow.getInput()) / 100.0F;
            Velocity.applyAttackSlowdown(mc.thePlayer, mult, mult);
         }

         if (stopSprint.isToggled()) {
            Velocity.applyAttackSlowdown(mc.thePlayer, 0.5, 1.0);
         }
      }
   }

   public static boolean needsAttackSwing(boolean universal, boolean targetIsPlayer, boolean sprinting, boolean forwardOnly, boolean swungThisTick) {
      return universal && targetIsPlayer && sprinting && forwardOnly && !swungThisTick;
   }

   public boolean keepsSprint(Entity entity) {
      return this.isEnabled() && this.appliesTo(entity);
   }

   public boolean usesInputSprintState() {
      return this.isEnabled() && (mode.getInput() == 1.0 || this.stopOnKnockback.isToggled());
   }

   @Override
   public void guiUpdate() {
      boolean normal = mode.getInput() == 0.0;
      this.normalDescription.setVisible(normal, this);
      slow.setVisible(normal, this);
      stopSprint.setVisible(normal, this);
      disableWhileJump.setVisible(normal, this);
      reduceReachHits.setVisible(normal, this);
   }

   @Override
   public String getInfo() {
      return mode.getInput() == 1.0 ? "Hypixel" : "Normal";
   }

   @SubscribeEvent
   public void onAttack(AttackEvent event) {
      if (mc.thePlayer != null && event.attacker == mc.thePlayer && this.appliesTo(event.attacker) && mc.thePlayer.movementInput != null) {
         if (needsAttackSwing(
            mode.getInput() == 1.0, event.target instanceof EntityPlayer, mc.thePlayer.isSprinting(), this.forwardWithoutBackward(), this.swungSinceMovement
         )) {
            mc.thePlayer.swingItem();
         }
      }
   }

   @SubscribeEvent
   public void onSendPacket(SendPacketEvent event) {
      this.trackSwing(event.getPacket());
   }

   @SubscribeEvent
   public void onNoEventPacket(NoEventPacketEvent event) {
      this.trackSwing(event.getPacket());
   }

   private void trackSwing(Packet<?> packet) {
      if (packet instanceof C0APacketAnimation) {
         this.swungSinceMovement = true;
      } else if (packet instanceof C03PacketPlayer) {
         this.swungSinceMovement = false;
      }
   }

   private boolean forwardWithoutBackward() {
      return !(mc.thePlayer.movementInput instanceof IPlayerInputState input)
         ? mc.thePlayer.movementInput.moveForward > 0.0F
         : input.raveninjection$isForwardPressed() && !input.raveninjection$isBackwardPressed();
   }

   @SubscribeEvent
   public void onVelocity(PreEntityVelocityEvent event) {
      if (this.stopOnKnockback.isToggled()
         && mc.thePlayer != null
         && mc.isCallingFromMinecraftThread()
         && event.packet.getEntityID() == mc.thePlayer.getEntityId()) {
         this.stopSprintInput = true;
      }
   }

   @SubscribeEvent
   public void onInput(PrePlayerInputEvent event) {
      if (this.stopSprintInput) {
         event.setSprintPressed(false);
         this.stopSprintInput = false;
      }
   }

   @Override
   public void onDisable() {
      this.stopSprintInput = false;
      this.swungSinceMovement = false;
   }

   private boolean appliesTo(Entity attacker) {
      return attacker != null && (!this.onlyInAir.isToggled() || !attacker.onGround);
   }
}
