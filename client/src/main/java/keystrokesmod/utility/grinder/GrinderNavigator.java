package keystrokesmod.utility.grinder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Random;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.potion.Potion;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Vec3;

public final class GrinderNavigator {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private final Random random = new Random();
   private List<BlockPos> path;
   private int index;
   private BlockPos goal;
   private long plannedAt;
   private long lastGate;
   private long lastProgress;
   private long lastStrafe;
   private int cooldown;
   private int failures;
   private int blindWaypoints;
   private boolean strafeLeft;
   private boolean strafing;
   private double bestDistance = Double.MAX_VALUE;

   public void clear() {
      this.path = null;
      this.goal = null;
      this.index = this.cooldown = this.failures = this.blindWaypoints = 0;
      this.bestDistance = Double.MAX_VALUE;
      this.lastProgress = System.currentTimeMillis();
   }

   public boolean noViablePath() {
      return this.failures >= 2 && System.currentTimeMillis() - this.lastProgress >= 1000L;
   }

   public void follow(EntityPlayer target, double yawSpeed, double pitchSpeed, double jumpChance, double strafeChance) {
      EntityPlayerSP player = mc.thePlayer;
      long now = System.currentTimeMillis();
      BlockPos wanted = standable(new BlockPos(target.posX, target.posY, target.posZ));
      if (now - this.lastGate >= 150L) {
         this.lastGate = now;
         if (this.cooldown > 0) {
            this.cooldown--;
         }
      }

      boolean finished = this.path == null || this.index >= this.path.size();
      boolean moved = this.goal == null || this.goal.distanceSq(wanted) >= 4.0;
      if (finished || this.cooldown == 0 && (now - this.plannedAt > 3000L || this.blindWaypoints >= 5 || moved)) {
         this.plan(wanted, target);
      }

      double distance = player.getDistanceToEntity(target);
      if (distance < this.bestDistance - 0.2) {
         this.bestDistance = distance;
         this.lastProgress = now;
      }

      if (this.path != null && this.index < this.path.size()) {
         while (this.index < this.path.size() - 1 && this.smooth(this.path.get(this.index + 1))) {
            this.index++;
         }

         BlockPos waypoint = this.path.get(this.index);
         double dx = waypoint.getX() + 0.5 - player.posX;
         double dz = waypoint.getZ() + 0.5 - player.posZ;
         if (Math.sqrt(dx * dx + dz * dz) <= 0.75 && waypoint.getY() <= player.posY + 0.01) {
            this.index++;
            if (this.index >= this.path.size()) {
               return;
            }

            waypoint = this.path.get(this.index);
         }

         Vec3 eye = GrinderControl.eyes(player);
         if (!GrinderControl.visible(eye, new Vec3(waypoint.getX() + 0.5, waypoint.getY() + 0.5, waypoint.getZ() + 0.5))) {
            this.blindWaypoints++;
         } else {
            this.blindWaypoints = 0;
         }

         GrinderControl.aim(waypoint.getX() + 0.5, player.posY + player.getEyeHeight() - 0.55, waypoint.getZ() + 0.5, yawSpeed, pitchSpeed);
         GrinderControl.key(mc.gameSettings.keyBindForward, true);
         GrinderControl.key(mc.gameSettings.keyBindSprint, player.getDistance(this.goal.getX() + 0.5, this.goal.getY(), this.goal.getZ() + 0.5) > 3.5);
         if (now - this.lastStrafe >= 700L) {
            this.lastStrafe = now;
            this.strafing = this.random.nextDouble() < strafeChance;
            this.strafeLeft = this.random.nextBoolean();
         }

         GrinderControl.key(mc.gameSettings.keyBindLeft, this.strafing && this.strafeLeft);
         GrinderControl.key(mc.gameSettings.keyBindRight, this.strafing && !this.strafeLeft);
         boolean stepUp = waypoint.getY() > Math.floor(player.posY + 0.01) && Math.sqrt(dx * dx + dz * dz) <= 1.5;
         boolean descending = waypoint.getY() < Math.floor(player.posY + 0.01);
         GrinderControl.key(mc.gameSettings.keyBindJump, stepUp || this.blockedAhead() || !descending && this.random.nextDouble() < jumpChance);
      } else {
         GrinderControl.release();
         BlockPos feet = new BlockPos(player.posX, player.posY, player.posZ);
         if (player.onGround
            && this.goal != null
            && Math.abs(this.goal.getX() - feet.getX()) <= 1
            && Math.abs(this.goal.getZ() - feet.getZ()) <= 1
            && walkable(this.goal)) {
            GrinderControl.aim(this.goal.getX() + 0.5, player.posY + player.getEyeHeight() - 0.55, this.goal.getZ() + 0.5, yawSpeed, pitchSpeed);
            GrinderControl.key(mc.gameSettings.keyBindForward, true);
         } else if (player.canEntityBeSeen(target)) {
            GrinderControl.aim(target.posX, target.posY + target.getEyeHeight() * 0.9, target.posZ, yawSpeed / 0.7, pitchSpeed / 0.8);
         }
      }
   }

