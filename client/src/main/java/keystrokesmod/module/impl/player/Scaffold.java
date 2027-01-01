package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.GuiOpenEvent;
import io.github.raveninjection.client.event.game.MouseEvent;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import io.github.raveninjection.client.event.game.WorldEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map.Entry;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.event.DispatchPacketEvent;
import keystrokesmod.event.PostPlayerInputEvent;
import keystrokesmod.event.PreEntityVelocityEvent;
import keystrokesmod.event.PreExplosionPacketEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.RightClickMouseEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.mixin.impl.accessor.IAccessorHeldItemChange;
import keystrokesmod.mixin.impl.accessor.IAccessorPlayerControllerMP;
import keystrokesmod.mixin.interfaces.IMixinItemRenderer;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.movement.Speed;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.scaffold.ScaffoldSupport;
import keystrokesmod.utility.scaffold.ScaffoldSupport.BlockUtils;
import keystrokesmod.utility.scaffold.ScaffoldSupport.FakeRotation;
import keystrokesmod.utility.scaffold.ScaffoldSupport.ItemUtils;
import keystrokesmod.utility.scaffold.ScaffoldSupport.MoveUtils;
import keystrokesmod.utility.scaffold.ScaffoldSupport.PlayerUtils;
import keystrokesmod.utility.scaffold.ScaffoldSupport.RotationUtils;
import keystrokesmod.utility.scaffold.ScaffoldSupport.WorldUtils;
import keystrokesmod.utility.scaffold.ScaffoldSupport.RotationUtils.Precision;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.client.C0DPacketCloseWindow;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraft.potion.Potion;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.BlockPos.MutableBlockPos;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import net.minecraft.world.World;
import org.lwjgl.input.Mouse;

public class Scaffold extends Module {
   public final SliderSetting mode;
   final RiseTellyScaffold riseTelly;
   final SnapScaffold snap;
   private final FireballBoost fireballBoost;
   private final List<Setting> ravenSettings;
   private int activeMode;
   private volatile int heldBlockSlot = -1;
   private int heldBlockCount;
   private EntityPlayerSP heldSlotPlayer;
   private World heldSlotWorld;
   public static Scaffold instance;
   public static SliderSetting motion;
   public static SliderSetting rotationSetting;
   public static SliderSetting fakeRotationSetting;
   public static SliderSetting fastScaffoldSetting;
   public static SliderSetting fastScaffoldRmbSetting;
   public static SliderSetting fastScaffoldMotion;
   public static SliderSetting multiPlaceSetting;
   public static SliderSetting precisionSetting;
   public static SliderSetting sneakEvery;
   public static SliderSetting sneakDelay;
   public static SliderSetting speedBoost;
   private static ButtonSetting spoofItem;
   public static ButtonSetting autoSwap;
   public static ButtonSetting avoidDoubleSneaking;
   public static ButtonSetting cancelKnockback;
   public static ButtonSetting highlightBlocks;
   public static ButtonSetting jumpFacingForward;
   public static ButtonSetting keepYWithSpeed;
   public static ButtonSetting legitMotion;
   public static ButtonSetting safeWalk;
   public static ButtonSetting showBlockCount;
   public static ButtonSetting silentSwing;
   public static ButtonSetting slowOnEnable;
   public static ButtonSetting slowSpeedPotion;
   public static ButtonSetting tower;
   private static boolean speedKeptY;
   public static Scaffold.Rotation rotation = Scaffold.Rotation.Strict;
   public static FakeRotation fakeRotation = FakeRotation.None;
   public static Scaffold.FastScaffold fastScaffold = Scaffold.FastScaffold.Disabled;
   private static Scaffold.FastScaffold lastFastScaffold = Scaffold.FastScaffold.Disabled;
   public static Scaffold.MultiPlace multiPlace = Scaffold.MultiPlace.Disabled;
   public static Precision precision = Precision.High;
   public static boolean active;
   public static boolean disablingModule;
   private static boolean fastEnabled;
   private static boolean rightHeld;
   public static int keptY = -1;
   private static int searchMode;
   public static int legitTicks;
   public static int delay;
   public static int enableTick;
   public static int jumpState;
   public static int startTick;
   private static int jumpTick;
   private static int airBelowTicks;
   private static int placedCount;
   public static int pausedTicks;
   private static boolean sneakQueued;
   private static boolean sneakHolding;
   private static long sneakUntil;
   private static boolean allowDoubleSneakClick = true;
   private static boolean cornerHitSeen;
   private static long lastCornerHitMs;
   private static long doubleSneakBlockStartMs;
   private static boolean smoothSnap;
   private static BlockPos lastPlaced;
   private static float aimYaw;
   private static float aimPitch = 100.0F;
   private static float smoothLimit;
   private static float legitYaw;
   private static float restPitch;
   private static double yawOffset;
   private static long placedAt;
   public static long startedAt;
   public static float startPitch;
   private static long stoppedAt;
   private static long smoothAt;
   private static final HashMap<BlockPos, Long> placed = new HashMap<>();
   public static String countText;
   private static int originalSlot = -1;
   private static boolean hasSwapped;
   private static boolean sentCloseWindow;
   private static boolean sentUseOrDig;
   private static float lastPlayerYaw;
   private static Float smoothYaw;
   private static EntityPlayerSP sessionPlayer;
   private float posX = Float.NaN;
   private float posY = Float.NaN;
   private float relativePosX = Float.NaN;
   private float relativePosY = Float.NaN;
   private static final EnumFacing[] SIDES = new EnumFacing[]{EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.NORTH, EnumFacing.WEST};
   private static final MutableBlockPos SCRATCH = new MutableBlockPos();

   public Scaffold() {
      super("Scaffold", category.player);
      instance = this;
      this.liteModule = true;
      this.closetModule = true;
      this.alwaysOn = true;
      this.registerSetting(this.mode = new SliderSetting("Mode", 0, new String[]{"Raven", "Rise Telly", "Snap"}));
      this.registerSetting(motion = new SliderSetting("Motion", "x", 1.0, 0.5, 1.2, 0.01));
      this.registerSetting(
         rotationSetting = new SliderSetting("Rotation", 1, new String[]{"None", "Strict", "Smooth", "Simple", "Lazy", "Offset", "Perfect Brute"})
      );
      this.registerSetting(fakeRotationSetting = new SliderSetting("Rotation (fake)", 0, new String[]{"None", "Smooth", "Forward", "Spin"}));
      this.registerSetting(
         fastScaffoldSetting = new SliderSetting(
            "Fast scaffold",
            0,
            new String[]{
               "Disabled", "Vanilla", "Constant A", "Constant B", "Float A", "Float B", "Jump A", "Jump B", "Jump C", "Jump D", "Keep-Y A", "Keep-Y B", "Side"
            }
         )
      );
      this.registerSetting(
         fastScaffoldRmbSetting = new SliderSetting(
            "Fast scaffold RMB",
            0,
            new String[]{
               "Disabled", "Vanilla", "Constant A", "Constant B", "Float A", "Float B", "Jump A", "Jump B", "Jump C", "Jump D", "Keep-Y A", "Keep-Y B", "Side"
            }
         )
      );
      this.registerSetting(fastScaffoldMotion = new SliderSetting("Fast scaffold motion", "x", 1.0, 0.5, 1.2, 0.01));
      this.registerSetting(multiPlaceSetting = new SliderSetting("Multi-place", 0, new String[]{"Disabled", "1 extra", "2 extra"}));
      this.registerSetting(precisionSetting = new SliderSetting("Precision", 2, new String[]{"Low", "Medium", "High", "Very high"}));
      this.registerSetting(sneakEvery = new SliderSetting("Sneak every", " blocks", 0.0, 0.0, 20.0, 1.0));
      this.registerSetting(sneakDelay = new SliderSetting("Sneak delay", "ms", 100.0, 0.0, 1000.0, 10.0));
      this.registerSetting(speedBoost = new SliderSetting("Speed boost", "", 1.3, 0.0, 2.0, 0.05));
      rotationSetting.setMinString("§cNone");
      fakeRotationSetting.setMinString("§cNone");
      fastScaffoldSetting.setMinString("§cDisabled");
      fastScaffoldRmbSetting.setMinString("§cDisabled");
      multiPlaceSetting.setMinString("§cDisabled");
      sneakEvery.setMinString("§cDisabled");
      this.registerSetting(autoSwap = new ButtonSetting("Auto swap", false));
      this.registerSetting(avoidDoubleSneaking = new ButtonSetting("Avoid double-sneaking", false));
      this.registerSetting(cancelKnockback = new ButtonSetting("Cancel knockback", false));
      this.registerSetting(highlightBlocks = new ButtonSetting("Highlight blocks", true));
      this.registerSetting(jumpFacingForward = new ButtonSetting("Jump facing forward", true));
      this.registerSetting(keepYWithSpeed = new ButtonSetting("Keep Y with speed", false));
      this.registerSetting(legitMotion = new ButtonSetting("Legit motion", true));
      this.registerSetting(safeWalk = new ButtonSetting("SafeWalk", false));
      this.registerSetting(showBlockCount = new ButtonSetting("Show block count", true));
      this.registerSetting(silentSwing = new ButtonSetting("Silent swing", false));
      this.registerSetting(slowOnEnable = new ButtonSetting("Slow on enable", false));
      this.registerSetting(slowSpeedPotion = new ButtonSetting("Slow speed potion", false));
      this.registerSetting(tower = new ButtonSetting("Tower", false));
      this.registerSetting(spoofItem = new ButtonSetting("Spoof item", false));
      this.registerSetting(new ButtonSetting("Edit position", () -> mc.displayGuiScreen(new Scaffold.EditScreen())));
      this.ravenSettings = new ArrayList<>(this.getSettings().subList(1, this.getSettings().size()));
      this.riseTelly = new RiseTellyScaffold(this);
      this.fireballBoost = new FireballBoost(this, this.riseTelly);
      this.snap = new SnapScaffold(this);
      this.guiUpdate();
      NativeEvents.EVENT_BUS.register(this);
   }

   @SubscribeEvent
   public void onMouse(MouseEvent e) {
      if (e.buttonstate && e.button >= 0 && this.isEnabled() && active && mc.currentScreen == null) {
         int keyCode = e.button - 100;
         if (keyCode == mc.gameSettings.keyBindAttack.getKeyCode() || keyCode == mc.gameSettings.keyBindUseItem.getKeyCode()) {
            e.setCanceled(true);
         }
      }
   }

   @Override
   public void onEnable() {
      clearState();
      this.activeMode = (int)this.mode.getInput();
      this.syncHeldBlock();
      if (this.activeMode == 1) {
         this.riseTelly.enable();
      } else if (this.activeMode == 2) {
         this.snap.enable();
      } else {
         this.enableRaven();
      }
   }

