package keystrokesmod.module.impl.render;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.SharedBlockHighlightCache;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.SharedBlockHighlightCache.UpdateListener;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockBed.EnumPartType;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.BlockPos.MutableBlockPos;
import net.minecraft.util.EnumFacing.Axis;
import net.minecraft.world.World;
import org.lwjgl.opengl.GL11;

public class BedESP extends Module {
   private static final String[] COLOR_MODES = new String[]{"Static", "Gradient", "Rainbow", "Theme"};
   private static final int THEME_COLOR_MODE = 3;
   private static final int THEME_ALPHA = 64;
   private static final int BED_BREAK_ANIMATION_DURATION = 250;
   private static final float BED_BREAK_ANIMATION_ALPHA = 0.95F;
   private static final float DEFENSE_AUTO_SCALE_THRESHOLD = 8.0F;
   private static final double BEAM_HEIGHT = 75.0;
   private static final double BEAM_WIDTH = 0.1;
   private static final float BEAM_ALPHA = 0.3F;
   private SliderSetting colorMode;
   private ColorSetting color;
   private ColorSetting color2;
   private SliderSetting gradientSpeed;
   private SliderSetting range;
   private SliderSetting scanSpeed;
   private ButtonSetting disableInLobby;
   private ButtonSetting firstBed;
   private ButtonSetting renderFullBlock;
   private ButtonSetting showExposedOutline;
   private ButtonSetting disableFullyExposed;
   private SliderSetting renderExposedBlocks;
   private ColorSetting exposedColor;
   private ColorSetting exposedOutlineColor;
   private ButtonSetting showDefenseLayers;
   private ButtonSetting showDefenseTools;
   private ButtonSetting showDefenseCounts;
   private SliderSetting defenseHeight;
   private SliderSetting defenseScale;
   private ButtonSetting defenseAutoScale;
   private ButtonSetting drawBeam;
   private boolean lastDefenseToolMode;
   private boolean pausedForLobby;
   private final List<BlockPos[]> lastRenderedBedPairs = new ArrayList<>();
   private static final int DEFENSE_ICON_SIZE = 16;
   private static final int DEFENSE_ICON_SPACING = 18;
   private static final int DEFENSE_PADDING = 3;
   private static final float DEFENSE_BACKGROUND_RADIUS = 8.0F;
   private static final int DEFENSE_BACKGROUND_COLOR = 1929379840;
   private static final int DEFENSE_BACKGROUND_OUTLINE_COLOR = -1778384896;
   private static final int DEFENSE_MAX_LAYERS = 5;
   private static final float DEFENSE_AIR_RATIO_THRESHOLD = 0.2F;
   private static final float DEFENSE_BLOCK_RATIO_THRESHOLD = 0.2F;
   private static final EnumMap<EnumFacing, BedESP.LayerOffsets[]> DEFENSE_OFFSETS = buildLayerOffsetsByFacing();
   private final List<BlockPos[]> activeBedPairs = new ArrayList<>();
   private final Map<Long, BedESP.BedBreakAnimation> bedBreakAnimations = new HashMap<>();
   private final Map<Long, BedESP.DefenseOverlaySnapshot> defenseSnapshots = new HashMap<>();
   private final Map<Long, BedESP.DefenseWatchRegion> defenseWatchRegions = new HashMap<>();
   private final Map<Long, Set<Long>> watchedBedsByDefensePos = new HashMap<>();
   private final Map<Long, Set<Long>> watchedBedsByChunk = new HashMap<>();
   private final Set<Long> dirtyDefenseBeds = new HashSet<>();
   private final UpdateListener defenseUpdateListener = new UpdateListener() {
      @Override
      public void onBlockChanged(BlockPos pos, IBlockState newState) {
         BedESP.this.markBedsDirtyForDefensePos(pos);
      }

      @Override
      public void onChunkQueued(int chunkX, int chunkZ) {
         BedESP.this.markBedsDirtyForChunk(chunkX, chunkZ);
      }

      @Override
      public void onChunkRemoved(int chunkX, int chunkZ) {
         BedESP.this.markBedsDirtyForChunk(chunkX, chunkZ);
      }

      @Override
      public void onCacheCleared() {
         BedESP.this.clearDefenseState();
      }
   };

   public BedESP() {
      super("BedESP", category.render);
      this.liteModule = true;
      this.registerSetting(this.colorMode = new SliderSetting("Color mode", 0, COLOR_MODES));
      this.registerSetting(this.color = new ColorSetting("Color", 255, 85, 85, 64));
      this.registerSetting(this.color2 = new ColorSetting("Color 2", 85, 85, 255, 64));
      this.registerSetting(this.gradientSpeed = new SliderSetting("Gradient speed", 1.0, 0.1, 8.0, 0.1));
      this.registerSetting(this.range = new SliderSetting("Range", 10.0, 4.0, 200.0, 2.0));
      this.registerSetting(this.scanSpeed = new SliderSetting("Scan speed", 8.0, 1.0, 32.0, 1.0));
      this.registerSetting(this.disableInLobby = new ButtonSetting("Disable in lobby", true));
      this.registerSetting(this.drawBeam = new ButtonSetting("Draw beam", false));
      this.registerSetting(this.firstBed = new ButtonSetting("Only render first bed", false));
      this.registerSetting(this.renderFullBlock = new ButtonSetting("Render full block", false));
      this.registerSetting(this.renderExposedBlocks = new SliderSetting("Render exposed", " block", true, -1.0, 1.0, 8.0, 1.0));
      this.registerSetting(this.exposedColor = new ColorSetting("Exposed color", 255, 0, 0, 64));
      this.registerSetting(this.showExposedOutline = new ButtonSetting("Outline exposed", true));
      this.registerSetting(this.disableFullyExposed = new ButtonSetting("Disable fully exposed", false));
      this.registerSetting(this.exposedOutlineColor = new ColorSetting("Exposed outline color", 255, 220, 64, 255));
      this.registerSetting(this.showDefenseLayers = new ButtonSetting("Show defense layers", false));
      this.registerSetting(this.showDefenseTools = new ButtonSetting("Show break tools", false));
      this.registerSetting(this.showDefenseCounts = new ButtonSetting("Show defense counts", true));
      this.registerSetting(this.defenseHeight = new SliderSetting("Defense height", 0.6, 0.1, 3.0, 0.1));
      this.registerSetting(this.defenseScale = new SliderSetting("Defense scale", 1.0, 0.1, 2.0, 0.05));
      this.registerSetting(this.defenseAutoScale = new ButtonSetting("Auto Scale", false));
   }

   @Override
   public void guiUpdate() {
      int mode = this.colorMode == null ? 0 : (int)this.colorMode.getInput();
      boolean staticMode = mode == 0;
      boolean gradientMode = mode == 1;
      boolean rainbowMode = mode == 2;
      boolean renderExposedEnabled = (int)this.renderExposedBlocks.getInput() != -1;
      this.color.setVisible(staticMode || gradientMode || rainbowMode, this);
      this.color2.setVisible(gradientMode, this);
      this.gradientSpeed.setVisible(gradientMode, this);
      this.exposedColor.setVisible(renderExposedEnabled, this);
      boolean exposedOutlineAvailable = this.showExposedOutline.isToggled();
      this.disableFullyExposed.setVisible(exposedOutlineAvailable, this);
      this.exposedOutlineColor.setVisible(exposedOutlineAvailable, this);
      boolean defenseVisible = this.showDefenseLayers.isToggled();
      this.showDefenseTools.setVisible(defenseVisible, this);
      this.showDefenseCounts.setVisible(defenseVisible && !this.showDefenseTools.isToggled(), this);
      this.defenseHeight.setVisible(defenseVisible, this);
      this.defenseScale.setVisible(defenseVisible, this);
      this.defenseAutoScale.setVisible(defenseVisible, this);
   }

