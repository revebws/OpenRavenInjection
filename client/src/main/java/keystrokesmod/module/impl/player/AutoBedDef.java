package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.GuiOpenEvent;
import io.github.raveninjection.client.event.game.MouseEvent;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import io.github.raveninjection.client.event.game.TickEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import keystrokesmod.event.DispatchPacketEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.RightClickMouseEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.mixin.impl.accessor.IAccessorEntityPlayerSP;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.player.BedDefenderPresets.Layout;
import keystrokesmod.module.impl.player.BedDefenderPresets.Step;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.BlockUtils;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockBed.EnumPartType;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.client.C0BPacketEntityAction.Action;
import net.minecraft.network.play.server.S22PacketMultiBlockChange;
import net.minecraft.network.play.server.S23PacketBlockChange;
import net.minecraft.network.play.server.S22PacketMultiBlockChange.BlockUpdateData;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.BlockPos.MutableBlockPos;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import net.minecraft.world.World;

public final class AutoBedDef extends Module {
   private static final int BED_RANGE = 12;
   private static final double REACH = 4.5;
   private static final int NONE = Integer.MIN_VALUE;
   private static final EnumFacing[] FACES = new EnumFacing[]{
      EnumFacing.DOWN, EnumFacing.UP, EnumFacing.SOUTH, EnumFacing.NORTH, EnumFacing.WEST, EnumFacing.EAST
   };
   private static final double[] FACE_SAMPLES = new double[]{0.08, 0.24, 0.4, 0.6, 0.76, 0.92};
   public final ButtonSetting onlyTopBeds;
   public final SliderSetting defense;
   public final SliderSetting delayAfterSwap;
   public final SliderSetting delayAfterAim;
   public final SliderSetting sneakHoldTicks;
   public final SliderSetting fov;
   public final ButtonSetting hud;
   private final MutableBlockPos scan = new MutableBlockPos();
   private final Map<BlockPos, Integer> pending = new HashMap<>();
   private final List<BlockPos> rejected = new ArrayList<>();
   private EntityPlayerSP player;
   private World world;
   private AutoBedDef.Bed bed;
   private Layout layout;
   private BlockPos[] targets;
   private BlockPos renderTarget;
   private volatile AutoBedDef.Motion motion;
   private volatile boolean serverSneaking;
   private int layoutIndex = -1;
   private int step;
   private int nextScanTick;
   private int slotChangedAt = Integer.MIN_VALUE;
   private int alignedAt = Integer.MIN_VALUE;
   private int sneakThrough = Integer.MIN_VALUE;
   private Block cachedMaterial;
   private int cachedSlot = -1;
   private String progress;

   public AutoBedDef() {
      super("AutoBedDef", category.player);
      this.liteModule = true;
      this.closetModule = true;
      this.registerSetting(this.onlyTopBeds = new ButtonSetting("Only Top Beds", true));
      this.registerSetting(this.delayAfterSwap = new SliderSetting("Delay After Swap", " ticks", 0.0, 0.0, 10.0, 1.0));
      this.registerSetting(this.delayAfterAim = new SliderSetting("Delay After Aiming", " ticks", 0.0, 0.0, 10.0, 1.0));
      this.registerSetting(this.sneakHoldTicks = new SliderSetting("Sneak Hold Ticks", " ticks", 5.0, 0.0, 20.0, 1.0));
      this.registerSetting(this.fov = new SliderSetting("FOV", 180.0, 0.0, 180.0, 1.0));
      this.registerSetting(this.defense = new SliderSetting("Defense", 0, BedDefenderPresets.NAMES));
      this.registerSetting(this.hud = new ButtonSetting("HUD", false));
   }

   @Override
   public String getInfo() {
      return this.progress == null ? this.defense.getSelectedOption() : this.progress;
   }

   @Override
   public void onEnable() {
      this.reset();
      if (BedDefenderPresets.LAYOUTS.isEmpty()) {
         this.stop("Defense presets are unavailable");
      }
   }

   @Override
   public void onDisable() {
      this.reset();
   }

   public boolean isBuilding() {
      return this.isEnabled() && this.renderTarget != null && this.player == mc.thePlayer && this.world == mc.theWorld && mc.currentScreen == null;
   }

