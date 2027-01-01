package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.MouseEvent;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.event.PreAttackEvent;
import keystrokesmod.event.PrePlayerInteractEvent;
import keystrokesmod.event.PreSlotScrollEvent;
import keystrokesmod.event.SlotUpdateEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorEntityRenderer;
import keystrokesmod.mixin.impl.accessor.IAccessorPlayerControllerMP;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.combat.KillAura;
import keystrokesmod.module.impl.render.BlockOverlay;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.BlockUtils;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockWall;
import net.minecraft.block.BlockBed.EnumPartType;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import org.lwjgl.input.Mouse;

public class BedAura extends Module {
   private static final String[] MODES = new String[]{"Assist", "Auto"};
   private final SliderSetting mode;
   private final SliderSetting fov;
   private final SliderSetting range;
   private final SliderSetting rate;
   private final SliderSetting speed;
   private final SliderSetting breakDelay;
   private final SliderSetting breakSpeed;
   private final ButtonSetting silentAim;
   private final ButtonSetting breakBed;
   private final ButtonSetting onlyOnDamage;
   private final ButtonSetting breakNearBlock;
   private final ButtonSetting prioritizeKillAura;
   private final GroupSetting swapGroup;
   private final ButtonSetting swapToTools;
   private final ButtonSetting switchBackWhenDone;
   private final ButtonSetting overrideSwapBack;
   private final ButtonSetting renderOutline;
   private final ColorSetting outlineColor;
   private static final int MS_PER_TICK = 50;
   private static final int LEGIT_DAMAGE_WINDOW_TICKS = 20;
   private static final double LEGIT_RAY_INSET = 0.05;
   private static final double LEGIT_MIN_FACE_ALIGNMENT = 0.08;
   private static final double BED_FIND_EXTRA_BLOCKS = 1.0;
   private final List<BlockPos[]> bedPairsCache = new ArrayList<>();
   private int scanCooldown;
   private int activeMode = -1;
   private int legitDamageTicksRemaining;
   private int legitDamageCountdownTick = Integer.MIN_VALUE;
   private int previousHurtTime;
   private boolean legitDamageAssistActive;
   private BlockPos targetPos;
   private Vec3 targetHitVec;
   private EnumFacing targetSide;
   private BlockPos legitBedFoot;
   private boolean miningActive;
   private boolean controlsInput;
   private int hotbarProgrammaticDepth;
   private boolean hasSwapped;
   private int previousSlot = -1;

   public BedAura() {
      super("BedAura", Module.category.player);
      this.registerSetting(this.mode = new SliderSetting("Mode", 1, MODES));
      this.registerSetting(this.breakSpeed = new SliderSetting("Break speed", "x", 1.0, 1.0, 2.0, 0.02));
      this.registerSetting(this.breakDelay = new SliderSetting("Break delay", "ms", 250.0, 0.0, 250.0, 50.0));
      this.registerSetting(this.fov = new SliderSetting("FOV", "", 180.0, 30.0, 360.0, 1.0));
      this.registerSetting(this.range = new SliderSetting("Range", " block", 4.5, 2.0, 6.0, 0.1));
      this.registerSetting(this.rate = new SliderSetting("Rate", "ms", 250.0, 50.0, 2000.0, 50.0));
      this.registerSetting(this.speed = new SliderSetting("Aim speed", 10.0, 1.0, 30.0, 1.0));
      this.registerSetting(this.silentAim = new ButtonSetting("Silent aim", false));
      this.registerSetting(this.onlyOnDamage = new ButtonSetting("Activate on damage", false));
      this.registerSetting(this.breakBed = new ButtonSetting("Break bed", false));
      this.registerSetting(this.breakNearBlock = new ButtonSetting("Break near block", true));
      this.registerSetting(this.prioritizeKillAura = new ButtonSetting("Prioritize KillAura", false));
      this.registerSetting(this.swapGroup = new GroupSetting("Swap"));
      this.registerSetting(this.swapToTools = new ButtonSetting(this.swapGroup, "Swap to tools", true));
      this.registerSetting(this.switchBackWhenDone = new ButtonSetting(this.swapGroup, "Switch back when done", true, "Swap to previous slot"));
      this.registerSetting(this.overrideSwapBack = new ButtonSetting(this.swapGroup, "Override swap back", true));
      this.registerSetting(this.renderOutline = new ButtonSetting("Render block outline", true));
      this.registerSetting(this.outlineColor = new ColorSetting("Outline color", 255, 64, 64, 229));
   }

   @Override
   public String getInfo() {
      return MODES[(int)this.mode.getInput()];
   }

