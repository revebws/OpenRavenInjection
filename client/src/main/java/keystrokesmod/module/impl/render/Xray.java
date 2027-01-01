package keystrokesmod.module.impl.render;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import keystrokesmod.Raven;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.BlockUtils;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.block.Block;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.init.Blocks;
import net.minecraft.util.BlockPos;
import net.minecraft.util.BlockPos.MutableBlockPos;

public class Xray extends Module {
   private SliderSetting range;
   private SliderSetting rate;
   private ButtonSetting iron;
   private ButtonSetting gold;
   private ButtonSetting diamond;
   private ButtonSetting emerald;
   private ButtonSetting lapis;
   private ButtonSetting redstone;
   private ButtonSetting coal;
   private ButtonSetting spawner;
   private ButtonSetting obsidian;
   private volatile Set<BlockPos> blocks = ConcurrentHashMap.newKeySet();
   private final AtomicBoolean scanning = new AtomicBoolean();
   private long lastCheck = 0L;

   public Xray() {
      super("Xray", category.render);
      this.registerSetting(this.range = new SliderSetting("Range", 20.0, 5.0, 50.0, 1.0));
      this.registerSetting(this.rate = new SliderSetting("Rate", " second", 0.5, 0.1, 3.0, 0.1));
      this.registerSetting(this.coal = new ButtonSetting("Coal", true));
      this.registerSetting(this.diamond = new ButtonSetting("Diamond", true));
      this.registerSetting(this.emerald = new ButtonSetting("Emerald", true));
      this.registerSetting(this.gold = new ButtonSetting("Gold", true));
      this.registerSetting(this.iron = new ButtonSetting("Iron", true));
      this.registerSetting(this.lapis = new ButtonSetting("Lapis", true));
      this.registerSetting(this.obsidian = new ButtonSetting("Obsidian", true));
      this.registerSetting(this.redstone = new ButtonSetting("Redstone", true));
      this.registerSetting(this.spawner = new ButtonSetting("Spawner", true));
   }

   @Override
   public void onDisable() {
      this.blocks = ConcurrentHashMap.newKeySet();
   }

   @Override
   public void onUpdate() {
      if (Utils.nullCheck() && !(System.currentTimeMillis() - this.lastCheck < this.rate.getInput() * 1000.0) && this.scanning.compareAndSet(false, true)) {
         this.lastCheck = System.currentTimeMillis();
         WorldClient world = mc.theWorld;
         Set<BlockPos> found = this.blocks;
         int n = (int)this.range.getInput();
         int playerX = (int)mc.thePlayer.posX;
         int playerY = (int)mc.thePlayer.posY;
         int playerZ = (int)mc.thePlayer.posZ;
         Raven.getCachedExecutor().execute(() -> {
            try {
               int minY = Math.max(-n, -playerY);
               MutableBlockPos mutablePos = new MutableBlockPos();

               for (int y = n; y >= minY; y--) {
                  if (!this.isEnabled() || this.blocks != found || mc.theWorld != world) {
                     return;
                  }

                  for (int x = -n; x <= n; x++) {
                     for (int z = -n; z <= n; z++) {
                        int blockY = playerY + y;
                        if (blockY >= 0) {
                           mutablePos.set(playerX + x, blockY, playerZ + z);
                           if (!found.contains(mutablePos)) {
                              Block blockState = world.getBlockState(mutablePos).getBlock();
                              if (blockState != null && this.canBreak(blockState)) {
                                 found.add(new BlockPos(mutablePos.getX(), mutablePos.getY(), mutablePos.getZ()));
                              }
                           }
                        }
                     }
                  }
               }
            } finally {
               this.scanning.set(false);
            }
         });
      }
   }

   @SubscribeEvent
   public void onEntityJoin(EntityJoinWorldEvent e) {
      if (e.entity == mc.thePlayer) {
         this.blocks = ConcurrentHashMap.newKeySet();
      }
   }

   @SubscribeEvent
   public void onRenderWorld(RenderWorldLastEvent ev) {
      if (Utils.nullCheck()) {
         if (!this.blocks.isEmpty()) {
            Iterator<BlockPos> iterator = this.blocks.iterator();

            while (iterator.hasNext()) {
               BlockPos blockPos = iterator.next();
               Block block = BlockUtils.getBlock(blockPos);
               if (block != null && this.canBreak(block)) {
                  this.drawBox(blockPos, block);
               } else {
                  iterator.remove();
               }
            }
         }
      }
   }

   private void drawBox(BlockPos p, Block block) {
      if (p != null) {
         int rgb = this.getColor(block);
         if (rgb != 0) {
            RenderUtils.renderBlock(p, rgb, false, true);
         }
      }
   }

   private int getColor(Block b) {
      if (b == Blocks.iron_ore) {
         return -1;
      } else if (b == Blocks.gold_ore) {
         return -256;
      } else if (b == Blocks.diamond_ore) {
         return -16720641;
      } else if (b == Blocks.emerald_ore) {
         return -14418176;
      } else if (b == Blocks.lapis_ore) {
         return -16764161;
      } else if (b == Blocks.redstone_ore) {
         return -65536;
      } else {
         return b == Blocks.mob_spawner ? -14811001 : 0;
      }
   }

   public boolean canBreak(Block block) {
      return this.iron.isToggled() && block.equals(Blocks.iron_ore)
         || this.gold.isToggled() && block.equals(Blocks.gold_ore)
         || this.diamond.isToggled() && block.equals(Blocks.diamond_ore)
         || this.emerald.isToggled() && block.equals(Blocks.emerald_ore)
         || this.lapis.isToggled() && block.equals(Blocks.lapis_ore)
         || this.redstone.isToggled() && block.equals(Blocks.redstone_ore)
         || this.coal.isToggled() && block.equals(Blocks.coal_ore)
         || this.spawner.isToggled() && block.equals(Blocks.mob_spawner)
         || this.obsidian.isToggled() && block.equals(Blocks.obsidian);
   }
}