   private void stop(String reason) {
      if (mc.thePlayer != null) {
         Utils.sendMessage("&7[AutoBedDef] &c" + reason);
      }

      this.disable();
   }

   private void pause() {
      this.renderTarget = null;
      this.alignedAt = this.sneakThrough = Integer.MIN_VALUE;
      RotationHelper.get().releaseRotations(this);
   }

   private void reset() {
      this.pause();
      this.player = null;
      this.world = null;
      this.bed = null;
      this.layout = null;
      this.targets = null;
      this.motion = null;
      this.serverSneaking = false;
      this.layoutIndex = -1;
      this.step = this.nextScanTick = 0;
      this.slotChangedAt = Integer.MIN_VALUE;
      this.cachedSlot = -1;
      this.cachedMaterial = null;
      this.progress = null;
      synchronized (this.pending) {
         this.pending.clear();
         this.rejected.clear();
      }
   }

   private boolean ready() {
      return Utils.nullCheck()
         && mc.playerController != null
         && mc.currentScreen == null
         && mc.inGameHasFocus
         && mc.getRenderViewEntity() == mc.thePlayer
         && !mc.playerController.isSpectatorMode()
         && !mc.thePlayer.isRiding()
         && mc.thePlayer.isEntityAlive();
   }

   private void begin(int selectedLayout) {
      this.reset();
      this.player = mc.thePlayer;
      this.world = mc.theWorld;
      this.layoutIndex = selectedLayout;
      this.layout = BedDefenderPresets.LAYOUTS.get(selectedLayout);
      IAccessorEntityPlayerSP state = (IAccessorEntityPlayerSP)this.player;
      this.motion = new AutoBedDef.Motion(
         Integer.MIN_VALUE,
         state.getLastReportedPosX(),
         state.getLastReportedPosY(),
         state.getLastReportedPosZ(),
         state.getLastReportedYaw(),
         state.getLastReportedPitch()
      );
      this.serverSneaking = state.getServerSneakState();
   }

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void update(PreUpdateEvent event) {
      if (!this.ready()) {
         this.pause();
      } else {
         int selectedLayout = (int)this.defense.getInput();
         if (this.player != mc.thePlayer || this.world != mc.theWorld || selectedLayout != this.layoutIndex) {
            this.begin(selectedLayout);
         }

         this.processPending();
         int tick = this.player.ticksExisted;
         if (this.bed == null
            || this.world.isBlockLoaded(this.bed.origin())
               && this.world.isBlockLoaded(this.bed.other())
               && this.world.getBlockState(this.bed.origin()).getBlock() == Blocks.bed
               && this.world.getBlockState(this.bed.other()).getBlock() == Blocks.bed) {
            if (this.bed == null) {
               if (tick < this.nextScanTick) {
                  return;
               }

               this.nextScanTick = tick + 5;
               this.bed = this.findBed(this.player.getPosition());
               if (this.bed == null) {
                  return;
               }

               this.targets = new BlockPos[this.layout.steps().size()];

               for (int i = 0; i < this.targets.length; i++) {
                  this.targets[i] = this.layout.steps().get(i).position(this.bed.origin(), this.bed.direction());
               }

               this.updateProgress();
            }

            int previousStep = this.step;

            while (this.step < this.targets.length && this.world.isBlockLoaded(this.targets[this.step]) && !this.world.isAirBlock(this.targets[this.step])) {
               this.step++;
            }

            if (this.step != this.targets.length) {
               int index = this.pickWorkIndex(tick);
               BlockPos target = this.targets[index];
               if (this.step != previousStep || !target.equals(this.renderTarget)) {
                  this.alignedAt = Integer.MIN_VALUE;
                  this.updateProgress();
               }

               this.renderTarget = target;
               if (this.world.isBlockLoaded(target)) {
                  this.aimAndPlace(index, target, tick);
               }
            } else if (this.hasPending()) {
               this.pause();
            } else {
               this.disable();
            }
         } else {
            this.stop("The selected bed is gone");
         }
      }
   }

