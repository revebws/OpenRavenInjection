package keystrokesmod.utility.prediction;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public final class BowPredictor {
   public static final int DEFAULT_SMOOTHING_TICKS = 4;
   public static final int MIN_SMOOTHING_TICKS = 3;
   public static final int MAX_SMOOTHING_TICKS = 5;
   public static final double PING_ONE_WAY_FACTOR = 0.5;
   public static final double TICK_MS = 50.0;
   public static final int MAX_FLIGHT_TICKS = 100;
   public static final int PITCH_SCAN_STEPS = 36;
   public static final int PITCH_ITERATIONS = 18;
   public static final int YAW_ITERATIONS = 2;
   public static final int LEAD_ITERATIONS = 5;
   public static final double LEAD_EPSILON_TICKS = 0.05;
   public static final double DEFAULT_AIM_HEIGHT = 0.55;
   public static final double STRAFE_ANGLE_THRESHOLD = 30.0;
   public static final double STRAFE_MIN_FACTOR = 0.35;
   public static final double STRAFE_MIN_SPEED = 0.03;
   public static final double TELEPORT_DISTANCE = 8.0;
   public static final float MIN_SHOT_POWER = 0.1F;
   public static final float ARROW_SPEED_PER_POWER = 3.0F;
   public static final double ARROW_DRAG = 0.99F;
   public static final double ARROW_WATER_DRAG = 0.6F;
   public static final double ARROW_GRAVITY = 0.05F;
   public static final float ARROW_SPAWN_SIDE = 0.16F;
   public static final double ARROW_SPAWN_DROP = 0.1F;
   public static final double ARROW_HIT_EXPAND = 0.3F;
   public static final float HOOK_SPEED = 1.5F;
   public static final double HOOK_DRAG = 0.92F;
   public static final double HOOK_GRAVITY = 0.04F;
   public static final int HOOK_MAX_TICKS = 30;
   public static final int LEAD_BUFFER_TICKS = 40;
   public static final double PLAYER_GRAVITY = 0.08;
   public static final double PLAYER_AIR_DRAG = 0.98F;
   public int smoothingTicks = 4;
   public double aimHeight = 0.55;
   public int pingMs = -1;
   public double extraLeadTicks = 0.0;
   public boolean strafeDamping = true;
   public boolean waterDrag = true;
   private final Minecraft mc = Minecraft.getMinecraft();
   private final Map<Integer, BowPredictor.Track> tracks = new HashMap<>();
   private World world;
   private int targetId = Integer.MIN_VALUE;
   private double lastFlight = Double.NaN;

   public void update() {
      WorldClient theWorld2 = this.mc.theWorld;
      if (theWorld2 != this.world) {
         this.reset();
         this.world = theWorld2;
      }

      if (theWorld2 != null && this.mc.thePlayer != null) {
         HashSet hashSet = new HashSet();

         for (EntityPlayer entityPlayer : theWorld2.playerEntities) {
            if (entityPlayer != this.mc.thePlayer && !entityPlayer.isDead) {
               this.record(entityPlayer);
               hashSet.add(entityPlayer.getEntityId());
            }
         }

         this.tracks.keySet().retainAll(hashSet);
      }
   }

   public void record(EntityLivingBase entityLivingBase) {
      BowPredictor.Track entityId = this.tracks.get(entityLivingBase.getEntityId());
      if (entityId == null) {
         this.tracks.put(entityLivingBase.getEntityId(), entityId = new BowPredictor.Track());
      }

      if (entityId.tick != entityLivingBase.ticksExisted) {
         entityId.tick = entityLivingBase.ticksExisted;
         double amount = entityLivingBase.posX - entityLivingBase.lastTickPosX;
         double amount2 = entityLivingBase.posY - entityLivingBase.lastTickPosY;
         double amount3 = entityLivingBase.posZ - entityLivingBase.lastTickPosZ;
         if (amount * amount + amount2 * amount2 + amount3 * amount3 > 64.0) {
            entityId.deltas.clear();
         }

         entityId.deltas.addLast(new double[]{amount, amount2, amount3});
         int index = MathHelper.clamp_int(this.smoothingTicks, 3, 5);

         while (entityId.deltas.size() > index) {
            entityId.deltas.removeFirst();
         }
      }
   }

   public void reset() {
      this.tracks.clear();
      this.targetId = Integer.MIN_VALUE;
      this.lastFlight = Double.NaN;
   }

   public void selectTarget(EntityLivingBase entityLivingBase) {
      int index = entityLivingBase == null ? Integer.MIN_VALUE : entityLivingBase.getEntityId();
      if (index != this.targetId) {
         this.targetId = index;
         this.lastFlight = Double.NaN;
      }
   }

   public Vec3 velocity(EntityLivingBase entityLivingBase) {
      BowPredictor.Track entityId = this.tracks.get(entityLivingBase.getEntityId());
      if (entityId != null && !entityId.deltas.isEmpty()) {
         double amount = 0.0;
         double amount2 = 0.0;

         for (double[] amounts : entityId.deltas) {
            amount += amounts[0];
            amount2 += amounts[2];
         }

         int index = entityId.deltas.size();
         double amount3 = this.strafeDamping ? strafeFactor(entityId) : 1.0;
         return new Vec3(amount / index * amount3, entityId.deltas.peekLast()[1], amount2 / index * amount3);
      } else {
         return new Vec3(
            entityLivingBase.posX - entityLivingBase.lastTickPosX,
            entityLivingBase.posY - entityLivingBase.lastTickPosY,
            entityLivingBase.posZ - entityLivingBase.lastTickPosZ
         );
      }
   }

   private static double strafeFactor(BowPredictor.Track track) {
      double amount = 0.0;
      double amount2 = Double.NaN;
      int index = 0;

      for (double[] amounts : track.deltas) {
         if (Math.sqrt(amounts[0] * amounts[0] + amounts[2] * amounts[2]) < 0.03) {
            amount2 = Double.NaN;
         } else {
            double amount3 = Math.toDegrees(Math.atan2(amounts[2], amounts[0]));
            if (!Double.isNaN(amount2)) {
               amount += Math.abs(MathHelper.wrapAngleTo180_double(amount3 - amount2));
               index++;
            }

            amount2 = amount3;
         }
      }

      if (index == 0) {
         return 1.0;
      }

      double amount4 = amount / index;
      return amount4 <= 30.0 ? 1.0 : Math.max(0.35, 1.0 - (amount4 - 30.0) / 150.0);
   }

   public Vec3[] predictPath(EntityLivingBase entityLivingBase, int index) {
      Vec3 vec3 = this.velocity(entityLivingBase);
      double xCoord2 = vec3.xCoord;
      double zCoord2 = vec3.zCoord;
      double amount = entityLivingBase.onGround ? -0.0784000015258789 : (vec3.yCoord - 0.08) * 0.98F;
      AxisAlignedBB entityBoundingBox = entityLivingBase.getEntityBoundingBox();
      Vec3[] vec3s = new Vec3[index + 1];
      vec3s[0] = new Vec3(entityLivingBase.posX, entityLivingBase.posY, entityLivingBase.posZ);

      for (int i = 1; i <= index; i++) {
         List<AxisAlignedBB> collidingBoundingBoxes = entityLivingBase.worldObj.getCollidingBoundingBoxes(entityLivingBase, entityBoundingBox.addCoord(xCoord2, amount, zCoord2));
         double amount2 = amount;

         for (AxisAlignedBB axisAlignedBB : (Iterable<AxisAlignedBB>) collidingBoundingBoxes) {
            amount2 = axisAlignedBB.calculateYOffset(entityBoundingBox, amount2);
         }

         entityBoundingBox = entityBoundingBox.offset(0.0, amount2, 0.0);
         double amount3 = xCoord2;

         for (AxisAlignedBB axisAlignedBB2 : (Iterable<AxisAlignedBB>) collidingBoundingBoxes) {
            amount3 = axisAlignedBB2.calculateXOffset(entityBoundingBox, amount3);
         }

         entityBoundingBox = entityBoundingBox.offset(amount3, 0.0, 0.0);
         double amount4 = zCoord2;

         for (AxisAlignedBB axisAlignedBB3 : collidingBoundingBoxes) {
            amount4 = axisAlignedBB3.calculateZOffset(entityBoundingBox, amount4);
         }

         entityBoundingBox = entityBoundingBox.offset(0.0, 0.0, amount4);
         if (amount3 != xCoord2) {
            xCoord2 = 0.0;
         }

         if (amount4 != zCoord2) {
            zCoord2 = 0.0;
         }

         if (amount2 != amount) {
            amount = 0.0;
         }

         amount = (amount - 0.08) * 0.98F;
         vec3s[i] = new Vec3((entityBoundingBox.minX + entityBoundingBox.maxX) * 0.5, entityBoundingBox.minY, (entityBoundingBox.minZ + entityBoundingBox.maxZ) * 0.5);
      }

      return vec3s;
   }

   public static Vec3 pathAt(Vec3[] vec3s, double amount) {
      double amount2 = Math.max(0.0, Math.min(vec3s.length - 1, amount));
      int index = (int)Math.floor(amount2);
      if (index >= vec3s.length - 1) {
         return vec3s[vec3s.length - 1];
      }

      double amount3 = amount2 - index;
      Vec3 vec3 = vec3s[index];
      Vec3 vec32 = vec3s[index + 1];
      return new Vec3(
         vec3.xCoord + (vec32.xCoord - vec3.xCoord) * amount3, vec3.yCoord + (vec32.yCoord - vec3.yCoord) * amount3, vec3.zCoord + (vec32.zCoord - vec3.zCoord) * amount3
      );
   }

   public double pingTicks() {
      double amount = this.pingMs >= 0 ? this.pingMs : this.autoPing();
      return amount * 0.5 / 50.0 + Math.max(0.0, this.extraLeadTicks);
   }

   private int autoPing() {
      NetHandlerPlayClient netHandler = this.mc.getNetHandler();
      if (netHandler != null && this.mc.thePlayer != null) {
         NetworkPlayerInfo uniqueID = netHandler.getPlayerInfo(this.mc.thePlayer.getUniqueID());
         return uniqueID == null ? 0 : Math.max(0, uniqueID.getResponseTime());
      } else {
         return 0;
      }
   }

   public static float power(int index) {
      float value = index / 20.0F;
      return Math.min(1.0F, (value * value + value * 2.0F) / 3.0F);
   }

   public BowPredictor.Result solve(EntityLivingBase entityLivingBase, int index) {
      return power(index) < 0.1F ? null : this.solve(entityLivingBase, BowPredictor.Projectile.arrow(index));
   }

   public BowPredictor.Result solve(EntityLivingBase entityLivingBase, BowPredictor.Projectile projectile) {
      if (entityLivingBase != null && this.mc.thePlayer != null && this.mc.theWorld != null) {
         this.selectTarget(entityLivingBase);
         double amount = this.pingTicks();
         double amount2 = entityLivingBase.height * this.aimHeight;
         Vec3[] vec3s = this.predictPath(entityLivingBase, projectile.maxTicks + 40);
         BowPredictor.Aim aim2 = this.aim(vec3s[0].addVector(0.0, amount2, 0.0), projectile);
         double amount3 = aim2.reachable ? aim2.flight : (Double.isNaN(this.lastFlight) ? 0.0 : this.lastFlight);
         Vec3 vec3 = vec3s[0];

         for (int i = 0; i < 5 && aim2.reachable; i++) {
            vec3 = pathAt(vec3s, amount3 + amount);
            BowPredictor.Aim aim3 = this.aim(vec3.addVector(0.0, amount2, 0.0), projectile);
            if (!aim3.reachable) {
               break;
            }

            boolean flag = Math.abs(aim3.flight - amount3) < 0.05;
            aim2 = aim3;
            amount3 = aim3.flight;
            if (flag) {
               break;
            }
         }

         this.lastFlight = aim2.reachable ? amount3 : Double.NaN;
         Vec3 vec32 = vec3.addVector(0.0, amount2, 0.0);
         AxisAlignedBB axisAlignedBB = boxAt(entityLivingBase, vec3);
         boolean flag2 = aim2.reachable && this.isBlocked(aim2.yaw, aim2.pitch, projectile, axisAlignedBB, (int)Math.ceil(amount3) + 2);
         return new BowPredictor.Result(MathHelper.wrapAngleTo180_float(aim2.yaw), aim2.pitch, vec32, axisAlignedBB, amount3, amount3 + amount, aim2.reachable, flag2);
      } else {
         return null;
      }
   }

   public BowPredictor.Shot shot(EntityLivingBase entityLivingBase, float value, float value2, BowPredictor.Projectile projectile) {
      WorldClient theWorld2 = this.mc.theWorld;
      if (entityLivingBase != null && theWorld2 != null && this.mc.thePlayer != null) {
         double amount = this.pingTicks();
         Vec3[] vec3s = this.predictPath(entityLivingBase, projectile.maxTicks + 40);
         double[] amounts = motion(value, value2, projectile.speed);
         Vec3 vec3 = this.spawn(value);

         for (int i = 1; i <= projectile.maxTicks; i++) {
            boolean flag = this.waterDrag && theWorld2.getBlockState(new BlockPos(vec3)).getBlock().getMaterial() == Material.water;
            Vec3 vec32 = vec3.addVector(amounts[0], amounts[1], amounts[2]);
            MovingObjectPosition movingObjectPosition = theWorld2.rayTraceBlocks(vec3, vec32, false, true, false);
            Vec3 vec33 = movingObjectPosition != null && movingObjectPosition.hitVec != null ? movingObjectPosition.hitVec : vec32;
            AxisAlignedBB axisAlignedBB = boxAt(entityLivingBase, pathAt(vec3s, i + amount));
            AxisAlignedBB axisAlignedBB2 = axisAlignedBB.expand(0.3F, 0.3F, 0.3F);
            if (axisAlignedBB2.isVecInside(vec3) || axisAlignedBB2.calculateIntercept(vec3, vec33) != null) {
               return new BowPredictor.Shot(i, axisAlignedBB);
            }

            if (movingObjectPosition != null) {
               return new BowPredictor.Shot(-1, null);
            }

            vec3 = vec32;
            double amount2 = flag ? projectile.waterDrag : projectile.drag;
            amounts[0] *= amount2;
            amounts[1] = projectile.vertical(amounts[1], amount2);
            amounts[2] *= amount2;
         }

         return new BowPredictor.Shot(-1, null);
      } else {
         return new BowPredictor.Shot(-1, null);
      }
   }

   private static AxisAlignedBB boxAt(EntityLivingBase entityLivingBase, Vec3 vec3) {
      double amount = entityLivingBase.width * 0.5;
      return new AxisAlignedBB(
         vec3.xCoord - amount, vec3.yCoord, vec3.zCoord - amount, vec3.xCoord + amount, vec3.yCoord + entityLivingBase.height, vec3.zCoord + amount
      );
   }

   private BowPredictor.Aim aim(Vec3 vec3, BowPredictor.Projectile projectile) {
      float value = yawTo(this.mc.thePlayer.posX, this.mc.thePlayer.posZ, vec3);

      for (int i = 0; i < 2; i++) {
         Vec3 vec32 = this.spawn(value);
         value = yawTo(vec32.xCoord, vec32.zCoord, vec3);
      }

      Vec3 vec33 = this.spawn(value);
      double amount = vec3.xCoord - vec33.xCoord;
      double amount2 = vec3.zCoord - vec33.zCoord;
      double amount3 = Math.sqrt(amount * amount + amount2 * amount2);
      double amount4 = vec3.yCoord - vec33.yCoord;
      float value2 = Float.NaN;
      double amount5 = Double.NEGATIVE_INFINITY;

      for (int j = 0; j <= 36; j++) {
         float value3 = -90.0F + 180.0F * j / 36.0F;
         double[] amounts = crossing(value, value3, projectile, amount3);
         if (amounts != null && amounts[0] > amount5) {
            amount5 = amounts[0];
            value2 = value3;
         }
      }

      if (!Float.isNaN(value2) && !(amount5 < amount4)) {
         float value4 = value2;
         float value5 = 90.0F;

         for (int k = 0; k < 18; k++) {
            float value6 = (value4 + value5) * 0.5F;
            double[] amounts2 = crossing(value, value6, projectile, amount3);
            if (amounts2 != null && amounts2[0] >= amount4) {
               value4 = value6;
            } else {
               value5 = value6;
            }
         }

         double[] amounts3 = crossing(value, value4, projectile, amount3);
         return amounts3 == null ? new BowPredictor.Aim(value, value4, projectile.maxTicks, false) : new BowPredictor.Aim(value, value4, amounts3[1], true);
      } else {
         float value7 = Float.isNaN(value2) ? 0.0F : value2;
         double[] amounts4 = crossing(value, value7, projectile, amount3);
         return new BowPredictor.Aim(value, value7, amounts4 == null ? projectile.maxTicks : amounts4[1], false);
      }
   }

   private static float yawTo(double amount, double amount2, Vec3 vec3) {
      return (float)(Math.atan2(vec3.zCoord - amount2, vec3.xCoord - amount) * 180.0 / Math.PI) - 90.0F;
   }

   private Vec3 spawn(float value) {
      float value2 = value / 180.0F * (float) Math.PI;
      return new Vec3(
         this.mc.thePlayer.posX - MathHelper.cos(value2) * 0.16F,
         this.mc.thePlayer.posY + this.mc.thePlayer.getEyeHeight() - 0.1F,
         this.mc.thePlayer.posZ - MathHelper.sin(value2) * 0.16F
      );
   }

   private static double[] motion(float value, float value2, double amount) {
      float value3 = value / 180.0F * (float) Math.PI;
      float value4 = value2 / 180.0F * (float) Math.PI;
      double amount2 = -MathHelper.sin(value3) * MathHelper.cos(value4);
      double amount3 = -MathHelper.sin(value4);
      double amount4 = MathHelper.cos(value3) * MathHelper.cos(value4);
      double amount5 = MathHelper.sqrt_double(amount2 * amount2 + amount3 * amount3 + amount4 * amount4);
      return new double[]{amount2 / amount5 * amount, amount3 / amount5 * amount, amount4 / amount5 * amount};
   }

   private static double[] crossing(float value, float value2, BowPredictor.Projectile projectile, double amount) {
      double[] amounts = motion(value, value2, projectile.speed);
      double amount2 = Math.sqrt(amounts[0] * amounts[0] + amounts[2] * amounts[2]);
      double amount3 = amounts[1];
      double amount4 = 0.0;
      double amount5 = 0.0;

      for (int i = 0; i < projectile.maxTicks; i++) {
         if (amount4 + amount2 >= amount) {
            double amount6 = amount2 <= 0.0 ? 0.0 : (amount - amount4) / amount2;
            return new double[]{amount5 + amount3 * amount6, i + amount6};
         }

         amount4 += amount2;
         amount5 += amount3;
         amount2 *= projectile.drag;
         amount3 = projectile.vertical(amount3, projectile.drag);
      }

      return null;
   }

   public boolean isBlocked(float value, float value2, float value3, AxisAlignedBB axisAlignedBB, int index) {
      return this.isBlocked(value, value2, new BowPredictor.Projectile(value3 * 3.0F, 0.05F, 0.99F, 0.6F, false, 100), axisAlignedBB, index);
   }

   public boolean isBlocked(float value, float value2, BowPredictor.Projectile projectile, AxisAlignedBB axisAlignedBB, int index) {
      WorldClient theWorld2 = this.mc.theWorld;
      if (theWorld2 != null && this.mc.thePlayer != null) {
         AxisAlignedBB axisAlignedBB2 = axisAlignedBB.expand(0.3F, 0.3F, 0.3F);
         double[] amounts = motion(value, value2, projectile.speed);
         Vec3 vec3 = this.spawn(value);

         for (int i = 0; i < Math.min(index, projectile.maxTicks); i++) {
            boolean flag = this.waterDrag && theWorld2.getBlockState(new BlockPos(vec3)).getBlock().getMaterial() == Material.water;
            Vec3 vec32 = vec3.addVector(amounts[0], amounts[1], amounts[2]);
            MovingObjectPosition movingObjectPosition = theWorld2.rayTraceBlocks(vec3, vec32, false, true, false);
            Vec3 vec33 = movingObjectPosition != null && movingObjectPosition.hitVec != null ? movingObjectPosition.hitVec : vec32;
            if (axisAlignedBB2.isVecInside(vec3) || axisAlignedBB2.calculateIntercept(vec3, vec33) != null) {
               return false;
            }

            if (movingObjectPosition != null) {
               return true;
            }

            vec3 = vec32;
            double amount = flag ? projectile.waterDrag : projectile.drag;
            amounts[0] *= amount;
            amounts[1] = projectile.vertical(amounts[1], amount);
            amounts[2] *= amount;
         }

         return false;
      } else {
         return false;
      }
   }

   private static final class Aim {
      final float yaw;
      final float pitch;
      final double flight;
      final boolean reachable;

      Aim(float value, float value2, double amount, boolean flag) {
         this.yaw = value;
         this.pitch = value2;
         this.flight = amount;
         this.reachable = flag;
      }
   }

   public static final class Projectile {
      public static final BowPredictor.Projectile FISH_HOOK = new BowPredictor.Projectile(1.5, 0.04F, 0.92F, 0.92F, true, 30);
      public final double speed;
      public final double gravity;
      public final double drag;
      public final double waterDrag;
      public final boolean gravityBeforeDrag;
      public final int maxTicks;

      public Projectile(double amount, double amount2, double amount3, double amount4, boolean flag, int index) {
         this.speed = amount;
         this.gravity = amount2;
         this.drag = amount3;
         this.waterDrag = amount4;
         this.gravityBeforeDrag = flag;
         this.maxTicks = index;
      }

      public static BowPredictor.Projectile arrow(int index) {
         return new BowPredictor.Projectile(BowPredictor.power(index) * 3.0F, 0.05F, 0.99F, 0.6F, false, 100);
      }

      double vertical(double amount, double amount2) {
         return this.gravityBeforeDrag ? (amount - this.gravity) * amount2 : amount * amount2 - this.gravity;
      }
   }

   public static final class Result {
      public final float yaw;
      public final float pitch;
      public final Vec3 predictedPos;
      public final AxisAlignedBB predictedBox;
      public final double flightTicks;
      public final double leadTicks;
      public final boolean reachable;
      public final boolean isBlocked;

      Result(float value, float value2, Vec3 vec3, AxisAlignedBB axisAlignedBB, double amount, double amount2, boolean flag, boolean flag2) {
         this.yaw = value;
         this.pitch = value2;
         this.predictedPos = vec3;
         this.predictedBox = axisAlignedBB;
         this.flightTicks = amount;
         this.leadTicks = amount2;
         this.reachable = flag;
         this.isBlocked = flag2;
      }

      public boolean canShoot() {
         return this.reachable && !this.isBlocked;
      }
   }

   public static final class Shot {
      public final int hitTick;
      public final AxisAlignedBB box;

      Shot(int index, AxisAlignedBB axisAlignedBB) {
         this.hitTick = index;
         this.box = axisAlignedBB;
      }
   }

   private static final class Track {
      final ArrayDeque<double[]> deltas = new ArrayDeque<>();
      int tick = Integer.MIN_VALUE;

      Track() {
      }
   }
}
