package keystrokesmod.module.impl.player;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.RightClickMouseEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.player.BridgeAssist.TargetResult;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.font.FontManager;
import keystrokesmod.utility.font.RavenFontRenderer;
import net.minecraft.block.BlockLadder;
import net.minecraft.client.Minecraft;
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
import net.minecraft.util.MovingObjectPosition.MovingObjectType;

final class OpenJadeBridgeAssist {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private final BridgeAssist owner;
   private final List<Setting> settings = new ArrayList<>();
   private final SliderSetting behavior;
   private final SliderSetting edgeOffset;
   private final SliderSetting unsneakDelay;
   private final SliderSetting onDoubleShift;
   private final SliderSetting onJump;
   private final SliderSetting sneakOnJump;
   private final SliderSetting sneakEvery;
   private final ButtonSetting sneakKeyPressed;
   private final ButtonSetting holdingBlocks;
   private final ButtonSetting holdingRightClick;
   private final ButtonSetting lookingDown;
   private final ButtonSetting notMovingForward;
   private final ButtonSetting blocksHud;
   private final ButtonSetting alwaysSneakWhileJumping;
   private final SliderSetting font;
   private final SliderSetting hudScale;
   private final GroupSetting sneaking;
   private final GroupSetting conditions;
   private final GroupSetting hud;
   private boolean sneakInjected;
   private boolean blockJustPlaced;
   private boolean sneakRestorePending;
   private boolean inputInjected;
   private int activeBehavior;
   private int jumpStart = -1;
   private int jumpTicks = -1;
   private int releaseStart = -1;
   private int releaseTicks = -1;
   private int placementCount;
   private int pendingPulse;
   private boolean pulseActive;
   private boolean allowRightClick = true;
   private boolean unsafeHitSeen;
   private long lastUnsafeHit;
   private long fadeStart;
   private long lastPlacement;
   private int countTick = -1;
   private int cachedCount = -1;
   private String countLabel = "";
   private String fontName;
   private RavenFontRenderer hudFont;
   private long fontGeneration = -1L;

   OpenJadeBridgeAssist(BridgeAssist owner) {
      this.owner = owner;
      this.behavior = this.add(new OpenJadeBridgeAssist.ScopedSlider(null, "OpenJade mode", 0, new String[]{"Sneak (Input)", "Sneak (Packet)", "Pre Place"}));
      this.sneaking = this.add(new GroupSetting("OpenJade sneaking"));
      this.sneaking.setOpened(true);
      this.edgeOffset = this.add(new OpenJadeBridgeAssist.ScopedSlider(this.sneaking, "Edge offset", " blocks", 0.0, 0.0, 0.3, 0.01));
      this.unsneakDelay = this.add(new OpenJadeBridgeAssist.ScopedSlider(this.sneaking, "Unsneak delay", "ms", 50.0, 50.0, 300.0, 5.0));
      this.onDoubleShift = this.add(new OpenJadeBridgeAssist.ScopedSlider(this.sneaking, "On Doubleshift", 0, new String[]{"None", "Aim", "Prevent"}));
      this.onJump = this.add(new OpenJadeBridgeAssist.ScopedSlider(this.sneaking, "On Jump", 1, new String[]{"Nothing", "Sneak", "Aim"}));
      this.alwaysSneakWhileJumping = this.add(new OpenJadeBridgeAssist.ScopedButton(this.sneaking, "Always sneak while jumping", false));
      this.sneakOnJump = this.add(new OpenJadeBridgeAssist.ScopedSlider(this.sneaking, "Sneak on jump", "ms", 0.0, 0.0, 500.0, 5.0));
      this.sneakEvery = this.add(new OpenJadeBridgeAssist.ScopedSlider(null, "Sneak Every", " blocks", 1.0, 1.0, 8.0, 1.0));
      this.conditions = this.add(new GroupSetting("OpenJade conditions"));
      this.sneakKeyPressed = this.add(new OpenJadeBridgeAssist.ScopedButton(this.conditions, "Sneak key pressed", false));
      this.holdingBlocks = this.add(new OpenJadeBridgeAssist.ScopedButton(this.conditions, "Holding blocks", false));
      this.holdingRightClick = this.add(new OpenJadeBridgeAssist.ScopedButton(this.conditions, "Holding right click", false));
      this.lookingDown = this.add(new OpenJadeBridgeAssist.ScopedButton(this.conditions, "Looking down", false));
      this.notMovingForward = this.add(new OpenJadeBridgeAssist.ScopedButton(this.conditions, "Not moving forward", false));
      this.hud = this.add(new GroupSetting("OpenJade HUD"));
      this.blocksHud = this.add(new OpenJadeBridgeAssist.ScopedButton(this.hud, "Blocks HUD", false));
      this.font = this.add(new OpenJadeBridgeAssist.ScopedSlider(this.hud, "Font", 1, new String[]{"Minecraft", "Inter"}));
      this.hudScale = this.add(new OpenJadeBridgeAssist.ScopedSlider(this.hud, "Scale", "x", 1.0, 0.5, 2.0, 0.05));
   }

