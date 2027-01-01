package keystrokesmod.module.impl.player.clutch;

import io.github.raveninjection.client.event.game.MouseEvent;
import java.util.Arrays;
import java.util.List;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.SlotUpdateEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import keystrokesmod.mixin.impl.accessor.IAccessorPlayerControllerMP;
import keystrokesmod.module.Module;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.BlockUtils;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBanner;
import net.minecraft.block.BlockBeacon;
import net.minecraft.block.BlockButton;
import net.minecraft.block.BlockCactus;
import net.minecraft.block.BlockCarpet;
import net.minecraft.block.BlockClay;
import net.minecraft.block.BlockDaylightDetector;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockEndPortal;
import net.minecraft.block.BlockEndPortalFrame;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFlower;
import net.minecraft.block.BlockFlowerPot;
import net.minecraft.block.BlockGravel;
import net.minecraft.block.BlockLadder;
import net.minecraft.block.BlockLever;
import net.minecraft.block.BlockLilyPad;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockRailBase;
import net.minecraft.block.BlockRedstoneTorch;
import net.minecraft.block.BlockSand;
import net.minecraft.block.BlockSapling;
import net.minecraft.block.BlockSign;
import net.minecraft.block.BlockSkull;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.BlockSnow;
import net.minecraft.block.BlockSoulSand;
import net.minecraft.block.BlockStainedGlassPane;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.BlockTallGrass;
import net.minecraft.block.BlockTorch;
import net.minecraft.block.BlockTripWire;
import net.minecraft.block.BlockTripWireHook;
import net.minecraft.block.BlockWeb;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

public final class JadeClutch {
   private static final double MAX_CLUTCH_REACH = 4.5;
   private static final double[] FACE_POINTS = new double[]{0.5, 0.35, 0.65};
   private static final EnumFacing[] HORIZONTAL_FACINGS = new EnumFacing[]{EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.EAST};
   private static final Class<?>[] UNSUITABLE_BLOCKS = new Class[]{
      BlockSnow.class,
      BlockWeb.class,
      BlockSapling.class,
      BlockDaylightDetector.class,
      BlockBeacon.class,
      BlockBanner.class,
      BlockEndPortalFrame.class,
      BlockEndPortal.class,
      BlockLever.class,
      BlockButton.class,
      BlockSkull.class,
      BlockLiquid.class,
      BlockCactus.class,
      BlockDoublePlant.class,
      BlockLilyPad.class,
      BlockCarpet.class,
      BlockTripWire.class,
      BlockTripWireHook.class,
      BlockTallGrass.class,
      BlockFlower.class,
      BlockFlowerPot.class,
      BlockSign.class,
      BlockLadder.class,
      BlockTorch.class,
      BlockRedstoneTorch.class,
      BlockStairs.class,
      BlockSlab.class,
      BlockFence.class,
      BlockPane.class,
      BlockStainedGlassPane.class,
      BlockGravel.class,
      BlockClay.class,
      BlockSand.class,
      BlockSoulSand.class,
      BlockRailBase.class
   };
   private final Minecraft mc = Minecraft.getMinecraft();
   private final SliderSetting randomisation;
   private final SliderSetting fov;
   private final SliderSetting maxRotationSpeed;
   private final SliderSetting maxClutchLength;
   private final SliderSetting minimumFall;
   private final ButtonSetting ladder;
   private final ButtonSetting swapSlot;
   private final ButtonSetting holdingBlocks;
   private final ButtonSetting damaged;
   private final ButtonSetting inAir;
   private final ButtonSetting holdingRightClick;
   private final List<Setting> settings;
   private JadeClutch.Target target;
   private boolean clutching;
   private int placedThisFall;
   private int useCooldown;
   private int useCooldownTick = -1;
   private boolean damagedInAir;
   private boolean wasInAir;
   private BlockPos lastPlaced;
   private int previousHotbarSlot = -1;
   private int rememberedBlockSlot = -1;

