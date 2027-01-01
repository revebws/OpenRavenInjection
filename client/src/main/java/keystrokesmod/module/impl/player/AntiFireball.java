package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import java.util.HashSet;
import java.util.List;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntityLargeFireball;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemEgg;
import net.minecraft.item.ItemEnderPearl;
import net.minecraft.item.ItemFireball;
import net.minecraft.item.ItemSnowball;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.client.C02PacketUseEntity.Action;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

public class AntiFireball extends Module {
   private static final double AIM_CLOSEST_POINT = 0.9;
   private final SliderSetting fov;
   private final SliderSetting range;
   private final ButtonSetting disableWhileFlying;
   private final ButtonSetting disableWhileScaffold;
   private final ButtonSetting rotateWithBlocks;
   private final ButtonSetting rotateWithProjectiles;
   private final ButtonSetting silentSwing;
   private final HashSet<Entity> fireballs = new HashSet<>();
   private int ticks;
   private EntityFireball target;
   private boolean pending;
   private boolean sentAttack;
   private boolean sentPlacement;
   private boolean sentDigging;

   public AntiFireball() {
      super("Anti Fireball", category.player);
      this.registerSetting(this.fov = new SliderSetting("FOV", 360.0, 20.0, 360.0, 5.0));
      this.registerSetting(this.range = new SliderSetting("Range", 10.0, 3.0, 20.0, 0.5));
      this.registerSetting(this.disableWhileFlying = new ButtonSetting("Disable while flying", true));
      this.registerSetting(this.disableWhileScaffold = new ButtonSetting("Disable while scaffold", false));
      this.registerSetting(this.rotateWithBlocks = new ButtonSetting("Rotate with blocks", false));
      this.registerSetting(this.rotateWithProjectiles = new ButtonSetting("Rotate with projectiles", false));
      this.registerSetting(this.silentSwing = new ButtonSetting("Silent swing", false));
   }

   @Override
   public void onDisable() {
      this.pending = false;
      this.ticks = 0;
      this.fireballs.clear();
      this.target = null;
   }

   @Override
   public void onUpdate() {
      if (!Utils.nullCheck()) {
         this.pending = false;
         this.target = null;
      } else {
         if (++this.ticks >= 1200) {
            this.ticks = 0;
            if (!this.fireballs.isEmpty()) {
               this.fireballs.removeIf(value -> mc.theWorld.getEntityByID(value.getEntityId()) == null);
            }
         }

         if (mc.currentScreen == null
            && (!this.disableWhileFlying.isToggled() || !mc.thePlayer.capabilities.isFlying)
            && (!this.disableWhileScaffold.isToggled() || !Scaffold.active)) {
            this.target = this.find();
            if (this.target != null && mc.thePlayer.ticksExisted % 2 == 0) {
               this.pending = true;
            }
         } else {
            this.pending = false;
            this.target = null;
         }
      }
   }

   @SubscribeEvent
   public void onPreUpdate(PreUpdateEvent preUpdateEvent) {
      if (this.pending) {
         this.pending = false;
         if (Utils.nullCheck()
            && !this.sentAttack
            && !this.sentPlacement
            && !this.sentDigging
            && this.target != null
            && mc.theWorld.getEntityByID(this.target.getEntityId()) != null) {
            if (!this.isBlocking() && mc.currentScreen == null) {
               if (this.silentSwing.isToggled()) {
                  mc.getNetHandler().addToSendQueue(new C0APacketAnimation());
               } else {
                  mc.thePlayer.swingItem();
               }

               mc.playerController.attackEntity(mc.thePlayer, this.target);
            }
         }
      }
   }

   @SubscribeEvent
   public void onClientRotation(ClientRotationEvent e) {
      if (this.target != null && Utils.nullCheck()) {
         ItemStack heldItem = mc.thePlayer.getHeldItem();
         if (heldItem != null) {
            Item baseYaw = heldItem.getItem();
            if (!this.rotateWithBlocks.isToggled() && baseYaw instanceof ItemBlock) {
               return;
            }

            if (!this.rotateWithProjectiles.isToggled()
               && (
                  baseYaw instanceof ItemSnowball
                     || baseYaw instanceof ItemEgg
                     || baseYaw instanceof ItemEnderPearl
                     || baseYaw instanceof ItemFireball
                     || baseYaw instanceof ItemBow
               )) {
               return;
            }
         }

         float baseYaw = e.yaw != null ? e.yaw : RotationUtils.serverRotations[0];
         float basePitch = e.pitch != null ? e.pitch : RotationUtils.serverRotations[1];
         float[] smooth = this.rotationsTo(this.target, baseYaw, basePitch);
         e.setYaw(smooth[0]);
         e.setPitch(smooth[1]);
      }
   }

