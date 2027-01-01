package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.SubscribeEvent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.utility.BlockUtils;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBasePressurePlate;
import net.minecraft.block.BlockBush;
import net.minecraft.block.BlockCactus;
import net.minecraft.block.BlockCarpet;
import net.minecraft.block.BlockEndPortal;
import net.minecraft.block.BlockEndPortalFrame;
import net.minecraft.block.BlockFalling;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockLadder;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockPumpkin;
import net.minecraft.block.BlockRailBase;
import net.minecraft.block.BlockRedstoneDiode;
import net.minecraft.block.BlockRedstoneWire;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.BlockSlime;
import net.minecraft.block.BlockSnow;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.BlockTNT;
import net.minecraft.block.BlockTorch;
import net.minecraft.block.BlockTripWire;
import net.minecraft.block.BlockTripWireHook;
import net.minecraft.block.BlockVine;
import net.minecraft.block.BlockWall;
import net.minecraft.block.BlockWeb;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;

public class AutoHeadHitter extends Module {
   private static final double MAX_PLACE_REACH = 4.5;
   private static final double RAY_REACH = 4.55;
   private static final int FIRST_BLOCKS_REQUIRE_PRE_ROTATE = 2;
   private static final int ANCHOR_WAIT_TIMEOUT = 4;
   private static final int PLACE_ATTEMPT_TIMEOUT = 6;
   private static final int PLAN_RETRY_TICKS = 2;
   private static final double MIN_FORWARD_SEARCH = 3.0;
   private static final double MAX_FORWARD_SEARCH = 8.0;
   private static final double FORWARD_SAMPLE_STEP = 0.35;
   private static final int MAX_CAP_EXTENSION = 6;
   private static final double[][] FACE_SAMPLES = new double[][]{
      {0.5, 0.5}, {0.35, 0.5}, {0.65, 0.5}, {0.5, 0.35}, {0.5, 0.65}, {0.35, 0.35}, {0.35, 0.65}, {0.65, 0.35}, {0.65, 0.65}
   };
   private final Deque<AutoHeadHitter.PlacementAction> actions = new ArrayDeque<>();
   private AutoHeadHitter.Phase phase = AutoHeadHitter.Phase.SIMULATE_AND_PLAN;
   private BlockPos capBlockPos;
   private boolean hasRotation;
   private float rotationYaw;
   private float rotationPitch;
   private EnumFacing lockedForward;
   private int originalSlot = -1;
   private int ticksInPhase;
   private int jumpAirTicks;
   private int underBlockAirTicks;
   private int underBlockGroundTicks;
   private int placementStallTicks;
   private int placeAttemptStallTicks;
   private boolean waitUnderJumpStarted;
   private AutoHeadHitter.PlacementAction rotatedAction;
   private int rotatedActionTick = -1;
   private Vec3 rotatedHitVec;
   private int placedBlocksThisBuild;
   private int nextPlanRetryTick = Integer.MIN_VALUE;
   private long cachedGroundColumnKey = Long.MIN_VALUE;
   private int cachedGroundY = Integer.MIN_VALUE;

   public AutoHeadHitter() {
      super("AutoHeadHitter", category.player);
   }

   @Override
   public void onEnable() {
      this.resetState(false);
      this.phase = AutoHeadHitter.Phase.SIMULATE_AND_PLAN;
   }

   @Override
   public void onDisable() {
      this.resetState(true);
   }

   @SubscribeEvent
   public void onPreUpdate(PreUpdateEvent event) {
      if (this.isEnabled() && !Utils.isLocalPlayerSubUpdate()) {
         if (Utils.nullCheck() && !mc.isGamePaused() && !mc.thePlayer.isDead) {
            this.handleJumpingPreUpdate();
            if (this.isEnabled()) {
               if (this.phase == AutoHeadHitter.Phase.BUILD && !this.attemptPlaceCurrentAction()) {
                  this.disable();
               }
            }
         } else {
            this.disable();
         }
      }
   }

