package keystrokesmod.utility;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.module.setting.impl.BlockListSetting;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.server.S21PacketChunkData;
import net.minecraft.network.play.server.S22PacketMultiBlockChange;
import net.minecraft.network.play.server.S23PacketBlockChange;
import net.minecraft.network.play.server.S26PacketMapChunkBulk;
import net.minecraft.network.play.server.S22PacketMultiBlockChange.BlockUpdateData;
import net.minecraft.util.BlockPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.EmptyChunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

public final class SharedBlockHighlightCache {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static final SharedBlockHighlightCache INSTANCE = new SharedBlockHighlightCache();
   private final Map<Long, Set<BlockPos>> blockListByChunk = new ConcurrentHashMap<>();
   private final Map<Long, Set<BlockPos>> bedFootByChunk = new ConcurrentHashMap<>();
   private final Set<SharedBlockHighlightCache.UpdateListener> updateListeners = ConcurrentHashMap.newKeySet();
   private final Deque<long[]> scanQueue = new ArrayDeque<>();
   private BlockListHighlightMatcher blockListMatcher;
   private boolean bedAttached;
   private static final BedFootHighlightMatcher BED_MATCHER = new BedFootHighlightMatcher();

   private SharedBlockHighlightCache() {
   }

   public static SharedBlockHighlightCache get() {
      return INSTANCE;
   }

   public void attachBlockList(BlockListSetting setting) {
      this.blockListMatcher = new BlockListHighlightMatcher(setting);
   }

   public void detachBlockList() {
      this.blockListMatcher = null;
      this.blockListByChunk.clear();
   }

   public void attachBed() {
      this.bedAttached = true;
   }

   public void detachBed() {
      this.bedAttached = false;
      this.bedFootByChunk.clear();
   }

   private boolean isBlockListActive() {
      return this.blockListMatcher != null && this.blockListMatcher.isActive();
   }

   private boolean isBedActive() {
      return this.bedAttached;
   }

   public boolean anyConsumerActive() {
      return this.isBlockListActive() || this.isBedActive();
   }

   public void clear() {
      this.blockListByChunk.clear();
      this.bedFootByChunk.clear();
      this.scanQueue.clear();

      for (SharedBlockHighlightCache.UpdateListener listener : this.updateListeners) {
         listener.onCacheCleared();
      }
   }

   public void addUpdateListener(SharedBlockHighlightCache.UpdateListener listener) {
      if (listener != null) {
         this.updateListeners.add(listener);
      }
   }

   public void removeUpdateListener(SharedBlockHighlightCache.UpdateListener listener) {
      if (listener != null) {
         this.updateListeners.remove(listener);
      }
   }

   public void enqueueChunk(int chunkX, int chunkZ) {
      if (this.anyConsumerActive()) {
         this.scanQueue.addLast(new long[]{chunkX, chunkZ});

         for (SharedBlockHighlightCache.UpdateListener listener : this.updateListeners) {
            listener.onChunkQueued(chunkX, chunkZ);
         }
      }
   }

   public void removeChunk(int chunkX, int chunkZ) {
      long k = key(chunkX, chunkZ);
      this.blockListByChunk.remove(k);
      this.bedFootByChunk.remove(k);

      for (SharedBlockHighlightCache.UpdateListener listener : this.updateListeners) {
         listener.onChunkRemoved(chunkX, chunkZ);
      }
   }

   public void enqueueLoadedChunks() {
      if (this.anyConsumerActive()) {
         this.scanQueue.clear();
         if (mc.theWorld != null && mc.thePlayer != null) {
            int rd = mc.gameSettings.renderDistanceChunks;
            int pcx = (int)mc.thePlayer.posX >> 4;
            int pcz = (int)mc.thePlayer.posZ >> 4;

            for (int cx = pcx - rd; cx <= pcx + rd; cx++) {
               for (int cz = pcz - rd; cz <= pcz + rd; cz++) {
                  Chunk chunk = mc.theWorld.getChunkFromChunkCoords(cx, cz);
                  if (chunk != null && !(chunk instanceof EmptyChunk)) {
                     this.enqueueChunk(cx, cz);
                  }
               }
            }
         }
      }
   }

   public void tickScan(int maxSections) {
      if (mc.theWorld != null && this.anyConsumerActive()) {
         if (this.blockListMatcher != null) {
            this.blockListMatcher.beginScanPass();
         }

         int remaining = maxSections;

         while (remaining > 0 && !this.scanQueue.isEmpty()) {
            long[] cpos = this.scanQueue.pollFirst();
            int cx = (int)cpos[0];
            int cz = (int)cpos[1];
            Chunk chunk = mc.theWorld.getChunkFromChunkCoords(cx, cz);
            if (chunk != null && !(chunk instanceof EmptyChunk)) {
               remaining -= this.scanChunk(chunk);
            }
         }
      }
   }

   public void onBlockChange(BlockPos pos, IBlockState newState) {
      if (this.blockListMatcher != null) {
         this.blockListMatcher.beginScanPass();
      }

      long ck = key(pos.getX() >> 4, pos.getZ() >> 4);
      BlockPos immutablePos = new BlockPos(pos.getX(), pos.getY(), pos.getZ());
      if (this.isBlockListActive()) {
         if (this.blockListMatcher.matchesBlock(newState) && this.blockListMatcher.shouldIndexAt(pos, newState)) {
            this.blockListByChunk.computeIfAbsent(ck, k -> ConcurrentHashMap.newKeySet()).add(immutablePos);
         } else {
            Set<BlockPos> set = this.blockListByChunk.get(ck);
            if (set != null) {
               set.remove(pos);
            }
         }
      }

      if (this.isBedActive()) {
         if (BED_MATCHER.matchesBlock(newState) && BED_MATCHER.shouldIndexAt(pos, newState)) {
            this.bedFootByChunk.computeIfAbsent(ck, k -> ConcurrentHashMap.newKeySet()).add(immutablePos);
         } else {
            Set<BlockPos> set = this.bedFootByChunk.get(ck);
            if (set != null) {
               set.remove(pos);
            }
         }
      }

      for (SharedBlockHighlightCache.UpdateListener listener : this.updateListeners) {
         listener.onBlockChanged(immutablePos, newState);
      }
   }

