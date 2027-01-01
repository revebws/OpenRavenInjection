package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.concurrent.ThreadLocalRandom;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.event.PostEntityUpdateStepEvent;
import keystrokesmod.event.PreEntityUpdateStepEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.PreSlotScrollEvent;
import keystrokesmod.event.RightClickMouseEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorKeyBinding;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.BlockUtils;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.font.FontManager;
import keystrokesmod.utility.font.RavenFontRenderer;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLadder;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.BlockPos.MutableBlockPos;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;

public class BridgeAssist extends Module {
   private static final EnumFacing[] SIDES = new EnumFacing[]{EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.EAST, EnumFacing.WEST};
   private static final float SOURCE_EDGE_JITTER_MAX = 0.15F;
   private static final float SOURCE_MOVEMENT_SCALE = 0.98F;
   private static final float SOURCE_MOVEMENT_EPSILON_SQUARED = 1.0E-4F;
   private static final float SOURCE_MOVEMENT_OUTPUT_SCALE = 0.9999998F;
   private static final BridgeAssist.SmoothRandom EDGE_RANDOM = new BridgeAssist.SmoothRandom();
   private static final BridgeAssist.SmoothRandom DELAY_RANDOM = new BridgeAssist.SmoothRandom();
   private static final BridgeAssist.SmoothRandom DELAY_BURST_CHANCE = new BridgeAssist.SmoothRandom();
   private final GroupSetting mainGroup;
   private final SliderSetting edgeOffset;
   private final SliderSetting unsneakDelay;
   private final SliderSetting selectBlocks;
   private final SliderSetting sneakMode;
   private final SliderSetting sneakEvery;
   private final ButtonSetting randomize;
   private final ButtonSetting sneakOnJump;
   private final ButtonSetting alwaysSneakWhileJumping;
   private final ButtonSetting avoidDoubleSneaking;
   private final ButtonSetting preventGodbridge;
   private final ButtonSetting prePlace;
   private final ButtonSetting aimOnJump;
   private final ButtonSetting aimOnDoubleSneak;
   private final ButtonSetting disableHotbarScrolling;
   private final GroupSetting conditionsGroup;
   private final ButtonSetting requireSneak;
   private final ButtonSetting requireHoldingBlocks;
   private final ButtonSetting requireHoldingRightClick;
   private final ButtonSetting requireLookingDown;
   private final ButtonSetting requireNotForward;
   private final GroupSetting hudGroup;
   private final SliderSetting hudFontSetting;
   private final SliderSetting hudScale;
   private final ButtonSetting blocksHud;
   private boolean sneakLatch;
   private boolean packetSneaking;
   private boolean selectBlocksThisTick;
   private boolean unsneakTimerInitialized;
   private boolean allowDoubleSneakClick = true;
   private boolean cornerHitSeen;
   private long lastCornerHitMs;
   private long doubleSneakBlockStartMs;
   private boolean hadHeldBlock;
   private int lastHotbarSlot = -1;
   private int rightClickGuard;
   private int holdingBlockGrace;
   private float unsneakTimer;
   private int activeSneakMode;
   private int placementCount;
   private boolean sneakPulsePending;
   private long fadeStart;
   private long lastPlacement;
   private int countTick = -1;
   private int cachedCount = -1;
   private String countLabel = "";
   private String fontName;
   private RavenFontRenderer hudFont;
   private long fontGeneration = -1L;
   private final MutableBlockPos edgeCheckPos = new MutableBlockPos();

   public BridgeAssist() {
      super("Bridge Assist", category.player);
      this.registerSetting(this.mainGroup = new GroupSetting("Main"));
      this.mainGroup.setOpened(true);
      this.registerSetting(this.edgeOffset = new SliderSetting(this.mainGroup, "Edge offset", " blocks", 0.2, 0.0, 0.3, 0.01) {
         @Override
         public double setValue(double newValue) {
            double snapped = super.setValue(newValue);
            if (snapped > 0.3) {
               this.setValueRaw(0.3);
               return 0.3;
            } else {
               return snapped;
            }
         }
      });
      this.registerSetting(this.unsneakDelay = new SliderSetting(this.mainGroup, "Unsneak delay", 3.0, 1.0, 6.0, 0.1));
      this.registerSetting(this.selectBlocks = new SliderSetting(this.mainGroup, "Select blocks", 1, new String[]{"No", "On depletion", "Always"}));
      this.registerSetting(this.sneakMode = new SliderSetting(this.mainGroup, "Sneak mode", 0, new String[]{"Input", "Packet"}));
      this.registerSetting(this.sneakEvery = new SliderSetting(this.mainGroup, "Sneak every", " blocks", "Disabled", 0.0, 0.0, 8.0, 1.0));
      this.registerSetting(this.randomize = new ButtonSetting(this.mainGroup, "Randomize", true));
      this.registerSetting(this.sneakOnJump = new ButtonSetting(this.mainGroup, "Sneak on jump", false));
      this.registerSetting(this.alwaysSneakWhileJumping = new ButtonSetting(this.mainGroup, "Always sneak while jumping", false));
      this.registerSetting(this.avoidDoubleSneaking = new ButtonSetting(this.mainGroup, "Avoid double-sneaking", false));
      this.registerSetting(this.preventGodbridge = new ButtonSetting(this.mainGroup, "Prevent godbridge", false));
      this.registerSetting(this.prePlace = new ButtonSetting(this.mainGroup, "Pre place", false));
      this.registerSetting(this.aimOnJump = new ButtonSetting(this.mainGroup, "Aim on jump", false));
      this.registerSetting(this.aimOnDoubleSneak = new ButtonSetting(this.mainGroup, "Aim on double-sneak", false));
      this.registerSetting(this.disableHotbarScrolling = new ButtonSetting(this.mainGroup, "Disable hotbar scrolling", false));
      this.registerSetting(this.conditionsGroup = new GroupSetting("Conditions"));
      this.registerSetting(this.requireSneak = new ButtonSetting(this.conditionsGroup, "Sneak key pressed", false));
      this.registerSetting(this.requireHoldingBlocks = new ButtonSetting(this.conditionsGroup, "Holding blocks", false));
      this.registerSetting(this.requireHoldingRightClick = new ButtonSetting(this.conditionsGroup, "Holding right click", false));
      this.registerSetting(this.requireLookingDown = new ButtonSetting(this.conditionsGroup, "Looking down", false));
      this.registerSetting(this.requireNotForward = new ButtonSetting(this.conditionsGroup, "Not moving forward", false));
      this.registerSetting(this.hudGroup = new GroupSetting("HUD"));
      this.registerSetting(this.hudFontSetting = new SliderSetting(this.hudGroup, "Font", 1, new String[]{"Minecraft", "Inter"}));
      this.registerSetting(this.hudScale = new SliderSetting(this.hudGroup, "Scale", "x", 1.0, 0.5, 2.0, 0.05));
      this.registerSetting(this.blocksHud = new ButtonSetting(this.hudGroup, "Blocks HUD", false));
      this.closetModule = true;
      this.liteModule = true;
      this.guiUpdate();
   }