   @SubscribeEvent
   public void onClientRotation(ClientRotationEvent event) {
      if (this.isEnabled() && !Utils.isLocalPlayerSubUpdate()) {
         if (Utils.nullCheck() && !mc.isGamePaused() && !mc.thePlayer.isDead) {
            this.ticksInPhase++;
            switch (this.phase) {
               case SIMULATE_AND_PLAN:
                  if (!mc.thePlayer.onGround || !this.prepareEarly()) {
                     this.disable();
                     return;
                  }

                  this.enter(AutoHeadHitter.Phase.JUMP_START);
               case JUMP_START:
               default:
                  break;
               case WAIT_FOR_LAST_TICK:
                  if (mc.thePlayer.onGround && this.ticksInPhase > 3) {
                     this.disable();
                     return;
                  }

                  this.releaseJumpKey();
                  if (mc.thePlayer.ticksExisted >= this.nextPlanRetryTick) {
                     if (this.buildPlanNow()) {
                        this.enter(AutoHeadHitter.Phase.BUILD);
                        this.placedBlocksThisBuild = 0;
                        this.placeAttemptStallTicks = 0;
                        this.clearRotatedActionState();
                     } else {
                        this.nextPlanRetryTick = mc.thePlayer.ticksExisted + 2;
                     }
                  }
                  break;
               case BUILD:
                  if (!this.preparePlacementTick(event)) {
                     this.disable();
                     return;
                  }

                  if (this.actions.isEmpty()) {
                     this.clearRotatedActionState();
                     this.restoreOriginalSlot();
                     this.placeAttemptStallTicks = 0;
                     this.enter(AutoHeadHitter.Phase.WAIT_UNDER_AND_JUMP);
                     this.waitUnderJumpStarted = false;
                  }
            }

            if (this.isEnabled() && this.hasRotation && this.phase == AutoHeadHitter.Phase.BUILD) {
               event.claimExactRotations(this.rotationYaw, this.rotationPitch, false, this);
            }
         } else {
            this.disable();
         }
      }
   }

   private void enter(AutoHeadHitter.Phase next) {
      this.phase = next;
      this.ticksInPhase = 0;
   }

   private boolean prepareEarly() {
      this.actions.clear();
      this.hasRotation = false;
      this.lockedForward = horizontalFacing(mc.thePlayer.rotationYaw);
      if (this.getBlockSlot() == -1) {
         return false;
      }

      if (this.originalSlot == -1) {
         this.originalSlot = mc.thePlayer.inventory.currentItem;
      }

      return true;
   }

   private boolean buildPlanNow() {
      this.actions.clear();
      this.hasRotation = false;
      this.placementStallTicks = 0;
      this.placeAttemptStallTicks = 0;
      this.cachedGroundColumnKey = Long.MIN_VALUE;
      this.cachedGroundY = Integer.MIN_VALUE;
      if (this.getBlockSlot() == -1) {
         return false;
      }

      List<AutoHeadHitter.PlacementAction> plan = this.buildHeadHitter();
      if (plan.isEmpty()) {
         return false;
      }

      this.actions.addAll(plan);
      this.capBlockPos = plan.get(plan.size() - 1).placePos;
      return true;
   }

   private int findGroundY() {
      int x = MathHelper.floor_double(mc.thePlayer.posX);
      int z = MathHelper.floor_double(mc.thePlayer.posZ);
      long columnKey = new BlockPos(x, 0, z).toLong();
      if (this.cachedGroundColumnKey == columnKey && this.cachedGroundY != Integer.MIN_VALUE) {
         return this.cachedGroundY;
      }

      int y = MathHelper.floor_double(mc.thePlayer.posY);
      this.cachedGroundColumnKey = columnKey;

      for (int check = y; check > 0; check--) {
         if (this.isSupportAvailable(new BlockPos(x, check - 1, z))) {
            this.cachedGroundY = check;
            return check;
         }
      }

      this.cachedGroundY = y;
      return y;
   }

   private List<AutoHeadHitter.PlacementAction> buildHeadHitter() {
      BlockPos playerBlock = new BlockPos(MathHelper.floor_double(mc.thePlayer.posX), this.findGroundY(), MathHelper.floor_double(mc.thePlayer.posZ));
      EnumFacing left = this.lockedForward.rotateYCCW();
      EnumFacing right = this.lockedForward.rotateY();
      AxisAlignedBB projectedPath = this.projectedForwardPath();

      for (BlockPos base : this.forwardPathCandidates(playerBlock)) {
         List<AutoHeadHitter.PlacementAction> plan = this.tryBuildOnSide(base, this.chooseSaferSide(left, right), projectedPath);
         if (!plan.isEmpty()) {
            return plan;
         }
      }

      return new ArrayList<>();
   }