   @Override
   public void onEnable() {
      SharedBlockHighlightCache cache = SharedBlockHighlightCache.get();
      cache.addUpdateListener(this.defenseUpdateListener);
      this.pausedForLobby = this.shouldPauseForLobby();
      if (this.pausedForLobby) {
         cache.detachBed();
         this.clearRenderedState();
      } else {
         cache.attachBed();
         cache.enqueueLoadedChunks();
      }
   }

   @Override
   public void onDisable() {
      SharedBlockHighlightCache cache = SharedBlockHighlightCache.get();
      cache.removeUpdateListener(this.defenseUpdateListener);
      cache.detachBed();
      this.pausedForLobby = false;
      this.clearRenderedState();
   }

   @SubscribeEvent
   public void onEntityJoin(EntityJoinWorldEvent e) {
      if (e.entity == mc.thePlayer) {
         this.clearRenderedState();
      }
   }

   public int getScanSpeedBudget() {
      return this.isEnabled() && !this.pausedForLobby ? (int)this.scanSpeed.getInput() : 0;
   }

   @Override
   public void onUpdate() {
      if (!Utils.nullCheck()) {
         this.activeBedPairs.clear();
         this.clearDefenseState();
      } else {
         boolean pauseForLobby = this.shouldPauseForLobby();
         if (pauseForLobby != this.pausedForLobby) {
            this.setPausedForLobby(pauseForLobby);
         }

         if (pauseForLobby) {
            this.clearRenderedState();
         } else {
            SharedBlockHighlightCache cache = SharedBlockHighlightCache.get();
            double rangeSq = this.range.getInput() * this.range.getInput();
            double px = mc.thePlayer.posX;
            double py = mc.thePlayer.posY;
            double pz = mc.thePlayer.posZ;
            List<BlockPos[]> candidatePairs = this.collectActiveBedPairs(cache, px, py, pz, rangeSq);

            for (BlockPos[] pair : this.activeBedPairs) {
               if (!this.hasBedAt(pair[0])) {
                  this.startBedBreakAnimation(pair);
               }
            }

            this.activeBedPairs.clear();

            for (BlockPos[] pair : candidatePairs) {
               this.activeBedPairs.add(copyBedPair(pair));
            }

            boolean defenseToolMode = this.showDefenseTools.isToggled();
            if (this.lastDefenseToolMode != defenseToolMode) {
               this.clearDefenseState();
               this.lastDefenseToolMode = defenseToolMode;
            }

            if (!this.showDefenseLayers.isToggled()) {
               this.clearDefenseState();
            } else {
               Set<Long> activeFeet = new HashSet<>();

               for (BlockPos[] pair : candidatePairs) {
                  BlockPos foot = pair[0];
                  BlockPos head = pair[1];
                  long footKey = foot.toLong();
                  activeFeet.add(footKey);
                  BedESP.DefenseWatchRegion region = this.defenseWatchRegions.get(footKey);
                  if (region == null || !region.matches(head)) {
                     this.unregisterDefenseWatch(footKey);
                     this.registerDefenseWatch(foot, head);
                     this.dirtyDefenseBeds.add(footKey);
                  }

                  BedESP.DefenseOverlaySnapshot snapshot = this.defenseSnapshots.get(footKey);
                  if (snapshot == null || !snapshot.matches(head) || this.dirtyDefenseBeds.remove(footKey)) {
                     this.defenseSnapshots.put(footKey, this.computeDefenseSnapshot(foot, head));
                  }
               }

               for (Long footKey : new ArrayList<>(this.defenseWatchRegions.keySet())) {
                  if (!activeFeet.contains(footKey)) {
                     this.unregisterDefenseWatch(footKey);
                  }
               }

               this.dirtyDefenseBeds.retainAll(activeFeet);
            }
         }
      }
   }