   public JadeClutch() {
      this.randomisation = new SliderSetting("Randomisation", "%", 0.0, 0.0, 100.0, 1.0);
      this.fov = new SliderSetting("FOV", "°", 180.0, 1.0, 180.0, 1.0);
      this.maxRotationSpeed = new SliderSetting("Max Rotation Speed", "°", 180.0, 1.0, 180.0, 1.0);
      this.maxClutchLength = new SliderSetting("Max clutch length", "", 10.0, 1.0, 50.0, 1.0);
      this.minimumFall = new SliderSetting("Minimum Fall", " blocks", 4.0, 1.0, 20.0, 1.0);
      this.ladder = new ButtonSetting("Ladder", false);
      this.swapSlot = new ButtonSetting("Swap slot", true);
      this.holdingBlocks = new ButtonSetting("Holding blocks", true);
      this.damaged = new ButtonSetting("Damaged", false);
      this.inAir = new ButtonSetting("In air", true);
      this.holdingRightClick = new ButtonSetting("Holding right click", false);
      this.settings = Arrays.asList(
         this.randomisation,
         this.fov,
         this.maxRotationSpeed,
         this.maxClutchLength,
         this.minimumFall,
         this.ladder,
         this.swapSlot,
         this.holdingBlocks,
         this.damaged,
         this.inAir,
         this.holdingRightClick
      );
   }

   public List<Setting> settings() {
      return this.settings;
   }

   public void guiUpdate(Module module, boolean flag) {
      for (Setting setting : this.settings) {
         setting.setVisible(flag, module);
      }

      this.holdingBlocks.setVisible(flag && !this.swapSlot.isToggled(), module);
   }

   public void reset() {
      this.previousHotbarSlot = -1;
      this.rememberedBlockSlot = -1;
      this.placedThisFall = 0;
      this.damagedInAir = false;
      this.wasInAir = false;
      this.lastPlaced = null;
      this.target = null;
      this.clutching = false;
      this.useCooldown = 0;
      this.useCooldownTick = -1;
   }

   public void disable() {
      if (this.mc.thePlayer != null && this.previousHotbarSlot != -1) {
         this.setHotbarSlot(this.previousHotbarSlot);
      }

      this.reset();
   }

   public void onClientRotation(ClientRotationEvent clientRotationEvent) {
      if (Utils.nullCheck()) {
         this.target = null;
         float value = clientRotationEvent.yaw != null ? clientRotationEvent.yaw : RotationUtils.serverRotations[0];
         float value2 = clientRotationEvent.pitch != null ? clientRotationEvent.pitch : RotationUtils.serverRotations[1];
         if (this.canStartClutch()) {
            JadeClutch.Target target2 = this.countPlaceableBlocks() > 0 ? this.findBlockTarget(value, value2) : null;
            if (target2 == null && this.ladder.isToggled()) {
               target2 = this.findLadderTarget(value, value2);
            }

            if (target2 != null) {
               this.target = this.limitRotationStep(target2, value, value2);
               this.clutching = true;
               clientRotationEvent.setYaw(this.target.yaw);
               clientRotationEvent.setPitch(this.target.pitch);
               return;
            }
         }

         this.clutching = false;
      }
   }

   public void onPreMotion(PreMotionEvent preMotionEvent) {
      if (Utils.nullCheck()) {
         if (this.mc.thePlayer.hurtTime > 0 && !this.mc.thePlayer.onGround) {
            this.damagedInAir = true;
         }

         if (this.mc.thePlayer.onGround) {
            if (this.wasInAir) {
               this.placedThisFall = 0;
               this.damagedInAir = false;
               this.clutching = false;
            }

            this.wasInAir = false;
         } else {
            this.wasInAir = true;
         }

         if (!this.clutching && this.previousHotbarSlot != -1) {
            this.setHotbarSlot(this.previousHotbarSlot);
            this.previousHotbarSlot = -1;
            this.rememberedBlockSlot = -1;
         }

         if (this.target != null) {
            if (this.isItemUseBlocked()) {
               this.target = null;
               this.clutching = false;
            } else {
               preMotionEvent.setYaw(this.target.yaw);
               preMotionEvent.setPitch(this.target.pitch);
               BlockPos blockPos = this.target.support.offset(this.target.face);
               if (!this.isReplaceableAt(blockPos) || !this.target.ladder && this.overlapsPlayer(blockPos) || !this.isSolidSupportAt(this.target.support)) {
                  this.target = null;
               } else if (!this.target.aimed) {
                  this.target = null;
               } else if (this.target.ladder ? this.equipLadder() : this.hasPlaceableBlock() && this.equipBlocks()) {
                  double amount = this.clutchReach();
                  MovingObjectPosition movingObjectPosition = this.traceThroughUncollidable(amount, this.target.yaw, this.target.pitch);
                  Vec3 hitVec2 = this.target.hitVec;
                  if (this.hitsTarget(this.target, movingObjectPosition)) {
                     hitVec2 = movingObjectPosition.hitVec;
                  } else if (!this.isWithinReach(hitVec2, amount)) {
                     this.target = null;
                     return;
                  }

                  if (this.isMining()) {
                     this.stopMining();
                     this.target = null;
                  } else {
                     this.stopMining();
                     ((IAccessorMinecraft)this.mc).setRightClickDelayTimer(0);
                     if (this.placeBlockAt(this.target.support, this.target.face, hitVec2)) {
                        this.placedThisFall++;
                        this.lastPlaced = this.target.support.offset(this.target.face);
                        ((IAccessorMinecraft)this.mc).setRightClickDelayTimer(0);
                     }

                     this.target = null;
                  }
               } else {
                  this.target = null;
               }
            }
         }
      }
   }