   private List<BlockPos> forwardPathCandidates(BlockPos playerBlock) {
      List<BlockPos> candidates = new ArrayList<>();
      long lastKey = Long.MIN_VALUE;
      float yawRad = (float)Math.toRadians(mc.thePlayer.rotationYaw);
      double vx = -MathHelper.sin(yawRad);
      double vz = MathHelper.cos(yawRad);
      double startX = playerBlock.getX() + 0.5;
      double startZ = playerBlock.getZ() + 0.5;

      for (double distance = 3.0; distance <= 8.000001; distance += 0.35) {
         BlockPos candidate = new BlockPos(MathHelper.floor_double(startX + vx * distance), playerBlock.getY(), MathHelper.floor_double(startZ + vz * distance));
         long key = candidate.toLong();
         if (key != lastKey) {
            candidates.add(candidate);
            lastKey = key;
         }
      }

      return candidates;
   }

   private EnumFacing chooseSaferSide(EnumFacing left, EnumFacing right) {
      double relX = mc.thePlayer.posX - (MathHelper.floor_double(mc.thePlayer.posX) + 0.5);
      double relZ = mc.thePlayer.posZ - (MathHelper.floor_double(mc.thePlayer.posZ) + 0.5);
      double lateral = relX * left.getFrontOffsetX() + relZ * left.getFrontOffsetZ();
      if (lateral > 0.0) {
         return right;
      } else if (lateral < 0.0) {
         return left;
      } else {
         return this.lockedForward != EnumFacing.NORTH && this.lockedForward != EnumFacing.SOUTH ? right : left;
      }
   }

   private AxisAlignedBB projectedForwardPath() {
      AxisAlignedBB current = mc.thePlayer.getEntityBoundingBox();
      float yawRad = (float)Math.toRadians(mc.thePlayer.rotationYaw);
      double sweep = 7.5;
      AxisAlignedBB swept = current.offset(-MathHelper.sin(yawRad) * sweep, 0.0, MathHelper.cos(yawRad) * sweep);
      return current.union(swept).expand(0.05, 0.0, 0.05);
   }

   private void handleJumpingPreUpdate() {
      switch (this.phase) {
         case JUMP_START:
            if (mc.thePlayer.onGround || this.jumpAirTicks < 2) {
               this.tickJumpKey();
            }

            if (!mc.thePlayer.onGround) {
               this.jumpAirTicks++;
            }

            if (this.jumpAirTicks >= 2) {
               this.enter(AutoHeadHitter.Phase.WAIT_FOR_LAST_TICK);
            }
            break;
         case WAIT_UNDER_AND_JUMP:
            if (this.capBlockPos == null) {
               this.disable();
               return;
            }

            if (!this.waitUnderJumpStarted) {
               if (mc.thePlayer.onGround) {
                  this.waitUnderJumpStarted = true;
                  this.underBlockAirTicks = 0;
                  this.underBlockGroundTicks = 0;
               }
            } else {
               this.tickJumpKey();
               if (mc.thePlayer.onGround) {
                  this.underBlockGroundTicks++;
                  this.underBlockAirTicks = 0;
               } else {
                  this.underBlockAirTicks++;
                  this.underBlockGroundTicks = 0;
               }

               if (this.underBlockAirTicks >= 4 || this.underBlockGroundTicks >= 4) {
                  this.disable();
               }
            }
      }
   }