   private void enableRaven() {
      if (Utils.nullCheck()) {
         sessionPlayer = mc.thePlayer;
         this.guiUpdate();
         placed.clear();
         sentCloseWindow = false;
         sentUseOrDig = false;
         lastPlayerYaw = mc.thePlayer.rotationYaw;
         if (autoSwap.isToggled()) {
            rememberSlot();
         }

         restPitch = randomFloat(84.5F, 87.5F);
         yawOffset = RotationUtils.randomOffset();
         if (!mc.thePlayer.onGround) {
            delay = 3;
         } else if (PlayerUtils.potionLevel(Potion.jump) <= 3 && PlayerUtils.nearEdge(0.2) && countBlocks() > 0) {
            jumpState = 2;
            jumpTick = mc.thePlayer.ticksExisted;
            delay = 4;
         }
      }
   }

   @Override
   public void onDisable() {
      this.releaseHeldBlock(true);
      if (this.activeMode == 1) {
         this.riseTelly.disable();
         clearState();
      } else if (this.activeMode == 2) {
         this.snap.disable();
         clearState();
      } else {
         this.disableRaven();
      }
   }

   private void disableRaven() {
      if (!Utils.nullCheck()) {
         clearState();
      } else {
         disablingModule = true;
         stop();
         legitTicks = 0;
         delay = 0;
         airBelowTicks = 0;
         pausedTicks = 0;
         placedCount = 0;
         placedAt = 0L;
         double d = MoveUtils.speed();
         if (d > 0.34) {
            multiplyMotion((0.29 + 0.02 * Math.random()) / d, false);
         }

         disablingModule = false;
         restoreSlot();
         Tower.reset();
      }
   }

   @Override
   public void guiUpdate() {
      boolean rise = this.mode.getInput() == 1.0;
      boolean input = this.mode.getInput() == 2.0;
      boolean raven = !rise && !input;

      for (Setting setting : this.ravenSettings) {
         setting.setVisible(raven, this);
      }

      sneakDelay.setVisible(raven && sneakEvery.getInput() > sneakEvery.getMin(), this);
      avoidDoubleSneaking.setVisible(raven && sneakEvery.getInput() > sneakEvery.getMin(), this);
      this.riseTelly.visible(rise);
      this.snap.visible(input);
      keepYWithSpeed.setVisible(raven, this);
      autoSwap.setVisible(false, this);
      spoofItem.setVisible(false, this);
      if (raven) {
         rotation = Scaffold.Rotation.values()[(int)rotationSetting.getInput()];
         fakeRotation = FakeRotation.values()[(int)fakeRotationSetting.getInput()];
         fastScaffold = Scaffold.FastScaffold.values()[(int)(rightHeld ? fastScaffoldRmbSetting.getInput() : fastScaffoldSetting.getInput())];
         multiPlace = Scaffold.MultiPlace.values()[(int)multiPlaceSetting.getInput()];
         precision = Precision.values()[(int)precisionSetting.getInput()];
         Tower.setFromScaffold(tower);
      }
   }

   @Override
   public void onSlide(SliderSetting sliderSetting) {
      if (sliderSetting == sneakEvery) {
         this.guiUpdate();
      }
   }

   @Override
   public String getInfo() {
      if (this.mode.getInput() == 1.0) {
         return "Rise Telly";
      } else if (this.mode.getInput() == 2.0) {
         return "Snap";
      } else if (fastScaffold == Scaffold.FastScaffold.Disabled) {
         return rotationSetting.getSelectedOption();
      } else if (fastScaffold.jump) {
         return "Jump";
      } else if (fastScaffold.keepY) {
         return "Keep-Y";
      } else if (fastScaffold == Scaffold.FastScaffold.Constant_A || fastScaffold == Scaffold.FastScaffold.Constant_B) {
         return "Constant";
      } else {
         return fastScaffold != Scaffold.FastScaffold.Float_A && fastScaffold != Scaffold.FastScaffold.Float_B
            ? fastScaffold.name().replace("_", " ")
            : "Float";
      }
   }

   private static void updateCount() {
      int n = countBlocks();
      String color = null;
      if (n <= 5) {
         color = "§c";
      } else if (n <= 15) {
         color = "§6";
      } else if (n <= 25) {
         color = "§e";
      }

      countText = color == null ? n + " blocks" : color + n + "§f blocks";
   }

   public static void renderPlaced() {
      if (!placed.isEmpty()) {
         long l = System.currentTimeMillis();
         Iterator<Entry<BlockPos, Long>> iterator = placed.entrySet().iterator();

         while (iterator.hasNext()) {
            Entry<BlockPos, Long> entry = iterator.next();
            long l2 = l - Math.abs(entry.getValue());
            float f = (float)l2 / 500.0F;
            if (f >= 1.0F) {
               iterator.remove();
            } else if (highlightBlocks.isToggled()) {
               float f2 = 255.0F - Math.min(f * 255.0F, 255.0F);
               RenderUtils.renderBlock(entry.getKey(), Utils.mergeAlpha(Theme.getGradient(Theme.DEFAULT_THEME_INDEX, 0.0), (int)f2), true, false);
            }
         }
      }
   }

   private static BlockPos place(BlockPos last, ItemStack itemStack) {
      itemStack = mc.thePlayer.inventory.getStackInSlot(serverSlot(mc.thePlayer.inventory.currentItem));
      if (!ItemUtils.isScaffoldBlock(itemStack)) {
         return null;
      }

      BlockPos target = search(last);
      if (target == null) {
         return null;
      }

      EnumFacing facing = faceFor(target, null);
      if (facing == null) {
         return null;
      }

      BlockPos against = target.offset(facing.getOpposite());
      if (airBelowTicks > 0) {
         float yaw = aimYaw;
         float pitch = aimPitch;
         MovingObjectPosition hit = aim(against, facing, -170.0F, keystrokesmod.utility.RotationUtils.serverRotations[0]);
         if (hit == null) {
            return last == null ? null : place(null, itemStack);
         }

         switch (rotation) {
            case Simple:
               float f3 = PlayerUtils.movementAngle();
               if (Math.abs(f3 - aimYaw) < 100.0F) {
                  float f4 = aimYaw - f3;
                  f4 = (f4 + 540.0F) % 360.0F - 180.0F;
                  float f6 = 0.0F;
                  if (Math.abs(f4) >= 10.0F) {
                     f6 = Math.max(-10.0F, Math.min(f4, 10.0F));
                  }

                  aimYaw = f3 + f6;
                  if (mc.thePlayer.onGround) {
                     aimPitch = 82.5F;
                  }
               }
               break;
            case Lazy:
               if (pitch != 100.0F && PlayerUtils.rayTraceBlock(against, null, mc.playerController.getBlockReachDistance(), yaw, pitch) != null) {
                  aimYaw = yaw;
                  aimPitch = pitch;
               }
         }

         Vec3 vec3 = hit.hitVec;
         if (mc.playerController.onPlayerRightClick(mc.thePlayer, mc.theWorld, itemStack, against, facing, vec3)) {
            PlayerUtils.swing(silentSwing.isToggled(), true);
            if (searchMode == 1 || searchMode == 2 && fastScaffold.keepY) {
               fastScaffold.ticks = mc.thePlayer.ticksExisted;
            }

            lastPlaced = target;
            placedAt = System.currentTimeMillis();
            placed.put(target, placedAt);
            airBelowTicks = 0;
            return target;
         }
      } else if (PlayerUtils.isMoving() && Math.random() > 0.8) {
         PlayerUtils.syncCurrentPlayItem();
         mc.thePlayer.sendQueue.addToSendQueue(new C08PacketPlayerBlockPlacement(itemStack));
      }

      return null;
   }

   private static BlockPos search(BlockPos last) {
      ArrayList<Vec3> list = new ArrayList<>();
      searchMode = 0;
      if (keepYWithSpeed.isToggled() && speedActive()) {
         if (mc.thePlayer.onGround) {
            keptY = MathHelper.floor_double(mc.thePlayer.posY) - 1;
            speedKeptY = true;
         }

         if (speedKeptY) {
            searchMode = 2;
            return candidates(list, searchMode, keptY) ? firstPlaceable(list, last) : null;
         }
      } else if (speedKeptY) {
         speedKeptY = false;
         keptY = -1;
      }

      if (keptY != -1 && fastScaffold.canFastScaffold()) {
         int decimals = PlayerUtils.posYDecimals();
         if (fastScaffold == Scaffold.FastScaffold.Jump_A) {
            if (decimals != 1661 && (decimals != 2492 || !(mc.thePlayer.motionY > 0.0))) {
               searchMode = 2;
            } else {
               searchMode = 1;
            }
         } else if (fastScaffold == Scaffold.FastScaffold.Jump_B
            || fastScaffold == Scaffold.FastScaffold.Jump_C
            || fastScaffold == Scaffold.FastScaffold.Jump_D) {
            if (mc.thePlayer.ticksExisted - fastScaffold.ticks > 4 && mc.thePlayer.posY - keptY < fastScaffold.height && mc.thePlayer.motionY < -0.1) {
               searchMode = 1;
               if (fastScaffold.ticks == 0) {
                  multiplyMotion(0.4, false);
               }
            } else {
               searchMode = 2;
            }
         } else if (fastScaffold.keepY) {
            searchMode = 2;
         } else if (fastScaffold == Scaffold.FastScaffold.Float_A) {
            if (mc.thePlayer.onGround && mc.thePlayer.ticksExisted - enableTick > 0) {
               keptY = -1;
            } else {
               searchMode = 2;
            }
         }
      }

      return candidates(list, searchMode, keptY) ? firstPlaceable(list, last) : null;
   }

   private static boolean candidates(List<Vec3> list, int mode, int y) {
      for (int i = -5; i <= 5; i++) {
         for (int j = -5; j <= 5; j++) {
            for (int k = -3; k <= -1; k++) {
               int n4 = MathHelper.floor_double(mc.thePlayer.posY) + k;
               if (mode <= 0 || n4 == y) {
                  double d2 = mc.thePlayer.posX + i;
                  double d = mc.thePlayer.posZ + j;
                  SCRATCH.set(MathHelper.floor_double(d2), n4, MathHelper.floor_double(d));
                  if (!BlockUtils.isReplaceable(SCRATCH)) {
                     for (int n3 = -1; n3 <= 1; n3 += 2) {
                        switch (mode) {
                           case 0:
                              list.add(new Vec3(d2 + n3, n4, d));
                              list.add(new Vec3(d2, n4, d + n3));
                           case 1:
                              list.add(new Vec3(d2, n4 + n3, d));
                              break;
                           case 2:
                              list.add(new Vec3(d2 + n3, n4, d));
                              list.add(new Vec3(d2, n4, d + n3));
                        }
                     }
                  }
               }
            }
         }
      }

      if (list.isEmpty()) {
         return false;
      }

      HashSet<Long> seen = new HashSet<>(list.size() * 2);
      ArrayList<Vec3> unique = new ArrayList<>(list.size());

      for (Vec3 vec3 : list) {
         long l = Double.doubleToLongBits(vec3.xCoord) ^ Double.doubleToLongBits(vec3.yCoord) * 31L ^ Double.doubleToLongBits(vec3.zCoord) * 31L * 31L;
         if (seen.add(l)) {
            unique.add(vec3);
         }
      }

      list.clear();
      list.addAll(unique);
      double x = mc.thePlayer.posX;
      double y2 = mc.thePlayer.posY - 1.0;
      double z = mc.thePlayer.posZ;
      if (!mc.thePlayer.onGround && !PlayerUtils.jumpKeyDown() && !fastScaffold.canFastScaffold()) {
         y2--;
      }

      double fy = y2;
      Comparator<Vec3> comparator = Comparator.comparingDouble(p -> WorldUtils.distanceSq(x, fy, z, p));
      if (mc.thePlayer.ticksExisted - startTick <= 3) {
         double yaw = mc.thePlayer.rotationYaw * (float) (Math.PI / 180.0);
         double dirX = -Math.sin(yaw);
         double dirZ = Math.cos(yaw);
         comparator = comparator.thenComparingDouble(p -> WorldUtils.behind(x, z, dirX, dirZ, p));
      }

      list.sort(comparator);
      return true;
   }

