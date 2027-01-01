package keystrokesmod.module.impl.network;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import java.util.Collections;
import java.util.Random;
import java.util.Set;
import java.util.WeakHashMap;
import keystrokesmod.Raven;
import keystrokesmod.event.AttackEvent;
import keystrokesmod.event.GameTickEvent;
import keystrokesmod.event.PostUpdateEvent;
import keystrokesmod.event.PrePlayerInteractEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.lag.api.EnumLagDirection;
import keystrokesmod.lag.api.LagRequest;
import keystrokesmod.lag.timeout.ModuleBackedTimeout;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.combat.Autoblock;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.CombatTargeting;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.client.C0BPacketEntityAction.Action;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import org.lwjgl.opengl.GL11;

public class LagRange extends Module {
   private static final double MINIMUM_DISTANCE_SQ = 9.0;
   private static final long INDICATOR_INTERP_MS = 80L;
   private static final double POS_EPS = 1.0E-6;
   private static final String[] MODES = new String[]{"Raven", "Slinky"};
   private static final int MODE_SLINKY = 1;
   private static final double SLINKY_TARGET_SEARCH_SQ = 225.0;
   private static final float SLINKY_RADIUS_MIN = 10.0F;
   private static final float SLINKY_RADIUS_MAX = 15.0F;
   private static final double SLINKY_RADIUS_PERIOD = 10.0;
   private static final int SLINKY_POTION_COOLDOWN = 15;
   private final SliderSetting mode;
   private final SliderSetting range;
   private final SliderSetting maximumDelay;
   private final ButtonSetting ignoreTeammates;
   private final ButtonSetting sprintReset;
   private final ButtonSetting blockSword;
   private final ButtonSetting usedSplashPotion;
   private final ButtonSetting holdingWeapon;
   private final ButtonSetting realPositionIndicator;
   private final ButtonSetting showInFirstPerson;
   private final ColorSetting indicatorColor;
   private final SliderSetting indicatorLineWidth;
   private final ButtonSetting indicatorFilled;
   private EntityPlayer currentTarget;
   private double lastDistSq = -1.0;
   private boolean isLagging;
   private int lastSelfHurtTime;
   private int lastTargetHurtTime;
   private int hitMarkedEntityId;
   private boolean lastSprintState;
   private boolean lastBlockingState;
   private LagRequest outboundLag;
   private int activeMode = -1;
   private boolean slinkyActive;
   private boolean slinkyApproaching;
   private boolean slinkyFlushMovement;
   private int slinkyPotionCooldown;
   private Vec3 slinkyTargetPosition;
   private double slinkyRadiusTimestamp = Double.NEGATIVE_INFINITY;
   private float slinkyRadiusLeft;
   private float slinkyRadiusRight;
   private final Random slinkyRandom = new Random();
   private final Set<Packet<?>> slinkySeenPackets = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
   private Vec3 indicatorInterpFrom;
   private Vec3 indicatorInterpTo;
   private long indicatorInterpStartMs;

   public LagRange() {
      super("Lag Range", category.network);
      this.liteModule = true;
      this.registerSetting(this.mode = new SliderSetting("Mode", 0, MODES));
      this.registerSetting(this.range = new SliderSetting("Range", 6.0, 3.0, 10.0, 0.1));
      this.registerSetting(this.maximumDelay = new SliderSetting("Maximum delay", "ms", 200.0, 50.0, 1000.0, 10.0));
      this.registerSetting(this.ignoreTeammates = new ButtonSetting("Ignore teammates", true));
      this.registerSetting(new DescriptionSetting("Flush conditions"));
      this.registerSetting(this.sprintReset = new ButtonSetting("Sprint reset", true));
      this.registerSetting(this.blockSword = new ButtonSetting("Block sword", true));
      this.registerSetting(this.usedSplashPotion = new ButtonSetting("Used splash potion", true));
      this.registerSetting(new DescriptionSetting("Indicator"));
      this.registerSetting(this.realPositionIndicator = new ButtonSetting("Real position indicator", true));
      this.registerSetting(this.showInFirstPerson = new ButtonSetting("Show in first person", false));
      this.registerSetting(this.indicatorColor = new ColorSetting("Indicator color", 255, 0, 0, 100));
      this.registerSetting(this.indicatorLineWidth = new SliderSetting("Indicator line width", 2.0, 1.0, 5.0, 0.5));
      this.registerSetting(this.indicatorFilled = new ButtonSetting("Indicator filled", false));
      this.registerSetting(new DescriptionSetting("Conditions"));
      this.registerSetting(this.holdingWeapon = new ButtonSetting("Holding a weapon", true));
      this.closetModule = true;
      this.guiUpdate();
   }