   @Override
   public String getInfo() {
      double value = Math.min(0.3, Math.max(0.0, this.edgeOffset.getInput()));
      BigDecimal rounded = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros();
      return rounded.scale() <= 0 ? String.valueOf(rounded.intValue()) : rounded.toPlainString();
   }

   @Override
   public void guiUpdate() {
      this.syncSneakMode();
      this.alwaysSneakWhileJumping.setVisible(this.sneakOnJump.isToggled(), this);
      this.hudFontSetting.setVisible(this.blocksHud.isToggled(), this);
      this.hudScale.setVisible(this.blocksHud.isToggled(), this);
   }

   @Override
   public void guiButtonToggled(ButtonSetting b) {
      if (b == this.sneakOnJump || b == this.blocksHud) {
         this.guiUpdate();
      }
   }

   @Override
   public void onEnable() {
      this.activeSneakMode = (int)this.sneakMode.getInput();
   }

   @Override
   public void onDisable() {
      this.resetState();
   }

   @SubscribeEvent
   public void onWorldUnload(Unload e) {
      this.resetState();
   }

   private void resetState() {
      if (this.sneakLatch && mc.gameSettings != null && !this.isPacketSneakMode()) {
         setSneakPressed(Utils.isBindDown(mc.gameSettings.keyBindSneak));
      }

      this.sneakLatch = false;
      this.packetSneaking = false;
      this.selectBlocksThisTick = false;
      this.rightClickGuard = 0;
      this.holdingBlockGrace = 0;
      this.unsneakTimer = 0.0F;
      this.unsneakTimerInitialized = false;
      this.allowDoubleSneakClick = true;
      this.cornerHitSeen = false;
      this.lastCornerHitMs = 0L;
      this.doubleSneakBlockStartMs = 0L;
      this.hadHeldBlock = false;
      this.lastHotbarSlot = -1;
      this.placementCount = 0;
      this.sneakPulsePending = false;
      this.fadeStart = 0L;
      this.lastPlacement = 0L;
      this.countTick = -1;
      this.cachedCount = -1;
   }

   private void syncSneakMode() {
      int selected = (int)this.sneakMode.getInput();
      if (this.activeSneakMode != selected) {
         if (this.sneakLatch && mc.gameSettings != null && this.activeSneakMode == 0) {
            setSneakPressed(Utils.isBindDown(mc.gameSettings.keyBindSneak));
         }

         this.sneakLatch = false;
         this.packetSneaking = false;
         this.activeSneakMode = selected;
      }
   }

   private boolean isPacketSneakMode() {
      return (int)this.sneakMode.getInput() == 1;
   }

