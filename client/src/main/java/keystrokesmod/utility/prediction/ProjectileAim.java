package keystrokesmod.utility.prediction;

import java.util.ArrayList;
import java.util.Arrays;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.prediction.MovementPredictor.Hypotheses;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

public final class ProjectileAim {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static final double[] AIM_HEIGHTS = new double[]{0.5, 0.35, 0.65};
   private static final double CORE_TRIM = 0.2;
   private static final double CORE_INSET = 0.15;
   private static final double CORE_BONUS = 0.25;
   private static final int PAIRED = 3;

   public static ProjectileAim.Solution aim(EntityPlayer entityPlayer, Hypotheses hypotheses, int index, ProjectileAim.Ballistics ballistics) {
      if (hypotheses.size() == 1) {
         return aim(entityPlayer, hypotheses.paths[0], index, ballistics);
      }

      ArrayList<float[]> arrayList = new ArrayList<>();
      Integer[] integers = new Integer[hypotheses.size()];

      for (int i = 0; i < integers.length; i++) {
         integers[i] = i;
      }

      Arrays.sort(integers, (value, value2) -> Double.compare(hypotheses.peak(value2), hypotheses.peak(value)));
      Integer[] integers2 = integers;
      int length2 = integers2.length;

      for (int j = 0; j < length2; j++) {
         int index2 = integers2[j];
         ProjectileAim.Solution solution = solve(entityPlayer, hypotheses.paths[index2], index, ballistics, 0.0);
         if (solution != null) {
            arrayList.add(new float[]{solution.yaw, solution.pitch});
         }
      }

      int index3 = Math.min(arrayList.size(), 3);

      for (int k = 0; k < index3; k++) {
         for (int m = k + 1; m < index3; m++) {
            float[] values = (float[])arrayList.get(k);
            float[] values2 = (float[])arrayList.get(m);
            arrayList.add(new float[]{values[0] + MathHelper.wrapAngleTo180_float(values2[0] - values[0]) * 0.5F, (values[1] + values2[1]) * 0.5F});
         }
      }

      ProjectileAim.Solution solution2 = solve(entityPlayer, hypotheses.blended(), index, ballistics, 0.0);
      if (solution2 != null) {
         arrayList.add(new float[]{solution2.yaw, solution2.pitch});
      }

      ProjectileAim.Shot shot = null;
      float value3 = 0.0F;
      float value4 = 0.0F;
      double amount = 0.0;

      for (float[] values3 : arrayList) {
         Vec3[] vec3s = trace(values3[0], values3[1], ballistics);
         ProjectileAim.Shot shot2 = measure(entityPlayer, hypotheses, index, vec3s, 0.0);
         if (shot2.hitTick >= 0) {
            double amount2 = shot2.probability + measure(entityPlayer, hypotheses, index, vec3s, 0.15).probability * 0.25;
            if (!(amount2 <= amount)) {
               amount = amount2;
               shot = shot2;
               value3 = values3[0];
               value4 = values3[1];
            }
         }
      }

      return shot == null ? null : new ProjectileAim.Solution(value3, value4, shot.box, shot.hitTick, shot.probability);
   }

   public static ProjectileAim.Shot evaluate(
      EntityPlayer entityPlayer, Hypotheses hypotheses, int index, float value, float value2, ProjectileAim.Ballistics ballistics
   ) {
      return measure(entityPlayer, hypotheses, index, trace(value, value2, ballistics), 0.0);
   }

   private static ProjectileAim.Shot measure(EntityPlayer entityPlayer, Hypotheses hypotheses, int index, Vec3[] vec3s, double amount) {
      double amount2 = 0.0;
      double amount3 = 0.0;
      int index2 = -1;
      AxisAlignedBB axisAlignedBB = null;

      for (int i = 0; i < hypotheses.size(); i++) {
         int index3 = hits(entityPlayer, vec3s, hypotheses.paths[i], index, amount);
         if (index3 >= 0) {
            double amount4 = hypotheses.weight(i, index3 + index);
            if (!(amount4 <= 0.0)) {
               amount2 += amount4;
               if (!(amount4 <= amount3)) {
                  amount3 = amount4;
                  index2 = index3;
                  axisAlignedBB = MovementPredictor.boxAt(entityPlayer, hypotheses.paths[i], index3 + index);
               }
            }
         }
      }

      return new ProjectileAim.Shot(index2, axisAlignedBB, Math.min(1.0, amount2));
   }

