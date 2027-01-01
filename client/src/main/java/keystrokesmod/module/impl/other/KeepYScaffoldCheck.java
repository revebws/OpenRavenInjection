package keystrokesmod.module.impl.other;

final class KeepYScaffoldCheck {
   static final int GRACE_TICKS = 6;
   private static final int REQUIRED_CYCLES = 4;
   private final KeepYScaffoldCheck.Cycle[] cycles = new KeepYScaffoldCheck.Cycle[]{
      new KeepYScaffoldCheck.Cycle(), new KeepYScaffoldCheck.Cycle(), new KeepYScaffoldCheck.Cycle(), new KeepYScaffoldCheck.Cycle()
   };
   private boolean initialized;
   private boolean groundKnown;
   private boolean violation;
   private boolean accepted;
   private int lastTick;
   private int lastGroundTick;
   private int lastSwingTick = -1000;
   private int serial;
   private int commit = 1;
   private int streak;
   private int lastLandingTick;
   private double x;
   private double y;
   private double z;
   private double dy;
   private double groundY;
   private double lastBase;
   private double lastDx;
   private double lastDz;
   private float yaw;
   private KeepYScaffoldCheck.Cycle active;

   void reset() {
      this.initialized = this.groundKnown = this.violation = this.accepted = false;
      this.active = null;
      this.serial = this.streak = 0;
      this.commit = 1;
      this.lastSwingTick = -1000;

      for (KeepYScaffoldCheck.Cycle cycle : this.cycles) {
         cycle.id = 0;
      }
   }

   void sample(
      int tick,
      double px,
      double py,
      double pz,
      float rotationYaw,
      float pitch,
      boolean onGround,
      boolean supported,
      boolean swinging,
      int block,
      boolean eligible
   ) {
      if (!eligible || !Double.isFinite(px) || !Double.isFinite(py) || !Double.isFinite(pz) || !Float.isFinite(rotationYaw) || !Float.isFinite(pitch)) {
         this.reset();
      } else if (!this.initialized || tick != this.lastTick) {
         double mx = this.initialized ? px - this.x : 0.0;
         double mz = this.initialized ? pz - this.z : 0.0;
         double my = this.initialized ? py - this.y : 0.0;
         if (this.initialized && (tick < this.lastTick || tick - this.lastTick > 3 || mx * mx + mz * mz > 2.25 || Math.abs(my) > 2.0)) {
            this.reset();
            my = 0.0;
            mz = 0.0;
            mx = 0.0;
         }

         boolean contact = supported && Math.abs(py - Math.rint(py)) <= 0.12 && (onGround || my <= 0.05);
         if (swinging) {
            this.lastSwingTick = tick;
         }

         if (!this.initialized) {
            this.initialized = true;
            if (contact) {
               this.rememberGround(tick, py);
            }
         } else {
            boolean bounced = this.active != null
               && tick - this.active.start >= 7
               && this.dy < -0.035
               && my > 0.065
               && Math.min(this.y, py) <= this.active.base + 0.5
               && supported;
            if (this.active != null) {
               this.active.maxY = Math.max(this.active.maxY, py);
               if ((!contact || tick - this.active.start < 6 || !onGround && !(Math.abs(py - this.active.base) <= 0.16)) && !bounced) {
                  if (tick - this.active.start > 24 || py < this.active.base - 0.25 || py > this.active.base + 1.9) {
                     this.active.landed = tick;
                     this.active.valid = false;
                     this.active = null;
                     this.groundKnown = false;
                  }
               } else {
                  finish(this.active, tick, px, pz, bounced ? this.active.base : py);
                  this.active = null;
                  this.rememberGround(bounced ? tick - 1 : tick, bounced ? this.groundY : py);
               }
            }

            if (this.active == null
               && this.groundKnown
               && tick - this.lastGroundTick <= 4
               && my > 0.065
               && py - this.groundY > 0.07
               && py - this.groundY < 0.8
               && mx * mx + mz * mz >= 0.0064) {
               KeepYScaffoldCheck.Cycle cycle = this.cycles[this.serial % this.cycles.length];
               cycle.clear(++this.serial, tick, this.x, this.z, this.groundY, mx, mz, block);
               cycle.earlyFacing = Math.max(alignment(this.yaw, cycle.dx, cycle.dz), alignment(rotationYaw, cycle.dx, cycle.dz));
               cycle.forward = cycle.earlyFacing > 0.45;
               cycle.maxY = py;
               this.active = cycle;
            }

            if (this.active != null) {
               double facing = alignment(rotationYaw, this.active.dx, this.active.dz);
               if (tick - this.active.start <= 3) {
                  this.active.earlyFacing = Math.max(this.active.earlyFacing, facing);
               }

               if (this.active.earlyFacing > 0.45 || this.active.earlyFacing >= -0.65 && this.active.earlyFacing - facing > 0.3) {
                  this.active.forward = true;
               }

               if (this.active.forward && pitch >= 55.0F && pitch <= 90.1 && tick - this.lastSwingTick <= 5 && facing < -0.45 && block == this.active.block) {
                  this.active.back = tick;
                  this.active.bx = px;
                  this.active.by = py;
                  this.active.bz = pz;
               }
            } else if (contact) {
               this.rememberGround(tick, py);
            }
         }

         this.x = px;
         this.y = py;
         this.z = pz;
         this.dy = my;
         this.yaw = rotationYaw;
         this.lastTick = tick;
      }
   }

