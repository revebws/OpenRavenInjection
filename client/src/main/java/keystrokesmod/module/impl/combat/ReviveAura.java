package keystrokesmod.module.impl.combat;

import io.github.raveninjection.client.event.SubscribeEvent;
import java.util.Locale;
import keystrokesmod.event.PostMotionEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.module.setting.impl.TextSetting;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C02PacketUseEntity.Action;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

public class ReviveAura extends Module {
   private static final String[] CLICKS = new String[]{"Right", "Left"};
   private static final String DEFAULT_KEYWORDS = "downed, knocked, revive, ダウン, 蘇生";
   private final SliderSetting range;
   private final SliderSetting click;
   private final SliderSetting delay;
   private final ButtonSetting sleeping;
   private final ButtonSetting teammatesOnly;
   private final ButtonSetting throughWalls;
   private final TextSetting keywords;
   private EntityPlayer target;
   private Vec3 aimPoint;
   private int cooldown;

   public ReviveAura() {
      super("ReviveAura", category.combat);
      this.registerSetting(this.range = new SliderSetting("Range", 3.0, 1.0, 6.0, 0.1));
      this.registerSetting(this.click = new SliderSetting("Click", 0, CLICKS));
      this.registerSetting(this.delay = new SliderSetting("Delay", " ticks", 4.0, 1.0, 20.0, 1.0));
      this.registerSetting(this.sleeping = new ButtonSetting("Detect lying pose", true));
      this.registerSetting(this.keywords = new TextSetting("Downed keywords", "downed, knocked, revive, ダウン, 蘇生", "comma separated", 512));
      this.registerSetting(this.teammatesOnly = new ButtonSetting("Teammates only", false));
      this.registerSetting(this.throughWalls = new ButtonSetting("Through walls", false));
   }

   @Override
   public void onEnable() {
      this.reset();
   }

   @Override
   public void onDisable() {
      this.reset();
   }

   private void reset() {
      this.target = null;
      this.aimPoint = null;
      this.cooldown = 0;
   }

   @SubscribeEvent
   public void onPreMotion(PreMotionEvent event) {
      this.target = null;
      this.aimPoint = null;
      if (Utils.nullCheck() && mc.currentScreen == null && !mc.thePlayer.isUsingItem()) {
         Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
         double best = Double.MAX_VALUE;

         for (EntityPlayer player : mc.theWorld.playerEntities) {
            if (this.valid(player)) {
               Vec3 point = this.headTop(player);
               double distance = eyes.distanceTo(point);
               if (!(distance > this.range.getInput())
                  && !(distance >= best)
                  && (this.throughWalls.isToggled() || mc.theWorld.rayTraceBlocks(eyes, point, false, true, false) == null)) {
                  best = distance;
                  this.target = player;
                  this.aimPoint = point;
               }
            }
         }

         if (this.target != null) {
            float[] rotations = RotationUtils.getRotationsToPoint(
               this.aimPoint.xCoord, this.aimPoint.yCoord, this.aimPoint.zCoord, event.getYaw(), event.getPitch(), 0.0F
            );
            event.setYaw(rotations[0]);
            event.setPitch(rotations[1]);
         }
      }
   }

   @SubscribeEvent
   public void onPostMotion(PostMotionEvent event) {
      if (this.cooldown > 0) {
         this.cooldown--;
      }

      if (this.target != null && this.aimPoint != null && this.cooldown <= 0 && Utils.nullCheck()) {
         MovingObjectPosition hit = this.pick(RotationUtils.serverRotations[0], RotationUtils.serverRotations[1]);
         if (hit != null) {
            Entity entity = hit.entityHit;
            if (this.click.getInput() == 1.0) {
               mc.thePlayer.swingItem();
               mc.playerController.attackEntity(mc.thePlayer, entity);
            } else {
               Vec3 relative = new Vec3(hit.hitVec.xCoord - entity.posX, hit.hitVec.yCoord - entity.posY, hit.hitVec.zCoord - entity.posZ);
               mc.thePlayer.sendQueue.addToSendQueue(new C02PacketUseEntity(entity, relative));
               mc.thePlayer.sendQueue.addToSendQueue(new C02PacketUseEntity(entity, Action.INTERACT));
            }

            this.cooldown = (int)this.delay.getInput();
         }
      }
   }