   private static BlockPos firstPlaceable(List<Vec3> list, BlockPos last) {
      for (Vec3 vec3 : list) {
         SCRATCH.set(MathHelper.floor_double(vec3.xCoord), MathHelper.floor_double(vec3.yCoord), MathHelper.floor_double(vec3.zCoord));
         if (BlockUtils.isReplaceable(SCRATCH) && faceFor(SCRATCH, last) != null) {
            return new BlockPos(SCRATCH);
         }
      }

      return null;
   }

   private static float[] rotations(float f, float f2) {
      if (active && rotation != Scaffold.Rotation.None) {
         long l = sincePlace();
         if (rotation == Scaffold.Rotation.Offset) {
            float f6 = (float)RotationUtils.inputAngleSigned();
            float f7 = mc.thePlayer.rotationYaw + f6;
            float f8 = (f7 % 360.0F + 360.0F) % 360.0F;
            float f9 = f8 % 90.0F;
            float f10;
            if (!(f9 >= 80.0F) && !(f9 < 10.0F)) {
               f10 = f9 >= 10.0F && f9 < 45.0F ? 45.0F : -45.0F;
            } else {
               f10 = -45.0F;
            }

            if (!mc.thePlayer.onGround && rotation.groundSide != 0.0F) {
               f10 = rotation.groundSide;
            } else {
               rotation.groundSide = f10;
            }

            if (f10 != rotation.side) {
               rotation.side = f10;
               rotation.sideJitter = (float)(Math.signum(f10) * ScaffoldSupport.randomBetween(0.02, 0.08));
            }

            aimYaw = PlayerUtils.movementAngle() + (f10 + rotation.sideJitter);
         }

         boolean jumpRotation = false;
         if (legitTicks <= 0) {
            if (fastScaffold == Scaffold.FastScaffold.Float_A && fastScaffold.ticks == 1 && mc.thePlayer.ticksExisted == enableTick) {
               jumpRotation = true;
            }
         } else {
            legitTicks--;
            jumpRotation = true;
         }

         if (jumpRotation) {
            float f7 = -180.0F;
            float f8 = aimPitch == 100.0F ? mc.thePlayer.rotationPitch : aimPitch;
            if (legitMotion.isToggled()) {
               if (legitTicks == 4) {
                  if (mc.thePlayer.rotationYaw - lastPlayerYaw < -0.7) {
                     f7 = -f7;
                  }

                  legitYaw = f7;
                  delay--;
                  jumpRotation = false;
               } else if (legitTicks == 3) {
                  if (legitYaw > 0.0F) {
                     f7 = -f7;
                  }

                  if (rotation == Scaffold.Rotation.Smooth) {
                     legitTicks = Math.min(legitTicks, 1);
                     if (delay > legitTicks) {
                        delay = legitTicks;
                     }

                     smoothSnap = true;
                  }

                  f8 = randomFloat(20.0F, 25.0F);
               } else if (legitTicks == 2) {
                  legitYaw = legitYaw + randomFloat(105.0F, 120.0F) * -Math.signum(legitYaw);
                  f7 = legitYaw;
                  f8 = randomFloat(40.0F, 45.0F);
               } else if (legitTicks == 1) {
                  legitYaw = legitYaw + randomFloat(33.0F, 35.0F) * -Math.signum(legitYaw);
                  f7 = legitYaw;
                  if (aimPitch == 100.0F || rotation == Scaffold.Rotation.Simple) {
                     f8 = randomFloat(50.0F, 55.0F);
                  }
               } else if (legitTicks == 0) {
                  legitYaw = legitYaw + randomFloat(29.0F, 33.0F) * -Math.signum(legitYaw);
                  f7 = legitYaw;
                  if (aimPitch == 100.0F || rotation == Scaffold.Rotation.Simple) {
                     f8 = randomFloat(65.0F, 70.0F);
                  }
               }
            }

            if (rotation == Scaffold.Rotation.Offset && rotation.side > 0.0F) {
               f7 = -f7;
            }

            if (jumpRotation) {
               return RotationUtils.fixSensitivity(PlayerUtils.movementAngle() + f7 + RotationUtils.randomOffset(), f8, f, f2, false);
            }
         }

         if (rotation == Scaffold.Rotation.Smooth && lastPlaced != null && PlayerUtils.groundTicks <= 3L) {
            float yaw = aimYaw;
            float pitch = aimPitch;
            float f7 = smoothLimit;
            if (smoothSnap) {
               smoothSnap = false;
               f7 = 81.0F;
               f7 += randomFloat(-2.0F, 2.0F);
            }

            float f8 = MathHelper.wrapAngleTo180_float(yaw - f);
            if (Math.abs(f8) > f7) {
               yaw = f + (!(f8 > 0.0F) ? -f7 : f7);
            }

            float[] r = RotationUtils.fixSensitivity(yaw, pitch, f, f2, false);
            return new float[]{r[0], r[1]};
         } else {
            float yaw;
            float pitch;
            if (aimPitch != 100.0F && l < holdTime()) {
               yaw = aimYaw;
               pitch = aimPitch;
               if (l > 5L && PlayerUtils.isMoving() && Math.random() > 0.3) {
                  yaw = (float)(yaw + ScaffoldSupport.randomBetween(0.05, 0.5) * (!(Math.random() < 0.5) ? 1 : -1));
                  pitch += RotationUtils.randomOffset();
               }

               float[] r = RotationUtils.fixSensitivity(yaw, pitch, f, f2, false);
               yaw = r[0];
               pitch = r[1];
            } else {
               if (aimPitch != 100.0F) {
                  aimPitch = 100.0F;
               }

               int n = mc.thePlayer.ticksExisted - startTick;
               float f8 = PlayerUtils.movementAngle();
               float f9 = rotation != Scaffold.Rotation.Simple ? restPitch : 82.5F;
               f8 += (float)yawOffset;
               f9 += RotationUtils.randomOffset();
               if (n <= 2 && !mc.thePlayer.onGround && mc.thePlayer.ticksExisted - jumpTick > 3) {
                  BlockPos target = search(null);
                  if (target != null) {
                     EnumFacing facing = faceFor(target, null);
                     if (facing != null && facing != EnumFacing.UP) {
                        BlockPos against = target.offset(facing.getOpposite());
                        float[] r = RotationUtils.searchBlockRotation(against, facing, -170.0F, precision, f, false);
                        if (r != null) {
                           f8 = r[0];
                           f9 = r[1];
                        }
                     }
                  }
               } else if (rotation == Scaffold.Rotation.Offset) {
                  f8 = aimYaw;
               }

               yaw = f8;
               pitch = f9;
               if (n <= 2) {
                  float f10 = n != 0 ? (n != 2 ? 0.8F : 0.55F) : 0.3F;
                  f10 = (float)(f10 + ScaffoldSupport.randomBetween(-0.02, 0.02));
                  yaw = f + f10 * (f8 - f);
                  pitch = f2 + f10 * (f9 - f2);
                  if (Math.abs(yaw - f8) < 5.0F) {
                     delay = 0;
                  }
               }

               float[] r = RotationUtils.fixSensitivity(yaw, pitch, f, f2, false);
               yaw = r[0];
               if (yaw != f) {
                  pitch = r[1];
                  yawOffset = RotationUtils.randomOffset();
               } else {
                  pitch = f2;
               }
            }

            return new float[]{yaw, pitch};
         }
      } else {
         return null;
      }
   }

   private static void jumpWith(double d) {
      if (!legitMotion.isToggled()) {
         PlayerUtils.jump(boosted(d));
      }
   }

   private static boolean placeExtra(ItemStack itemStack) {
      itemStack = mc.thePlayer.inventory.getStackInSlot(serverSlot(mc.thePlayer.inventory.currentItem));
      if (!ItemUtils.isScaffoldBlock(itemStack)) {
         return false;
      }

      BlockPos target = search(lastPlaced);
      if (target == null) {
         return false;
      }

      EnumFacing facing = faceFor(target, lastPlaced);
      if (facing == null) {
         return false;
      }

      BlockPos against = target.offset(facing.getOpposite());
      float[] r = RotationUtils.searchBlockRotation(against, facing, -170.0F, precision, keystrokesmod.utility.RotationUtils.serverRotations[0], false);
      if (r == null) {
         return false;
      }

      MovingObjectPosition hit = PlayerUtils.rayTraceBlock(against, null, mc.playerController.getBlockReachDistance(), r[0], r[1]);
      if (hit == null) {
         return false;
      }

      PlayerUtils.place(hit, itemStack);
      PlayerUtils.swing(silentSwing.isToggled(), true);
      lastPlaced = target;
      placedAt = System.currentTimeMillis();
      placed.put(target, placedAt);
      return true;
   }

