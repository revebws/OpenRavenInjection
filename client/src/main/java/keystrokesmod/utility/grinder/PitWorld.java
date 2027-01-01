package keystrokesmod.utility.grinder;

import keystrokesmod.utility.Utils;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.util.BlockPos;
import net.minecraft.world.World;

public final class PitWorld {
   private static World cachedWorld;
   private static PitWorld.Map cachedMap = PitWorld.Map.UNKNOWN;

   public static PitWorld.Map map() {
      World world = Minecraft.getMinecraft().theWorld;
      if (world == null) {
         return PitWorld.Map.UNKNOWN;
      }

      if (world != cachedWorld || cachedMap == PitWorld.Map.UNKNOWN) {
         cachedWorld = world;
         cachedMap = detect(world);
      }

      return cachedMap;
   }

   private static PitWorld.Map detect(World world) {
      if (is(world, -13, 115, 0, Blocks.enchanting_table) && is(world, -13, 114, 7, Blocks.ender_chest)) {
         return PitWorld.Map.ELEMENTS;
      } else if (is(world, -14, 115, 0, Blocks.enchanting_table)) {
         return PitWorld.Map.FOUR_SEASONS;
      } else if (is(world, -13, 115, 0, Blocks.enchanting_table) && is(world, -12, 114, 6, Blocks.ender_chest)) {
         return PitWorld.Map.ABYSS;
      } else if (is(world, -14, 96, 0, Blocks.enchanting_table)) {
         return PitWorld.Map.CASTLE;
      } else {
         return is(world, -17, 87, 0, Blocks.enchanting_table) ? PitWorld.Map.GENESIS : PitWorld.Map.UNKNOWN;
      }
   }

   private static boolean is(World world, int x, int y, int z, Block block) {
      return world.getBlockState(new BlockPos(x, y, z)).getBlock() == block;
   }

   public static boolean inPit() {
      World world = Minecraft.getMinecraft().theWorld;
      if (world == null) {
         return false;
      }

      for (ScoreObjective objective : world.getScoreboard().getScoreObjectives()) {
         if (objective.getName().toLowerCase().contains("pit")) {
            return true;
         }

         if (Utils.stripColor(objective.getDisplayName()).toLowerCase().contains("hypixel pit")) {
            return true;
         }
      }

      return map() != PitWorld.Map.UNKNOWN;
   }

   public static int spawnY() {
      return map().spawnY;
   }

   public static int midY() {
      return map().midY;
   }

   public static long landingGrace() {
      return map() == PitWorld.Map.GENESIS ? 850L : 700L;
   }

   public static boolean inSpawn(Entity entity) {
      return inSpawn(entity.posX, entity.posY, entity.posZ);
   }

   public static boolean inSpawn(double x, double y, double z) {
      PitWorld.Map map = map();
      if (map == PitWorld.Map.GENESIS) {
         return x >= 60.0 && x <= 82.0 && y >= 62.0 && y <= 80.0 && z >= -82.0 && z <= -58.0
            || x >= -82.0 && x <= -60.0 && y >= 62.0 && y <= 75.0 && z >= 60.0 && z <= 82.0
            || x >= -20.0 && x <= 20.0 && y >= 86.0 && y <= 101.0 && z >= -20.0 && z <= 20.0;
      } else {
         return map.spawnY <= 0 ? false : Math.abs(x) <= 23.0 && Math.abs(z) <= 23.0 && y >= map.spawnY && y < map.spawnY + 12;
      }
   }

   public static double centerDistance(Entity entity) {
      return Math.sqrt(entity.posX * entity.posX + entity.posZ * entity.posZ);
   }

   public static boolean inMid(Entity entity, double radius) {
      int spawnY = spawnY();
      return centerDistance(entity) < radius && (spawnY <= 0 || Math.floor(entity.posY) < spawnY);
   }

   private PitWorld() {
   }

   public enum Map {
      ELEMENTS(114, 82),
      FOUR_SEASONS(114, 82),
      ABYSS(114, 82),
      CASTLE(95, 71),
      GENESIS(86, 43),
      UNKNOWN(0, 0);

      public final int spawnY;
      public final int midY;

      Map(int spawnY, int midY) {
         this.spawnY = spawnY;
         this.midY = midY;
      }
   }
}