   private int pickWorkIndex(int index) {
      AutoBedDef.Motion motion2 = this.motion;
      if (motion2 != null && this.player != null) {
         AxisAlignedBB entityBoundingBox = this.player.getEntityBoundingBox();
         AxisAlignedBB axisAlignedBB = entityBoundingBox.offset(motion2.x() - this.player.posX, motion2.y() - entityBoundingBox.minY, motion2.z() - this.player.posZ);
         if (!new AxisAlignedBB(this.targets[this.step], this.targets[this.step].add(1, 1, 1)).intersectsWith(axisAlignedBB)) {
            return this.step;
         }

         Vec3 positionEyes = this.player.getPositionEyes(1.0F);
         double amount = Math.min(4.5, mc.playerController.getBlockReachDistance());
         Vec3 vec3 = new Vec3(motion2.x(), motion2.y() + this.player.getEyeHeight(), motion2.z());
         boolean flag = motion2.tick() == index - 1 && this.serverSneaking == this.player.isSneaking();

         for (int i = this.step + 1; i < this.targets.length; i++) {
            BlockPos blockPos = this.targets[i];
            if (this.world.isBlockLoaded(blockPos)
               && this.world.isAirBlock(blockPos)
               && !new AxisAlignedBB(blockPos, blockPos.add(1, 1, 1)).intersectsWith(axisAlignedBB)
               && this.matchingSlot(this.layout.steps().get(i).block()) != -1) {
               MovingObjectPosition movingObjectPosition = flag && this.insideFov(motion2.yaw(), motion2.pitch()) ? this.trace(vec3, motion2.yaw(), motion2.pitch(), amount, blockPos) : null;
               if (movingObjectPosition != null) {
                  MovingObjectPosition movingObjectPosition2 = this.trace(positionEyes, motion2.yaw(), motion2.pitch(), amount, blockPos);
                  if (movingObjectPosition2 == null || movingObjectPosition2.sideHit != movingObjectPosition.sideHit || !movingObjectPosition2.getBlockPos().equals(movingObjectPosition.getBlockPos())) {
                     movingObjectPosition = null;
                  }
               }

               if (movingObjectPosition != null || this.findAim(positionEyes, motion2, amount, blockPos) != null) {
                  return i;
               }
            }
         }

         return this.step;
      } else {
         return this.step;
      }
   }