   @SubscribeEvent
   public void onPreEntityUpdateStep(PreEntityUpdateStepEvent event) {
      this.syncSneakMode();
      this.selectBlocksThisTick = false;
      if (mc.thePlayer != null && mc.theWorld != null && mc.inGameHasFocus && mc.currentScreen == null && !mc.thePlayer.capabilities.isFlying) {
         if (this.rightClickGuard > 0) {
            this.rightClickGuard--;
         }

         EntityPlayerSP player = mc.thePlayer;
         if (player.inventory.currentItem != this.lastHotbarSlot) {
            this.lastHotbarSlot = player.inventory.currentItem;
            this.hadHeldBlock = validBlock(player.getHeldItem());
         } else if (validBlock(player.getHeldItem())) {
            this.hadHeldBlock = true;
         }

         boolean physicalSneak = Utils.isBindDown(mc.gameSettings.keyBindSneak);
         boolean failed = physicalSneak != this.requireSneak.isToggled();
         if (!failed && this.requireLookingDown.isToggled() && player.rotationPitch < 65.0F) {
            failed = true;
         }

         if (!failed && this.requireNotForward.isToggled() && player.moveForward > 0.0F) {
            failed = true;
         }

         if (!failed && this.requireHoldingRightClick.isToggled() && !Utils.isBindDown(mc.gameSettings.keyBindUseItem)) {
            failed = true;
         }

         if (failed) {
            if (this.sneakLatch) {
               if (!this.isPacketSneakMode()) {
                  setSneakPressed(physicalSneak);
               }

               this.sneakLatch = false;
               this.packetSneaking = false;
            }

            this.placementCount = 0;
            this.sneakPulsePending = false;
            this.updateDoubleSneakState();
         } else {
            this.selectBlocksThisTick = (int)this.selectBlocks.getInput() != 0;
            if (this.requireHoldingBlocks.isToggled()) {
               if (validBlock(player.getHeldItem())) {
                  this.holdingBlockGrace = 2;
               } else {
                  if (this.holdingBlockGrace <= 0) {
                     if (this.sneakLatch) {
                        if (!this.isPacketSneakMode()) {
                           setSneakPressed(physicalSneak);
                        }

                        this.sneakLatch = false;
                        this.packetSneaking = false;
                     }

                     this.placementCount = 0;
                     this.sneakPulsePending = false;
                     this.updateDoubleSneakState();
                     return;
                  }

                  this.holdingBlockGrace--;
               }
            }

            this.sneakLatch = true;
            boolean logicalSneak = this.isLogicalSneak();
            if (logicalSneak) {
               if (this.requireSneak.isToggled()) {
                  if (player.moveForward >= 0.0F || this.rightClickGuard <= 0) {
                     this.updateDoubleSneakState();
                     return;
                  }
               } else {
                  if (!player.onGround && this.sneakOnJump.isToggled() && this.alwaysSneakWhileJumping.isToggled()) {
                     this.updateDoubleSneakState();
                     return;
                  }

                  if (!player.onGround && (!this.sneakOnJump.isToggled() || player.motionY < 0.0)) {
                     this.runUnsneakDelay();
                     this.updateDoubleSneakState();
                     return;
                  }
               }

               if (this.placementEdgeDetected(player)) {
                  this.updateDoubleSneakState();
               } else {
                  this.updateDoubleSneakState();
                  if (!this.avoidDoubleSneaking.isToggled() || this.allowDoubleSneakClick) {
                     this.runUnsneakDelay();
                     this.updateDoubleSneakState();
                  }
               }
            } else {
               int input = (int)this.sneakEvery.getInput();
               if (!this.sneakPulsePending
                  || !player.onGround && (!this.sneakOnJump.isToggled() || !this.alwaysSneakWhileJumping.isToggled() && !(player.motionY >= 0.0))) {
                  if (!this.sneakOnJump.isToggled() || !this.alwaysSneakWhileJumping.isToggled() || !isPressed(mc.gameSettings.keyBindJump) && player.onGround) {
                     if (player.onGround || this.sneakOnJump.isToggled() && player.motionY >= 0.0) {
                        boolean flag = input <= 1 || this.placementCount >= input - 1;
                        if (flag && this.placementEdgeDetected(player)) {
                           if (input > 0) {
                              this.placementCount = 0;
                           }

                           this.sneakPulsePending = false;
                           this.beginSneak();
                        }
                     }

                     this.updateDoubleSneakState();
                  } else {
                     if (input <= 1 || this.placementCount >= input - 1) {
                        this.placementCount = 0;
                        this.sneakPulsePending = false;
                        this.beginSneak();
                     }

                     this.updateDoubleSneakState();
                  }
               } else {
                  this.sneakPulsePending = false;
                  this.beginSneak();
                  this.updateDoubleSneakState();
               }
            }
         }
      } else {
         if (this.sneakLatch && mc.gameSettings != null && !this.isPacketSneakMode()) {
            setSneakPressed(Utils.isBindDown(mc.gameSettings.keyBindSneak));
         }

         this.sneakLatch = false;
         this.packetSneaking = false;
         this.placementCount = 0;
         this.sneakPulsePending = false;
         this.updateDoubleSneakState();
      }
   }

   @SubscribeEvent
   public void onPrePlayerInput(PrePlayerInputEvent event) {
      if (this.isPacketSneakMode() && this.sneakLatch) {
         event.setSneak(this.packetSneaking);
      }
   }

   @SubscribeEvent
   public void onPostEntityUpdateStep(PostEntityUpdateStepEvent event) {
      if (this.selectBlocksThisTick) {
         this.selectBlockSlot();
      }
   }

   private float nextUnsneakDelay() {
      float input = (float)this.unsneakDelay.getInput();
      if (this.randomize.isToggled()) {
         input += DELAY_RANDOM.sample(-0.5F, 0.5F, 30.0);
         if (DELAY_BURST_CHANCE.chance(0.04F, 0.08F, 60.0)) {
            input += nextUnitFloat() * 3.0F;
         }
      }

      return Math.max(0.1F, input);
   }

   private void beginSneak() {
      if (!this.unsneakTimerInitialized) {
         this.unsneakTimer = this.nextUnsneakDelay();
         this.unsneakTimerInitialized = true;
      }

      this.setSneakState(true);
   }

   private void runUnsneakDelay() {
      if (!this.unsneakTimerInitialized) {
         this.unsneakTimer = this.nextUnsneakDelay();
         this.unsneakTimerInitialized = true;
      }

      this.unsneakTimer--;
      if (!(this.unsneakTimer > 0.0F)) {
         this.setSneakState(false);
         this.unsneakTimer = this.unsneakTimer + this.nextUnsneakDelay();
      }
   }

