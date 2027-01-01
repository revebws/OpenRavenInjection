package keystrokesmod.module.impl.player;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map.Entry;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import org.apache.logging.log4j.LogManager;

final class BedDefenderPresets {
   static final List<BedDefenderPresets.Layout> LAYOUTS = load();
   static final String[] NAMES = LAYOUTS.isEmpty() ? new String[]{"Unavailable"} : LAYOUTS.stream().map(BedDefenderPresets.Layout::name).toArray(String[]::new);

   private BedDefenderPresets() {
   }

   private static List<BedDefenderPresets.Layout> load() {
      String path = "/assets/raveninjection/bed-defender-presets.json";

      try (InputStream stream = BedDefenderPresets.class.getResourceAsStream(path)) {
         if (stream == null) {
            throw new IllegalStateException("Missing " + path);
         }

         JsonObject definitions = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
         List<BedDefenderPresets.Layout> layouts = new ArrayList<>();

         for (Entry<String, JsonElement> definition : definitions.entrySet()) {
            List<BedDefenderPresets.Step> steps = new ArrayList<>();

            for (JsonElement element : definition.getValue().getAsJsonArray()) {
               JsonObject data = element.getAsJsonObject();
               Block block = Block.getBlockFromName(data.get("block").getAsString());
               if (block == null || block == Blocks.air) {
                  throw new IllegalArgumentException("Unknown defense material");
               }

               steps.add(new BedDefenderPresets.Step(block, data.get("x").getAsInt(), data.get("y").getAsInt(), data.get("z").getAsInt()));
            }

            if (steps.isEmpty()) {
               throw new IllegalArgumentException("Empty defense: " + definition.getKey());
            }

            layouts.add(new BedDefenderPresets.Layout(definition.getKey(), List.copyOf(steps)));
         }

         return List.copyOf(layouts);
      } catch (Exception failure) {
         LogManager.getLogger("RavenInjection/AutoBedDef").error("Could not load bed defense presets", failure);
         return List.of();
      }
   }

   record Layout(String name, List<BedDefenderPresets.Step> steps) {
   }

   record Step(Block block, int x, int y, int z) {
      BlockPos position(BlockPos origin, EnumFacing towardOtherHalf) {
         int dx = towardOtherHalf.getFrontOffsetX();
         int dz = towardOtherHalf.getFrontOffsetZ();
         return origin.add(this.x * dz + this.z * dx, this.y, this.z * dz - this.x * dx);
      }
   }
}