   private static void fastScaffoldTick() {
      rightHeld = Mouse.isButtonDown(1) && mc.currentScreen == null;
      fastScaffold = Scaffold.FastScaffold.values()[(int)(!rightHeld ? fastScaffoldSetting.getInput() : fastScaffoldRmbSetting.getInput())];
      boolean moving = PlayerUtils.isMoving();
      boolean groundMoving = mc.thePlayer.onGround && moving;
      boolean can = fastScaffold.canFastScaffold();
      boolean sprintForward = fastScaffold.sprint && PlayerUtils.direction().forward;
      boolean applied = false;
      if (fastScaffold == lastFastScaffold) {
         if (!can) {
            if (fastEnabled) {
               fastEnabled = false;
               fastScaffold.onDisable(false);
            }
         } else if (!fastEnabled) {
            fastEnabled = true;
            fastScaffold.onEnable();
         }
      } else {
         if (fastEnabled && lastFastScaffold != null) {
            lastFastScaffold.onDisable(false);
         }

         if (can) {
            fastScaffold.onEnable();
         }

         fastEnabled = can;
         lastFastScaffold = fastScaffold;
      }

      if (!can) {
         if (!Tower.towering && legitTicks > 0 && mc.thePlayer.onGround) {
            delay = 0;
            legitTicks = 0;
         }
      } else {
         switch (fastScaffold) {
            case Constant_A:
               if (groundMoving) {
                  double d = 0.153 + PlayerUtils.perSpeedLevel(0.034);
                  if (PlayerUtils.speedLevel() == 0 && PlayerUtils.isDiagonal()) {
                     d *= 0.87;
                  }

                  MoveUtils.strafe(d);
               }
               break;
            case Constant_B:
               if (groundMoving) {
                  MoveUtils.strafe(0.181);
               }
            case Float_A:
            case Float_B:
            default:
               break;
            case Jump_A:
            case Jump_B:
            case Jump_C:
            case Jump_D:
               if (!groundMoving) {
                  if (moving && jumpFacingForward.isToggled() && mc.thePlayer.motionY < 0.0) {
                     double d = Math.floor(mc.thePlayer.posY);
                     if (d - 2.0 == keptY && mc.thePlayer.posY + mc.thePlayer.motionY < d) {
                        legitTicks = !legitMotion.isToggled() ? 1 : 5;
                     }
                  }
                  break;
               }

               if (fastScaffold.state != 2) {
                  boolean newY = false;
                  if (mc.thePlayer.ticksExisted - fastScaffold.ticks > 10) {
                     keptY = (int)Math.floor(mc.thePlayer.posY) - 1;
                     newY = true;
                  }

                  if ((jumpFacingForward.isToggled() || Scaffold.FastScaffold.Float_A.state == 1 || Scaffold.FastScaffold.Float_B.state == 1) && newY) {
                     if (jumpFacingForward.isToggled()) {
                        legitTicks = !legitMotion.isToggled() ? 1 : 5;
                     }

                     fastScaffold.state = 1;
                  }

                  if (fastScaffold.state == 0) {
                     double speed;
                     if (fastScaffold != Scaffold.FastScaffold.Jump_A) {
                        if (!sprintForward) {
                           speed = !newY ? 0.545 : 0.4;
                        } else {
                           speed = !newY ? 0.3 : 0.25;
                        }
                     } else {
                        speed = !PlayerUtils.isDiagonal() ? 0.53 : 0.37;
                     }

                     jumpWith(speed);
                  }
               } else {
                  fastScaffold.state = 0;
               }

               multiplyMotion(0.95, false);
               break;
            case Keep_Y_A:
            case Keep_Y_B:
               if (!groundMoving) {
                  if (moving && jumpFacingForward.isToggled() && mc.thePlayer.motionY < 0.0) {
                     double d = Math.floor(mc.thePlayer.posY);
                     if (d - 1.0 == keptY && mc.thePlayer.posY + mc.thePlayer.motionY < d) {
                        legitTicks = !legitMotion.isToggled() ? 1 : 5;
                     }
                  }
               } else {
                  if (fastScaffold.state != 2) {
                     boolean newY = false;
                     if (mc.thePlayer.ticksExisted - fastScaffold.ticks > 10) {
                        keptY = (int)Math.floor(mc.thePlayer.posY) - 1;
                        newY = true;
                     }

                     if ((jumpFacingForward.isToggled() || Scaffold.FastScaffold.Float_A.state == 1 || Scaffold.FastScaffold.Float_B.state == 1) && newY) {
                        if (jumpFacingForward.isToggled() && legitTicks == 0) {
                           legitTicks = !legitMotion.isToggled() ? 1 : 5;
                        }

                        fastScaffold.state = 1;
                        multiplyMotion(PlayerUtils.speedLevel() <= 0 ? 0.8 : 0.4, false);
                     }

                     if (fastScaffold.state == 0) {
                        double speed;
                        if (!sprintForward) {
                           speed = !newY ? 0.545 : 0.54;
                        } else {
                           speed = !newY ? 0.3 : 0.25;
                        }

                        jumpWith(speed);
                     }
                  } else {
                     fastScaffold.state = 0;
                  }

                  multiplyMotion(0.95, false);
               }
         }

         if (!mc.thePlayer.onGround
            && (fastScaffold == Scaffold.FastScaffold.Jump_D || fastScaffold == Scaffold.FastScaffold.Keep_Y_B)
            && PlayerUtils.motionYDecimals() == 30) {
            mc.thePlayer.motionY -= 0.14;
         }

         if (groundMoving) {
            double d = fastScaffoldMotion.getInput();
            if (!legitMotion.isToggled() && PlayerUtils.direction().diagonal) {
               d -= 0.02;
            }

            multiplyMotion(d, true);
            applied = true;
         }
      }

      if (!applied && groundMoving) {
         double d = motion.getInput();
         if (!legitMotion.isToggled()) {
            if (slowSpeedPotion.isToggled()) {
               d -= PlayerUtils.perSpeedLevel(0.17);
            }

            if (PlayerUtils.direction().diagonal) {
               d -= 0.02;
            }

            if (mc.thePlayer.ticksExisted - startTick <= 2) {
               d -= 0.05;
            }
         }

         multiplyMotion(d, true);
      }
   }

   private static long holdTime() {
      if (mc.thePlayer.isSprinting()) {
         return 710L;
      } else {
         return !PlayerUtils.isMoving() ? 460L : 110L;
      }
   }

   private static void stop() {
      if (mc.thePlayer == null) {
         clearState();
      } else {
         cancelSneak();
         if (active) {
            stoppedAt = System.currentTimeMillis();
            rotation.onDisable();
            if (mc.currentScreen == null) {
               restoreSlot();
            }

            if (fastEnabled) {
               fastScaffold.onDisable(true);
               fastEnabled = false;
            }

            Tower.stop();
            sneakQueued = false;
            smoothSnap = false;
            rightHeld = false;
            active = false;
            smoothYaw = null;
            jumpState = 1;
            if (mc.thePlayer.onGround && rotation != Scaffold.Rotation.Offset) {
               multiplyMotion(0.75, false);
            }
         }

         keptY = -1;
         lastPlaced = null;
         aimPitch = 100.0F;
      }
   }

   public static void resetKeepY() {
      keptY = -1;
   }

   public static boolean speedActive() {
      Module speed = ModuleManager.getModule(Speed.class);
      return (speed != null && speed.isEnabled() || ModuleManager.bHop != null && ModuleManager.bHop.isEnabled())
         && !Tower.towering
         && !PlayerUtils.jumpKeyDown()
         && PlayerUtils.isMoving();
   }

   private static boolean stopOnEdge() {
      if (active) {
         if (safeWalk.isToggled()) {
            if (!fastScaffold.jump && !fastScaffold.keepY) {
               return true;
            }

            return !fastScaffold.canFastScaffold();
         }

         if ((fastScaffold == Scaffold.FastScaffold.Float_A || fastScaffold == Scaffold.FastScaffold.Float_B) && fastScaffold.canFastScaffold()) {
            return true;
         }
      }

      return false;
   }

   public static EnumFacing faceFor(BlockPos pos, BlockPos only) {
      BlockPos down = pos.down();
      if (!canPlaceAgainst(down) || only != null && !down.equals(only)) {
         double d = mc.thePlayer.posX - (pos.getX() + 0.5);
         double d2 = mc.thePlayer.posZ - (pos.getZ() + 0.5);
         EnumFacing facing = Math.abs(d) > Math.abs(d2) ? (d > 0.0 ? EnumFacing.EAST : EnumFacing.WEST) : (d2 > 0.0 ? EnumFacing.SOUTH : EnumFacing.NORTH);
         BlockPos toward = pos.offset(facing);
         if (!canPlaceAgainst(toward) || only != null && !toward.equals(only)) {
            for (EnumFacing side : SIDES) {
               if (side != facing) {
                  BlockPos other = pos.offset(side);
                  if (canPlaceAgainst(other) && (only == null || other.equals(only))) {
                     return side.getOpposite();
                  }
               }
            }

            return null;
         } else {
            return facing.getOpposite();
         }
      } else {
         return EnumFacing.UP;
      }
   }

   public static void multiplyMotion(double d, boolean always) {
      if (always || !legitMotion.isToggled()) {
         PlayerUtils.multiplyMotion(d);
      }
   }

   private static double speedBonus() {
      int n = PlayerUtils.speedLevel();
      switch (n) {
         case 0:
            return 0.0;
         case 1:
            return 0.05;
         case 2:
            return speedBoost.getInput() / 10.0;
         default:
            return 0.06 * n;
      }
   }

   private static void afterPlace(BlockPos pos, ItemStack itemStack) {
      if (fastScaffold == Scaffold.FastScaffold.Side
         && fastScaffold.canFastScaffold()
         && (fastScaffold.ticks == -1 || ++fastScaffold.ticks == 2 || fastScaffold.ticks >= 5)) {
         if (fastScaffold.ticks >= 5) {
            fastScaffold.ticks = 0;
         }

         double cx = pos.getX() + 0.5;
         double cz = pos.getZ() + 0.5;
         EnumFacing facing = null;
         switch (PlayerUtils.facing()) {
            case NORTH:
            case SOUTH:
               facing = mc.thePlayer.posX > cx ? EnumFacing.EAST : EnumFacing.WEST;
               break;
            case WEST:
            case EAST:
               facing = mc.thePlayer.posZ > cz ? EnumFacing.SOUTH : EnumFacing.NORTH;
         }

         Vec3 vec3 = BlockUtils.hitVec(pos, facing);
         MovingObjectPosition hit = new MovingObjectPosition(MovingObjectType.BLOCK, vec3, facing, pos);
         if (BlockUtils.isReplaceable(BlockUtils.placedPos(hit))) {
            PlayerUtils.place(hit, itemStack);
            PlayerUtils.swing(silentSwing.isToggled(), true);
            placedAt = System.currentTimeMillis();
            placed.put(pos, placedAt);
            if (fastScaffold.ticks == -1) {
               fastScaffold.ticks = 0;
            }

            return;
         }

         fastScaffold.ticks = -1;
      }

      if (multiPlace != Scaffold.MultiPlace.Disabled
         && itemStack.stackSize > 0
         && (Tower.towering || fastScaffold.canFastScaffold())
         && placeExtra(itemStack)
         && multiPlace == Scaffold.MultiPlace._2_extra
         && itemStack.stackSize > 0) {
         placeExtra(itemStack);
      }
   }

   private static boolean canPlaceAgainst(BlockPos pos) {
      if (!placed.isEmpty() && !placed.containsKey(pos) && sincePlace() < 250L) {
         boolean near = false;

         for (Entry<BlockPos, Long> entry : placed.entrySet()) {
            if (mc.thePlayer.getDistanceSq(entry.getKey()) < 12.0) {
               near = true;
               break;
            }
         }

         if (near) {
            return false;
         }
      }

      return !BlockUtils.isReplaceable(pos) && !BlockUtils.isInteractable(BlockUtils.getBlock(pos));
   }