   private void rememberGround(int tick, double py) {
      this.groundKnown = true;
      this.groundY = Math.rint(py);
      this.lastGroundTick = tick;
   }

   private static double alignment(float yaw, double dx, double dz) {
      double length = Math.hypot(dx, dz);
      if (length < 0.001) {
         return 0.0;
      }

      double angle = yaw * Math.PI / 180.0;
      return (-Math.sin(angle) * dx + Math.cos(angle) * dz) / length;
   }

   private static void finish(KeepYScaffoldCheck.Cycle cycle, int tick, double x, double z, double landingY) {
      cycle.landed = tick;
      cycle.endX = x - cycle.x;
      cycle.endZ = z - cycle.z;
      int duration = tick - cycle.start;
      cycle.valid = cycle.forward
         && cycle.back >= cycle.start
         && duration >= 7
         && duration <= 22
         && cycle.maxY - cycle.base >= 0.65
         && cycle.maxY - cycle.base <= 1.65
         && Math.abs(landingY - cycle.base) <= 0.16
         && cycle.endX * cycle.endX + cycle.endZ * cycle.endZ >= 1.44;
   }

   private KeepYScaffoldCheck.Cycle placement(int tick, int bx, int by, int bz, int block) {
      KeepYScaffoldCheck.Cycle best = null;
      double bestScore = Double.POSITIVE_INFINITY;

      for (KeepYScaffoldCheck.Cycle cycle : this.cycles) {
         if (cycle.id != 0
            && cycle.block == block
            && cycle.back >= cycle.start
            && Math.abs(tick - cycle.back) <= 6
            && tick >= cycle.start - 3
            && (cycle.landed == 0 || tick <= cycle.landed + 6)
            && by == (int)cycle.base - 1) {
            double dx = bx + 0.5 - cycle.bx;
            double dz = bz + 0.5 - cycle.bz;
            double ey = by + 0.5 - (cycle.by + 1.62);
            double horizontal = dx * dx + dz * dz;
            double length = Math.hypot(cycle.dx, cycle.dz);
            double along = (dx * cycle.dx + dz * cycle.dz) / length;
            if (!(horizontal > 7.84) && !(horizontal + ey * ey > 25.0) && !(along > 0.9)) {
               double score = Math.abs(tick - cycle.back) * 2 + horizontal;
               if (score < bestScore) {
                  best = cycle;
                  bestScore = score;
               }
            }
         }
      }

      return best;
   }

   boolean canPlace(int tick, int x, int y, int z, int block) {
      return this.placement(tick, x, y, z, block) != null;
   }

   void placed(int tick, int x, int y, int z, int block) {
      KeepYScaffoldCheck.Cycle cycle = this.placement(tick, x, y, z, block);
      if (cycle != null) {
         cycle.placed = true;
      }
   }

   void finishTick(int tick) {
      while (this.commit <= this.serial) {
         KeepYScaffoldCheck.Cycle cycle = this.cycles[(this.commit - 1) % this.cycles.length];
         if (cycle.id != this.commit) {
            this.streak = 0;
            this.accepted = false;
            this.commit++;
         } else {
            if (cycle.landed == 0) {
               return;
            }

            if (cycle.valid && !cycle.placed && tick - cycle.landed <= 6) {
               return;
            }

            if (cycle.valid && cycle.placed) {
               double denominator = Math.hypot(cycle.endX, cycle.endZ) * Math.hypot(this.lastDx, this.lastDz);
               boolean linked = this.accepted
                  && Math.abs(cycle.base - this.lastBase) < 0.1
                  && cycle.start - this.lastLandingTick >= 0
                  && cycle.start - this.lastLandingTick <= 4
                  && denominator > 0.01
                  && (cycle.endX * this.lastDx + cycle.endZ * this.lastDz) / denominator > 0.8;
               this.streak = linked ? Math.min(4, this.streak + 1) : 1;
               if (this.streak >= 4) {
                  this.violation = true;
               }

               this.accepted = true;
               this.lastBase = cycle.base;
               this.lastLandingTick = cycle.landed;
               this.lastDx = cycle.endX;
               this.lastDz = cycle.endZ;
            } else {
               this.streak = 0;
               this.accepted = false;
            }

            this.commit++;
         }
      }
   }

   boolean consumeViolation() {
      boolean result = this.violation;
      this.violation = false;
      return result;
   }

   int consecutiveCycles() {
      return this.streak;
   }

   private static final class Cycle {
      int id;
      int start;
      int landed;
      int back;
      int block;
      double x;
      double z;
      double base;
      double maxY;
      double dx;
      double dz;
      double endX;
      double endZ;
      double bx;
      double by;
      double bz;
      double earlyFacing;
      boolean forward;
      boolean valid;
      boolean placed;

      Cycle() {
      }

      void clear(int id, int tick, double x, double z, double base, double dx, double dz, int block) {
         this.id = id;
         this.start = tick;
         this.landed = 0;
         this.back = -1000;
         this.block = block;
         this.x = x;
         this.z = z;
         this.base = base;
         this.dx = dx;
         this.dz = dz;
         this.maxY = base;
         this.endX = this.endZ = 0.0;
         this.earlyFacing = -2.0;
         this.forward = this.valid = this.placed = false;
      }
   }
}