   public static ProjectileAim.Solution aim(EntityPlayer target, Vec3[] path, int offset, ProjectileAim.Ballistics ballistics) {
      ProjectileAim.Solution candidate = solve(target, path, offset, ballistics, 0.0);
      if (candidate == null) {
         return null;
      }

      ProjectileAim.Shot shot = evaluate(target, path, offset, candidate.yaw, candidate.pitch, ballistics);
      return shot.hitTick < 0 ? null : new ProjectileAim.Solution(candidate.yaw, candidate.pitch, shot.box, shot.hitTick);
   }

   public static ProjectileAim.Shot evaluate(EntityPlayer target, Vec3[] path, int offset, float yaw, float pitch, ProjectileAim.Ballistics ballistics) {
      return evaluate(target, path, offset, yaw, pitch, ballistics, 0.0);
   }

   public static ProjectileAim.Shot evaluate(
      EntityPlayer target, Vec3[] path, int offset, float yaw, float pitch, ProjectileAim.Ballistics ballistics, double inset
   ) {
      int tick = hits(target, trace(yaw, pitch, ballistics), path, offset, inset);
      return new ProjectileAim.Shot(tick, tick < 0 ? null : MovementPredictor.boxAt(target, path, tick + offset));
   }

   private static Vec3[] trace(float yaw, float pitch, ProjectileAim.Ballistics ballistics) {
      double yawRad = yaw / 180.0 * Math.PI;
      double pitchRad = pitch / 180.0 * Math.PI;
      Vec3 position = new Vec3(
         mc.thePlayer.posX - Math.cos(yawRad) * 0.16, mc.thePlayer.posY + mc.thePlayer.getEyeHeight() - 0.1, mc.thePlayer.posZ - Math.sin(yawRad) * 0.16
      );
      double mx = -Math.sin(yawRad) * Math.cos(pitchRad) * ballistics.speed;
      double my = -Math.sin(pitchRad) * ballistics.speed;
      double mz = Math.cos(yawRad) * Math.cos(pitchRad) * ballistics.speed;
      Vec3[] points = new Vec3[ballistics.maxTicks + 1];
      points[0] = position;
      int count = 1;

      for (int tick = 1; tick <= ballistics.maxTicks; tick++) {
         Vec3 next = position.addVector(mx, my, mz);
         MovingObjectPosition block = mc.theWorld.rayTraceBlocks(position, next, false, true, false);
         if (block != null && block.hitVec != null) {
            points[count++] = block.hitVec;
            break;
         }

         points[count++] = next;
         position = next;
         if (ballistics.dragFirst) {
            mx *= ballistics.drag;
            my = my * ballistics.drag - ballistics.gravity;
            mz *= ballistics.drag;
         } else {
            mx *= ballistics.drag;
            my = (my - ballistics.gravity) * ballistics.drag;
            mz *= ballistics.drag;
         }
      }

      Vec3[] result = new Vec3[count];
      System.arraycopy(points, 0, result, 0, count);
      return result;
   }

   private static int hits(EntityPlayer target, Vec3[] trace, Vec3[] path, int offset, double inset) {
      for (int tick = 1; tick < trace.length; tick++) {
         AxisAlignedBB box = MovementPredictor.boxAt(target, path, tick + offset);
         double trim = (box.maxY - box.minY) * 0.2;
         box = new AxisAlignedBB(box.minX + inset, box.minY + trim, box.minZ + inset, box.maxX - inset, box.maxY - trim, box.maxZ - inset);
         if (box.isVecInside(trace[tick - 1]) || box.calculateIntercept(trace[tick - 1], trace[tick]) != null) {
            return tick;
         }
      }

      return -1;
   }

