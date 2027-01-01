package keystrokesmod.utility.prediction;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import keystrokesmod.utility.RotationUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public final class MovementPredictor {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static final double ERRATIC_DECAY = 0.85;
   private static final double GROUND_SLIP = 0.546;
   private static final double AIR_SLIP = 0.91;
   private static final double[] SCALES = new double[]{1.0, 0.2};
   private static final double SWITCH_MARGIN = 0.03;
   private static final int[] EVALS = new int[]{5, 10, 16, 24, 32};
   private static final int SPAN = 33;
   private static final double BLEND_GAIN = 5.0;
   private static final int CURRENT = 0;
   private static final int INTENT = 1;
   private static final int REVERSE = 2;
   private static final int STOP = 3;
   private static final int ORBIT = 4;
   private static final int MODELS = 5;
   private static final String[] MODEL_NAMES = new String[]{"Current", "Intent", "Reverse", "Stop", "Orbit"};
   private static final double HABIT_DECAY = 0.985;
   private static final double HABIT_TRUST = 0.5;
   private static final double SHARPNESS = 9.0;
   private static final double MIN_WEIGHT = 0.06;
   private static final double THREAT_ANGLE = 35.0;
   private static final int HABIT_LIMIT = 64;
   private final Map<Integer, MovementPredictor.Track> tracks = new HashMap<>();
   private final Map<UUID, MovementPredictor.Habit> habits = new HashMap<>();
   private World habitWorld;

   public void clear() {
      this.tracks.clear();
   }

   public void update(double range) {
      this.update(range, false);
   }

   public void update(double amount, boolean flag) {
      if (mc.theWorld != this.habitWorld) {
         this.habits.clear();
         this.habitWorld = mc.theWorld;
      }

      Iterator iterator2 = this.tracks.entrySet().iterator();

      while (iterator2.hasNext()) {
         MovementPredictor.Track value = (MovementPredictor.Track)((Entry)iterator2.next()).getValue();
         if (value.player.isDead || !mc.theWorld.playerEntities.contains(value.player)) {
            iterator2.remove();
         }
      }

      double amount2 = amount + 8.0;

      for (EntityPlayer entityPlayer : mc.theWorld.playerEntities) {
         if (entityPlayer != mc.thePlayer && !(mc.thePlayer.getDistanceSqToEntity(entityPlayer) > amount2 * amount2)) {
            MovementPredictor.Track entityId = this.tracks.get(entityPlayer.getEntityId());
            if (entityId == null || entityId.player != entityPlayer) {
               entityId = new MovementPredictor.Track(entityPlayer, this.habit(entityPlayer));
               this.tracks.put(entityPlayer.getEntityId(), entityId);
            }

            entityId.update(mc.thePlayer.posX, mc.thePlayer.posZ);
            entityId.threatened = flag && threatened(entityPlayer);
            entityId.decode();
            this.score(entityId);
         }
      }
   }

   private MovementPredictor.Habit habit(EntityPlayer entityPlayer) {
      UUID uniqueID = entityPlayer.getUniqueID();
      MovementPredictor.Habit habit2 = this.habits.get(uniqueID);
      if (habit2 == null) {
         if (this.habits.size() >= 64) {
            this.habits.clear();
         }

         habit2 = new MovementPredictor.Habit();
         this.habits.put(uniqueID, habit2);
      }

      return habit2;
   }

   private static boolean threatened(EntityPlayer entityPlayer) {
      double amount = entityPlayer.posX - mc.thePlayer.posX;
      double amount2 = entityPlayer.posZ - mc.thePlayer.posZ;
      float value = (float)(Math.atan2(amount2, amount) * 180.0 / Math.PI) - 90.0F;
      return Math.abs(MathHelper.wrapAngleTo180_float(value - RotationUtils.serverRotations[0])) < 35.0;
   }

   public Vec3[] predict(EntityPlayer player, int length) {
      MovementPredictor.Track track = this.tracks.get(player.getEntityId());
      Vec3[] path = new Vec3[Math.max(1, length)];
      if (track != null && track.count > 0 && track.still()) {
         this.stand(player, track, path);
         return path;
      } else {
         this.build(player, track, path);
         this.limit(player, track, path);
         return path;
      }
   }

   public MovementPredictor.Hypotheses hypotheses(EntityPlayer entityPlayer, int index) {
      MovementPredictor.Track entityId = this.tracks.get(entityPlayer.getEntityId());
      int index2 = Math.max(1, index);
      if (entityId != null && entityId.count != 0 && entityId.decoded && !entityId.still()) {
         if (entityId.cached != null && entityId.cachedAge == entityId.age && entityId.cached.paths[0].length == index2) {
            return entityId.cached;
         }

         int index3 = entityId.threatened ? 1 : 0;
         double[][] amounts = blend(entityId.score, entityId.habit.score[index3], entityId.habit.samples[index3]);
         ArrayList<Vec3[]> arrayList = new ArrayList<>();
         ArrayList<double[]> arrayList2 = new ArrayList<>();
         ArrayList arrayList3 = new ArrayList();

         for (int i = 0; i < 5; i++) {
            double amount = 0.0;

            for (double amount2 : amounts[i]) {
               amount = Math.max(amount, amount2);
            }

            if (!(amount <= 0.0)) {
               Vec3[] vec3s = new Vec3[index2];
               this.follow(i, entityPlayer, entityId, vec3s, true);
               this.limit(entityPlayer, entityId, vec3s);
               arrayList.add(vec3s);
               arrayList2.add(amounts[i]);
               arrayList3.add(i);
            }
         }

         int[] indexs = new int[arrayList3.size()];

         for (int j = 0; j < indexs.length; j++) {
            indexs[j] = (Integer)arrayList3.get(j);
         }

         entityId.cached = new MovementPredictor.Hypotheses(arrayList.toArray(new Vec3[0][]), arrayList2.toArray(new double[0][]), indexs);
         entityId.cachedAge = entityId.age;
         return entityId.cached;
      } else {
         return MovementPredictor.Hypotheses.single(this.predict(entityPlayer, index2));
      }
   }

   static double[][] blend(double[][] amounts, double[][] amounts2, int index) {
      double amount = 0.5 * index / (index + 60.0);
      double[][] amounts3 = new double[5][EVALS.length];

      for (int i = 0; i < EVALS.length; i++) {
         double amount2 = 0.0;

         for (int j = 0; j < 5; j++) {
            double amount3 = amounts[j][i] * (1.0 - amount) + amounts2[j][i] * amount;
            amounts3[j][i] = Math.exp(9.0 * amount3);
            amount2 += amounts3[j][i];
         }

         double amount4 = 0.0;

         for (int k = 0; k < 5; k++) {
            amounts3[k][i] = amounts3[k][i] / amount2;
            if (amounts3[k][i] < 0.06) {
               amounts3[k][i] = 0.0;
            }

            amount4 += amounts3[k][i];
         }

         for (int m = 0; m < 5; m++) {
            amounts3[m][i] = amounts3[m][i] / amount4;
         }
      }

      return amounts3;
   }

   static double interpolate(double[] amounts, int index) {
      if (index <= EVALS[0]) {
         return amounts[0];
      }

      for (int i = 1; i < EVALS.length; i++) {
         if (index <= EVALS[i]) {
            double amount = (double)(index - EVALS[i - 1]) / (EVALS[i] - EVALS[i - 1]);
            return amounts[i - 1] + (amounts[i] - amounts[i - 1]) * amount;
         }
      }

      return amounts[EVALS.length - 1];
   }

   static double prior(int index) {
      return index == 0 ? 0.52 : (index == 1 ? 0.5 : 0.45);
   }

   private void limit(EntityPlayer entityPlayer, MovementPredictor.Track track, Vec3[] vec3s) {
      AxisAlignedBB axisAlignedBB = start(entityPlayer, track);
      double amount = track == null ? 0.4 : track.speed(true) / 0.45399999999999996 * 1.2;

      for (int i = 0; i < vec3s.length; i++) {
         double amount2 = vec3s[i].xCoord - axisAlignedBB.minX;
         double amount3 = vec3s[i].zCoord - axisAlignedBB.minZ;
         double amount4 = Math.sqrt(amount2 * amount2 + amount3 * amount3);
         double amount5 = amount * (i + 2);
         if (!(amount4 <= amount5)) {
            double amount6 = amount5 / amount4;
            vec3s[i] = new Vec3(axisAlignedBB.minX + amount2 * amount6, vec3s[i].yCoord, axisAlignedBB.minZ + amount3 * amount6);
         }
      }
   }

   private void follow(int index, EntityPlayer entityPlayer, MovementPredictor.Track track, Vec3[] vec3s, boolean flag) {
      if (index == 0) {
         this.current(entityPlayer, track, vec3s, flag);
      } else if (index == 1) {
         this.intent(entityPlayer, track, vec3s, flag);
      } else if (index == 2) {
         this.reverse(entityPlayer, track, vec3s, flag);
      } else if (index == 3) {
         this.stop(entityPlayer, track, vec3s, flag);
      } else {
         this.orbit(entityPlayer, track, vec3s, flag);
      }
   }

   public Vec3[] halt(EntityPlayer player, int length) {
      MovementPredictor.Track track = this.tracks.get(player.getEntityId());
      Vec3[] path = new Vec3[Math.max(1, length)];
      boolean known = track != null && track.count > 0;
      double vx = known && track.decoded ? track.mx : (known ? track.vx : player.posX - player.lastTickPosX);
      double vz = known && track.decoded ? track.mz : (known ? track.vz : player.posZ - player.lastTickPosZ);
      double vy = known ? track.vy : player.posY - player.lastTickPosY;
      MovementPredictor.Body body = new MovementPredictor.Body(start(player, track), vx, player.onGround && vy <= 0.0 ? 0.0 : vy, vz);

      for (int i = 0; i < path.length; i++) {
         if (i > 0) {
            body.move(player, false);
            double slip = body.landed ? 0.546 : 0.91;
            body.vx *= slip;
            body.vz *= slip;
         }

         path[i] = new Vec3(body.box.minX, body.box.minY, body.box.minZ);
      }

      return path;
   }

   private void stand(EntityPlayer player, MovementPredictor.Track track, Vec3[] path) {
      MovementPredictor.Body body = new MovementPredictor.Body(start(player, track), 0.0, player.onGround && track.vy <= 0.0 ? 0.0 : track.vy, 0.0);
      boolean autoJump = track.jumping();

      for (int i = 0; i < path.length; i++) {
         if (i > 0) {
            body.vx = 0.0;
            body.vz = 0.0;
            body.move(player, autoJump);
         }

         path[i] = new Vec3(body.box.minX, body.box.minY, body.box.minZ);
      }
   }

   private void build(EntityPlayer player, MovementPredictor.Track track, Vec3[] path) {
      if (track != null && track.count != 0 && track.decoded) {
         double[] weights = new double[EVALS.length];
         boolean any = false;

         for (int e = 0; e < EVALS.length; e++) {
            weights[e] = Math.max(0.0, Math.min(1.0, 0.5 + (track.score[1][e] - track.score[0][e]) * 5.0));
            any |= weights[e] > 0.0;
         }

         this.current(player, track, path, true);
         if (any) {
            Vec3[] other = new Vec3[path.length];
            this.intent(player, track, other, true);

            for (int i = 0; i < path.length; i++) {
               int e = 0;

               for (int j = 1; j < EVALS.length; j++) {
                  if (Math.abs(EVALS[j] - i) < Math.abs(EVALS[e] - i)) {
                     e = j;
                  }
               }

               double weight = weights[e];
               if (!(weight <= 0.0)) {
                  Vec3 base = path[i];
                  Vec3 next = other[i];
                  path[i] = new Vec3(
                     base.xCoord + (next.xCoord - base.xCoord) * weight,
                     base.yCoord + (next.yCoord - base.yCoord) * weight,
                     base.zCoord + (next.zCoord - base.zCoord) * weight
                  );
               }
            }
         }
      } else {
         this.current(player, track, path, true);
      }
   }

   private void score(MovementPredictor.Track track) {
      EntityPlayer player = track.player;
      double halfX = (player.getEntityBoundingBox().maxX - player.getEntityBoundingBox().minX) * 0.5;
      double halfZ = (player.getEntityBoundingBox().maxZ - player.getEntityBoundingBox().minZ) * 0.5;
      double x = track.x();
      double z = track.z();
      double lx = x - mc.thePlayer.posX;
      double lz = z - mc.thePlayer.posZ;
      double length = Math.sqrt(lx * lx + lz * lz);
      if (length > 0.001) {
         lx /= length;
         lz /= length;

         for (int e = 0; e < EVALS.length; e++) {
            if (track.scored >= EVALS[e]) {
               int slot = (track.scored - EVALS[e]) % 33;

               for (int model = 0; model < 5; model++) {
                  double ex = track.guessX[model][e][slot] - x;
                  double ez = track.guessZ[model][e][slot] - z;
                  double across = Math.abs(-ex * lz + ez * lx);
                  double along = Math.abs(ex * lx + ez * lz);
                  double hit = across < 0.6 && along < 1.0 ? 1.0 : 0.0;
                  track.score[model][e] = track.score[model][e] * 0.95 + hit * 0.05;
                  track.habit.record(track.guessThreat[slot], model, e, hit);
               }
            }
         }
      }

      int slot = track.scored % 33;
      track.guessThreat[slot] = track.threatened;

      for (int model = 0; model < 5; model++) {
         Vec3[] path = new Vec3[33];
         this.follow(model, player, track, path, false);

         for (int e = 0; e < EVALS.length; e++) {
            Vec3 end = path[EVALS[e]];
            track.guessX[model][e][slot] = end.xCoord + halfX;
            track.guessZ[model][e][slot] = end.zCoord + halfZ;
         }
      }

      track.scored++;
   }

   private void current(EntityPlayer player, MovementPredictor.Track track, Vec3[] path, boolean world) {
      boolean known = track != null && track.count > 0;
      double vx = known ? track.vx : player.posX - player.lastTickPosX;
      double vz = known ? track.vz : player.posZ - player.lastTickPosZ;
      double vy = known ? track.vy : player.posY - player.lastTickPosY;
      double yawRate = known ? track.yawRate : 0.0;
      boolean erratic = known && track.erratic();
      double shortVx = vx;
      double shortVz = vz;
      double period = known ? track.period() : Double.NaN;
      boolean rhythmic = !Double.isNaN(period);
      double sinceReversal = rhythmic ? track.age - track.reversalAges[(track.reversalCount - 1) % 4] : 0.0;
      double lineX = known ? track.uz : 0.0;
      double lineZ = known ? -track.ux : 0.0;
      double radial = shortVx * lineX + shortVz * lineZ;
      boolean autoJump = known && track.jumping();
      int skip = known ? track.stale : 0;
      AxisAlignedBB box = start(player, track);
      if (player.onGround && vy <= 0.0) {
         vy = 0.0;
      }

      double speed = Math.sqrt(vx * vx + vz * vz);
      double meX = mc.thePlayer.posX;
      double meZ = mc.thePlayer.posZ;
      double meVx = mc.thePlayer.posX - mc.thePlayer.lastTickPosX;
      double meVz = mc.thePlayer.posZ - mc.thePlayer.lastTickPosZ;
      boolean chasing = false;
      double forward = 0.0;
      double side = 0.0;
      if (speed > 0.05 && !erratic && !rhythmic) {
         double cx = (box.minX + box.maxX) * 0.5;
         double cz = (box.minZ + box.maxZ) * 0.5;
         double tx = meX - cx;
         double tz = meZ - cz;
         double reach = Math.sqrt(tx * tx + tz * tz);
         if (reach > 0.5 && facing(player.rotationYawHead, tx / reach, tz / reach)) {
            tx /= reach;
            tz /= reach;
            forward = vx * tx + vz * tz;
            side = vx * -tz + vz * tx;
            chasing = true;
         }
      }

      for (int i = -skip; i < path.length; i++) {
         if (i > -skip) {
            if (rhythmic) {
               int flips = (int)Math.floor((sinceReversal + Math.max(i, 0)) / period);
               double direction = (flips % 2 == 0 ? 1 : -1) * track.lateralSign * track.lateralSpeed;
               vx = radial * lineX + direction * track.ux;
               vz = radial * lineZ + direction * track.uz;
            } else if (erratic) {
               double weight = Math.pow(0.85, i + skip);
               vx = shortVx * weight;
               vz = shortVz * weight;
            } else if (chasing) {
               meX += meVx;
               meZ += meVz;
               double cx = (box.minX + box.maxX) * 0.5;
               double cz = (box.minZ + box.maxZ) * 0.5;
               double tx = meX - cx;
               double tz = meZ - cz;
               double distance = Math.sqrt(tx * tx + tz * tz);
               if (distance > 0.8) {
                  tx /= distance;
                  tz /= distance;
                  double approach = distance < 1.5 ? Math.min(forward, 0.0) : forward;
                  vx = approach * tx - side * tz;
                  vz = approach * tz + side * tx;
               } else {
                  vx = -side * tz;
                  vz = side * tx;
               }
            } else if (yawRate != 0.0) {
               double turn = Math.toRadians(yawRate);
               double cos = Math.cos(turn);
               double sin = Math.sin(turn);
               double rx = vx * cos - vz * sin;
               vz = vx * sin + vz * cos;
               vx = rx;
               yawRate *= 0.85;
            }

            if (!world) {
               box = box.offset(vx, 0.0, vz);
            } else {
               MovementPredictor.Body body = new MovementPredictor.Body(box, vx, vy, vz);
               body.move(player, autoJump);
               box = body.box;
               vx = body.vx;
               vy = body.vy;
               vz = body.vz;
            }
         }

         if (i >= 0) {
            path[i] = new Vec3(box.minX, box.minY, box.minZ);
         }
      }
   }

   private void intent(EntityPlayer player, MovementPredictor.Track track, Vec3[] path, boolean world) {
      AxisAlignedBB box = start(player, track);
      double vx = track.mx;
      double vz = track.mz;
      double vy = track.vy;
      boolean ground = player.onGround;
      if (ground && vy <= 0.0) {
         vy = 0.0;
      }

      boolean autoJump = track.jumping();
      boolean sprinting = player.isSprinting();
      double meX = mc.thePlayer.posX;
      double meZ = mc.thePlayer.posZ;
      double meVx = mc.thePlayer.posX - mc.thePlayer.lastTickPosX;
      double meVz = mc.thePlayer.posZ - mc.thePlayer.lastTickPosZ;
      double yaw = player.rotationYawHead;
      double cx = (box.minX + box.maxX) * 0.5;
      double cz = (box.minZ + box.maxZ) * 0.5;
      double tx = meX - cx;
      double tz = meZ - cz;
      double reach = Math.sqrt(tx * tx + tz * tz);
      boolean facing = reach > 0.5 && facing(yaw, tx / reach, tz / reach);
      double yawRate = track.yawRate;
      double period = track.inputPeriod();
      double since = Double.isNaN(period) ? 0.0 : track.age - track.flipAges[(track.flipCount - 1) % 4];
      double hold = Math.max(track.meanHold, track.age - track.inputSince);
      int gap = Math.min(track.age - track.observedAge, 8);

      for (int i = -gap; i < path.length; i++) {
         if (i > -gap) {
            int strafe = track.strafe;
            int now = Math.max(i, 0);
            if (!Double.isNaN(period) && strafe != 0) {
               int flips = (int)Math.floor((since + now) / period);
               if (flips % 2 != 0) {
                  strafe = -strafe;
               }
            }

            double weight = Double.isNaN(period) ? Math.exp(-now / hold) : 1.0;
            cx = (box.minX + box.maxX) * 0.5;
            cz = (box.minZ + box.maxZ) * 0.5;
            if (facing) {
               if (i > 0) {
                  meX += meVx;
                  meZ += meVz;
               }

               yaw = Math.toDegrees(Math.atan2(-(meX - cx), meZ - cz));
            } else {
               yaw += yawRate;
               yawRate *= 0.85;
            }

            double[] push = accel(track.forward, strafe, yaw, track.speed(ground) * track.scale * weight);
            vx += push[0];
            vz += push[1];
            if (!world) {
               box = box.offset(vx, 0.0, vz);
            } else {
               MovementPredictor.Body body = new MovementPredictor.Body(box, vx, vy, vz);
               body.move(player, autoJump);
               box = body.box;
               vx = body.vx;
               vy = body.vy;
               vz = body.vz;
               ground = body.landed;
               if (body.landed && autoJump && sprinting) {
                  double rad = Math.toRadians(yaw);
                  vx -= Math.sin(rad) * 0.2;
                  vz += Math.cos(rad) * 0.2;
               }
            }

            double slip = ground ? 0.546 : 0.91;
            vx *= slip;
            vz *= slip;
         }

         if (i >= 0) {
            path[i] = new Vec3(box.minX, box.minY, box.minZ);
         }
      }
   }

   private void reverse(EntityPlayer entityPlayer, MovementPredictor.Track track, Vec3[] vec3s, boolean flag) {
      AxisAlignedBB axisAlignedBB = start(entityPlayer, track);
      double amount = entityPlayer.onGround && track.vy <= 0.0 ? 0.0 : track.vy;
      double amount2 = track.uz;
      double amount3 = -track.ux;
      double amount4 = track.vx * amount2 + track.vz * amount3;
      double amount5 = track.vx * track.ux + track.vz * track.uz;
      double amount6 = Math.abs(amount5) >= 0.03 ? -amount5 : -track.lateralSign * track.lateralSpeed;
      double amount7 = track.period();
      if (Double.isNaN(amount7)) {
         amount7 = track.inputPeriod();
      }

      boolean flag2 = track.jumping();
      int stale2 = track.stale;

      for (int i = -stale2; i < vec3s.length; i++) {
         if (i > -stale2) {
            int index = Math.max(i, 0);
            double amount8 = !Double.isNaN(amount7) && (int)Math.floor(index / amount7) % 2 != 0 ? -amount6 : amount6;
            amount5 = amount5 * 0.546 + amount8 * 0.45399999999999996;
            double amount9 = amount4 * amount2 + amount5 * track.ux;
            double amount10 = amount4 * amount3 + amount5 * track.uz;
            if (!flag) {
               axisAlignedBB = axisAlignedBB.offset(amount9, 0.0, amount10);
            } else {
               MovementPredictor.Body body = new MovementPredictor.Body(axisAlignedBB, amount9, amount, amount10);
               body.move(entityPlayer, flag2);
               axisAlignedBB = body.box;
               amount = body.vy;
            }
         }

         if (i >= 0) {
            vec3s[i] = new Vec3(axisAlignedBB.minX, axisAlignedBB.minY, axisAlignedBB.minZ);
         }
      }
   }

   private void stop(EntityPlayer entityPlayer, MovementPredictor.Track track, Vec3[] vec3s, boolean flag) {
      AxisAlignedBB axisAlignedBB = start(entityPlayer, track);
      double amount = track.decoded ? track.mx : track.vx;
      double amount2 = track.decoded ? track.mz : track.vz;
      double amount3 = entityPlayer.onGround && track.vy <= 0.0 ? 0.0 : track.vy;
      boolean onGround2 = entityPlayer.onGround;

      for (int i = 0; i < vec3s.length; i++) {
         if (i > 0) {
            if (!flag) {
               axisAlignedBB = axisAlignedBB.offset(amount, 0.0, amount2);
            } else {
               MovementPredictor.Body body = new MovementPredictor.Body(axisAlignedBB, amount, amount3, amount2);
               body.move(entityPlayer, false);
               axisAlignedBB = body.box;
               amount = body.vx;
               amount3 = body.vy;
               amount2 = body.vz;
               onGround2 = body.landed;
            }

            double amount4 = onGround2 ? 0.546 : 0.91;
            amount *= amount4;
            amount2 *= amount4;
         }

         vec3s[i] = new Vec3(axisAlignedBB.minX, axisAlignedBB.minY, axisAlignedBB.minZ);
      }
   }

   private void orbit(EntityPlayer entityPlayer, MovementPredictor.Track track, Vec3[] vec3s, boolean flag) {
      AxisAlignedBB axisAlignedBB = start(entityPlayer, track);
      double posX2 = mc.thePlayer.posX;
      double posZ2 = mc.thePlayer.posZ;
      double amount = mc.thePlayer.posX - mc.thePlayer.lastTickPosX;
      double amount2 = mc.thePlayer.posZ - mc.thePlayer.lastTickPosZ;
      double amount3 = (axisAlignedBB.minX + axisAlignedBB.maxX) * 0.5;
      double amount4 = (axisAlignedBB.minZ + axisAlignedBB.maxZ) * 0.5;
      double amount5 = amount3 - posX2;
      double amount6 = amount4 - posZ2;
      double amount7 = Math.sqrt(amount5 * amount5 + amount6 * amount6);
      if (amount7 < 1.0) {
         this.current(entityPlayer, track, vec3s, flag);
      } else {
         double amount8 = entityPlayer.onGround && track.vy <= 0.0 ? 0.0 : track.vy;
         double amount9 = track.uz;
         double amount10 = -track.ux;
         double amount11 = track.vx * track.ux + track.vz * track.uz;
         double amount12 = -(track.vx * amount9 + track.vz * amount10);
         double amount13 = Math.atan2(amount6, amount5);
         boolean flag2 = track.jumping();
         int stale2 = track.stale;

         for (int i = -stale2; i < vec3s.length; i++) {
            if (i > -stale2) {
               if (i > 0) {
                  posX2 += amount;
                  posZ2 += amount2;
               }

               amount12 *= 0.6;
               amount7 = Math.max(1.0, amount7 + amount12);
               amount13 -= amount11 / amount7;
               amount3 = (axisAlignedBB.minX + axisAlignedBB.maxX) * 0.5;
               amount4 = (axisAlignedBB.minZ + axisAlignedBB.maxZ) * 0.5;
               double amount14 = posX2 + Math.cos(amount13) * amount7 - amount3;
               double amount15 = posZ2 + Math.sin(amount13) * amount7 - amount4;
               if (!flag) {
                  axisAlignedBB = axisAlignedBB.offset(amount14, 0.0, amount15);
               } else {
                  MovementPredictor.Body body = new MovementPredictor.Body(axisAlignedBB, amount14, amount8, amount15);
                  body.move(entityPlayer, flag2);
                  axisAlignedBB = body.box;
                  amount8 = body.vy;
               }
            }

            if (i >= 0) {
               vec3s[i] = new Vec3(axisAlignedBB.minX, axisAlignedBB.minY, axisAlignedBB.minZ);
            }
         }
      }
   }

   private static AxisAlignedBB start(EntityPlayer player, MovementPredictor.Track track) {
      AxisAlignedBB box = player.getEntityBoundingBox();
      if (track != null && track.count > 0) {
         box = box.offset(track.x() - player.posX, track.y() - player.posY, track.z() - player.posZ);
      }

      return box;
   }

   private static boolean facing(double yaw, double towardX, double towardZ) {
      double rad = Math.toRadians(yaw);
      return -Math.sin(rad) * towardX + Math.cos(rad) * towardZ > Math.cos(Math.toRadians(40.0));
   }

   private static double[] accel(double forward, double strafe, double yaw, double speed) {
      forward *= 0.98;
      strafe *= 0.98;
      double length = strafe * strafe + forward * forward;
      if (length < 1.0E-4) {
         return new double[]{0.0, 0.0};
      }

      length = Math.sqrt(length);
      if (length < 1.0) {
         length = 1.0;
      }

      double factor = speed / length;
      strafe *= factor;
      forward *= factor;
      double rad = Math.toRadians(yaw);
      double sin = Math.sin(rad);
      double cos = Math.cos(rad);
      return new double[]{strafe * cos - forward * sin, forward * cos + strafe * sin};
   }

   public static AxisAlignedBB boxAt(EntityPlayer owner, Vec3[] path, int tick) {
      AxisAlignedBB box = owner.getEntityBoundingBox();
      Vec3 corner = path[Math.max(0, Math.min(tick, path.length - 1))];
      return box.offset(corner.xCoord - box.minX, corner.yCoord - box.minY, corner.zCoord - box.minZ);
   }

   public static int lagTicks(boolean auto, int base) {
      int ticks = base;
      if (auto && mc.getNetHandler() != null && mc.thePlayer != null) {
         NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
         if (info != null && info.getResponseTime() > 0) {
            ticks += Math.round(info.getResponseTime() / 50.0F);
         }
      }

      return Math.min(20, ticks);
   }

   public static Vec3 center(AxisAlignedBB box) {
      return new Vec3((box.minX + box.maxX) * 0.5, (box.minY + box.maxY) * 0.5, (box.minZ + box.maxZ) * 0.5);
   }

   private static boolean free(EntityPlayer player, AxisAlignedBB box) {
      return mc.theWorld.getCollidingBoundingBoxes(player, box).isEmpty();
   }

   private static double period(int[] ages, int count, int age) {
      if (count < 4) {
         return Double.NaN;
      } else {
         int a0 = ages[(count - 4) % 4];
         int a1 = ages[(count - 3) % 4];
         int a2 = ages[(count - 2) % 4];
         int a3 = ages[(count - 1) % 4];
         double period = (a3 - a0) / 3.0;
         if (!(period < 3.0) && !(period > 40.0) && !(age - a3 > period * 2.0 + 2.0)) {
            double tolerance = Math.max(2.0, period * 0.35);
            return !(Math.abs(a1 - a0 - period) > tolerance) && !(Math.abs(a2 - a1 - period) > tolerance) && !(Math.abs(a3 - a2 - period) > tolerance)
               ? period
               : Double.NaN;
         } else {
            return Double.NaN;
         }
      }
   }

   private static final class Body {
      AxisAlignedBB box;
      double vx;
      double vy;
      double vz;
      boolean landed;

      Body(AxisAlignedBB box, double vx, double vy, double vz) {
         this.box = box;
         this.vx = vx;
         this.vy = vy;
         this.vz = vz;
      }

      void move(EntityPlayer player, boolean autoJump) {
         if (MovementPredictor.free(player, this.box.offset(this.vx, 0.0, 0.0))) {
            this.box = this.box.offset(this.vx, 0.0, 0.0);
         } else {
            this.vx = 0.0;
         }

         if (MovementPredictor.free(player, this.box.offset(0.0, 0.0, this.vz))) {
            this.box = this.box.offset(0.0, 0.0, this.vz);
         } else {
            this.vz = 0.0;
         }

         this.vy = (this.vy - 0.08) * 0.98;
         if (MovementPredictor.free(player, this.box.offset(0.0, this.vy, 0.0))) {
            this.box = this.box.offset(0.0, this.vy, 0.0);
            this.landed = false;
         } else {
            this.landed = this.vy < 0.0;
            this.vy = 0.0;
            if (this.landed && autoJump) {
               this.vy = 0.42;
            }
         }
      }
   }

   private static final class Habit {
      final double[][][] score = new double[2][5][MovementPredictor.EVALS.length];
      final int[] samples = new int[2];

      Habit() {
         for (int i = 0; i < 2; i++) {
            for (int j = 0; j < 5; j++) {
               Arrays.fill(this.score[i][j], MovementPredictor.prior(j));
            }
         }
      }

      void record(boolean flag, int index, int index2, double amount) {
         int index3 = flag ? 1 : 0;
         this.score[index3][index][index2] = this.score[index3][index][index2] * 0.985 + amount * 0.015000000000000013;
         if (index == 0 && index2 == 0) {
            this.samples[index3]++;
         }
      }
   }

   public static final class Hypotheses {
      public final Vec3[][] paths;
      private final double[][] weights;
      private final int[] models;

      Hypotheses(Vec3[][] vec3s, double[][] amounts, int[] indexs) {
         this.paths = vec3s;
         this.weights = amounts;
         this.models = indexs;
      }

      static MovementPredictor.Hypotheses single(Vec3[] vec3s) {
         double[] amounts2 = new double[MovementPredictor.EVALS.length];
         Arrays.fill(amounts2, 1.0);
         return new MovementPredictor.Hypotheses(new Vec3[][]{vec3s}, new double[][]{amounts2}, new int[]{0});
      }

      public int size() {
         return this.paths.length;
      }

      public double weight(int index, int index2) {
         return MovementPredictor.interpolate(this.weights[index], index2);
      }

      public double peak(int index) {
         double amount = 0.0;

         for (double amount2 : this.weights[index]) {
            amount = Math.max(amount, amount2);
         }

         return amount;
      }

      private int strongest() {
         int amounts2 = 0;
         double amount = -1.0;

         for (int i = 0; i < this.paths.length; i++) {
            double amount3 = 0.0;

            for (double amount4 : this.weights[i]) {
               amount3 += amount4;
            }

            if (!(amount3 <= amount)) {
               amount = amount3;
               amounts2 = i;
            }
         }

         return amounts2;
      }

      public Vec3[] primary() {
         return this.paths[this.strongest()];
      }

      public String dominant() {
         return MovementPredictor.MODEL_NAMES[this.models[this.strongest()]];
      }

      public Vec3[] blended() {
         Vec3[] amounts2 = new Vec3[this.paths[0].length];

         for (int amount = 0; amount < amounts2.length; amount++) {
            double amount5 = 0.0;
            double amount3 = 0.0;
            double amount2 = 0.0;
            double amount6 = 0.0;

            for (int j = 0; j < this.paths.length; j++) {
               double amount7 = this.weight(j, amount);
               amount5 += this.paths[j][amount].xCoord * amount7;
               amount3 += this.paths[j][amount].yCoord * amount7;
               amount2 += this.paths[j][amount].zCoord * amount7;
               amount6 += amount7;
            }

            amounts2[amount] = amount6 > 0.0 ? new Vec3(amount5 / amount6, amount3 / amount6, amount2 / amount6) : this.paths[0][amount];
         }

         return amounts2;
      }
   }

   private static final class Track {
      private static final int SIZE = 22;
      final EntityPlayer player;
      final MovementPredictor.Habit habit;
      boolean threatened;
      final boolean[] guessThreat = new boolean[33];
      MovementPredictor.Hypotheses cached;
      int cachedAge = -1;
      final double[] xs = new double[22];
      final double[] ys = new double[22];
      final double[] zs = new double[22];
      final float[] yaws = new float[22];
      int count;
      int stale;
      int age;
      int lastJump = -1000;
      int jumps;
      int reversals;
      int stops;
      double vx;
      double vy;
      double vz;
      double yawRate;
      final int[] reversalAges = new int[4];
      int reversalCount;
      int lateralSign;
      double lateralSpeed;
      double ux;
      double uz;
      double updateX;
      double updateZ;
      int updateAge = -1;
      boolean moved;
      boolean jumped;
      boolean decoded;
      double observedX;
      double observedZ;
      int observedAge;
      double mx;
      double mz;
      int forward;
      int strafe;
      double scale = 1.0;
      final int[] flipAges = new int[4];
      int flipCount;
      int lastStrafe;
      double meanHold = 12.0;
      int inputSince;
      final double[][] score = new double[5][MovementPredictor.EVALS.length];
      final double[][][] guessX = new double[5][MovementPredictor.EVALS.length][33];
      final double[][][] guessZ = new double[5][MovementPredictor.EVALS.length][33];
      int scored;

      Track(EntityPlayer entityPlayer, MovementPredictor.Habit habit) {
         this.player = entityPlayer;
         this.habit = habit;

         for (int j = 0; j < 5; j++) {
            Arrays.fill(this.score[j], MovementPredictor.prior(j));
         }
      }

      double x() {
         return this.xs[this.count - 1];
      }

      double y() {
         return this.ys[this.count - 1];
      }

      double z() {
         return this.zs[this.count - 1];
      }

      boolean jumping() {
         return this.jumps >= 2 && this.age - this.lastJump < 15;
      }

      boolean still() {
         if (this.count < 6) {
            return false;
         }

         int last = this.count - 1;
         double dx = this.xs[last] - this.xs[last - 5];
         double dz = this.zs[last] - this.zs[last - 5];
         return dx * dx + dz * dz < 0.0036;
      }

      double period() {
         return this.lateralSpeed < 0.05 ? Double.NaN : MovementPredictor.period(this.reversalAges, this.reversalCount, this.age);
      }

      double inputPeriod() {
         return MovementPredictor.period(this.flipAges, this.flipCount, this.age);
      }

      boolean erratic() {
         return this.reversals >= 2 || this.stops >= 2;
      }

      double speed(boolean ground) {
         double sprint = this.player.isSprinting() ? 1.3 : 1.0;
         if (!ground) {
            return 0.02 * sprint;
         }

         double base = this.player.getEntityAttribute(SharedMonsterAttributes.movementSpeed).getAttributeValue();
         PotionEffect fast = this.player.getActivePotionEffect(Potion.moveSpeed);
         PotionEffect slow = this.player.getActivePotionEffect(Potion.moveSlowdown);
         if (fast != null) {
            base *= 1.0 + 0.2 * (fast.getAmplifier() + 1);
         }

         if (slow != null) {
            base *= Math.max(0.0, 1.0 - 0.15 * (slow.getAmplifier() + 1));
         }

         return base * (this.player.isSneaking() ? 0.3 : 1.0);
      }

      double[] run(double velocityX, double velocityZ, int f0, int s0, double c0, int f1, int s1, double c1, int ticks, double yaw, boolean ground) {
         double dx = 0.0;
         double dz = 0.0;
         double slip = ground ? 0.546 : 0.91;
         double speed = this.speed(ground);

         for (int i = 0; i < ticks; i++) {
            double[] push = i == ticks - 1 ? MovementPredictor.accel(f1, s1, yaw, speed * c1) : MovementPredictor.accel(f0, s0, yaw, speed * c0);
            velocityX += push[0];
            velocityZ += push[1];
            dx += velocityX;
            dz += velocityZ;
            velocityX *= slip;
            velocityZ *= slip;
         }

         return new double[]{dx, dz, velocityX, velocityZ};
      }

      void decode() {
         double x = this.x();
         double z = this.z();
         if (!this.decoded) {
            this.decoded = true;
            this.observedX = x;
            this.observedZ = z;
            this.observedAge = this.age;
         } else {
            int ticks = this.age - this.observedAge;
            boolean ground = this.player.onGround;
            double yaw = this.player.rotationYawHead;
            if (this.moved) {
               ticks = Math.max(1, Math.min(ticks, 8));
               double ox = x - this.observedX;
               double oz = z - this.observedZ;
               if (this.jumped) {
                  this.mx = ox / ticks;
                  this.mz = oz / ticks;
               } else {
                  double bestError = Double.MAX_VALUE;
                  double currentError = Double.MAX_VALUE;
                  double[] best = null;
                  double[] current = null;
                  int bestForward = 0;
                  int bestStrafe = 0;
                  double bestScale = 1.0;

                  for (double candidate : MovementPredictor.SCALES) {
                     for (int f = -1; f <= 1; f++) {
                        for (int s = -1; s <= 1; s++) {
                           for (int mode = 0; mode < (ticks >= 2 ? 2 : 1); mode++) {
                              double[] result = mode == 0
                                 ? this.run(this.mx, this.mz, f, s, candidate, f, s, candidate, ticks, yaw, ground)
                                 : this.run(this.mx, this.mz, this.forward, this.strafe, this.scale, f, s, candidate, ticks, yaw, ground);
                              double error = Math.sqrt((ox - result[0]) * (ox - result[0]) + (oz - result[1]) * (oz - result[1]));
                              if (candidate != 1.0) {
                                 error += 0.02;
                              }

                              if (error < bestError) {
                                 bestError = error;
                                 best = result;
                                 bestForward = f;
                                 bestStrafe = s;
                                 bestScale = candidate;
                              }

                              if (f == this.forward && s == this.strafe && candidate == this.scale && error < currentError) {
                                 currentError = error;
                                 current = result;
                              }
                           }
                        }
                     }
                  }

                  double[] chosen = current != null && currentError <= bestError + 0.03 ? current : best;
                  if (chosen == best && (bestForward != this.forward || bestStrafe != this.strafe)) {
                     this.meanHold = this.meanHold * 0.8 + Math.min(40, this.age - this.inputSince) * 0.2;
                     this.inputSince = this.age;
                  }

                  if (chosen == best) {
                     this.forward = bestForward;
                     this.strafe = bestStrafe;
                     this.scale = bestScale;
                  }

                  this.mx = chosen[2] + (ox - chosen[0]) * 0.3 / ticks;
                  this.mz = chosen[3] + (oz - chosen[1]) * 0.3 / ticks;
                  if (this.strafe != 0) {
                     if (this.lastStrafe != 0 && this.strafe != this.lastStrafe) {
                        this.flipAges[this.flipCount % 4] = this.age - 1;
                        this.flipCount++;
                     }

                     this.lastStrafe = this.strafe;
                  }
               }

               this.observedX = x;
               this.observedZ = z;
               this.observedAge = this.age;
            } else if (ticks >= 4 && (this.forward != 0 || this.strafe != 0)) {
               this.forward = 0;
               this.strafe = 0;
               double[] result = this.run(this.mx, this.mz, 0, 0, 1.0, 0, 0, 1.0, ticks, yaw, ground);
               this.mx = result[2];
               this.mz = result[3];
               this.observedX = x;
               this.observedZ = z;
               this.observedAge = this.age;
            }
         }
      }

      void update(double meX, double meZ) {
         this.age++;
         double x = this.player.serverPosX / 32.0;
         double y = this.player.serverPosY / 32.0;
         double z = this.player.serverPosZ / 32.0;
         this.moved = this.count == 0 || x != this.x() || y != this.y() || z != this.z();
         this.jumped = false;
         this.stale = this.moved ? 0 : Math.min(this.stale + 1, 2);
         if (this.count == 22) {
            System.arraycopy(this.xs, 1, this.xs, 0, 21);
            System.arraycopy(this.ys, 1, this.ys, 0, 21);
            System.arraycopy(this.zs, 1, this.zs, 0, 21);
            System.arraycopy(this.yaws, 1, this.yaws, 0, 21);
            this.count--;
         }

         this.xs[this.count] = x;
         this.ys[this.count] = y;
         this.zs[this.count] = z;
         this.yaws[this.count] = this.player.rotationYawHead;
         this.count++;
         if (this.moved) {
            double lx = meX - x;
            double lz = meZ - z;
            double length = Math.sqrt(lx * lx + lz * lz);
            if (length > 0.001) {
               this.ux = -lz / length;
               this.uz = lx / length;
            }

            if (this.updateAge >= 0 && this.age > this.updateAge) {
               double lateral = ((x - this.updateX) * this.ux + (z - this.updateZ) * this.uz) / (this.age - this.updateAge);
               if (Math.abs(lateral) >= 0.04) {
                  int sign = lateral > 0.0 ? 1 : -1;
                  if (this.lateralSign != 0 && sign != this.lateralSign) {
                     this.reversalAges[this.reversalCount % 4] = this.age - 1;
                     this.reversalCount++;
                  }

                  this.lateralSign = sign;
                  this.lateralSpeed = this.lateralSpeed == 0.0 ? Math.abs(lateral) : Math.abs(lateral) * 0.5 + this.lateralSpeed * 0.5;
               }
            }

            this.updateX = x;
            this.updateZ = z;
            this.updateAge = this.age;
         }

         int last = this.count - 1;
         int span = Math.min(4, last);
         if (span == 0) {
            this.vx = this.vy = this.vz = this.yawRate = 0.0;
            this.reversals = this.stops = 0;
         } else {
            this.vx = (this.xs[last] - this.xs[last - span]) / span;
            this.vz = (this.zs[last] - this.zs[last - span]) / span;
            int vertical = Math.min(2, last);
            double previousVy = this.vy;
            double rise = this.ys[last] - this.ys[last - vertical];
            this.vy = vertical == 2 && !this.player.onGround && rise != 0.0 ? ((rise + 0.0784) / 1.98 - 0.08) * 0.98 : rise / vertical;
            if (this.vy > 0.15 && previousVy <= 0.05) {
               if (this.age - this.lastJump > 40) {
                  this.jumps = 0;
               }

               this.jumps++;
               this.lastJump = this.age;
               this.jumped = true;
            }

            double rate = (double)MathHelper.wrapAngleTo180_float(this.yaws[last] - this.yaws[last - span]) / span;
            this.yawRate = Math.max(-20.0, Math.min(20.0, rate * 0.6 + this.yawRate * 0.4));
            this.reversals = this.stops = 0;
            if (last >= 6) {
               int sign = 0;
               int moving = 0;

               for (int i = last; i - 2 >= 0; i -= 2) {
                  double dx = this.xs[i] - this.xs[i - 2];
                  double dz = this.zs[i] - this.zs[i - 2];
                  double step = Math.sqrt(dx * dx + dz * dz) / 2.0;
                  int state = step > 0.06 ? 1 : (step < 0.03 ? -1 : 0);
                  if (state != 0) {
                     if (moving != 0 && state != moving) {
                        this.stops++;
                     }

                     moving = state;
                  }

                  double delta = dx * this.ux + dz * this.uz;
                  if (!(Math.abs(delta) < 0.08)) {
                     int current = delta > 0.0 ? 1 : -1;
                     if (sign != 0 && current != sign) {
                        this.reversals++;
                     }

                     sign = current;
                  }
               }
            }
         }
      }
   }
}