   private List<AutoHeadHitter.PlacementAction> tryBuildOnSide(BlockPos forwardBlock, EnumFacing side, AxisAlignedBB projectedPath) {
      BlockPos pillarBase = forwardBlock.offset(side);
      BlockPos pillarMid = pillarBase.up();
      BlockPos pillarTop = pillarBase.up(2);
      List<AutoHeadHitter.PlacementAction> none = new ArrayList<>();
      if (this.isPlacementTargetAvailable(pillarBase) && this.isPlacementTargetAvailable(pillarMid) && this.isPlacementTargetAvailable(pillarTop)) {
         AutoHeadHitter.PlacementAction first = this.findPlacementFor(pillarBase);
         if (first == null) {
            return none;
         }

         Vec3 midHit = faceCenter(pillarBase, EnumFacing.UP);
         Vec3 topHit = faceCenter(pillarMid, EnumFacing.UP);
         Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
         if (!(eye.distanceTo(midHit) > 4.5) && !(eye.distanceTo(topHit) > 4.5)) {
            List<AutoHeadHitter.PlacementAction> caps = this.capActionsUntilOverPath(pillarTop, side.getOpposite(), projectedPath);
            if (caps.isEmpty()) {
               return none;
            }

            List<AutoHeadHitter.PlacementAction> plan = new ArrayList<>(3 + caps.size());
            plan.add(first);
            plan.add(new AutoHeadHitter.PlacementAction(pillarMid, pillarBase, EnumFacing.UP, midHit));
            plan.add(new AutoHeadHitter.PlacementAction(pillarTop, pillarMid, EnumFacing.UP, topHit));
            plan.addAll(caps);
            return plan;
         } else {
            return none;
         }
      } else {
         return none;
      }
   }

   private List<AutoHeadHitter.PlacementAction> capActionsUntilOverPath(BlockPos pillarTop, EnumFacing direction, AxisAlignedBB projectedPath) {
      List<AutoHeadHitter.PlacementAction> caps = new ArrayList<>();
      BlockPos anchor = pillarTop;
      Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);

      for (int i = 0; i < 6; i++) {
         BlockPos cap = anchor.offset(direction);
         if (!this.isPlacementTargetAvailable(cap)) {
            return new ArrayList<>();
         }

         Vec3 capHit = faceCenter(anchor, direction);
         if (eye.distanceTo(capHit) > 4.5) {
            return new ArrayList<>();
         }

         caps.add(new AutoHeadHitter.PlacementAction(cap, anchor, direction, capHit));
         if (overPath(cap, projectedPath)) {
            return caps;
         }

         anchor = cap;
      }

