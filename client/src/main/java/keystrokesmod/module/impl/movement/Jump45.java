package keystrokesmod.module.impl.movement;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import io.github.raveninjection.client.event.game.MouseEvent;
import keystrokesmod.event.ClientLookEvent;
import keystrokesmod.event.NoEventPacketEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.combat.KillAura;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C07PacketPlayerDigging.Action;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;

public class Jump45 extends Module {
   private final ButtonSetting flying;
   private final ButtonSetting holdingBlocks;
   private final ButtonSetting holdingBow;
   private final ButtonSetting holdingThrowable;
   private final ButtonSetting holdingRod;
   private final ButtonSetting inLiquid;
   private final ButtonSetting targeting;
   private boolean rotating;
   private float offset;
   private boolean sentInteraction;
   private boolean tracingPlayerRotations;
   private float mouseYaw;
   private float mousePitch;

   public Jump45() {
      super("45 Jump", category.movement);
      this.registerSetting(new DescriptionSetting("Disable while..."));
      this.registerSetting(this.flying = new ButtonSetting("Flying", false));
      this.registerSetting(this.holdingBlocks = new ButtonSetting("Holding blocks", true));
      this.registerSetting(this.holdingBow = new ButtonSetting("Holding bow", true));
      this.registerSetting(this.holdingThrowable = new ButtonSetting("Holding throwable", true));
      this.registerSetting(this.holdingRod = new ButtonSetting("Holding rod", true));
      this.registerSetting(this.inLiquid = new ButtonSetting("In liquid", false));
      this.registerSetting(this.targeting = new ButtonSetting("Targeting", true));
   }

   @Override
   public void onEnable() {
      this.reset();
   }

   @Override
   public void onDisable() {
      this.reset();
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onPreUpdate(PreUpdateEvent event) {
      RotationHelper rotations = RotationHelper.get();
      if (!rotations.isActive() && this.shouldRotate()) {
         if (!this.rotating) {
            this.rotating = true;
            this.offset = 45.0F + (float)(-0.3F + 0.6F * Math.random());
         }

         rotations.setRotations(mc.thePlayer.rotationYaw + this.offset, mc.thePlayer.rotationPitch);
      } else {
         this.rotating = false;
      }
   }

   private boolean shouldRotate() {
      if (mc.thePlayer != null && mc.theWorld != null && !mc.thePlayer.onGround && mc.thePlayer.isSprinting() && !this.sentInteraction) {
         float strafe = 0.0F;
         if (mc.gameSettings.keyBindLeft.isKeyDown()) {
            strafe++;
         }

         if (mc.gameSettings.keyBindRight.isKeyDown()) {
            strafe--;
         }

         if (strafe == 0.0F
            && (!this.flying.isToggled() || !mc.thePlayer.capabilities.isFlying)
            && (!this.inLiquid.isToggled() || !mc.thePlayer.isInWater() && !mc.thePlayer.isInLava())) {
            ItemStack stack = mc.thePlayer.getHeldItem();
            Item item = stack == null ? null : stack.getItem();
            return item == null
                  || (!this.holdingBlocks.isToggled() || !this.isScaffoldBlock(stack))
                     && (!this.holdingBow.isToggled() || item != Items.bow)
                     && (!this.holdingThrowable.isToggled() || !this.isThrowable(stack))
                     && (!this.holdingRod.isToggled() || item != Items.fishing_rod)
               ? !this.targeting.isToggled() || !this.isTargeting()
               : false;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private boolean isScaffoldBlock(ItemStack stack) {
      if (!(stack.getItem() instanceof ItemBlock)) {
         return false;
      }

      Block block = ((ItemBlock)stack.getItem()).getBlock();
      return (
            block == Blocks.glass
               || block.isFullBlock()
                  && block != Blocks.gravel
                  && block != Blocks.sand
                  && block != Blocks.soul_sand
                  && block != Blocks.tnt
                  && block != Blocks.crafting_table
                  && block != Blocks.furnace
                  && block != Blocks.dispenser
                  && block != Blocks.dropper
                  && block != Blocks.noteblock
                  && block != Blocks.command_block
         )
         && block != Blocks.pumpkin;
   }

   private boolean isThrowable(ItemStack stack) {
      Item item = stack.getItem();
      return item == Items.fire_charge
         || item == Items.ender_pearl
         || item == Items.ender_eye
         || item == Items.snowball
         || item == Items.egg
         || item == Items.experience_bottle
         || item == Items.nether_star
         || item == Items.potionitem && ItemPotion.isSplash(stack.getMetadata());
   }

   private boolean isTargeting() {
      return KillAura.target != null
         || ModuleManager.aimAssist != null
            && ModuleManager.aimAssist.isEnabled()
            && "Silent".equals(ModuleManager.aimAssist.getInfo())
            && ModuleManager.aimAssist.getAimAssistTarget() != null
         || mc.objectMouseOver != null && mc.objectMouseOver.entityHit != null;
   }

   @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
   public void onSendPacket(SendPacketEvent event) {
      this.trackPacket(event.getPacket());
   }

   @SubscribeEvent
   public void onNoEventPacket(NoEventPacketEvent event) {
      this.trackPacket(event.getPacket());
   }

   private void trackPacket(Packet<?> packet) {
      if (packet instanceof C03PacketPlayer) {
         this.sentInteraction = false;
      } else if (packet instanceof C02PacketUseEntity || packet instanceof C08PacketPlayerBlockPlacement) {
         this.sentInteraction = true;
      } else if (packet instanceof C07PacketPlayerDigging) {
         Action action = ((C07PacketPlayerDigging)packet).getStatus();
         if (action == Action.START_DESTROY_BLOCK || action == Action.STOP_DESTROY_BLOCK || action == Action.ABORT_DESTROY_BLOCK) {
            this.sentInteraction = true;
         }
      }
   }

   @SubscribeEvent
   public void onMouse(MouseEvent event) {
      if (this.rotating && event.buttonstate && (event.button == 0 || event.button == 1) && mc.thePlayer != null && mc.entityRenderer != null) {
         float previousHeadYaw = mc.thePlayer.rotationYawHead;
         this.mouseYaw = mc.thePlayer.rotationYaw;
         this.mousePitch = mc.thePlayer.rotationPitch;
         mc.thePlayer.rotationYawHead = this.mouseYaw;
         this.tracingPlayerRotations = true;

         try {
            mc.entityRenderer.getMouseOver(1.0F);
         } finally {
            this.tracingPlayerRotations = false;
            if (mc.objectMouseOver == null || mc.objectMouseOver.typeOfHit == MovingObjectType.MISS) {
               mc.thePlayer.rotationYawHead = previousHeadYaw;
            }
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onClientLook(ClientLookEvent event) {
      if (this.tracingPlayerRotations) {
         event.yaw = this.mouseYaw;
         event.pitch = this.mousePitch;
      }
   }

   @SubscribeEvent
   public void onEntityJoinWorld(EntityJoinWorldEvent event) {
      if (event.entity == mc.thePlayer) {
         this.reset();
      }
   }

   private void reset() {
      this.rotating = false;
      this.offset = 0.0F;
      this.sentInteraction = false;
      this.tracingPlayerRotations = false;
   }
}
