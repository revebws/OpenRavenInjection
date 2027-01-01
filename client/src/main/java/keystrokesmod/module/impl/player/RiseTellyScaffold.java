package keystrokesmod.module.impl.player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import keystrokesmod.event.ClientRotationEvent;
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
import keystrokesmod.utility.scaffold.ScaffoldSupport.PlayerUtils;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEndPortalFrame;
import net.minecraft.block.BlockGlass;
import net.minecraft.block.BlockStainedGlass;
import net.minecraft.block.BlockTNT;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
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

final class RiseTellyScaffold {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static final int BLOCK_RESERVE = 5;
   private static final EnumFacing[] HORIZONTAL = new EnumFacing[]{EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.EAST};
   private static final EnumFacing[] SUPPORT_DIRECTIONS = EnumFacing.values();
   private static final float[] PITCH_OFFSETS = new float[]{
      0.0F, 1.5F, -1.5F, 3.0F, -3.0F, 4.5F, -4.5F, 6.0F, -6.0F, -8.0F, -10.0F, -12.0F, -14.0F, -16.0F, -18.0F, -20.0F
   };
   private static final double[] FACE_VERTICAL = new double[]{0.5, 0.35, 0.65, 0.25, 0.75, 0.85, 0.15};
   private static final double[] FACE_HORIZONTAL = new double[]{0.5, 0.25, 0.75, 0.15, 0.85};
   private static final float[] YAW_OFFSETS = new float[]{180.0F, 135.0F, -135.0F, 90.0F, -90.0F, 45.0F, -45.0F, 0.0F};
   private static final int[][] GCD_OFFSETS = new int[][]{{0, 0}, {0, 1}, {0, -1}, {1, 0}, {-1, 0}};
   private final Scaffold owner;
   private final List<Setting> settings = new ArrayList<>();
   final SliderSetting rotationSpeed;
   final SliderSetting tellyRotationSpeed;
   final SliderSetting blockRotationSpeed;
   final SliderSetting jumpDelay;
   final SliderSetting rayCast;
   final SliderSetting range;
   final SliderSetting fakeRotation;
   final SliderSetting fireballDelay;
   final SliderSetting fireballStasisDelay;
   final SliderSetting fireballStasisTicks;
   final SliderSetting highlightColorMode;
   final SliderSetting highlightOpacity;
   final ButtonSetting sameY;
   final ButtonSetting movementCorrection;
   final ButtonSetting safeWalk;
   final ButtonSetting downwards;
   final ButtonSetting blockBoost;
   final ButtonSetting boostOnlyJump;
   final ButtonSetting fireballBoost;
   final ButtonSetting fireballDebug;
   final ButtonSetting onlyRightClick;
   final ButtonSetting disableOnFlag;
   final ButtonSetting render;
   final ButtonSetting highlightPlaced;
   final ColorSetting highlightColor;
   private final Map<BlockPos, Long> placedBlocks = new LinkedHashMap<>();
   private final MutableBlockPos scratch = new MutableBlockPos();
   private String placementState = "";
   private final View view = this::block;
   private final float[] quantized = new float[2];
   private final float[] probe = new float[2];
   private final float[] candidateYaws = new float[9];
   private EntityPlayerSP player;
   private World world;
   private volatile boolean active;
   private volatile int serverSlot = -1;
   private int groundTicks;
   private int airTicks;
   private int ticks;
   private int selectedJumpDelay;
   private int lastTick = Integer.MIN_VALUE;
   private int placementTicks;
   private volatile boolean pendingSetback;
   private int recoveryBlocks;
   private int stableYTicks;
   private int sprintWaitTicks;
   private double keptY;
   private float yaw;
   private float pitch;
   private boolean boostReady;
   private boolean hasAim;
   private boolean jumpInjected;
   private boolean diagonalPlacement;
   private boolean packetBusy;
   private BlockPos target;
   private BlockPos support;
   private EnumFacing face;
   private Vec3 aimPoint;
   private long fakeStartedAt;
   private float fakeStartPitch;
   private float fakeYaw;
   private boolean fakeYawReady;

   RiseTellyScaffold(Scaffold owner) {
      this.owner = owner;
      GroupSetting group = this.add(new GroupSetting("Rise Telly"));
      this.rotationSpeed = this.add(new SliderSetting(group, "Rotation Speed", 10.0, 0.0, 10.0, 0.1));
      this.tellyRotationSpeed = this.add(new SliderSetting(group, "Watchdog Telly Rotation Speed", 68.0, 1.0, 180.0, 1.0));
      this.blockRotationSpeed = this.add(new SliderSetting(group, "Rotation Block Rotation Speed", 180.0, 1.0, 180.0, 1.0));
      this.jumpDelay = this.add(new SliderSetting(group, "Watchdog Telly Jump Delay", " ticks", 0.0, 0.0, 10.0, 1.0));
      this.rayCast = this.add(new SliderSetting(group, "Ray Cast", 0, new String[]{"Strict", "Normal", "Off"}));
      this.range = this.add(new SliderSetting(group, "Range", " blocks", 4.5, 3.0, 4.5, 0.1));
      this.fakeRotation = this.add(new SliderSetting(group, "Rotation (fake)", 0, new String[]{"None", "Smooth", "Forward", "Spin"}));
      this.fakeRotation.setMinString("§cNone");
      this.sameY = this.add(new ButtonSetting(group, "Same Y", true));
      this.movementCorrection = this.add(new ButtonSetting(group, "Movement Correction", true));
      this.safeWalk = this.add(new ButtonSetting(group, "Safe Walk", false));
      this.downwards = this.add(new ButtonSetting(group, "Downwards (Press Sneak)", true));
      this.blockBoost = this.add(new ButtonSetting(group, "Rotation Block Boost", true));
      this.boostOnlyJump = this.add(new ButtonSetting(group, "Boost Only While Holding Jump", false));
      this.fireballBoost = this.add(new ButtonSetting(group, "Fireball Scaffold Boost", false));
      this.fireballDelay = this.add(new SliderSetting(group, "Fireball Delay", "ms", 150.0, 0.0, 1000.0, 10.0));
      this.fireballStasisDelay = this.add(new SliderSetting(group, "Fireball Stasis Delay", " ticks", 0.0, 0.0, 5.0, 1.0));
      this.fireballStasisTicks = this.add(new SliderSetting(group, "Fireball Stasis Ticks", " ticks", 5.0, 1.0, 10.0, 1.0));
      this.fireballDebug = this.add(new ButtonSetting(group, "Fireball Debug", false));
      this.onlyRightClick = this.add(new ButtonSetting(group, "Telly Only on Right Click", false));
      this.disableOnFlag = this.add(new ButtonSetting(group, "Disable On Flag", true));
      this.render = this.add(new ButtonSetting(group, "Render", true));
      this.highlightPlaced = this.add(new ButtonSetting(group, "Highlight Placed Blocks", true));
      this.highlightColorMode = this.add(new SliderSetting(group, "Highlight Color", 0, new String[]{"Theme", "Custom"}));
      this.highlightColor = this.add(new ColorSetting(group, "Highlight Custom Color", 255, 255, 255));
      this.highlightOpacity = this.add(new SliderSetting(group, "Highlight Opacity", "%", 50.0, 0.0, 100.0, 1.0));
   }

