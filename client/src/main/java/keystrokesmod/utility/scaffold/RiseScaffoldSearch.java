package keystrokesmod.utility.scaffold;

import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.util.MathHelper;

public final class RiseScaffoldSearch {
   private static final int[][] NEIGHBORS = new int[][]{{-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}};
   private static final int[][] OFFSETS;

   private RiseScaffoldSearch() {
   }

   public static RiseScaffoldSearch.Candidate find(RiseScaffoldSearch.View view, double x, double y, double z, double offsetY, Integer level) {
      double best = Double.POSITIVE_INFINITY;
      long bestOrder = Long.MAX_VALUE;
      int bx = 0;
      int by = 0;
      int bz = 0;
      boolean found = false;

      for (int[] offset : OFFSETS) {
         double px = x + offset[0];
         double py = y + offset[1];
         double pz = z + offset[2];
         if (level == null || Math.floor(py + 1.0) == level.intValue()) {
            double dx = x - px;
            double dy = y - 1.0 + offsetY - py;
            double dz = z - pz;
            double score = MathHelper.sqrt_double(dx * dx + dy * dy + dz * dz);
            if (!(score > best)) {
               int ix = MathHelper.floor_double(px);
               int iy = MathHelper.floor_double(py);
               int iz = MathHelper.floor_double(pz);
               if (view.block(ix, iy, iz) == 0) {
                  long order = Long.MAX_VALUE;

                  for (int n = 0; n < NEIGHBORS.length; n++) {
                     int[] side = NEIGHBORS[n];
                     int sx = offset[0] - side[0];
                     int sy = offset[1] - side[1];
                     int sz = offset[2] - side[2];
                     if (sx >= -5
                        && sx <= 5
                        && sy >= -5
                        && sy <= 5
                        && sz >= -5
                        && sz <= 5
                        && view.block(MathHelper.floor_double(x + sx), MathHelper.floor_double(y + sy), MathHelper.floor_double(z + sz)) == 1) {
                        long rank = (((sx + 5L) * 11L + sy + 5L) * 11L + sz + 5L) * 6L + n;
                        order = Math.min(order, rank);
                     }
                  }

                  if (order != Long.MAX_VALUE && (score != best || order < bestOrder)) {
                     found = true;
                     best = score;
                     bestOrder = order;
                     bx = offset[0];
                     by = offset[1];
                     bz = offset[2];
                  }
               }
            }
         }
      }

      return found
         ? new RiseScaffoldSearch.Candidate(MathHelper.floor_double(x + bx), MathHelper.floor_double(y + by), MathHelper.floor_double(z + bz), bx, by, bz)
         : null;
   }

   public static RiseScaffoldSearch.Candidate find(
      RiseScaffoldSearch.View view, double x, double y, double z, double offsetX, double offsetY, double offsetZ, Integer level
   ) {
      double best = Double.POSITIVE_INFINITY;
      long bestOrder = Long.MAX_VALUE;
      int bx = 0;
      int by = 0;
      int bz = 0;
      boolean found = false;
      double tx = x + offsetX;
      double tz = z + offsetZ;

      for (int[] offset : OFFSETS) {
         double px = x + offset[0];
         double py = y + offset[1];
         double pz = z + offset[2];
         if (level == null || Math.floor(py + 1.0) == level.intValue()) {
            int ix = MathHelper.floor_double(px);
            int iy = MathHelper.floor_double(py);
            int iz = MathHelper.floor_double(pz);
            double dx = ix + 0.5 - tx;
            double dy = y - 1.0 + offsetY - py;
            double dz = iz + 0.5 - tz;
            double score = MathHelper.sqrt_double(dx * dx + dy * dy + dz * dz);
            if (!(score > best) && view.block(ix, iy, iz) == 0) {
               long order = Long.MAX_VALUE;

               for (int n = 0; n < NEIGHBORS.length; n++) {
                  int[] side = NEIGHBORS[n];
                  int sx = offset[0] - side[0];
                  int sy = offset[1] - side[1];
                  int sz = offset[2] - side[2];
                  if (sx >= -5
                     && sx <= 5
                     && sy >= -5
                     && sy <= 5
                     && sz >= -5
                     && sz <= 5
                     && view.block(MathHelper.floor_double(x + sx), MathHelper.floor_double(y + sy), MathHelper.floor_double(z + sz)) == 1) {
                     long rank = (((sx + 5L) * 11L + sy + 5L) * 11L + sz + 5L) * 6L + n;
                     order = Math.min(order, rank);
                  }
               }

               if (order != Long.MAX_VALUE && (score != best || order < bestOrder)) {
                  found = true;
                  best = score;
                  bestOrder = order;
                  bx = offset[0];
                  by = offset[1];
                  bz = offset[2];
               }
            }
         }
      }

      return found
         ? new RiseScaffoldSearch.Candidate(MathHelper.floor_double(x + bx), MathHelper.floor_double(y + by), MathHelper.floor_double(z + bz), bx, by, bz)
         : null;
   }

   static {
      ArrayList<int[]> offsets = new ArrayList<>();

      for (int x = -5; x <= 5; x++) {
         for (int y = -5; y <= 5; y++) {
            for (int z = -5; z <= 5; z++) {
               if (x * x + y * y + z * z <= 25) {
                  offsets.add(new int[]{x, y, z});
               }
            }
         }
      }

      offsets.sort(Comparator.comparingInt(value -> value[0] * value[0] + (value[1] + 1) * (value[1] + 1) + value[2] * value[2]));
      OFFSETS = offsets.toArray(int[][]::new);
   }

   public record Candidate(int x, int y, int z, int dx, int dy, int dz) {
   }

   public interface View {
      int block(int index, int index2, int index3);
   }
}