   public void onMouse(MouseEvent mouseEvent) {
      if (Utils.nullCheck() && !this.mc.thePlayer.onGround && this.isActivelyClutching() && mouseEvent.button == 0) {
         mouseEvent.setCanceled(true);
      }
   }

   public void onSlotUpdate(SlotUpdateEvent slotUpdateEvent) {
      if (this.swapSlot.isToggled() && this.isActivelyClutching()) {
         this.previousHotbarSlot = slotUpdateEvent.slot;
         slotUpdateEvent.setCanceled(true);
      }
   }

   public boolean isActivelyClutching() {
      return this.clutching || this.target != null;
   }

   private boolean canStartClutch() {
      if (this.isItemUseBlocked()) {
         return false;
      }

      if (this.inAir.isToggled() && this.mc.thePlayer.onGround) {
         return false;
      }

      if (this.holdingRightClick.isToggled() && !Mouse.isButtonDown(1)) {
         return false;
      }

      if (this.damaged.isToggled() && !this.damagedInAir) {
         return false;
      }

      if (!this.swapSlot.isToggled() && this.holdingBlocks.isToggled() && !this.isPlaceableBlockStack(this.mc.thePlayer.getHeldItem())) {
         return false;
      }

      if (this.placedThisFall >= (int)this.maxClutchLength.getInput()) {
         return false;
      }

      if (this.countPlaceableBlocks() > 0 || this.ladder.isToggled() && this.findLadderSlot() != -1) {
         if (this.mc.thePlayer.motionY >= 0.0) {
            return false;
         }

         if (this.landsSoon()) {
            return false;
         }

         int index = this.fallDistanceToGround();
         return index == -1 || index >= (int)this.minimumFall.getInput();
      } else {
         return false;
      }
   }

   private int fallDistanceToGround() {
      int index = MathHelper.floor_double(this.mc.thePlayer.posX);
      int index2 = MathHelper.floor_double(this.mc.thePlayer.posZ);
      int index3 = MathHelper.floor_double(this.mc.thePlayer.posY) - 1;

      for (int i = index3; i >= 0; i--) {
         Block blockState = this.mc.theWorld.getBlockState(new BlockPos(index, i, index2)).getBlock();
         if (blockState.getMaterial() != Material.air && !(blockState instanceof BlockLiquid)) {
            return index3 - i;
         }
      }

      return -1;
   }