   private void aimAndPlace(int index, BlockPos blockPos, int index2) {
      RotationHelper rotationHelper = RotationHelper.get();
      AutoBedDef.Motion motion2 = this.motion;
      if (motion2 != null) {
         Vec3 positionEyes = this.player.getPositionEyes(1.0F);
         double amount = Math.min(4.5, mc.playerController.getBlockReachDistance());
         Vec3 vec3 = new Vec3(motion2.x(), motion2.y() + this.player.getEyeHeight(), motion2.z());
         boolean flag = motion2.tick() == index2 - 1 && this.serverSneaking == this.player.isSneaking();
         MovingObjectPosition movingObjectPosition = flag && this.insideFov(motion2.yaw(), motion2.pitch()) ? this.trace(vec3, motion2.yaw(), motion2.pitch(), amount, blockPos) : null;
         if (movingObjectPosition != null) {
            MovingObjectPosition movingObjectPosition2 = this.trace(positionEyes, motion2.yaw(), motion2.pitch(), amount, blockPos);
            if (movingObjectPosition2 == null || movingObjectPosition2.sideHit != movingObjectPosition.sideHit || !movingObjectPosition2.getBlockPos().equals(movingObjectPosition.getBlockPos())) {
               movingObjectPosition = null;
            }
         }

         AutoBedDef.Aim aim = movingObjectPosition == null ? this.findAim(positionEyes, motion2, amount, blockPos) : new AutoBedDef.Aim(motion2.yaw(), motion2.pitch(), movingObjectPosition);
         if (aim == null) {
            this.alignedAt = Integer.MIN_VALUE;
            rotationHelper.releaseRotations(this);
         } else {
            Block block2 = this.layout.steps().get(index).block();
            int index3 = this.matchingSlot(block2);
            if (index3 == -1) {
               this.stop("Missing " + Block.blockRegistry.getNameForObject(block2).getResourcePath() + " in the hotbar");
            } else {
               if (this.player.inventory.currentItem != index3) {
                  Utils.switchSlot(index3, true);
                  this.slotChangedAt = index2;
               }

               Block block3 = this.world.getBlockState(aim.hit().getBlockPos()).getBlock();
               boolean flag2 = BlockUtils.isInteractable(block3);
               if (flag2) {
                  this.sneakThrough = index2 + (int)this.sneakHoldTicks.getInput();
               }

               rotationHelper.claimRotations(this, aim.yaw(), aim.pitch(), false);
               rotationHelper.forceMovementFix = true;
               if (movingObjectPosition != null && (!flag2 || this.player.isSneaking() && this.serverSneaking)) {
                  if (this.alignedAt == Integer.MIN_VALUE) {
                     this.alignedAt = index2;
                  }

                  if (this.slotChangedAt == Integer.MIN_VALUE || !(index2 - this.slotChangedAt < this.delayAfterSwap.getInput())) {
                     if (!(index2 - this.alignedAt < this.delayAfterAim.getInput())) {
                        AxisAlignedBB entityBoundingBox = this.player.getEntityBoundingBox();
                        AxisAlignedBB axisAlignedBB = entityBoundingBox.offset(motion2.x() - this.player.posX, motion2.y() - entityBoundingBox.minY, motion2.z() - this.player.posZ);
                        if (!new AxisAlignedBB(blockPos, blockPos.add(1, 1, 1)).intersectsWith(axisAlignedBB)) {
                           ItemStack heldItem = this.player.getHeldItem();
                           if (matches(heldItem, block2)
                              && ((ItemBlock)heldItem.getItem()).canPlaceBlockOnSide(this.world, movingObjectPosition.getBlockPos(), movingObjectPosition.sideHit, this.player, heldItem)) {
                              if (mc.playerController.onPlayerRightClick(this.player, mc.theWorld, heldItem, movingObjectPosition.getBlockPos(), movingObjectPosition.sideHit, movingObjectPosition.hitVec)
                                 && !this.world.isAirBlock(blockPos)) {
                                 this.player.swingItem();
                                 this.recordPending(blockPos);
                                 if (index == this.step) {
                                    this.step++;
                                 }

                                 this.alignedAt = Integer.MIN_VALUE;
                                 this.updateProgress();
                              }
                           }
                        }
                     }
                  }
               } else {
                  this.alignedAt = Integer.MIN_VALUE;
               }
            }
         }
      }
   }

