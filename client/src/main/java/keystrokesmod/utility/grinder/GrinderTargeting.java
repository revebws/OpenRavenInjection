package keystrokesmod.utility.grinder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.item.ItemArmor.ArmorMaterial;
import net.minecraft.nbt.NBTTagCompound;

public final class GrinderTargeting {
   private static final Minecraft mc = Minecraft.getMinecraft();

   public static boolean wearsDiamond(EntityPlayer player) {
      for (int slot = 1; slot <= 4; slot++) {
         ItemStack stack = player.getEquipmentInSlot(slot);
         if (stack != null && stack.getItem() instanceof ItemArmor armor && armor.getArmorMaterial() == ArmorMaterial.DIAMOND) {
            return true;
         }
      }

      return false;
   }

   public static float health(EntityPlayer player) {
      return player.getHealth() + player.getAbsorptionAmount();
   }

   static boolean candidate(EntityPlayer player, GrinderTargeting.Options options) {
      EntityPlayerSP self = mc.thePlayer;
      if (player == self || player.isDead || player.getHealth() <= 0.0F || player.isInvisible()) {
         return false;
      }

      if (!(player.posY >= self.posY + 2.5) && !(player.posY <= self.posY - 75.0)) {
         if (wearsDiamond(player)) {
            if (options.ignoreDiamonds) {
               return false;
            }

            if (options.diamondIfLooking && !GrinderControl.lookingAt(player, self, 30.0F, 50.0F)) {
               return false;
            }
         }

         if (AntiBot.isBot(player)) {
            return false;
         } else {
            return PitWorld.inSpawn(player) ? false : !options.ignoreFriends || !Utils.isFriended(player);
         }
      } else {
         return false;
      }
   }

   public static boolean keep(EntityPlayer target, GrinderTargeting.Options options, boolean chaseOutOfPit, boolean recheck) {
      EntityPlayerSP self = mc.thePlayer;
      if (recheck && GrinderControl.sees(target)) {
         return false;
      } else if (target.isDead || target.getHealth() <= 0.0F || PitWorld.inSpawn(target) || !mc.theWorld.playerEntities.contains(target)) {
         return false;
      } else if (target.isInvisible() || target.posY > self.posY + 2.5) {
         return false;
      } else if (options.ignoreDiamonds && wearsDiamond(target)) {
         return false;
      } else {
         return options.ignoreFriends && Utils.isFriended(target) ? false : chaseOutOfPit || PitWorld.inMid(target, 13.0);
      }
   }

   public static EntityPlayer select(GrinderTargeting.Options options, double midY) {
      EntityPlayerSP self = mc.thePlayer;
      List<EntityPlayer> candidates = new ArrayList<>();

      for (EntityPlayer player : mc.theWorld.playerEntities) {
         if (candidate(player, options)) {
            candidates.add(player);
         }
      }

      List<EntityPlayer> visible = new ArrayList<>();

      for (EntityPlayer player : candidates) {
         if (GrinderControl.mostlyVisible(player)) {
            visible.add(player);
         }
      }

      visible.sort(Comparator.comparingDouble(self::getDistanceToEntity));
      Comparator<EntityPlayer> ranking = ranking(options);
      List<EntityPlayer> pick = filter(visible, player -> self.getDistanceToEntity(player) <= options.attackRange, ranking);
      if (pick.isEmpty()) {
         pick = filter(visible, player -> self.getDistanceToEntity(player) <= 16.0F, ranking);
      }

      if (pick.isEmpty() && !PitWorld.inMid(self, 10.0)) {
         pick = filter(visible, player -> self.getDistanceToEntity(player) <= 18.5 && GrinderControl.lookingAt(player, self, 30.0F, 50.0F), ranking);
      }

      if (pick.isEmpty()) {
         pick = filter(visible, player -> player.getDistance(0.0, midY, 0.0) <= options.maxPitRange, Comparator.comparingDouble(self::getDistanceToEntity));
      }

      if (pick.isEmpty()) {
         pick = filter(
            candidates,
            player -> true,
            Comparator.<EntityPlayer, Boolean>comparing(player -> !PitWorld.inMid(player, 10.0)).thenComparingDouble(self::getDistanceToEntity)
         );
      }

      if (!pick.isEmpty()) {
         return pick.get(0);
      } else {
         return visible.isEmpty() ? null : visible.get(0);
      }
   }