   private JadeClutch.Target findBlockTarget(float value, float value2) {
      AxisAlignedBB entityBoundingBox = this.mc.thePlayer.getEntityBoundingBox();
      double amount = this.mc.thePlayer.posX + this.mc.thePlayer.motionX * 4.0;
      double amount2 = this.mc.thePlayer.posY + this.mc.thePlayer.motionY * 4.0;
      double amount3 = this.mc.thePlayer.posZ + this.mc.thePlayer.motionZ * 4.0;
      int index = MathHelper.floor_double(Math.min(entityBoundingBox.minX, entityBoundingBox.minX + this.mc.thePlayer.motionX * 4.0)) - 2;
      int index2 = MathHelper.floor_double(Math.max(entityBoundingBox.maxX, entityBoundingBox.maxX + this.mc.thePlayer.motionX * 4.0)) + 2;
      int index3 = MathHelper.floor_double(Math.min(entityBoundingBox.minZ, entityBoundingBox.minZ + this.mc.thePlayer.motionZ * 4.0)) - 2;
      int index4 = MathHelper.floor_double(Math.max(entityBoundingBox.maxZ, entityBoundingBox.maxZ + this.mc.thePlayer.motionZ * 4.0)) + 2;
      int index5 = MathHelper.floor_double(this.mc.thePlayer.posY);
      int index6 = Math.max(0, MathHelper.floor_double(Math.min(this.mc.thePlayer.posY, amount2)) - 5);
      float input = (float)(this.randomisation.getInput() / 100.0 * 5.0);
      JadeClutch.Target target = null;
      boolean flag = false;
      double amount4 = Double.MAX_VALUE;

      for (int i = index5; i >= index6; i--) {
         for (int j = index; j <= index2; j++) {
            for (int k = index3; k <= index4; k++) {
               BlockPos blockPos = new BlockPos(j, i, k);
               if (this.isReplaceableAt(blockPos) && !this.overlapsPlayer(blockPos)) {
                  boolean flag2 = this.isOnFallPath(blockPos);

                  for (EnumFacing enumFacing : EnumFacing.values()) {
                     BlockPos blockPos2 = blockPos.offset(enumFacing);
                     if (this.isSolidSupportAt(blockPos2) && !(this.mc.theWorld.getBlockState(blockPos2).getBlock() instanceof BlockLiquid) && blockPos2.getY() < index5 + 2
                        )
                      {
                        EnumFacing opposite = enumFacing.getOpposite();
                        if (opposite != EnumFacing.DOWN) {
                           boolean flag3 = opposite == EnumFacing.UP || blockPos.getY() == blockPos2.getY();
                           if (flag3 && (opposite == EnumFacing.UP || this.isReplaceableAt(blockPos2.up()))) {
                              for (double amount5 : FACE_POINTS) {
                                 for (double amount6 : FACE_POINTS) {
                                    Vec3 vec3 = this.pointOnFace(blockPos2, opposite, amount5, amount6);
                                    float[] values2 = this.anglesToPoint(vec3, value, value2);
                                    if (values2 != null) {
                                       float value3 = MathHelper.wrapAngleTo180_float(values2[0] - value);
                                       float value4 = values2[1] - value2;
                                       if (!(Math.sqrt(value3 * value3 + value4 * value4) > (float)this.fov.getInput())) {
                                          MovingObjectPosition movingObjectPosition = RotationUtils.rayCastBlock(this.clutchReach(), values2[0], values2[1]);
                                          if (movingObjectPosition != null && movingObjectPosition.getBlockPos().equals(blockPos2) && movingObjectPosition.sideHit == opposite) {
                                             double amount7 = blockPos.getX() + 0.5 - amount;
                                             double amount8 = blockPos.getY() + 0.5 - amount2;
                                             double amount9 = blockPos.getZ() + 0.5 - amount3;
                                             double amount10 = Math.sqrt(amount7 * amount7 + amount9 * amount9) * 5.0
                                                + Math.abs(amount8) * 1.5
                                                + Math.abs(value3) * 0.03
                                                + Math.abs(value4) * 0.03;
                                             if (!flag2) {
                                                amount10 += 30.0;
                                             }

                                             if (flag2 && !flag || flag2 == flag && amount10 < amount4) {
                                                flag = flag2;
                                                amount4 = amount10;
                                                target = new JadeClutch.Target(blockPos2, opposite, vec3, values2[0], values2[1], true, false);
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
               }
            }
         }
      }

      if (target != null && input > 0.0F) {
         float value5 = target.yaw + (float)(Math.random() * 2.0 - 1.0) * input;
         float value6 = MathHelper.clamp_float(target.pitch + (float)(Math.random() * 2.0 - 1.0) * input, -90.0F, 90.0F);
         MovingObjectPosition movingObjectPosition2 = RotationUtils.rayCastBlock(this.clutchReach(), value5, value6);
         if (movingObjectPosition2 != null && movingObjectPosition2.getBlockPos().equals(target.support) && movingObjectPosition2.sideHit == target.face) {
            target = new JadeClutch.Target(target.support, target.face, movingObjectPosition2.hitVec, value5, value6, true, target.ladder);
         }
      }

      return target;
   }

   private JadeClutch.Target findLadderTarget(float value, float value2) {
      if (this.findLadderSlot() == -1) {
         return null;
      }

      JadeClutch.Target target = null;
      double amount = Double.MAX_VALUE;
      double posY2 = this.mc.thePlayer.posY;
      double motionY2 = this.mc.thePlayer.motionY;

      for (int i = 1; i <= 12; i++) {
         double amount2 = this.mc.thePlayer.posX + this.mc.thePlayer.motionX * i;
         double amount3 = this.mc.thePlayer.posZ + this.mc.thePlayer.motionZ * i;
         posY2 += motionY2;
         motionY2 = (motionY2 - 0.08) * 0.98;
         BlockPos blockPos = new BlockPos(MathHelper.floor_double(amount2), MathHelper.floor_double(posY2 + 0.2), MathHelper.floor_double(amount3));
         if (this.isReplaceableAt(blockPos) && blockPos.getY() < MathHelper.floor_double(this.mc.thePlayer.posY + this.mc.thePlayer.getEyeHeight())) {
            for (EnumFacing enumFacing : HORIZONTAL_FACINGS) {
               BlockPos opposite = blockPos.offset(enumFacing.getOpposite());
               if (this.isSolidSupportAt(opposite)) {
                  for (double amount4 : FACE_POINTS) {
                     for (double amount5 : FACE_POINTS) {
                        Vec3 vec3 = this.pointOnFace(opposite, enumFacing, amount4, amount5);
                        float[] values = this.anglesToPoint(vec3, value, value2);
                        if (values != null) {
                           MovingObjectPosition movingObjectPosition = RotationUtils.rayCastBlock(this.clutchReach(), values[0], values[1]);
                           if (movingObjectPosition != null && movingObjectPosition.getBlockPos().equals(opposite) && movingObjectPosition.sideHit == enumFacing) {
                              double amount6 = blockPos.getX() + 0.5 - amount2;
                              double amount7 = blockPos.getZ() + 0.5 - amount3;
                              double amount8 = i * 2.0
                                 + Math.sqrt(amount6 * amount6 + amount7 * amount7)
                                 + Math.abs(MathHelper.wrapAngleTo180_float(values[0] - value)) * 0.03;
                              if (amount8 < amount) {
                                 amount = amount8;
                                 target = new JadeClutch.Target(opposite, enumFacing, vec3, values[0], values[1], true, true);
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      return target;
   }

   private JadeClutch.Target limitRotationStep(JadeClutch.Target target, float value, float value2) {
      float value3 = MathHelper.wrapAngleTo180_float(target.yaw - value);
      float value4 = target.pitch - value2;
      float value5 = MathHelper.sqrt_float(value3 * value3 + value4 * value4);
      float input = (float)this.maxRotationSpeed.getInput();
      if (!(value5 <= input) && !(value5 < 0.001F)) {
         float value6 = input / value5;
         float value7 = value + value3 * value6;
         float value8 = MathHelper.clamp_float(value2 + value4 * value6, -90.0F, 90.0F);
         MovingObjectPosition movingObjectPosition = RotationUtils.rayCastBlock(this.clutchReach(), value7, value8);
         boolean flag = movingObjectPosition != null && movingObjectPosition.getBlockPos().equals(target.support) && movingObjectPosition.sideHit == target.face;
         return new JadeClutch.Target(target.support, target.face, flag ? movingObjectPosition.hitVec : target.hitVec, value7, value8, flag, target.ladder);
      } else {
         return target;
      }
   }

   private boolean placeBlockAt(BlockPos blockPos, EnumFacing enumFacing, Vec3 vec3) {
      ItemStack heldItem = this.mc.thePlayer.getHeldItem();
      if (!this.isPlaceableBlockStack(heldItem)) {
         return false;
      }

      boolean flag = this.mc.playerController.onPlayerRightClick(this.mc.thePlayer, this.mc.theWorld, heldItem, blockPos, enumFacing, vec3);
      if (flag) {
         this.mc.thePlayer.swingItem();
      }

      return flag;
   }

   private boolean isItemUseBlocked() {
      int ticksExisted2 = this.mc.thePlayer.ticksExisted;
      if (this.useCooldownTick != ticksExisted2) {
         this.useCooldownTick = ticksExisted2;
         if (this.mc.thePlayer.isUsingItem() || this.mc.thePlayer.isBlocking()) {
            this.useCooldown = 3;
         } else if (this.useCooldown > 0) {
            this.useCooldown--;
         }
      }

      return this.mc.thePlayer.isUsingItem() || this.mc.thePlayer.isBlocking() || this.useCooldown > 0;
   }

   private boolean isMining() {
      if (this.mc.playerController == null) {
         return false;
      }

      int keyCode = this.mc.gameSettings.keyBindAttack.getKeyCode();
      boolean flag = keyCode < 0 ? Mouse.isButtonDown(keyCode + 100) : keyCode > 0 && Keyboard.isKeyDown(keyCode);
      return flag || this.mc.playerController.getIsHittingBlock() || ((IAccessorPlayerControllerMP)this.mc.playerController).getCurBlockDamageMP() > 0.0F;
   }

   private void stopMining() {
      KeyBinding.setKeyBindState(this.mc.gameSettings.keyBindAttack.getKeyCode(), false);
      IAccessorPlayerControllerMP playerController2 = (IAccessorPlayerControllerMP)this.mc.playerController;
      playerController2.setIsHittingBlock(false);
      playerController2.setCurBlockDamageMP(0.0F);
      playerController2.setBlockHitDelay(0);
   }

   private boolean isReplaceableAt(BlockPos blockPos) {
      Block block = BlockUtils.getBlock(blockPos);
      return block != null && !(block instanceof BlockLiquid) && (block.getMaterial() == Material.air || block.isReplaceable(this.mc.theWorld, blockPos));
   }

   private boolean isPlaceableBlockStack(ItemStack itemStack) {
      if (itemStack != null && itemStack.getItem() instanceof ItemBlock) {
         Block block = ((ItemBlock)itemStack.getItem()).getBlock();
         return block == Blocks.ladder || suitableBlock(block);
      } else {
         return false;
      }
   }

   private static boolean suitableBlock(Block block) {
      if (block != null && !BlockUtils.isInteractable(block)) {
         for (Class type : UNSUITABLE_BLOCKS) {
            if (type.isAssignableFrom(block.getClass())) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private static boolean suitableStack(ItemStack itemStack) {
      return itemStack != null && itemStack.getItem() instanceof ItemBlock && suitableBlock(((ItemBlock)itemStack.getItem()).getBlock());
   }

   private boolean overlapsPlayer(BlockPos blockPos) {
      AxisAlignedBB entityBoundingBox = this.mc.thePlayer.getEntityBoundingBox();
      return blockPos.getY() >= MathHelper.floor_double(entityBoundingBox.minY)
         ? true
         : entityBoundingBox.maxX > blockPos.getX()
            && entityBoundingBox.minX < blockPos.getX() + 1.0
            && entityBoundingBox.maxY > blockPos.getY()
            && entityBoundingBox.minY < blockPos.getY() + 1.0
            && entityBoundingBox.maxZ > blockPos.getZ()
            && entityBoundingBox.minZ < blockPos.getZ() + 1.0;
   }

   private boolean isSolidSupportAt(BlockPos blockPos) {
      Block block = BlockUtils.getBlock(blockPos);
      return !block.isReplaceable(this.mc.theWorld, blockPos) && !BlockUtils.isInteractable(block) && !(block instanceof BlockLiquid);
   }

   private boolean isOnFallPath(BlockPos blockPos) {
      int index = this.ticksUntilHeight(blockPos.getY() + 1.0);
      if (index < 0) {
         return false;
      }

      double amount = this.mc.thePlayer.posX + this.mc.thePlayer.motionX * index;
      double amount2 = this.mc.thePlayer.posZ + this.mc.thePlayer.motionZ * index;
      return Math.abs(amount - (blockPos.getX() + 0.5)) <= 1.45 && Math.abs(amount2 - (blockPos.getZ() + 0.5)) <= 1.45;
   }

   private boolean landsSoon() {
      double posY2 = this.mc.thePlayer.posY;
      double motionY2 = this.mc.thePlayer.motionY;

      for (int i = 1; i <= 8; i++) {
         double amount = this.mc.thePlayer.posX + this.mc.thePlayer.motionX * i;
         double amount2 = this.mc.thePlayer.posZ + this.mc.thePlayer.motionZ * i;
         posY2 += motionY2;
         motionY2 = (motionY2 - 0.08) * 0.98;
         BlockPos blockPos = new BlockPos(MathHelper.floor_double(amount), MathHelper.floor_double(posY2) - 1, MathHelper.floor_double(amount2));
         if (this.isLandingBlockSolid(blockPos)) {
            return true;
         }
      }

      return false;
   }

   private boolean isLandingBlockSolid(BlockPos blockPos) {
      if (this.lastPlaced != null && this.lastPlaced.equals(blockPos)) {
         return true;
      }

      Block block = BlockUtils.getBlock(blockPos);
      return block != null && block.getMaterial() != Material.air && !(block instanceof BlockLiquid) && !block.isReplaceable(this.mc.theWorld, blockPos);
   }

   private int ticksUntilHeight(double amount) {
      double posY2 = this.mc.thePlayer.posY;
      double motionY2 = this.mc.thePlayer.motionY;

      for (int i = 1; i <= 12; i++) {
         posY2 += motionY2;
         motionY2 = (motionY2 - 0.08) * 0.98;
         if (posY2 <= amount + 0.05) {
            return i;
         }
      }

      return -1;
   }

   private boolean hasPlaceableBlock() {
      return this.swapSlot.isToggled() && this.findBlockSlot() != -1 ? true : suitableStack(this.mc.thePlayer.getHeldItem());
   }

   private boolean equipBlocks() {
      int blockSlot = this.findBlockSlot();
      if (blockSlot == -1) {
         return false;
      }

      if (this.rememberedBlockSlot == -1) {
         this.rememberedBlockSlot = blockSlot;
      }

      if (this.previousHotbarSlot == -1) {
         this.previousHotbarSlot = this.mc.thePlayer.inventory.currentItem;
      }

      if (this.swapSlot.isToggled()) {
         this.setHotbarSlot(blockSlot);
      }

      if (suitableStack(this.mc.thePlayer.getHeldItem())) {
         return true;
      }

      this.rememberedBlockSlot = -1;
      return false;
   }

   private boolean equipLadder() {
      int ladderSlot = this.findLadderSlot();
      if (ladderSlot == -1) {
         return false;
      }

      if (this.previousHotbarSlot == -1) {
         this.previousHotbarSlot = this.mc.thePlayer.inventory.currentItem;
      }

      this.setHotbarSlot(ladderSlot);
      ItemStack heldItem = this.mc.thePlayer.getHeldItem();
      return heldItem != null && heldItem.getItem() instanceof ItemBlock && ((ItemBlock)heldItem.getItem()).getBlock() == Blocks.ladder;
   }

   private int findBlockSlot() {
      int index = -1;
      int index2 = -1;

      for (int i = 0; i < 9; i++) {
         ItemStack itemStack = this.mc.thePlayer.inventory.mainInventory[i];
         if (suitableStack(itemStack) && itemStack.stackSize > index2) {
            index2 = itemStack.stackSize;
            index = i;
         }
      }

      return index;
   }

   private int findLadderSlot() {
      int index = -1;
      int index2 = -1;

      for (int i = 0; i < 9; i++) {
         ItemStack itemStack = this.mc.thePlayer.inventory.mainInventory[i];
         if (itemStack != null && itemStack.getItem() instanceof ItemBlock && ((ItemBlock)itemStack.getItem()).getBlock() == Blocks.ladder && itemStack.stackSize > index2) {
            index2 = itemStack.stackSize;
            index = i;
         }
      }

      return index;
   }

   private int countPlaceableBlocks() {
      int index = 0;

      for (int i = 0; i < 9; i++) {
         ItemStack itemStack = this.mc.thePlayer.inventory.mainInventory[i];
         if (suitableStack(itemStack)) {
            index += itemStack.stackSize;
         }
      }

      return index;
   }

   private void setHotbarSlot(int index) {
      if (index >= 0 && index <= 8 && this.mc.thePlayer.inventory.currentItem != index) {
         this.mc.thePlayer.inventory.currentItem = index;
         ((IAccessorPlayerControllerMP)this.mc.playerController).callSyncCurrentPlayItem();
      }
   }

   private double clutchReach() {
      return Math.min(4.5, this.mc.playerController.getBlockReachDistance());
   }

   private boolean isWithinReach(Vec3 vec3, double amount) {
      return vec3 != null && this.mc.thePlayer.getPositionEyes(1.0F).distanceTo(vec3) <= amount + 0.01;
   }

   private boolean hitsTarget(JadeClutch.Target target, MovingObjectPosition movingObjectPosition) {
      return target != null
         && movingObjectPosition != null
         && movingObjectPosition.typeOfHit == MovingObjectType.BLOCK
         && target.support.equals(movingObjectPosition.getBlockPos())
         && target.face == movingObjectPosition.sideHit;
   }

   private MovingObjectPosition traceThroughUncollidable(double amount, float value, float value2) {
      Vec3 positionEyes = this.mc.thePlayer.getPositionEyes(1.0F);
      Vec3 lookVec = Utils.getLookVec(value, value2);
      return this.mc.theWorld.rayTraceBlocks(positionEyes, positionEyes.addVector(lookVec.xCoord * amount, lookVec.yCoord * amount, lookVec.zCoord * amount), false, false, true);
   }

   private float[] anglesToPoint(Vec3 vec3, float value, float value2) {
      Vec3 positionEyes = this.mc.thePlayer.getPositionEyes(1.0F);
      double amount = vec3.xCoord - positionEyes.xCoord;
      double amount2 = vec3.yCoord - positionEyes.yCoord;
      double amount3 = vec3.zCoord - positionEyes.zCoord;
      double amount4 = this.clutchReach();
      if (amount * amount + amount2 * amount2 + amount3 * amount3 > amount4 * amount4) {
         return null;
      }

      double amount5 = amount * amount + amount3 * amount3;
      float value3 = amount5 < 1.0E-8 ? value : value + MathHelper.wrapAngleTo180_float((float)(Math.atan2(amount3, amount) * (180.0 / Math.PI)) - 90.0F - value);
      float value4 = MathHelper.clamp_float((float)(-(Math.atan2(amount2, Math.sqrt(amount5)) * (180.0 / Math.PI))), -90.0F, 90.0F);
      return RotationUtils.fixRotation(value3, value4, value, value2);
   }

   private Vec3 pointOnFace(BlockPos blockPos, EnumFacing enumFacing, double amount, double amount2) {
      double amount3 = blockPos.getX() + 0.5 + enumFacing.getFrontOffsetX() * 0.5;
      double amount4 = blockPos.getY() + 0.5 + enumFacing.getFrontOffsetY() * 0.5;
      double amount5 = blockPos.getZ() + 0.5 + enumFacing.getFrontOffsetZ() * 0.5;
      switch (enumFacing) {
         case UP:
         case DOWN:
            amount3 = blockPos.getX() + amount;
            amount5 = blockPos.getZ() + amount2;
            break;
         case EAST:
         case WEST:
            amount4 = blockPos.getY() + amount;
            amount5 = blockPos.getZ() + amount2;
            break;
         case NORTH:
         case SOUTH:
            amount3 = blockPos.getX() + amount;
            amount4 = blockPos.getY() + amount2;
      }

      return new Vec3(amount3, amount4, amount5);
   }

   private static final class Target {
      final BlockPos support;
      final EnumFacing face;
      final Vec3 hitVec;
      final float yaw;
      final float pitch;
      final boolean aimed;
      final boolean ladder;

      Target(BlockPos blockPos, EnumFacing enumFacing, Vec3 vec3, float value, float value2, boolean flag, boolean flag2) {
         this.support = blockPos;
         this.face = enumFacing;
         this.hitVec = vec3;
         this.yaw = value;
         this.pitch = value2;
         this.aimed = flag;
         this.ladder = flag2;
      }
   }
}