   private <T extends Setting> T add(T setting) {
      this.settings.add(setting);
      this.owner.registerSetting(setting);
      return setting;
   }

   void guiUpdate(boolean visible) {
      this.syncBehavior();

      for (Setting setting : this.settings) {
         boolean show = visible;
         if (setting == this.sneaking
            || setting == this.edgeOffset
            || setting == this.unsneakDelay
            || setting == this.onDoubleShift
            || setting == this.onJump
            || setting == this.sneakKeyPressed) {
            show &= this.activeBehavior != 2;
         } else if (setting == this.alwaysSneakWhileJumping) {
            show &= this.activeBehavior != 2 && this.onJump.getInput() == 1.0;
         } else if (setting == this.sneakOnJump) {
            show &= this.activeBehavior != 2 && this.onJump.getInput() == 1.0 && !this.alwaysSneakWhileJumping.isToggled();
         } else if (setting == this.sneakEvery) {
            show &= this.activeBehavior == 2;
         } else if (setting == this.font || setting == this.hudScale) {
            show &= this.blocksHud.isToggled();
         }

         setting.setVisible(show, this.owner);
      }
   }

   void reset() {
      if ((this.inputInjected || this.sneakRestorePending) && mc.gameSettings != null) {
         KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), physicalSneak());
      }

      this.sneakInjected = this.blockJustPlaced = this.sneakRestorePending = this.inputInjected = false;
      this.clearDelays();
      this.placementCount = this.pendingPulse = 0;
      this.pulseActive = this.unsafeHitSeen = false;
      this.allowRightClick = true;
      this.lastUnsafeHit = this.fadeStart = this.lastPlacement = 0L;
      this.countTick = -1;
   }

   private void syncBehavior() {
      int selected = (int)this.behavior.getInput();
      if (this.activeBehavior != selected) {
         this.reset();
         this.activeBehavior = selected;
      }
   }

   private boolean usable() {
      return Utils.nullCheck() && mc.currentScreen == null && !mc.thePlayer.capabilities.isFlying;
   }

   void onInput(PrePlayerInputEvent event) {
      this.syncBehavior();
      if (!this.usable()) {
         this.reset();
      } else if (this.activeBehavior == 2) {
         if (this.pendingPulse > 0) {
            this.pendingPulse--;
            this.pulseActive = true;
         }

         if (this.pulseActive) {
            event.setSneak(true);
            double distance = edgeDistance(predictedBox(mc.thePlayer));
            if (!Double.isNaN(distance) && distance <= 0.0) {
               this.pulseActive = false;
            }
         }
      } else {
         boolean manual = physicalSneak();
         boolean requireSneak = this.sneakKeyPressed.isToggled();
         if (manual && !requireSneak) {
            this.clearDelays();
         } else if (requireSneak && !manual) {
            this.restoreSneak(event, false);
         } else if ((!this.notMovingForward.isToggled() || !(event.getForward() > 0.0F))
            && (!this.lookingDown.isToggled() || !(mc.thePlayer.rotationPitch < 70.0F))
            && (!this.holdingBlocks.isToggled() || holdingBlock(mc.thePlayer.getHeldItem()))
            && (!this.holdingRightClick.isToggled() || Utils.isBindDown(mc.gameSettings.keyBindUseItem))) {
            if (requireSneak && event.getForward() == 0.0F && event.getStrafe() == 0.0F) {
               this.restoreSneak(event, false);
            } else if (this.onJump.getInput() != 1.0 || !this.alwaysSneakWhileJumping.isToggled() || !event.isJump() && mc.thePlayer.onGround) {
               if (this.onJump.getInput() != 1.0 || !event.isJump() || !mc.thePlayer.onGround || event.getForward() == 0.0F && event.getStrafe() == 0.0F) {
                  double distance = edgeDistance(predictedBox(mc.thePlayer));
                  if (!Double.isNaN(distance)) {
                     if (distance > this.edgeOffset.getInput()) {
                        this.startSneak(event, true);
                     } else if (this.sneakInjected) {
                        this.tryRelease(event);
                     } else if (requireSneak) {
                        this.restoreSneak(event, false);
                     }
                  } else if (event.isJump()
                     && (this.onJump.getInput() != 1.0 || this.sneakOnJump.getInput() <= 0.0 || event.getForward() == 0.0F && event.getStrafe() == 0.0F)) {
                     if (this.sneakInjected) {
                        this.tryRelease(event);
                     }
                  } else if (mc.thePlayer.onGround) {
                     this.startSneak(event, true);
                  } else if (this.sneakInjected) {
                     this.tryRelease(event);
                  }
               } else {
                  this.jumpStart = mc.thePlayer.ticksExisted;
                  this.jumpTicks = Math.max(1, randomTicks(this.sneakOnJump.getInput() / 50.0));
                  this.startSneak(event, true);
               }
            } else {
               this.clearDelays();
               this.startSneak(event, true);
            }
         } else {
            this.restoreSneak(event, true);
         }
      }
   }

   private void startSneak(PrePlayerInputEvent event, boolean clearRelease) {
      if (this.activeBehavior == 0) {
         KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), true);
         this.inputInjected = true;
      }

      event.setSneak(true);
      this.sneakInjected = true;
      if (clearRelease) {
         this.releaseStart = -1;
      }

      this.repressSneak(event);
   }

   private void tryRelease(PrePlayerInputEvent event) {
      int tick = mc.thePlayer.ticksExisted;
      if (this.releaseStart < 0 && this.jumpStart < 0) {
         this.releaseStart = tick;
         this.releaseTicks = randomTicks((this.unsneakDelay.getInput() - 50.0) / 50.0);
      }

      if ((this.jumpStart < 0 || tick - this.jumpStart >= this.jumpTicks) && (this.releaseStart < 0 || tick - this.releaseStart >= this.releaseTicks)) {
         if (this.activeBehavior == 0) {
            boolean manual = physicalSneak() && !this.sneakKeyPressed.isToggled();
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), manual);
            this.inputInjected = false;
            event.setSneak(manual);
         } else if (!this.sneakKeyPressed.isToggled()) {
            event.setSneak(false);
         } else if (!this.sneakInjected || !physicalSneak() || !this.blockJustPlaced && mc.thePlayer.onGround) {
            if (this.sneakRestorePending) {
               event.setSneak(false);
            }
         } else {
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), false);
            event.setSneak(false);
            this.sneakRestorePending = true;
         }

         this.sneakInjected = this.blockJustPlaced = false;
         this.clearDelays();
      } else {
         this.startSneak(event, false);
      }
   }

   private void restoreSneak(PrePlayerInputEvent event, boolean failedCondition) {
      this.sneakInjected = false;
      this.clearDelays();
      if (this.activeBehavior == 0) {
         boolean manual = physicalSneak() && (failedCondition || !this.sneakKeyPressed.isToggled());
         KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), manual);
         this.inputInjected = false;
         event.setSneak(manual);
      } else if (this.sneakKeyPressed.isToggled()) {
         this.repressSneak(event);
      }
   }

   private void repressSneak(PrePlayerInputEvent event) {
      if (this.sneakRestorePending && physicalSneak()) {
         KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), true);
         event.setSneak(true);
      }

      this.sneakRestorePending = false;
   }

   private void clearDelays() {
      this.jumpStart = this.jumpTicks = this.releaseStart = this.releaseTicks = -1;
   }

   private static int randomTicks(double value) {
      int ticks = (int)value;
      return ticks + (Math.random() < value - ticks ? 1 : 0);
   }

   private static boolean physicalSneak() {
      return Utils.isBindDown(mc.gameSettings.keyBindSneak);
   }

   private static boolean holdingBlock(ItemStack stack) {
      return stack != null && stack.getItem() instanceof ItemBlock;
   }

   static AxisAlignedBB predictedBox(EntityPlayerSP player) {
      float strafe = player.movementInput.moveStrafe * 0.98F;
      float forward = player.movementInput.moveForward * 0.98F;
      if (player.isUsingItem() && player.ridingEntity == null) {
         strafe *= 0.2F;
         forward *= 0.2F;
      }

      float speed = 0.02F;
      if (player.onGround) {
         BlockPos below = new BlockPos(
            MathHelper.floor_double(player.posX), MathHelper.floor_double(player.getEntityBoundingBox().minY) - 1, MathHelper.floor_double(player.posZ)
         );
         float friction = player.worldObj.getBlockState(below).getBlock().slipperiness * 0.91F;
         speed = player.getAIMoveSpeed() * (0.16277136F / (friction * friction * friction));
      }

      float magnitude = strafe * strafe + forward * forward;
      double x = player.motionX;
      double z = player.motionZ;
      if (magnitude >= 1.0E-4F) {
         magnitude = Math.max(1.0F, MathHelper.sqrt_float(magnitude));
         strafe *= speed / magnitude;
         forward *= speed / magnitude;
         float yaw = player.rotationYaw * (float) Math.PI / 180.0F;
         float sin = MathHelper.sin(yaw);
         float cos = MathHelper.cos(yaw);
         x += strafe * cos - forward * sin;
         z += forward * cos + strafe * sin;
      }

      AxisAlignedBB box = player.getEntityBoundingBox();
      List<AxisAlignedBB> collisions = player.worldObj.getCollidingBoundingBoxes(player, box.addCoord(x, 0.0, z));

      for (AxisAlignedBB collision : collisions) {
         x = collision.calculateXOffset(box, x);
      }

      box = box.offset(x, 0.0, 0.0);

      for (AxisAlignedBB collision : collisions) {
         z = collision.calculateZOffset(box, z);
      }

      return box.offset(0.0, 0.0, z);
   }

   private static double edgeDistance(AxisAlignedBB box) {
      AxisAlignedBB probe = new AxisAlignedBB(box.minX, box.minY - 0.01, box.minZ, box.maxX, box.minY, box.maxZ);
      return edgeDistance(box, mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, probe));
   }

   static double edgeDistance(AxisAlignedBB box, List<AxisAlignedBB> ground) {
      if (ground.isEmpty()) {
         return Double.NaN;
      }

      double x = box.minX + (box.maxX - box.minX) * 0.5;
      double z = box.minZ + (box.maxZ - box.minZ) * 0.5;
      double distance = Double.POSITIVE_INFINITY;

      for (AxisAlignedBB support : ground) {
         double dx = x < support.minX ? support.minX - x : (x > support.maxX ? x - support.maxX : 0.0);
         double dz = z < support.minZ ? support.minZ - z : (z > support.maxZ ? z - support.maxZ : 0.0);
         distance = Math.min(distance, Math.max(dx, dz));
      }

      return distance;
   }

   void onPacket(SendPacketEvent event) {
      this.syncBehavior();
      if (event.getPacket() instanceof C08PacketPlayerBlockPlacement packet && packet.getPlacedBlockDirection() != 255) {
         long now = System.currentTimeMillis();
         if (this.lastPlacement <= 0L || now - this.lastPlacement >= 1300L) {
            this.fadeStart = now;
         }

         this.lastPlacement = now;
         if (this.activeBehavior == 2
            && this.usable()
            && (!this.notMovingForward.isToggled() || mc.thePlayer.movementInput.moveForward <= 0.0F)
            && (!this.lookingDown.isToggled() || mc.thePlayer.rotationPitch >= 70.0F)
            && (!this.holdingRightClick.isToggled() || Utils.isBindDown(mc.gameSettings.keyBindUseItem))
            && (!this.holdingBlocks.isToggled() || holdingBlock(packet.getStack()))
            && ++this.placementCount >= this.sneakEvery.getInput()) {
            this.placementCount = 0;
            this.pendingPulse = 1;
         }

         if (this.sneakInjected && this.sneakKeyPressed.isToggled()) {
            this.blockJustPlaced = true;
         }
      }
   }

   private static boolean diagonalPose() {
      EntityPlayerSP player = mc.thePlayer;
      if (player != null
         && player.onGround
         && !player.movementInput.jump
         && !(player.movementInput.moveForward >= -0.01F)
         && !(Math.abs(player.movementInput.moveStrafe) > 0.01F)
         && !(player.rotationPitch < 75.0F)) {
         float sector = MathHelper.wrapAngleTo180_float(player.rotationYaw) % 90.0F;
         if (sector < 0.0F) {
            sector += 90.0F;
         }

         return sector > 20.0F && sector < 70.0F;
      } else {
         return false;
      }
   }

   static boolean safeHit(MovingObjectPosition hit) {
      return hit != null
         && hit.typeOfHit == MovingObjectType.BLOCK
         && hit.hitVec != null
         && hit.getBlockPos() != null
         && !nearEdge(
            hit.hitVec.xCoord - hit.getBlockPos().getX(),
            hit.hitVec.yCoord - hit.getBlockPos().getY(),
            hit.hitVec.zCoord - hit.getBlockPos().getZ(),
            hit.sideHit
         );
   }

   static boolean nearEdge(double x, double y, double z, EnumFacing side) {
      if (side != null && !(y < 0.0) && !(y > 1.0)) {
         double across;
         if (side != EnumFacing.NORTH && side != EnumFacing.SOUTH) {
            if (side != EnumFacing.WEST && side != EnumFacing.EAST) {
               return false;
            }

            across = z;
         } else {
            across = x;
         }

         double outside;
         if (across <= 0.12) {
            outside = 0.12 - across;
         } else {
            if (!(across >= 0.88)) {
               return false;
            }

            outside = across - 0.88;
         }

         double blend = Math.min(1.0, Math.max(0.0, outside / 0.12));
         return y <= 0.68 + blend * 0.22;
      } else {
         return false;
      }
   }

   private boolean aimOnDoubleShift() {
      if (this.activeBehavior != 2 && this.onDoubleShift.getInput() == 1.0 && this.usable() && diagonalPose() && holdingBlock(mc.thePlayer.getHeldItem())) {
         double distance = edgeDistance(predictedBox(mc.thePlayer));
         return (Double.isNaN(distance) || distance > this.edgeOffset.getInput())
            && safeHit(RotationUtils.rayCastBlock(mc.playerController.getBlockReachDistance(), mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch));
      } else {
         return false;
      }
   }

   private void updateRightClick() {
      long now = System.currentTimeMillis();
      if (this.activeBehavior != 2 && this.onDoubleShift.getInput() == 2.0 && this.usable() && diagonalPose() && holdingBlock(mc.thePlayer.getHeldItem())) {
         MovingObjectPosition hit = mc.objectMouseOver;
         if (hit != null && hit.typeOfHit == MovingObjectType.BLOCK) {
            if (!safeHit(hit)) {
               this.allowRightClick = true;
               this.unsafeHitSeen = true;
               this.lastUnsafeHit = now;
            } else if (!this.unsafeHitSeen || now - this.lastUnsafeHit >= 300L) {
               this.allowRightClick = false;
            }
         }
      } else {
         this.allowRightClick = true;
         this.unsafeHitSeen = false;
         this.lastUnsafeHit = now;
      }
   }

   void onRightClick(RightClickMouseEvent event) {
      this.syncBehavior();
      if (this.usable() && this.activeBehavior != 2) {
         this.updateRightClick();
         if (this.onDoubleShift.getInput() == 2.0 && !this.allowRightClick) {
            event.setCanceled(true);
         }
      }
   }

   void onRotation(ClientRotationEvent event) {
      this.syncBehavior();
      if (this.usable()) {
         boolean jumpAim = this.activeBehavior != 2 && this.onJump.getInput() == 2.0;
         boolean doubleAim = this.aimOnDoubleShift();
         if (this.activeBehavior == 2 || jumpAim || doubleAim) {
            if (!jumpAim || Utils.isBindDown(mc.gameSettings.keyBindJump) || doubleAim) {
               if (ModuleManager.bedAura == null || !ModuleManager.bedAura.shouldOverrideMouseOver()) {
                  if (holdingBlock(mc.thePlayer.getHeldItem())
                     && (!this.holdingRightClick.isToggled() || Utils.isBindDown(mc.gameSettings.keyBindUseItem))
                     && (!this.lookingDown.isToggled() || !(mc.thePlayer.rotationPitch < 70.0F))
                     && (!this.notMovingForward.isToggled() || !(mc.thePlayer.movementInput.moveForward > 0.0F))) {
                     float pitch = event.pitch != null ? event.pitch : RotationUtils.serverRotations[1];
                     TargetResult target = this.owner.findTarget(pitch, mc.playerController.getBlockReachDistance());
                     if (target != null) {
                        float yaw = event.yaw != null ? event.yaw : RotationUtils.serverRotations[0];
                        float[] angles = RotationUtils.smoothRotation(yaw, pitch, target.yaw, target.pitch, 15, 20.0F);
                        event.setYaw(angles[0]);
                        event.setPitch(angles[1]);
                     }
                  }
               }
            }
         }
      }
   }

   void onRender() {
      this.syncBehavior();
      if (this.activeBehavior != 2) {
         this.updateRightClick();
      }

      if (this.blocksHud.isToggled() && Utils.nullCheck() && mc.currentScreen == null) {
         long now = System.currentTimeMillis();
         float alpha = this.highlightAlpha(now);
         if (!(alpha <= 0.0F)) {
            String family = this.font.getSelectedOption();
            if (this.hudFont == null || !family.equals(this.fontName) || this.fontGeneration != FontManager.getGeneration()) {
               this.hudFont = FontManager.getHudRenderer(family, 1.0F);
               this.fontName = family;
               this.fontGeneration = FontManager.getGeneration();
            }

            if (this.countTick != mc.thePlayer.ticksExisted) {
               int count = 0;

               for (int slot = 0; slot < 9; slot++) {
                  ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
                  if (holdingBlock(stack) && !(((ItemBlock)stack.getItem()).getBlock() instanceof BlockLadder)) {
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
                  this.countLabel, -this.hudFont.getStringWidth(this.countLabel) / 2.0F, 0.0F, Math.max(4, Math.round(alpha * 255.0F)) << 24 | 16777215, true
               );
            GlStateManager.popMatrix();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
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

   private static final class ScopedButton extends ButtonSetting {
      ScopedButton(GroupSetting group, String name, boolean value) {
         super(group, name, value);
      }

      @Override
      public String getProfileKey() {
         return "OpenJade." + super.getProfileKey();
      }

      @Override
      public void loadProfile(JsonObject data) {
         if (data.has(this.getProfileKey())) {
            super.loadProfile(data);
         }
      }
   }

   private static final class ScopedSlider extends SliderSetting {
      ScopedSlider(GroupSetting group, String name, String suffix, double value, double min, double max, double step) {
         super(group, name, suffix, value, min, max, step);
      }

      ScopedSlider(GroupSetting group, String name, int value, String[] options) {
         super(group, name, value, options);
      }

      @Override
      public String getProfileKey() {
         return "OpenJade." + super.getProfileKey();
      }

      @Override
      public void loadProfile(JsonObject data) {
         if (data.has(this.getProfileKey())) {
            super.loadProfile(data);
         }
      }
   }
}
