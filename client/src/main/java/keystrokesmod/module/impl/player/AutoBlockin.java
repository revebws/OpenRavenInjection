package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.MouseEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.Map.Entry;
import keystrokesmod.clickgui.ClickGui;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.mixin.interfaces.IMixinItemRenderer;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ItemListSetting;
import keystrokesmod.module.setting.impl.KeySetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.slinky.client.render.RecoveredGuiScreen;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Timer;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.blockin.AutoBlockinSupport.BlockUtils;
import keystrokesmod.utility.scaffold.ScaffoldSupport;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockLadder;
import net.minecraft.block.BlockWall;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

public class AutoBlockin extends Module {
   private static final EnumFacing[] HORIZONTALS = new EnumFacing[]{EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.NORTH};
   private static final AutoBlockin.SupportOffset[] SUPPORTS = new AutoBlockin.SupportOffset[]{
      new AutoBlockin.SupportOffset(0, 1, 0, EnumFacing.DOWN),
      new AutoBlockin.SupportOffset(0, -1, 0, EnumFacing.UP),
      new AutoBlockin.SupportOffset(0, 0, -1, EnumFacing.SOUTH),
      new AutoBlockin.SupportOffset(0, 0, 1, EnumFacing.NORTH),
      new AutoBlockin.SupportOffset(1, 0, 0, EnumFacing.WEST),
      new AutoBlockin.SupportOffset(-1, 0, 0, EnumFacing.EAST)
   };
   private static final AutoBlockin.SupportOffset[] ROOF_SUPPORTS = new AutoBlockin.SupportOffset[]{
      new AutoBlockin.SupportOffset(0, 1, 0, EnumFacing.DOWN),
      new AutoBlockin.SupportOffset(0, 0, -1, EnumFacing.SOUTH),
      new AutoBlockin.SupportOffset(0, 0, 1, EnumFacing.NORTH),
      new AutoBlockin.SupportOffset(1, 0, 0, EnumFacing.WEST),
      new AutoBlockin.SupportOffset(-1, 0, 0, EnumFacing.EAST)
   };
   private static final double GRID_INSET = 0.05;
   private static final double GRID_STEP = 0.2;
   private static final int GRID_N = (int)Math.round(5.0);
   public final SliderSetting speed;
   public final SliderSetting range;
   public final SliderSetting randomization;
   public final SliderSetting rotationTolerance;
   public final SliderSetting showProgress;
   public final ButtonSetting spoofItem;
   public final ButtonSetting silentAim;
   public final ButtonSetting silentSwing;
   public final ButtonSetting autoCenter;
   public final ButtonSetting disableWhenComplete;
   public final ButtonSetting disableInCreative;
   public final ButtonSetting skipNearBed;
   public final ButtonSetting prioritizeStrongerBlocks;
   public final KeySetting activationKey;
   public final ButtonSetting ignoreBlocksToggle;
   public final ItemListSetting ignoredBlocks;
   public static boolean active;
   public static String percentText;
   private boolean waitRelease;
   private int previousSlot = -1;
   private int plannedSlot = -1;
   private boolean placeQueued;
   private BlockPos targetHitPos;
   private EnumFacing targetSide;
   private float aimYaw;
   private float aimPitch;
   private BlockPos hitAt;
   private EnumFacing hitSide;
   private Vec3 placeAt;
   private Float lastYaw;
   private Float lastPitch;
   private List<BlockPos> path;
   private BlockPos pathOrigin;
   private final Map<BlockPos, Integer> failedCooldown = new HashMap<>();
   private EntityPlayerSP sessionPlayer;
   private World sessionWorld;
   private boolean controlsInput;
   private boolean sentUseEntity;
   private boolean sentAnyDigging;
   private float fillCount;
   private float fillTargetCount;
   private float lastFillCount = -1.0F;
   private float lastFillTargetCount = -1.0F;
   private float circleProgress;
   private float animStartProgress;
   private float animTargetProgress;
   private long animStartTime;
   private Timer progressFadeTimer;
   private Timer progressFadeInTimer;
   private float previousProgressAlpha;

   public AutoBlockin() {
      super("AutoBlockin", Module.category.player);
      this.registerSetting(this.speed = new SliderSetting("Speed", 15.0, 1.0, 100.0, 1.0));
      this.registerSetting(this.range = new SliderSetting("Range", " blocks", 4.5, 3.0, 6.0, 0.1));
      this.registerSetting(this.randomization = new SliderSetting("Randomization", "%", 0.0, 0.0, 100.0, 1.0));
      this.registerSetting(this.rotationTolerance = new SliderSetting("Rotation tolerance", "°", 25.0, 20.0, 100.0, 1.0));
      this.registerSetting(this.showProgress = new SliderSetting("Show progress", true, 0, new String[]{"Circle", "Percentage"}));
      this.registerSetting(this.spoofItem = new ButtonSetting("Spoof item", false));
      this.registerSetting(this.silentAim = new ButtonSetting("Silent aim", true));
      this.registerSetting(this.silentSwing = new ButtonSetting("Silent swing", false));
      this.registerSetting(this.autoCenter = new ButtonSetting("Auto center", true));
      this.registerSetting(this.disableWhenComplete = new ButtonSetting("Disable when complete", false));
      this.registerSetting(this.disableInCreative = new ButtonSetting("Disable in creative", true));
      this.registerSetting(this.skipNearBed = new ButtonSetting("Skip near bed", true));
      this.registerSetting(this.prioritizeStrongerBlocks = new ButtonSetting("Prioritize stronger blocks", true));
      this.registerSetting(this.activationKey = new KeySetting("Activation key", 0));
      this.registerSetting(this.ignoreBlocksToggle = new ButtonSetting("Ignore blocks", false));
      this.registerSetting(this.ignoredBlocks = new ItemListSetting("Items"));
      this.liteModule = true;
      this.closetModule = true;
      this.guiUpdate();
   }

   private static Minecraft mc() {
      return Minecraft.getMinecraft();
   }

   @Override
   public void guiUpdate() {
      this.ignoredBlocks.setVisible(this.ignoreBlocksToggle.isToggled(), this);
   }

   @Override
   public void guiButtonToggled(ButtonSetting b) {
      if (b == this.ignoreBlocksToggle) {
         this.guiUpdate();
      }
   }

   public int getSpoofedSlot() {
      return this.isEnabled() && active && this.spoofItem.isToggled() && this.previousSlot >= 0 && this.previousSlot < 9 ? this.previousSlot : -1;
   }

   @Override
   public void onEnable() {
      this.stop();
      this.waitRelease = false;
      this.sentUseEntity = false;
      this.sentAnyDigging = false;
      percentText = null;
      this.resetProgressState();
   }

   @Override
   public void onDisable() {
      this.stop();
      this.waitRelease = false;
      this.sentUseEntity = false;
      this.sentAnyDigging = false;
      percentText = null;
      this.resetProgressState();
   }

