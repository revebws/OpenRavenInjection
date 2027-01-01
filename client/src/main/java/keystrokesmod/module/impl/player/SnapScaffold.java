package keystrokesmod.module.impl.player;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.mixin.impl.accessor.IAccessorPlayerControllerMP;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.RiseRotationMath;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.scaffold.RiseScaffoldSearch;
import keystrokesmod.utility.scaffold.RiseScaffoldSearch.Candidate;
import keystrokesmod.utility.scaffold.RiseScaffoldSearch.View;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C0DPacketCloseWindow;
import net.minecraft.network.play.client.C0EPacketClickWindow;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.network.play.client.C16PacketClientStatus.EnumState;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.BlockPos.MutableBlockPos;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import net.minecraft.world.World;

final class SnapScaffold {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static final double[] FACE_POINTS = new double[]{0.5, 0.35, 0.65, 0.2, 0.8, 0.1, 0.9, 0.03, 0.97};
   private static final float SPRINT_CONE = 60.0F;
   private static final double OUTSIDE_COST = 1000000.0;
   private static final int PREDICT_TICKS = 3;
   private static final int SETBACK_TICKS = 20;
   private final Scaffold owner;
   private final List<Setting> settings = new ArrayList<>();
   final SliderSetting smoothing;
   final SliderSetting rayCast;
   final SliderSetting range;
   final ButtonSetting autoJump;
   final ButtonSetting sameY;
   final ButtonSetting movementCorrection;
   final ButtonSetting safeWalk;
   final ButtonSetting render;
   final ButtonSetting highlightPlaced;
   final SliderSetting highlightColorMode;
   final SliderSetting highlightOpacity;
   final ColorSetting highlightColor;
   private final Map<BlockPos, Long> placedBlocks = new LinkedHashMap<>();
   private final MutableBlockPos scratch = new MutableBlockPos();
   private final View view = this::block;
   private final float[] probe = new float[2];
   private EntityPlayerSP player;
   private World world;
   private volatile boolean active;
   private boolean hasAim;
   private boolean holding;
   private boolean packetBusy;
   private boolean takeoff;
   private boolean towerColumn;
   private boolean jumpHeld;
   private int serverSlot = -1;
   private int setbackTicks;
   private int lastTick = Integer.MIN_VALUE;
   private int towerX;
   private int towerZ;
   private double keptY;
   private float snapYaw;
   private float snapPitch;
   private String placementState = "";

   SnapScaffold(Scaffold scaffold) {
      this.owner = scaffold;
      GroupSetting groupSetting = this.add(new GroupSetting("Snap"));
      this.smoothing = this.add(new SliderSetting(groupSetting, "Snap Smoothing", "%", 0.0, 0.0, 100.0, 1.0));
      this.rayCast = this.add(new SliderSetting(groupSetting, "Snap Ray Cast", 0, new String[]{"Strict", "Normal"}));
      this.range = this.add(new SliderSetting(groupSetting, "Snap Range", " blocks", 4.5, 3.0, 4.5, 0.1));
      this.autoJump = this.add(new ButtonSetting(groupSetting, "Snap Auto Jump", false));
      this.sameY = this.add(new ButtonSetting(groupSetting, "Snap Same Y", true));
      this.movementCorrection = this.add(new ButtonSetting(groupSetting, "Snap Movement Correction", false));
      this.safeWalk = this.add(new ButtonSetting(groupSetting, "Snap Safe Walk", false));
      this.render = this.add(new ButtonSetting(groupSetting, "Snap Render", true));
      this.highlightPlaced = this.add(new ButtonSetting(groupSetting, "Snap Highlight Placed Blocks", true));
      this.highlightColorMode = this.add(new SliderSetting(groupSetting, "Snap Highlight Color", 0, new String[]{"Theme", "Custom"}));
      this.highlightColor = this.add(new ColorSetting(groupSetting, "Snap Highlight Custom Color", 255, 255, 255));
      this.highlightOpacity = this.add(new SliderSetting(groupSetting, "Snap Highlight Opacity", "%", 50.0, 0.0, 100.0, 1.0));
   }

   private <T extends Setting> T add(T setting) {
      this.settings.add(setting);
      this.owner.registerSetting(setting);
      return (T)setting;
   }

   void visible(boolean flag) {
      for (Setting setting : this.settings) {
         setting.setVisible(flag, this.owner);
      }

      this.highlightColor.setVisible(flag && this.highlightColorMode.getInput() == 1.0, this.owner);
   }