   private <T extends Setting> T add(T setting) {
      this.settings.add(setting);
      this.owner.registerSetting(setting);
      return setting;
   }

   void visible(boolean visible) {
      for (Setting setting : this.settings) {
         setting.setVisible(visible, this.owner);
      }

      this.highlightColor.setVisible(visible && this.highlightColorMode.getInput() == 1.0, this.owner);
   }

   void enable() {
      this.clear();
      if (Utils.nullCheck()) {
         this.player = mc.thePlayer;
         this.world = mc.theWorld;
         this.keptY = Math.floor(this.player.posY);
         this.yaw = this.player.rotationYaw - 180.0F;
         this.pitch = 90.0F;
         this.quantized[0] = RotationUtils.serverRotations[0];
         this.quantized[1] = RotationUtils.serverRotations[1];
         this.groundTicks = this.player.onGround ? (int)PlayerUtils.groundTicks : 0;
         this.airTicks = this.player.onGround ? 0 : (int)PlayerUtils.airTicks;
         this.boostReady = this.blockBoost.isToggled();
         this.selectedJumpDelay = (int)this.jumpDelay.getInput();
      }
   }

   void disable() {
      boolean restore = this.player != null && this.player == mc.thePlayer && this.world == mc.theWorld;
      this.active = false;
      this.serverSlot = -1;
      if (restore && mc.playerController != null) {
         ((IAccessorPlayerControllerMP)mc.playerController).callSyncCurrentPlayItem();
      }

      this.clear();
   }

   void clear() {
      RotationHelper.get().releaseRotations(this);
      if (this.jumpInjected && this.player == mc.thePlayer && this.player != null) {
         this.player.movementInput.jump = false;
      }

      this.active = this.hasAim = this.pendingSetback = this.diagonalPlacement = false;
      this.jumpInjected = false;
      this.serverSlot = -1;
      this.player = null;
      this.world = null;
      this.groundTicks = this.airTicks = this.ticks = this.placementTicks = this.recoveryBlocks = this.stableYTicks = 0;
      this.lastTick = Integer.MIN_VALUE;
      this.target = this.support = null;
      this.face = null;
      this.aimPoint = null;
   }

   private boolean ready() {
      return Utils.nullCheck() && mc.currentScreen == null && mc.inGameHasFocus && !mc.playerController.isSpectatorMode();
   }

   private void updateTicks() {
      if (this.lastTick != this.player.ticksExisted) {
         this.lastTick = this.player.ticksExisted;
         if (this.player.onGround) {
            this.groundTicks++;
            this.airTicks = 0;
         } else {
            this.groundTicks = 0;
            this.airTicks++;
         }

         if (this.player.posY % 1.0 == 0.0) {
            this.stableYTicks++;
         } else {
            this.stableYTicks = 0;
         }

         if (this.pendingSetback) {
            this.pendingSetback = false;
            if (this.disableOnFlag.isToggled()) {
               this.recoveryBlocks = 10;
            }
         }
      }
   }

   void input(PrePlayerInputEvent event) {
      if (this.ready()) {
         if (this.player != mc.thePlayer || this.world != mc.theWorld) {
            this.enable();
         }

         this.updateTicks();
         event.setSneak(false);
         this.jumpInjected = false;
         boolean centerAir = this.block(MathHelper.floor_double(this.player.posX), (int)Math.floor(this.keptY) - 1, MathHelper.floor_double(this.player.posZ))
            == 0;
         if (this.telly()
            && this.player.onGround
            && (!this.diagonalPlacement || !centerAir)
            && enoughMovement(event.getForward(), event.getStrafe())
            && this.groundTicks >= this.selectedJumpDelay) {
            if (this.awaitingSprintYaw(event)) {
               return;
            }

            this.jumpInjected = !event.isJump();
            event.setJump(true);
         }

         this.sprintWaitTicks = 0;
      }
   }

   private boolean awaitingSprintYaw(PrePlayerInputEvent event) {
      if (event.isJump()
         || !this.movementCorrection.isToggled()
         || !this.hasAim
         || !RotationHelper.get().ownsRotations(this)
         || !mc.gameSettings.keyBindForward.isKeyDown()
         || mc.gameSettings.keyBindBack.isKeyDown()
         || !this.diagonalMotion()) {
         return false;
      } else {
         return Math.abs(MathHelper.wrapAngleTo180_float(this.movementYaw() - RotationHelper.get().getServerYaw())) < 67.5F
            ? false
            : ++this.sprintWaitTicks <= 3;
      }
   }

