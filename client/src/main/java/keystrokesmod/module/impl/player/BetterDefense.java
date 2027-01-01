package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.ClientChatReceivedEvent;
import io.github.raveninjection.client.event.game.TickEvent.ClientTickEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import io.github.raveninjection.client.runtime.BedDefenseMaps.Direction;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.setting.impl.ButtonSetting;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockBed.EnumPartType;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S02PacketChat;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;

public final class BetterDefense extends Module {
   public final ButtonSetting obsidian;
   public final ButtonSetting endstone;
   private final BetterDefenseMapTracker maps = new BetterDefenseMapTracker(this);

   public BetterDefense() {
      super("BetterDefense", Module.category.player);
      this.liteModule = true;
      this.registerSetting(this.obsidian = new ButtonSetting("Obsidian", true));
      this.registerSetting(this.endstone = new ButtonSetting("Endstone", true));
   }

   @Override
   public void onEnable() {
      if (this.endstone.isToggled()) {
         this.maps.tick();
      }
   }

   @Override
   public void onDisable() {
      this.maps.reset();
   }

   @SubscribeEvent
   public void onMapTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         if (this.endstone.isToggled()) {
            this.maps.tick();
         } else {
            this.maps.stopRequests();
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
   public void onMapPacket(ReceivePacketEvent event) {
      if (this.endstone.isToggled() && event.getPacket() instanceof S02PacketChat chat) {
         this.maps.receive(chat);
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
   public void onMapChat(ClientChatReceivedEvent event) {
      if (event.type != 2 && this.maps.hideResponse(event.message.getUnformattedText())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   public void onMapWorldUnload(Unload event) {
      this.maps.reset();
   }

   public boolean shouldBlockPlacement(World world, ItemStack stack, BlockPos clicked, EnumFacing face) {
      if (this.isEnabled() && world != null && stack != null && clicked != null && face != null && stack.getItem() instanceof ItemBlock item) {
         Block block = item.getBlock();
         boolean extended = block == Blocks.end_stone;
         if (block == Blocks.obsidian) {
            if (!this.obsidian.isToggled()) {
               return false;
            }
         } else if (!extended || !this.endstone.isToggled()) {
            return false;
         }

         BlockPos target = world.getBlockState(clicked).getBlock().isReplaceable(world, clicked) ? clicked : clicked.offset(face);
         return world.getBlockState(target).getBlock() instanceof BlockBed
            ? true
            : !isBedCoverPosition(world, target) && (!extended || !isExtension(world, target, this.maps.direction(world)));
      } else {
         return false;
      }
   }

   private static boolean isBedCoverPosition(World world, BlockPos target) {
      return isCompleteBedHalf(world, target.down())
         || isCompleteBedHalf(world, target.north())
         || isCompleteBedHalf(world, target.south())
         || isCompleteBedHalf(world, target.west())
         || isCompleteBedHalf(world, target.east());
   }

   private static boolean isExtension(World world, BlockPos target, Direction extensionDirection) {
      if (extensionDirection == Direction.UNKNOWN) {
         return false;
      }

      EnumPartType part = extensionDirection == Direction.PILLOW ? EnumPartType.HEAD : EnumPartType.FOOT;

      for (EnumFacing direction : EnumFacing.HORIZONTALS) {
         if (isExtensionFromHalf(world, target, target.offset(direction, 2), part) || isExtensionFromHalf(world, target, target.down().offset(direction), part)
            )
          {
            return true;
         }
      }

      for (int dx = -1; dx <= 1; dx += 2) {
         for (int dz = -1; dz <= 1; dz += 2) {
            if (isExtensionFromHalf(world, target, target.add(dx, 0, dz), part)) {
               return true;
            }
         }
      }

      return false;
   }

   private static boolean isExtensionFromHalf(World world, BlockPos target, BlockPos pos, EnumPartType part) {
      IBlockState state = world.getBlockState(pos);
      if (state.getBlock() instanceof BlockBed && state.getValue(BlockBed.PART) == part) {
         EnumFacing facing = state.getValue(BlockBed.FACING);
         if (part == EnumPartType.FOOT) {
            facing = facing.getOpposite();
         }

         int dx = target.getX() - pos.getX();
         int dz = target.getZ() - pos.getZ();
         int dy = target.getY() - pos.getY();
         int forward = dx * facing.getFrontOffsetX() + dz * facing.getFrontOffsetZ();
         int sideways = Math.abs(dx * facing.getFrontOffsetZ() - dz * facing.getFrontOffsetX());
         boolean fits = dy == 0 && (forward == 2 && sideways == 0 || forward == 1 && sideways == 1) || dy == 1 && forward == 1 && sideways == 0;
         return fits && isCompleteBedHalf(world, pos, state);
      } else {
         return false;
      }
   }

   private static boolean isCompleteBedHalf(World world, BlockPos pos) {
      IBlockState state = world.getBlockState(pos);
      return !(state.getBlock() instanceof BlockBed) ? false : isCompleteBedHalf(world, pos, state);
   }

   private static boolean isCompleteBedHalf(World world, BlockPos pos, IBlockState state) {
      EnumFacing facing = state.getValue(BlockBed.FACING);
      EnumPartType part = state.getValue(BlockBed.PART);
      BlockPos otherPos = pos.offset(part == EnumPartType.FOOT ? facing : facing.getOpposite());
      IBlockState other = world.getBlockState(otherPos);
      return other.getBlock() == state.getBlock() && other.getValue(BlockBed.FACING) == facing && other.getValue(BlockBed.PART) != part;
   }
}