   void enable() {
      this.clear();
      if (Utils.nullCheck()) {
         this.player = mc.thePlayer;
         this.world = mc.theWorld;
         this.keptY = Math.floor(this.player.posY);
         this.snapYaw = this.player.rotationYaw;
         this.snapPitch = this.player.rotationPitch;
      }
   }

   void disable() {
      boolean flag = this.player != null && this.player == mc.thePlayer && this.world == mc.theWorld;
      this.active = false;
      this.serverSlot = -1;
      if (flag && mc.playerController != null) {
         ((IAccessorPlayerControllerMP)mc.playerController).callSyncCurrentPlayItem();
      }

      this.clear();
   }

   void clear() {
      RotationHelper.get().releaseRotations(this);
      this.active = this.hasAim = this.holding = this.packetBusy = this.takeoff = this.towerColumn = false;
      this.serverSlot = -1;
      this.setbackTicks = 0;
      this.lastTick = Integer.MIN_VALUE;
      this.player = null;
      this.world = null;
      this.placementState = "";
   }

   private boolean ready() {
      return Utils.nullCheck() && mc.currentScreen == null && mc.inGameHasFocus && !mc.playerController.isSpectatorMode();
   }

   void update() {
      if (!this.ready()) {
         this.placementState = "not ready";
         this.pause();
      } else {
         if (this.player != mc.thePlayer || this.world != mc.theWorld) {
            this.enable();
         }

         if (this.lastTick != this.player.ticksExisted) {
            this.lastTick = this.player.ticksExisted;
            if (this.setbackTicks > 0) {
               this.setbackTicks--;
            }
         }

         this.serverSlot = Scaffold.serverSlot(this.player.inventory.currentItem);
         ItemStack itemStack = this.serverSlot >= 0 ? this.player.inventory.getStackInSlot(this.serverSlot) : null;
         if (!RiseTellyScaffold.usable(itemStack)) {
            this.placementState = "no usable blocks";
            this.pause();
         } else {
            if (!this.active) {
               this.holding = false;
            }

            this.active = true;
            this.hasAim = false;
            boolean flag = Utils.isBindDown(mc.gameSettings.keyBindJump);
            this.jumpHeld = flag;
            boolean flag2 = Utils.isBindDown(mc.gameSettings.keyBindSneak);
            boolean flag3 = this.hasMovementInput();
            if (this.player.onGround || this.player.posY < this.keptY - 0.1) {
               this.keptY = Math.floor(this.player.posY);
            }

            if (this.player.onGround) {
               this.recordColumn();
            }

            boolean flag4 = flag && !flag3 && this.towerColumn;
            Integer integer = this.sameY.isToggled() && flag3 && !flag ? (int)this.keptY : null;
            int index = integer != null ? integer - 1 : MathHelper.floor_double(this.player.posY) - 1;
            this.takeoff = this.player.onGround && !flag2 && (flag || this.autoJump.isToggled() && this.setbackTicks == 0 && flag3 && this.enoughMovement());
            float rotationYaw2 = this.player.rotationYaw;
            float rotationPitch2 = this.player.rotationPitch;
            if (!this.holding) {
               this.snapYaw = rotationYaw2;
               this.snapPitch = rotationPitch2;
            }

            float value = this.movementYaw();
            int index2 = flag4 ? this.towerX : MathHelper.floor_double(this.player.posX);
            int index3 = flag4 ? this.towerZ : MathHelper.floor_double(this.player.posZ);
            boolean flag5 = !this.takeoff && this.block(index2, index, index3) == 0;
            Candidate candidate = null;
            if (flag5 && flag4 && this.block(index2, index - 1, index3) == 1) {
               candidate = new Candidate(index2, index, index3, 0, 0, 0);
            }

            if (flag5 && candidate == null) {
               candidate = RiseScaffoldSearch.find(this.view, this.player.posX, this.player.posY, this.player.posZ, 0.0, 0.0, 0.0, integer);
            }

            SnapScaffold.Aim aim = candidate != null ? this.aimAt(candidate, value, flag3) : null;
            SnapScaffold.Aim aim2 = aim != null ? aim : (this.takeoff ? null : this.upcoming(integer, index, flag3, value));
            if (!this.holding && aim2 == null) {
               this.placementState = this.takeoff ? "jumping" : (flag5 ? "no reachable face" : "no block needed below");
               RotationHelper.get().releaseRotations(this);
            } else {
               boolean flag6 = candidate != null && candidate.x() == index2 && candidate.z() == index3;
               boolean flag7 = aim != null && (this.smoothing.getInput() <= 0.0 || !flag6 || this.urgent(index));
               boolean flag8 = flag7 || aim != null && (!flag3 || !outsideCone(aim.yaw, value));
               float value2 = aim2 != null ? aim2.yaw : this.snapYaw;
               float value3 = aim2 != null ? aim2.pitch : this.snapPitch;
               if (flag3 && (aim == null || !flag8)) {
                  value2 = this.takeoff ? this.snapYaw + MathHelper.wrapAngleTo180_float(value - this.snapYaw) : restYaw(value2, value);
               }

               double amount = flag7 ? 1.0 : 1.0 - this.smoothing.getInput() / 100.0 * 0.55;
               double amount2 = !flag3 || !this.takeoff && !outsideCone(this.snapYaw, value) || aim != null && flag8 ? amount : 1.0;
               float value4 = this.snapYaw + (float)(MathHelper.wrapAngleTo180_float(value2 - this.snapYaw) * amount2);
               float value5 = this.snapPitch + (float)((value3 - this.snapPitch) * amount);
               RiseRotationMath.quantize(value4, value5, rotationYaw2, rotationPitch2, mc.gameSettings.mouseSensitivity, this.probe);
               this.snapYaw = this.probe[0];
               this.snapPitch = this.probe[1];
               this.holding = true;
               this.claim(this.snapYaw, this.snapPitch);
               if (this.takeoff) {
                  this.placementState = "jumping";
               } else if (aim == null) {
                  this.placementState = flag5 ? "no reachable face" : (aim2 != null ? "aiming ahead" : "no block needed below");
               } else if (this.packetBusy) {
                  this.placementState = "packet busy";
               } else {
                  MovingObjectPosition movingObjectPosition = this.trace(this.snapYaw, this.snapPitch);
                  boolean input = this.rayCast.getInput() == 0.0;
                  if (hits(movingObjectPosition, aim.support, aim.face, input)) {
                     this.place(new SnapScaffold.Aim(this.snapYaw, this.snapPitch, aim.support, input ? aim.face : movingObjectPosition.sideHit, movingObjectPosition.hitVec, 0.0), itemStack);
                  } else {
                     this.placementState = flag8 ? "turning" : "waiting at sprint limit";
                  }
               }
            }
         }
      }
   }