   void update() {
      if (!this.ready()) {
         this.placementState = "not ready";
         this.pause();
      } else {
         if (this.player != mc.thePlayer || this.world != mc.theWorld) {
            this.enable();
         }

         this.updateTicks();
         this.serverSlot = Scaffold.serverSlot(this.player.inventory.currentItem);
         if (this.serverSlot >= 0 && usable(this.player.inventory.getStackInSlot(this.serverSlot))) {
            if (!this.active) {
               this.fakeStartedAt = System.currentTimeMillis();
               this.fakeStartPitch = this.player.rotationPitch;
               this.fakeYawReady = false;
            }

            this.active = true;
            boolean physicalJump = Utils.isBindDown(mc.gameSettings.keyBindJump);
            boolean moving = this.hasMovementInput();
            if (moving && this.player.posY < this.keptY - 0.1) {
               this.keptY = MathHelper.floor_double(this.player.posY);
            }

            double offsetY = this.downwards.isToggled()
                  && Utils.isBindDown(mc.gameSettings.keyBindSneak)
                  && this.stableYTicks >= 6
                  && axisAligned(this.player.rotationYaw)
               ? -1.0
               : 0.0;
            boolean boosting = this.owner.fireballBoosting();
            Integer level = this.sameY.isToggled() && !physicalJump && moving && !boosting ? (int)Math.floor(this.keptY + offsetY) : null;
            boolean needed;
            if (physicalJump && !moving) {
               needed = this.block(
                     MathHelper.floor_double(this.player.posX),
                     MathHelper.floor_double(this.player.posY - 1.0 + offsetY),
                     MathHelper.floor_double(this.player.posZ)
                  )
                  == 0;
            } else {
               needed = this.block(
                     MathHelper.floor_double(this.player.posX),
                     level != null ? (int)this.keptY - 1 : MathHelper.floor_double(this.player.posY) - 1,
                     MathHelper.floor_double(this.player.posZ)
                  )
                  == 0;
            }

            boolean telly = this.telly() && !boosting;
            boolean diagonal = telly && this.diagonalMotion();
            double offsetX = 0.0;
            double offsetZ = 0.0;
            if (!needed
               && diagonal
               && level != null
               && offsetY == 0.0
               && !this.player.onGround
               && this.player.posY >= level.intValue()
               && this.player.motionY <= 0.0) {
               double vx = this.player.motionX;
               double vz = this.player.motionZ;
               double sx = vx > 1.0E-4 ? 0.3 : (vx < -1.0E-4 ? -0.3 : 0.0);
               double sz = vz > 1.0E-4 ? 0.3 : (vz < -1.0E-4 ? -0.3 : 0.0);
               int y = level - 1;
               if (this.block(MathHelper.floor_double(this.player.posX + vx), y, MathHelper.floor_double(this.player.posZ + vz)) == 0) {
                  needed = true;
                  offsetX = vx;
                  offsetZ = vz;
               } else if (this.block(MathHelper.floor_double(this.player.posX + vx + sx), y, MathHelper.floor_double(this.player.posZ + vz + sz)) == 0) {
                  needed = true;
                  offsetX = vx + sx;
                  offsetZ = vz + sz;
               } else if (this.block(MathHelper.floor_double(this.player.posX + vx * 1.91), y, MathHelper.floor_double(this.player.posZ + vz * 1.91)) == 0) {
                  needed = true;
                  offsetX = vx * 1.91;
                  offsetZ = vz * 1.91;
               } else if (this.block(MathHelper.floor_double(this.player.posX + vx + sx), y, MathHelper.floor_double(this.player.posZ + vz)) == 0) {
                  needed = true;
                  offsetX = vx + sx;
                  offsetZ = vz;
               } else if (this.block(MathHelper.floor_double(this.player.posX + vx), y, MathHelper.floor_double(this.player.posZ + vz + sz)) == 0) {
                  needed = true;
                  offsetX = vx;
                  offsetZ = vz + sz;
               }
            }

            this.diagonalPlacement = diagonal && needed;
            this.placementTicks = needed ? this.placementTicks + 1 : 0;
            this.placementState = needed ? "" : "no block needed below";
            Candidate found = boosting
               ? this.findBoostSpot()
               : RiseScaffoldSearch.find(this.view, this.player.posX, this.player.posY, this.player.posZ, offsetX, offsetY, offsetZ, level);
            if (found == null) {
               this.placementState = "no reachable spot";
               this.hasAim = false;
               RotationHelper.get().releaseRotations(this);
            } else {
               this.target = new BlockPos(found.x(), found.y(), found.z());
               if (!this.selectFace()) {
                  this.placementState = "no face to place against";
                  this.hasAim = false;
                  RotationHelper.get().releaseRotations(this);
               } else {
                  this.aimPoint = null;
                  boolean targetVisible = boosting
                     ? this.selectVisibleFace() || this.rayCast.getInput() == 2.0
                     : this.rayCast.getInput() == 2.0 || this.selectVisibleFace();
                  if (telly) {
                     this.rotateTelly(this.diagonalPlacement, needed, targetVisible);
                  } else {
                     this.rotateNormal(needed);
                  }

                  this.hasAim = true;
                  RotationHelper.get().claimRotations(this, this.quantized[0], this.quantized[1], this.movementCorrection.isToggled());
                  if (this.placementTicks > 0 && this.packetBusy) {
                     this.placementState = "packet busy";
                  }

                  if (this.placementTicks > 0 && !this.packetBusy) {
                     mc.entityRenderer.getMouseOver(1.0F);
                     MovingObjectPosition hit = mc.objectMouseOver;
                     boolean matches = hit != null
                        && hit.hitVec != null
                        && this.support.equals(hit.getBlockPos())
                        && (this.rayCast.getInput() != 0.0 || hit.sideHit == this.face)
                        && this.player.getPositionEyes(1.0F).distanceTo(hit.hitVec) <= this.reach();
                     if (!matches && this.rayCast.getInput() != 2.0) {
                        this.placementState = hit == null
                           ? "aim hit nothing"
                           : "aim hit " + hit.typeOfHit + " " + hit.getBlockPos() + " instead of " + this.support;
                     }

                     if (this.rayCast.getInput() == 2.0 || matches) {
                        this.placementState = "placement refused";
                        ItemStack stack = this.player.inventory.getStackInSlot(this.serverSlot);
                        if (stack != null
                           && stack.stackSize > 0
                           && mc.playerController.onPlayerRightClick(this.player, mc.theWorld, stack, this.support, this.face, this.placementPoint(hit))) {
                           this.player.swingItem();
                           this.placementState = "placed";
                           this.placedBlocks.put(this.target, System.currentTimeMillis());
                           if (boosting) {
                              this.keptY = this.target.getY() + 1;
                              this.owner.fireballPlaced();
                           }
                        }

                        this.placementTicks = 0;
                     }
                  }

                  this.updateKeptY(physicalJump, moving);
               }
            }
         } else {
            this.placementState = "no usable blocks";
            this.pause();
         }
      }
   }