   private static void postPlayerInput() {
      long time = System.currentTimeMillis();
      if (sneakQueued && sincePlace() > 90L) {
         sneakQueued = false;
         sneakHolding = true;
         sneakUntil = time + (long)sneakDelay.getInput();
         PlayerUtils.setSneak(true);
      } else if (sneakHolding) {
         if (time < sneakUntil) {
            PlayerUtils.setSneak(true);
         } else {
            endSneakHold();
         }
      }

      if (jumpState == 1) {
         if (PlayerUtils.jumpKeyDown()) {
            PlayerUtils.setJump(false);
            jumpState = 2;
         } else {
            jumpState = 0;
         }
      } else if (jumpState == 2) {
         PlayerUtils.setJump(true);
         jumpState = 0;
      }

      if (fastScaffold != Scaffold.FastScaffold.Float_A && fastScaffold != Scaffold.FastScaffold.Float_B) {
         if ((fastScaffold.jump || fastScaffold.keepY)
            && legitMotion.isToggled()
            && fastScaffold.canFastScaffold()
            && mc.thePlayer.onGround
            && fastScaffold.state == 0) {
            PlayerUtils.setJump(true);
         }
      } else if (!fastScaffold.canFastScaffold() && fastScaffold.state == 1) {
         fastScaffold.state = 0;
      }

      updateDoubleSneakState();
   }

   private static double boosted(double d) {
      d += speedBonus();
      d += 1.0E-4 * Math.random();
      if (ScaffoldSupport.sinceSetback(500L)) {
         d *= PlayerUtils.speedLevel() > 0 ? 0.85 : 0.95;
      }

      return d;
   }

   private static void update() {
      if (showBlockCount.isToggled()) {
         updateCount();
      }

      if (pausedTicks > 0 && --pausedTicks != 0) {
         stop();
      } else if (!sentCloseWindow && mc.currentScreen == null && !PlayerUtils.isAdventure()) {
         ItemStack itemStack = mc.thePlayer.inventory.getStackInSlot(serverSlot(mc.thePlayer.inventory.currentItem));
         if (!ItemUtils.isScaffoldBlock(itemStack)) {
            stop();
         } else {
            long l = System.currentTimeMillis();
            if (!active) {
               startTick = mc.thePlayer.ticksExisted;
               startedAt = l;
               startPitch = mc.thePlayer.rotationPitch;
               releaseKey(mc.gameSettings.keyBindAttack);
               releaseKey(mc.gameSettings.keyBindUseItem);
               if (slowOnEnable.isToggled()) {
                  multiplyMotion(0.2, true);
               }
            }

            active = true;
            fastScaffoldTick();
            if (delay > 0) {
               delay--;
            } else if (!sentUseOrDig) {
               BlockPos below = BlockUtils.below(1.0);
               airBelowTicks = BlockUtils.isReplaceable(below) ? ++airBelowTicks : 0;
               BlockPos pos = place(null, itemStack);
               if (pos != null) {
                  placedCount++;
                  if (sneakEvery.getInput() != sneakEvery.getMin() && placedCount % (int)sneakEvery.getInput() == 0) {
                     sneakQueued = true;
                  }

                  if (itemStack.stackSize > 0) {
                     afterPlace(pos, itemStack);
                  }
               }
            }
         }
      } else {
         stop();
      }
   }

   private static MovingObjectPosition aim(BlockPos pos, EnumFacing facing, float offset, float lastYaw) {
      float[] r = RotationUtils.searchBlockRotation(pos, facing, offset, precision, lastYaw, false);
      if (r == null && rotation != Scaffold.Rotation.Perfect_Brute) {
         return null;
      }

      if (r != null) {
         aimYaw = r[0];
         aimPitch = r[1];
      }

      if (rotation == Scaffold.Rotation.Smooth && lastPlaced != null && PlayerUtils.groundTicks <= 3L) {
         smoothLimit = 35.0F + (float)(1.0 * Math.random());
         smoothAt = System.currentTimeMillis();
         float f3 = MathHelper.wrapAngleTo180_float(aimYaw - lastYaw);
         if (Math.abs(f3) > smoothLimit) {
            return null;
         }
      }

      double reach = mc.playerController.getBlockReachDistance();
      MovingObjectPosition hit = r == null ? null : PlayerUtils.rayTraceBlock(pos, null, reach, aimYaw, aimPitch);
      if (hit == null && rotation == Scaffold.Rotation.Perfect_Brute) {
         float baseYaw = mc.thePlayer.rotationYaw;
         float movementYaw = PlayerUtils.movementAngle();
         float startYaw = PlayerUtils.isMoving() ? movementYaw - 180.0F : baseYaw;
         float startPitchScan = 50.0F;

         for (float p = startPitchScan; p <= 90.0F; p += 0.1F) {
            MovingObjectPosition ht = PlayerUtils.rayTraceBlock(pos, null, reach, startYaw, p);
            if (ht != null && ht.sideHit == facing && ht.getBlockPos().equals(pos)) {
               aimYaw = startYaw;
               aimPitch = p;
               return ht;
            }
         }

         for (int yawOffset = 0; yawOffset <= 180; yawOffset += yawOffset < 20 ? 1 : 2) {
            for (int yawDir = yawOffset == 0 ? 0 : -1; yawDir <= 1; yawDir += 2) {
               float candidateYaw = MathHelper.wrapAngleTo180_float(startYaw + yawOffset * yawDir);

               for (int pitchOffset = 0; pitchOffset <= 90; pitchOffset += pitchOffset < 20 ? 1 : 2) {
                  for (int pitchDir = pitchOffset == 0 ? 0 : -1; pitchDir <= 1; pitchDir += 2) {
                     float candidatePitch = pitchOffset * pitchDir;
                     MovingObjectPosition ht = PlayerUtils.rayTraceBlock(pos, null, reach, candidateYaw, candidatePitch);
                     if (ht != null && ht.sideHit == facing && ht.getBlockPos().equals(pos)) {
                        aimYaw = candidateYaw;
                        aimPitch = candidatePitch;
                        return ht;
                     }

                     if (pitchOffset == 0) {
                        break;
                     }
                  }
               }

               if (yawOffset == 0) {
                  break;
               }
            }
         }

         return null;
      } else {
         return hit;
      }
   }

   private static void endSneakHold() {
      boolean flag = sneakHolding;
      sneakHolding = false;
      sneakUntil = 0L;
      if (flag && mc.thePlayer != null) {
         mc.thePlayer.movementInput.sneak = mc.gameSettings.keyBindSneak.isKeyDown();
      }
   }

   private static void cancelSneak() {
      sneakQueued = false;
      endSneakHold();
      allowDoubleSneakClick = true;
      cornerHitSeen = false;
      lastCornerHitMs = 0L;
      doubleSneakBlockStartMs = 0L;
   }