   private static List<EntityPlayer> filter(List<EntityPlayer> players, Predicate<EntityPlayer> test, Comparator<EntityPlayer> order) {
      List<EntityPlayer> result = new ArrayList<>();

      for (EntityPlayer player : players) {
         if (test.test(player)) {
            result.add(player);
         }
      }

      result.sort(order);
      return result;
   }

   private static Comparator<EntityPlayer> ranking(GrinderTargeting.Options options) {
      EntityPlayerSP self = mc.thePlayer;
      Comparator<EntityPlayer> fov = Comparator.comparing(player -> GrinderControl.yawDifference(player) > options.fov / 2.0F);
      Comparator<EntityPlayer> yaw = Comparator.comparingDouble(GrinderControl::yawDifference);
      Comparator<EntityPlayer> hp = Comparator.comparingDouble(GrinderTargeting::health);
      Comparator<EntityPlayer> hurt = Comparator.comparingInt(player -> player.hurtResistantTime);

      Comparator<EntityPlayer> mode = switch (options.priority) {
         case YAW -> yaw.thenComparing(hp);
         case HEALTH -> hp.thenComparing(yaw);
         case HEALTH_ONLY_HITTABLE -> Comparator.<EntityPlayer, Boolean>comparing(player -> player.hurtResistantTime > 0).thenComparing(hp).thenComparing(yaw);
         case HIGHEST_HEALTH -> hp.reversed().thenComparing(yaw);
         case HURT_TIME -> hurt.thenComparing(hp);
      };
      return fov.thenComparing(mode).thenComparingDouble(self::getDistanceToEntity);
   }

   public static int weaponScore(ItemStack stack, boolean diamondTarget) {
      if (stack == null) {
         return 0;
      } else {
         Item item = stack.getItem();
         boolean sword = item instanceof ItemSword;
         if (sword && upgradeTier(stack) >= 3) {
            return 100;
         } else if (diamondTarget && item == Items.diamond_sword) {
            return 99;
         } else if (diamondTarget && item == Items.diamond_shovel) {
            return 98;
         } else if (item == Items.diamond_axe) {
            return 8;
         } else if (item == Items.diamond_sword) {
            return 7;
         } else if (item == Items.diamond_shovel) {
            return 6;
         } else if (item == Items.golden_sword) {
            return 5;
         } else if (item == Items.iron_sword) {
            return 4;
         } else if (sword) {
            return 3;
         } else {
            return item instanceof ItemAxe ? 2 : 0;
         }
      }
   }

   public static int upgradeTier(ItemStack stack) {
      NBTTagCompound tag = stack.getTagCompound();
      return tag != null && tag.hasKey("ExtraAttributes", 10) ? tag.getCompoundTag("ExtraAttributes").getInteger("UpgradeTier") : 0;
   }

   public static int lives(ItemStack stack) {
      NBTTagCompound tag = stack.getTagCompound();
      if (tag != null && tag.hasKey("ExtraAttributes", 10)) {
         NBTTagCompound extra = tag.getCompoundTag("ExtraAttributes");
         return extra.hasKey("Lives") ? extra.getInteger("Lives") : -1;
      } else {
         return -1;
      }
   }

   private GrinderTargeting() {
   }

   public static final class Options {
      public GrinderTargeting.Priority priority = GrinderTargeting.Priority.HEALTH_ONLY_HITTABLE;
      public boolean ignoreFriends = true;
      public boolean ignoreDiamonds;
      public boolean diamondIfLooking;
      public double attackRange = 3.7;
      public double maxPitRange = 12.0;
      public float fov = 180.0F;
   }

   public enum Priority {
      YAW,
      HEALTH,
      HEALTH_ONLY_HITTABLE,
      HIGHEST_HEALTH,
      HURT_TIME;
   }
}