      return new ArrayList<>();
   }

   private static boolean overPath(BlockPos pos, AxisAlignedBB path) {
      return path.maxX > pos.getX() && path.minX < pos.getX() + 1.0 && path.maxZ > pos.getZ() && path.minZ < pos.getZ() + 1.0;
   }

   private static EnumFacing horizontalFacing(float yaw) {
      float yawRad = (float)Math.toRadians(yaw);
      double x = -MathHelper.sin(yawRad);
      double z = MathHelper.cos(yawRad);
      EnumFacing best = EnumFacing.SOUTH;
      double bestDot = -Double.MAX_VALUE;

      for (EnumFacing facing : new EnumFacing[]{EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.EAST, EnumFacing.WEST}) {
         double dot = x * facing.getFrontOffsetX() + z * facing.getFrontOffsetZ();
         if (dot > bestDot) {
            bestDot = dot;
            best = facing;
         }
      }

      return best;
   }

   private AutoHeadHitter.PlacementAction findPlacementFor(BlockPos placePos) {
      if (!this.isPlacementTargetAvailable(placePos)) {
         return null;
      }

      Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
      AutoHeadHitter.PlacementAction best = null;
      double bestDistance = Double.MAX_VALUE;

      for (EnumFacing face : EnumFacing.VALUES) {
         BlockPos anchor = placePos.offset(face.getOpposite());
         if (this.isSupportAvailable(anchor)) {
            Vec3 hit = faceCenter(anchor, face);
            double distance = eye.distanceTo(hit);
            if (!(distance > 4.5) && !(distance >= bestDistance)) {
               bestDistance = distance;
               best = new AutoHeadHitter.PlacementAction(placePos, anchor, face, hit);
            }
         }
      }

      return best;
   }

   private boolean preparePlacementTick(ClientRotationEvent event) {
      if (this.getBlockSlot() == -1) {
         return false;
      }

      this.hasRotation = false;
      AutoHeadHitter.PlacementAction current = this.actions.peekFirst();
      if (current == null) {
         this.clearRotatedActionState();
         this.placeAttemptStallTicks = 0;
         return true;
      }

      if (!this.isPlacementTargetAvailable(current.placePos)) {
         if (this.actions.pollFirst() == this.rotatedAction) {
            this.clearRotatedActionState();
         }

         this.placementStallTicks = 0;
         this.placeAttemptStallTicks = 0;
         return true;
      } else if (this.isSupportAvailable(current.anchorPos) && this.setRotationTo(current, event)) {
         this.placementStallTicks = 0;
         if (current != this.rotatedAction) {
            this.rotatedAction = current;
            this.rotatedActionTick = mc.thePlayer.ticksExisted;
            this.placeAttemptStallTicks = 0;
         }

         return true;
      } else {
         if (++this.placementStallTicks > 4) {
            this.placementStallTicks = 0;
            if (this.refreshCurrentAction(current) == null) {
               return false;
            }

            this.placeAttemptStallTicks = 0;
         }

         return true;
      }
   }

   private boolean attemptPlaceCurrentAction() {
      int slot = this.getBlockSlot();
      if (slot == -1) {
         return false;
      }

      Utils.switchSlot(slot, true);
      AutoHeadHitter.PlacementAction current = this.actions.peekFirst();
      if (current == null) {
         this.clearRotatedActionState();
         this.placeAttemptStallTicks = 0;
         return true;
      }

      if (!this.hasRotation || current != this.rotatedAction) {
         return true;
      }

      if (this.placedBlocksThisBuild < 2 && mc.thePlayer.ticksExisted <= this.rotatedActionTick) {
         return true;
      }

      Vec3 hitVec = this.rotatedHitVec != null ? this.rotatedHitVec : current.hitVec;
      ItemStack held = mc.thePlayer.getHeldItem();
      if (held != null && mc.playerController.onPlayerRightClick(mc.thePlayer, mc.theWorld, held, current.anchorPos, current.face, hitVec)) {
         mc.thePlayer.swingItem();
         AutoHeadHitter.PlacementAction placed = this.actions.pollFirst();
         this.placedBlocksThisBuild++;
         this.placementStallTicks = 0;
         this.placeAttemptStallTicks = 0;
         if (placed == this.rotatedAction) {
            this.clearRotatedActionState();
         } else {
            this.hasRotation = false;
         }

         return true;
      } else {
         return ++this.placeAttemptStallTicks <= 6;
      }
   }

   private void clearRotatedActionState() {
      this.rotatedAction = null;
      this.rotatedActionTick = -1;
      this.rotatedHitVec = null;
      this.hasRotation = false;
   }

   private static Vec3 faceCenter(BlockPos pos, EnumFacing face) {
      return new Vec3(
         pos.getX() + 0.5 + face.getFrontOffsetX() * 0.5, pos.getY() + 0.5 + face.getFrontOffsetY() * 0.5, pos.getZ() + 0.5 + face.getFrontOffsetZ() * 0.5
      );
   }

   private boolean setRotationTo(AutoHeadHitter.PlacementAction action, ClientRotationEvent event) {
      float baseYaw = event.yaw != null ? event.yaw : RotationUtils.serverRotations[0];
      float basePitch = event.pitch != null ? event.pitch : RotationUtils.serverRotations[1];
      AutoHeadHitter.RayResult ray = this.resolvePlacementRay(action, baseYaw, basePitch);
      if (ray == null) {
         this.rotatedHitVec = null;
         this.hasRotation = false;
         return false;
      } else {
         this.rotationYaw = ray.yaw;
         this.rotationPitch = ray.pitch;
         this.rotatedHitVec = ray.hitVec;
         this.hasRotation = true;
         return true;
      }
   }

   private float[] fixedRotationsTo(Vec3 hitVec, float baseYaw, float basePitch) {
      double dx = hitVec.xCoord - mc.thePlayer.posX;
      double dy = hitVec.yCoord - (mc.thePlayer.posY + mc.thePlayer.getEyeHeight());
      double dz = hitVec.zCoord - mc.thePlayer.posZ;
      float yaw = (float)(Math.atan2(dz, dx) * 180.0 / Math.PI) - 90.0F;
      float pitch = (float)(-Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 180.0 / Math.PI);
      float targetYaw = baseYaw + MathHelper.wrapAngleTo180_float(yaw - baseYaw);
      float targetPitch = RotationUtils.clampPitch(basePitch + MathHelper.wrapAngleTo180_float(pitch - basePitch));
      return RotationUtils.fixRotation(targetYaw, targetPitch, baseYaw, basePitch);
   }

   private AutoHeadHitter.RayResult resolvePlacementRay(AutoHeadHitter.PlacementAction action, float baseYaw, float basePitch) {
      Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
      AutoHeadHitter.RayResult best = null;
      double bestScore = Double.MAX_VALUE;

      for (Vec3 candidate : faceSamples(action.anchorPos, action.face, action.hitVec)) {
         if (!(eye.distanceTo(candidate) > 4.55)) {
            float[] fixed = this.fixedRotationsTo(candidate, baseYaw, basePitch);
            MovingObjectPosition mop = RotationUtils.rayCastBlock(4.55, fixed[0], fixed[1]);
            if (mop != null
               && mop.typeOfHit == MovingObjectType.BLOCK
               && mop.getBlockPos() != null
               && mop.hitVec != null
               && BlockUtils.isBlockPosEqual(mop.getBlockPos(), action.anchorPos)
               && mop.sideHit == action.face
               && BlockUtils.isBlockPosEqual(BlockUtils.offsetPos(mop), action.placePos)) {
               double yawDelta = Math.abs(MathHelper.wrapAngleTo180_float(fixed[0] - baseYaw));
               double pitchDelta = Math.abs(fixed[1] - basePitch);
               double score = yawDelta + pitchDelta + action.hitVec.squareDistanceTo(mop.hitVec) * 6.0;
               if (score + 1.0E-6 < bestScore) {
                  bestScore = score;
                  best = new AutoHeadHitter.RayResult(fixed[0], fixed[1], mop.hitVec);
               }
            }
         }
      }

      return best;
   }

   private static List<Vec3> faceSamples(BlockPos pos, EnumFacing face, Vec3 preferred) {
      List<Vec3> samples = new ArrayList<>(FACE_SAMPLES.length + 1);
      samples.add(preferred);

      for (double[] sample : FACE_SAMPLES) {
         samples.add(faceSample(pos, face, sample[0], sample[1]));
      }

      return samples;
   }

   private static Vec3 faceSample(BlockPos pos, EnumFacing face, double a, double b) {
      double x = pos.getX();
      double y = pos.getY();
      double z = pos.getZ();
      switch (face) {
         case UP:
            return new Vec3(x + a, y + 1.0, z + b);
         case DOWN:
            return new Vec3(x + a, y, z + b);
         case NORTH:
            return new Vec3(x + a, y + b, z);
         case SOUTH:
            return new Vec3(x + a, y + b, z + 1.0);
         case EAST:
            return new Vec3(x + 1.0, y + b, z + a);
         default:
            return new Vec3(x, y + b, z + a);
      }
   }

   private AutoHeadHitter.PlacementAction refreshCurrentAction(AutoHeadHitter.PlacementAction current) {
      AutoHeadHitter.PlacementAction refreshed = this.findPlacementFor(current.placePos);
      if (refreshed == null) {
         return null;
      }

      if (this.actions.pollFirst() == this.rotatedAction) {
         this.clearRotatedActionState();
      }

      this.actions.addFirst(refreshed);
      return refreshed;
   }

   private int getBlockSlot() {
      if (isUsableBlock(mc.thePlayer.getHeldItem())) {
         return mc.thePlayer.inventory.currentItem;
      }

      for (int slot = 0; slot < 9; slot++) {
         if (isUsableBlock(mc.thePlayer.inventory.getStackInSlot(slot))) {
            return slot;
         }
      }

      return -1;
   }

   private static boolean isUsableBlock(ItemStack stack) {
      if (stack != null && stack.stackSize > 0 && stack.getItem() instanceof ItemBlock) {
         Block block = ((ItemBlock)stack.getItem()).getBlock();
         return block != null && Utils.canBePlaced((ItemBlock)stack.getItem()) && solid(block);
      } else {
         return false;
      }
   }

   private static boolean solid(Block block) {
      return !(block instanceof BlockStairs)
         && !(block instanceof BlockSlab)
         && !(block instanceof BlockEndPortalFrame)
         && !(block instanceof BlockEndPortal)
         && !(block instanceof BlockVine)
         && !(block instanceof BlockPumpkin)
         && !(block instanceof BlockCactus)
         && !(block instanceof BlockBush)
         && !(block instanceof BlockFalling)
         && !(block instanceof BlockWeb)
         && !(block instanceof BlockPane)
         && !(block instanceof BlockCarpet)
         && !(block instanceof BlockSnow)
         && !(block instanceof BlockFence)
         && !(block instanceof BlockFenceGate)
         && !(block instanceof BlockWall)
         && !(block instanceof BlockLadder)
         && !(block instanceof BlockTorch)
         && !(block instanceof BlockRedstoneWire)
         && !(block instanceof BlockRedstoneDiode)
         && !(block instanceof BlockBasePressurePlate)
         && !(block instanceof BlockTripWire)
         && !(block instanceof BlockTripWireHook)
         && !(block instanceof BlockRailBase)
         && !(block instanceof BlockSlime)
         && !(block instanceof BlockTNT);
   }

   private void tickJumpKey() {
      int key = mc.gameSettings.keyBindJump.getKeyCode();
      KeyBinding.setKeyBindState(key, true);
      KeyBinding.onTick(key);
   }

   private void releaseJumpKey() {
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(), false);
   }

   private void resetJumpKeyState() {
      if (mc.gameSettings != null) {
         KeyBinding jump = mc.gameSettings.keyBindJump;
         boolean down = Utils.isBindDown(jump);
         KeyBinding.setKeyBindState(jump.getKeyCode(), down);
         if (down) {
            KeyBinding.onTick(jump.getKeyCode());
         }
      }
   }

   private void restoreOriginalSlot() {
      if (this.originalSlot != -1 && mc.thePlayer != null) {
         Utils.switchSlot(this.originalSlot, true);
         this.originalSlot = -1;
      }
   }

   private void resetState(boolean restoreSlot) {
      this.actions.clear();
      this.clearRotatedActionState();
      this.capBlockPos = null;
      this.lockedForward = null;
      this.ticksInPhase = 0;
      this.jumpAirTicks = 0;
      this.underBlockAirTicks = 0;
      this.underBlockGroundTicks = 0;
      this.placementStallTicks = 0;
      this.placeAttemptStallTicks = 0;
      this.waitUnderJumpStarted = false;
      this.nextPlanRetryTick = Integer.MIN_VALUE;
      this.placedBlocksThisBuild = 0;
      this.cachedGroundColumnKey = Long.MIN_VALUE;
      this.cachedGroundY = Integer.MIN_VALUE;
      this.resetJumpKeyState();
      this.phase = AutoHeadHitter.Phase.SIMULATE_AND_PLAN;
      if (restoreSlot) {
         this.restoreOriginalSlot();
      } else {
         this.originalSlot = -1;
      }
   }

   private boolean isPlacementTargetAvailable(BlockPos pos) {
      return BlockUtils.replaceable(pos);
   }

   private boolean isSupportAvailable(BlockPos pos) {
      return !BlockUtils.isInteractable(BlockUtils.getBlock(pos)) && !BlockUtils.replaceable(pos);
   }

   private enum Phase {
      SIMULATE_AND_PLAN,
      JUMP_START,
      WAIT_FOR_LAST_TICK,
      BUILD,
      WAIT_UNDER_AND_JUMP;
   }

   private static final class PlacementAction {
      private final BlockPos placePos;
      private final BlockPos anchorPos;
      private final EnumFacing face;
      private final Vec3 hitVec;

      PlacementAction(BlockPos placePos, BlockPos anchorPos, EnumFacing face, Vec3 hitVec) {
         this.placePos = placePos;
         this.anchorPos = anchorPos;
         this.face = face;
         this.hitVec = hitVec;
      }
   }

   private static final class RayResult {
      private final float yaw;
      private final float pitch;
      private final Vec3 hitVec;

      RayResult(float yaw, float pitch, Vec3 hitVec) {
         this.yaw = yaw;
         this.pitch = pitch;
         this.hitVec = hitVec;
      }
   }
}