   private static boolean isSOnlyDiagonalPose(EntityPlayerSP entityPlayerSP) {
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

   private static boolean isStraightBridgeTip(BlockPos blockPos, EnumFacing enumFacing) {
      if (mc.theWorld != null && blockPos != null && enumFacing != null && enumFacing.ordinal() >= 2) {
         EnumFacing opposite = enumFacing.getOpposite();
         EnumFacing enumFacing2 = enumFacing.rotateY();
         EnumFacing enumFacing3 = enumFacing.rotateYCCW();
         BlockPos blockPos2 = blockPos.offset(opposite);
         BlockPos blockPos3 = blockPos2.offset(opposite);
         return !BlockUtils.isReplaceable(blockPos2)
            && !BlockUtils.isReplaceable(blockPos3)
            && BlockUtils.isReplaceable(blockPos.offset(enumFacing2))
            && BlockUtils.isReplaceable(blockPos.offset(enumFacing3))
            && BlockUtils.isReplaceable(blockPos2.offset(enumFacing2))
            && BlockUtils.isReplaceable(blockPos2.offset(enumFacing3));
      } else {
         return false;
      }
   }

   private static boolean isFootLevelSideHit(MovingObjectPosition movingObjectPosition, EntityPlayerSP entityPlayerSP) {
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

   private static void updateDoubleSneakState() {
      long time = System.currentTimeMillis();
      if (avoidDoubleSneaking.isToggled()
         && Utils.nullCheck()
         && mc.inGameHasFocus
         && mc.currentScreen == null
         && !mc.thePlayer.capabilities.isFlying
         && sneakHolding
         && mc.thePlayer.isSneaking()
         && !Utils.isBindDown(mc.gameSettings.keyBindSneak)
         && ItemUtils.isScaffoldBlock(mc.thePlayer.getHeldItem())
         && isSOnlyDiagonalPose(mc.thePlayer)) {
         MovingObjectPosition objectMouseOver2 = mc.objectMouseOver;
         if (isFootLevelSideHit(objectMouseOver2, mc.thePlayer) && !isStraightBridgeTip(objectMouseOver2.getBlockPos(), objectMouseOver2.sideHit)) {
            if (isCornerAllowedHit(objectMouseOver2, mc.thePlayer)) {
               allowDoubleSneakClick = true;
               cornerHitSeen = true;
               lastCornerHitMs = time;
               doubleSneakBlockStartMs = 0L;
            } else if (cornerHitSeen && time - lastCornerHitMs < 300L) {
               allowDoubleSneakClick = true;
               doubleSneakBlockStartMs = 0L;
            } else {
               if (doubleSneakBlockStartMs == 0L) {
                  doubleSneakBlockStartMs = time;
               }

               allowDoubleSneakClick = time - doubleSneakBlockStartMs >= 450L;
            }
         } else {
            allowDoubleSneakClick = true;
            doubleSneakBlockStartMs = 0L;
         }
      } else {
         allowDoubleSneakClick = true;
         cornerHitSeen = false;
         lastCornerHitMs = time;
         doubleSneakBlockStartMs = 0L;
      }
   }

   private static boolean isPressed(KeyBinding keyBinding) {
      return keyBinding != null && keyBinding.isKeyDown();
   }

   private static long sincePlace() {
      return Math.abs(System.currentTimeMillis() - placedAt);
   }

   private static boolean suspended() {
      Scaffold scaffold = instance;
      return scaffold != null && scaffold.fireballBoost != null && scaffold.fireballBoost.suspends()
         || ModuleManager.autoBedDef != null && ModuleManager.autoBedDef.isBuilding();
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onFireballCapture(PreUpdateEvent event) {
      this.fireballBoost.capture();
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onFireballUpdate(PreUpdateEvent event) {
      this.fireballBoost.update();
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onFireballFreeze(PreUpdateEvent event) {
      this.fireballBoost.freeze();
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onFireballInput(PostPlayerInputEvent event) {
      this.fireballBoost.input();
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onFireballMotion(PreMotionEvent event) {
      this.fireballBoost.freeze();
   }

   @SubscribeEvent
   public void onFireballSend(SendPacketEvent event) {
      this.fireballBoost.sent(event);
   }

   @SubscribeEvent
   public void onFireballReceive(ReceivePacketEvent event) {
      this.fireballBoost.received(event);
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onFireballVelocity(PreEntityVelocityEvent event) {
      this.fireballBoost.velocity(event);
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onFireballExplosion(PreExplosionPacketEvent event) {
      this.fireballBoost.explosion(event);
   }

   boolean fireballBoosting() {
      return this.fireballBoost != null && this.fireballBoost.boosting();
   }

   String fireballPlacementState() {
      return this.riseTelly.placementState();
   }

   void fireballPlaced() {
      if (this.fireballBoost != null) {
         this.fireballBoost.placed();
      }
   }

   public static boolean towerAllowed() {
      long l;
      return instance != null && instance.isEnabled() && tower.isToggled() && active && ((l = sincePlace()) < 400L || l > 700L);
   }

   private static void preMotion(PreMotionEvent e) {
      boolean floatWasSet = Scaffold.FastScaffold.Float_A.state == 1 || Scaffold.FastScaffold.Float_B.state == 1;
      Scaffold.FastScaffold.Float_A.state = 0;
      Scaffold.FastScaffold.Float_B.state = 0;
      if (fastScaffold.canFastScaffold()) {
         if (fastScaffold == Scaffold.FastScaffold.Float_A) {
            if (e.posY % 1.0 == 0.0 && mc.thePlayer.motionY == -0.0784000015258789) {
               if (Utils.isHypixel()) {
                  e.posY += 1.0E-13;
               }

               fastScaffold.state = 1;
               if (PlayerUtils.isMoving() && !mc.thePlayer.isSneaking() && !ScaffoldSupport.sinceSetback(3000L)) {
                  double d = fastScaffold.sprint
                     ? 0.2 + PlayerUtils.perSpeedLevel(PlayerUtils.isDiagonal() ? 0.035 : 0.043)
                     : 0.23 + PlayerUtils.perSpeedLevel(PlayerUtils.isDiagonal() ? 0.042 : 0.05);
                  if (PlayerUtils.speedLevel() == 0 && PlayerUtils.isDiagonal()) {
                     d *= 0.87;
                  }

                  MoveUtils.strafe(d);
                  if (!fastScaffold.sprint) {
                     mc.thePlayer.setSprinting(true);
                     mc.thePlayer.spawnRunningParticles();
                  }
               }
            }
         } else if (fastScaffold == Scaffold.FastScaffold.Float_B) {
            if (e.posY % 1.0 == 0.0
               && mc.thePlayer.motionY == -0.0784000015258789
               && PlayerUtils.isMoving()
               && !mc.thePlayer.isSneaking()
               && !ScaffoldSupport.sinceSetback(3000L)) {
               double d;
               if (!floatWasSet && (PlayerUtils.isDiagonal() || !PlayerUtils.isAirBelow())) {
                  if (Utils.isHypixel()) {
                     e.posY = e.posY + (0.001 + Double.parseDouble("0.0000" + PlayerUtils.idOffset()));
                     e.setOnGround(false);
                  }

                  fastScaffold.state = 1;
                  d = 0.153;
               } else {
                  d = 0.245 + PlayerUtils.perSpeedLevel(0.025);
               }

               MoveUtils.strafe(d);
            }
         } else if ((fastScaffold.jump || fastScaffold.keepY) && mc.thePlayer.onGround && (jumpFacingForward.isToggled() || floatWasSet)) {
            if (fastScaffold.state == 1) {
               fastScaffold.state = 2;
               double d = fastScaffold.sprint && PlayerUtils.direction().forward ? 0.25 : (fastScaffold.keepY ? 0.54 : 0.4);
               jumpWith(d);
            }

            delay = legitTicks;
         }
      }
   }

   private static float randomFloat(float a, float b) {
      return (float)(a + (b - a) * Math.random());
   }

   @SubscribeEvent
   public void onPreUpdate(PreUpdateEvent event) {
      if (this.isEnabled()) {
         if (!AutoBlockin.active && !suspended()) {
            this.syncHeldBlock();
            int mv = this.syncMode();
            if (mv == 1) {
               this.riseTelly.update();
            } else if (mv == 2) {
               this.snap.update();
            } else if (!Utils.nullCheck()) {
               clearState();
            } else {
               if (sessionPlayer != mc.thePlayer) {
                  this.onEnable();
               }

               this.guiUpdate();
               if (active && rotation != Scaffold.Rotation.None) {
                  RotationHelper.get()
                     .withRotations(
                        keystrokesmod.utility.RotationUtils.serverRotations[0], keystrokesmod.utility.RotationUtils.serverRotations[1], Scaffold::update
                     );
               } else {
                  update();
               }

               float[] result = rotations(keystrokesmod.utility.RotationUtils.serverRotations[0], keystrokesmod.utility.RotationUtils.serverRotations[1]);
               if (result != null) {
                  RotationHelper.get().setRotations(result[0], result[1]);
               }

               if (this.getSpoofedSlot() != -1 && originalSlot != mc.thePlayer.inventory.currentItem) {
                  ((IMixinItemRenderer)mc.getItemRenderer()).setCancelUpdate(true);
               }
            }
         } else {
            if (this.mode.getInput() == 1.0) {
               this.riseTelly.pause();
            } else if (this.mode.getInput() == 2.0) {
               this.snap.pause();
            } else {
               stop();
            }
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onInput(PostPlayerInputEvent event) {
      if (!suspended()) {
         if (!this.isEnabled() || this.syncMode() == 0) {
            if (this.mode.getInput() == 0.0) {
               if (!Utils.nullCheck()) {
                  clearState();
               } else {
                  if (this.isEnabled()) {
                     if (sessionPlayer != mc.thePlayer) {
                        this.onEnable();
                     }

                     this.guiUpdate();
                     postPlayerInput();
                     Tower.handleInput();
                  } else if (jumpState != 0) {
                     postPlayerInput();
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onMotion(PreMotionEvent event) {
      ScaffoldSupport.updateTicks();
      if (!suspended()) {
         if (this.isEnabled()) {
            int mv = this.syncMode();
            if (mv == 1) {
               this.riseTelly.motion(event);
               return;
            }

            if (mv == 2) {
               this.snap.motion(event);
               return;
            }
         }

         if (this.isEnabled() && Utils.nullCheck() && sessionPlayer == mc.thePlayer) {
            Tower.handleMotion(event);
            preMotion(event);
            lastPlayerYaw = mc.thePlayer.rotationYaw;
            if (active) {
               if (!this.canSprint()) {
                  mc.thePlayer.setSprinting(false);
                  event.setSprinting(false);
               } else {
                  event.setSprinting(mc.thePlayer.isSprinting());
               }

               if (fakeRotation != FakeRotation.None && rotation != Scaffold.Rotation.None) {
                  float yaw = mc.thePlayer.rotationYaw;
                  float pitch = mc.thePlayer.rotationPitch;
                  if (fakeRotation != FakeRotation.Forward) {
                     float progress = Math.min((float)(System.currentTimeMillis() - startedAt) / 140.0F, 1.0F);
                     pitch = startPitch + progress * (84.5F - startPitch);
                     if (fakeRotation == FakeRotation.Spin) {
                        yaw += (float)((System.currentTimeMillis() - startedAt) % 750L) / 750.0F * 360.0F;
                     } else {
                        if (smoothYaw == null) {
                           smoothYaw = yaw;
                        }

                        smoothYaw = smoothYaw + MathHelper.wrapAngleTo180_float(PlayerUtils.movementAngle() - 0.01F - smoothYaw) * 0.4F;
                        yaw = smoothYaw;
                     }
                  }

                  keystrokesmod.utility.RotationUtils.setFakeRotations(yaw, pitch);
               }
            }
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onSendPacket(SendPacketEvent event) {
      if (!event.isCanceled()) {
         this.riseTelly.sent(event.getPacket());
         this.snap.sent(event.getPacket());
         if (this.mode.getInput() == 0.0) {
            Packet<?> packet = event.getPacket();
            if (packet instanceof C03PacketPlayer) {
               sentCloseWindow = false;
               sentUseOrDig = false;
            } else if (packet instanceof C0DPacketCloseWindow) {
               sentCloseWindow = true;
            } else if (packet instanceof C02PacketUseEntity || packet instanceof C07PacketPlayerDigging) {
               sentUseOrDig = true;
            }
         }
      }
   }

   @SubscribeEvent
   public void onDispatchPacket(DispatchPacketEvent event) {
      if (this.mode.getInput() == 0.0) {
         if (this.isEnabled() && Utils.nullCheck() && sessionPlayer == mc.thePlayer && event.getPacket() instanceof C03PacketPlayer) {
            Tower.handleMovementPacket((C03PacketPlayer)event.getPacket());
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onReceivePacket(ReceivePacketEvent event) {
      if (Utils.nullCheck()) {
         if (event.getPacket() instanceof S08PacketPlayerPosLook) {
            ScaffoldSupport.recordSetback();
            if (this.isEnabled() && this.mode.getInput() == 1.0 && !this.fireballBoost.active()) {
               this.riseTelly.setback();
            }

            if (this.isEnabled() && this.mode.getInput() == 2.0) {
               this.snap.setback();
            }
         }

         if (this.mode.getInput() == 0.0) {
            if (active
               && cancelKnockback.isToggled()
               && (Tower.towering || PlayerUtils.isMoving())
               && (
                  event.getPacket() instanceof S27PacketExplosion
                     || event.getPacket() instanceof S12PacketEntityVelocity
                        && ((S12PacketEntityVelocity)event.getPacket()).getEntityID() == mc.thePlayer.getEntityId()
               )) {
               event.setCanceled(true);
            }
         }
      }
   }

   @SubscribeEvent
   public void onWorldUnload(WorldEvent.Unload event) {
      if (event.world == mc.theWorld) {
         this.releaseHeldBlock(false);
         this.riseTelly.clear();
         this.snap.clear();
         clearState();
         ScaffoldSupport.resetTicks();
      }
   }

   @SubscribeEvent
   public void onRenderWorld(RenderWorldLastEvent event) {
      if (this.mode.getInput() == 2.0) {
         if (Utils.nullCheck()) {
            this.snap.renderPlaced();
         }
      } else if (this.mode.getInput() == 1.0) {
         if (Utils.nullCheck()) {
            this.riseTelly.renderPlaced();
         }
      } else {
         if (Utils.nullCheck()) {
            renderPlaced();
         }
      }
   }

   @SubscribeEvent
   public void onRenderTick(RenderTickEvent event) {
      if (this.mode.getInput() == 1.0) {
         if (this.isEnabled() && event.phase == Phase.END && mc.currentScreen == null) {
            this.riseTelly.render();
         }
      } else if (this.mode.getInput() == 2.0) {
         if (this.isEnabled() && event.phase == Phase.END && mc.currentScreen == null) {
            this.snap.render();
         }
      } else if (event.phase == Phase.END && Utils.nullCheck() && mc.currentScreen == null && showBlockCount.isToggled()) {
         long elapsed = System.currentTimeMillis() - (active ? startedAt : stoppedAt);
         int alpha = active ? (int)(Math.min((float)elapsed / 125.0F, 1.0F) * 240.0F) : (int)(Math.max(1.0F - (float)elapsed / 125.0F, 0.0F) * 240.0F);
         if (alpha > 0) {
            this.renderBlockCount(alpha);
         }
      }
   }

   public boolean isAlwaysSprinting() {
      return this.mode.getInput() != 0.0
         ? false
         : active
            && this.isEnabled()
            && this.canSprint()
            && fastScaffold.canFastScaffold()
            && fastScaffold.sprint
            && (mc.gameSettings.keyBindSprint.isKeyDown() || ModuleManager.sprint != null && ModuleManager.sprint.isEnabled());
   }

   public boolean canSprint() {
      return this.mode.getInput() != 0.0 ? true : !active || !this.isEnabled() || Tower.vanillaTowering() || !Tower.towering && fastScaffold.canSprint();
   }

   public boolean requestsLegitSprint() {
      return this.isEnabled() && (this.mode.getInput() == 1.0 && this.riseTelly.active() || this.mode.getInput() == 2.0 && this.snap.active());
   }

   public static boolean canSafeWalk() {
      if (instance != null && instance.isEnabled() && instance.mode.getInput() == 1.0) {
         return instance.riseTelly.safeWalk();
      } else {
         return instance != null && instance.isEnabled() && instance.mode.getInput() == 2.0
            ? instance.snap.safeWalk()
            : instance != null
               && instance.isEnabled()
               && Utils.nullCheck()
               && PlayerUtils.isAirBelow()
               && (!Tower.towering || !Tower.disableSafewalk.isToggled())
               && stopOnEdge();
      }
   }

   public int getSpoofedSlot() {
      if (this.mode.getInput() != 0.0) {
         return -1;
      } else {
         return this.isEnabled() && active && autoSwap.isToggled() && spoofItem.isToggled() && hasSwapped ? originalSlot : -1;
      }
   }

   private static void rememberSlot() {
      if (originalSlot == -1 && mc.thePlayer != null) {
         originalSlot = mc.thePlayer.inventory.currentItem;
      }
   }

   private static void restoreSlot() {
      if (hasSwapped && originalSlot != -1 && mc.thePlayer != null && autoSwap.isToggled() && mc.currentScreen == null) {
         Utils.switchSlot(originalSlot, false);
      }

      hasSwapped = false;
      originalSlot = -1;
   }

   private static void selectBlocks() {
      if (ModuleManager.autoSwap != null) {
         rememberSlot();
         if (ModuleManager.autoSwap.swapForScaffold()) {
            hasSwapped = true;
         }
      }
   }

   private static int countBlocks() {
      int count = 0;
      if (mc.thePlayer != null) {
         for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.thePlayer.inventory.getStackInSlot(i);
            if (ItemUtils.isScaffoldBlock(stack)) {
               count += stack.stackSize;
            }
         }
      }

      return count;
   }

   public int getTotalBlocks() {
      if (this.mode.getInput() == 1.0) {
         return this.riseTelly.totalBlocks();
      } else {
         return this.mode.getInput() == 2.0 ? this.snap.totalBlocks() : countBlocks();
      }
   }

   private int syncMode() {
      int selected = (int)this.mode.getInput();
      if (this.activeMode != selected) {
         if (this.activeMode == 1) {
            this.riseTelly.disable();
         } else if (this.activeMode == 2) {
            this.snap.disable();
         } else {
            if (hasSwapped && originalSlot >= 0 && Utils.nullCheck() && sessionPlayer == mc.thePlayer && autoSwap.isToggled()) {
               Utils.switchSlot(originalSlot, false);
            }

            this.disableRaven();
         }

         clearState();
         this.activeMode = selected;
         if (selected == 1) {
            this.riseTelly.enable();
         } else if (selected == 2) {
            this.snap.enable();
         } else {
            this.enableRaven();
         }
      }

      return selected;
   }

   public static int serverSlot(int original) {
      if (suspended()) {
         return original;
      }

      Scaffold scaffold = instance;
      if (scaffold != null && scaffold.isEnabled() && Utils.nullCheck()) {
         if (mc.isCallingFromMinecraftThread()) {
            scaffold.refreshHeldBlock();
         }

         int slot = scaffold.heldBlockSlot;
         return slot >= 0 && scaffold.heldSlotPlayer == mc.thePlayer && scaffold.heldSlotWorld == mc.theWorld ? slot : original;
      } else {
         return original;
      }
   }

   private boolean usableBlock(ItemStack stack) {
      return this.mode.getInput() != 0.0 ? RiseTellyScaffold.usable(stack) : ItemUtils.isScaffoldBlock(stack);
   }

   private void refreshHeldBlock() {
      if (this.isEnabled() && Utils.nullCheck() && mc.playerController != null && !mc.playerController.isSpectatorMode()) {
         int visible = mc.thePlayer.inventory.currentItem;
         int retained = this.heldSlotPlayer == mc.thePlayer && this.heldSlotWorld == mc.theWorld ? this.heldBlockSlot : -1;
         int selected = -1;
         if (this.mode.getInput() != 0.0) {
            selected = RiseTellyScaffold.selectBlockSlot(mc.thePlayer.inventory, visible, retained, this.heldBlockCount);
         } else if (this.usableBlock(mc.thePlayer.inventory.getStackInSlot(visible))) {
            selected = visible;
         } else if (retained >= 0 && this.usableBlock(mc.thePlayer.inventory.getStackInSlot(retained))) {
            selected = retained;
         } else {
            int largest = 0;

            for (int slot = 0; slot < 9; slot++) {
               ItemStack stack = mc.thePlayer.inventory.getStackInSlot(slot);
               if (this.usableBlock(stack) && stack.stackSize > largest) {
                  selected = slot;
                  largest = stack.stackSize;
               }
            }
         }

         this.heldBlockCount = selected >= 0 ? mc.thePlayer.inventory.getStackInSlot(selected).stackSize : 0;
         this.heldSlotPlayer = mc.thePlayer;
         this.heldSlotWorld = mc.theWorld;
         this.heldBlockSlot = selected;
      } else {
         this.heldBlockSlot = -1;
         this.heldBlockCount = 0;
         this.heldSlotPlayer = null;
         this.heldSlotWorld = null;
      }
   }

   private void syncHeldBlock() {
      this.refreshHeldBlock();
      if (Utils.nullCheck() && mc.playerController != null) {
         ((IAccessorPlayerControllerMP)mc.playerController).callSyncCurrentPlayItem();
      }
   }

   private void releaseHeldBlock(boolean sync) {
      this.heldBlockSlot = -1;
      this.heldBlockCount = 0;
      this.heldSlotPlayer = null;
      this.heldSlotWorld = null;
      if (sync && Utils.nullCheck() && mc.playerController != null) {
         ((IAccessorPlayerControllerMP)mc.playerController).callSyncCurrentPlayItem();
      }
   }

   public static void retainBlockSlot(Packet<?> packet) {
      if (packet instanceof C09PacketHeldItemChange change) {
         int selected = serverSlot(change.getSlotId());
         if (selected != change.getSlotId()) {
            ((IAccessorHeldItemChange)change).setSlotId(selected);
         }
      }
   }

   public static ItemStack serverHeldItem(ItemStack original) {
      if (suspended()) {
         return original;
      } else {
         Scaffold scaffold = instance;
         if (scaffold != null && scaffold.isEnabled() && Utils.nullCheck()) {
            int slot = serverSlot(mc.thePlayer.inventory.currentItem);
            return scaffold.heldBlockSlot >= 0 && scaffold.heldSlotPlayer == mc.thePlayer && scaffold.heldSlotWorld == mc.theWorld
               ? mc.thePlayer.inventory.getStackInSlot(slot)
               : original;
         } else {
            return original;
         }
      }
   }

   public static boolean retainVisibleSlot(int serverSelected) {
      if (suspended()) {
         return false;
      }

      Scaffold scaffold = instance;
      if (scaffold != null && scaffold.isEnabled() && Utils.nullCheck()) {
         int desired = serverSlot(mc.thePlayer.inventory.currentItem);
         if (scaffold.heldBlockSlot < 0) {
            return false;
         }

         if (serverSelected != desired) {
            mc.thePlayer.sendQueue.addToSendQueue(new C09PacketHeldItemChange(desired));
         }

         return true;
      } else {
         return false;
      }
   }

   public boolean isControllingUse() {
      if (!this.isEnabled()) {
         return false;
      } else if (this.mode.getInput() == 1.0) {
         return this.riseTelly.active();
      } else {
         return this.mode.getInput() == 2.0 ? this.snap.active() : active;
      }
   }

   public boolean isHandlingJump() {
      return this.isEnabled()
         && this.mode.getInput() == 1.0
         && mc.thePlayer != null
         && Utils.isBindDown(mc.gameSettings.keyBindJump)
         && !mc.thePlayer.isInWater()
         && !mc.thePlayer.isInLava()
         && !mc.thePlayer.capabilities.isFlying
         && !mc.thePlayer.isRiding();
   }

   void renderRiseCount(int blocks) {
      countText = blocks + " blocks";
      this.renderBlockCount(240);
   }

   @SubscribeEvent
   public void onRiseRotations(ClientRotationEvent event) {
      if (!AutoBlockin.active && this.isEnabled() && !suspended()) {
         if (this.mode.getInput() == 1.0) {
            this.riseTelly.rotations(event);
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onRiseInput(PrePlayerInputEvent event) {
      if (this.isEnabled() && !suspended()) {
         int mv = this.syncMode();
         if (mv == 1) {
            this.riseTelly.input(event);
         } else if (mv == 2) {
            this.snap.input(event);
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onRiseMovementInput(PrePlayerInputEvent event) {
      if (this.isEnabled() && !suspended()) {
         if (this.mode.getInput() == 1.0) {
            this.riseTelly.correctInput(event);
         } else if (this.mode.getInput() == 2.0) {
            this.snap.correctInput(event);
         }
      }
   }

   @SubscribeEvent
   public void onRiseGui(GuiOpenEvent event) {
      if (event.gui != null && this.isEnabled()) {
         if (this.mode.getInput() == 1.0) {
            this.riseTelly.pause();
         } else if (this.mode.getInput() == 2.0) {
            this.snap.pause();
         }
      }
   }

   @SubscribeEvent(receiveCanceled = true)
   public void onRiseRightClick(RightClickMouseEvent event) {
      if (this.isEnabled() && !suspended()) {
         if ((this.mode.getInput() != 1.0 || !this.riseTelly.active()) && (this.mode.getInput() != 2.0 || !this.snap.active())) {
            if (this.mode.getInput() == 0.0) {
               updateDoubleSneakState();
               if (avoidDoubleSneaking.isToggled() && !allowDoubleSneakClick) {
                  event.setCanceled(true);
               }
            }
         } else {
            event.setCanceled(true);
         }
      }
   }

   private static void releaseKey(KeyBinding binding) {
      KeyBinding.setKeyBindState(binding.getKeyCode(), false);
   }

   private static void clearState() {
      cancelSneak();
      active = false;
      fastEnabled = false;
      rightHeld = false;
      disablingModule = false;
      keptY = -1;
      speedKeptY = false;
      lastPlaced = null;
      aimPitch = 100.0F;
      placedCount = 0;
      pausedTicks = 0;
      airBelowTicks = 0;
      jumpState = 0;
      delay = 0;
      legitTicks = 0;
      stoppedAt = 0L;
      startedAt = 0L;
      placedAt = 0L;
      originalSlot = -1;
      sentCloseWindow = false;
      sentUseOrDig = false;
      smoothSnap = false;
      sneakQueued = false;
      hasSwapped = false;
      smoothYaw = null;
      sessionPlayer = null;
      countText = null;
      placed.clear();

      for (Scaffold.Rotation value : Scaffold.Rotation.values()) {
         value.onDisable();
      }

      for (Scaffold.FastScaffold value : Scaffold.FastScaffold.values()) {
         value.state = value.ticks = 0;
         value.height = 0.0;
      }

      lastFastScaffold = Scaffold.FastScaffold.Disabled;
      Tower.reset();
   }

   public float getPosX() {
      this.syncPosition();
      return this.posX;
   }

   public float getPosY() {
      this.syncPosition();
      return this.posY;
   }

   public float getRelativePosX() {
      this.syncPosition();
      return this.relativePosX;
   }

   public float getRelativePosY() {
      this.syncPosition();
      return this.relativePosY;
   }

   public void setRelativePosition(float normalizedX, float normalizedY) {
      this.relativePosX = normalizedX;
      this.relativePosY = normalizedY;
      this.syncPosition();
   }

   public void setAbsolutePosition(float absoluteX, float absoluteY) {
      this.setAbsolutePosition(absoluteX, absoluteY, new ScaledResolution(mc));
   }

   public void setAbsolutePosition(float absoluteX, float absoluteY, ScaledResolution resolution) {
      this.posX = absoluteX;
      this.posY = absoluteY;
      int w = Math.max(1, resolution.getScaledWidth());
      int h = Math.max(1, resolution.getScaledHeight());
      this.relativePosX = absoluteX / w;
      this.relativePosY = absoluteY / h;
   }

   public void resetPosition() {
      this.relativePosX = Float.NaN;
      this.relativePosY = Float.NaN;
      this.posX = Float.NaN;
      this.posY = Float.NaN;
      this.syncPosition();
   }

   private void syncPosition() {
      this.syncPosition(new ScaledResolution(mc));
   }

   private void syncPosition(ScaledResolution resolution) {
      int w = Math.max(1, resolution.getScaledWidth());
      int h = Math.max(1, resolution.getScaledHeight());
      if (Float.isNaN(this.relativePosX) || Float.isNaN(this.relativePosY)) {
         if (Float.isNaN(this.posX) || Float.isNaN(this.posY)) {
            this.posX = w / 2.0F + 9.0F;
            this.posY = h / 2.0F - mc.fontRendererObj.FONT_HEIGHT / 2.0F + 1.0F;
         }

         this.relativePosX = this.posX / w;
         this.relativePosY = this.posY / h;
      }

      this.posX = this.relativePosX * w;
      this.posY = this.relativePosY * h;
   }

   private void renderBlockCount(int alpha) {
      this.renderBlockCount(alpha, false);
   }

   private void renderBlockCount(int alpha, boolean editing) {
      int blocks = this.getTotalBlocks();
      if (editing && blocks == 0) {
         blocks = 64;
      }

      String color = "§";
      if (blocks <= 5) {
         color = color + "c";
      } else if (blocks <= 15) {
         color = color + "6";
      } else if (blocks <= 25) {
         color = color + "e";
      } else {
         color = "";
      }

      int colorAlpha = Utils.mergeAlpha(-1, alpha);
      ScaledResolution scaledResolution = new ScaledResolution(mc);
      this.syncPosition(scaledResolution);
      GlStateManager.pushMatrix();
      GlStateManager.enableBlend();
      GlStateManager.blendFunc(770, 771);
      mc.fontRendererObj.drawStringWithShadow(color + blocks + " §rblock" + (blocks == 1 ? "" : "s"), this.posX, this.posY, colorAlpha);
      GlStateManager.disableBlend();
      GlStateManager.popMatrix();
   }

   private class EditScreen extends GuiScreen {
      private GuiButton resetBtn;
      private boolean dragging;
      private float actualX;
      private float actualY;
      private float lastActualX;
      private float lastActualY;
      private int lastMouseX;
      private int lastMouseY;

      EditScreen() {
      }

      @Override
      public void initGui() {
         super.initGui();
         this.buttonList.add(this.resetBtn = new GuiButton(1, this.width - 90, this.height - 25, 85, 20, "Reset position"));
         Scaffold.this.syncPosition(new ScaledResolution(this.mc));
         this.actualX = Scaffold.this.posX;
         this.actualY = Scaffold.this.posY;
      }

      @Override
      public void drawScreen(int mouseX, int mouseY, float partialTicks) {
         ScaledResolution resolution = new ScaledResolution(this.mc);
         if (!this.dragging) {
            Scaffold.this.syncPosition(resolution);
            this.actualX = Scaffold.this.posX;
            this.actualY = Scaffold.this.posY;
         }

         drawRect(0, 0, this.width, this.height, -1308622848);
         Scaffold.this.setAbsolutePosition(this.actualX, this.actualY, resolution);
         Scaffold.this.renderBlockCount(255, true);
         this.actualX = Scaffold.this.posX;
         this.actualY = Scaffold.this.posY;
         String message = "Edit the position by dragging.";
         int textX = resolution.getScaledWidth() / 2 - this.fontRendererObj.getStringWidth(message) / 2;
         int textY = resolution.getScaledHeight() / 2 - 20;
         RenderUtils.drawColoredString(message, '-', textX, textY, 2L, 0L, true, this.mc.fontRendererObj);
         super.drawScreen(mouseX, mouseY, partialTicks);
      }

      @Override
      protected void mouseClickMove(int mouseX, int mouseY, int button, long timeSinceLastClick) {
         super.mouseClickMove(mouseX, mouseY, button, timeSinceLastClick);
         if (button == 0) {
            if (this.dragging) {
               this.actualX = this.lastActualX + (mouseX - this.lastMouseX);
               this.actualY = this.lastActualY + (mouseY - this.lastMouseY);
            } else {
               int blocks = Scaffold.this.getTotalBlocks();
               if (blocks == 0) {
                  blocks = 64;
               }

               String text = blocks + " block" + (blocks == 1 ? "" : "s");
               int textWidth = this.fontRendererObj.getStringWidth(text);
               int textHeight = this.fontRendererObj.FONT_HEIGHT;
               float minX = Scaffold.this.posX - 2.0F;
               float minY = Scaffold.this.posY - 2.0F;
               float maxX = Scaffold.this.posX + textWidth + 2.0F;
               float maxY = Scaffold.this.posY + textHeight + 2.0F;
               if (mouseX >= minX && mouseX <= maxX && mouseY >= minY && mouseY <= maxY) {
                  this.dragging = true;
                  this.lastMouseX = mouseX;
                  this.lastMouseY = mouseY;
                  this.lastActualX = this.actualX;
                  this.lastActualY = this.actualY;
               }
            }
         }
      }

      @Override
      protected void mouseReleased(int mouseX, int mouseY, int state) {
         super.mouseReleased(mouseX, mouseY, state);
         if (state == 0) {
            this.dragging = false;
         }
      }

      @Override
      public void actionPerformed(GuiButton button) {
         if (button == this.resetBtn) {
            Scaffold.this.resetPosition();
            this.actualX = Scaffold.this.posX;
            this.actualY = Scaffold.this.posY;
         }
      }

      @Override
      public boolean doesGuiPauseGame() {
         return false;
      }
   }

   public enum FastScaffold {
      Disabled(false, false, false),
      Vanilla(true, false, false),
      Constant_A(true, false, false),
      Constant_B(false, false, false),
      Float_A(true, false, false),
      Float_B(true, false, false),
      Jump_A(false, true, false),
      Jump_B(false, true, false),
      Jump_C(true, true, false),
      Jump_D(true, true, false),
      Keep_Y_A(false, false, true),
      Keep_Y_B(false, false, true),
      Side(true, false, false);

      public final boolean sprint;
      public final boolean jump;
      public final boolean keepY;
      public int state;
      public int ticks;
      public double height;

      FastScaffold(boolean sprint, boolean jump, boolean keepY) {
         this.sprint = sprint;
         this.jump = jump;
         this.keepY = keepY;
      }

      public boolean canSprint() {
         if (!this.canFastScaffold()) {
            return Scaffold.mc.thePlayer.ticksExisted == Scaffold.startTick && Scaffold.jumpState == 2
               ? false
               : ModuleManager.movementFix != null && ModuleManager.movementFix.isEnabled();
         } else if (!Scaffold.legitMotion.isToggled() || !this.jump && !this.keepY) {
            return !this.sprint ? false : this != Side || this.ticks != -1;
         } else {
            return Scaffold.legitTicks > 0;
         }
      }

      public void onEnable() {
         Scaffold.enableTick = Scaffold.mc.thePlayer.ticksExisted;
         this.state = 0;
         if (this == Float_A) {
            if (Scaffold.mc.thePlayer.onGround) {
               this.ticks = 1;
               Scaffold.delay = 1;
               if (Scaffold.mc.thePlayer.motionY == -0.0784000015258789) {
                  PlayerUtils.jump();
               }

               Scaffold.keptY = (int)Math.floor(Scaffold.mc.thePlayer.posY) - 1;
            }
         } else if (this == Jump_B || this == Jump_C) {
            this.height = 2.2;
         } else if (this == Jump_D) {
            this.height = 2.5;
         } else if (this == Side) {
            this.ticks = 4;
         }
      }

      public boolean canFastScaffold() {
         if (!Scaffold.active || this == Disabled) {
            return false;
         }

         if (!Tower.towering && !PlayerUtils.jumpKeyDown()) {
            if (this != Float_A) {
               if (!PlayerUtils.isMoving() || Scaffold.mc.thePlayer.isSneaking()) {
                  return false;
               }

               if (this.sprint && !this.jump && !PlayerUtils.direction().forward) {
                  return false;
               }
            }

            return this == Side ? !PlayerUtils.isDiagonal() : true;
         } else {
            return false;
         }
      }

      public void onDisable(boolean disabling) {
         if (this.jump || this.keepY) {
            Scaffold.keptY = -1;
         }

         if (this.jump && !disabling && !Tower.towering && Tower.slowedTicks.getInput() > 0.0) {
            MoveUtils.setSpeed(0.05);
         }

         if (this == Float_A) {
            if (Scaffold.disablingModule) {
               if (Scaffold.mc.thePlayer.onGround && PlayerUtils.isAirBelow()) {
                  PlayerUtils.jump();
               }

               if (Scaffold.rotation != Scaffold.Rotation.Offset) {
                  Scaffold.multiplyMotion(0.58, false);
               }
            }
         } else if (this == Float_B && Scaffold.disablingModule) {
            Scaffold.multiplyMotion(0.85, false);
         }

         this.ticks = 0;
      }
   }

   public enum MultiPlace {
      Disabled,
      _1_extra,
      _2_extra;
   }

   public enum Rotation {
      None,
      Strict,
      Smooth,
      Simple,
      Lazy,
      Offset,
      Perfect_Brute;

      public float side;
      public float sideJitter;
      public float groundSide;

      public void onDisable() {
         this.groundSide = 0.0F;
         this.sideJitter = 0.0F;
         this.side = 0.0F;
      }
   }
}