   private AutoBedDef.Aim findAim(Vec3 eyes, AutoBedDef.Motion sent, double reach, BlockPos target) {
      double bestCost = Double.POSITIVE_INFINITY;
      AutoBedDef.Aim best = null;

      for (EnumFacing face : FACES) {
         BlockPos support = target.offset(face.getOpposite());
         if (this.world.isBlockLoaded(support)
            && !this.world.isAirBlock(support)
            && (!this.onlyTopBeds.isToggled() || face == EnumFacing.UP || this.world.getBlockState(support).getBlock() != Blocks.bed)) {
            AxisAlignedBB box = BlockUtils.getCollisionOrSelectedOnly(support);
            if (box != null && !(distanceSquared(eyes, box) > reach * reach)) {
               for (double u : FACE_SAMPLES) {
                  for (double v : FACE_SAMPLES) {
                     double x = face.getFrontOffsetX() == 0 ? sample(box.minX, box.maxX, u) : (face == EnumFacing.EAST ? box.maxX - 0.01 : box.minX + 0.01);
                     double y = face.getFrontOffsetY() == 0
                        ? sample(box.minY, box.maxY, face.getFrontOffsetX() == 0 ? v : u)
                        : (face == EnumFacing.UP ? box.maxY - 0.01 : box.minY + 0.01);
                     double z = face.getFrontOffsetZ() == 0 ? sample(box.minZ, box.maxZ, v) : (face == EnumFacing.SOUTH ? box.maxZ - 0.01 : box.minZ + 0.01);
                     double dx = x - eyes.xCoord;
                     double dy = y - eyes.yCoord;
                     double dz = z - eyes.zCoord;
                     float yaw = sent.yaw() + MathHelper.wrapAngleTo180_float((float)Math.toDegrees(Math.atan2(dz, dx)) - 90.0F - sent.yaw());
                     float pitch = (float)(-Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
                     if (this.insideFov(yaw, pitch)) {
                        double cost = Math.abs(yaw - sent.yaw()) + Math.abs(pitch - sent.pitch()) - (face == EnumFacing.UP ? 0.25 : 0.0);
                        if (!(cost >= bestCost)) {
                           float[] fixed = RotationUtils.fixRotation(yaw, pitch, sent.yaw(), sent.pitch());
                           if (this.insideFov(fixed[0], fixed[1])) {
                              MovingObjectPosition hit = this.trace(eyes, fixed[0], fixed[1], reach, target);
                              if (hit != null) {
                                 bestCost = cost;
                                 best = new AutoBedDef.Aim(fixed[0], fixed[1], hit);
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      return best;
   }

   private static double sample(double min, double max, double fraction) {
      return min + (max - min) * fraction;
   }

   private static double distanceSquared(Vec3 point, AxisAlignedBB box) {
      double x = Math.max(0.0, Math.max(box.minX - point.xCoord, point.xCoord - box.maxX));
      double y = Math.max(0.0, Math.max(box.minY - point.yCoord, point.yCoord - box.maxY));
      double z = Math.max(0.0, Math.max(box.minZ - point.zCoord, point.zCoord - box.maxZ));
      return x * x + y * y + z * z;
   }

   private boolean insideFov(float yaw, float pitch) {
      float limit = (float)this.fov.getInput();
      return Math.abs(MathHelper.wrapAngleTo180_float(yaw - this.player.rotationYaw)) <= limit
         && Math.abs(pitch - this.player.rotationPitch) <= Math.min(limit, 90.0F)
         && Math.abs(pitch) <= 90.0F;
   }

   private MovingObjectPosition trace(Vec3 eyes, float yaw, float pitch, double reach, BlockPos target) {
      Vec3 direction = RotationUtils.getVectorForRotation(pitch, yaw);
      Vec3 end = eyes.addVector(direction.xCoord * reach, direction.yCoord * reach, direction.zCoord * reach);
      MovingObjectPosition hit = this.world.rayTraceBlocks(eyes, end, false, false, false);
      if (hit != null && hit.typeOfHit == MovingObjectType.BLOCK && hit.sideHit != null) {
         BlockPos support = hit.getBlockPos();
         if (!support.offset(hit.sideHit).equals(target)) {
            return null;
         } else {
            return this.onlyTopBeds.isToggled() && hit.sideHit != EnumFacing.UP && this.world.getBlockState(support).getBlock() == Blocks.bed ? null : hit;
         }
      } else {
         return null;
      }
   }

   private AutoBedDef.Bed findBed(BlockPos center) {
      HashSet hashSet = new HashSet();
      AutoBedDef.Bed bed2 = null;
      double amount = Double.POSITIVE_INFINITY;

      for (int x = center.getX() - 12; x <= center.getX() + 12; x++) {
         for (int y = Math.max(0, center.getY() - 12); y <= Math.min(255, center.getY() + 12); y++) {
            for (int z = center.getZ() - 12; z <= center.getZ() + 12; z++) {
               this.scan.set(x, y, z);
               if (this.world.isBlockLoaded(this.scan)) {
                  IBlockState state = this.world.getBlockState(this.scan);
                  if (state.getBlock() == Blocks.bed) {
                     EnumFacing facing = state.getValue(BlockBed.FACING);
                     boolean head = state.getValue(BlockBed.PART) == EnumPartType.HEAD;
                     BlockPos first = new BlockPos(x, y, z);
                     BlockPos other = first.offset(head ? facing.getOpposite() : facing);
                     if (this.world.isBlockLoaded(other)) {
                        IBlockState second = this.world.getBlockState(other);
                        if (second.getBlock() == Blocks.bed
                           && second.getValue(BlockBed.FACING) == facing
                           && second.getValue(BlockBed.PART) != state.getValue(BlockBed.PART)) {
                           BlockPos foot = head ? other : first;
                           if (hashSet.add(foot)) {
                              BlockPos pillow = head ? first : other;
                              boolean useHead = pillow.distanceSq(center) > foot.distanceSq(center);
                              AutoBedDef.Bed bed3 = useHead
                                 ? new AutoBedDef.Bed(pillow, foot, facing.getOpposite())
                                 : new AutoBedDef.Bed(foot, pillow, facing);
                              if (this.bedNeedsDefense(bed3)) {
                                 double amount2 = Math.min(foot.distanceSq(center), pillow.distanceSq(center));
                                 if (amount2 < amount) {
                                    amount = amount2;
                                    bed2 = bed3;
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      return bed2;
   }

   private boolean bedNeedsDefense(AutoBedDef.Bed bed) {
      if (this.layout == null) {
         return true;
      }

      for (Step step : this.layout.steps()) {
         BlockPos blockPos = step.position(bed.origin(), bed.direction());
         if (!this.world.isBlockLoaded(blockPos) || this.world.isAirBlock(blockPos)) {
            return true;
         }
      }

      return false;
   }

   void recordPending(BlockPos blockPos) {
      synchronized (this.pending) {
         this.pending.put(blockPos, 12);
      }
   }

   boolean hasPending() {
      synchronized (this.pending) {
         return !this.pending.isEmpty() || !this.rejected.isEmpty();
      }
   }

   void rewindTo(BlockPos blockPos) {
      if (this.targets != null && blockPos != null) {
         for (int i = 0; i < this.targets.length; i++) {
            if (blockPos.equals(this.targets[i])) {
               if (i < this.step) {
                  this.step = i;
                  this.alignedAt = Integer.MIN_VALUE;
                  if (this.layout != null) {
                     this.updateProgress();
                  }
               }

               return;
            }
         }
      }
   }

   void processPending() {
      ArrayList<BlockPos> arrayList = new ArrayList<>();
      synchronized (this.pending) {
         if (!this.rejected.isEmpty()) {
            arrayList.addAll(this.rejected);
            this.rejected.clear();
         }

         if (!this.pending.isEmpty()) {
            Iterator iterator2 = this.pending.entrySet().iterator();

            while (iterator2.hasNext()) {
               Entry entry = (Entry)iterator2.next();
               BlockPos key = (BlockPos)entry.getKey();
               int value = (Integer)entry.getValue() - 1;
               if (value <= 0) {
                  iterator2.remove();
                  if (this.world != null && this.world.isBlockLoaded(key) && this.world.isAirBlock(key)) {
                     arrayList.add(key);
                  }
               } else {
                  entry.setValue(value);
               }
            }
         }
      }

      for (BlockPos blockPos : arrayList) {
         this.rewindTo(blockPos);
      }
   }

   private int matchingSlot(Block block) {
      if (this.cachedMaterial == block && this.cachedSlot >= 0 && matches(this.player.inventory.getStackInSlot(this.cachedSlot), block)) {
         return this.cachedSlot;
      }

      for (int slot = 0; slot < 9; slot++) {
         if (matches(this.player.inventory.getStackInSlot(slot), block)) {
            this.cachedMaterial = block;
            this.cachedSlot = slot;
            return slot;
         }
      }

      return -1;
   }

   private static boolean matches(ItemStack stack, Block block) {
      return stack != null && stack.stackSize > 0 && stack.getItem() instanceof ItemBlock item && item.getBlock() == block;
   }

   private void updateProgress() {
      if (this.layout != null && this.targets != null) {
         int step2 = this.step;
         if (this.world != null) {
            step2 = 0;

            for (BlockPos blockPos : this.targets) {
               if (this.world.isBlockLoaded(blockPos) && !this.world.isAirBlock(blockPos)) {
                  step2++;
               }
            }
         }

         this.progress = this.layout.name() + " " + step2 + "/" + this.targets.length;
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onDispatch(DispatchPacketEvent event) {
      AutoBedDef.Motion previous = this.motion;
      if (previous != null && this.player == mc.thePlayer && this.world == mc.theWorld) {
         if (event.getPacket() instanceof C03PacketPlayer packet) {
            this.motion = new AutoBedDef.Motion(
               this.player.ticksExisted,
               packet.isMoving() ? packet.getPositionX() : previous.x(),
               packet.isMoving() ? packet.getPositionY() : previous.y(),
               packet.isMoving() ? packet.getPositionZ() : previous.z(),
               packet.getRotating() ? packet.getYaw() : previous.yaw(),
               packet.getRotating() ? packet.getPitch() : previous.pitch()
            );
         } else if (event.getPacket() instanceof C0BPacketEntityAction action) {
            if (action.getAction() == Action.START_SNEAKING) {
               this.serverSneaking = true;
            } else if (action.getAction() == Action.STOP_SNEAKING) {
               this.serverSneaking = false;
            }
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onInput(PrePlayerInputEvent event) {
      if (this.isBuilding() && this.player.ticksExisted <= this.sneakThrough) {
         event.setSneak(true);
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onMotion(PreMotionEvent event) {
      if (this.isBuilding() && RotationHelper.get().ownsRotations(this) && (this.player.movementInput.moveForward < 0.8F || this.player.isSneaking())) {
         this.player.setSprinting(false);
         event.setSprinting(false);
      }
   }

   @SubscribeEvent
   public void onMouse(MouseEvent event) {
      if (this.isBuilding() && event.buttonstate && (event.button == 0 || event.button == 1)) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   public void onRightClick(RightClickMouseEvent event) {
      if (this.isBuilding()) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   public void onGui(GuiOpenEvent event) {
      if (event.gui != null) {
         this.pause();
      }
   }

   @SubscribeEvent
   public void onUnload(Unload event) {
      if (event.world == this.world) {
         this.reset();
      }
   }

   @SubscribeEvent
   public void onReceive(ReceivePacketEvent receivePacketEvent) {
      Packet packet = receivePacketEvent.getPacket();
      if (packet instanceof S23PacketBlockChange s23PacketBlockChange) {
         BlockPos blockPosition = s23PacketBlockChange.getBlockPosition();
         synchronized (this.pending) {
            if (this.pending.remove(blockPosition) != null && s23PacketBlockChange.getBlockState().getBlock() == Blocks.air) {
               this.rejected.add(blockPosition);
            }
         }
      } else if (packet instanceof S22PacketMultiBlockChange s22PacketMultiBlockChange) {
         BlockUpdateData[] changedBlocks = s22PacketMultiBlockChange.getChangedBlocks();
         if (changedBlocks == null) {
            return;
         }

         synchronized (this.pending) {
            for (BlockUpdateData blockUpdateData : changedBlocks) {
               if (this.pending.remove(blockUpdateData.getPos()) != null && blockUpdateData.getBlockState().getBlock() == Blocks.air) {
                  this.rejected.add(blockUpdateData.getPos());
               }
            }
         }
      }
   }

   @SubscribeEvent
   public void onRenderTick(TickEvent.RenderTickEvent renderTickEvent) {
      if (this.hud.isToggled()
         && this.isBuilding()
         && renderTickEvent.phase == TickEvent.Phase.END
         && this.targets != null
         && this.targets.length != 0
         && this.world != null) {
         int index = 0;

         for (BlockPos blockPos : this.targets) {
            if (this.world.isBlockLoaded(blockPos) && !this.world.isAirBlock(blockPos)) {
               index++;
            }
         }

         String text = String.format(Locale.ROOT, "%.1f%%", index * 100.0F / this.targets.length);
         ScaledResolution scaledResolution = new ScaledResolution(mc);
         float scaledWidth = scaledResolution.getScaledWidth() / 2.0F - mc.fontRendererObj.getStringWidth(text) / 2.0F;
         float scaledHeight = scaledResolution.getScaledHeight() / 2.0F - 20.0F;
         mc.fontRendererObj.drawString(text, scaledWidth, scaledHeight, -1, true);
      }
   }

   @SubscribeEvent
   public void onRender(RenderWorldLastEvent event) {
      if (this.isBuilding()) {
         RenderUtils.renderBlock(this.renderTarget, -1436231547, true, true);
      }
   }

   private record Aim(float yaw, float pitch, MovingObjectPosition hit) {
   }

   private record Bed(BlockPos origin, BlockPos other, EnumFacing direction) {
   }

   private record Motion(int tick, double x, double y, double z, float yaw, float pitch) {
   }
}