   private void recordColumn() {
      int index = MathHelper.floor_double(this.player.posY - 0.01);
      int index2 = MathHelper.floor_double(this.player.posX);
      int index3 = MathHelper.floor_double(this.player.posZ);
      if (this.block(index2, index, index3) == 1) {
         this.towerX = index2;
         this.towerZ = index3;
         this.towerColumn = true;
      } else {
         AxisAlignedBB entityBoundingBox = this.player.getEntityBoundingBox();
         double amount = Double.POSITIVE_INFINITY;

         for (double amount2 : new double[]{entityBoundingBox.minX + 0.001, entityBoundingBox.maxX - 0.001}) {
            for (double amount3 : new double[]{entityBoundingBox.minZ + 0.001, entityBoundingBox.maxZ - 0.001}) {
               int index4 = MathHelper.floor_double(amount2);
               int index5 = MathHelper.floor_double(amount3);
               if (this.block(index4, index, index5) == 1) {
                  double amount4 = index4 + 0.5 - this.player.posX;
                  double amount5 = index5 + 0.5 - this.player.posZ;
                  double amount6 = amount4 * amount4 + amount5 * amount5;
                  if (!(amount6 >= amount)) {
                     amount = amount6;
                     this.towerX = index4;
                     this.towerZ = index5;
                  }
               }
            }
         }

         this.towerColumn = amount != Double.POSITIVE_INFINITY;
      }
   }

   private static boolean outsideCone(float value, float value2) {
      return Math.abs(MathHelper.wrapAngleTo180_float(value - value2)) > 60.0F;
   }

   private static float restYaw(float value, float value2) {
      float value3 = MathHelper.wrapAngleTo180_float(value - value2);
      float value4 = Math.max(-1, Math.min(1, Math.round(value3 / 45.0F))) * 45.0F;
      return value - value3 + value4;
   }

   private boolean urgent(int index) {
      if (this.player.onGround) {
         return true;
      }

      double motionY2 = this.player.motionY;
      return motionY2 < 0.0 && this.player.posY + motionY2 + (motionY2 - 0.08) * 0.98 <= index + 1 + 0.001;
   }