   private boolean diagonalMotion() {
      float rf = this.rawForward();
      float rs = this.rawStrafe();
      if (rf != 0.0F && rs != 0.0F) {
         return true;
      }

      if (rf != 0.0F || rs != 0.0F) {
         float angle = Math.abs(MathHelper.wrapAngleTo180_float(this.movementYaw()) % 90.0F);
         if (angle >= 11.5F && angle <= 78.5F) {
            return true;
         }
      }

      double x = Math.abs(this.player.motionX);
      double z = Math.abs(this.player.motionZ);
      double max = Math.max(x, z);
      double min = Math.min(x, z);
      return max > 0.05 && min > 0.015 && min >= max * 0.2;
   }

   private void updateKeptY(boolean physicalJump, boolean moving) {
      if (physicalJump) {
         AxisAlignedBB bounds = this.player.getEntityBoundingBox();
         int top = MathHelper.floor_double(this.player.posY) - 1;

         label58:
         for (int y = top; y >= top - 1; y--) {
            for (int x = MathHelper.floor_double(bounds.minX + 0.001); x <= MathHelper.floor_double(bounds.maxX - 0.001); x++) {
               for (int z = MathHelper.floor_double(bounds.minZ + 0.001); z <= MathHelper.floor_double(bounds.maxZ - 0.001); z++) {
                  if (this.block(x, y, z) != 0) {
                     this.keptY = y + 1;
                     break label58;
                  }
               }
            }
         }
      }

      if ((this.player.posY < this.keptY || this.player.onGround) && !moving) {
         this.keptY = Math.floor(this.player.posY);
      }

      if (moving && this.player.posY < this.keptY - 0.1) {
         this.keptY = MathHelper.floor_double(this.player.posY);
      }

      if (this.groundTicks > 2
         && Math.floor(this.player.posY) != this.keptY
         && !this.world
            .isAirBlock(
               this.scratch
                  .set(MathHelper.floor_double(this.player.posX), MathHelper.floor_double(this.player.posY - 1.0), MathHelper.floor_double(this.player.posZ))
            )) {
         this.keptY = Math.floor(this.player.posY);
      }
   }

   private Vec3 placementPoint(MovingObjectPosition hit) {
      if (hit != null && hit.hitVec != null && this.support.equals(hit.getBlockPos()) && hit.sideHit == this.face) {
         return hit.hitVec;
      }

      double x = this.support.getX() + Math.random();
      double y = this.support.getY() + Math.random();
      double z = this.support.getZ() + Math.random();
      if (this.face.getFrontOffsetX() != 0) {
         x = this.support.getX() + (this.face.getFrontOffsetX() > 0 ? 1 : 0);
      } else if (this.face.getFrontOffsetY() != 0) {
         y = this.support.getY() + (this.face.getFrontOffsetY() > 0 ? 1 : 0);
      } else {
         z = this.support.getZ() + (this.face.getFrontOffsetZ() > 0 ? 1 : 0);
      }

      return new Vec3(x, y, z);
   }

   private boolean telly() {
      return this.recoveryBlocks == 0 && (!this.onlyRightClick.isToggled() || Utils.isBindDown(mc.gameSettings.keyBindUseItem));
   }

   private void rotateTelly(boolean diagonalPlacement, boolean needed, boolean targetVisible) {
      this.ticks++;
      if (this.groundTicks == 1) {
         this.selectedJumpDelay = (int)this.jumpDelay.getInput();
         this.boostReady = this.blockBoost.isToggled();
      }

      boolean physicalJump = Utils.isBindDown(mc.gameSettings.keyBindJump);
      boolean groundedMovement = this.player.onGround && this.enoughMovement();
      boolean sprintTakeoff = !diagonalPlacement
         && this.movementCorrection.isToggled()
         && this.player.onGround
         && (physicalJump || this.groundTicks >= this.selectedJumpDelay)
         && mc.gameSettings.keyBindForward.isKeyDown()
         && !mc.gameSettings.keyBindBack.isKeyDown();
      boolean strict = this.rayCast.getInput() == 0.0;
      float startYaw = this.yaw;
      float startPitch = this.pitch;
      float maxTurn = (float)this.tellyRotationSpeed.getInput();
      if (!sprintTakeoff && !diagonalPlacement && groundedMovement && this.groundTicks == this.selectedJumpDelay && this.selectedJumpDelay > 0) {
         this.yaw = this.hasRawMovementKeys() ? this.movementYaw() : MathHelper.wrapAngleTo180_float(this.player.rotationYaw);
         this.pitch = 85.0F + (float)(Math.random() * 0.5);
         this.boostReady = true;
      } else if (!sprintTakeoff && (diagonalPlacement || !groundedMovement || !physicalJump && this.groundTicks > 1 && this.ticks > 3)) {
         boolean miss = !this.matches(this.quantized[0], this.quantized[1], strict);
         if (miss || !needed && (this.player.onGround && !physicalJump || this.ticks <= 5)) {
            if (!needed && !targetVisible && this.airTicks == 1) {
               this.yaw = this.hasRawMovementKeys() ? this.movementYaw() : MathHelper.wrapAngleTo180_float(this.player.rotationYaw);
               this.pitch = (float)(85.0 + Math.random() * 0.1 + Math.random() * 0.5);
            } else {
               float oldYaw = this.yaw;
               float oldPitch = this.pitch;
               boolean canBoost = this.boostReady
                  && this.blockBoost.isToggled()
                  && (!this.player.onGround || diagonalPlacement)
                  && (needed || targetVisible)
                  && (!this.boostOnlyJump.isToggled() || physicalJump);
               float refYaw = canBoost ? MathHelper.wrapAngleTo180_float(this.movementYaw() + 180.0F) : (float)(this.yaw + Math.random() * 0.5);
               this.aim(refYaw, (float)(this.pitch + Math.random() * 0.5), strict);
               float yawDelta = Math.abs(MathHelper.wrapAngleTo180_float(this.yaw - oldYaw));
               float pitchDelta = Math.abs(this.pitch - oldPitch);
               float tellySpeed = (float)this.tellyRotationSpeed.getInput();
               boolean boosted = canBoost && (yawDelta > tellySpeed || pitchDelta > tellySpeed);
               maxTurn = boosted ? (float)this.blockRotationSpeed.getInput() : tellySpeed;
               this.yaw = RiseRotationMath.approach(oldYaw, this.yaw, maxTurn);
               this.pitch = RiseRotationMath.approach(oldPitch, this.pitch, maxTurn);
               if (boosted) {
                  this.boostReady = false;
               }
            }
         }
      } else {
         this.yaw = this.hasRawMovementKeys() ? this.movementYaw() : MathHelper.wrapAngleTo180_float(this.player.rotationYaw);
         this.pitch = (float)(85.0 + Math.random() * 0.1 + Math.random() * 0.5);
         this.boostReady = true;
      }

      double speed = sprintTakeoff ? this.rotationSpeed.getMax() : this.rotationSpeed.getInput();
      RiseRotationMath.smooth(
         this.yaw,
         this.pitch,
         RotationUtils.serverRotations[0],
         RotationUtils.serverRotations[1],
         speed,
         this.player.rotationYaw,
         this.player.rotationPitch,
         mc.gameSettings.mouseSensitivity,
         this.quantized
      );
      if (!sprintTakeoff && needed && this.rayCast.getInput() != 2.0) {
         this.verifyQuantizedAim(startYaw, startPitch, maxTurn, speed, strict);
      }
   }