   @SubscribeEvent
   public void onWorldUnload(Unload event) {
      this.stop();
      this.waitRelease = false;
      this.sentUseEntity = false;
      this.sentAnyDigging = false;
      percentText = null;
      this.resetProgressState();
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
   public void onSendPacket(SendPacketEvent event) {
      if (event.getPacket() instanceof C03PacketPlayer) {
         this.sentUseEntity = false;
         this.sentAnyDigging = false;
      } else if (event.getPacket() instanceof C02PacketUseEntity) {
         this.sentUseEntity = true;
      } else if (event.getPacket() instanceof C07PacketPlayerDigging) {
         this.sentAnyDigging = true;
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onMouse(MouseEvent e) {
      if (active && e.button > -1) {
         int keyCode = e.button - 100;
         if (keyCode == mc().gameSettings.keyBindAttack.getKeyCode() || keyCode == mc().gameSettings.keyBindUseItem.getKeyCode()) {
            e.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onClientRotation(ClientRotationEvent event) {
      this.placeQueued = false;
      Minecraft mc = mc();
      if (active && !this.sameSession()) {
         this.stop();
      }

      if (!this.shouldYield(mc) && this.checkActivation() && this.pickLargestSlot() != -1) {
         if (this.getTarget()) {
            if (!active) {
               this.beginSession(mc);
            }

            this.equipPlannedSlot(mc);
            float prevServerYaw = RotationUtils.serverRotations[0];
            float prevServerPitch = RotationUtils.serverRotations[1];
            float baseYaw = event.yaw != null ? event.yaw : prevServerYaw;
            float basePitch = event.pitch != null ? event.pitch : prevServerPitch;
            float[] sm = this.getRotationsSmoothed(baseYaw, basePitch, this.aimYaw, this.aimPitch);
            float[] fixed = this.fixSensitivity(sm[0], sm[1], prevServerYaw, prevServerPitch);
            MovingObjectPosition mop = RotationUtils.rayCastBlock(this.range.getInput(), fixed[0], fixed[1]);
            double tol = this.rotationTolerance.getInput();
            if (mop != null
               && mop.getBlockPos().equals(this.targetHitPos)
               && mop.sideHit == this.targetSide
               && Math.abs(wrap(fixed[0] - this.aimYaw)) <= tol
               && Math.abs(fixed[1] - this.aimPitch) <= tol) {
               this.hitAt = mop.getBlockPos();
               this.hitSide = mop.sideHit;
               this.placeAt = mop.hitVec;
               this.placeQueued = true;
            }

            event.claimExactRotations(fixed[0], fixed[1], false, this);
            RotationHelper.get().forceMovementFix = true;
            event.setCanceled(true);
            this.lastYaw = fixed[0];
            this.lastPitch = fixed[1];
         } else {
            this.updateEnclosureCounts(mc);
            if (active && this.disableWhenComplete.isToggled() && this.fillTargetCount > 0.0F && this.fillCount >= this.fillTargetCount) {
               if (this.activationKey.getKey() == 0) {
                  this.disable();
               } else {
                  this.stop();
                  this.waitRelease = true;
               }
            } else if (active) {
               this.stop();
            }
         }
      } else {
         if (active) {
            this.stop();
         }
      }
   }

   @SubscribeEvent
   public void onPrePlayerInput(PrePlayerInputEvent prePlayerInputEvent) {
      Minecraft minecraft = mc();
      if (active && this.autoCenter.isToggled() && Utils.nullCheck() && minecraft.currentScreen == null) {
         if (prePlayerInputEvent.getForward() == 0.0F && prePlayerInputEvent.getStrafe() == 0.0F) {
            double amount = minecraft.thePlayer.posX - Math.floor(minecraft.thePlayer.posX);
            double amount2 = minecraft.thePlayer.posZ - Math.floor(minecraft.thePlayer.posZ);
            if (!(amount >= 0.31) || !(amount <= 0.69) || !(amount2 >= 0.31) || !(amount2 <= 0.69)) {
               double amount3 = Math.floor(minecraft.thePlayer.posX) + 0.5 - minecraft.thePlayer.posX;
               double amount4 = Math.floor(minecraft.thePlayer.posZ) + 0.5 - minecraft.thePlayer.posZ;
               double amount5 = Math.toRadians(minecraft.thePlayer.rotationYaw);
               double amount6 = Math.sin(amount5);
               double amount7 = Math.cos(amount5);
               double amount8 = amount3 * -amount6 + amount4 * amount7;
               double amount9 = amount3 * amount7 + amount4 * amount6;
               float value = Math.abs(amount8) > 0.08 ? (amount8 > 0.0 ? 1.0F : -1.0F) : 0.0F;
               float value2 = Math.abs(amount9) > 0.08 ? (amount9 > 0.0 ? 1.0F : -1.0F) : 0.0F;
               prePlayerInputEvent.setForward(value);
               prePlayerInputEvent.setStrafe(value2);
            }
         }
      }
   }

   @SubscribeEvent
   public void onPreUpdate(PreUpdateEvent e) {
      Minecraft mc = mc();
      if (!Utils.nullCheck() || mc.playerController == null) {
         this.stop();
         percentText = null;
      } else if (active && !this.sameSession()) {
         this.stop();
         percentText = null;
      } else {
         if (this.spoofItem.isToggled() && active && mc.getItemRenderer() != null) {
            IMixinItemRenderer itemRenderer = (IMixinItemRenderer)mc.getItemRenderer();
            itemRenderer.setCancelUpdate(true);
            itemRenderer.setCancelReset(true);
         }

         this.decrementCooldowns();
         if (active && this.lastYaw != null && this.lastPitch != null && !this.silentAim.isToggled()) {
            mc.thePlayer.rotationYaw = this.lastYaw;
            mc.thePlayer.rotationPitch = this.lastPitch;
         }

         if (this.placeQueued) {
            this.placeQueued = false;
            Float serverYaw = RotationHelper.get().getServerYaw();
            Float serverPitch = RotationHelper.get().getServerPitch();
            if (serverYaw != null && serverPitch != null && this.hitAt != null && this.hitSide != null) {
               MovingObjectPosition mop = RotationUtils.rayCastBlock(this.range.getInput(), serverYaw, serverPitch);
               if (mop != null && mop.getBlockPos().equals(this.hitAt) && mop.sideHit == this.hitSide) {
                  this.placeAt = mop.hitVec;
                  BlockPos placementPos = this.hitAt.offset(this.hitSide);
                  ItemStack held = mc.thePlayer.getHeldItem();
                  if (this.usable(held)
                     && !this.isNearBed(placementPos)
                     && !this.isBlockedByEntity(placementPos)
                     && mc.playerController.onPlayerRightClick(mc.thePlayer, mc.theWorld, held, this.hitAt, this.hitSide, this.placeAt)) {
                     ScaffoldSupport.PlayerUtils.swing(this.silentSwing.isToggled(), true);
                     this.failedCooldown.remove(placementPos);
                     if (this.path != null && !this.path.isEmpty() && this.path.get(0).equals(placementPos)) {
                        this.path.remove(0);
                        if (this.path.isEmpty()) {
                           this.path = null;
                           this.pathOrigin = null;
                        }
                     }
                  } else {
                     this.failedCooldown.put(placementPos, 5);
                     if (this.path != null && !this.path.isEmpty() && this.path.get(0).equals(placementPos)) {
                        this.path = null;
                        this.pathOrigin = null;
                     }
                  }
               }
            }
         }

         boolean counting = mc.currentScreen == null && (active || this.activationKey.getKey() != 0 && this.isActivationKeyDown());
         if (counting) {
            this.updateEnclosureCounts(mc);
            if (active && this.fillTargetCount > 0.0F && this.fillCount >= this.fillTargetCount && this.disableWhenComplete.isToggled()) {
               if (this.activationKey.getKey() == 0) {
                  this.disable();
               } else {
                  this.stop();
                  this.waitRelease = true;
               }
            }
         } else {
            this.fillCount = 0.0F;
            this.fillTargetCount = 0.0F;
            this.lastFillCount = -1.0F;
            this.lastFillTargetCount = -1.0F;
         }
      }
   }

   @SubscribeEvent
   public void onRenderTick(RenderTickEvent e) {
      if (e.phase == Phase.END && Utils.nullCheck()) {
         Minecraft mc = mc();
         int progressMode = (int)this.showProgress.getInput();
         if (progressMode != -1
            && !mc.gameSettings.showDebugInfo
            && (mc.currentScreen == null || mc.currentScreen instanceof GuiChat)
            && (!this.disableInCreative.isToggled() || !ScaffoldSupport.PlayerUtils.isCreative())) {
            long elapsed = System.currentTimeMillis() - this.animStartTime;
            if (elapsed < 50L) {
               float t = (float)elapsed / 50.0F;
               this.circleProgress = lerp(this.animStartProgress, this.animTargetProgress, quadInOutEasing(t));
            } else {
               this.circleProgress = this.animTargetProgress;
            }

            boolean hasValidProgress = this.fillTargetCount > 0.0F && (active || this.fillCount > 0.0F);
            int alpha = this.updateProgressAlpha(hasValidProgress);
            if (alpha <= 10) {
               if (!hasValidProgress && !active) {
                  percentText = null;
               }
            } else {
               float ratio = clamp01(this.circleProgress);
               if (progressMode == 1) {
                  this.renderPercentage(ratio, alpha);
               } else {
                  this.renderCircleProgress(ratio, alpha);
               }
            }
         } else {
            this.resetProgressFade();
            if (!active) {
               percentText = null;
            }
         }
      }
   }

   private boolean sameSession() {
      return this.sessionPlayer == mc().thePlayer && this.sessionWorld == mc().theWorld;
   }

   private boolean scaffoldActive() {
      Scaffold scaffold = (Scaffold)ModuleManager.getModule(Scaffold.class);
      return Scaffold.active || scaffold != null && scaffold.isEnabled() && scaffold.mode.getInput() == 1.0 && scaffold.riseTelly.active();
   }

   private boolean ownScreen() {
      return mc().currentScreen instanceof ClickGui || mc().currentScreen instanceof RecoveredGuiScreen;
   }

   private boolean shouldYield(Minecraft mc) {
      return !Utils.nullCheck()
         || mc.playerController == null
         || !mc.inGameHasFocus
         || mc.thePlayer.isDead
         || ScaffoldSupport.PlayerUtils.isAdventure()
         || mc.currentScreen != null && !this.ownScreen()
         || this.sentUseEntity
         || this.sentAnyDigging
         || this.scaffoldActive()
         || Freecam.freeEntity != null
         || ModuleManager.autoBedDef != null && ModuleManager.autoBedDef.isBuilding()
         || this.disableInCreative.isToggled() && ScaffoldSupport.PlayerUtils.isCreative();
   }

   private boolean isActivationKeyDown() {
      int key = this.activationKey.getKey();
      if (key == 0) {
         return false;
      } else if (key >= 1000 && !Mouse.isCreated()) {
         return false;
      } else {
         return key < 1000 && !Keyboard.isCreated() ? false : this.activationKey.isPressed();
      }
   }

   private boolean checkActivation() {
      if (this.activationKey.getKey() != 0) {
         boolean down = this.isActivationKeyDown();
         if (this.waitRelease) {
            if (down) {
               return false;
            }

            this.waitRelease = false;
         }

         return down;
      } else {
         this.waitRelease = false;
         return true;
      }
   }

   private void beginSession(Minecraft mc) {
      if (ModuleManager.bedAura != null && ModuleManager.bedAura.isEnabled()) {
         ModuleManager.bedAura.pauseForAutoBlockin();
      }

      this.sessionPlayer = mc.thePlayer;
      this.sessionWorld = mc.theWorld;
      this.previousSlot = mc.thePlayer.inventory.currentItem;
      AutoTool autoTool = (AutoTool)ModuleManager.getModule(AutoTool.class);
      if (autoTool != null && autoTool.previousSlot != -1) {
         this.previousSlot = autoTool.previousSlot;
      }

      active = true;
      this.controlsInput = true;
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), false);
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), false);
   }

   private void stop() {
      Minecraft mc = mc();
      if (mc != null && this.sameSession() && this.sessionPlayer != null && this.previousSlot >= 0 && this.previousSlot < 9) {
         Utils.switchSlot(this.previousSlot, false);
      }

      if (mc != null && mc.getItemRenderer() != null) {
         IMixinItemRenderer itemRenderer = (IMixinItemRenderer)mc.getItemRenderer();
         itemRenderer.setCancelUpdate(false);
         itemRenderer.setCancelReset(false);
      }

      if (this.controlsInput && mc != null && mc.gameSettings != null) {
         boolean restore = this.sameSession() && mc.inGameHasFocus && mc.currentScreen == null;
         this.restoreKey(mc.gameSettings.keyBindAttack, restore);
         this.restoreKey(mc.gameSettings.keyBindUseItem, restore);
      }

      this.controlsInput = false;
      if (active) {
         active = false;
      }

      this.previousSlot = -1;
      this.plannedSlot = -1;
      this.path = null;
      this.pathOrigin = null;
      this.failedCooldown.clear();
      this.placeQueued = false;
      this.targetHitPos = null;
      this.targetSide = null;
      this.hitAt = null;
      this.hitSide = null;
      this.placeAt = null;
      this.lastYaw = null;
      this.lastPitch = null;
      this.aimYaw = 0.0F;
      this.aimPitch = 0.0F;
      this.sessionPlayer = null;
      this.sessionWorld = null;
      RotationHelper.get().releaseRotations(this);
   }

   private void restoreKey(KeyBinding binding, boolean restore) {
      int code = binding.getKeyCode();
      boolean down = false;
      if (restore) {
         if (code < 0) {
            down = Mouse.isCreated() && Mouse.isButtonDown(code + 100);
         } else {
            down = Keyboard.isCreated() && Keyboard.isKeyDown(code);
         }
      }

      KeyBinding.setKeyBindState(code, down);
   }

   private void decrementCooldowns() {
      if (!this.failedCooldown.isEmpty()) {
         Iterator<Entry<BlockPos, Integer>> it = this.failedCooldown.entrySet().iterator();

         while (it.hasNext()) {
            Entry<BlockPos, Integer> entry = it.next();
            int next = (entry.getValue() != null ? entry.getValue() : 0) - 1;
            if (next <= 0) {
               it.remove();
            } else {
               entry.setValue(next);
            }
         }
      }
   }

   private boolean usable(ItemStack itemStack) {
      if (itemStack != null && itemStack.stackSize > 0 && BlockUtils.isBlockItem(itemStack)) {
         Block block = BlockUtils.blockOf(itemStack);
         if (block == null || !BlockUtils.isPlaceable(block)) {
            return false;
         } else {
            return !(block instanceof BlockLadder) && block != Blocks.pumpkin
               ? !this.ignoreBlocksToggle.isToggled() || !this.ignoredBlocks.matches(itemStack)
               : false;
         }
      } else {
         return false;
      }
   }

   private int pickStrongestSlot() {
      Minecraft mc = mc();
      int slot = -1;
      float best = -1.0F;
      int most = 0;

      for (int i = 0; i < 9; i++) {
         ItemStack stack = mc.thePlayer.inventory.getStackInSlot(i);
         if (this.usable(stack)) {
            Block block = BlockUtils.blockOf(stack);
            float ticks = BlockUtils.breakTicks(block);
            if (!(ticks < 0.0F)) {
               int size = stack.stackSize;
               if (ticks > best || ticks == best && size > most) {
                  best = ticks;
                  most = size;
                  slot = i;
               }
            }
         }
      }

      return slot;
   }

   private int pickWeakestSlot() {
      Minecraft mc = mc();
      int slot = -1;
      float best = Float.MAX_VALUE;
      int most = 0;

      for (int i = 0; i < 9; i++) {
         ItemStack stack = mc.thePlayer.inventory.getStackInSlot(i);
         if (this.usable(stack)) {
            Block block = BlockUtils.blockOf(stack);
            float ticks = BlockUtils.breakTicks(block);
            if (!(ticks < 0.0F)) {
               int size = stack.stackSize;
               if (ticks < best || ticks == best && size > most) {
                  best = ticks;
                  most = size;
                  slot = i;
               }
            }
         }
      }

      return slot;
   }

   private int pickLargestSlot() {
      Minecraft mc = mc();
      int slot = -1;
      int most = 0;

      for (int i = 0; i < 9; i++) {
         ItemStack stack = mc.thePlayer.inventory.getStackInSlot(i);
         if (this.usable(stack) && stack.stackSize > most) {
            most = stack.stackSize;
            slot = i;
         }
      }

      return slot;
   }

   private int selectSlotForPlacement(BlockPos placed) {
      if (!this.prioritizeStrongerBlocks.isToggled()) {
         return this.pickLargestSlot();
      } else {
         int strongSlot = this.pickStrongestSlot();
         int weakSlot = this.pickWeakestSlot();
         if (strongSlot == -1 && weakSlot == -1) {
            return -1;
         } else if (this.isDirectAdjacentPlacement(placed)) {
            return strongSlot != -1 ? strongSlot : weakSlot;
         } else {
            return weakSlot != -1 ? weakSlot : strongSlot;
         }
      }
   }

   private void equipPlannedSlot(Minecraft mc) {
      if (this.spoofItem.isToggled() && mc.getItemRenderer() != null) {
         IMixinItemRenderer itemRenderer = (IMixinItemRenderer)mc.getItemRenderer();
         itemRenderer.setCancelUpdate(true);
         itemRenderer.setCancelReset(true);
      }

      if (this.plannedSlot >= 0 && this.plannedSlot < 9 && mc.thePlayer.inventory.currentItem != this.plannedSlot) {
         Utils.switchSlot(this.plannedSlot, false);
      }
   }

   private BlockPos playerFeet() {
      Minecraft mc = mc();
      return new BlockPos(MathHelper.floor_double(mc.thePlayer.posX), MathHelper.floor_double(mc.thePlayer.posY), MathHelper.floor_double(mc.thePlayer.posZ));
   }

   private BlockPos playerRoof(BlockPos blockPos) {
      Minecraft minecraft = mc();
      AxisAlignedBB entityBoundingBox = minecraft.thePlayer.getEntityBoundingBox();
      double amount = entityBoundingBox != null ? entityBoundingBox.maxY : minecraft.thePlayer.posY + minecraft.thePlayer.height;
      int index = Math.max(blockPos.getY() + 2, MathHelper.floor_double(amount - 1.0E-6) + 1);
      return new BlockPos(blockPos.getX(), index, blockPos.getZ());
   }

   private boolean isPlayerBlock(BlockPos pos) {
      BlockPos feet = this.playerFeet();
      return pos.getX() == feet.getX() && pos.getZ() == feet.getZ() && pos.getY() >= feet.getY() && pos.getY() < this.playerRoof(feet).getY();
   }

   private boolean isOnCooldown(BlockPos pos) {
      Integer cd = this.failedCooldown.get(pos);
      return cd != null && cd > 0;
   }

   private boolean isBlockedByEntity(BlockPos pos) {
      if (this.isOnCooldown(pos)) {
         return true;
      }

      Minecraft mc = mc();
      AxisAlignedBB blockAABB = new AxisAlignedBB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1.0, pos.getY() + 1.0, pos.getZ() + 1.0);
      AxisAlignedBB playerBox = mc.thePlayer.getEntityBoundingBox();
      return playerBox != null && playerBox.intersectsWith(blockAABB) ? true : !mc.theWorld.checkNoEntityCollision(blockAABB, null);
   }

   private boolean isNearBed(BlockPos pos) {
      if (!this.skipNearBed.isToggled()) {
         return false;
      }

      if (keystrokesmod.utility.BlockUtils.getBlock(pos) instanceof BlockBed) {
         return true;
      }

      for (EnumFacing facing : EnumFacing.VALUES) {
         if (keystrokesmod.utility.BlockUtils.getBlock(pos.offset(facing)) instanceof BlockBed) {
            return true;
         }
      }

      return false;
   }

   private boolean isReplaceableTarget(BlockPos blockPos) {
      Minecraft minecraft = mc();
      return blockPos != null && minecraft != null && minecraft.thePlayer != null && minecraft.theWorld != null
         ? BlockUtils.isReplaceable(keystrokesmod.utility.BlockUtils.getBlock(blockPos), keystrokesmod.utility.BlockUtils.replaceable(blockPos))
         : false;
   }

   private boolean isValidSupport(BlockPos pos) {
      Minecraft minecraft = mc();
      if (pos != null && minecraft != null && minecraft.thePlayer != null && minecraft.theWorld != null && !this.isReplaceableTarget(pos)) {
         Block block = keystrokesmod.utility.BlockUtils.getBlock(pos);
         return block != null
            && !keystrokesmod.utility.BlockUtils.isInteractable(block)
            && !(block instanceof BlockFence)
            && !(block instanceof BlockWall)
            && BlockUtils.isSupport(block);
      } else {
         return false;
      }
   }

   private boolean hasValidSupport(BlockPos pos) {
      for (EnumFacing facing : EnumFacing.VALUES) {
         if (this.isValidSupport(pos.offset(facing))) {
            return true;
         }
      }

      return false;
   }

   private boolean isDirectAdjacentPlacement(BlockPos placed) {
      BlockPos feet = this.playerFeet();
      BlockPos blockPos = this.playerRoof(feet);
      int dy = placed.getX() - feet.getX();
      int dz = placed.getZ() - feet.getZ();
      return dy == 0 && dz == 0 && placed.getY() == blockPos.getY()
         ? true
         : placed.getY() >= feet.getY() && placed.getY() < blockPos.getY() && (Math.abs(dy) == 1 && dz == 0 || Math.abs(dz) == 1 && dy == 0);
   }

   private boolean getTarget() {
      double reachVal = this.range.getInput();
      Vec3 eye = mc().thePlayer.getPositionEyes(1.0F);
      AutoBlockin.AimResult result = this.tryActivePath(reachVal, eye);
      if (result == null) {
         result = this.roofAim(reachVal, eye);
      }

      if (result == null) {
         result = this.sidesAim(reachVal, eye);
      }

      if (result == null) {
         return false;
      }

      BlockPos placed = result.supportBlock.offset(result.face);
      int slot = this.selectSlotForPlacement(placed);
      if (slot == -1) {
         return false;
      }

      this.plannedSlot = slot;
      this.targetHitPos = result.supportBlock;
      this.targetSide = result.face;
      this.aimYaw = result.yaw;
      this.aimPitch = result.pitch;
      return true;
   }

   private AutoBlockin.AimResult tryActivePath(double reachVal, Vec3 eye) {
      if (this.path != null && !this.path.isEmpty()) {
         BlockPos blockPos = this.playerFeet();
         if (this.pathOrigin == null
            || this.pathOrigin.getX() == blockPos.getX() && this.pathOrigin.getZ() == blockPos.getZ() && Math.abs(this.pathOrigin.getY() - blockPos.getY()) <= 1) {
            while (!this.path.isEmpty()) {
               BlockPos next = this.path.get(0);
               if (this.isReplaceableTarget(next)
                  && !this.isPlayerBlock(next)
                  && !this.isBlockedByEntity(next)
                  && !this.isNearBed(next)
                  && !this.isOnCooldown(next)) {
                  break;
               }

               this.path.remove(0);
            }

            if (this.path.isEmpty()) {
               this.path = null;
               this.pathOrigin = null;
               return null;
            }

            AutoBlockin.AimResult result = this.findBestForGoals(Collections.singletonList(this.path.get(0)), reachVal, eye, SUPPORTS);
            if (result == null) {
               this.path = null;
               this.pathOrigin = null;
            }

            return result;
         } else {
            this.path = null;
            this.pathOrigin = null;
            return null;
         }
      } else {
         this.pathOrigin = null;
         return null;
      }
   }

   private AutoBlockin.AimResult roofAim(double reachVal, Vec3 eye) {
      BlockPos blockPos = this.playerFeet();
      BlockPos aboveHead = this.playerRoof(blockPos);
      if (this.isReplaceableTarget(aboveHead) && !this.isBlockedByEntity(aboveHead) && !this.isNearBed(aboveHead) && !this.isOnCooldown(aboveHead)) {
         AutoBlockin.AimResult direct = this.findBestForGoals(Collections.singletonList(aboveHead), reachVal, eye, ROOF_SUPPORTS);
         if (direct != null) {
            return direct;
         }

         ArrayList route = new ArrayList(4);

         for (EnumFacing rp12 : HORIZONTALS) {
            BlockPos step = aboveHead.offset(rp12);
            if (this.isReplaceableTarget(step)
               && !this.isPlayerBlock(step)
               && !this.isBlockedByEntity(step)
               && !this.isNearBed(step)
               && !this.isOnCooldown(step)) {
               route.add(step);
            }
         }

         if (!route.isEmpty()) {
            AutoBlockin.AimResult pathRes = this.findBestForGoals(route, reachVal, eye, SUPPORTS);
            if (pathRes != null) {
               return pathRes;
            }
         }

         AutoBlockin.AimResult pathAim = this.findPathAim(aboveHead, blockPos, 8, -3, 6, reachVal, eye);
         if (pathAim != null) {
            return pathAim;
         }

         double r2 = reachVal * reachVal;
         double rp12 = (reachVal + 1.0) * (reachVal + 1.0);
         int minY = MathHelper.floor_double(eye.yCoord) + 1;
         int maxY = MathHelper.floor_double(eye.yCoord + reachVal);
         int minX = MathHelper.floor_double(eye.xCoord - reachVal);
         int maxX = MathHelper.floor_double(eye.xCoord + reachVal);
         int minZ = MathHelper.floor_double(eye.zCoord - reachVal);
         int maxZ = MathHelper.floor_double(eye.zCoord + reachVal);
         ArrayList<AutoBlockin.BlockCandidate> cands = new ArrayList<>();

         for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
               for (int z = minZ; z <= maxZ; z++) {
                  double dx = x + 0.5 - eye.xCoord;
                  double dy = y + 0.5 - eye.yCoord;
                  double dz = z + 0.5 - eye.zCoord;
                  if (!(dx * dx + dy * dy + dz * dz > rp12)) {
                     BlockPos bp = new BlockPos(x, y, z);
                     if (this.isValidSupport(bp)) {
                        double d2 = keystrokesmod.utility.BlockUtils.dist2PointAABB(eye, bp);
                        if (!(d2 > r2)) {
                           cands.add(new AutoBlockin.BlockCandidate(d2, bp));
                        }
                     }
                  }
               }
            }
         }

         Collections.sort(cands, Comparator.comparingDouble(c -> c.dist));

         for (AutoBlockin.BlockCandidate cand : cands) {
            AutoBlockin.AimResult res = this.getBestRotationsToBlock(cand.pos, eye, reachVal, minY);
            if (res != null) {
               return res;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private AutoBlockin.AimResult sidesAim(double reachVal, Vec3 eye) {
      BlockPos feet = this.playerFeet();
      BlockPos head = this.playerRoof(feet);
      ArrayList<BlockPos> primaryGoals = new ArrayList<>(12);

      for (EnumFacing dir : HORIZONTALS) {
         for (int scaffoldRes = feet.getY(); scaffoldRes < head.getY(); scaffoldRes++) {
            BlockPos upper = new BlockPos(feet.getX() + dir.getFrontOffsetX(), scaffoldRes, feet.getZ() + dir.getFrontOffsetZ());
            if (this.isReplaceableTarget(upper) && !this.isBlockedByEntity(upper) && !this.isNearBed(upper) && !this.isOnCooldown(upper)) {
               primaryGoals.add(upper);
            }
         }
      }

      if (primaryGoals.isEmpty()) {
         return null;
      }

      Vec3 enemyPos = this.findClosestEnemyPos(100.0);
      if (enemyPos != null) {
         Collections.sort(primaryGoals, (a, b) -> {
            double da = sq(a.getX() + 0.5 - enemyPos.xCoord) + sq(a.getY() + 0.5 - enemyPos.yCoord) + sq(a.getZ() + 0.5 - enemyPos.zCoord);
            double db = sq(b.getX() + 0.5 - enemyPos.xCoord) + sq(b.getY() + 0.5 - enemyPos.yCoord) + sq(b.getZ() + 0.5 - enemyPos.zCoord);
            return Double.compare(da, db);
         });
         int individualCount = Math.min(3, primaryGoals.size());

         for (int i = 0; i < individualCount; i++) {
            AutoBlockin.AimResult rEnemy = this.findBestForGoals(Collections.singletonList(primaryGoals.get(i)), reachVal, eye, SUPPORTS);
            if (rEnemy != null) {
               return rEnemy;
            }
         }

         if (primaryGoals.size() > individualCount) {
            AutoBlockin.AimResult rest = this.findBestForGoals(primaryGoals.subList(individualCount, primaryGoals.size()), reachVal, eye, SUPPORTS);
            if (rest != null) {
               return rest;
            }
         }
      } else {
         AutoBlockin.AimResult direct = this.findBestForGoals(primaryGoals, reachVal, eye, SUPPORTS);
         if (direct != null) {
            return direct;
         }
      }

      boolean flag = (mc().thePlayer.isInWater() || mc().thePlayer.isInLava()) && !mc().thePlayer.onGround;
      ArrayList<BlockPos> scaffoldGoals = new ArrayList<>();
      HashSet<BlockPos> seenScaffold = new HashSet<>();

      for (BlockPos g : primaryGoals) {
         BlockPos down = g.down();
         if (this.isValidScaffoldGoal(down) && seenScaffold.add(down) && this.hasValidSupport(down)) {
            scaffoldGoals.add(down);
         }

         for (EnumFacing f : EnumFacing.VALUES) {
            BlockPos adj = g.offset(f);
            if (adj.getY() < head.getY() && this.isValidScaffoldGoal(adj) && seenScaffold.add(adj) && this.hasValidSupport(adj)) {
               scaffoldGoals.add(adj);
            }
         }
      }

      if (flag) {
         BlockPos blockPos = feet.down();
         if (this.isValidScaffoldGoal(blockPos) && seenScaffold.add(blockPos) && this.hasValidSupport(blockPos)) {
            scaffoldGoals.add(blockPos);
         }
      }

      if (!scaffoldGoals.isEmpty()) {
         AutoBlockin.AimResult scaffoldRes = this.findBestForGoals(scaffoldGoals, reachVal, eye, SUPPORTS);
         if (scaffoldRes != null) {
            return scaffoldRes;
         }
      }

      for (BlockPos g : primaryGoals) {
         AutoBlockin.AimResult step = this.findPathAim(g, feet, 4, -6, 2, reachVal, eye);
         if (step != null) {
            return step;
         }
      }

      if (flag) {
         BlockPos blockPos2 = feet.down();
         if (this.isValidScaffoldGoal(blockPos2)) {
            return this.findPathAim(blockPos2, feet, 4, -6, 0, reachVal, eye);
         }
      }

      return null;
   }

   private boolean isValidScaffoldGoal(BlockPos pos) {
      return this.isReplaceableTarget(pos) && !this.isPlayerBlock(pos) && !this.isBlockedByEntity(pos) && !this.isNearBed(pos) && !this.isOnCooldown(pos);
   }

   private Vec3 findClosestEnemyPos(double maxDist) {
      Minecraft mc = mc();
      if (mc.theWorld != null && mc.thePlayer != null) {
         Vec3 closest = null;
         double bestDistSq = maxDist * maxDist;

         for (EntityPlayer player : mc.theWorld.playerEntities) {
            if (player != null
               && player != mc.thePlayer
               && !player.isDead
               && !(player.getHealth() <= 0.0F)
               && !player.isSpectator()
               && (ModuleManager.antiBot == null || !ModuleManager.antiBot.isEnabled() || !AntiBot.isBot(player))) {
               double dx = player.posX - mc.thePlayer.posX;
               double dy = player.posY - mc.thePlayer.posY;
               double dz = player.posZ - mc.thePlayer.posZ;
               double distSq = dx * dx + dy * dy + dz * dz;
               if (distSq < bestDistSq) {
                  bestDistSq = distSq;
                  closest = new Vec3(player.posX, player.posY, player.posZ);
               }
            }
         }

         return closest;
      } else {
         return null;
      }
   }

   private AutoBlockin.AimResult getBestRotationsToBlock(BlockPos targetCell, Vec3 eye, double reachVal, int minY) {
      float baseYaw = RotationUtils.serverRotations[0];
      float basePitch = RotationUtils.serverRotations[1];
      boolean faceUp = Math.abs(eye.yCoord - (targetCell.getY() + 1)) < Math.abs(eye.yCoord - targetCell.getY());
      boolean faceSouth = Math.abs(eye.zCoord - (targetCell.getZ() + 1)) < Math.abs(eye.zCoord - targetCell.getZ());
      boolean faceEast = Math.abs(eye.xCoord - (targetCell.getX() + 1)) < Math.abs(eye.xCoord - targetCell.getX());
      double bx = targetCell.getX();
      double by = targetCell.getY();
      double bz = targetCell.getZ();
      double jit = 0.020000000000000004;
      ArrayList<AutoBlockin.RotationCandidate> cands = new ArrayList<>((GRID_N + 1) * (GRID_N + 1) * 3 + 1);
      cands.add(new AutoBlockin.RotationCandidate(0.0, baseYaw, basePitch));

      for (int row = 0; row <= GRID_N; row++) {
         double v = clampGridCoord(row * 0.2 + jitter(jit));

         for (int col = 0; col <= GRID_N; col++) {
            double u = clampGridCoord(col * 0.2 + jitter(jit));
            float[] rY = RotationUtils.getRotationsFromEye(eye, bx + u, faceUp ? by + 1.0 - 0.05 : by + 0.05, bz + v);
            cands.add(new AutoBlockin.RotationCandidate(Math.abs(wrap(rY[0] - baseYaw)) + Math.abs(rY[1] - basePitch), rY[0], rY[1]));
            float[] rZ = RotationUtils.getRotationsFromEye(eye, bx + u, by + v, faceSouth ? bz + 1.0 - 0.05 : bz + 0.05);
            cands.add(new AutoBlockin.RotationCandidate(Math.abs(wrap(rZ[0] - baseYaw)) + Math.abs(rZ[1] - basePitch), rZ[0], rZ[1]));
            float[] rX = RotationUtils.getRotationsFromEye(eye, faceEast ? bx + 1.0 - 0.05 : bx + 0.05, by + v, bz + u);
            cands.add(new AutoBlockin.RotationCandidate(Math.abs(wrap(rX[0] - baseYaw)) + Math.abs(rX[1] - basePitch), rX[0], rX[1]));
         }
      }

      Collections.sort(cands, Comparator.comparingDouble(cx -> cx.cost));
      int byY = targetCell.getY();
      Minecraft mc = mc();

      for (AutoBlockin.RotationCandidate c : cands) {
         float[] fixed = this.fixSensitivity(c.yaw, c.pitch, baseYaw, basePitch);
         MovingObjectPosition mop = RotationUtils.rayCastBlock(reachVal, fixed[0], fixed[1]);
         if (mop != null) {
            BlockPos hitBlock = mop.getBlockPos();
            EnumFacing faceHit = mop.sideHit;
            if (hitBlock.equals(targetCell) && hitBlock.getY() >= minY && (faceHit != EnumFacing.DOWN || byY != minY)) {
               BlockPos placementPos = hitBlock.offset(faceHit);
               if (!this.isPlayerBlock(placementPos)
                  && this.isReplaceableTarget(placementPos)
                  && !this.isNearBed(placementPos)
                  && !this.isBlockedByEntity(placementPos)) {
                  int slot = this.selectSlotForPlacement(placementPos);
                  if (slot != -1) {
                     ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
                     if (keystrokesmod.utility.BlockUtils.canPlaceBlockOnSide(stack, hitBlock, faceHit)) {
                        return new AutoBlockin.AimResult(hitBlock, faceHit, fixed[0], fixed[1]);
                     }
                  }
               }
            }
         }
      }

      return null;
   }

   private AutoBlockin.AimResult findBestForGoals(List<BlockPos> goals, double reachVal, Vec3 eye, AutoBlockin.SupportOffset[] supports) {
      if (goals != null && !goals.isEmpty()) {
         Minecraft mc = mc();
         float curYaw = RotationUtils.serverRotations[0];
         float curPitch = RotationUtils.serverRotations[1];
         MovingObjectPosition now = RotationUtils.rayCastBlock(reachVal, curYaw, curPitch);
         if (now != null) {
            BlockPos support = now.getBlockPos();
            EnumFacing faceHit = now.sideHit;
            BlockPos placed = support.offset(faceHit);
            if (goals.contains(placed)
               && this.isValidSupport(support)
               && !this.isPlayerBlock(placed)
               && !this.isNearBed(placed)
               && !this.isBlockedByEntity(placed)) {
               int slot = this.selectSlotForPlacement(placed);
               if (slot != -1) {
                  ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
                  if (keystrokesmod.utility.BlockUtils.canPlaceBlockOnSide(stack, support, faceHit)) {
                     return new AutoBlockin.AimResult(support, faceHit, curYaw, RotationUtils.clampPitch(curPitch));
                  }
               }
            }
         }

         double jit = 0.020000000000000004;
         double insetTop = 0.949;
         double insetBot = 0.051000000000000004;
         ArrayList<AutoBlockin.PlacementCandidate> cands = new ArrayList<>(Math.max(16, goals.size() * supports.length * (GRID_N + 1) * (GRID_N + 1)));

         for (BlockPos g : goals) {
            int slot = this.selectSlotForPlacement(g);
            if (slot != -1) {
               ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
               if (stack != null) {
                  for (AutoBlockin.SupportOffset s : supports) {
                     BlockPos support = g.add(s.dx, s.dy, s.dz);
                     if (this.isValidSupport(support) && keystrokesmod.utility.BlockUtils.canPlaceBlockOnSide(stack, support, s.face)) {
                        double sx = support.getX();
                        double sy = support.getY();
                        double sz = support.getZ();

                        for (int row = 0; row <= GRID_N; row++) {
                           boolean ltr = (row & 1) == 0;
                           double v = clampGridCoord(row * 0.2 + jitter(jit));

                           for (int col = 0; col <= GRID_N; col++) {
                              double cu = clampGridCoord(col * 0.2 + jitter(jit));
                              double u = ltr ? cu : 1.0 - cu;
                              double px;
                              double py;
                              double pz;
                              if (s.dy != 0) {
                                 px = sx + u;
                                 pz = sz + v;
                                 py = sy + (s.dy < 0 ? insetTop : insetBot);
                              } else if (s.dz != 0) {
                                 px = sx + u;
                                 py = sy + v;
                                 pz = sz + (s.dz < 0 ? insetTop : insetBot);
                              } else {
                                 pz = sz + u;
                                 py = sy + v;
                                 px = sx + (s.dx < 0 ? insetTop : insetBot);
                              }

                              float[] rot = RotationUtils.getRotationsFromEye(eye, px, py, pz);
                              float dYaw = Math.abs(wrap(rot[0] - curYaw));
                              float dPit = Math.abs(rot[1] - curPitch);
                              double cost = dYaw + dPit + (s.face == EnumFacing.UP ? -0.25 : 0.0);
                              cands.add(new AutoBlockin.PlacementCandidate(cost, rot[0], rot[1], support, s.face, g, stack));
                           }
                        }
                     }
                  }
               }
            }
         }

         if (cands.isEmpty()) {
            return null;
         }

         Collections.sort(cands, Comparator.comparingDouble(cx -> cx.cost));

         for (AutoBlockin.PlacementCandidate c : cands) {
            float[] fixed = this.fixSensitivity(c.yaw, c.pitch, curYaw, curPitch);
            MovingObjectPosition mop = RotationUtils.rayCastBlock(reachVal, fixed[0], fixed[1]);
            if (mop != null) {
               BlockPos hitBlock = mop.getBlockPos();
               EnumFacing faceHit = mop.sideHit;
               if (hitBlock.equals(c.support) && faceHit == c.face) {
                  BlockPos placed = hitBlock.offset(faceHit);
                  if (placed.equals(c.goal)
                     && !this.isPlayerBlock(placed)
                     && !this.isNearBed(placed)
                     && !this.isBlockedByEntity(placed)
                     && keystrokesmod.utility.BlockUtils.canPlaceBlockOnSide(c.stack, hitBlock, faceHit)) {
                     return new AutoBlockin.AimResult(hitBlock, faceHit, fixed[0], fixed[1]);
                  }
               }
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private AutoBlockin.AimResult findPathAim(BlockPos blockPos, BlockPos blockPos2, int index, int index2, int index3, double amount, Vec3 vec3) {
      HashSet hashSet = new HashSet();

      for (int i = 0; i < 4; i++) {
         List path2 = this.findPath(blockPos, blockPos2, index, index2, index3, amount, vec3, hashSet);
         if (path2 == null) {
            break;
         }

         while (!path2.isEmpty()) {
            BlockPos blockPos3 = (BlockPos)path2.get(0);
            if (this.isReplaceableTarget(blockPos3)
               && !this.isPlayerBlock(blockPos3)
               && !this.isBlockedByEntity(blockPos3)
               && !this.isNearBed(blockPos3)
               && !this.isOnCooldown(blockPos3)) {
               break;
            }

            path2.remove(0);
         }

         if (path2.isEmpty()) {
            break;
         }

         AutoBlockin.AimResult bestForGoals = this.findBestForGoals(Collections.singletonList((BlockPos)path2.get(0)), amount, vec3, SUPPORTS);
         if (bestForGoals != null) {
            this.path = path2;
            this.pathOrigin = blockPos2;
            return bestForGoals;
         }

         hashSet.add((BlockPos)path2.get(0));
      }

      return null;
   }

   private List<BlockPos> findPath(BlockPos blockPos, BlockPos blockPos2, int index, int index2, int index3, double amount, Vec3 vec3, Set<BlockPos> set) {
      HashSet hashSet = new HashSet();

      for (Entry entry : this.failedCooldown.entrySet()) {
         if (entry.getValue() != null && (Integer)entry.getValue() > 0) {
            hashSet.add((BlockPos)entry.getKey());
         }
      }

      if (set != null) {
         hashSet.addAll(set);
      }

      HashSet hashSet2 = new HashSet();
      HashSet<BlockPos> hashSet3 = new HashSet<>();

      for (int i = -index; i <= index; i++) {
         for (int j = -index; j <= index; j++) {
            for (int k = index2 - 1; k <= index3 + 1; k++) {
               BlockPos blockPos3 = blockPos2.add(i, k, j);
               if (!this.isPlayerBlock(blockPos3)) {
                  if (this.isValidSupport(blockPos3)) {
                     hashSet2.add(blockPos3);
                  } else if (k >= index2
                     && k <= index3
                     && this.isReplaceableTarget(blockPos3)
                     && !hashSet.contains(blockPos3)
                     && !this.isNearBed(blockPos3)
                     && !this.isBlockedByEntity(blockPos3)) {
                     hashSet3.add(blockPos3);
                  }
               }
            }
         }
      }

      if (hashSet3.isEmpty()) {
         return null;
      }

      double amount2 = amount * amount;
      Minecraft minecraft = mc();
      ArrayList<BlockPos> arrayList = new ArrayList<>();

      for (BlockPos blockPos4 : hashSet3) {
         if (Math.max(Math.abs(blockPos4.getX() - blockPos2.getX()), Math.abs(blockPos4.getZ() - blockPos2.getZ())) <= 4) {
            int index4 = this.selectSlotForPlacement(blockPos4);
            if (index4 != -1) {
               ItemStack stackInSlot = minecraft.thePlayer.inventory.getStackInSlot(index4);
               if (stackInSlot != null) {
                  for (AutoBlockin.SupportOffset supportOffset : SUPPORTS) {
                     BlockPos blockPos5 = blockPos4.add(supportOffset.dx, supportOffset.dy, supportOffset.dz);
                     if (hashSet2.contains(blockPos5)
                        && !(keystrokesmod.utility.BlockUtils.dist2PointAABB(vec3, blockPos5) > amount2)
                        && keystrokesmod.utility.BlockUtils.canPlaceBlockOnSide(stackInSlot, blockPos5, supportOffset.face)) {
                        arrayList.add(blockPos4);
                        break;
                     }
                  }
               }
            }
         }
      }

      if (arrayList.isEmpty()) {
         return null;
      }

      HashSet hashSet4 = new HashSet();

      for (EnumFacing enumFacing : EnumFacing.VALUES) {
         BlockPos opposite = blockPos.offset(enumFacing.getOpposite());
         if (hashSet3.contains(opposite) && !hashSet.contains(opposite)) {
            hashSet4.add(opposite);
         }
      }

      if (hashSet4.isEmpty()) {
         return null;
      }

      int index5 = hashSet3.size();
      int index6 = Math.min(8000, Math.max(500, index5 * 2));
      PriorityQueue<AutoBlockin.Node> priorityQueue = new PriorityQueue<>(Comparator.comparingInt(n -> n.score));
      HashMap hashMap = new HashMap(index5);
      HashMap hashMap2 = new HashMap(index5);

      for (BlockPos blockPos6 : arrayList) {
         int index7 = BlockUtils.nearestDistance(blockPos6, hashSet4);
         hashMap.put(blockPos6, 0);
         priorityQueue.add(new AutoBlockin.Node(blockPos6, index7, 0));
         hashMap2.put(blockPos6, null);
      }

      HashSet hashSet5 = new HashSet();
      int index8 = 0;
      BlockPos blockPos7 = null;

      while (!priorityQueue.isEmpty()) {
         AutoBlockin.Node node = (AutoBlockin.Node)priorityQueue.poll();
         BlockPos pos2 = node.pos;
         if (!hashSet5.contains(pos2)) {
            hashSet5.add(pos2);
            if (hashSet4.contains(pos2)) {
               blockPos7 = pos2;
               break;
            }

            if (++index8 > index6) {
               break;
            }

            int index9 = (Integer)hashMap.get(pos2);

            for (EnumFacing enumFacing2 : EnumFacing.VALUES) {
               BlockPos blockPos8 = pos2.offset(enumFacing2);
               if (hashSet3.contains(blockPos8) && !hashSet5.contains(blockPos8)) {
                  int index10 = 1 + (pos2.getY() != blockPos8.getY() ? 1 : 0);
                  int index11 = index9 + index10;
                  Integer integer = (Integer)hashMap.get(blockPos8);
                  if (integer == null || index11 < integer) {
                     hashMap.put(blockPos8, index11);
                     hashMap2.put(blockPos8, pos2);
                     int index12 = BlockUtils.nearestDistance(blockPos8, hashSet4);
                     priorityQueue.add(new AutoBlockin.Node(blockPos8, index11 + index12, index11));
                  }
               }
            }
         }
      }

      if (blockPos7 == null) {
         return null;
      }

      ArrayList<BlockPos> arrayList2 = new ArrayList<>();

      for (BlockPos blockPos9 = blockPos7; blockPos9 != null; blockPos9 = (BlockPos)hashMap2.get(blockPos9)) {
         arrayList2.add(blockPos9);
      }

      Collections.reverse(arrayList2);
      ArrayList arrayList3 = new ArrayList();

      for (BlockPos blockPos10 : arrayList2) {
         if (!BlockUtils.isSupport(keystrokesmod.utility.BlockUtils.getBlock(blockPos10))
            && this.isReplaceableTarget(blockPos10)
            && !this.isPlayerBlock(blockPos10)
            && !this.isNearBed(blockPos10)
            && !this.isBlockedByEntity(blockPos10)) {
            arrayList3.add(blockPos10);
         }
      }

      return arrayList3;
   }

   private float[] fixSensitivity(float yaw, float pitch, float prevYaw, float prevPitch) {
      float unwrapped = RotationHelper.unwrapYaw(yaw, prevYaw);
      return keystrokesmod.utility.blockin.AutoBlockinSupport.RotationUtils.fixSensitivity(unwrapped, pitch, prevYaw, prevPitch);
   }

   private float[] getRotationsSmoothed(float baseYaw, float basePitch, float targetYaw, float targetPitch) {
      float dYaw = wrap(targetYaw - baseYaw);
      float dPit = targetPitch - basePitch;
      float spd = (float)this.speed.getInput();
      if (spd >= 100.0F) {
         return new float[]{baseYaw + dYaw, RotationUtils.clampPitch(targetPitch)};
      }

      float randPct = (float)this.randomization.getInput();
      float rangeVal = randPct / 100.0F * 0.4F;
      float multYaw = rangeVal <= 0.001F ? 1.0F : 1.0F - rangeVal / 2.0F + (float)(Math.random() * rangeVal);
      float multPit = rangeVal <= 0.001F ? 1.0F : 1.0F - rangeVal / 2.0F + (float)(Math.random() * rangeVal);
      float outYaw;
      if (Math.abs(dYaw) <= 0.05F) {
         outYaw = baseYaw + dYaw;
      } else {
         float stepYaw = dYaw * (spd / 100.0F);
         if (Math.abs(stepYaw) < 0.5F) {
            stepYaw = Math.copySign(Math.min(0.5F, Math.abs(dYaw)), dYaw);
         }

         stepYaw *= multYaw;
         if (Math.abs(stepYaw) > Math.abs(dYaw)) {
            stepYaw = dYaw;
         }

         outYaw = baseYaw + stepYaw;
      }

      float outPitch;
      if (Math.abs(dPit) <= 0.05F) {
         outPitch = RotationUtils.clampPitch(targetPitch);
      } else {
         float stepPit = dPit * (spd / 100.0F);
         if (Math.abs(stepPit) < 0.5F) {
            stepPit = Math.copySign(Math.min(0.5F, Math.abs(dPit)), dPit);
         }

         stepPit *= multPit;
         if (Math.abs(stepPit) > Math.abs(dPit)) {
            stepPit = dPit;
         }

         outPitch = RotationUtils.clampPitch(basePitch + stepPit);
      }

      return new float[]{outYaw, outPitch};
   }

   private void updateEnclosureCounts(Minecraft mc) {
      if (mc.thePlayer != null && mc.theWorld != null) {
         this.fillCount = 0.0F;
         this.fillTargetCount = 0.0F;
         BlockPos feet = this.playerFeet();
         BlockPos dir = this.playerRoof(feet);
         this.countProgressPosition(dir);

         for (EnumFacing enumFacing : HORIZONTALS) {
            for (int i = feet.getY(); i < dir.getY(); i++) {
               this.countProgressPosition(new BlockPos(feet.getX() + enumFacing.getFrontOffsetX(), i, feet.getZ() + enumFacing.getFrontOffsetZ()));
            }
         }

         float ratio = this.fillTargetCount <= 0.0F ? 0.0F : clamp01(this.fillCount / this.fillTargetCount);
         percentText = Math.round(ratio * 100.0F) + "%";
         if (this.fillCount != this.lastFillCount || this.fillTargetCount != this.lastFillTargetCount) {
            this.animStartProgress = this.circleProgress;
            this.animTargetProgress = ratio;
            this.animStartTime = System.currentTimeMillis();
            this.lastFillCount = this.fillCount;
            this.lastFillTargetCount = this.fillTargetCount;
         }
      }
   }

   private void countProgressPosition(BlockPos pos) {
      if (!this.isNearBed(pos)) {
         this.fillTargetCount++;
         if (!this.isReplaceableTarget(pos)) {
            this.fillCount++;
         }
      }
   }

   private int updateProgressAlpha(boolean shouldShow) {
      if (shouldShow) {
         if (this.progressFadeTimer != null) {
            this.progressFadeTimer = null;
            this.progressFadeInTimer = new Timer(150.0F);
            this.progressFadeInTimer.start();
         } else if (this.progressFadeInTimer == null && this.previousProgressAlpha < 255.0F) {
            this.progressFadeInTimer = new Timer(150.0F);
            this.progressFadeInTimer.start();
         }

         float alpha;
         if (this.progressFadeInTimer != null) {
            alpha = this.progressFadeInTimer.getValueFloat(10.0F, 255.0F, 1);
            if (alpha >= 255.0F) {
               alpha = 255.0F;
               this.progressFadeInTimer = null;
            }
         } else {
            alpha = 255.0F;
         }

         this.previousProgressAlpha = alpha;
         return (int)alpha;
      } else {
         if (this.previousProgressAlpha <= 10.0F) {
            this.resetProgressFade();
            return 0;
         }

         if (this.progressFadeTimer == null) {
            this.progressFadeTimer = new Timer(150.0F);
            this.progressFadeTimer.start();
            this.progressFadeInTimer = null;
         }

         float alpha = 255.0F - this.progressFadeTimer.getValueInt(0, 255, 1);
         if (alpha <= 10.0F) {
            this.resetProgressFade();
            return 0;
         } else {
            this.previousProgressAlpha = alpha;
            return (int)alpha;
         }
      }
   }

   private void renderCircleProgress(float ratio, int alpha) {
      ScaledResolution resolution = new ScaledResolution(mc());
      float centerX = resolution.getScaledWidth() / 2.0F + 0.5F;
      float centerY = resolution.getScaledHeight() / 2.0F + 0.5F;
      float radius = 10.0F;
      float thickness = 3.0F;
      float alphaFloat = alpha / 255.0F;
      RenderUtils.draw2DCircle(centerX, centerY, radius, 100, thickness, 0.0F, 0.0F, 0.0F, alphaFloat * 0.5F);
      if (ratio >= 0.999F) {
         RenderUtils.draw2DCircle(centerX, centerY, radius, 100, thickness, 0.0F, 1.0F, 0.0F, alphaFloat);
      } else if (!(ratio <= 0.001F)) {
         int red = (int)((1.0F - ratio) * 255.0F + 0.5F);
         int green = (int)(ratio * 255.0F + 0.5F);
         int color = (alpha & 0xFF) << 24 | (red & 0xFF) << 16 | (green & 0xFF) << 8;
         float startAngle = 90.0F;
         float endAngle = startAngle + ratio * 360.0F + 0.5F;
         RenderUtils.draw2DCircleArc(centerX, centerY, radius, startAngle, endAngle, thickness, color);
      }
   }

   private void renderPercentage(float ratio, int alpha) {
      Minecraft mc = mc();
      ScaledResolution resolution = new ScaledResolution(mc);
      String text = Math.round(ratio * 100.0F) + "%";
      float x = resolution.getScaledWidth() / 2.0F - mc.fontRendererObj.getStringWidth(text) / 2.0F;
      float y = resolution.getScaledHeight() / 2.0F + 12.0F;
      int color = Utils.mergeAlpha(ratio >= 0.999F ? 65280 : 16777215, alpha);
      GL11.glPushMatrix();
      GlStateManager.enableBlend();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      mc.fontRendererObj.drawStringWithShadow(text, x, y, color);
      GlStateManager.disableBlend();
      GL11.glPopMatrix();
   }

   private void resetProgressFade() {
      this.progressFadeTimer = null;
      this.progressFadeInTimer = null;
      this.previousProgressAlpha = 0.0F;
   }

   private void resetProgressState() {
      this.fillCount = 0.0F;
      this.fillTargetCount = 0.0F;
      this.lastFillCount = -1.0F;
      this.lastFillTargetCount = -1.0F;
      this.circleProgress = 0.0F;
      this.animStartProgress = 0.0F;
      this.animTargetProgress = 0.0F;
      this.animStartTime = 0L;
      this.resetProgressFade();
   }

   private static float wrap(float f) {
      f %= 360.0F;
      if (f >= 180.0F) {
         f -= 360.0F;
      }

      if (f < -180.0F) {
         f += 360.0F;
      }

      return f;
   }

   private static float clamp01(float f) {
      return f < 0.0F ? 0.0F : Math.min(f, 1.0F);
   }

   private static double clampGridCoord(double v) {
      double max = 0.95;
      return v < 0.05 ? 0.05 : Math.min(v, max);
   }

   private static float lerp(float start, float end, float t) {
      return start + (end - start) * t;
   }

   private static float quadInOutEasing(float t) {
      return t < 0.5F ? 2.0F * t * t : -1.0F + (4.0F - 2.0F * t) * t;
   }

   private static double sq(double v) {
      return v * v;
   }

   private static double jitter(double range) {
      return range > 0.0 ? (Math.random() * 2.0 - 1.0) * range : 0.0;
   }

   private static final class AimResult {
      final BlockPos supportBlock;
      final EnumFacing face;
      final float yaw;
      final float pitch;

      AimResult(BlockPos supportBlock, EnumFacing face, float yaw, float pitch) {
         this.supportBlock = supportBlock;
         this.face = face;
         this.yaw = yaw;
         this.pitch = pitch;
      }
   }

   private static final class BlockCandidate {
      final double dist;
      final BlockPos pos;

      BlockCandidate(double dist, BlockPos pos) {
         this.dist = dist;
         this.pos = pos;
      }
   }

   private static final class Node {
      final BlockPos pos;
      final int score;
      final int cost;

      Node(BlockPos pos, int score, int cost) {
         this.pos = pos;
         this.score = score;
         this.cost = cost;
      }
   }

   private static final class PlacementCandidate {
      final double cost;
      final float yaw;
      final float pitch;
      final BlockPos support;
      final BlockPos goal;
      final EnumFacing face;
      final ItemStack stack;

      PlacementCandidate(double cost, float yaw, float pitch, BlockPos support, EnumFacing face, BlockPos goal, ItemStack stack) {
         this.cost = cost;
         this.yaw = yaw;
         this.pitch = pitch;
         this.support = support;
         this.face = face;
         this.goal = goal;
         this.stack = stack;
      }
   }

   private static final class RotationCandidate {
      final double cost;
      final float yaw;
      final float pitch;

      RotationCandidate(double cost, float yaw, float pitch) {
         this.cost = cost;
         this.yaw = yaw;
         this.pitch = pitch;
      }
   }

   private static final class SupportOffset {
      final int dx;
      final int dy;
      final int dz;
      final EnumFacing face;

      SupportOffset(int dx, int dy, int dz, EnumFacing face) {
         this.dx = dx;
         this.dy = dy;
         this.dz = dz;
         this.face = face;
      }
   }
}