   @Override
   public String getInfo() {
      if (!this.pausedForLobby && !this.shouldPauseForLobby()) {
         int n = SharedBlockHighlightCache.get().totalBedFeet();
         return n > 0 ? String.valueOf(n) : "";
      } else {
         return "";
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onRenderWorld(RenderWorldLastEvent e) {
      if (Utils.nullCheck()) {
         if (this.isEnabled() && !this.shouldPauseForLobby()) {
            if (!this.activeBedPairs.isEmpty() || !this.lastRenderedBedPairs.isEmpty() || !this.bedBreakAnimations.isEmpty()) {
               float blockHeight = this.getBlockHeight();
               double rangeSq = this.range.getInput() * this.range.getInput();
               double px = mc.thePlayer.posX;
               double py = mc.thePlayer.posY;
               double pz = mc.thePlayer.posZ;
               List<BlockPos[]> pairsToRender = new ArrayList<>();
               Set<BlockPos> addedFeet = new HashSet<>();
               Set<Long> activeFeet = new HashSet<>();
               Map<Long, Float> animatedAlphas = new HashMap<>();

               for (BlockPos[] pair : this.activeBedPairs) {
                  BlockPos foot = pair[0];
                  long footKey = foot.toLong();
                  activeFeet.add(footKey);
                  if (!this.hasBedAt(foot)) {
                     this.startBedBreakAnimation(pair);
                  } else {
                     this.bedBreakAnimations.remove(footKey);
                     AxisAlignedBB bb = bedWorldBounds(pair[0], pair[1], blockHeight);
                     if (this.isBedOrBeamVisible(pair, bb) && addedFeet.add(foot)) {
                        pairsToRender.add(copyBedPair(pair));
                     }
                  }
               }

               for (BlockPos[] prev : new ArrayList<>(this.lastRenderedBedPairs)) {
                  if (prev != null && prev.length >= 2) {
                     BlockPos foot = prev[0];
                     BlockPos head = prev[1];
                     long footKey = foot.toLong();
                     if (!activeFeet.contains(footKey)) {
                        if (!this.hasBedAt(foot)) {
                           this.startBedBreakAnimation(prev);
                        } else {
                           this.bedBreakAnimations.remove(footKey);
                           double dx = foot.getX() + 0.5 - px;
                           double dy = foot.getY() + 0.5 - py;
                           double dz = foot.getZ() + 0.5 - pz;
                           if (!(dx * dx + dy * dy + dz * dz > rangeSq)) {
                              AxisAlignedBB bb = bedWorldBounds(foot, head, blockHeight);
                              if (this.isBedOrBeamVisible(prev, bb)) {
                                 pairsToRender.add(copyBedPair(prev));
                                 addedFeet.add(foot);
                              }
                           }
                        }
                     }
                  }
               }

               long now = System.currentTimeMillis();
               Iterator<Entry<Long, BedESP.BedBreakAnimation>> animationIterator = this.bedBreakAnimations.entrySet().iterator();

               while (animationIterator.hasNext()) {
                  Entry<Long, BedESP.BedBreakAnimation> entry = animationIterator.next();
                  BedESP.BedBreakAnimation animation = entry.getValue();
                  BlockPos[] pair = animation.pair;
                  BlockPos foot = pair[0];
                  if (this.hasBedAt(foot)) {
                     animationIterator.remove();
                  } else {
                     float progress = (float)(now - animation.startedAt) / 250.0F;
                     if (progress >= 1.0F) {
                        animationIterator.remove();
                     } else {
                        float alpha = 0.95F * (1.0F - progress);
                        double dx = foot.getX() + 0.5 - px;
                        double dy = foot.getY() + 0.5 - py;
                        double dz = foot.getZ() + 0.5 - pz;
                        if (!(dx * dx + dy * dy + dz * dz > rangeSq)) {
                           AxisAlignedBB bb = bedWorldBounds(pair[0], pair[1], blockHeight);
                           if (this.isBedOrBeamVisible(pair, bb) && addedFeet.add(foot)) {
                              pairsToRender.add(copyBedPair(pair));
                              animatedAlphas.put(entry.getKey(), alpha);
                           }
                        }
                     }
                  }
               }

               for (BlockPos[] pair : pairsToRender) {
                  long footKey = pair[0].toLong();
                  Float animatedAlpha = animatedAlphas.get(footKey);
                  this.renderBed(pair, blockHeight, animatedAlpha);
                  if (this.showDefenseLayers.isToggled()) {
                     BedESP.BedBreakAnimation animation = this.bedBreakAnimations.get(footKey);
                     if (animation != null || this.isLiveBedPair(pair)) {
                        BedESP.DefenseOverlaySnapshot snapshot = animation == null ? this.defenseSnapshots.get(footKey) : animation.defenseSnapshot;
                        this.renderDefenseOverlay(pair, blockHeight, snapshot, animatedAlpha);
                     }
                  }
               }

               this.lastRenderedBedPairs.clear();

               for (BlockPos[] pair : pairsToRender) {
                  this.lastRenderedBedPairs.add(copyBedPair(pair));
               }
            }
         }
      }
   }

   private boolean shouldPauseForLobby() {
      return this.disableInLobby != null && this.disableInLobby.isToggled() && Utils.nullCheck() && Utils.isLobby();
   }

   private void setPausedForLobby(boolean paused) {
      this.pausedForLobby = paused;
      SharedBlockHighlightCache cache = SharedBlockHighlightCache.get();
      if (paused) {
         cache.detachBed();
         this.clearRenderedState();
      } else {
         cache.attachBed();
         cache.enqueueLoadedChunks();
      }
   }

   private void clearRenderedState() {
      this.activeBedPairs.clear();
      this.lastRenderedBedPairs.clear();
      this.bedBreakAnimations.clear();
      this.lastDefenseToolMode = false;
      this.clearDefenseState();
   }

   private void startBedBreakAnimation(BlockPos[] pair) {
      long footKey = pair[0].toLong();
      if (!this.bedBreakAnimations.containsKey(footKey)) {
         this.bedBreakAnimations.put(footKey, new BedESP.BedBreakAnimation(copyBedPair(pair), System.currentTimeMillis(), this.defenseSnapshots.get(footKey)));
      }
   }

   private static BlockPos[] copyBedPair(BlockPos[] pair) {
      return new BlockPos[]{new BlockPos(pair[0]), new BlockPos(pair[1])};
   }

   private List<BlockPos[]> collectActiveBedPairs(SharedBlockHighlightCache cache, double px, double py, double pz, double rangeSq) {
      List<BlockPos[]> candidatePairs = new ArrayList<>();

      for (Entry<Long, Set<BlockPos>> chunk : cache.entriesBedFeet()) {
         for (BlockPos foot : chunk.getValue()) {
            double dx = foot.getX() + 0.5 - px;
            double dy = foot.getY() + 0.5 - py;
            double dz = foot.getZ() + 0.5 - pz;
            if (!(dx * dx + dy * dy + dz * dz > rangeSq)) {
               BlockPos[] pair = this.footAndHead(foot);
               if (pair != null && this.stillHasRenderableBed(pair)) {
                  candidatePairs.add(copyBedPair(pair));
               }
            }
         }
      }

      if (this.firstBed.isToggled() && candidatePairs.size() > 1) {
         BlockPos[] nearest = null;
         double nearestDistanceSq = Double.MAX_VALUE;

         for (BlockPos[] pair : candidatePairs) {
            double dx = pair[0].getX() + 0.5 - px;
            double dy = pair[0].getY() + 0.5 - py;
            double dz = pair[0].getZ() + 0.5 - pz;
            double distanceSq = dx * dx + dy * dy + dz * dz;
            if (distanceSq < nearestDistanceSq) {
               nearestDistanceSq = distanceSq;
               nearest = pair;
            }
         }

         candidatePairs.clear();
         if (nearest != null) {
            candidatePairs.add(nearest);
         }

         return candidatePairs;
      } else {
         return candidatePairs;
      }
   }

   private static boolean isBedFoot(IBlockState st) {
      return st != null && st.getBlock() instanceof BlockBed && st.getValue(BlockBed.PART) == EnumPartType.FOOT;
   }

   private boolean stillHasRenderableBed(BlockPos[] pair) {
      if (pair != null && pair.length >= 2 && mc.theWorld != null) {
         IBlockState a = mc.theWorld.getBlockState(pair[0]);
         IBlockState b = mc.theWorld.getBlockState(pair[1]);
         return a != null && a.getBlock() instanceof BlockBed || b != null && b.getBlock() instanceof BlockBed;
      } else {
         return false;
      }
   }

   private boolean hasBedAt(BlockPos pos) {
      return mc.theWorld != null && mc.theWorld.getBlockState(pos).getBlock() instanceof BlockBed;
   }

   private boolean isLiveBedPair(BlockPos[] pair) {
      if (pair != null && pair.length >= 2 && mc.theWorld != null) {
         IBlockState footState = mc.theWorld.getBlockState(pair[0]);
         IBlockState headState = mc.theWorld.getBlockState(pair[1]);
         return isBedFoot(footState) && headState != null && headState.getBlock() instanceof BlockBed;
      } else {
         return false;
      }
   }

   private static AxisAlignedBB bedWorldBounds(BlockPos foot, BlockPos head, float height) {
      int fx = foot.getX();
      int fy = foot.getY();
      int fz = foot.getZ();
      double h = fy + height;
      if (foot.getX() != head.getX()) {
         return foot.getX() > head.getX() ? new AxisAlignedBB(fx - 1.0, fy, fz, fx + 1.0, h, fz + 1.0) : new AxisAlignedBB(fx, fy, fz, fx + 2.0, h, fz + 1.0);
      } else {
         return foot.getZ() > head.getZ() ? new AxisAlignedBB(fx, fy, fz - 1.0, fx + 1.0, h, fz + 1.0) : new AxisAlignedBB(fx, fy, fz, fx + 1.0, h, fz + 2.0);
      }
   }

   private BlockPos[] footAndHead(BlockPos foot) {
      IBlockState st = mc.theWorld.getBlockState(foot);
      if (!(st.getBlock() instanceof BlockBed)) {
         return null;
      }

      EnumFacing facing = st.getValue(BlockBed.FACING);
      return new BlockPos[]{foot, foot.offset(facing)};
   }

   private boolean isOwnBed(BlockPos[] blocks) {
      return ModuleManager.bedwars != null && ModuleManager.bedwars.isOwnBed(blocks);
   }

   private AxisAlignedBB beamWorldBounds(BlockPos[] blocks) {
      double x = (blocks[0].getX() + blocks[1].getX()) * 0.5 + 0.5;
      double z = (blocks[0].getZ() + blocks[1].getZ()) * 0.5 + 0.5;
      double y = blocks[0].getY();
      return new AxisAlignedBB(x - 0.1, y, z - 0.1, x + 0.1, y + 75.0, z + 0.1);
   }

   private boolean isBedOrBeamVisible(BlockPos[] blocks, AxisAlignedBB bedBounds) {
      return RenderUtils.isInViewFrustum(bedBounds)
         || this.drawBeam.isToggled() && !this.isOwnBed(blocks) && RenderUtils.isInViewFrustum(this.beamWorldBounds(blocks));
   }

   private void renderBedBeam(BlockPos[] blocks, Float animatedAlpha) {
      if (this.drawBeam.isToggled() && !this.isOwnBed(blocks) && RenderUtils.isInViewFrustum(this.beamWorldBounds(blocks))) {
         double x = (blocks[0].getX() + blocks[1].getX()) * 0.5;
         double z = (blocks[0].getZ() + blocks[1].getZ()) * 0.5;
         float alpha = (animatedAlpha == null ? 1.0F : animatedAlpha) * 0.3F;
         RenderUtils.drawBeam(x, blocks[0].getY(), z, 75.0, 0.1, Theme.getGradient(Theme.Frost.ordinal(), 0.0), alpha);
      }
   }

   private void renderBed(BlockPos[] blocks, float height, Float animatedAlpha) {
      this.renderBedBeam(blocks, animatedAlpha);
      if (RenderUtils.isInViewFrustum(bedWorldBounds(blocks[0], blocks[1], height))) {
         List<BlockPos> exposedBlocks = this.getExposedBlocks(blocks);
         List<AxisAlignedBB> mergedExposedBounds = this.mergeExposedBounds(exposedBlocks);
         int exposedCount = exposedBlocks.size();
         int exposedLimit = (int)this.renderExposedBlocks.getInput();
         boolean exposedRenderingEnabled = exposedLimit != -1;
         boolean renderExposedOverlays = exposedRenderingEnabled && exposedCount > 0 && exposedCount <= exposedLimit;
         boolean fullyExposed = this.isFullyExposed(blocks);
         boolean renderExposedOutline = this.showExposedOutline.isToggled()
            && exposedCount > 0
            && (!this.disableFullyExposed.isToggled() || !fullyExposed)
            && (!exposedRenderingEnabled || exposedCount > exposedLimit);
         double x = blocks[0].getX() - mc.getRenderManager().viewerPosX;
         double y = blocks[0].getY() - mc.getRenderManager().viewerPosY;
         double z = blocks[0].getZ() - mc.getRenderManager().viewerPosZ;
         GL11.glBlendFunc(770, 771);
         GL11.glEnable(3042);
         GL11.glLineWidth(2.0F);
         GL11.glDisable(3553);
         GL11.glDisable(2929);
         GL11.glDepthMask(false);
         int col = this.getCurrentColor();
         float drawA = animatedAlpha == null ? (col >> 24 & 0xFF) / 255.0F : animatedAlpha;
         float r = (col >> 16 & 0xFF) / 255.0F;
         float g = (col >> 8 & 0xFF) / 255.0F;
         float b = (col & 0xFF) / 255.0F;
         GL11.glColor4d(r, g, b, drawA);
         AxisAlignedBB axisAlignedBB;
         if (blocks[0].getX() != blocks[1].getX()) {
            if (blocks[0].getX() > blocks[1].getX()) {
               axisAlignedBB = new AxisAlignedBB(x - 1.0, y, z, x + 1.0, y + height, z + 1.0);
            } else {
               axisAlignedBB = new AxisAlignedBB(x, y, z, x + 2.0, y + height, z + 1.0);
            }
         } else if (blocks[0].getZ() > blocks[1].getZ()) {
            axisAlignedBB = new AxisAlignedBB(x, y, z - 1.0, x + 1.0, y + height, z + 1.0);
         } else {
            axisAlignedBB = new AxisAlignedBB(x, y, z, x + 1.0, y + height, z + 2.0);
         }

         RenderUtils.drawBoundingBox(axisAlignedBB, r, g, b, drawA);
         if (renderExposedOverlays) {
            this.renderExposedBlockOverlays(mergedExposedBounds);
         }

         if (renderExposedOutline) {
            int outlineColor = this.exposedOutlineColor.getColor();
            float outlineA = (outlineColor >> 24 & 0xFF) / 255.0F;
            float outlineR = (outlineColor >> 16 & 0xFF) / 255.0F;
            float outlineG = (outlineColor >> 8 & 0xFF) / 255.0F;
            float outlineB = (outlineColor & 0xFF) / 255.0F;
            GL11.glLineWidth(3.0F);
            GL11.glColor4f(outlineR, outlineG, outlineB, outlineA);
            RenderGlobal.drawSelectionBoundingBox(axisAlignedBB);
            GL11.glLineWidth(2.0F);
         }

         GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
         GL11.glEnable(3553);
         GL11.glEnable(2929);
         GL11.glDepthMask(true);
         GL11.glDisable(3042);
      }
   }

   private List<AxisAlignedBB> mergeExposedBounds(List<BlockPos> exposedBlocks) {
      List<AxisAlignedBB> bounds = new ArrayList<>();

      for (BlockPos pos : exposedBlocks) {
         bounds.add(new AxisAlignedBB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1.0, pos.getY() + 1.0, pos.getZ() + 1.0));
      }

      boolean merged;
      label32:
      do {
         merged = false;

         for (int i = 0; i < bounds.size(); i++) {
            for (int j = i + 1; j < bounds.size(); j++) {
               AxisAlignedBB combined = this.mergeAdjacentBounds(bounds.get(i), bounds.get(j));
               if (combined != null) {
                  bounds.set(i, combined);
                  bounds.remove(j);
                  merged = true;
                  continue label32;
               }
            }
         }
      } while (merged);

      return bounds;
   }

   private AxisAlignedBB mergeAdjacentBounds(AxisAlignedBB first, AxisAlignedBB second) {
      boolean sameX = first.minX == second.minX && first.maxX == second.maxX;
      boolean sameY = first.minY == second.minY && first.maxY == second.maxY;
      boolean sameZ = first.minZ == second.minZ && first.maxZ == second.maxZ;
      if (!sameY || !sameZ || first.maxX != second.minX && second.maxX != first.minX) {
         if (!sameX || !sameZ || first.maxY != second.minY && second.maxY != first.minY) {
            return !sameX || !sameY || first.maxZ != second.minZ && second.maxZ != first.minZ
               ? null
               : new AxisAlignedBB(first.minX, first.minY, Math.min(first.minZ, second.minZ), first.maxX, first.maxY, Math.max(first.maxZ, second.maxZ));
         } else {
            return new AxisAlignedBB(first.minX, Math.min(first.minY, second.minY), first.minZ, first.maxX, Math.max(first.maxY, second.maxY), first.maxZ);
         }
      } else {
         return new AxisAlignedBB(Math.min(first.minX, second.minX), first.minY, first.minZ, Math.max(first.maxX, second.maxX), first.maxY, first.maxZ);
      }
   }

   private void renderExposedBlockOverlays(List<AxisAlignedBB> exposedBounds) {
      if (!exposedBounds.isEmpty()) {
         int overlayColor = this.exposedColor.getColor();
         float overlayA = (overlayColor >> 24 & 0xFF) / 255.0F;
         float overlayR = (overlayColor >> 16 & 0xFF) / 255.0F;
         float overlayG = (overlayColor >> 8 & 0xFF) / 255.0F;
         float overlayB = (overlayColor & 0xFF) / 255.0F;
         RenderManager renderManager = mc.getRenderManager();
         GL11.glColor4f(overlayR, overlayG, overlayB, overlayA);

         for (AxisAlignedBB bounds : exposedBounds) {
            AxisAlignedBB renderedBounds = bounds.offset(-renderManager.viewerPosX, -renderManager.viewerPosY, -renderManager.viewerPosZ);
            RenderUtils.drawBoundingBox(renderedBounds, overlayR, overlayG, overlayB, overlayA);
         }
      }
   }

   private List<BlockPos> getExposedBlocks(BlockPos[] pair) {
      if (pair != null && pair.length >= 2 && mc.theWorld != null) {
         Set<BlockPos> exposedBlocks = new HashSet<>();

         for (BlockPos bedPart : pair) {
            IBlockState bedState = mc.theWorld.getBlockState(bedPart);
            if (bedState != null && bedState.getBlock() instanceof BlockBed) {
               for (EnumFacing side : EnumFacing.values()) {
                  BlockPos neighbor = bedPart.offset(side);
                  if (!neighbor.equals(pair[0]) && !neighbor.equals(pair[1])) {
                     Block neighborBlock = mc.theWorld.getBlockState(neighbor).getBlock();
                     if (neighborBlock == Blocks.air) {
                        exposedBlocks.add(neighbor);
                     }
                  }
               }
            }
         }

         return new ArrayList<>(exposedBlocks);
      } else {
         return Collections.emptyList();
      }
   }

   private boolean isFullyExposed(BlockPos[] pair) {
      if (pair != null && pair.length >= 2 && mc.theWorld != null) {
         boolean hasBedPart = false;

         for (BlockPos bedPart : pair) {
            IBlockState state = mc.theWorld.getBlockState(bedPart);
            Block block = state.getBlock();
            if (block instanceof BlockBed) {
               hasBedPart = true;
            } else if (block != Blocks.air) {
               return false;
            }

            for (EnumFacing side : EnumFacing.values()) {
               if (side != EnumFacing.DOWN) {
                  BlockPos neighbor = bedPart.offset(side);
                  if (!neighbor.equals(pair[0]) && !neighbor.equals(pair[1]) && mc.theWorld.getBlockState(neighbor).getBlock() != Blocks.air) {
                     return false;
                  }
               }
            }
         }

         return hasBedPart;
      } else {
         return false;
      }
   }

   private void renderDefenseOverlay(BlockPos[] blocks, float blockHeight, BedESP.DefenseOverlaySnapshot snapshot, Float animatedAlpha) {
      if (snapshot != null && snapshot.matches(blocks[1]) && !snapshot.entries.isEmpty()) {
         RenderManager renderManager = mc.getRenderManager();
         FontRenderer fontRenderer = mc.fontRendererObj;
         if (renderManager != null && fontRenderer != null) {
            AxisAlignedBB bedBounds = bedWorldBounds(blocks[0], blocks[1], blockHeight);
            double x = (bedBounds.minX + bedBounds.maxX) * 0.5 - renderManager.viewerPosX;
            double y = bedBounds.maxY + this.defenseHeight.getInput() - renderManager.viewerPosY;
            double z = (bedBounds.minZ + bedBounds.maxZ) * 0.5 - renderManager.viewerPosZ;
            float renderScale = this.computeDefenseBaseScaleValue();
            if (this.defenseAutoScale.isToggled()) {
               float distance = (float)Math.sqrt(x * x + y * y + z * z);
               renderScale = this.computeDefenseScaleValue(distance);
            }

            if (animatedAlpha != null) {
               double t = animatedAlpha / 0.95F;
               double scaleMultiplier = t <= 0.55 ? 1.3 * Math.exp(-5.0 * (1.0 - t)) : 1.3 * (1.0 + 0.3 * Math.sin((t - 0.55) * Math.PI / 0.3));
               renderScale *= (float)scaleMultiplier;
            }

            List<BedESP.DefenseOverlayEntry> stacks = snapshot.entries;
            int contentWidth = stacks.size() * 18 - 2;
            int left = -contentWidth / 2;
            int iconY = -8;
            int backgroundLeft = left - 3;
            int backgroundTop = iconY - 3;
            int backgroundRight = left + contentWidth + 3;
            int backgroundBottom = iconY + 16 + 3;
            GlStateManager.pushMatrix();

            try {
               GlStateManager.translate((float)x, (float)y, (float)z);
               GlStateManager.rotate(-renderManager.playerViewY, 0.0F, 1.0F, 0.0F);
               GlStateManager.rotate(renderManager.playerViewX, 1.0F, 0.0F, 0.0F);
               GlStateManager.scale(-renderScale, -renderScale, renderScale);
               GlStateManager.disableLighting();
               GlStateManager.depthMask(false);
               GlStateManager.disableDepth();
               GlStateManager.enableBlend();
               GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
               this.renderDefenseBackground(backgroundLeft, backgroundTop, backgroundRight, backgroundBottom);
               this.applyDefenseOverlayTextState();

               for (int i = 0; i < stacks.size(); i++) {
                  BedESP.DefenseOverlayEntry stackData = stacks.get(i);
                  int iconX = left + i * 18;
                  this.renderDefenseEntry(stackData, iconX, iconY);
                  this.applyDefenseOverlayTextState();
                  if (!this.showDefenseTools.isToggled() && this.showDefenseCounts.isToggled() && stackData.count > 1) {
                     String countText = String.valueOf(stackData.getCount());
                     fontRenderer.drawStringWithShadow(countText, iconX + 17 - fontRenderer.getStringWidth(countText), iconY + 9, 16777215);
                     this.applyDefenseOverlayTextState();
                  }
               }
            } finally {
               GlStateManager.enableDepth();
               GlStateManager.depthMask(true);
               GlStateManager.disableLighting();
               GlStateManager.disableRescaleNormal();
               GlStateManager.disableBlend();
               GlStateManager.enableAlpha();
               GlStateManager.enableTexture2D();
               GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
               GL11.glTexEnvi(8960, 8704, 8448);
               GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
               GlStateManager.popMatrix();
            }
         }
      }
   }

   private void renderDefenseEntry(BedESP.DefenseOverlayEntry entry, int iconX, int iconY) {
      if (entry != null) {
         if (entry.hasItemStack()) {
            RenderUtils.renderItemAndEffectIntoGui3D(entry.renderStack, iconX, iconY);
         } else {
            if (entry.hasBlockSprite()) {
               this.renderDefenseBlockSprite(entry.blockSprite, iconX, iconY);
            }
         }
      }
   }

   private void renderDefenseBlockSprite(TextureAtlasSprite sprite, int iconX, int iconY) {
      if (sprite != null) {
         mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
         GlStateManager.enableTexture2D();
         GlStateManager.enableBlend();
         GlStateManager.enableAlpha();
         GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
         Tessellator tessellator = Tessellator.getInstance();
         WorldRenderer worldRenderer = tessellator.getWorldRenderer();
         worldRenderer.begin(7, DefaultVertexFormats.POSITION_TEX);
         worldRenderer.pos(iconX, iconY + 16, 0.0).tex(sprite.getMinU(), sprite.getMaxV()).endVertex();
         worldRenderer.pos(iconX + 16, iconY + 16, 0.0).tex(sprite.getMaxU(), sprite.getMaxV()).endVertex();
         worldRenderer.pos(iconX + 16, iconY, 0.0).tex(sprite.getMaxU(), sprite.getMinV()).endVertex();
         worldRenderer.pos(iconX, iconY, 0.0).tex(sprite.getMinU(), sprite.getMinV()).endVertex();
         tessellator.draw();
      }
   }

   private void renderDefenseBackground(int left, int top, int right, int bottom) {
      RenderUtils.drawRoundedGradientOutlinedRectangle(left, top, right, bottom, 8.0F, 1929379840, -1778384896, -1778384896);
   }

   private void applyDefenseOverlayTextState() {
      GlStateManager.disableLighting();
      GlStateManager.disableDepth();
      GlStateManager.depthMask(false);
      GlStateManager.enableTexture2D();
      GlStateManager.enableAlpha();
      GlStateManager.alphaFunc(516, 0.1F);
      GlStateManager.enableBlend();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      GL11.glTexEnvi(8960, 8704, 8448);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
   }

   private BedESP.DefenseOverlaySnapshot computeDefenseSnapshot(BlockPos foot, BlockPos head) {
      BedESP.LayerOffsets[] layers = this.getLayerOffsets(foot, head);
      if (layers == null) {
         return new BedESP.DefenseOverlaySnapshot(new BlockPos(head), Collections.emptyList());
      }

      Map<BedESP.DefenseBlockKey, Integer> finalCounts = new HashMap<>();
      Map<Integer, BedESP.DefenseBlockKey> resolvedBlockKeys = new HashMap<>();
      int sparseLayerCount = 0;
      MutableBlockPos mutablePos = new MutableBlockPos();

      for (BedESP.LayerOffsets layerOffsets : layers) {
         Map<BedESP.DefenseBlockKey, Integer> layerCounts = new HashMap<>();
         int layerTotalBlocks = 0;
         int layerAirBlocks = 0;

         for (BedESP.RelativeOffset offset : layerOffsets.positions) {
            mutablePos.set(foot.getX() + offset.x, foot.getY() + offset.y, foot.getZ() + offset.z);
            if (this.accumulateDefenseBlock(mutablePos, layerCounts, resolvedBlockKeys)) {
               layerAirBlocks++;
            }

            layerTotalBlocks++;
         }

         if (layerTotalBlocks != 0 && !((float)layerAirBlocks / layerTotalBlocks > 0.2F)) {
            sparseLayerCount = 0;

            for (Entry<BedESP.DefenseBlockKey, Integer> countedBlock : layerCounts.entrySet()) {
               int count = countedBlock.getValue();
               if ((float)count / layerTotalBlocks >= 0.2F) {
                  finalCounts.put(countedBlock.getKey(), finalCounts.getOrDefault(countedBlock.getKey(), 0) + count);
               }
            }
         } else if (++sparseLayerCount >= 2) {
            break;
         }
      }

      List<BedESP.DefenseOverlayEntry> entries;
      if (this.showDefenseTools.isToggled()) {
         Set<BedESP.ToolOverlayType> toolTypes = new HashSet<>();

         for (BedESP.DefenseBlockKey countedBlock : finalCounts.keySet()) {
            BedESP.ToolOverlayType toolType = BedESP.ToolOverlayType.fromState(countedBlock.state);
            if (toolType != null) {
               toolTypes.add(toolType);
            }
         }

         if (toolTypes.contains(BedESP.ToolOverlayType.DIAMOND_PICKAXE)) {
            toolTypes.remove(BedESP.ToolOverlayType.IRON_PICKAXE);
         }

         entries = new ArrayList<>(toolTypes.size());

         for (BedESP.ToolOverlayType toolType : toolTypes) {
            entries.add(new BedESP.DefenseOverlayEntry(toolType.createRenderStack(), null, 1, toolType.sortName));
         }

         entries.sort((left, right) -> left.sortName.compareToIgnoreCase(right.sortName));
      } else {
         entries = new ArrayList<>();

         for (Entry<BedESP.DefenseBlockKey, Integer> countedBlock : finalCounts.entrySet()) {
            entries.add(
               new BedESP.DefenseOverlayEntry(
                  countedBlock.getKey().createRenderStack(), countedBlock.getKey().blockSprite, countedBlock.getValue(), countedBlock.getKey().sortName
               )
            );
         }

         entries.sort((left, right) -> {
            int countCompare = Integer.compare(right.count, left.count);
            return countCompare != 0 ? countCompare : left.sortName.compareToIgnoreCase(right.sortName);
         });
      }

      return new BedESP.DefenseOverlaySnapshot(new BlockPos(head), Collections.unmodifiableList(entries));
   }

   private boolean accumulateDefenseBlock(
      BlockPos pos, Map<BedESP.DefenseBlockKey, Integer> layerCounts, Map<Integer, BedESP.DefenseBlockKey> resolvedBlockKeys
   ) {
      IBlockState state = mc.theWorld.getBlockState(pos);
      if (state != null && state.getBlock() != Blocks.air) {
         IBlockState normalizedState = normalizeDefenseState(state);
         int stateId = Block.getStateId(normalizedState);
         BedESP.DefenseBlockKey key = resolvedBlockKeys.get(stateId);
         if (key == null) {
            key = BedESP.DefenseBlockKey.from(normalizedState, pos, mc.theWorld);
            resolvedBlockKeys.put(stateId, key);
         }

         layerCounts.put(key, layerCounts.getOrDefault(key, 0) + 1);
         return false;
      } else {
         return true;
      }
   }

   private BedESP.LayerOffsets[] getLayerOffsets(BlockPos foot, BlockPos head) {
      EnumFacing facing = getBedFacing(foot, head);
      return facing == null ? null : DEFENSE_OFFSETS.get(facing);
   }

   private static EnumMap<EnumFacing, BedESP.LayerOffsets[]> buildLayerOffsetsByFacing() {
      EnumMap<EnumFacing, BedESP.LayerOffsets[]> offsets = new EnumMap<>(EnumFacing.class);
      offsets.put(EnumFacing.EAST, buildLayerOffsets(EnumFacing.EAST));
      offsets.put(EnumFacing.WEST, buildLayerOffsets(EnumFacing.WEST));
      offsets.put(EnumFacing.SOUTH, buildLayerOffsets(EnumFacing.SOUTH));
      offsets.put(EnumFacing.NORTH, buildLayerOffsets(EnumFacing.NORTH));
      return offsets;
   }

   private static BedESP.LayerOffsets[] buildLayerOffsets(EnumFacing canonicalFacing) {
      BlockPos foot = BlockPos.ORIGIN;
      BlockPos head = foot.offset(canonicalFacing);
      boolean facingZ = canonicalFacing.getAxis() == Axis.Z;
      BlockPos firstBedPart = facingZ ? (head.getZ() > foot.getZ() ? head : foot) : (head.getX() > foot.getX() ? head : foot);
      BlockPos secondBedPart = firstBedPart.equals(foot) ? head : foot;
      BlockPos[] bedParts = new BlockPos[]{firstBedPart, secondBedPart};
      BedESP.LayerOffsets[] layers = new BedESP.LayerOffsets[5];
      Set<Long> seenAcrossLayers = new HashSet<>();

      for (int layer = 1; layer <= 5; layer++) {
         List<BedESP.RelativeOffset> offsets = new ArrayList<>();

         for (int bedIndex = 0; bedIndex < bedParts.length; bedIndex++) {
            BlockPos bed = bedParts[bedIndex];
            int outwardOffset = bedIndex == 0 ? layer : -layer;
            int startX = facingZ ? bed.getX() : bed.getX() + outwardOffset;
            int startZ = facingZ ? bed.getZ() + outwardOffset : bed.getZ();

            for (int advance = 0; advance <= layer; advance++) {
               int yOffset = 0;

               for (int breadth = advance; breadth >= 0; breadth--) {
                  int firstY = bed.getY() + yOffset;
                  int secondY = firstY;
                  int firstX;
                  int firstZ;
                  int secondX;
                  int secondZ;
                  if (facingZ) {
                     int z = startZ - (bedIndex == 0 ? advance : -advance);
                     firstX = startX - breadth;
                     firstZ = z;
                     secondX = startX + breadth;
                     secondZ = z;
                  } else {
                     int x = startX - (bedIndex == 0 ? advance : -advance);
                     firstX = x;
                     firstZ = startZ - breadth;
                     secondX = x;
                     secondZ = startZ + breadth;
                  }

                  addOffset(offsets, seenAcrossLayers, firstX, firstY, firstZ);
                  addOffset(offsets, seenAcrossLayers, secondX, secondY, secondZ);
                  if (breadth > 0) {
                     yOffset++;
                  }
               }
            }
         }

         layers[layer - 1] = new BedESP.LayerOffsets(Collections.unmodifiableList(offsets));
      }

      return layers;
   }

   private static void addOffset(List<BedESP.RelativeOffset> offsets, Set<Long> seen, int x, int y, int z) {
      long key = new BlockPos(x, y, z).toLong();
      if (seen.add(key)) {
         offsets.add(new BedESP.RelativeOffset(x, y, z));
      }
   }

   private static EnumFacing getBedFacing(BlockPos foot, BlockPos head) {
      int dx = head.getX() - foot.getX();
      int dz = head.getZ() - foot.getZ();

      for (EnumFacing facing : EnumFacing.HORIZONTALS) {
         if (facing.getFrontOffsetX() == dx && facing.getFrontOffsetZ() == dz) {
            return facing;
         }
      }

      return null;
   }

   private void clearDefenseState() {
      this.defenseSnapshots.clear();
      this.defenseWatchRegions.clear();
      this.watchedBedsByDefensePos.clear();
      this.watchedBedsByChunk.clear();
      this.dirtyDefenseBeds.clear();
   }

   private void markBedsDirtyForDefensePos(BlockPos pos) {
      if (pos != null) {
         Set<Long> feet = this.watchedBedsByDefensePos.get(pos.toLong());
         if (feet != null) {
            this.dirtyDefenseBeds.addAll(feet);
         }
      }
   }

   private void markBedsDirtyForChunk(int chunkX, int chunkZ) {
      Set<Long> feet = this.watchedBedsByChunk.get(chunkKey(chunkX, chunkZ));
      if (feet != null) {
         this.dirtyDefenseBeds.addAll(feet);
      }
   }

   private void registerDefenseWatch(BlockPos foot, BlockPos head) {
      BedESP.LayerOffsets[] layers = this.getLayerOffsets(foot, head);
      long footKey = foot.toLong();
      if (layers == null) {
         this.defenseWatchRegions.put(footKey, new BedESP.DefenseWatchRegion(head.toLong(), Collections.emptySet(), Collections.emptySet()));
      } else {
         Set<Long> watchedPositions = new HashSet<>();
         Set<Long> watchedChunks = new HashSet<>();

         for (BedESP.LayerOffsets layer : layers) {
            for (BedESP.RelativeOffset offset : layer.positions) {
               BlockPos watchedPos = new BlockPos(foot.getX() + offset.x, foot.getY() + offset.y, foot.getZ() + offset.z);
               long posKey = watchedPos.toLong();
               if (watchedPositions.add(posKey)) {
                  this.watchedBedsByDefensePos.computeIfAbsent(posKey, ignored -> new HashSet<>()).add(footKey);
                  watchedChunks.add(chunkKey(watchedPos.getX() >> 4, watchedPos.getZ() >> 4));
               }
            }
         }

         for (Long chunkKey : watchedChunks) {
            this.watchedBedsByChunk.computeIfAbsent(chunkKey, ignored -> new HashSet<>()).add(footKey);
         }

         this.defenseWatchRegions
            .put(
               footKey, new BedESP.DefenseWatchRegion(head.toLong(), Collections.unmodifiableSet(watchedPositions), Collections.unmodifiableSet(watchedChunks))
            );
      }
   }

   private void unregisterDefenseWatch(long footKey) {
      BedESP.DefenseWatchRegion region = this.defenseWatchRegions.remove(footKey);
      this.defenseSnapshots.remove(footKey);
      this.dirtyDefenseBeds.remove(footKey);
      if (region != null) {
         for (Long posKey : region.watchedPositions) {
            Set<Long> feet = this.watchedBedsByDefensePos.get(posKey);
            if (feet != null) {
               feet.remove(footKey);
               if (feet.isEmpty()) {
                  this.watchedBedsByDefensePos.remove(posKey);
               }
            }
         }

         for (Long chunkKey : region.watchedChunks) {
            Set<Long> feet = this.watchedBedsByChunk.get(chunkKey);
            if (feet != null) {
               feet.remove(footKey);
               if (feet.isEmpty()) {
                  this.watchedBedsByChunk.remove(chunkKey);
               }
            }
         }
      }
   }

   private static long chunkKey(int chunkX, int chunkZ) {
      return (long)chunkX << 32 | chunkZ & 4294967295L;
   }

   private float getBlockHeight() {
      return this.renderFullBlock.isToggled() ? 1.0F : 0.5625F;
   }

   private float computeDefenseBaseScaleValue() {
      return (float)this.defenseScale.getInput() * 0.02F;
   }

   private float computeDefenseScaleValue(float distance) {
      float baseScale = this.computeDefenseBaseScaleValue();
      float effectiveDistance = Math.max(1.0F, distance);
      float scaledValue = baseScale * (effectiveDistance / 8.0F);
      return Math.max(baseScale, scaledValue);
   }

   private static ItemStack resolveBlockItemStack(IBlockState state, BlockPos pos, World world) {
      Block block = state.getBlock();

      try {
         Item item = block.getItem(world, pos);
         if (item == null) {
            return null;
         }

         int meta = item.getHasSubtypes() ? block.getDamageValue(world, pos) : 0;
         return new ItemStack(item, 1, meta);
      } catch (Exception ignored) {
         return null;
      }
   }

   private static TextureAtlasSprite resolveBlockSprite(IBlockState state) {
      if (mc != null && mc.getBlockRendererDispatcher() != null && mc.getBlockRendererDispatcher().getBlockModelShapes() != null) {
         TextureAtlasSprite sprite = mc.getBlockRendererDispatcher().getBlockModelShapes().getTexture(state);
         return sprite == null ? null : sprite;
      } else {
         return null;
      }
   }

   private static IBlockState normalizeDefenseState(IBlockState state) {
      if (state == null) {
         return null;
      } else {
         Block block = state.getBlock();
         if (block == Blocks.water || block == Blocks.flowing_water) {
            return Blocks.water.getDefaultState();
         } else if (block == Blocks.lava || block == Blocks.flowing_lava) {
            return Blocks.lava.getDefaultState();
         } else {
            return block == Blocks.fire ? Blocks.fire.getDefaultState() : state;
         }
      }
   }

   private static String getFallbackStateName(IBlockState state) {
      String localizedName = state.getBlock().getLocalizedName();
      if (localizedName != null && !localizedName.isEmpty()) {
         return localizedName;
      } else {
         Object registryName = Block.blockRegistry.getNameForObject(state.getBlock());
         if (registryName != null) {
            int meta = state.getBlock().getMetaFromState(state);
            return meta != 0 ? registryName + ":" + meta : registryName.toString();
         } else {
            return "unknown";
         }
      }
   }

   private static ItemStack fallbackRenderStack(Block block) {
      if (block == Blocks.bed) {
         return new ItemStack(Items.bed);
      }

      try {
         Item item = Item.getItemFromBlock(block);
         if (item != null) {
            int meta = block.getMetaFromState(block.getDefaultState());
            return new ItemStack(item, 1, meta);
         }
      } catch (Exception exception) {
      }

      return new ItemStack(Blocks.barrier);
   }

   public int getCurrentColor() {
      int mode = this.colorMode == null ? 0 : (int)this.colorMode.getInput();
      switch (mode) {
         case 0:
            return this.color.getColor();
         case 1:
            double pct = Math.sin(System.currentTimeMillis() * this.gradientSpeed.getInput() / 1000.0) * 0.5 + 0.5;
            Color firstColor = new Color(this.color.getRed(), this.color.getGreen(), this.color.getBlue(), this.color.getAlpha());
            Color secondColor = new Color(this.color2.getRed(), this.color2.getGreen(), this.color2.getBlue(), this.color2.getAlpha());
            Color blended = Theme.convert(firstColor, secondColor, pct);
            int alpha = (int)(this.color.getAlpha() * pct + this.color2.getAlpha() * (1.0 - pct));
            return Utils.mergeAlpha(blended.getRGB(), alpha);
         case 2:
            return Utils.mergeAlpha(Utils.getChroma(2L, 0L), this.color.getAlpha());
         case 3:
            return Utils.mergeAlpha(Theme.getGradient(Theme.DEFAULT_THEME_INDEX, 0.0), 64);
         default:
            return this.color.getColor();
      }
   }

   private static final class BedBreakAnimation {
      private final BlockPos[] pair;
      private final long startedAt;
      private final BedESP.DefenseOverlaySnapshot defenseSnapshot;

      BedBreakAnimation(BlockPos[] pair, long startedAt, BedESP.DefenseOverlaySnapshot defenseSnapshot) {
         this.pair = pair;
         this.startedAt = startedAt;
         this.defenseSnapshot = defenseSnapshot;
      }
   }

   private static final class DefenseBlockKey {
      private final IBlockState state;
      private final String identityKey;
      private final String sortName;
      private final int hashCode;
      private final ItemStack renderStack;
      private final TextureAtlasSprite blockSprite;

      private DefenseBlockKey(IBlockState state, String identityKey, String sortName, ItemStack renderStack, TextureAtlasSprite blockSprite) {
         this.state = state;
         this.identityKey = identityKey;
         this.sortName = sortName;
         this.renderStack = renderStack;
         this.blockSprite = blockSprite;
         this.hashCode = identityKey.hashCode();
      }

      private static BedESP.DefenseBlockKey from(IBlockState state, BlockPos pos, World world) {
         String fallbackName = BedESP.getFallbackStateName(state);
         ItemStack stack = BedESP.resolveBlockItemStack(state, pos, world);
         String identityKey = resolveIdentityKey(state, stack);
         TextureAtlasSprite sprite = null;
         if (stack == null || stack.getItem() == null) {
            sprite = BedESP.resolveBlockSprite(state);
            if (sprite == null) {
               stack = BedESP.fallbackRenderStack(state.getBlock());
            } else {
               stack = null;
            }
         }

         String sortName = stack != null && stack.getItem() != null ? getSafeDisplayName(stack, fallbackName) : fallbackName;
         return new BedESP.DefenseBlockKey(state, identityKey, sortName, stack, sprite);
      }

      private ItemStack createRenderStack() {
         return this.renderStack == null ? null : this.renderStack.copy();
      }

      private static String resolveIdentityKey(IBlockState state, ItemStack stack) {
         if (stack != null && stack.getItem() != null) {
            return Item.getIdFromItem(stack.getItem()) + ":" + stack.getMetadata();
         }

         Object registryName = Block.blockRegistry.getNameForObject(state.getBlock());
         return registryName != null ? registryName.toString() : Integer.toString(Block.getIdFromBlock(state.getBlock()));
      }

      private static String getSafeDisplayName(ItemStack stack, String fallback) {
         if (stack != null && stack.getItem() != null) {
            try {
               String displayName = stack.getDisplayName();
               return displayName != null && !displayName.isEmpty() ? displayName : fallback;
            } catch (Exception ignored) {
               return fallback;
            }
         } else {
            return fallback;
         }
      }

      @Override
      public boolean equals(Object obj) {
         if (this == obj) {
            return true;
         } else {
            return !(obj instanceof BedESP.DefenseBlockKey other) ? false : this.identityKey.equals(other.identityKey);
         }
      }

      @Override
      public int hashCode() {
         return this.hashCode;
      }
   }

   private static final class DefenseOverlayEntry {
      private final ItemStack renderStack;
      private final TextureAtlasSprite blockSprite;
      private final int count;
      private final String sortName;

      DefenseOverlayEntry(ItemStack renderStack, TextureAtlasSprite blockSprite, int count, String sortName) {
         this.renderStack = renderStack;
         this.blockSprite = blockSprite;
         this.count = count;
         this.sortName = sortName;
      }

      private boolean hasItemStack() {
         return this.renderStack != null && this.renderStack.getItem() != null;
      }

      private boolean hasBlockSprite() {
         return this.blockSprite != null;
      }

      private int getCount() {
         return this.count;
      }
   }

   private static final class DefenseOverlaySnapshot {
      private final long headKey;
      private final List<BedESP.DefenseOverlayEntry> entries;

      DefenseOverlaySnapshot(BlockPos head, List<BedESP.DefenseOverlayEntry> entries) {
         this.headKey = head.toLong();
         this.entries = entries;
      }

      private boolean matches(BlockPos otherHead) {
         return otherHead != null && this.headKey == otherHead.toLong();
      }
   }

   private static final class DefenseWatchRegion {
      private final long headKey;
      private final Set<Long> watchedPositions;
      private final Set<Long> watchedChunks;

      DefenseWatchRegion(long headKey, Set<Long> watchedPositions, Set<Long> watchedChunks) {
         this.headKey = headKey;
         this.watchedPositions = watchedPositions;
         this.watchedChunks = watchedChunks;
      }

      private boolean matches(BlockPos otherHead) {
         return otherHead != null && this.headKey == otherHead.toLong();
      }
   }

   private static final class LayerOffsets {
      private final List<BedESP.RelativeOffset> positions;

      LayerOffsets(List<BedESP.RelativeOffset> positions) {
         this.positions = positions;
      }
   }

   private static final class RelativeOffset {
      private final int x;
      private final int y;
      private final int z;

      RelativeOffset(int x, int y, int z) {
         this.x = x;
         this.y = y;
         this.z = z;
      }
   }

   private enum ToolOverlayType {
      DIAMOND_PICKAXE(Items.diamond_pickaxe, "Diamond Pickaxe"),
      IRON_AXE(Items.iron_axe, "Iron Axe"),
      IRON_HOE(Items.iron_hoe, "Iron Hoe"),
      IRON_PICKAXE(Items.iron_pickaxe, "Iron Pickaxe"),
      SHEARS(Items.shears, "Shears"),
      IRON_SHOVEL(Items.iron_shovel, "Iron Shovel"),
      IRON_SWORD(Items.iron_sword, "Iron Sword");

      private final Item item;
      private final String sortName;
      private final ItemStack renderStack;

      ToolOverlayType(Item item, String sortName) {
         this.item = item;
         this.sortName = sortName;
         this.renderStack = new ItemStack(item);
      }

      private ItemStack createRenderStack() {
         return this.renderStack.copy();
      }

      private static BedESP.ToolOverlayType fromState(IBlockState state) {
         if (state == null) {
            return null;
         }

         Block block = state.getBlock();
         if (block == Blocks.obsidian) {
            return DIAMOND_PICKAXE;
         }

         BedESP.ToolOverlayType bestTool = IRON_PICKAXE;
         float bestEfficiency = 1.0F;

         for (BedESP.ToolOverlayType toolType : values()) {
            if (toolType != DIAMOND_PICKAXE) {
               float efficiency = Utils.getEfficiency(toolType.renderStack, block);
               if (efficiency > bestEfficiency) {
                  bestEfficiency = efficiency;
                  bestTool = toolType;
               }
            }
         }

         return bestTool;
      }
   }
}