   private boolean blockedAhead() {
      EntityPlayerSP player = mc.thePlayer;
      EnumFacing facing = player.getHorizontalFacing();
      BlockPos ahead = new BlockPos(player.posX, player.posY, player.posZ).offset(facing);
      return solid(ahead) && !solid(ahead.up()) && !solid(ahead.up(2));
   }

   private boolean smooth(BlockPos next) {
      EntityPlayerSP player = mc.thePlayer;
      if (Math.abs(next.getY() - Math.floor(player.posY + 0.01)) > 0.0) {
         return false;
      }

      Vec3 feet = new Vec3(player.posX, player.posY + 0.2, player.posZ);
      Vec3 head = new Vec3(player.posX, player.posY + 1.6, player.posZ);
      return GrinderControl.visible(feet, new Vec3(next.getX() + 0.5, next.getY() + 0.2, next.getZ() + 0.5))
         && GrinderControl.visible(head, new Vec3(next.getX() + 0.5, next.getY() + 1.6, next.getZ() + 0.5));
   }

   private void plan(BlockPos wanted, Entity target) {
      EntityPlayerSP player = mc.thePlayer;
      long now = System.currentTimeMillis();
      this.goal = wanted;
      this.plannedAt = now;
      BlockPos start = standable(new BlockPos(player.posX, player.posY + 0.01, player.posZ));
      List<BlockPos> found = this.search(
         start, wanted, player.isPotionActive(Potion.jump) && player.getActivePotionEffect(Potion.jump).getAmplifier() >= 1 ? 500 : 1000
      );
      if (found == null) {
         this.failures++;
      } else {
         this.failures = 0;
      }

      this.path = found;
      this.index = found == null ? 0 : Math.min(1, found.size() - 1);
      double distance = player.getDistanceToEntity(target);
      this.cooldown = 8
         + (player.canEntityBeSeen(target) ? 0 : 12)
         + (distance > 20.0 ? 15 : 0)
         + (distance > 40.0 ? 15 : 0)
         + (distance > 65.0 ? 15 : 0)
         + (distance > 85.0 ? 20 : 0);
   }

   private List<BlockPos> search(BlockPos start, BlockPos end, int limit) {
      PriorityQueue<GrinderNavigator.Node> open = new PriorityQueue<>((a, b) -> Integer.compare(a.cost + a.estimate, b.cost + b.estimate));
      HashMap<BlockPos, Integer> costs = new HashMap<>();
      HashMap<BlockPos, BlockPos> parents = new HashMap<>();
      open.add(new GrinderNavigator.Node(start, 0, heuristic(start, end)));
      costs.put(start, 0);
      BlockPos closest = start;
      int closestEstimate = heuristic(start, end);
      int expanded = 0;

      while (!open.isEmpty() && expanded++ < limit) {
         GrinderNavigator.Node node = open.poll();
         if (node.cost <= costs.getOrDefault(node.pos, Integer.MAX_VALUE)) {
            if (node.pos.equals(end)) {
               return trace(parents, end);
            }

            if (node.estimate < closestEstimate) {
               closestEstimate = node.estimate;
               closest = node.pos;
            }

            for (int dx = -1; dx <= 1; dx++) {
               for (int dz = -1; dz <= 1; dz++) {
                  if (dx != 0 || dz != 0) {
                     BlockPos next = this.neighbour(node.pos, dx, dz);
                     if (next != null) {
                        int cost = node.cost + (dx != 0 && dz != 0 ? 14 : 10) + this.penalty(next) + Math.max(0, node.pos.getY() - next.getY() - 1) * 2;
                        if (cost < costs.getOrDefault(next, Integer.MAX_VALUE)) {
                           costs.put(next, cost);
                           parents.put(next, node.pos);
                           open.add(new GrinderNavigator.Node(next, cost, heuristic(next, end)));
                        }
                     }
                  }
               }
            }
         }
      }

      return closest.equals(start) ? null : trace(parents, closest);
   }

