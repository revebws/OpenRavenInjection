package keystrokesmod.utility.prediction;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.world.World;

public final class ShotFeedback {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static final int SEARCH_TICKS = 12;
   private static final int MAX_FLIGHT = 120;
   private static final double MAX_BIAS = 3.0;
   private static final double MAX_SAMPLE = 6.0;
   private static final double MAX_ACROSS = 1.5;
   private static final double LEARN = 0.25;
   private final List<ShotFeedback.Flight> flights = new ArrayList<>();
   private EntityPlayer pendingTarget;
   private boolean pendingHook;
   private int pendingUsed;
   private int pendingAge;
   private double bias;
   private int hits;
   private int shots;
   private World world;

   public void clear() {
      this.flights.clear();
      this.pendingTarget = null;
      this.hits = 0;
      this.shots = 0;
   }

   public int offset() {
      return (int)Math.round(this.bias);
   }

   public double bias() {
      return this.bias;
   }

   public void fired(EntityPlayer entityPlayer, boolean flag, int index) {
      this.pendingTarget = entityPlayer;
      this.pendingHook = flag;
      this.pendingUsed = index;
      this.pendingAge = 0;
   }

   public ShotFeedback.Result update() {
      if (mc.theWorld != this.world) {
         this.world = mc.theWorld;
         this.flights.clear();
         this.pendingTarget = null;
      }

      if (mc.theWorld != null && mc.thePlayer != null) {
         if (this.pendingTarget != null) {
            Entity entity = this.find(this.pendingHook);
            if (entity != null) {
               this.flights.add(new ShotFeedback.Flight(this.pendingTarget, entity, this.pendingUsed));
               this.pendingTarget = null;
            } else if (++this.pendingAge > 12) {
               this.pendingTarget = null;
            }
         }

         ShotFeedback.Result result = null;
         Iterator iterator2 = this.flights.iterator();

         while (iterator2.hasNext()) {
            ShotFeedback.Result result2 = ((ShotFeedback.Flight)iterator2.next()).step();
            if (result2 != null) {
               iterator2.remove();
               this.learn(result2);
               result = result2;
            }
         }

         return result;
      } else {
         return null;
      }
   }

   public String describe(String text, ShotFeedback.Result result) {
      StringBuilder stringBuilder = new StringBuilder("&7[").append(text).append("] ");
      if (result.hit) {
         stringBuilder.append("&aHit");
      } else {
         stringBuilder.append("&cMiss &f").append(String.format("%.1f", result.distance)).append("m");
         if (!Double.isNaN(result.lead)) {
            stringBuilder.append(" &7(target &f").append(String.format("%+.1f", result.lead)).append("t &7ahead)");
         }
      }

      stringBuilder.append(" &7| hits &f").append(this.hits).append("/").append(this.shots);
      stringBuilder.append(" &7| lead bias &f").append(String.format("%+.1f", this.bias)).append("t");
      return stringBuilder.toString();
   }

   static double next(double amount, ShotFeedback.Result result) {
      if (Double.isNaN(result.lead)) {
         return amount;
      }

      double amount2 = result.hit ? 0.125 : 0.25;
      double amount3 = result.used + result.lead;
      return Math.max(-3.0, Math.min(3.0, amount + (amount3 - amount) * amount2));
   }

   private void learn(ShotFeedback.Result result) {
      this.shots++;
      if (result.hit) {
         this.hits++;
      }

      this.bias = next(this.bias, result);
   }

   private boolean tracked(Entity entity) {
      for (ShotFeedback.Flight flight : this.flights) {
         if (flight.projectile == entity) {
            return true;
         }
      }

      return false;
   }

   private Entity find(boolean flag) {
      if (flag) {
         EntityFishHook fishEntity2 = mc.thePlayer.fishEntity;
         return fishEntity2 != null && !this.tracked(fishEntity2) ? fishEntity2 : null;
      }

      Entity entity = null;

      for (Entity entity2 : mc.theWorld.loadedEntityList) {
         if (entity2 instanceof EntityArrow
            && ((EntityArrow)entity2).shootingEntity == mc.thePlayer
            && entity2.ticksExisted <= 14
            && !this.tracked(entity2)
            && (entity == null || entity2.ticksExisted < entity.ticksExisted)) {
            entity = entity2;
         }
      }

      return entity;
   }