   private boolean valid(EntityPlayer player) {
      if (player == null || player == mc.thePlayer || player.isDead) {
         return false;
      } else {
         return this.teammatesOnly.isToggled() && !Utils.isTeammate(player) ? false : this.downed(player);
      }
   }

   private boolean downed(EntityPlayer player) {
      if (this.sleeping.isToggled() && player.isPlayerSleeping()) {
         return true;
      }

      String[] words = this.keywordList();
      if (words.length == 0) {
         return false;
      }

      if (this.matches(player.getDisplayName().getUnformattedText(), words)) {
         return true;
      }

      AxisAlignedBB area = player.getEntityBoundingBox().expand(0.8, 2.5, 0.8);

      for (EntityArmorStand label : mc.theWorld.getEntitiesWithinAABB(EntityArmorStand.class, area)) {
         if (label.hasCustomName() && this.matches(label.getCustomNameTag(), words)) {
            return true;
         }
      }

      return false;
   }

   private String[] keywordList() {
      String text = this.keywords.getText();
      return text != null && !text.trim().isEmpty() ? text.toLowerCase(Locale.ROOT).trim().split("\\s*,\\s*") : new String[0];
   }

   private boolean matches(String text, String[] words) {
      if (text != null && !text.isEmpty()) {
         String plain = Utils.stripColor(text).toLowerCase(Locale.ROOT);

         for (String word : words) {
            if (!word.isEmpty() && plain.contains(word)) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private Vec3 headTop(EntityPlayer player) {
      AxisAlignedBB box = player.getEntityBoundingBox();
      double top = box.maxY - Math.min(0.05, (box.maxY - box.minY) * 0.1);
      return new Vec3((box.minX + box.maxX) * 0.5, top, (box.minZ + box.maxZ) * 0.5);
   }

   private MovingObjectPosition pick(float yaw, float pitch) {
      Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
      Vec3 look = Utils.getLookVec(yaw, pitch);
      double reach = this.range.getInput() + 0.5;
      Vec3 end = eyes.addVector(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach);
      AxisAlignedBB sweep = mc.thePlayer.getEntityBoundingBox().addCoord(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach).expand(1.0, 1.0, 1.0);
      Entity closest = null;
      Vec3 closestHit = null;
      double closestDistance = Double.MAX_VALUE;

      for (Entity entity : mc.theWorld.getEntitiesWithinAABBExcludingEntity(mc.thePlayer, sweep)) {
         if (entity.canBeCollidedWith()) {
            float border = entity.getCollisionBorderSize();
            AxisAlignedBB box = entity.getEntityBoundingBox().expand(border, border, border);
            MovingObjectPosition intercept = box.calculateIntercept(eyes, end);
            Vec3 point = box.isVecInside(eyes) ? eyes : (intercept == null ? null : intercept.hitVec);
            if (point != null) {
               double distance = eyes.distanceTo(point);
               if (distance < closestDistance) {
                  closest = entity;
                  closestHit = point;
                  closestDistance = distance;
               }
            }
         }
      }

      if (closest != null && closestHit != null) {
         if (closest == this.target || closest instanceof EntityArmorStand && !(closestHit.distanceTo(this.aimPoint) > 1.5)) {
            return !this.throughWalls.isToggled() && mc.theWorld.rayTraceBlocks(eyes, closestHit, false, true, false) != null
               ? null
               : new MovingObjectPosition(closest, closestHit);
         } else {
            return null;
         }
      } else {
         return null;
      }
   }
}