   private void selectBlockSlot() {
      EntityPlayerSP player = mc.thePlayer;
      if (player != null) {
         int mode = (int)this.selectBlocks.getInput();
         if (mode != 0) {
            int current = player.inventory.currentItem;
            if (current >= 0 && current < 9 && validBlock(player.inventory.getStackInSlot(current))) {
               this.hadHeldBlock = true;
            } else if (mode != 1 || this.hadHeldBlock) {
               for (int slot = 0; slot < 9; slot++) {
                  if (validBlock(player.inventory.getStackInSlot(slot))) {
                     player.inventory.currentItem = slot;
                     this.lastHotbarSlot = slot;
                     this.hadHeldBlock = true;
                     return;
                  }
               }

               this.hadHeldBlock = false;
            }
         }
      }
   }

   @SubscribeEvent(receiveCanceled = true)
   public void onRightClickMouse(RightClickMouseEvent event) {
      if (Utils.nullCheck()) {
         if (validBlock(mc.thePlayer.getHeldItem())) {
            this.hadHeldBlock = true;
         }

         this.updateDoubleSneakState();
         if (this.shouldCancelGodbridgeClick()) {
            event.setCanceled(true);
         } else if (this.avoidDoubleSneaking.isToggled() && !this.allowDoubleSneakClick) {
            event.setCanceled(true);
         } else {
            if (!event.isCanceled() && this.rightClickGuard != 20 && validBlock(mc.thePlayer.getHeldItem())) {
               this.rightClickGuard = 20;
            }
         }
      }
   }

   private boolean isSOnlyDiagonalPose(EntityPlayerSP entityPlayerSP) {
      if (entityPlayerSP == null || !entityPlayerSP.onGround || entityPlayerSP.movementInput.jump) {
         return false;
      } else if (isPressed(mc.gameSettings.keyBindBack)
         && !isPressed(mc.gameSettings.keyBindForward)
         && !isPressed(mc.gameSettings.keyBindLeft)
         && !isPressed(mc.gameSettings.keyBindRight)) {
         float value = Math.abs((float)(entityPlayerSP.rotationYaw % 90.0));
         return value >= 25.0F && value <= 65.0F;
      } else {
         return false;
      }
   }

   private boolean isStraightBridgeTip(BlockPos blockPos, EnumFacing enumFacing) {
      if (mc.theWorld != null && blockPos != null && enumFacing != null && enumFacing.ordinal() >= 2) {
         EnumFacing opposite = enumFacing.getOpposite();
         EnumFacing enumFacing2 = enumFacing.rotateY();
         EnumFacing enumFacing3 = enumFacing.rotateYCCW();
         BlockPos blockPos2 = blockPos.offset(opposite);
         BlockPos blockPos3 = blockPos2.offset(opposite);
         return !BlockUtils.replaceable(blockPos2)
            && !BlockUtils.replaceable(blockPos3)
            && BlockUtils.replaceable(blockPos.offset(enumFacing2))
            && BlockUtils.replaceable(blockPos.offset(enumFacing3))
            && BlockUtils.replaceable(blockPos2.offset(enumFacing2))
            && BlockUtils.replaceable(blockPos2.offset(enumFacing3));
      } else {
         return false;
      }
   }

   private boolean isFootLevelSideHit(MovingObjectPosition movingObjectPosition, EntityPlayerSP entityPlayerSP) {
      if (movingObjectPosition == null
         || movingObjectPosition.typeOfHit != MovingObjectType.BLOCK
         || movingObjectPosition.sideHit == null
         || movingObjectPosition.sideHit.ordinal() < 2
         || movingObjectPosition.hitVec == null
         || movingObjectPosition.getBlockPos() == null
         || entityPlayerSP == null) {
         return false;
      }

      if (Math.abs(movingObjectPosition.hitVec.xCoord - entityPlayerSP.posX) > 1.05) {
         return false;
      }

      double amount = movingObjectPosition.hitVec.yCoord - entityPlayerSP.posY;
      return !(amount < -1.05) && !(amount > 0.05) ? Math.abs(movingObjectPosition.hitVec.zCoord - entityPlayerSP.posZ) <= 1.05 : false;
   }

   private static boolean isCornerAllowedHit(MovingObjectPosition movingObjectPosition, EntityPlayerSP entityPlayerSP) {
      BlockPos blockPos = movingObjectPosition.getBlockPos();
      EnumFacing sideHit2 = movingObjectPosition.sideHit;
      if (blockPos != null && sideHit2 != null && sideHit2.ordinal() >= 2) {
         BlockPos blockPos2 = blockPos.offset(sideHit2);
         boolean flag = entityPlayerSP.posX > blockPos2.getX() && entityPlayerSP.posX < blockPos2.getX() + 1.0;
         boolean flag2 = entityPlayerSP.posZ > blockPos2.getZ() && entityPlayerSP.posZ < blockPos2.getZ() + 1.0;
         double amount = flag && flag2 ? 0.25 : 0.15;
         double amount2 = sideHit2 != EnumFacing.NORTH && sideHit2 != EnumFacing.SOUTH
            ? movingObjectPosition.hitVec.zCoord - blockPos.getZ()
            : movingObjectPosition.hitVec.xCoord - blockPos.getX();
         return amount2 <= amount || amount2 >= 1.0 - amount;
      } else {
         return true;
      }
   }