   @Override
   public void guiUpdate() {
      boolean input = (int)this.mode.getInput() == 1;
      this.range.setVisible(!input, this);
      this.blockSword.setVisible(!input, this);
      if (this.isEnabled()) {
         this.syncMode();
      }
   }

   @Override
   public void onEnable() {
      this.activeMode = (int)this.mode.getInput();
      this.resetState();
   }

   @Override
   public void onDisable() {
      this.flushLag();
      this.resetState();
      this.activeMode = -1;
   }

   private boolean syncMode() {
      int input = (int)this.mode.getInput();
      if (input != this.activeMode) {
         this.flushLag();
         this.resetState();
         this.activeMode = input;
      }

      return input == 1;
   }

   @Override
   public String getInfo() {
      return (int)this.maximumDelay.getInput() + "ms";
   }

   public Vec3 getLagRangePosition() {
      return !this.isLagging ? null : Raven.lagHandler.getLastReleasedServerPosition();
   }

   public EntityPlayer getLagRangeTarget() {
      return this.isLagging && this.currentTarget != null && !this.currentTarget.isDead ? this.currentTarget : null;
   }

   @SubscribeEvent
   public void onPrePlayerInteract(PrePlayerInteractEvent e) {
      if (this.syncMode()) {
         if (this.isLagging) {
            Raven.lagHandler.releaseExpiredPackets(EnumLagDirection.OUTBOUND, (long)this.maximumDelay.getInput());
         }
      } else if (Utils.nullCheck() && !mc.thePlayer.isDead && mc.theWorld != null) {
         if (ModuleManager.bedAura != null && ModuleManager.bedAura.isActivelyMining()) {
            if (this.isLagging) {
               this.flushLag();
            }
         } else {
            Autoblock autoblock = (Autoblock)ModuleManager.getModule(Autoblock.class);
            if (autoblock != null && autoblock.isActive()) {
               if (this.isLagging) {
                  this.flushLag();
               }
            } else {
               double rangeSq = this.range.getInput() * this.range.getInput();
               boolean moving = this.isMoving();
               EntityPlayer nextTarget = CombatTargeting.findTarget(rangeSq, this.ignoreTeammates.isToggled());
               if (!this.sameTarget(nextTarget)) {
                  if (this.isLagging) {
                     this.flushLag();
                  }

                  this.lastDistSq = -1.0;
                  this.hitMarkedEntityId = -1;
                  this.lastTargetHurtTime = nextTarget != null ? nextTarget.hurtTime : 0;
               }

               this.currentTarget = nextTarget;
               if (this.currentTarget != null) {
                  double distSq = RotationUtils.distanceSqFromEyeToClosestOnAABB(this.currentTarget);
                  if (this.isLagging) {
                     if (distSq > rangeSq) {
                        this.flushLag();
                        this.lastDistSq = distSq;
                        this.hitMarkedEntityId = -1;
                        this.lastTargetHurtTime = this.currentTarget.hurtTime;
                        return;
                     }

                     if (this.lastDistSq >= 0.0 && distSq >= this.lastDistSq) {
                        boolean hitHold = this.hitMarkedEntityId == this.currentTarget.getEntityId() && distSq <= 9.0 && mc.thePlayer.hurtTime == 0;
                        if (!hitHold) {
                           this.flushLag();
                           this.lastDistSq = distSq;
                           this.lastTargetHurtTime = this.currentTarget.hurtTime;
                           return;
                        }
                     }

                     int hurtTime = mc.thePlayer.hurtTime;
                     if (hurtTime > this.lastSelfHurtTime) {
                        this.flushLag();
                        this.hitMarkedEntityId = -1;
                        this.lastSelfHurtTime = hurtTime;
                        this.lastDistSq = distSq;
                        this.lastTargetHurtTime = this.currentTarget.hurtTime;
                        return;
                     }

                     this.lastSelfHurtTime = hurtTime;
                     Raven.lagHandler.releaseExpiredPackets(EnumLagDirection.OUTBOUND, (long)this.maximumDelay.getInput());
                     if (this.holdingWeapon.isToggled() && !Utils.holdingWeapon()) {
                        this.flushLag();
                        this.lastDistSq = distSq;
                        this.lastTargetHurtTime = this.currentTarget.hurtTime;
                        return;
                     }

                     if (this.sprintReset.isToggled()) {
                        boolean sprintingNow = mc.thePlayer.isSprinting();
                        if (sprintingNow && !this.lastSprintState) {
                           this.flushLag();
                           this.lastSprintState = sprintingNow;
                           this.lastDistSq = distSq;
                           this.lastTargetHurtTime = this.currentTarget.hurtTime;
                           return;
                        }

                        this.lastSprintState = sprintingNow;
                     }

                     if (this.blockSword.isToggled()) {
                        boolean blockingNow = mc.thePlayer.isBlocking();
                        if (blockingNow && !this.lastBlockingState) {
                           this.flushLag();
                           this.lastBlockingState = blockingNow;
                           this.lastDistSq = distSq;
                           this.lastTargetHurtTime = this.currentTarget.hurtTime;
                           return;
                        }

                        this.lastBlockingState = blockingNow;
                     }

                     if (this.usedSplashPotion.isToggled() && mc.thePlayer.isUsingItem()) {
                        ItemStack held = mc.thePlayer.getHeldItem();
                        if (held != null && held.getItem() instanceof ItemPotion && ItemPotion.isSplash(held.getMetadata())) {
                           this.flushLag();
                           this.lastDistSq = distSq;
                           this.lastTargetHurtTime = this.currentTarget.hurtTime;
                           return;
                        }
                     }

                     this.lastDistSq = distSq;
                     this.lastTargetHurtTime = this.currentTarget.hurtTime;
                     return;
                  }

                  int hurtTime = mc.thePlayer.hurtTime;
                  if (hurtTime > this.lastSelfHurtTime) {
                     this.hitMarkedEntityId = -1;
                  }

                  this.lastSelfHurtTime = hurtTime;
                  this.lastSprintState = mc.thePlayer.isSprinting();
                  this.lastBlockingState = mc.thePlayer.isBlocking();
                  if (hurtTime == 0 && this.lastTargetHurtTime == 0 && this.currentTarget.hurtTime > 0) {
                     this.hitMarkedEntityId = this.currentTarget.getEntityId();
                  }

                  this.lastTargetHurtTime = this.currentTarget.hurtTime;
                  boolean closing = this.lastDistSq >= 0.0 && distSq < this.lastDistSq;
                  boolean outsideMinDist = distSq > 9.0;
                  boolean weaponOk = !this.holdingWeapon.isToggled() || Utils.holdingWeapon();
                  boolean hitMarkedHere = this.hitMarkedEntityId == this.currentTarget.getEntityId();
                  boolean hitStart = hitMarkedHere && distSq <= 9.0 && hurtTime == 0 && moving && weaponOk;
                  this.lastDistSq = distSq;
                  if (hurtTime == 0 && weaponOk && moving && (closing && outsideMinDist || hitStart)) {
                     this.startLag();
                  }
               } else {
                  if (this.isLagging) {
                     this.flushLag();
                  }

                  this.lastDistSq = -1.0;
                  this.hitMarkedEntityId = -1;
                  this.lastTargetHurtTime = 0;
               }
            }
         }
      } else {
         if (this.isLagging) {
            this.flushLag();
         }

         this.resetState();
      }
   }