   @SubscribeEvent
   public void onSendPacket(SendPacketEvent sendPacketEvent) {
      if (!sendPacketEvent.isCanceled()) {
         if (sendPacketEvent.getPacket() instanceof C03PacketPlayer) {
            this.sentAttack = false;
            this.sentPlacement = false;
            this.sentDigging = false;
         } else if (sendPacketEvent.getPacket() instanceof C02PacketUseEntity) {
            if (((C02PacketUseEntity)sendPacketEvent.getPacket()).getAction() == Action.ATTACK) {
               this.sentAttack = true;
            }
         } else if (sendPacketEvent.getPacket() instanceof C08PacketPlayerBlockPlacement) {
            this.sentPlacement = true;
         } else if (sendPacketEvent.getPacket() instanceof C07PacketPlayerDigging) {
            this.sentDigging = true;
         }
      }
   }

   @SubscribeEvent
   public void onEntityJoin(EntityJoinWorldEvent e) {
      if (Utils.nullCheck()) {
         if (e.entity == mc.thePlayer) {
            this.fireballs.clear();
         } else if (!this.inLobby() && e.entity instanceof EntityLargeFireball && mc.thePlayer.getDistanceSqToEntity(e.entity) > 20.0) {
            this.fireballs.add(e.entity);
         }
      }
   }

   private EntityFireball find() {
      double input = this.range.getInput() * this.range.getInput();
      float input2 = (float)this.fov.getInput();

      for (Entity entity : mc.theWorld.loadedEntityList) {
         if (entity instanceof EntityLargeFireball
            && this.fireballs.contains(entity)
            && !(mc.thePlayer.getDistanceSqToEntity(entity) > input)
            && (input2 == 360.0F || this.inFov(input2, entity))) {
            return (EntityFireball)entity;
         }
      }

      return null;
   }

   private boolean inFov(float value, Entity entity) {
      if (value >= 360.0F) {
         return true;
      }

      Vec3 positionEyes = mc.thePlayer.getPositionEyes(1.0F);
      float collisionBorderSize = entity.getCollisionBorderSize();
      if (entity.getEntityBoundingBox().expand(collisionBorderSize, collisionBorderSize, collisionBorderSize).isVecInside(positionEyes)) {
         return true;
      }

      double amount = value * 0.5;
      float value2 = (float)(Math.atan2(entity.posZ - mc.thePlayer.posZ, entity.posX - mc.thePlayer.posX) * (float) (180.0 / Math.PI)) - 90.0F;
      double amount2 = MathHelper.wrapAngleTo180_double((mc.thePlayer.rotationYaw - value2) % 360.0F);
      return amount2 > 0.0 ? amount2 < amount : amount2 > -amount;
   }

   private boolean isBlocking() {
      return mc.thePlayer.isBlocking() ? true : ModuleManager.autoblock != null && ModuleManager.autoblock.isActive() && Utils.holdingSword();
   }

   private float[] rotationsTo(Entity entity, float value, float value2) {
      Vec3 positionEyes = mc.thePlayer.getPositionEyes(1.0F);
      float collisionBorderSize = entity.getCollisionBorderSize();
      AxisAlignedBB entityBoundingBox = entity.getEntityBoundingBox().expand(collisionBorderSize, collisionBorderSize, collisionBorderSize);
      if (entityBoundingBox.isVecInside(positionEyes)) {
         return new float[]{mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch};
      }

      double amount = (entityBoundingBox.minX + entityBoundingBox.maxX) / 2.0;
      double amount2 = entityBoundingBox.minY + (entityBoundingBox.maxY - entityBoundingBox.minY) * 0.825;
      double amount3 = (entityBoundingBox.minZ + entityBoundingBox.maxZ) / 2.0;
      double amount4 = 0.03;
      double amount5 = MathHelper.clamp_double(positionEyes.xCoord, entityBoundingBox.minX + amount4, entityBoundingBox.maxX - amount4);
      double amount6 = MathHelper.clamp_double(positionEyes.yCoord, entityBoundingBox.minY + amount4, entityBoundingBox.maxY - amount4);
      double amount7 = MathHelper.clamp_double(positionEyes.zCoord, entityBoundingBox.minZ + amount4, entityBoundingBox.maxZ - amount4);
      double amount8 = amount + (amount5 - amount) * 0.9 - positionEyes.xCoord;
      double amount9 = amount2 + (amount6 - amount2) * 0.9 - positionEyes.yCoord;
      double amount10 = amount3 + (amount7 - amount3) * 0.9 - positionEyes.zCoord;
      float value3 = (float)(Math.atan2(amount10, amount8) * (float) (180.0 / Math.PI)) - 90.0F;
      float value4 = (float)(-(Math.atan2(amount9, Math.sqrt(amount8 * amount8 + amount10 * amount10)) * (float) (180.0 / Math.PI)));
      value3 = value + MathHelper.wrapAngleTo180_float(value3 - value);
      value4 = MathHelper.clamp_float(value2 + MathHelper.wrapAngleTo180_float(value4 - value2), -90.0F, 90.0F);
      return RotationUtils.fixRotation(value3, value4, value, value2);
   }

   private boolean inLobby() {
      List<String> sidebarLines = Utils.getSidebarLines();
      if (sidebarLines == null) {
         return false;
      }

      for (String text : sidebarLines) {
         String[] texts = Utils.stripString(text).split("  ");
         if (texts.length > 1 && texts[1].startsWith("L")) {
            return true;
         }
      }

      return false;
   }
}