   @Override
   public void guiUpdate() {
      boolean autoMode = this.mode.getInput() == 1.0;
      this.speed.setVisible(!autoMode, this);
      this.silentAim.setVisible(!autoMode, this);
      this.breakBed.setVisible(!autoMode, this);
      this.onlyOnDamage.setVisible(!autoMode, this);
      this.breakNearBlock.setVisible(autoMode, this);
      this.swapGroup.setVisible(autoMode, this);
      this.swapToTools.setVisible(autoMode, this);
      this.switchBackWhenDone.setVisible(autoMode && this.swapToTools.isToggled(), this);
      this.overrideSwapBack.setVisible(autoMode && this.swapToTools.isToggled(), this);
      this.outlineColor.setVisible(this.renderOutline.isToggled(), this);
   }

   @Override
   public void onDisable() {
      this.resetMining();
      this.bedPairsCache.clear();
      this.scanCooldown = 0;
      this.activeMode = -1;
      this.resetLegitDamageCountdown();
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onPrePlayerInteract(PrePlayerInteractEvent e) {
      this.applyMiningKeyState();
   }

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void onMouse(MouseEvent e) {
      if (this.shouldSuppressManualMouse()) {
         if (e.button == 0 || e.button == 1) {
            e.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void onPreAttack(PreAttackEvent e) {
      if (this.shouldSuppressManualMouse()) {
         e.setCanceled(true);
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void onSlotScroll(PreSlotScrollEvent e) {
      if (this.shouldSuppressManualMouse()) {
         if (this.hasSwapped && this.overrideSwapBack.isToggled() && Utils.nullCheck()) {
            int slot = Integer.compare(e.slot, 0);
            this.previousSlot = Math.floorMod(mc.thePlayer.inventory.currentItem - slot, InventoryPlayer.getHotbarSize());
         }

         e.setCanceled(true);
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void onSlotUpdate(SlotUpdateEvent e) {
      if (this.shouldSuppressManualMouse() && this.hotbarProgrammaticDepth <= 0) {
         if (this.hasSwapped && this.overrideSwapBack.isToggled()) {
            this.previousSlot = e.slot;
         }

         e.setCanceled(true);
      }
   }

   private boolean shouldSuppressManualMouse() {
      return this.isAutoMode()
         && this.miningActive
         && this.isEnabled()
         && Utils.nullCheck()
         && mc.currentScreen == null
         && this.canMineBlocks()
         && !this.shouldYieldToAutomation();
   }

   public void applyMiningKeyState() {
      if (this.canMineBlocks() && !this.shouldYieldToAutomation()) {
         boolean shouldBreak = this.isAutoMode() || this.breakBed.isToggled() && this.isLookingAtTarget();
         if (this.miningActive && shouldBreak && this.isEnabled() && Utils.nullCheck() && mc.currentScreen == null) {
            int atk = mc.gameSettings.keyBindAttack.getKeyCode();
            this.controlsInput = true;
            if (this.isAutoMode()) {
               KeyBinding.setKeyBindState(atk, false);
               KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), false);
            }

            KeyBinding.setKeyBindState(atk, true);
         } else {
            this.restoreInput();
         }
      } else {
         if (this.miningActive) {
            this.resetMining();
         }
      }
   }

   public BlockPos getAuraTargetPos() {
      return this.miningActive && this.canMineBlocks() ? this.targetPos : null;
   }

   public boolean isActivelyMining() {
      return this.miningActive
         && (this.isAutoMode() || this.breakBed.isToggled() && this.isLookingAtTarget())
         && this.isEnabled()
         && Utils.nullCheck()
         && mc.currentScreen == null
         && this.canMineBlocks()
         && !this.shouldYieldToAutomation();
   }

   public boolean isPrioritizingKillAura() {
      return this.prioritizeKillAura.isToggled();
   }

   public boolean shouldOverrideFastMine() {
      return this.isActivelyMining();
   }

   public float getBreakSpeedMultiplier() {
      float multiplier = (float)this.breakSpeed.getInput();
      return multiplier > 1.0F ? multiplier : 1.0F;
   }

   public int getBreakDelayTicks() {
      return Math.max(0, Math.min(5, (int)(this.breakDelay.getInput() / 50.0)));
   }

   public float getAuraBreakProgress() {
      if (this.canMineBlocks() && this.miningActive && mc.playerController != null) {
         IAccessorPlayerControllerMP pc = (IAccessorPlayerControllerMP)mc.playerController;
         BlockPos currentBlock = pc.getCurrentBlock();
         return this.targetPos != null && currentBlock != null && this.targetPos.equals(currentBlock) ? pc.getCurBlockDamageMP() : 0.0F;
      } else {
         return 0.0F;
      }
   }

   public boolean shouldOverrideMouseOver() {
      return this.isEnabled()
         && this.miningActive
         && Utils.nullCheck()
         && this.canMineBlocks()
         && this.targetPos != null
         && this.targetHitVec != null
         && this.targetSide != null
         && !this.shouldYieldToAutomation();
   }

   public void modifyMouseOverFromGetMouseOver(float partialTicks) {
      if (this.shouldOverrideMouseOver()) {
         if (this.isAutoMode()) {
            if (mc.getRenderViewEntity() != null) {
               MovingObjectPosition mop = new MovingObjectPosition(this.targetHitVec, this.targetSide, this.targetPos);
               mc.objectMouseOver = mop;
               mc.pointedEntity = null;
               EntityRenderer renderer = mc.entityRenderer;
               if (renderer instanceof IAccessorEntityRenderer) {
                  ((IAccessorEntityRenderer)renderer).setPointedEntity(null);
               }
            }
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onClientRotation(ClientRotationEvent e) {
      int selectedMode = (int)this.mode.getInput();
      if (this.activeMode != selectedMode) {
         this.resetMining();
         this.bedPairsCache.clear();
         this.scanCooldown = 0;
         this.activeMode = selectedMode;
         this.resetLegitDamageCountdown();
      }

      if (!this.isEnabled() || !Utils.nullCheck() || mc.currentScreen != null || !this.canMineBlocks()) {
         this.resetMining();
      } else if (this.shouldYieldToAutomation()) {
         this.resetMining();
      } else if (e.scriptRotations) {
         this.resetMining();
      } else if (!this.isAutoMode() && !this.legitConditionsMet()) {
         this.resetMining();
      } else {
         double reach = this.range.getInput();
         double reachSq = reach * reach;
         if (--this.scanCooldown <= 0) {
            this.scanCooldown = Math.max(1, (int)Math.round(this.rate.getInput() / 50.0));
            this.rebuildBedPairsCache(reach + 1.0);
         }

         if (this.bedPairsCache.isEmpty()) {
            if (!this.isAutoMode() && this.legitDamageAssistActive) {
               this.resetLegitDamageCountdown();
            }

            this.resetMining();
         } else {
            BedAura.Choice best = this.isAutoMode() ? this.chooseBestTarget(reachSq) : this.chooseBestLegitTarget(reachSq);
            if (best == null) {
               if (!this.isAutoMode() && this.legitDamageAssistActive) {
                  this.resetLegitDamageCountdown();
               }

               this.resetMining();
            } else {
               this.targetPos = best.pos;
               this.targetHitVec = best.hitVec;
               this.targetSide = best.side;
               this.miningActive = true;
               if (!this.isAutoMode() && this.onlyOnDamage.isToggled()) {
                  this.legitDamageAssistActive = true;
               }

               if (this.isAutoMode()) {
                  this.equipBestHotbarTool(BlockUtils.getBlock(this.targetPos));
               }

               if (this.isAutoMode() || this.silentAim.isToggled()) {
                  float baseYaw = e.yaw != null ? e.yaw : RotationUtils.serverRotations[0];
                  float basePitch = e.pitch != null ? e.pitch : RotationUtils.serverRotations[1];
                  float[] targetRotations = RotationUtils.getRotationsToPoint(
                     this.targetHitVec.xCoord, this.targetHitVec.yCoord, this.targetHitVec.zCoord, baseYaw, basePitch
                  );
                  float[] r = this.isAutoMode()
                     ? targetRotations
                     : RotationUtils.smoothRotation(baseYaw, basePitch, targetRotations[0], targetRotations[1], (int)this.speed.getInput());
                  e.setYaw(r[0]);
                  e.setPitch(r[1]);
               }
            }
         }
      }
   }

   @Override
   public void onUpdate() {
      if (this.isEnabled()
         && !this.isAutoMode()
         && !this.silentAim.isToggled()
         && this.miningActive
         && Utils.nullCheck()
         && mc.currentScreen == null
         && this.canMineBlocks()
         && !this.shouldYieldToAutomation()
         && this.legitConditionsMet()) {
         float baseYaw = mc.thePlayer.rotationYaw;
         float basePitch = mc.thePlayer.rotationPitch;
         float[] targetRotations = RotationUtils.getRotationsToPoint(
            this.targetHitVec.xCoord, this.targetHitVec.yCoord, this.targetHitVec.zCoord, baseYaw, basePitch
         );
         float[] r = RotationUtils.smoothRotation(baseYaw, basePitch, targetRotations[0], targetRotations[1], (int)this.speed.getInput());
         mc.thePlayer.rotationYaw = r[0];
         mc.thePlayer.rotationPitch = r[1];
      }
   }

   @SubscribeEvent
   public void onRenderWorldLast(RenderWorldLastEvent e) {
      if (this.isEnabled() && this.renderOutline.isToggled() && this.miningActive && this.targetPos != null && Utils.nullCheck() && this.canMineBlocks()) {
         IBlockState st = mc.theWorld.getBlockState(this.targetPos);
         Block b = st.getBlock();
         if (b != null && b != Blocks.air) {
            int c = this.outlineColor.getColor();
            BlockOverlay.renderBlockOutline(this.targetPos, c, c, 2.0F, true);
         }
      }
   }

   public void pauseForAutoBlockin() {
      this.resetMining();
   }

   private void resetMining() {
      this.miningActive = false;
      if (this.swapToTools.isToggled() && this.switchBackWhenDone.isToggled() && this.previousSlot != -1 && Utils.nullCheck()) {
         this.setSlot(this.previousSlot);
      }

      this.restoreInput();
      this.hotbarProgrammaticDepth = 0;
      this.targetPos = null;
      this.targetHitVec = null;
      this.targetSide = null;
      this.legitBedFoot = null;
      this.hasSwapped = false;
      this.previousSlot = -1;
   }

   private void restoreInput() {
      if (this.controlsInput) {
         KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), Mouse.isButtonDown(0));
         KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), Mouse.isButtonDown(1));
         this.controlsInput = false;
      }
   }

   private void rebuildBedPairsCache(double searchRange) {
      this.bedPairsCache.clear();
      Set<BlockPos> seenFeet = new HashSet<>();
      int ri = (int)Math.ceil(searchRange);
      BlockPos origin = new BlockPos(mc.thePlayer);

      for (int dx = -ri; dx <= ri; dx++) {
         for (int dy = -ri; dy <= ri; dy++) {
            for (int dz = -ri; dz <= ri; dz++) {
               BlockPos p = origin.add(dx, dy, dz);
               BlockPos[] pair = this.footHeadPair(p);
               if (pair != null) {
                  BlockPos foot = pair[0];
                  if (!seenFeet.contains(foot) && this.bedInSearchRange(pair, searchRange)) {
                     Vec3 center = this.bedCenter(pair);
                     if (this.inFov(center, (float)this.fov.getInput())) {
                        seenFeet.add(foot);
                        this.bedPairsCache.add(pair);
                     }
                  }
               }
            }
         }
      }

      if (ModuleManager.bedwars != null) {
         ModuleManager.bedwars.removeOwnBedPair(this.bedPairsCache);
      }
   }

   private BlockPos[] footHeadPair(BlockPos at) {
      IBlockState st = mc.theWorld.getBlockState(at);
      if (!(st.getBlock() instanceof BlockBed)) {
         return null;
      } else {
         EnumPartType part = st.getValue(BlockBed.PART);
         EnumFacing facing = st.getValue(BlockBed.FACING);
         BlockPos foot = part == EnumPartType.FOOT ? at : at.offset(facing.getOpposite());
         IBlockState footSt = mc.theWorld.getBlockState(foot);
         if (!(footSt.getBlock() instanceof BlockBed)) {
            return null;
         } else if (footSt.getValue(BlockBed.PART) != EnumPartType.FOOT) {
            return null;
         } else {
            EnumFacing footFacing = footSt.getValue(BlockBed.FACING);
            BlockPos head = foot.offset(footFacing);
            IBlockState hs = mc.theWorld.getBlockState(head);
            if (!(hs.getBlock() instanceof BlockBed)) {
               return null;
            } else if (hs.getValue(BlockBed.PART) != EnumPartType.HEAD) {
               return null;
            } else {
               return hs.getValue(BlockBed.FACING) != footFacing ? null : new BlockPos[]{foot, head};
            }
         }
      }
   }

   private Vec3 bedCenter(BlockPos[] pair) {
      AxisAlignedBB a = BlockUtils.unionBlockBounds(pair[0], pair[1]);
      return new Vec3((a.minX + a.maxX) * 0.5, (a.minY + a.maxY) * 0.5, (a.minZ + a.maxZ) * 0.5);
   }

   private boolean bedInSearchRange(BlockPos[] pair, double searchRadius) {
      Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
      double r2 = searchRadius * searchRadius + 1.0E-4;
      AxisAlignedBB u = BlockUtils.unionBlockBounds(pair[0], pair[1]);
      Vec3 onBox = RotationUtils.closestPointOnAabb(u, eye);
      if (eye.squareDistanceTo(onBox) <= r2) {
         return true;
      }

      Vec3 mid = new Vec3((u.minX + u.maxX) * 0.5, (u.minY + u.maxY) * 0.5, (u.minZ + u.maxZ) * 0.5);
      return eye.squareDistanceTo(mid) <= r2;
   }

   private boolean inFov(Vec3 worldPoint, float fovDeg) {
      if (fovDeg >= 360.0F) {
         return true;
      }

      Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
      Vec3 look = mc.thePlayer.getLook(1.0F);
      Vec3 to = worldPoint.subtract(eyes);
      double len = to.lengthVector();
      if (len < 1.0E-6) {
         return true;
      }

      to = new Vec3(to.xCoord / len, to.yCoord / len, to.zCoord / len);
      double dot = look.xCoord * to.xCoord + look.yCoord * to.yCoord + look.zCoord * to.zCoord;
      double ang = Math.acos(MathHelper.clamp_double(dot, -1.0, 1.0)) * (180.0 / Math.PI);
      return ang <= fovDeg * 0.5;
   }

   private BedAura.Choice chooseBestLegitTarget(double reachSq) {
      List<BlockPos[]> exposed = new ArrayList<>();

      for (BlockPos[] pair : this.bedPairsCache) {
         if (this.isBedExposed(pair)) {
            exposed.add(pair);
         }
      }

      this.sortBedsByEyeDistance(exposed);
      if (this.legitBedFoot != null) {
         for (BlockPos[] pair : exposed) {
            if (this.legitBedFoot.equals(pair[0])) {
               BedAura.Choice locked = this.getLockedLegitChoice(pair, reachSq);
               if (locked != null) {
                  return locked;
               }

               BedAura.Choice replacement = this.chooseLegitPoint(pair, reachSq);
               if (replacement != null) {
                  return replacement;
               }
               break;
            }
         }

         this.legitBedFoot = null;
      }

      for (BlockPos[] pair : exposed) {
         BedAura.Choice choice = this.chooseLegitPoint(pair, reachSq);
         if (choice != null) {
            this.legitBedFoot = pair[0];
            return choice;
         }
      }

      return null;
   }

   private BedAura.Choice chooseLegitPoint(BlockPos[] pair, double reachSq) {
      Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
      List<BedAura.Choice> candidates = new ArrayList<>();
      AxisAlignedBB bedBox = BlockUtils.unionBlockBounds(pair[0], pair[1]);
      this.addLegitBedCandidates(pair, bedBox, reachSq, candidates);
      return candidates.isEmpty()
         ? null
         : Collections.min(
            candidates,
            Comparator.<BedAura.Choice>comparingDouble(choice -> this.legitAimScore(choice, eye))
               .thenComparingDouble(choice -> eye.squareDistanceTo(choice.hitVec))
         );
   }

   private BedAura.Choice getLockedLegitChoice(BlockPos[] pair, double reachSq) {
      if (this.targetPos != null && this.targetHitVec != null && this.targetSide != null && (this.targetPos.equals(pair[0]) || this.targetPos.equals(pair[1]))) {
         Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
         if (eye.squareDistanceTo(this.targetHitVec) > reachSq + 0.001) {
            return null;
         }

         Vec3 inside = this.targetHitVec
            .addVector(-this.targetSide.getFrontOffsetX() * 0.05, -this.targetSide.getFrontOffsetY() * 0.05, -this.targetSide.getFrontOffsetZ() * 0.05);
         MovingObjectPosition trace = mc.theWorld.rayTraceBlocks(eye, inside, false, false, false);
         return trace != null
               && trace.typeOfHit == MovingObjectType.BLOCK
               && this.targetPos.equals(trace.getBlockPos())
               && trace.hitVec != null
               && trace.sideHit != null
               && this.isCenteredBedHit(trace.getBlockPos(), trace.hitVec, trace.sideHit)
               && !(this.faceAlignment(eye, trace.hitVec, trace.sideHit) < 0.08)
            ? new BedAura.Choice(this.targetPos, this.targetHitVec, this.targetSide)
            : null;
      } else {
         return null;
      }
   }

   private void addLegitBedCandidates(BlockPos[] pair, AxisAlignedBB box, double reachSq, List<BedAura.Choice> out) {
      Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
      double[] samples = new double[]{0.5, 0.25, 0.75, 0.4, 0.6, 0.3, 0.7, 0.2, 0.8};

      for (EnumFacing face : EnumFacing.values()) {
         if (face != EnumFacing.DOWN) {
            for (double first : samples) {
               for (double second : samples) {
                  double x = (box.minX + box.maxX) * 0.5;
                  double y = (box.minY + box.maxY) * 0.5;
                  double z = (box.minZ + box.maxZ) * 0.5;
                  if (face == EnumFacing.UP) {
                     x = this.interpolate(box.minX, box.maxX, first);
                     y = box.maxY;
                     z = this.interpolate(box.minZ, box.maxZ, second);
                  } else if (face != EnumFacing.NORTH && face != EnumFacing.SOUTH) {
                     x = face == EnumFacing.WEST ? box.minX : box.maxX;
                     y = this.interpolate(box.minY, box.maxY, first);
                     z = this.interpolate(box.minZ, box.maxZ, second);
                  } else {
                     x = this.interpolate(box.minX, box.maxX, first);
                     y = this.interpolate(box.minY, box.maxY, second);
                     z = face == EnumFacing.NORTH ? box.minZ : box.maxZ;
                  }

                  this.addLegitBedCandidate(pair, face, new Vec3(x, y, z), eye, reachSq, out);
               }
            }
         }
      }
   }

   private void addLegitBedCandidate(BlockPos[] pair, EnumFacing face, Vec3 point, Vec3 eye, double reachSq, List<BedAura.Choice> out) {
      Vec3 inside = point.addVector(-face.getFrontOffsetX() * 0.05, -face.getFrontOffsetY() * 0.05, -face.getFrontOffsetZ() * 0.05);
      MovingObjectPosition trace = mc.theWorld.rayTraceBlocks(eye, inside, false, false, false);
      if (trace != null
         && trace.typeOfHit == MovingObjectType.BLOCK
         && trace.hitVec != null
         && trace.sideHit != null
         && (pair[0].equals(trace.getBlockPos()) || pair[1].equals(trace.getBlockPos()))) {
         if (!(eye.squareDistanceTo(trace.hitVec) > reachSq + 0.001)) {
            if (this.isCenteredBedHit(trace.getBlockPos(), trace.hitVec, trace.sideHit)) {
               if (!(this.faceAlignment(eye, trace.hitVec, trace.sideHit) < 0.08)) {
                  out.add(new BedAura.Choice(trace.getBlockPos(), trace.hitVec, trace.sideHit));
               }
            }
         }
      }
   }

   private boolean isCenteredBedHit(BlockPos pos, Vec3 hit, EnumFacing side) {
      AxisAlignedBB box = BlockUtils.getBlockSelectionBox(pos);
      if (box == null) {
         return false;
      } else {
         double marginX = Math.min(0.15, (box.maxX - box.minX) * 0.25);
         double marginY = Math.min(0.12, (box.maxY - box.minY) * 0.25);
         double marginZ = Math.min(0.15, (box.maxZ - box.minZ) * 0.25);
         boolean centeredX = hit.xCoord >= box.minX + marginX && hit.xCoord <= box.maxX - marginX;
         boolean centeredY = hit.yCoord >= box.minY + marginY && hit.yCoord <= box.maxY - marginY;
         boolean centeredZ = hit.zCoord >= box.minZ + marginZ && hit.zCoord <= box.maxZ - marginZ;
         if (side != EnumFacing.UP && side != EnumFacing.DOWN) {
            return side != EnumFacing.NORTH && side != EnumFacing.SOUTH ? centeredY && centeredZ : centeredX && centeredY;
         } else {
            return centeredX && centeredZ;
         }
      }
   }

   private double legitAimScore(BedAura.Choice choice, Vec3 eye) {
      AxisAlignedBB box = BlockUtils.getBlockSelectionBox(choice.pos);
      if (box == null) {
         return Double.POSITIVE_INFINITY;
      }

      double x = (choice.hitVec.xCoord - (box.minX + box.maxX) * 0.5) / (box.maxX - box.minX);
      double y = (choice.hitVec.yCoord - (box.minY + box.maxY) * 0.5) / (box.maxY - box.minY);
      double z = (choice.hitVec.zCoord - (box.minZ + box.maxZ) * 0.5) / (box.maxZ - box.minZ);
      double alignment = this.faceAlignment(eye, choice.hitVec, choice.side);
      return x * x + y * y + z * z + (1.0 - alignment) * 0.75;
   }

   private double faceAlignment(Vec3 eye, Vec3 hit, EnumFacing side) {
      double x = eye.xCoord - hit.xCoord;
      double y = eye.yCoord - hit.yCoord;
      double z = eye.zCoord - hit.zCoord;
      double length = Math.sqrt(x * x + y * y + z * z);
      return length < 1.0E-6 ? 1.0 : Math.max(0.0, (x * side.getFrontOffsetX() + y * side.getFrontOffsetY() + z * side.getFrontOffsetZ()) / length);
   }

   private double interpolate(double min, double max, double amount) {
      return min + (max - min) * amount;
   }

   private BedAura.Choice chooseBestTarget(double reachSq) {
      IAccessorPlayerControllerMP pc = (IAccessorPlayerControllerMP)mc.playerController;
      float curProg = pc.getCurBlockDamageMP();
      BlockPos breaking = pc.getCurrentBlock();
      List<BlockPos[]> exposed = new ArrayList<>();
      List<BlockPos[]> covered = new ArrayList<>();

      for (BlockPos[] pair : this.bedPairsCache) {
         if (this.isBedExposed(pair)) {
            exposed.add(pair);
         } else {
            covered.add(pair);
         }
      }

      this.sortBedsByEyeDistance(exposed);
      this.sortBedsByEyeDistance(covered);
      BedAura.Choice c = this.pickBestOnClosestBedWithCandidates(exposed, reachSq, curProg, breaking);
      return c != null ? c : this.pickBestOnClosestBedWithCandidates(covered, reachSq, curProg, breaking);
   }

   private void sortBedsByEyeDistance(List<BlockPos[]> pairs) {
      Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
      pairs.sort(Comparator.comparingDouble(p -> eye.squareDistanceTo(this.bedCenter(p))));
   }

   private BedAura.Choice pickBestOnClosestBedWithCandidates(List<BlockPos[]> sortedPairs, double reachSq, float curProg, BlockPos breaking) {
      for (BlockPos[] pair : sortedPairs) {
         List<BedAura.Choice> candidates = this.buildCandidates(pair, reachSq);
         if (!candidates.isEmpty()) {
            BedAura.Choice best = null;
            double bestScore = Double.POSITIVE_INFINITY;

            for (BedAura.Choice ch : candidates) {
               double score = this.scoreChoice(ch, curProg, breaking);
               if (score < bestScore) {
                  bestScore = score;
                  best = ch;
               }
            }

            return best;
         }
      }

      return null;
   }

   private double scoreChoice(BedAura.Choice ch, float curProg, BlockPos breaking) {
      Block block = BlockUtils.getBlock(ch.pos);
      float bestHotbar = BlockUtils.maxDigRateAcrossSlots(block, InventoryPlayer.getHotbarSize());
      if (bestHotbar <= 0.0F) {
         return Double.POSITIVE_INFINITY;
      }

      double timeEst = 1.0 / bestHotbar;
      if (breaking != null && breaking.equals(ch.pos) && curProg > 0.02F) {
         timeEst -= curProg * 12.0;
      }

      Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
      return timeEst + eye.squareDistanceTo(ch.hitVec) * 0.002;
   }

   private List<BedAura.Choice> buildCandidates(BlockPos[] pair, double reachSq) {
      List<BedAura.Choice> out = new ArrayList<>();
      if (!this.breakNearBlock.isToggled()) {
         for (BlockPos bp : pair) {
            this.addBlockCandidate(bp, reachSq, out);
         }

         return out;
      } else {
         boolean exposed = this.isBedExposed(pair);
         if (exposed) {
            for (BlockPos bp : pair) {
               this.addBlockCandidate(bp, reachSq, out);
            }
         } else {
            Set<BlockPos> seen = new HashSet<>();

            for (BlockPos bp : pair) {
               for (EnumFacing f : EnumFacing.values()) {
                  if (f != EnumFacing.DOWN) {
                     BlockPos n = bp.offset(f);
                     if (!seen.contains(n)) {
                        IBlockState st = mc.theWorld.getBlockState(n);
                        Block b = st.getBlock();
                        if (!this.canHitThrough(b) && !(b instanceof BlockBed)) {
                           float hard = b.getBlockHardness(mc.theWorld, n);
                           if (!(hard < 0.0F)) {
                              seen.add(n);
                              this.addBlockCandidate(n, reachSq, out);
                           }
                        }
                     }
                  }
               }
            }
         }

         return out;
      }
   }

   private boolean isBedExposed(BlockPos[] pair) {
      for (BlockPos bp : pair) {
         for (EnumFacing f : EnumFacing.values()) {
            BlockPos n = bp.offset(f);
            if (this.canHitThrough(mc.theWorld.getBlockState(n).getBlock())) {
               return true;
            }
         }
      }

      return false;
   }

   private boolean canHitThrough(Block block) {
      return block == Blocks.air
         || block == Blocks.iron_bars
         || block == Blocks.water
         || block == Blocks.flowing_water
         || block == Blocks.lava
         || block == Blocks.flowing_lava
         || block == Blocks.tallgrass
         || block == Blocks.red_flower
         || block == Blocks.yellow_flower
         || block == Blocks.double_plant
         || block == Blocks.deadbush
         || block == Blocks.vine
         || block == Blocks.end_portal_frame
         || block instanceof BlockFence
         || block instanceof BlockWall
         || block instanceof BlockFenceGate
         || block instanceof BlockPane;
   }

   private void addBlockCandidate(BlockPos pos, double reachSq, List<BedAura.Choice> out) {
      IBlockState st = mc.theWorld.getBlockState(pos);
      Block block = st.getBlock();
      if (block != Blocks.air) {
         float hard = block.getBlockHardness(mc.theWorld, pos);
         if (!(hard < 0.0F)) {
            AxisAlignedBB bb = BlockUtils.getBlockSelectionBox(pos);
            if (bb != null) {
               Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
               Vec3 hit = RotationUtils.closestPointOnAabb(bb, eye);
               if (!(eye.squareDistanceTo(hit) > reachSq + 0.001)) {
                  MovingObjectPosition trace = block.collisionRayTrace(
                     mc.theWorld, pos, eye, hit.addVector((hit.xCoord - eye.xCoord) * 0.01, (hit.yCoord - eye.yCoord) * 0.01, (hit.zCoord - eye.zCoord) * 0.01)
                  );
                  EnumFacing side = BlockUtils.facingFromBlockCenterToPoint(pos, hit);
                  if (trace != null && trace.hitVec != null && trace.sideHit != null && pos.equals(trace.getBlockPos())) {
                     hit = trace.hitVec;
                     side = trace.sideHit;
                  }

                  if (!(block instanceof BlockBed) || side != EnumFacing.DOWN) {
                     out.add(new BedAura.Choice(pos, hit, side));
                  }
               }
            }
         }
      }
   }

   private void equipBestHotbarTool(Block block) {
      if (this.swapToTools.isToggled()) {
         int slot = Utils.getTool(block);
         if (slot >= 0) {
            if (this.previousSlot == -1 && slot != mc.thePlayer.inventory.currentItem) {
               this.previousSlot = mc.thePlayer.inventory.currentItem;
            }

            if (slot != mc.thePlayer.inventory.currentItem) {
               this.setSlot(slot);
            }
         }
      }
   }

   private void setSlot(int slot) {
      if (this.swapToTools.isToggled() && slot != -1 && slot != mc.thePlayer.inventory.currentItem) {
         this.hotbarProgrammaticDepth++;

         try {
            mc.thePlayer.inventory.currentItem = slot;
            this.hasSwapped = true;
            ((IAccessorPlayerControllerMP)mc.playerController).callSyncCurrentPlayItem();
         } finally {
            this.hotbarProgrammaticDepth--;
         }
      }
   }

   private boolean canMineBlocks() {
      return mc.thePlayer.capabilities.allowEdit && !mc.thePlayer.capabilities.isCreativeMode && !mc.thePlayer.isSpectator();
   }

   private boolean isAutoMode() {
      return this.mode.getInput() == 1.0;
   }

   private boolean legitConditionsMet() {
      if (!this.onlyOnDamage.isToggled()) {
         this.resetLegitDamageCountdown();
         return true;
      }

      int currentTick = mc.thePlayer.ticksExisted;
      if (this.legitDamageCountdownTick != currentTick) {
         int hurtTime = mc.thePlayer.hurtTime;
         if (hurtTime <= 0 || this.previousHurtTime != 0 && hurtTime <= this.previousHurtTime) {
            if (!this.legitDamageAssistActive && this.legitDamageTicksRemaining > 0) {
               this.legitDamageTicksRemaining--;
            }
         } else {
            this.legitDamageTicksRemaining = 20;
         }

         this.previousHurtTime = hurtTime;
         this.legitDamageCountdownTick = currentTick;
      }

      return this.legitDamageAssistActive || this.legitDamageTicksRemaining > 0;
   }

   private void resetLegitDamageCountdown() {
      this.legitDamageTicksRemaining = 0;
      this.legitDamageCountdownTick = Integer.MIN_VALUE;
      this.previousHurtTime = Utils.nullCheck() ? mc.thePlayer.hurtTime : 0;
      this.legitDamageAssistActive = false;
   }

   private boolean isLookingAtTarget() {
      MovingObjectPosition mouseOver = mc.objectMouseOver;
      return this.targetPos != null && mouseOver != null && mouseOver.typeOfHit == MovingObjectType.BLOCK && this.targetPos.equals(mouseOver.getBlockPos());
   }

   private boolean shouldYieldToAutomation() {
      if (AutoBlockin.active) {
         return true;
      } else {
         return !this.prioritizeKillAura.isToggled() ? false : ModuleManager.killAura != null && ModuleManager.killAura.isEnabled() && KillAura.target != null;
      }
   }

   private static final class Choice {
      final BlockPos pos;
      final Vec3 hitVec;
      final EnumFacing side;

      Choice(BlockPos pos, Vec3 hitVec, EnumFacing side) {
         this.pos = pos;
         this.hitVec = hitVec;
         this.side = side;
      }
   }
}