   public void onBlockListSettingsChanged() {
      if (this.blockListMatcher != null) {
         this.blockListMatcher.beginScanPass();
      }

      this.rescanBlockListLayer();
   }

   private void rescanBlockListLayer() {
      this.blockListByChunk.clear();
      this.scanQueue.clear();
      if (this.anyConsumerActive()) {
         this.enqueueLoadedChunks();
      }
   }

   public Iterable<Entry<Long, Set<BlockPos>>> entriesBlockList() {
      return this.blockListByChunk.entrySet();
   }

   public Iterable<Entry<Long, Set<BlockPos>>> entriesBedFeet() {
      return this.bedFootByChunk.entrySet();
   }

   public int totalBlockList() {
      int n = 0;

      for (Set<BlockPos> s : this.blockListByChunk.values()) {
         n += s.size();
      }

      return n;
   }

   public int totalBedFeet() {
      int n = 0;

      for (Set<BlockPos> s : this.bedFootByChunk.values()) {
         n += s.size();
      }

      return n;
   }

   public boolean containsBlockList(BlockPos pos) {
      if (pos == null) {
         return false;
      }

      long ck = key(pos.getX() >> 4, pos.getZ() >> 4);
      Set<BlockPos> set = this.blockListByChunk.get(ck);
      return set != null && set.contains(pos);
   }

   public void handleReceivePacket(ReceivePacketEvent e) {
      if (this.anyConsumerActive()) {
         if (e.getPacket() instanceof S23PacketBlockChange) {
            S23PacketBlockChange pkt = (S23PacketBlockChange)e.getPacket();
            this.onBlockChange(pkt.getBlockPosition(), pkt.getBlockState());
         } else if (e.getPacket() instanceof S22PacketMultiBlockChange) {
            S22PacketMultiBlockChange pkt = (S22PacketMultiBlockChange)e.getPacket();

            for (BlockUpdateData data : pkt.getChangedBlocks()) {
               this.onBlockChange(data.getPos(), data.getBlockState());
            }
         } else if (e.getPacket() instanceof S21PacketChunkData) {
            S21PacketChunkData pkt = (S21PacketChunkData)e.getPacket();
            if (pkt.getExtractedSize() == 0) {
               this.removeChunk(pkt.getChunkX(), pkt.getChunkZ());
            } else {
               this.enqueueChunk(pkt.getChunkX(), pkt.getChunkZ());
            }
         } else if (e.getPacket() instanceof S26PacketMapChunkBulk) {
            S26PacketMapChunkBulk pkt = (S26PacketMapChunkBulk)e.getPacket();

            for (int i = 0; i < pkt.getChunkCount(); i++) {
               this.enqueueChunk(pkt.getChunkX(i), pkt.getChunkZ(i));
            }
         }
      }
   }

   private int scanChunk(Chunk chunk) {
      int scanned = 0;
      long ck = key(chunk.xPosition, chunk.zPosition);
      Set<BlockPos> blockFound = ConcurrentHashMap.newKeySet();
      Set<BlockPos> bedFound = ConcurrentHashMap.newKeySet();
      ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
      int baseX = chunk.xPosition << 4;
      int baseZ = chunk.zPosition << 4;

      for (int si = 0; si < sections.length; si++) {
         ExtendedBlockStorage section = sections[si];
         if (section != null) {
            scanned++;
            int baseY = si << 4;

            for (int y = 0; y < 16; y++) {
               for (int z = 0; z < 16; z++) {
                  for (int x = 0; x < 16; x++) {
                     BlockPos pos = new BlockPos(baseX + x, baseY + y, baseZ + z);
                     IBlockState state = section.get(x, y, z);
                     if (state != null) {
                        if (this.isBlockListActive() && this.blockListMatcher.matchesBlock(state) && this.blockListMatcher.shouldIndexAt(pos, state)) {
                           blockFound.add(pos);
                        }

                        if (this.isBedActive() && BED_MATCHER.matchesBlock(state) && BED_MATCHER.shouldIndexAt(pos, state)) {
                           bedFound.add(pos);
                        }
                     }
                  }
               }
            }
         }
      }

      if (this.isBlockListActive()) {
         if (!blockFound.isEmpty()) {
            this.blockListByChunk.put(ck, blockFound);
         } else {
            this.blockListByChunk.remove(ck);
         }
      }

      if (this.isBedActive()) {
         if (!bedFound.isEmpty()) {
            this.bedFootByChunk.put(ck, bedFound);
         } else {
            this.bedFootByChunk.remove(ck);
         }
      }

      return Math.max(scanned, 1);
   }

   private static long key(int cx, int cz) {
      return (long)cx << 32 | cz & 4294967295L;
   }

   public interface UpdateListener {
      void onBlockChanged(BlockPos blockPos, IBlockState iBlockState);

      void onChunkQueued(int index, int index2);

      void onChunkRemoved(int index, int index2);

      void onCacheCleared();
   }
}