   private void rotateNormal(boolean needed) {
      float startYaw = this.yaw;
      float startPitch = this.pitch;
      boolean strict = this.rayCast.getInput() == 0.0;
      this.aim(this.yaw, this.pitch, strict);
      double speed = this.rotationSpeed.getInput();
      RiseRotationMath.smooth(
         this.yaw,
         this.pitch,
         RotationUtils.serverRotations[0],
         RotationUtils.serverRotations[1],
         speed,
         this.player.rotationYaw,
         this.player.rotationPitch,
         mc.gameSettings.mouseSensitivity,
         this.quantized
      );
      if (needed && this.rayCast.getInput() != 2.0) {
         this.verifyQuantizedAim(startYaw, startPitch, 180.0F, speed, strict);
      }
   }

   private void verifyQuantizedAim(float startYaw, float startPitch, float maxTurn, double smoothSpeed, boolean strict) {
      if (!this.matches(this.quantized[0], this.quantized[1], strict)) {
         Vec3 eyes = this.player.getPositionEyes(1.0F);
         double reach = this.reach();
         double reachSq = reach * reach;
         double step = RiseRotationMath.step(mc.gameSettings.mouseSensitivity);
         double smoothLimit = smoothSpeed * 36.0 + 1.0;
         float prevYaw = RotationUtils.serverRotations[0];
         float prevPitch = RotationUtils.serverRotations[1];
         if (!this.tryInteriorQuantized(eyes, reachSq, startYaw, startPitch, maxTurn, prevYaw, prevPitch, smoothLimit, step, strict)) {
            if (!strict) {
               this.tryInteriorQuantized(eyes, reachSq, startYaw, startPitch, maxTurn, prevYaw, prevPitch, smoothLimit, step, false);
            }
         }
      }
   }