   public static ProjectileAim.Solution solve(EntityPlayer target, Vec3[] path, int offset, ProjectileAim.Ballistics ballistics, double margin) {
      double eyeY = mc.thePlayer.posY + mc.thePlayer.getEyeHeight();
      double height = target.getEntityBoundingBox().maxY - target.getEntityBoundingBox().minY;

      for (double fraction : AIM_HEIGHTS) {
         int k = 1;
         float yaw = 0.0F;
         float pitch = 0.0F;
         boolean reached = false;

         for (int iteration = 0; iteration < 8; iteration++) {
            AxisAlignedBB box = MovementPredictor.boxAt(target, path, k + offset);
            double pointX = (box.minX + box.maxX) * 0.5;
            double pointY = box.minY + height * fraction;
            double pointZ = (box.minZ + box.maxZ) * 0.5;
            yaw = (float)(Math.atan2(pointZ - mc.thePlayer.posZ, pointX - mc.thePlayer.posX) * 180.0 / Math.PI) - 90.0F;
            double yawRad = yaw / 180.0 * Math.PI;
            double startX = mc.thePlayer.posX - Math.cos(yawRad) * 0.16;
            double startZ = mc.thePlayer.posZ - Math.sin(yawRad) * 0.16;
            double dx = pointX - startX;
            double dz = pointZ - startZ;
            yaw = (float)(Math.atan2(dz, dx) * 180.0 / Math.PI) - 90.0F;
            double horizontal = Math.sqrt(dx * dx + dz * dz);
            pitch = pitchFor(ballistics, horizontal, pointY - (eyeY - 0.1));
            if (Float.isNaN(pitch)) {
               break;
            }

            double flight = flightTicks(ballistics, pitch, horizontal);
            if (Double.isNaN(flight)) {
               break;
            }

            int next = Math.max(1, (int)Math.ceil(flight));
            reached = true;
            if (next == k) {
               break;
            }

            k = next;
         }

         if (reached) {
            float sentYaw = RotationUtils.serverRotations[0];
            yaw = sentYaw + MathHelper.wrapAngleTo180_float(yaw - sentYaw);
            pitch = MathHelper.clamp_float(pitch, -90.0F, 90.0F);
            int hit = simulate(target, path, offset, yaw, pitch, ballistics, margin);
            if (hit >= 0) {
               return new ProjectileAim.Solution(yaw, pitch, MovementPredictor.boxAt(target, path, hit + offset), hit);
            }
         }
      }

      return null;
   }

   public static int simulate(EntityPlayer target, Vec3[] path, int offset, float yaw, float pitch, ProjectileAim.Ballistics ballistics, double margin) {
      double yawRad = yaw / 180.0 * Math.PI;
      double pitchRad = pitch / 180.0 * Math.PI;
      Vec3 position = new Vec3(
         mc.thePlayer.posX - Math.cos(yawRad) * 0.16, mc.thePlayer.posY + mc.thePlayer.getEyeHeight() - 0.1, mc.thePlayer.posZ - Math.sin(yawRad) * 0.16
      );
      double mx = -Math.sin(yawRad) * Math.cos(pitchRad) * ballistics.speed;
      double my = -Math.sin(pitchRad) * ballistics.speed;
      double mz = Math.cos(yawRad) * Math.cos(pitchRad) * ballistics.speed;

      for (int tick = 1; tick <= ballistics.maxTicks; tick++) {
         Vec3 next = position.addVector(mx, my, mz);
         MovingObjectPosition block = mc.theWorld.rayTraceBlocks(position, next, false, true, false);
         Vec3 end = block != null && block.hitVec != null ? block.hitVec : next;
         AxisAlignedBB box = MovementPredictor.boxAt(target, path, tick + offset).expand(margin, margin, margin);
         if (box.isVecInside(position) || box.calculateIntercept(position, end) != null) {
            return tick;
         }

         if (block != null) {
            return -1;
         }

         position = next;
         if (ballistics.dragFirst) {
            mx *= ballistics.drag;
            my *= ballistics.drag;
            mz *= ballistics.drag;
            my -= ballistics.gravity;
         } else {
            my -= ballistics.gravity;
            mx *= ballistics.drag;
            my *= ballistics.drag;
            mz *= ballistics.drag;
         }
      }

      return -1;
   }