   private void updateDoubleSneakState() {
      long time = System.currentTimeMillis();
      if (this.avoidDoubleSneaking.isToggled()
         && Utils.nullCheck()
         && mc.inGameHasFocus
         && mc.currentScreen == null
         && !mc.thePlayer.capabilities.isFlying
         && this.isLogicalSneak()
         && mc.thePlayer.isSneaking()
         && Utils.isBindDown(mc.gameSettings.keyBindSneak) == this.requireSneak.isToggled()
         && (!this.requireLookingDown.isToggled() || !(mc.thePlayer.rotationPitch < 65.0F))
         && (!this.requireHoldingRightClick.isToggled() || Utils.isBindDown(mc.gameSettings.keyBindUseItem))
         && validBlock(mc.thePlayer.getHeldItem())
         && this.isSOnlyDiagonalPose(mc.thePlayer)) {
         MovingObjectPosition objectMouseOver2 = mc.objectMouseOver;
         if (this.isFootLevelSideHit(objectMouseOver2, mc.thePlayer) && !this.isStraightBridgeTip(objectMouseOver2.getBlockPos(), objectMouseOver2.sideHit)) {
            if (isCornerAllowedHit(objectMouseOver2, mc.thePlayer)) {
               this.allowDoubleSneakClick = true;
               this.cornerHitSeen = true;
               this.lastCornerHitMs = time;
               this.doubleSneakBlockStartMs = 0L;
            } else if (this.cornerHitSeen && time - this.lastCornerHitMs < 300L) {
               this.allowDoubleSneakClick = true;
               this.doubleSneakBlockStartMs = 0L;
            } else {
               if (this.doubleSneakBlockStartMs == 0L) {
                  this.doubleSneakBlockStartMs = time;
               }

               this.allowDoubleSneakClick = time - this.doubleSneakBlockStartMs >= 450L;
            }
         } else {
            this.allowDoubleSneakClick = true;
            this.doubleSneakBlockStartMs = 0L;
         }
      } else {
         this.allowDoubleSneakClick = true;
         this.cornerHitSeen = false;
         this.lastCornerHitMs = time;
         this.doubleSneakBlockStartMs = 0L;
      }
   }