   private boolean tryInteriorQuantized(
      Vec3 eyes,
      double reachSq,
      float startYaw,
      float startPitch,
      float maxTurn,
      float prevYaw,
      float prevPitch,
      double smoothLimit,
      double step,
      boolean strict
   ) {
      for (double v : FACE_VERTICAL) {
         for (double h : FACE_HORIZONTAL) {
            Vec3 point = facePoint(this.support, this.face, v, h);
            if (!(eyes.squareDistanceTo(point) > reachSq)) {
               double dx = point.xCoord - eyes.xCoord;
               double dy = point.yCoord - eyes.yCoord;
               double dz = point.zCoord - eyes.zCoord;
               float targetYaw = (float)Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
               float targetPitch = (float)(-Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))));
               float cy = RiseRotationMath.approach(startYaw, targetYaw, maxTurn);
               float cp = RiseRotationMath.approach(startPitch, targetPitch, maxTurn);

               for (int[] offset : GCD_OFFSETS) {
                  RiseRotationMath.quantize(
                     cy + (float)(offset[0] * step),
                     cp + (float)(offset[1] * step),
                     this.player.rotationYaw,
                     this.player.rotationPitch,
                     mc.gameSettings.mouseSensitivity,
                     0.5,
                     this.probe
                  );
                  if (!(Math.hypot(MathHelper.wrapAngleTo180_float(this.probe[0] - prevYaw), this.probe[1] - prevPitch) > smoothLimit)
                     && this.matches(this.probe[0], this.probe[1], strict)) {
                     this.yaw = cy;
                     this.pitch = cp;
                     this.quantized[0] = this.probe[0];
                     this.quantized[1] = this.probe[1];
                     this.aimPoint = point;
                     return true;
                  }
               }
            }
         }
      }

      return false;
   }

   private void aim(float previousYaw, float previousPitch, boolean strict) {
      float moveYaw = this.movementYaw();
      float backYaw = MathHelper.wrapAngleTo180_float(moveYaw + 180.0F);
      Vec3 point = this.aimPoint != null ? this.aimPoint : this.faceCenter();
      Vec3 eyes = this.player.getPositionEyes(1.0F);
      double dx = point.xCoord - eyes.xCoord;
      double dz = point.zCoord - eyes.zCoord;
      float directYaw = MathHelper.wrapAngleTo180_float((float)Math.toDegrees(Math.atan2(dz, dx)) - 90.0F);
      float directPitch = MathHelper.clamp_float((float)(-Math.toDegrees(Math.atan2(point.yCoord - eyes.yCoord, Math.sqrt(dx * dx + dz * dz)))), -89.9F, 89.9F);

      for (int i = 0; i < YAW_OFFSETS.length; i++) {
         this.candidateYaws[i] = RiseRotationMath.snapYaw(moveYaw + YAW_OFFSETS[i]);
      }

      this.candidateYaws[YAW_OFFSETS.length] = directYaw;
      float best = Float.MAX_VALUE;
      float bestYaw = 0.0F;
      float bestPitch = 0.0F;

      for (int index = 0; index < this.candidateYaws.length; index++) {
         float candidate = this.candidateYaws[index];
         boolean duplicate = false;

         for (int previous = 0; previous < index; previous++) {
            if (Math.abs(MathHelper.wrapAngleTo180_float(candidate - this.candidateYaws[previous])) < 0.1F) {
               duplicate = true;
               break;
            }
         }

         if (!duplicate) {
            float matchedPitch = Float.NaN;
            if (this.matches(candidate, directPitch, strict)) {
               matchedPitch = directPitch;
            } else {
               for (float offset : PITCH_OFFSETS) {
                  float p = MathHelper.clamp_float(82.0F + offset, -89.9F, 89.9F);
                  if (this.matches(candidate, p, strict)) {
                     matchedPitch = p;
                     break;
                  }
               }
            }

            if (!Float.isNaN(matchedPitch)) {
               float dy = Math.abs(MathHelper.wrapAngleTo180_float(candidate - previousYaw));
               float dp = Math.abs(matchedPitch - previousPitch);
               float back = Math.abs(MathHelper.wrapAngleTo180_float(candidate - backYaw));
               float score = dy * dy
                  + dp * dp
                  + back * back * 0.25F
                  + Math.abs(MathHelper.wrapAngleTo180_float(candidate - RiseRotationMath.snapYaw(candidate))) * 0.001F;
               if (score < best) {
                  best = score;
                  bestYaw = candidate;
                  bestPitch = matchedPitch;
               }
            }
         }
      }

      if (best < Float.MAX_VALUE) {
         this.yaw = bestYaw;
         this.pitch = bestPitch;
      } else if (this.aimPoint == null && this.face.getFrontOffsetY() == 0) {
         this.yaw = MathHelper.wrapAngleTo180_float((float)Math.toDegrees(Math.atan2(-this.face.getFrontOffsetZ(), -this.face.getFrontOffsetX())) - 90.0F);
         this.pitch = 82.0F;
      } else {
         this.yaw = directYaw;
         this.pitch = directPitch;
      }
   }

   private MovingObjectPosition trace(float yaw, float pitch) {
      return RotationUtils.rayTraceCustom(this.reach(), yaw, pitch);
   }

   private double reach() {
      return Math.min(mc.playerController.getBlockReachDistance(), this.range.getInput());
   }

   private boolean matches(float yaw, float pitch, boolean strict) {
      MovingObjectPosition hit = this.trace(yaw, pitch);
      return hit != null && hit.typeOfHit == MovingObjectType.BLOCK && this.support.equals(hit.getBlockPos()) && (!strict || hit.sideHit == this.face);
   }

   private Vec3 faceCenter() {
      return new Vec3(
         this.support.getX() + 0.5 + this.face.getFrontOffsetX() * 0.5,
         this.support.getY() + 0.5 + this.face.getFrontOffsetY() * 0.5,
         this.support.getZ() + 0.5 + this.face.getFrontOffsetZ() * 0.5
      );
   }

   private static Vec3 facePoint(BlockPos pos, EnumFacing side, double v, double h) {
      double x = pos.getX() + h;
      double y = pos.getY() + v;
      double z = pos.getZ() + h;
      if (side.getFrontOffsetX() != 0) {
         x = pos.getX() + (side.getFrontOffsetX() > 0 ? 1.0 : 0.0);
         z = pos.getZ() + h;
      } else if (side.getFrontOffsetZ() != 0) {
         x = pos.getX() + h;
         z = pos.getZ() + (side.getFrontOffsetZ() > 0 ? 1.0 : 0.0);
      } else {
         x = pos.getX() + h;
         y = pos.getY() + (side.getFrontOffsetY() > 0 ? 1.0 : 0.0);
         z = pos.getZ() + v;
      }

      return new Vec3(x, y, z);
   }

   private Candidate findBoostSpot() {
      Vec3 eyes = this.player.getPositionEyes(1.0F);
      double reach = this.reach();
      double reachSq = reach * reach;
      int baseX = MathHelper.floor_double(this.player.posX);
      int baseY = MathHelper.floor_double(this.player.posY);
      int baseZ = MathHelper.floor_double(this.player.posZ);
      double tx = this.player.posX;
      double ty = baseY - 0.5;
      double tz = this.player.posZ;
      List<int[]> spots = new ArrayList<>();

      for (int y = baseY - 1; y >= baseY - 6; y--) {
         for (int x = baseX - 4; x <= baseX + 4; x++) {
            for (int z = baseZ - 4; z <= baseZ + 4; z++) {
               if (this.block(x, y, z) == 0) {
                  for (EnumFacing direction : SUPPORT_DIRECTIONS) {
                     if (this.block(x + direction.getFrontOffsetX(), y + direction.getFrontOffsetY(), z + direction.getFrontOffsetZ()) == 1) {
                        spots.add(new int[]{x, y, z});
                        break;
                     }
                  }
               }
            }
         }
      }

      spots.sort(Comparator.comparingDouble(spotx -> square(spotx[0] + 0.5 - tx) + square(spotx[1] + 0.5 - ty) + square(spotx[2] + 0.5 - tz)));

      for (int[] spot : spots) {
         BlockPos pos = new BlockPos(spot[0], spot[1], spot[2]);

         for (EnumFacing direction : SUPPORT_DIRECTIONS) {
            BlockPos adjacent = pos.offset(direction);
            if (this.block(adjacent.getX(), adjacent.getY(), adjacent.getZ()) == 1
               && this.findVisiblePoint(eyes, adjacent, direction.getOpposite(), reachSq) != null) {
               return new Candidate(spot[0], spot[1], spot[2], spot[0] - baseX, spot[1] - baseY, spot[2] - baseZ);
            }
         }
      }

      return null;
   }

   private static double square(double value) {
      return value * value;
   }

   private Vec3 findVisiblePoint(Vec3 eyes, BlockPos blockPos, EnumFacing side, double reachSquared) {
      for (double v : FACE_VERTICAL) {
         for (double h : FACE_HORIZONTAL) {
            Vec3 point = facePoint(blockPos, side, v, h);
            if (this.reachesFace(eyes, point, blockPos, side, reachSquared)) {
               return point;
            }
         }
      }

      return null;
   }

   private boolean selectVisibleFace() {
      Vec3 eyes = this.player.getPositionEyes(1.0F);
      double reach = this.reach();
      double reachSq = reach * reach;
      if (this.block(this.support.getX(), this.support.getY(), this.support.getZ()) == 1) {
         Vec3 point = this.findVisiblePoint(eyes, this.support, this.face, reachSq);
         if (point != null) {
            this.aimPoint = point;
            return true;
         }
      }

      BlockPos bestSupport = null;
      EnumFacing bestFace = null;
      Vec3 bestPoint = null;
      double bestScore = Double.MAX_VALUE;
      float refYaw = RotationUtils.serverRotations[0];

      for (EnumFacing direction : SUPPORT_DIRECTIONS) {
         BlockPos adjacent = this.target.offset(direction);
         if (this.block(adjacent.getX(), adjacent.getY(), adjacent.getZ()) == 1) {
            EnumFacing side = direction.getOpposite();
            Vec3 point = this.findVisiblePoint(eyes, adjacent, side, reachSq);
            if (point != null) {
               float aimYaw = (float)Math.toDegrees(Math.atan2(point.zCoord - eyes.zCoord, point.xCoord - eyes.xCoord)) - 90.0F;
               double score = Math.abs(MathHelper.wrapAngleTo180_float(aimYaw - refYaw));
               if (direction.getFrontOffsetY() != 0) {
                  score += 180.0;
               }

               if (score < bestScore) {
                  bestScore = score;
                  bestSupport = adjacent;
                  bestFace = side;
                  bestPoint = point;
               }
            }
         }
      }

      if (bestSupport == null) {
         return false;
      }

      this.support = bestSupport;
      this.face = bestFace;
      this.aimPoint = bestPoint;
      return true;
   }

   private boolean reachesFace(Vec3 eyes, Vec3 point, BlockPos block, EnumFacing face, double reachSquared) {
      if (eyes.squareDistanceTo(point) > reachSquared) {
         return false;
      }

      Vec3 end = point.addVector(-face.getFrontOffsetX() * 0.001, -face.getFrontOffsetY() * 0.001, -face.getFrontOffsetZ() * 0.001);
      MovingObjectPosition hit = this.world.rayTraceBlocks(eyes, end, false, false, false);
      return hit != null && block.equals(hit.getBlockPos()) && hit.sideHit == face;
   }

   private boolean selectFace() {
      EnumFacing best = null;
      double score = Double.MAX_VALUE;

      for (EnumFacing side : HORIZONTAL) {
         if (this.block(this.target.getX() + side.getFrontOffsetX(), this.target.getY(), this.target.getZ() + side.getFrontOffsetZ()) == 1) {
            double angle = Math.toDegrees(Math.atan2(side.getFrontOffsetZ(), side.getFrontOffsetX())) % 360.0;
            double difference = Math.abs(MathHelper.wrapAngleTo180_double(angle - (RotationUtils.serverRotations[0] % 360.0F + 90.0F)));
            if (difference < score) {
               best = side;
               score = difference;
            }
         }
      }

      if (best == null && this.block(this.target.getX(), this.target.getY() - 1, this.target.getZ()) == 1) {
         best = EnumFacing.DOWN;
      }

      if (best == null && this.block(this.target.getX(), this.target.getY() + 1, this.target.getZ()) == 1) {
         best = EnumFacing.UP;
      }

      if (best == null) {
         return false;
      }

      this.support = this.target.offset(best);
      this.face = best.getOpposite();
      return true;
   }

   private int block(int x, int y, int z) {
      Block block = this.world.getBlockState(this.scratch.set(x, y, z)).getBlock();
      if (block.isReplaceable(this.world, this.scratch)) {
         return 0;
      } else {
         return block != Blocks.chest
               && block != Blocks.trapped_chest
               && block != Blocks.anvil
               && block != Blocks.crafting_table
               && block != Blocks.furnace
               && block != Blocks.lit_furnace
               && block != Blocks.hopper
               && block != Blocks.dropper
               && block != Blocks.dispenser
               && block != Blocks.noteblock
               && block != Blocks.jukebox
            ? 1
            : 2;
      }
   }

   static int selectBlockSlot(InventoryPlayer inventory, int visible, int retained, int previousCount) {
      ItemStack displayed = inventory.getStackInSlot(visible);
      if (usable(displayed) && displayed.stackSize > 5) {
         return visible;
      }

      ItemStack active = retained >= 0 ? inventory.getStackInSlot(retained) : null;
      if (usable(active) && active.stackSize > 5) {
         return retained;
      }

      int fallback = -1;
      int mostBlocks = 0;

      for (int slot = 0; slot < 9; slot++) {
         if (slot != retained) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (usable(stack)) {
               if (stack.stackSize > 5) {
                  return slot;
               }

               if (stack.stackSize > mostBlocks) {
                  fallback = slot;
                  mostBlocks = stack.stackSize;
               }
            }
         }
      }

      if (!usable(active) || previousCount > 5 && fallback >= 0) {
         return !usable(active) && usable(displayed) ? visible : fallback;
      } else {
         return retained;
      }
   }

   static boolean usable(ItemStack stack) {
      if (stack != null && stack.stackSize > 0 && stack.getItem() instanceof ItemBlock item) {
         Block block = item.getBlock();
         return block.isFullBlock()
            || block instanceof BlockGlass
            || block instanceof BlockStainedGlass
            || block instanceof BlockTNT
            || block instanceof BlockEndPortalFrame;
      } else {
         return false;
      }
   }

   private boolean hasRawMovementKeys() {
      return mc.gameSettings.keyBindForward.isKeyDown()
         || mc.gameSettings.keyBindBack.isKeyDown()
         || mc.gameSettings.keyBindLeft.isKeyDown()
         || mc.gameSettings.keyBindRight.isKeyDown();
   }

   private float rawForward() {
      float forward = 0.0F;
      if (mc.gameSettings.keyBindForward.isKeyDown()) {
         forward++;
      }

      if (mc.gameSettings.keyBindBack.isKeyDown()) {
         forward--;
      }

      return forward;
   }

   private float rawStrafe() {
      float strafe = 0.0F;
      if (mc.gameSettings.keyBindLeft.isKeyDown()) {
         strafe++;
      }

      if (mc.gameSettings.keyBindRight.isKeyDown()) {
         strafe--;
      }

      return strafe;
   }

   private boolean hasMovementInput() {
      return this.hasRawMovementKeys()
         ? this.rawForward() != 0.0F || this.rawStrafe() != 0.0F
         : this.player.moveForward != 0.0F || this.player.moveStrafing != 0.0F;
   }

   private float movementYaw() {
      float forward;
      float strafe;
      float result;
      if (this.hasRawMovementKeys()) {
         forward = this.rawForward();
         strafe = this.rawStrafe();
         result = this.player.rotationYaw;
      } else {
         forward = this.player.moveForward;
         strafe = this.player.moveStrafing;
         result = RotationUtils.serverRotations[0];
      }

      if (forward < 0.0F) {
         result += 180.0F;
      }

      float factor = forward < 0.0F ? -0.5F : (forward > 0.0F ? 0.5F : 1.0F);
      if (strafe > 0.0F) {
         result -= 90.0F * factor;
      }

      if (strafe < 0.0F) {
         result += 90.0F * factor;
      }

      return MathHelper.wrapAngleTo180_float(result);
   }

   private boolean enoughMovement() {
      return this.hasRawMovementKeys()
         ? enoughMovement(this.rawForward(), this.rawStrafe())
         : enoughMovement(this.player.moveForward, this.player.moveStrafing);
   }

   private static boolean enoughMovement(float forward, float strafe) {
      return Math.abs(forward) >= 0.8F || Math.abs(strafe) >= 0.8F;
   }

   private static boolean axisAligned(float yaw) {
      float angle = Math.abs(MathHelper.wrapAngleTo180_float(yaw) % 90.0F);
      return angle <= 10.0F || angle >= 80.0F;
   }

   void rotations(ClientRotationEvent event) {
      if (this.active && this.hasAim && this.player == mc.thePlayer && this.world == mc.theWorld) {
         event.claimExactRotations(this.quantized[0], this.quantized[1], this.movementCorrection.isToggled(), this);
      }
   }

   void correctInput(PrePlayerInputEvent event) {
      if (this.movementCorrection.isToggled() && this.active() && this.hasAim && RotationHelper.get().ownsRotations(this)) {
         RotationHelper.correctInput(event, this.player.rotationYaw, RotationHelper.get().getServerYaw());
      }
   }

   void motion(PreMotionEvent event) {
      if (this.active() && this.player.movementInput.moveForward < 0.8F) {
         this.player.setSprinting(false);
         event.setSprinting(false);
      }

      this.fakeRotation();
   }

   private void fakeRotation() {
      int fake = (int)this.fakeRotation.getInput();
      if (fake != 0 && this.active()) {
         float yaw = this.player.rotationYaw;
         float pitch = this.player.rotationPitch;
         if (fake != 2) {
            long elapsed = System.currentTimeMillis() - this.fakeStartedAt;
            pitch = this.fakeStartPitch + Math.min((float)elapsed / 140.0F, 1.0F) * (84.5F - this.fakeStartPitch);
            if (fake == 3) {
               yaw += (float)(elapsed % 750L) / 750.0F * 360.0F;
            } else {
               if (!this.fakeYawReady) {
                  this.fakeYaw = yaw;
                  this.fakeYawReady = true;
               }

               this.fakeYaw = this.fakeYaw + MathHelper.wrapAngleTo180_float(PlayerUtils.movementAngle() - 0.01F - this.fakeYaw) * 0.4F;
               yaw = this.fakeYaw;
            }
         }

         RotationUtils.setFakeRotations(yaw, pitch);
      }
   }

   void sent(Packet<?> packet) {
      if (packet instanceof C03PacketPlayer) {
         this.packetBusy = false;
      } else if (packet instanceof C02PacketUseEntity
         || packet instanceof C0EPacketClickWindow
         || packet instanceof C0DPacketCloseWindow
         || packet instanceof C16PacketClientStatus status && status.getStatus() == EnumState.OPEN_INVENTORY_ACHIEVEMENT) {
         this.packetBusy = true;
      }

      if (this.recoveryBlocks > 0
         && packet instanceof C08PacketPlayerBlockPlacement placement
         && placement.getPlacedBlockDirection() != 255
         && placement.getStack() != null
         && placement.getStack().getItem() instanceof ItemBlock) {
         this.recoveryBlocks--;
      }
   }

   void setback() {
      this.pendingSetback = true;
   }

   boolean active() {
      return this.active && this.player == mc.thePlayer && this.world == mc.theWorld;
   }

   int serverSlot(int original) {
      return this.active() && this.serverSlot >= 0 ? this.serverSlot : original;
   }

   boolean safeWalk() {
      return this.active() && this.safeWalk.isToggled();
   }

   String placementState() {
      return this.placementState;
   }

   void pause() {
      RotationHelper.get().releaseRotations(this);
      if (this.jumpInjected && this.player == mc.thePlayer && this.player != null) {
         this.player.movementInput.jump = false;
      }

      this.jumpInjected = false;
      this.active = this.hasAim = this.diagonalPlacement = false;
      this.serverSlot = -1;
      if (this.player != null && this.player == mc.thePlayer && this.world == mc.theWorld && mc.playerController != null) {
         ((IAccessorPlayerControllerMP)mc.playerController).callSyncCurrentPlayItem();
      }
   }

   void renderPlaced() {
      if (!this.placedBlocks.isEmpty()) {
         long now = System.currentTimeMillis();
         Iterator<Entry<BlockPos, Long>> iterator = this.placedBlocks.entrySet().iterator();

         while (iterator.hasNext()) {
            Entry<BlockPos, Long> entry = iterator.next();
            float progress = (float)(now - entry.getValue()) / 500.0F;
            if (progress >= 1.0F || progress < 0.0F) {
               iterator.remove();
            } else if (this.highlightPlaced.isToggled() && mc.theWorld != null) {
               int color = this.highlightColorMode.getInput() == 1.0 ? this.highlightColor.getColor() : Theme.getGradient(Theme.DEFAULT_THEME_INDEX, 0.0);
               int alpha = (int)(this.highlightOpacity.getInput() / 100.0 * 255.0 * (1.0F - progress));
               if (alpha > 0) {
                  RenderUtils.renderBlockFill(entry.getKey(), Utils.mergeAlpha(color, alpha));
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

      int count = 0;

      for (int slot = 0; slot < 9; slot++) {
         ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
         if (usable(stack)) {
            count += stack.stackSize;
         }
      }

      return count;
   }
}