   public static float pitchFor(ProjectileAim.Ballistics ballistics, double horizontal, double rise) {
      float low = Float.NaN;
      double best = Double.NEGATIVE_INFINITY;

      for (float pitch = -80.0F; pitch <= 80.0F; pitch += 2.0F) {
         double y = heightAt(ballistics, pitch, horizontal);
         if (!Double.isNaN(y) && y > best) {
            best = y;
            low = pitch;
         }
      }

      if (!Float.isNaN(low) && !(best < rise)) {
         float high = 80.0F;

         for (int i = 0; i < 24; i++) {
            float middle = (low + high) * 0.5F;
            double y = heightAt(ballistics, middle, horizontal);
            if (!Double.isNaN(y) && y >= rise) {
               low = middle;
            } else {
               high = middle;
            }
         }

         return low;
      } else {
         return Float.NaN;
      }
   }

   public static double heightAt(ProjectileAim.Ballistics ballistics, float pitch, double horizontal) {
      double rad = pitch / 180.0 * Math.PI;
      double vh = Math.cos(rad) * ballistics.speed;
      double vy = -Math.sin(rad) * ballistics.speed;
      double h = 0.0;
      double y = 0.0;

      for (int i = 0; i < ballistics.maxTicks; i++) {
         if (h + vh >= horizontal) {
            double part = vh <= 0.0 ? 0.0 : (horizontal - h) / vh;
            return y + vy * part;
         }

         h += vh;
         y += vy;
         if (ballistics.dragFirst) {
            vh *= ballistics.drag;
            vy = vy * ballistics.drag - ballistics.gravity;
         } else {
            vh *= ballistics.drag;
            vy = (vy - ballistics.gravity) * ballistics.drag;
         }
      }

      return Double.NaN;
   }

   public static double flightTicks(ProjectileAim.Ballistics ballistics, float pitch, double horizontal) {
      double vh = Math.cos(pitch / 180.0 * Math.PI) * ballistics.speed;
      double h = 0.0;

      for (int i = 0; i < ballistics.maxTicks; i++) {
         if (h + vh >= horizontal) {
            return i + (vh <= 0.0 ? 0.0 : (horizontal - h) / vh);
         }

         h += vh;
         vh *= ballistics.drag;
      }

      return Double.NaN;
   }

   private ProjectileAim() {
   }

   public static final class Ballistics {
      public final double speed;
      public final double gravity;
      public final double drag;
      public final boolean dragFirst;
      public final int maxTicks;

      public Ballistics(double speed, double gravity, double drag, boolean dragFirst, int maxTicks) {
         this.speed = speed;
         this.gravity = gravity;
         this.drag = drag;
         this.dragFirst = dragFirst;
         this.maxTicks = maxTicks;
      }
   }

   public static final class Shot {
      public final int hitTick;
      public final AxisAlignedBB box;
      public final double probability;

      public Shot(int hitTick, AxisAlignedBB box) {
         this(hitTick, box, hitTick < 0 ? 0.0 : 1.0);
      }

      public Shot(int index, AxisAlignedBB axisAlignedBB, double amount) {
         this.hitTick = index;
         this.box = axisAlignedBB;
         this.probability = amount;
      }
   }

   public static final class Solution {
      public final float yaw;
      public final float pitch;
      public final AxisAlignedBB box;
      public final int hitTick;
      public final double probability;

      public Solution(float yaw, float pitch, AxisAlignedBB box, int hitTick) {
         this(yaw, pitch, box, hitTick, 1.0);
      }

      public Solution(float value, float value2, AxisAlignedBB axisAlignedBB, int index, double amount) {
         this.yaw = value;
         this.pitch = value2;
         this.box = axisAlignedBB;
         this.hitTick = index;
         this.probability = amount;
      }
   }
}