   private boolean shouldCancelGodbridgeClick() {
      if (!this.preventGodbridge.isToggled()) {
         return false;
      }

      EntityPlayerSP thePlayer2 = mc.thePlayer;
      if (thePlayer2 != null && mc.theWorld != null && mc.inGameHasFocus && mc.currentScreen == null && !thePlayer2.capabilities.isFlying && thePlayer2.onGround) {
         if (Utils.isBindDown(mc.gameSettings.keyBindSneak) != this.requireSneak.isToggled()
            || this.requireLookingDown.isToggled() && thePlayer2.rotationPitch < 65.0F
            || this.requireNotForward.isToggled() && thePlayer2.moveForward > 0.0F
            || this.requireHoldingRightClick.isToggled() && !Utils.isBindDown(mc.gameSettings.keyBindUseItem)
            || !validBlock(thePlayer2.getHeldItem())) {
            return false;
         }

         if (!this.isLogicalSneak() && !thePlayer2.isSneaking()) {
            int input = (int)this.sneakEvery.getInput();
            if (input >= 2 && this.placementCount < input - 1) {
               return false;
            }

            float value = (isPressed(mc.gameSettings.keyBindForward) ? 1.0F : 0.0F) + (isPressed(mc.gameSettings.keyBindBack) ? -1.0F : 0.0F);
            float value2 = (isPressed(mc.gameSettings.keyBindLeft) ? 1.0F : 0.0F) + (isPressed(mc.gameSettings.keyBindRight) ? -1.0F : 0.0F);
            if (!(value > 0.0F) && (value != 0.0F || value2 != 0.0F)) {
               MovingObjectPosition objectMouseOver2 = mc.objectMouseOver;
               if (objectMouseOver2 != null
                  && objectMouseOver2.typeOfHit == MovingObjectType.BLOCK
                  && objectMouseOver2.sideHit != null
                  && objectMouseOver2.sideHit.ordinal() >= 2
                  && objectMouseOver2.getBlockPos() != null) {
                  AxisAlignedBB entityBoundingBox = thePlayer2.getEntityBoundingBox();
                  if (entityBoundingBox == null) {
                     return false;
                  }

                  BlockPos blockPos = objectMouseOver2.getBlockPos();
                  return blockPos.getY() == MathHelper.floor_double(entityBoundingBox.minY) - 1
                        && blockPos.getX() >= MathHelper.floor_double(entityBoundingBox.minX)
                        && blockPos.getX() <= MathHelper.floor_double(entityBoundingBox.maxX)
                        && blockPos.getZ() >= MathHelper.floor_double(entityBoundingBox.minZ)
                        && blockPos.getZ() <= MathHelper.floor_double(entityBoundingBox.maxZ)
                     ? BlockUtils.replaceable(blockPos.offset(objectMouseOver2.sideHit))
                     : false;
               } else {
                  return false;
               }
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   @SubscribeEvent
   public void onSendPacket(SendPacketEvent event) {
      if (event.getPacket() instanceof C08PacketPlayerBlockPlacement packet && packet.getPlacedBlockDirection() != 255) {
         long now = System.currentTimeMillis();
         if (this.lastPlacement <= 0L || now - this.lastPlacement >= 1300L) {
            this.fadeStart = now;
         }

         this.lastPlacement = now;
         int every = (int)this.sneakEvery.getInput();
         if (every > 0
            && Utils.nullCheck()
            && mc.currentScreen == null
            && !mc.thePlayer.capabilities.isFlying
            && Utils.isBindDown(mc.gameSettings.keyBindSneak) == this.requireSneak.isToggled()
            && (!this.requireNotForward.isToggled() || mc.thePlayer.movementInput.moveForward <= 0.0F)
            && (!this.requireLookingDown.isToggled() || mc.thePlayer.rotationPitch >= 65.0F)
            && (!this.requireHoldingRightClick.isToggled() || Utils.isBindDown(mc.gameSettings.keyBindUseItem))
            && (!this.requireHoldingBlocks.isToggled() || validBlock(packet.getStack()))) {
            if (this.isLogicalSneak()) {
               this.placementCount = 0;
               this.sneakPulsePending = false;
            } else if (++this.placementCount >= every) {
               this.placementCount = 0;
               this.sneakPulsePending = true;
            }
         }
      }
   }

   @SubscribeEvent
   public void onClientRotation(ClientRotationEvent e) {
      if (Utils.nullCheck() && mc.currentScreen == null && !mc.thePlayer.capabilities.isFlying) {
         if (ModuleManager.bedAura == null || !ModuleManager.bedAura.shouldOverrideMouseOver()) {
            boolean shouldPrePlace = this.prePlace.isToggled();
            boolean shouldJumpAim = this.aimOnJump.isToggled() && Utils.isBindDown(mc.gameSettings.keyBindJump);
            boolean shouldDoubleAim = this.aimOnDoubleSneak.isToggled() && this.aimOnDoubleShift();
            if (shouldPrePlace || shouldJumpAim || shouldDoubleAim) {
               ItemStack held = mc.thePlayer.getHeldItem();
               if (held != null && held.getItem() instanceof ItemBlock) {
                  if (!this.requireSneak.isToggled() || Utils.isBindDown(mc.gameSettings.keyBindSneak)) {
                     if (!this.requireLookingDown.isToggled() || !(mc.thePlayer.rotationPitch < 65.0F)) {
                        if (!this.requireNotForward.isToggled() || !(mc.thePlayer.movementInput.moveForward > 0.0F)) {
                           if (!this.requireHoldingRightClick.isToggled() || Utils.isBindDown(mc.gameSettings.keyBindUseItem)) {
                              float basePitch = e.pitch != null ? e.pitch : RotationUtils.serverRotations[1];
                              BridgeAssist.TargetResult target = this.findTarget(basePitch, mc.playerController.getBlockReachDistance());
                              if (target != null) {
                                 float baseYaw = e.yaw != null ? e.yaw : RotationUtils.serverRotations[0];
                                 float[] sm = RotationUtils.smoothRotation(baseYaw, basePitch, target.yaw, target.pitch, 15, 20.0F);
                                 e.setYaw(sm[0]);
                                 e.setPitch(sm[1]);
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

   private boolean aimOnDoubleShift() {
      EntityPlayerSP player = mc.thePlayer;
      if (player != null && this.isSOnlyDiagonalPose(player) && validBlock(player.getHeldItem()) && this.placementEdgeDetected(player)) {
         MovingObjectPosition blockReachDistance = RotationUtils.rayCastBlock(mc.playerController.getBlockReachDistance(), player.rotationYaw, player.rotationPitch);
         return this.isFootLevelSideHit(blockReachDistance, player) && !this.isStraightBridgeTip(blockReachDistance.getBlockPos(), blockReachDistance.sideHit) && !isCornerAllowedHit(blockReachDistance, player);
      } else {
         return false;
      }
   }

   @SubscribeEvent
   public void onSlotScroll(PreSlotScrollEvent event) {
      if (this.disableHotbarScrolling.isToggled() && this.isAssistActive()) {
         event.setCanceled(true);
      }
   }

   private boolean isAssistActive() {
      if (!this.isEnabled() || !Utils.nullCheck() || mc.currentScreen != null || mc.thePlayer.capabilities.isFlying) {
         return false;
      } else if (this.sneakLatch) {
         return true;
      } else {
         EntityPlayerSP player = mc.thePlayer;
         boolean physicalSneak = Utils.isBindDown(mc.gameSettings.keyBindSneak);
         if (physicalSneak != this.requireSneak.isToggled()) {
            return false;
         } else if (this.requireNotForward.isToggled() && player.moveForward > 0.0F) {
            return false;
         } else if (this.requireLookingDown.isToggled() && player.rotationPitch < 65.0F) {
            return false;
         } else {
            return this.requireHoldingRightClick.isToggled() && !Utils.isBindDown(mc.gameSettings.keyBindUseItem)
               ? false
               : !this.requireHoldingBlocks.isToggled() || validBlock(player.getHeldItem());
         }
      }
   }

   @SubscribeEvent
   public void onRenderTick(RenderTickEvent e) {
      if (e.phase == Phase.END) {
         this.updateDoubleSneakState();
         if (this.blocksHud.isToggled() && Utils.nullCheck() && mc.currentScreen == null) {
            long now = System.currentTimeMillis();
            float alpha = this.highlightAlpha(now);
            if (!(alpha <= 0.0F)) {
               String family = this.hudFontSetting.getSelectedOption();
               if (this.hudFont == null || !family.equals(this.fontName) || this.fontGeneration != FontManager.getGeneration()) {
                  this.hudFont = FontManager.getHudRenderer(family, 1.0F);
                  this.fontName = family;
                  this.fontGeneration = FontManager.getGeneration();
               }

               if (this.countTick != mc.thePlayer.ticksExisted) {
                  int count = 0;

                  for (int slot = 0; slot < 9; slot++) {
                     ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
                     if (stack != null && stack.getItem() instanceof ItemBlock itemBlock && !(itemBlock.getBlock() instanceof BlockLadder)) {
                        count += stack.stackSize;
                     }
                  }

                  if (count != this.cachedCount) {
                     this.cachedCount = count;
                     this.countLabel = count + " Blocks";
                  }

                  this.countTick = mc.thePlayer.ticksExisted;
               }

               ScaledResolution resolution = new ScaledResolution(mc);
               GlStateManager.pushMatrix();
               GlStateManager.translate(resolution.getScaledWidth() / 2.0F, resolution.getScaledHeight() / 2.0F + 12.0F, 0.0F);
               float scale = (float)this.hudScale.getInput();
               GlStateManager.scale(scale, scale, 1.0F);
               this.hudFont
                  .drawString(
                     this.countLabel,
                     -this.hudFont.getStringWidth(this.countLabel) / 2.0F,
                     0.0F,
                     Math.max(4, Math.round(alpha * 255.0F)) << 24 | 16777215,
                     true
                  );
               GlStateManager.popMatrix();
               GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            }
         }
      }
   }

   private float highlightAlpha(long now) {
      if (this.fadeStart > 0L && this.lastPlacement > 0L && now >= this.fadeStart) {
         if (now - this.fadeStart < 120L) {
            return (float)(now - this.fadeStart) / 120.0F;
         }

         if (now - this.lastPlacement <= 1000L) {
            return 1.0F;
         }

         if (now - this.lastPlacement < 1300L) {
            return 1.0F - (float)(now - this.lastPlacement - 1000L) / 300.0F;
         }

         this.fadeStart = this.lastPlacement = 0L;
         return 0.0F;
      } else {
         return 0.0F;
      }
   }

   private boolean placementEdgeDetected(EntityPlayerSP player) {
      AxisAlignedBB box = player.getEntityBoundingBox();
      if (box != null && mc.theWorld != null) {
         double edge = Math.min(0.3, Math.max(0.0, (float)this.edgeOffset.getInput()));
         if (this.randomize.isToggled()) {
            edge -= EDGE_RANDOM.sample(0.0F, 0.15F, 5.0);
            if (edge < 0.0) {
               edge = 0.0;
            }
         }

         Vec3 boxBase = new Vec3((box.minX + box.maxX) * 0.5, box.minY - 0.01, (box.minZ + box.maxZ) * 0.5);
         float forward = (isPressed(mc.gameSettings.keyBindForward) ? 1.0F : 0.0F) + (isPressed(mc.gameSettings.keyBindBack) ? -1.0F : 0.0F);
         float strafe = (isPressed(mc.gameSettings.keyBindLeft) ? 1.0F : 0.0F) + (isPressed(mc.gameSettings.keyBindRight) ? -1.0F : 0.0F);
         float movementFactor = player.getAIMoveSpeed();
         Vec3 movement = sourceMovementVector(player.rotationYaw, forward, strafe, movementFactor);
         Vec3 projectedMotion = new Vec3(player.motionX, player.motionY, player.motionZ).addVector(movement.xCoord, movement.yCoord, movement.zCoord);
         Vec3 queryCenter = boxBase.addVector(projectedMotion.xCoord, projectedMotion.yCoord, projectedMotion.zCoord);
         int minX = (int)Math.floor(queryCenter.xCoord - edge);
         int maxX = (int)Math.floor(queryCenter.xCoord + edge);
         int y = (int)Math.floor(queryCenter.yCoord);
         int index = (int)Math.floor(queryCenter.zCoord - edge);
         int maxZ = (int)Math.floor(queryCenter.zCoord + edge);

         for (int minZ = minX; minZ <= maxX; minZ++) {
            for (int i = index; i <= maxZ; i++) {
               this.edgeCheckPos.set(minZ, y, i);
               IBlockState blockState = mc.theWorld.getBlockState(this.edgeCheckPos);
               Block block = blockState.getBlock();
               if (block != null && block.getCollisionBoundingBox(mc.theWorld, this.edgeCheckPos, blockState) != null) {
                  return false;
               }
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private static Vec3 sourceMovementVector(float yaw, float forward, float strafe, float speed) {
      float scaledForward = forward * 0.98F;
      float scaledStrafe = strafe * 0.98F;
      float lengthSquared = scaledStrafe * scaledStrafe + scaledForward * scaledForward;
      if (lengthSquared < 1.0E-4F) {
         return new Vec3(0.0, 0.0, 0.0);
      }

      float denominator = Math.max(1.0F, (float)Math.sqrt(lengthSquared));
      float scale = speed * 0.9999998F / denominator;
      float forwardScaled = scaledForward * scale;
      float strafeScaled = scaledStrafe * scale;
      double radians = Math.toRadians(yaw);
      float sin = (float)Math.sin(radians);
      float cos = (float)Math.cos(radians);
      return new Vec3(strafeScaled * cos - forwardScaled * sin, 0.0, forwardScaled * cos + strafeScaled * sin);
   }

   private static boolean validBlock(ItemStack stack) {
      if (stack != null && stack.stackSize > 0 && stack.getItem() instanceof ItemBlock) {
         Block block = Block.getBlockFromItem(stack.getItem());
         return block != null && Block.getIdFromBlock(block) != 0;
      } else {
         return false;
      }
   }

   private static boolean isPressed(KeyBinding binding) {
      return binding != null && binding.isKeyDown();
   }

   private boolean isLogicalSneak() {
      return this.isPacketSneakMode() ? this.packetSneaking : isPressed(mc.gameSettings.keyBindSneak);
   }

   private void setSneakState(boolean pressed) {
      if (this.isPacketSneakMode()) {
         this.packetSneaking = pressed;
      } else {
         setSneakPressed(pressed);
      }
   }

   private static void setSneakPressed(boolean pressed) {
      if (mc.gameSettings != null) {
         KeyBinding sneak = mc.gameSettings.keyBindSneak;
         ((IAccessorKeyBinding)sneak).setPressedState(pressed);
         KeyBinding.setKeyBindState(sneak.getKeyCode(), pressed);
      }
   }

   private static float nextUnitFloat() {
      return ThreadLocalRandom.current().nextFloat();
   }

   BridgeAssist.TargetResult findTarget(float currentPitch, double reach) {
      float yaw = mc.thePlayer.rotationYaw;
      AxisAlignedBB bbox = mc.thePlayer.getEntityBoundingBox();
      int standY = MathHelper.floor_double(bbox.minY) - 1;
      int minX = MathHelper.floor_double(bbox.minX);
      int maxX = MathHelper.floor_double(bbox.maxX);
      int minZ = MathHelper.floor_double(bbox.minZ);
      int maxZ = MathHelper.floor_double(bbox.maxZ);
      ArrayList<BridgeAssist.FaceTarget> targets = new ArrayList<>();

      for (int x = minX; x <= maxX; x++) {
         for (int z = minZ; z <= maxZ; z++) {
            BlockPos standBlock = new BlockPos(x, standY, z);
            if (!BlockUtils.replaceable(standBlock)) {
               for (EnumFacing face : SIDES) {
                  BlockPos placed = standBlock.offset(face);
                  if (BlockUtils.replaceable(placed)) {
                     targets.add(new BridgeAssist.FaceTarget(standBlock, face));
                  }
               }
            }
         }
      }

      if (targets.isEmpty()) {
         return null;
      }

      float bestDelta = Float.MAX_VALUE;
      float bestPitch = Float.NaN;
      BlockPos bestSupport = null;
      EnumFacing bestFace = null;
      float randScale = 0.2F;
      float pitch = 60.0F;

      while (pitch <= 90.0F) {
         float step = 1.0F + (float)(Math.random() * 2.0 - 1.0) * (0.3F + randScale * 0.4F);
         if (step < 0.4F) {
            step = 0.4F;
         }

         if (step > 1.8F) {
            step = 1.8F;
         }

         pitch += step;
         float samplePitch = Math.min(pitch, 90.0F);
         MovingObjectPosition mop = RotationUtils.rayCastBlock(reach, yaw, samplePitch);
         if (mop != null) {
            EnumFacing hitFace = mop.sideHit;
            if (hitFace != EnumFacing.UP && hitFace != EnumFacing.DOWN) {
               BlockPos hitBlock = mop.getBlockPos();
               Iterator iterator2 = targets.iterator();

               while (true) {
                  if (iterator2.hasNext()) {
                     BridgeAssist.FaceTarget t = (BridgeAssist.FaceTarget)iterator2.next();
                     if (!hitBlock.equals(t.block) || hitFace != t.face) {
                        continue;
                     }

                     float delta = Math.abs(samplePitch - currentPitch);
                     if (delta < bestDelta) {
                        bestDelta = delta;
                        bestPitch = samplePitch;
                        bestSupport = t.block;
                        bestFace = t.face;
                     }
                  }

                  if (pitch >= 90.0F) {
                     return bestSupport != null && bestFace != null && !Float.isNaN(bestPitch)
                        ? new BridgeAssist.TargetResult(yaw, bestPitch, bestSupport, bestFace)
                        : null;
                  }
                  break;
               }
            }
         }
      }

      return bestSupport != null && bestFace != null && !Float.isNaN(bestPitch) ? new BridgeAssist.TargetResult(yaw, bestPitch, bestSupport, bestFace) : null;
   }

   private static class FaceTarget {
      final BlockPos block;
      final EnumFacing face;

      FaceTarget(BlockPos block, EnumFacing face) {
         this.block = block;
         this.face = face;
      }
   }

   private static final class SmoothRandom {
      private double lastChangeTime;
      private float previous;
      private float next;

      SmoothRandom() {
      }

      private float sample(float min, float max, double durationSeconds) {
         double now = System.nanoTime() * 1.0E-9;
         if (now > this.lastChangeTime + durationSeconds) {
            this.lastChangeTime = now;
            if (this.previous == 0.0F && this.next == 0.0F) {
               this.previous = BridgeAssist.nextUnitFloat();

               do {
                  this.next = BridgeAssist.nextUnitFloat();
               } while (Math.abs(this.previous - this.next) < 0.2F);
            } else {
               this.previous = this.next;

               do {
                  this.next = BridgeAssist.nextUnitFloat();
               } while (Math.abs(this.previous - this.next) < 0.2F);
            }
         }

         float progress = (float)((now - this.lastChangeTime) / durationSeconds);
         float normalized = (this.next - this.previous) * progress + this.previous;
         return (max - min) * normalized + min;
      }

      private boolean chance(float min, float max, double durationSeconds) {
         return this.sample(min, max, durationSeconds) > BridgeAssist.nextUnitFloat();
      }
   }

   static class TargetResult {
      final float yaw;
      final float pitch;
      final BlockPos support;
      final EnumFacing face;

      TargetResult(float yaw, float pitch, BlockPos support, EnumFacing face) {
         this.yaw = yaw;
         this.pitch = pitch;
         this.support = support;
         this.face = face;
      }
   }
}