   private SnapScaffold.Aim upcoming(Integer integer, int index, boolean flag, float value) {
      double amount = this.player.posX - this.player.prevPosX;
      double amount2 = this.player.posZ - this.player.prevPosZ;
      if (flag && !(amount * amount + amount2 * amount2 < 1.0E-4)) {
         for (int i = 1; i <= 3; i++) {
            double amount3 = this.player.posX + amount * i;
            double amount4 = this.player.posZ + amount2 * i;
            if (this.block(MathHelper.floor_double(amount3), index, MathHelper.floor_double(amount4)) == 0) {
               SnapScaffold.Aim aim = this.aimAt(
                  RiseScaffoldSearch.find(this.view, this.player.posX, this.player.posY, this.player.posZ, amount * i, 0.0, amount2 * i, integer), value, true
               );
               if (aim != null) {
                  return aim;
               }
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private SnapScaffold.Aim aimAt(Candidate candidate, float value, boolean flag) {
      if (candidate == null) {
         return null;
      }

      Vec3 positionEyes = this.player.getPositionEyes(1.0F);
      double amount = this.reach();
      double amount2 = amount * amount;
      float rotationYaw2 = this.player.rotationYaw;
      float rotationPitch2 = this.player.rotationPitch;
      boolean input = this.rayCast.getInput() == 0.0;
      BlockPos blockPos = new BlockPos(candidate.x(), candidate.y(), candidate.z());
      SnapScaffold.Aim aim = null;

      for (EnumFacing enumFacing : EnumFacing.values()) {
         if (enumFacing != EnumFacing.UP) {
            BlockPos blockPos2 = blockPos.offset(enumFacing);
            if (this.block(blockPos2.getX(), blockPos2.getY(), blockPos2.getZ()) == 1) {
               EnumFacing opposite = enumFacing.getOpposite();

               for (double amount3 : FACE_POINTS) {
                  for (double amount4 : FACE_POINTS) {
                     Vec3 vec3 = facePoint(blockPos2, opposite, amount3, amount4);
                     if (!(positionEyes.squareDistanceTo(vec3) > amount2)) {
                        double amount5 = vec3.xCoord - positionEyes.xCoord;
                        double amount6 = vec3.yCoord - positionEyes.yCoord;
                        double amount7 = vec3.zCoord - positionEyes.zCoord;
                        float value2 = (float)Math.toDegrees(Math.atan2(amount7, amount5)) - 90.0F;
                        float value3 = MathHelper.clamp_float(
                           (float)(-Math.toDegrees(Math.atan2(amount6, Math.sqrt(amount5 * amount5 + amount7 * amount7)))), -90.0F, 90.0F
                        );
                        value2 = this.snapYaw + MathHelper.wrapAngleTo180_float(value2 - this.snapYaw);
                        double amount8 = value2 - this.snapYaw;
                        double amount9 = value3 - this.snapPitch;
                        double amount10 = amount8 * amount8 + amount9 * amount9;
                        if (flag) {
                           double amount11 = Math.abs(MathHelper.wrapAngleTo180_float(value2 - value)) - 60.0F;
                           if (amount11 > 0.0) {
                              amount10 += 1000000.0 + amount11 * amount11 * 16.0;
                           }
                        }

                        if (aim == null || !(amount10 >= aim.cost)) {
                           RiseRotationMath.quantize(value2, value3, rotationYaw2, rotationPitch2, mc.gameSettings.mouseSensitivity, this.probe);
                           MovingObjectPosition movingObjectPosition = this.trace(this.probe[0], this.probe[1]);
                           if (hits(movingObjectPosition, blockPos2, opposite, input)) {
                              aim = new SnapScaffold.Aim(this.probe[0], this.probe[1], blockPos2, input ? opposite : movingObjectPosition.sideHit, movingObjectPosition.hitVec, amount10);
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      return aim;
   }

   private static boolean hits(MovingObjectPosition movingObjectPosition, BlockPos blockPos, EnumFacing enumFacing, boolean flag) {
      return movingObjectPosition != null
         && movingObjectPosition.typeOfHit == MovingObjectType.BLOCK
         && movingObjectPosition.hitVec != null
         && blockPos.equals(movingObjectPosition.getBlockPos())
         && (!flag || movingObjectPosition.sideHit == enumFacing);
   }

   private void claim(float value, float value2) {
      RotationHelper.get().claimRotations(this, value, value2, this.movementCorrection.isToggled());
      this.hasAim = true;
   }

   private void place(SnapScaffold.Aim aim, ItemStack itemStack) {
      if (itemStack != null && itemStack.stackSize > 0) {
         if (mc.playerController.onPlayerRightClick(this.player, mc.theWorld, itemStack, aim.support, aim.face, aim.hit)) {
            this.player.swingItem();
            this.placementState = "placed";
            this.placedBlocks.put(aim.support.offset(aim.face), System.currentTimeMillis());
            int index = aim.support.offset(aim.face).getY() + 1;
            if (this.jumpHeld && index > this.keptY) {
               this.keptY = index;
            }
         } else {
            this.placementState = "placement refused";
         }
      } else {
         this.placementState = "no usable blocks";
      }
   }

   private MovingObjectPosition trace(float value, float value2) {
      return RotationUtils.rayTraceCustom(this.reach(), value, value2);
   }

   private double reach() {
      return Math.min(mc.playerController.getBlockReachDistance(), this.range.getInput());
   }

   private static Vec3 facePoint(BlockPos blockPos, EnumFacing enumFacing, double amount, double amount2) {
      double amount3 = blockPos.getY() + amount;
      double amount4;
      double amount5;
      if (enumFacing.getFrontOffsetX() != 0) {
         amount4 = blockPos.getX() + (enumFacing.getFrontOffsetX() > 0 ? 1.0 : 0.0);
         amount5 = blockPos.getZ() + amount2;
      } else if (enumFacing.getFrontOffsetZ() != 0) {
         amount4 = blockPos.getX() + amount2;
         amount5 = blockPos.getZ() + (enumFacing.getFrontOffsetZ() > 0 ? 1.0 : 0.0);
      } else {
         amount4 = blockPos.getX() + amount2;
         amount3 = blockPos.getY() + (enumFacing.getFrontOffsetY() > 0 ? 1.0 : 0.0);
         amount5 = blockPos.getZ() + amount;
      }

      return new Vec3(amount4, amount3, amount5);
   }

   private int block(int index, int index2, int index3) {
      Block blockState = this.world.getBlockState(this.scratch.set(index, index2, index3)).getBlock();
      if (blockState.isReplaceable(this.world, this.scratch)) {
         return 0;
      } else {
         return blockState != Blocks.chest
               && blockState != Blocks.trapped_chest
               && blockState != Blocks.anvil
               && blockState != Blocks.crafting_table
               && blockState != Blocks.furnace
               && blockState != Blocks.lit_furnace
               && blockState != Blocks.hopper
               && blockState != Blocks.dropper
               && blockState != Blocks.dispenser
               && blockState != Blocks.noteblock
               && blockState != Blocks.jukebox
            ? 1
            : 2;
      }
   }

   private boolean hasRawMovementKeys() {
      return mc.gameSettings.keyBindForward.isKeyDown()
         || mc.gameSettings.keyBindBack.isKeyDown()
         || mc.gameSettings.keyBindLeft.isKeyDown()
         || mc.gameSettings.keyBindRight.isKeyDown();
   }

   private float rawForward() {
      float value = 0.0F;
      if (mc.gameSettings.keyBindForward.isKeyDown()) {
         value++;
      }

      if (mc.gameSettings.keyBindBack.isKeyDown()) {
         value--;
      }

      return value;
   }

   private float rawStrafe() {
      float value = 0.0F;
      if (mc.gameSettings.keyBindLeft.isKeyDown()) {
         value++;
      }

      if (mc.gameSettings.keyBindRight.isKeyDown()) {
         value--;
      }

      return value;
   }

   private boolean hasMovementInput() {
      return this.hasRawMovementKeys()
         ? this.rawForward() != 0.0F || this.rawStrafe() != 0.0F
         : this.player.moveForward != 0.0F || this.player.moveStrafing != 0.0F;
   }

   private boolean enoughMovement() {
      return this.hasRawMovementKeys()
         ? Math.abs(this.rawForward()) >= 0.8F || Math.abs(this.rawStrafe()) >= 0.8F
         : Math.abs(this.player.moveForward) >= 0.8F || Math.abs(this.player.moveStrafing) >= 0.8F;
   }

   private float movementYaw() {
      float rotationYaw2 = this.player.rotationYaw;
      float value;
      float value2;
      if (this.hasRawMovementKeys()) {
         value = this.rawForward();
         value2 = this.rawStrafe();
      } else {
         value = this.player.moveForward;
         value2 = this.player.moveStrafing;
      }

      if (value < 0.0F) {
         rotationYaw2 += 180.0F;
      }

      float value3 = value < 0.0F ? -0.5F : (value > 0.0F ? 0.5F : 1.0F);
      if (value2 > 0.0F) {
         rotationYaw2 -= 90.0F * value3;
      }

      if (value2 < 0.0F) {
         rotationYaw2 += 90.0F * value3;
      }

      return MathHelper.wrapAngleTo180_float(rotationYaw2);
   }

   void input(PrePlayerInputEvent prePlayerInputEvent) {
      if (this.takeoff && this.active() && !prePlayerInputEvent.isSneak()) {
         prePlayerInputEvent.setJump(true);
      }
   }

   void correctInput(PrePlayerInputEvent prePlayerInputEvent) {
      if (this.movementCorrection.isToggled() && this.active() && this.hasAim && RotationHelper.get().ownsRotations(this)) {
         RotationHelper.correctInput(prePlayerInputEvent, this.player.rotationYaw, RotationHelper.get().getServerYaw());
      }
   }

   void motion(PreMotionEvent preMotionEvent) {
      if (this.active() && this.player.movementInput.moveForward < 0.8F) {
         this.player.setSprinting(false);
         preMotionEvent.setSprinting(false);
      }
   }

   void sent(Packet<?> packet) {
      if (packet instanceof C03PacketPlayer) {
         this.packetBusy = false;
      } else if (packet instanceof C02PacketUseEntity
         || packet instanceof C0EPacketClickWindow
         || packet instanceof C0DPacketCloseWindow
         || packet instanceof C16PacketClientStatus c16PacketClientStatus && c16PacketClientStatus.getStatus() == EnumState.OPEN_INVENTORY_ACHIEVEMENT) {
         this.packetBusy = true;
      }
   }

   void setback() {
      this.setbackTicks = 20;
   }

   boolean active() {
      return this.active && this.player == mc.thePlayer && this.world == mc.theWorld;
   }

   boolean safeWalk() {
      return this.active() && this.safeWalk.isToggled();
   }

   String placementState() {
      return this.placementState;
   }

   void pause() {
      RotationHelper.get().releaseRotations(this);
      this.active = this.hasAim = this.holding = this.takeoff = false;
      this.serverSlot = -1;
      if (this.player != null && this.player == mc.thePlayer && this.world == mc.theWorld && mc.playerController != null) {
         ((IAccessorPlayerControllerMP)mc.playerController).callSyncCurrentPlayItem();
      }
   }

   void renderPlaced() {
      if (!this.placedBlocks.isEmpty()) {
         long time = System.currentTimeMillis();
         Iterator iterator2 = this.placedBlocks.entrySet().iterator();

         while (iterator2.hasNext()) {
            Entry entry = (Entry)iterator2.next();
            float value = (float)(time - (Long)entry.getValue()) / 500.0F;
            if (value >= 1.0F || value < 0.0F) {
               iterator2.remove();
            } else if (this.highlightPlaced.isToggled() && mc.theWorld != null) {
               int input = this.highlightColorMode.getInput() == 1.0 ? this.highlightColor.getColor() : Theme.getGradient(Theme.DEFAULT_THEME_INDEX, 0.0);
               int input2 = (int)(this.highlightOpacity.getInput() / 100.0 * 255.0 * (1.0F - value));
               if (input2 > 0) {
                  RenderUtils.renderBlockFill((BlockPos)entry.getKey(), Utils.mergeAlpha(input, input2));
               }
            }
         }
      }
   }

   void render() {
      if (this.render.isToggled() && this.active()) {
         this.owner.renderRiseCount(this.totalBlocks());
      }
   }

   int totalBlocks() {
      if (!Utils.nullCheck()) {
         return 0;
      }

      int index = 0;

      for (int i = 0; i < 9; i++) {
         ItemStack stackInSlot = mc.thePlayer.inventory.getStackInSlot(i);
         if (RiseTellyScaffold.usable(stackInSlot)) {
            index += stackInSlot.stackSize;
         }
      }

      return index;
   }

   private static final class Aim {
      final float yaw;
      final float pitch;
      final BlockPos support;
      final EnumFacing face;
      final Vec3 hit;
      final double cost;

      Aim(float value, float value2, BlockPos blockPos, EnumFacing enumFacing, Vec3 vec3, double amount) {
         this.yaw = value;
         this.pitch = value2;
         this.support = blockPos;
         this.face = enumFacing;
         this.hit = vec3;
         this.cost = amount;
      }
   }
}