   @SubscribeEvent
   public void onAttackEvent(AttackEvent e) {
      if (e.attacker == mc.thePlayer) {
         if (this.syncMode()) {
            if (this.slinkyActive && this.currentTarget != null && this.currentTarget.hurtTime < 5) {
               this.flushLag();
               this.slinkyFlushMovement = true;
            }
         } else {
            if (this.isLagging) {
               this.flushLag();
            }
         }
      }
   }

   @SubscribeEvent
   public void onSendPacket(SendPacketEvent sendPacketEvent) {
      if (this.syncMode() && Utils.nullCheck() && !sendPacketEvent.isCanceled() && mc.isCallingFromMinecraftThread()) {
         Packet packet = sendPacketEvent.getPacket();
         if (this.slinkySeenPackets.add(packet)) {
            if (this.isLagging) {
               Raven.lagHandler.releaseExpiredPackets(EnumLagDirection.OUTBOUND, (long)this.maximumDelay.getInput());
            }

            if (packet instanceof C0BPacketEntityAction) {
               if (this.sprintReset.isToggled() && this.slinkyActive && ((C0BPacketEntityAction)packet).getAction() == Action.STOP_SPRINTING) {
                  this.flushLag();
                  this.slinkyFlushMovement = true;
               }
            } else if (packet instanceof C03PacketPlayer c03PacketPlayer) {
               if (this.slinkyActive && c03PacketPlayer.isMoving()) {
                  Vec3 lastReleasedServerPosition = Raven.lagHandler.getLastReleasedServerPosition();
                  Vec3 vec3 = new Vec3(c03PacketPlayer.getPositionX(), c03PacketPlayer.getPositionY(), c03PacketPlayer.getPositionZ());
                  this.slinkyApproaching = lastReleasedServerPosition != null
                     && this.slinkyTargetPosition != null
                     && this.slinkyTargetPosition.squareDistanceTo(lastReleasedServerPosition) > this.slinkyTargetPosition.squareDistanceTo(vec3);
               }

               if (this.slinkyFlushMovement) {
                  this.slinkyFlushMovement = false;
               } else {
                  if (this.isLagging && !this.slinkyApproaching) {
                     this.flushLag();
                  } else if (!this.isLagging && this.slinkyActive && this.slinkyApproaching) {
                     this.startLag();
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent
   public void onPostUpdate(PostUpdateEvent postUpdateEvent) {
      if (this.syncMode()) {
         if (Utils.nullCheck()
            && !mc.thePlayer.isDead
            && mc.currentScreen == null
            && mc.inGameHasFocus
            && (!this.holdingWeapon.isToggled() || Utils.holdingWeapon())
            && (ModuleManager.bedAura == null || !ModuleManager.bedAura.isActivelyMining())) {
            Autoblock module = (Autoblock)ModuleManager.getModule(Autoblock.class);
            if (module != null && module.isActive()) {
               this.slinkyReject();
            } else {
               if (this.usedSplashPotion.isToggled()) {
                  ItemStack heldItem = mc.thePlayer.getHeldItem();
                  if (heldItem != null && heldItem.getItem() instanceof ItemPotion && ItemPotion.isSplash(heldItem.getMetadata())) {
                     this.slinkyPotionCooldown = 15;
                     this.slinkyReject();
                     return;
                  }

                  if (this.slinkyPotionCooldown > 0) {
                     this.slinkyPotionCooldown--;
                     this.slinkyReject();
                     return;
                  }
               }

               EntityPlayer target = CombatTargeting.findTarget(225.0, this.ignoreTeammates.isToggled());
               if (target == null) {
                  this.slinkyReject();
               } else {
                  double amount = this.slinkyRadius();
                  if (RotationUtils.distanceSqFromEyeToClosestOnAABB(target) > amount * amount) {
                     this.slinkyReject();
                  } else {
                     this.currentTarget = target;
                     this.slinkyActive = true;
                     this.slinkyTargetPosition = new Vec3(target.serverPosX / 32.0, target.serverPosY / 32.0, target.serverPosZ / 32.0);
                     if (this.isLagging) {
                        Raven.lagHandler.releaseExpiredPackets(EnumLagDirection.OUTBOUND, (long)this.maximumDelay.getInput());
                     } else if (this.slinkyApproaching && !this.slinkyFlushMovement) {
                        this.startLag();
                     }
                  }
               }
            }
         } else {
            this.slinkyReject();
         }
      }
   }

   @SubscribeEvent
   public void onRenderTick(RenderTickEvent renderTickEvent) {
      if (renderTickEvent.phase == Phase.START && this.isLagging && this.activeMode == 1 && Utils.nullCheck()) {
         Raven.lagHandler.releaseExpiredPackets(EnumLagDirection.OUTBOUND, (long)this.maximumDelay.getInput());
      }
   }

   private void slinkyReject() {
      this.flushLag();
      this.slinkyActive = false;
      this.slinkyFlushMovement = false;
   }

   private float slinkyRadius() {
      double amount = System.nanoTime() / 1.0E9;
      if (amount > this.slinkyRadiusTimestamp + 10.0) {
         this.slinkyRadiusTimestamp = amount;
         if (this.slinkyRadiusLeft == 0.0F && this.slinkyRadiusRight == 0.0F) {
            do {
               this.slinkyRadiusLeft = this.slinkyRandom.nextFloat();
               this.slinkyRadiusRight = this.slinkyRandom.nextFloat();
            } while (Math.abs(this.slinkyRadiusLeft - this.slinkyRadiusRight) < 0.2F);
         } else {
            this.slinkyRadiusLeft = this.slinkyRadiusRight;

            do {
               this.slinkyRadiusRight = this.slinkyRandom.nextFloat();
            } while (Math.abs(this.slinkyRadiusLeft - this.slinkyRadiusRight) < 0.2F);
         }
      }

      double amount2 = (amount - this.slinkyRadiusTimestamp) / 10.0;
      double amount3 = (this.slinkyRadiusRight - this.slinkyRadiusLeft) * amount2 + this.slinkyRadiusLeft;
      return (float)(5.0 * amount3 + 10.0);
   }

   @SubscribeEvent
   public void onGameTick(GameTickEvent e) {
      if (mc.currentScreen != null) {
         if (this.isLagging) {
            this.flushLag();
         }

         this.resetState();
      }
   }

   @SubscribeEvent
   public void onRenderWorld(RenderWorldLastEvent e) {
      if (Utils.nullCheck()) {
         if (!this.isLagging) {
            this.clearIndicatorInterp();
         } else if (this.realPositionIndicator.isToggled()) {
            if (mc.gameSettings.thirdPersonView != 0 || this.showInFirstPerson.isToggled()) {
               Vec3 delayedPos = Raven.lagHandler.getLastReleasedServerPosition();
               if (delayedPos == null) {
                  this.clearIndicatorInterp();
               } else {
                  long nowMs = System.currentTimeMillis();
                  if (this.indicatorInterpTo == null) {
                     this.indicatorInterpFrom = delayedPos;
                     this.indicatorInterpTo = delayedPos;
                     this.indicatorInterpStartMs = nowMs;
                  } else if (serverPosChanged(delayedPos, this.indicatorInterpTo)) {
                     double te = Math.min(1.0, (nowMs - this.indicatorInterpStartMs) / 80.0);
                     this.indicatorInterpFrom = lerpVec3(this.indicatorInterpFrom, this.indicatorInterpTo, te);
                     this.indicatorInterpTo = delayedPos;
                     this.indicatorInterpStartMs = nowMs;
                  }

                  double t = Math.min(1.0, (nowMs - this.indicatorInterpStartMs) / 80.0);
                  Vec3 drawPos = lerpVec3(this.indicatorInterpFrom, this.indicatorInterpTo, t);
                  double viewX = mc.getRenderManager().viewerPosX;
                  double viewY = mc.getRenderManager().viewerPosY;
                  double viewZ = mc.getRenderManager().viewerPosZ;
                  float halfW = mc.thePlayer.width / 2.0F;
                  float height = mc.thePlayer.height;
                  AxisAlignedBB worldBox = new AxisAlignedBB(
                     drawPos.xCoord - halfW, drawPos.yCoord, drawPos.zCoord - halfW, drawPos.xCoord + halfW, drawPos.yCoord + height, drawPos.zCoord + halfW
                  );
                  Vec3 cameraPos = Utils.getCameraPos(e.partialTicks);
                  if (!worldBox.isVecInside(cameraPos)) {
                     AxisAlignedBB box = worldBox.offset(-viewX, -viewY, -viewZ);
                     float r = this.indicatorColor.getRed() / 255.0F;
                     float g = this.indicatorColor.getGreen() / 255.0F;
                     float b = this.indicatorColor.getBlue() / 255.0F;
                     float a = this.indicatorColor.getAlpha() / 255.0F;
                     GL11.glPushMatrix();
                     GlStateManager.enableBlend();
                     GlStateManager.disableTexture2D();
                     GlStateManager.disableDepth();
                     GlStateManager.depthMask(false);
                     GL11.glBlendFunc(770, 771);
                     if (this.indicatorFilled.isToggled()) {
                        RenderUtils.drawBoundingBox(box, r, g, b, a);
                     }

                     GL11.glLineWidth((float)this.indicatorLineWidth.getInput());
                     GL11.glColor4f(r, g, b, a);
                     RenderGlobal.drawSelectionBoundingBox(box);
                     GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                     GlStateManager.enableDepth();
                     GlStateManager.depthMask(true);
                     GlStateManager.enableTexture2D();
                     GlStateManager.disableBlend();
                     GL11.glPopMatrix();
                  }
               }
            }
         }
      }
   }

   private void startLag() {
      this.outboundLag = new LagRequest(EnumLagDirection.ONLY_OUTBOUND, new ModuleBackedTimeout(this));
      Raven.lagHandler.requestLag(this.outboundLag);
      this.isLagging = true;
   }

   private void flushLag() {
      if (this.isLagging) {
         if (this.outboundLag != null) {
            this.outboundLag.getTimeout().forceTimeOut();
            this.outboundLag = null;
         }

         this.isLagging = false;
         this.clearIndicatorInterp();
      }
   }

   private void resetState() {
      this.currentTarget = null;
      this.lastDistSq = -1.0;
      this.isLagging = false;
      this.lastSelfHurtTime = 0;
      this.lastTargetHurtTime = 0;
      this.hitMarkedEntityId = -1;
      this.lastSprintState = false;
      this.lastBlockingState = false;
      this.outboundLag = null;
      this.slinkyActive = false;
      this.slinkyApproaching = false;
      this.slinkyFlushMovement = false;
      this.slinkyPotionCooldown = 0;
      this.slinkyTargetPosition = null;
      this.slinkySeenPackets.clear();
      this.clearIndicatorInterp();
   }

   private void clearIndicatorInterp() {
      this.indicatorInterpFrom = null;
      this.indicatorInterpTo = null;
      this.indicatorInterpStartMs = 0L;
   }

   private static boolean serverPosChanged(Vec3 a, Vec3 b) {
      return Math.abs(a.xCoord - b.xCoord) > 1.0E-6 || Math.abs(a.yCoord - b.yCoord) > 1.0E-6 || Math.abs(a.zCoord - b.zCoord) > 1.0E-6;
   }

   private static Vec3 lerpVec3(Vec3 from, Vec3 to, double t) {
      if (t <= 0.0) {
         return from;
      } else {
         return t >= 1.0
            ? to
            : new Vec3(from.xCoord + (to.xCoord - from.xCoord) * t, from.yCoord + (to.yCoord - from.yCoord) * t, from.zCoord + (to.zCoord - from.zCoord) * t);
      }
   }

   private boolean sameTarget(EntityPlayer nextTarget) {
      return this.currentTarget != null && nextTarget != null ? this.currentTarget.getEntityId() == nextTarget.getEntityId() : this.currentTarget == nextTarget;
   }

   private boolean isMoving() {
      return mc.thePlayer.moveForward != 0.0F || mc.thePlayer.moveStrafing != 0.0F;
   }
}