   private BlockPos neighbour(BlockPos from, int dx, int dz) {
      if (dx == 0 || dz == 0 || passable(from.add(dx, 0, 0)) && passable(from.add(0, 0, dz))) {
         BlockPos side = from.add(dx, 0, dz);
         if (walkable(side)) {
            return side;
         }

         if (walkable(side.up()) && passable(from.up(2))) {
            return side.up();
         }

         if (!passable(side)) {
            return null;
         }

         for (int drop = 1; drop <= 10; drop++) {
            BlockPos below = side.down(drop);
            if (!passable(below)) {
               return null;
            }

            if (walkable(below)) {
               return below;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private int penalty(BlockPos pos) {
      int cardinal = 0;
      int diagonal = 0;
      boolean north = solid(pos.north());
      boolean south = solid(pos.south());
      boolean east = solid(pos.east());
      boolean west = solid(pos.west());
      cardinal = (north ? 1 : 0) + (south ? 1 : 0) + (east ? 1 : 0) + (west ? 1 : 0);

      for (BlockPos corner : new BlockPos[]{pos.add(1, 0, 1), pos.add(1, 0, -1), pos.add(-1, 0, 1), pos.add(-1, 0, -1)}) {
         if (solid(corner)) {
            diagonal++;
         }
      }

      int penalty = cardinal * 15 + diagonal * 8;
      if (north && south && !east && !west || east && west && !north && !south) {
         penalty /= 3;
      }

      if (cardinal >= 3) {
         penalty += 25;
      } else if (cardinal == 2 && (!north || !south) && (!east || !west)) {
         penalty += 12;
      }

      return penalty;
   }

   private static int heuristic(BlockPos a, BlockPos b) {
      int dx = Math.abs(a.getX() - b.getX());
      int dz = Math.abs(a.getZ() - b.getZ());
      return 14 * Math.min(dx, dz) + 10 * (Math.max(dx, dz) - Math.min(dx, dz)) + 20 * Math.abs(a.getY() - b.getY());
   }

   private static List<BlockPos> trace(HashMap<BlockPos, BlockPos> parents, BlockPos end) {
      List<BlockPos> result = new ArrayList<>();
      BlockPos pos = end;

      while (pos != null) {
         result.add(0, pos);
         pos = parents.get(pos);
      }

      return result;
   }

   public static BlockPos standable(BlockPos pos) {
      for (int i = 0; i <= 2; i++) {
         if (walkable(pos.down(i))) {
            return pos.down(i);
         }
      }

      return pos;
   }

   public static boolean walkable(BlockPos pos) {
      return passable(pos) && passable(pos.up()) && solid(pos.down()) && !hazard(pos.down());
   }

   private static boolean passable(BlockPos pos) {
      Block block = mc.theWorld.getBlockState(pos).getBlock();
      return !(block instanceof BlockLiquid) && !hazard(pos) ? block.getCollisionBoundingBox(mc.theWorld, pos, mc.theWorld.getBlockState(pos)) == null : false;
   }

   private static boolean solid(BlockPos pos) {
      AxisAlignedBB box = mc.theWorld.getBlockState(pos).getBlock().getCollisionBoundingBox(mc.theWorld, pos, mc.theWorld.getBlockState(pos));
      return box != null;
   }

   private static boolean hazard(BlockPos pos) {
      Material material = mc.theWorld.getBlockState(pos).getBlock().getMaterial();
      return material == Material.lava || material == Material.fire || material == Material.cactus;
   }

   private record Node(BlockPos pos, int cost, int estimate) {
   }
}