   private static final class Flight {
      final EntityPlayer target;
      final Entity projectile;
      final int used;
      double lastX;
      double lastY;
      double lastZ;
      boolean started;
      int age;
      int still;
      int lastHurt;
      int hurtAge = -1;
      int endAge = -1;
      double best = Double.MAX_VALUE;
      int bestAge = -1;
      double lead = Double.NaN;
      double across = Double.MAX_VALUE;

      Flight(EntityPlayer entityPlayer, Entity entity, int index) {
         this.target = entityPlayer;
         this.projectile = entity;
         this.used = index;
         this.lastHurt = entityPlayer.hurtTime;
      }

      ShotFeedback.Result step() {
         this.age++;
         if (this.target.hurtTime > this.lastHurt && this.target.hurtTime >= this.target.maxHurtTime - 1) {
            this.hurtAge = this.age;
         }

         this.lastHurt = this.target.hurtTime;
         double posX2 = this.projectile.posX;
         double posY2 = this.projectile.posY;
         double posZ2 = this.projectile.posZ;
         if (this.started) {
            double posX3 = this.target.posX;
            double amount = this.target.posY + this.target.height * 0.5;
            double posZ3 = this.target.posZ;
            double amount2 = posX2 - this.lastX;
            double amount3 = posY2 - this.lastY;
            double amount4 = posZ2 - this.lastZ;
            double amount5 = amount2 * amount2 + amount3 * amount3 + amount4 * amount4;
            double amount6 = amount5 < 1.0E-9 ? 0.0 : ((posX3 - this.lastX) * amount2 + (amount - this.lastY) * amount3 + (posZ3 - this.lastZ) * amount4) / amount5;
            amount6 = Math.max(0.0, Math.min(1.0, amount6));
            double amount7 = posX3 - (this.lastX + amount2 * amount6);
            double amount8 = amount - (this.lastY + amount3 * amount6);
            double amount9 = posZ3 - (this.lastZ + amount4 * amount6);
            double amount10 = Math.sqrt(amount7 * amount7 + amount8 * amount8 + amount9 * amount9);
            if (amount10 < this.best) {
               this.best = amount10;
               this.bestAge = this.age;
               double amount11 = this.target.posX - this.target.lastTickPosX;
               double amount12 = this.target.posZ - this.target.lastTickPosZ;
               double amount13 = Math.sqrt(amount11 * amount11 + amount12 * amount12);
               if (amount13 > 0.05) {
                  double amount14 = (amount7 * amount11 + amount9 * amount12) / amount13;
                  this.lead = amount14 / amount13;
                  this.across = Math.sqrt(Math.max(0.0, amount7 * amount7 + amount9 * amount9 - amount14 * amount14) + amount8 * amount8);
               } else {
                  this.lead = Double.NaN;
                  this.across = amount10;
               }
            }

            this.still = amount5 < 1.0E-4 ? this.still + 1 : 0;
         }

         this.lastX = posX2;
         this.lastY = posY2;
         this.lastZ = posZ2;
         this.started = true;
         boolean flag = this.bestAge >= 0 && this.age - this.bestAge >= 4;
         if (this.endAge < 0 && (this.projectile.isDead || this.target.isDead || this.still >= 3 || this.age >= 120 || flag)) {
            this.endAge = this.age;
         }

         boolean flag2 = this.hurtAge >= 0 && this.age - this.hurtAge >= 1 || this.endAge >= 0 && this.age - this.endAge >= 2;
         if (!flag2) {
            return null;
         }

         boolean flag3 = this.hurtAge >= 0 && this.best < 2.0 && Math.abs(this.hurtAge - this.bestAge) <= 4;
         double amount15 = !Double.isNaN(this.lead) && this.across < 1.5 && Math.abs(this.lead) <= 6.0 ? this.lead : Double.NaN;
         return new ShotFeedback.Result(flag3, this.best == Double.MAX_VALUE ? 0.0 : this.best, amount15, this.used);
      }
   }

   public static final class Result {
      public final boolean hit;
      public final double distance;
      public final double lead;
      public final int used;

      Result(boolean flag, double amount, double amount2, int index) {
         this.hit = flag;
         this.distance = amount;
         this.lead = amount2;
         this.used = index;
      }
   }
}
