package keystrokesmod.module.impl.minigames;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.AttackEntityEvent;
import io.github.raveninjection.client.event.game.ClientChatReceivedEvent;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import keystrokesmod.event.GameTickEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.grinder.GrinderControl;
import keystrokesmod.utility.grinder.GrinderNavigator;
import keystrokesmod.utility.grinder.GrinderTargeting;
import keystrokesmod.utility.grinder.PitWorld;
import keystrokesmod.utility.grinder.GrinderTargeting.Options;
import keystrokesmod.utility.grinder.GrinderTargeting.Priority;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public class AutoGrinder extends Module {
   private static final Pattern STREAK = Pattern.compile("^Streak:\\s*([0-9,]+)\\s*$");
   private static final String[] COMBAT_MODES = new String[]{"Clicker", "KillAura"};
   private static final String[] CONFIGS = new String[]{"Iron", "Diamond", "Mystics"};
   private static final String[] PRIORITIES = new String[]{"Yaw", "Health", "Health only hittable", "Highest health", "Hurt time"};
   private static final long[] STUCK_TIMEOUT = new long[]{1250L, 2000L, 2000L};
   private static final boolean[] EMERGENCY_OOF = new boolean[]{true, true, false};
   private static final boolean[] PAUSE_AFTER_SPAWN = new boolean[]{false, true, true};
   private final SliderSetting combatMode = new SliderSetting("Combat mode", 0, COMBAT_MODES);
   private final SliderSetting clickerCps = new SliderSetting("Clicker CPS", 12.0, 1.0, 20.0, 1.0);
   private final SliderSetting config = new SliderSetting("Config", 0, CONFIGS);
   private final SliderSetting priority = new SliderSetting("Target priority", 2, PRIORITIES);
   private final SliderSetting attackRange = new SliderSetting("Attack range", 3.7, 1.0, 6.0, 0.1);
   private final SliderSetting maxPitRange = new SliderSetting("Max target PIT range", 12.0, 0.0, 128.0, 1.0);
   private final SliderSetting switchDelay = new SliderSetting("Target switch delay", "ms", 1000.0, 0.0, 10000.0, 50.0);
   private final SliderSetting fov = new SliderSetting("FOV", 180.0, 120.0, 180.0, 10.0);
   private final SliderSetting yawSpeed = new SliderSetting("Yaw speed", 40.0, 1.0, 100.0, 1.0);
   private final SliderSetting pitchSpeed = new SliderSetting("Pitch speed", 20.0, 1.0, 100.0, 1.0);
   private final SliderSetting jumpChance = new SliderSetting("Jump chance per tick", "%", 75.0, 0.0, 100.0, 1.0);
   private final SliderSetting strafeChance = new SliderSetting("Strafe chance per tick", "%", 10.0, 0.0, 100.0, 1.0);
   private final SliderSetting afkChance = new SliderSetting("AFK chance on spawn", "%", 7.0, 0.0, 100.0, 1.0);
   private final ButtonSetting dropDown = new ButtonSetting("Drop down", true);
   private final ButtonSetting ignoreFriends = new ButtonSetting("Ignore friends", true);
   private final ButtonSetting ignoreDiamonds = new ButtonSetting("Ignore diamonds", false);
   private final ButtonSetting diamondIfLooking = new ButtonSetting("Diamond if looking", false);
   private final ButtonSetting chaseOutOfPit = new ButtonSetting("Chase out of PIT", false);
   private final ButtonSetting noFallingAttack = new ButtonSetting("Don't attack while falling", true);
   private final ButtonSetting ignoreWhileRiding = new ButtonSetting("Ignore while riding", true);
   private final ButtonSetting safeJump = new ButtonSetting("Safe jump", true);
   private final ButtonSetting pickUpMystics = new ButtonSetting("Pick up mystic drops", true);
   private final SliderSetting mysticDistance = new SliderSetting("Mystic pickup distance", 15.0, 5.0, 20.0, 1.0);
   private final ButtonSetting oofOnBadPath = new ButtonSetting("Oof on bad path", true);
   private final ButtonSetting oofOnNoHit = new ButtonSetting("Oof on no hit", false);
   private final SliderSetting oofNoHitSeconds = new SliderSetting("Oof no hit seconds", 12.0, 1.0, 60.0, 1.0);
   private final ButtonSetting lowLifeCheck = new ButtonSetting("Low life check", true);
   private final ButtonSetting stopAfterDeath = new ButtonSetting("Stop after death", false);
   private final SliderSetting deathStopStreak = new SliderSetting("Death stop streak", 500.0, 1.0, 10000.0, 1.0);
   private final SliderSetting disableAfterMins = new SliderSetting("Disable after mins", 99999.0, 1.0, 99999.0, 1.0);
   private final Random random = new Random();
   private final GrinderNavigator navigator = new GrinderNavigator();
   private final Options options = new Options();
   private final ArrayDeque<Integer> midSamples = new ArrayDeque<>();
   private final Set<Integer> mysticBlacklist = new HashSet<>();
   private AutoGrinder.State state = AutoGrinder.State.NONE;
   private World lastWorld;
   private int joinTicks;
   private int maxStreak;
   private int ticks;
   private EntityPlayer target;
   private EntityItem mystic;
   private Vec3 lastPosition;
   private Vec3 afkPoint;
   private boolean deathHandled;
   private boolean falling;
   private boolean afkUsed;
   private boolean attacking;
   private boolean screenOpen;
   private boolean auraWasEnabled;
   private boolean pauseOnLostFocus;
   private boolean obsidianAbove;
   private boolean strafeLeft;
   private long enabledAt;
   private long spawnAt;
   private long landedAt;
   private long fallingSince;
   private long stuckAt;
   private long noTargetAt;
   private long noHitAt;
   private long lastSelect;
   private long switchAt;
   private long lastStuckCheck;
   private long lastMidSample;
   private long lastMysticScan;
   private long mysticWindowAt;
   private long mysticSince;
   private long mysticProgressAt;
   private long lastLowLife;
   private long lastOof;
   private long nextClick;
   private long strafeUntil;
   private long lastStrafeBurst;
   private long lastStrafeRoll;
   private long lastObsidianScan;
   private double dropX;
   private double dropY;
   private double dropZ;
   private double dropJump;
   private double mysticBest;
   private double afkStop;
   private long pause;
   private long afkDuration;

   public AutoGrinder() {
      super("AutoGrinder", category.minigames, 0);
      this.registerSetting(new DescriptionSetting("Grinds kills in Hypixel Pit."));
      this.registerSetting(this.combatMode);
      this.registerSetting(this.clickerCps);
      this.registerSetting(this.config);
      this.registerSetting(this.priority);
      this.registerSetting(this.attackRange);
      this.registerSetting(this.maxPitRange);
      this.registerSetting(this.switchDelay);
      this.registerSetting(this.fov);
      this.registerSetting(this.yawSpeed);
      this.registerSetting(this.pitchSpeed);
      this.registerSetting(this.jumpChance);
      this.registerSetting(this.strafeChance);
      this.registerSetting(this.afkChance);
      this.registerSetting(this.dropDown);
      this.registerSetting(this.ignoreFriends);
      this.registerSetting(this.ignoreDiamonds);
      this.registerSetting(this.diamondIfLooking);
      this.registerSetting(this.chaseOutOfPit);
      this.registerSetting(this.noFallingAttack);
      this.registerSetting(this.ignoreWhileRiding);
      this.registerSetting(this.safeJump);
      this.registerSetting(this.pickUpMystics);
      this.registerSetting(this.mysticDistance);
      this.registerSetting(this.oofOnBadPath);
      this.registerSetting(this.oofOnNoHit);
      this.registerSetting(this.oofNoHitSeconds);
      this.registerSetting(this.lowLifeCheck);
      this.registerSetting(this.stopAfterDeath);
      this.registerSetting(this.deathStopStreak);
      this.registerSetting(this.disableAfterMins);
   }

   @Override
   public void guiUpdate() {
      this.clickerCps.setVisible(this.combatMode.getInput() == 0.0, this);
      this.mysticDistance.setVisible(this.pickUpMystics.isToggled(), this);
      this.oofNoHitSeconds.setVisible(this.oofOnNoHit.isToggled(), this);
      this.deathStopStreak.setVisible(this.stopAfterDeath.isToggled(), this);
   }

   @Override
   public String getInfo() {
      return this.state == AutoGrinder.State.NONE
         ? "Idle"
         : (this.state == AutoGrinder.State.SPAWN ? "Spawn" : (this.target != null ? this.target.getName() : "Searching"));
   }

   @Override
   public void onEnable() {
      long now = System.currentTimeMillis();
      this.auraWasEnabled = ModuleManager.killAura != null && ModuleManager.killAura.isEnabled();
      this.enabledAt = now;
      this.mysticBlacklist.clear();
      this.midSamples.clear();
      this.reset(now);
      this.state = AutoGrinder.State.NONE;
      this.lastWorld = null;
      this.maxStreak = 0;
      this.deathHandled = false;
      this.pauseOnLostFocus = mc.gameSettings.pauseOnLostFocus;
      mc.gameSettings.pauseOnLostFocus = false;
   }

   @Override
   public void onDisable() {
      this.reset(System.currentTimeMillis());
      mc.gameSettings.pauseOnLostFocus = this.pauseOnLostFocus;
      Module aura = ModuleManager.killAura;
      if (this.combatMode.getInput() == 1.0 && aura != null && aura.isEnabled() != this.auraWasEnabled) {
         if (this.auraWasEnabled) {
            aura.enable();
         } else {
            aura.disable();
         }
      }

      this.state = AutoGrinder.State.NONE;
   }

   private void reset(long now) {
      this.target = null;
      this.mystic = null;
      this.falling = this.afkUsed = false;
      this.navigator.clear();
      this.hold();
      if (mc.thePlayer != null) {
         GrinderControl.release();
         mc.thePlayer.setSprinting(false);
      }

      this.stuckAt = this.noTargetAt = this.noHitAt = now;
   }

   @SubscribeEvent
   public void onChat(ClientChatReceivedEvent event) {
      if (event.type != 2 && event.message != null) {
         String text = Utils.stripColor(event.message.getUnformattedText()).trim();
         if (text.startsWith("DEATH!") && !this.deathHandled) {
            this.death();
         }

         if (text.startsWith("MYSTIC ITEM!") && text.contains("dropped") && !text.contains(":")) {
            this.mysticWindowAt = System.currentTimeMillis();
         }
      }
   }

   @SubscribeEvent
   public void onAttack(AttackEntityEvent event) {
      if (event.entityPlayer == mc.thePlayer && event.target instanceof EntityPlayer) {
         this.noHitAt = System.currentTimeMillis();
      }
   }

   @SubscribeEvent
   public void onTick(GameTickEvent event) {
      if (Utils.nullCheck()) {
         long now = System.currentTimeMillis();
         EntityPlayerSP player = mc.thePlayer;
         if (mc.theWorld != this.lastWorld) {
            this.lastWorld = mc.theWorld;
            this.joinTicks = 0;
         }

         if (this.joinTicks < 40) {
            this.joinTicks++;
            this.reset(now);
            this.state = AutoGrinder.State.NONE;
         } else if (!player.isDead
            && !(player.getHealth() <= 0.0F)
            && mc.theWorld.getChunkFromBlockCoords(new BlockPos(player.posX, 0.0, player.posZ)).isLoaded()) {
            boolean inSpawn = PitWorld.inSpawn(player);
            if (!inSpawn) {
               this.deathHandled = false;
            }

            if (++this.ticks % 10 == 0) {
               this.readStreak();
            }

            this.trackMystic(now);
            if (this.disableAfterMins.getInput() < 99999.0 && now - this.enabledAt >= (long)(this.disableAfterMins.getInput() * 60000.0)) {
               Utils.sendMessage("&bAutoGrinder &7Disabled after " + (int)this.disableAfterMins.getInput() + " minutes");
               this.disable();
            } else if (!PitWorld.inPit()) {
               if (this.state != AutoGrinder.State.NONE) {
                  this.reset(now);
               }

               this.state = AutoGrinder.State.NONE;
            } else {
               AutoGrinder.State previous = this.state;
               this.state = inSpawn ? AutoGrinder.State.SPAWN : (PitWorld.inMid(player, 8.0) ? AutoGrinder.State.DOWN_MID : AutoGrinder.State.DOWN_OUTSIDE);
               if (this.state == AutoGrinder.State.SPAWN && previous != AutoGrinder.State.SPAWN) {
                  this.enterSpawn(now);
               }

               if (previous == AutoGrinder.State.SPAWN && this.state == AutoGrinder.State.DOWN_MID) {
                  this.dropped(now);
               }

               if (now - this.lastStuckCheck >= 650L) {
                  if (this.lastPosition == null
                     || Math.abs(player.posX - this.lastPosition.xCoord) > 0.05
                     || Math.abs(player.posZ - this.lastPosition.zCoord) > 0.05) {
                     this.stuckAt = now;
                  }

                  this.lastPosition = new Vec3(player.posX, player.posY, player.posZ);
                  this.lastStuckCheck = now;
               }

               if (this.state != AutoGrinder.State.SPAWN && now - this.lastMysticScan >= 250L && now - this.mysticWindowAt <= 30000L) {
                  this.lastMysticScan = now;
                  this.scanMystics();
               }

               if (now - this.lastMidSample >= 600L) {
                  this.lastMidSample = now;
                  this.sampleMid();
               }

               if (now - this.lastObsidianScan >= 250L) {
                  this.lastObsidianScan = now;
                  this.obsidianAbove = this.obsidianAbove();
               }

               this.updateOptions();
               if (mc.currentScreen != null) {
                  if (!this.screenOpen) {
                     GrinderControl.release();
                     this.stuckAt = this.noTargetAt = this.noHitAt = now;
                  }

                  this.screenOpen = true;
                  this.hold();
               } else {
                  this.screenOpen = false;
                  if (this.state == AutoGrinder.State.SPAWN) {
                     this.spawn(now);
                  } else {
                     this.down(now);
                  }
               }
            }
         } else {
            if ((player.isDead || player.getHealth() <= 0.0F) && !this.deathHandled) {
               this.death();
            }

            GrinderControl.release();
         }
      }
   }

   private void updateOptions() {
      this.options.priority = Priority.values()[(int)this.priority.getInput()];
      this.options.ignoreFriends = this.ignoreFriends.isToggled();
      this.options.ignoreDiamonds = this.ignoreDiamonds.isToggled();
      this.options.diamondIfLooking = this.diamondIfLooking.isToggled();
      this.options.attackRange = this.attackRange.getInput();
      this.options.maxPitRange = this.maxPitRange.getInput();
      this.options.fov = (float)this.fov.getInput();
   }

   private void enterSpawn(long now) {
      this.dropX = this.random.nextDouble() * 8.0 - 4.0;
      this.dropY = this.random.nextDouble() * 7.0 - 7.0;
      this.dropZ = this.random.nextDouble() * 8.0 - 4.0;
      this.dropJump = Math.min(this.random.nextDouble() * 2.0, 1.0);
      this.target = null;
      this.navigator.clear();
      this.hold();
      this.spawnAt = now;
      this.afkDuration = 0L;
      if (!this.afkUsed && this.random.nextDouble() < this.afkChance.getInput() / 100.0) {
         this.afkDuration = (long)(4000.0 + (this.random.nextDouble() * 0.6 - 0.3) * 4000.0);
         EntityPlayerSP player = mc.thePlayer;
         this.afkPoint = new Vec3(
            player.posX + (this.random.nextDouble() + 2.0) * 3.0 - 3.0,
            player.posY + player.getEyeHeight() + (this.random.nextDouble() * 0.15 - 0.075),
            player.posZ + (this.random.nextDouble() + 2.0) * 3.0 - 3.0
         );
         this.afkStop = 1.6 + this.random.nextDouble() * 1.5;
         this.afkUsed = true;
      }

      this.pause = PAUSE_AFTER_SPAWN[(int)this.config.getInput()] ? (long)(500.0 + this.random.nextDouble() * 750.0) : 0L;
   }

   private void dropped(long now) {
      this.landedAt = now;
      this.falling = true;
      this.fallingSince = now;
      this.hold();
      this.stuckAt = this.noTargetAt = this.noHitAt = now;
      this.afkUsed = false;
   }

   private void spawn(long now) {
      this.noHitAt = now;
      EntityPlayerSP player = mc.thePlayer;
      if (now - this.spawnAt < this.pause) {
         GrinderControl.release();
      } else if (now - this.spawnAt < this.afkDuration && this.afkPoint != null) {
         GrinderControl.release();
         if (player.getDistance(this.afkPoint.xCoord, player.posY, this.afkPoint.zCoord) > this.afkStop) {
            GrinderControl.aim(this.afkPoint.xCoord, this.afkPoint.yCoord, this.afkPoint.zCoord, 45.0, 20.0);
            GrinderControl.key(mc.gameSettings.keyBindForward, true);
         }
      } else if (!this.dropDown.isToggled()) {
         GrinderControl.release();
         this.stuckAt = now;
      } else {
         if (this.lowLifeCheck.isToggled() && now - this.lastLowLife >= 1000L) {
            this.lastLowLife = now;
            if (this.lowLifeItem()) {
               return;
            }
         }

         this.noTargetAt = now;
         GrinderControl.aim(this.dropX, player.posY + 1.0 + this.dropY, this.dropZ, 45.0, 32.0);
         if (now - this.spawnAt < 400L + this.pause) {
            GrinderControl.release();
         } else {
            GrinderControl.forward();
            GrinderControl.key(mc.gameSettings.keyBindJump, this.random.nextDouble() < this.dropJump);
         }
      }
   }

   private void down(long now) {
      EntityPlayerSP player = mc.thePlayer;
      if (this.falling && (player.onGround || now - this.fallingSince > 10000L)) {
         this.falling = false;
      }

      if (this.mystic != null && this.pickUpMystics.isToggled() && player.getDistanceToEntity(this.mystic) <= this.mysticDistance.getInput()) {
         GrinderControl.release();
         GrinderControl.aim(this.mystic.posX, this.mystic.posY + 0.5, this.mystic.posZ, this.yawSpeed.getInput(), this.pitchSpeed.getInput());
         GrinderControl.forward();
         this.hold();
      } else {
         this.swapWeapon();
         this.choose(now);
         this.fight(now);
         boolean ready = this.target != null && this.inSwingRange(this.target) && this.mayAttack(now);
         if (ready) {
            this.start();
         } else {
            this.hold();
         }

         if (this.attacking && this.combatMode.getInput() == 0.0) {
            this.click(now);
         }
      }
   }

   private void choose(long now) {
      EntityPlayerSP player = mc.thePlayer;
      if (player.isRiding() && this.ignoreWhileRiding.isToggled()) {
         this.target = null;
         this.hold();
      } else {
         boolean drop = this.target == null
            || !GrinderTargeting.keep(this.target, this.options, this.chaseOutOfPit.isToggled(), now - this.switchAt >= (long)this.switchDelay.getInput());
         if (drop && now - this.lastSelect >= 100L) {
            this.lastSelect = now;
            this.switchAt = now;
            double midY = PitWorld.map() == PitWorld.Map.UNKNOWN ? player.posY : PitWorld.midY();
            EntityPlayer next = GrinderTargeting.select(this.options, midY);
            if (next != this.target && (next == null || this.target == null || next.getDistanceSqToEntity(this.target) > 16.0)) {
               this.navigator.clear();
            }

            this.target = next;
            if (next != null) {
               this.noTargetAt = now;
            }
         }
      }
   }

   private void fight(long now) {
      EntityPlayerSP player = mc.thePlayer;
      if (!player.isRiding()) {
         long timeout = STUCK_TIMEOUT[(int)this.config.getInput()];
         boolean emergency = EMERGENCY_OOF[(int)this.config.getInput()];
         long noHitLimit = (long)(this.oofNoHitSeconds.getInput() * 1000.0);
         if (this.oofOnNoHit.isToggled() && emergency && now - this.noHitAt >= noHitLimit) {
            GrinderControl.release();
            this.oof("no hit for a while", now);
         } else if (this.target == null) {
            if (this.averageMid() <= 1.0) {
               GrinderControl.release();
            } else if (this.oofOnNoHit.isToggled() && emergency && now - this.noTargetAt >= noHitLimit) {
               this.oof("no target found for a while", now);
            }
         } else {
            long stuck = now - this.stuckAt;
            if (stuck >= timeout && emergency && this.oofOnBadPath.isToggled()) {
               boolean recentlyHit = now - this.noHitAt < timeout;
               boolean mid = PitWorld.inMid(player, 10.0);
               if (!mid && (!recentlyHit || stuck >= timeout * 1.5) || mid && !recentlyHit && stuck >= timeout * 1.5) {
                  this.oof("stuck for a while", now);
                  GrinderControl.release();
                  return;
               }
            }

            this.approach(this.target, now);
            if (emergency && this.oofOnBadPath.isToggled() && this.navigator.noViablePath() && !PitWorld.inMid(player, 8.0)) {
               this.oof("no viable path to target", now);
               this.navigator.clear();
               GrinderControl.release();
            }
         }
      }
   }

   private void approach(EntityPlayer target, long now) {
      EntityPlayerSP player = mc.thePlayer;
      GameSettings settings = mc.gameSettings;
      float yawDelta = MathHelper.wrapAngleTo180_float(GrinderControl.angles(target.posX, target.posY, target.posZ)[0] - player.rotationYaw);
      double distance = player.getDistanceToEntity(target);

      for (KeyBinding binding : new KeyBinding[]{settings.keyBindLeft, settings.keyBindRight, settings.keyBindBack, settings.keyBindSneak}) {
         GrinderControl.key(binding, false);
      }

      boolean bothDeep = PitWorld.inMid(player, 8.0) && PitWorld.inMid(target, 8.0);
      boolean direct = (distance < 5.0 || bothDeep)
         && GrinderControl.sees(target)
         && GrinderNavigator.walkable(GrinderNavigator.standable(new BlockPos(target.posX, target.posY, target.posZ)));
      double jump = this.jumpChance.getInput() / 100.0;
      double strafe = this.strafeChance.getInput() / 100.0;
      if (direct && (!(distance >= 5.0) || bothDeep)) {
         this.navigator.clear();
         GrinderControl.aim(target.posX, target.posY + target.getEyeHeight() * 0.9, target.posZ, this.yawSpeed.getInput(), this.pitchSpeed.getInput());
         boolean jumping = this.random.nextDouble() < jump;
         GrinderControl.forward();
         if (this.random.nextDouble() < strafe && now - this.lastStrafeBurst >= 2500L) {
            this.strafeUntil = now + 500L + (long)(this.random.nextDouble() * 2000.0);
            this.lastStrafeBurst = now;
         }

         if (now - this.lastStrafeRoll >= 700L) {
            this.strafeLeft = this.random.nextBoolean();
            this.lastStrafeRoll = now;
         }

         boolean strafing = false;
         ItemStack held = target.getHeldItem();
         if (held != null && held.getItem() == Items.bow && target.isUsingItem()) {
            strafing = true;
            jumping = false;
         }

         if (now < this.strafeUntil && distance <= 7.0 && Math.abs(yawDelta) < 90.0F && GrinderControl.lookingAt(target, player, 50.0F, 45.0F)) {
            strafing = true;
            if (distance <= 4.5 && !PitWorld.inMid(player, 10.0)) {
               jumping = false;
            }
         }

         GrinderControl.key(settings.keyBindLeft, strafing && this.strafeLeft);
         GrinderControl.key(settings.keyBindRight, strafing && !this.strafeLeft);
         if (distance >= 2.7 && distance <= 5.5 && !PitWorld.inMid(player, 8.0)) {
            jumping = false;
         }

         if (!PitWorld.inMid(player, 15.0) && distance <= 5.5) {
            jumping = false;
         }

         if (this.safeJump.isToggled() && this.obsidianAbove && PitWorld.inMid(player, 8.0)) {
            jumping = false;
         }

         if (!PitWorld.inMid(player, 10.0) && this.blockAhead()) {
            jumping = true;
         }

         GrinderControl.key(settings.keyBindJump, jumping);
      } else {
         this.navigator.follow(target, this.yawSpeed.getInput() * 0.7, this.pitchSpeed.getInput() * 0.8, jump, strafe);
      }

      if (distance <= 1.0) {
         GrinderControl.key(settings.keyBindForward, false);
      }
   }

   private boolean blockAhead() {
      EntityPlayerSP player = mc.thePlayer;
      BlockPos ahead = new BlockPos(player.posX, player.posY, player.posZ).offset(player.getHorizontalFacing());
      IBlockState state = mc.theWorld.getBlockState(ahead);
      return state.getBlock().getCollisionBoundingBox(mc.theWorld, ahead, state) != null;
   }

   private boolean obsidianAbove() {
      EntityPlayerSP player = mc.thePlayer;
      BlockPos head = new BlockPos(player.posX, player.posY + player.getEyeHeight() + 2.0, player.posZ);

      for (int dx = -2; dx <= 2; dx++) {
         for (int dz = -2; dz <= 2; dz++) {
            if (mc.theWorld.getBlockState(head.add(dx, 0, dz)).getBlock() == Blocks.obsidian) {
               return true;
            }
         }
      }

      return false;
   }

   private boolean inSwingRange(EntityPlayer target) {
      if (!target.isDead && !(target.getHealth() <= 0.0F) && mc.theWorld.playerEntities.contains(target)) {
         double reach = this.combatMode.getInput() == 0.0 ? Math.min(4.0, this.attackRange.getInput()) : 4.0;
         return mc.thePlayer.getDistanceToEntity(target) <= reach;
      } else {
         return false;
      }
   }

   private boolean mayAttack(long now) {
      EntityPlayerSP player = mc.thePlayer;
      if (!PitWorld.inSpawn(player) && (!player.isRiding() || !this.ignoreWhileRiding.isToggled())) {
         return this.noFallingAttack.isToggled() && this.falling ? false : now - this.landedAt >= PitWorld.landingGrace();
      } else {
         return false;
      }
   }

   private void start() {
      this.attacking = true;
      Module aura = ModuleManager.killAura;
      if (this.combatMode.getInput() == 1.0 && aura != null && !aura.isEnabled()) {
         aura.enable();
      }
   }

   private void hold() {
      this.attacking = false;
      Module aura = ModuleManager.killAura;
      if (this.combatMode.getInput() == 1.0 && aura != null && aura.isEnabled()) {
         aura.disable();
      }
   }

   private void click(long now) {
      MovingObjectPosition over = mc.objectMouseOver;
      if (over != null && over.entityHit == this.target && now >= this.nextClick) {
         if (mc.thePlayer.isUsingItem() && mc.thePlayer.getHeldItem() != null && mc.thePlayer.getHeldItem().getItem() instanceof ItemSword) {
            mc.playerController.onStoppedUsingItem(mc.thePlayer);
         }

         ((IAccessorMinecraft)mc).setLeftClickCounter(0);
         ((IAccessorMinecraft)mc).callClickMouse();
         this.nextClick = now + (long)(1000.0 / this.clickerCps.getInput() * (0.8 + this.random.nextDouble() * 0.4));
      }
   }

   private void swapWeapon() {
      InventoryPlayer inventory = mc.thePlayer.inventory;
      boolean diamond = this.target != null && GrinderTargeting.wearsDiamond(this.target);
      int best = -1;
      int bestScore = 0;

      for (int slot = 0; slot < 9; slot++) {
         int score = GrinderTargeting.weaponScore(inventory.getStackInSlot(slot), diamond);
         if (score > bestScore) {
            bestScore = score;
            best = slot;
         }
      }

      if (best >= 0 && best != inventory.currentItem) {
         if (GrinderTargeting.weaponScore(inventory.getCurrentItem(), diamond) < bestScore || inventory.getCurrentItem() == null) {
            inventory.currentItem = best;
         }
      }
   }

   private void oof(String reason, long now) {
      if (now - this.lastOof >= 1500L) {
         this.lastOof = now;
         Utils.sendMessage("&bAutoGrinder &7/oof: " + reason);
         mc.thePlayer.sendChatMessage("/oof");
      }
   }

   private void death() {
      this.deathHandled = true;
      this.navigator.clear();
      this.target = null;
      this.mystic = null;
      this.hold();
      if (this.stopAfterDeath.isToggled() && this.maxStreak >= this.deathStopStreak.getInput()) {
         Utils.sendMessage("&bAutoGrinder &7Stopped after a " + this.maxStreak + " streak");
         GrinderControl.release();
         this.disable();
      }

      this.maxStreak = 0;
   }

   private void readStreak() {
      for (String line : Utils.getSidebarLines()) {
         Matcher matcher = STREAK.matcher(Utils.stripColor(line).replaceAll("[^\\x20-\\x7E]", "").trim());
         if (matcher.matches()) {
            try {
               this.maxStreak = Math.max(this.maxStreak, Integer.parseInt(matcher.group(1).replace(",", "")));
            } catch (NumberFormatException exception) {
            }
         }
      }
   }

   private boolean lowLifeItem() {
      InventoryPlayer inventory = mc.thePlayer.inventory;

      for (int slot = 0; slot < 40; slot++) {
         ItemStack stack = slot < 36 ? inventory.mainInventory[slot] : inventory.armorInventory[slot - 36];
         if (stack != null) {
            String name = Utils.stripColor(stack.getDisplayName());
            if (!name.contains("Fresh") && !name.contains("Mystic Sword") && !name.contains("Mystic Bow")) {
               int lives = GrinderTargeting.lives(stack);
               if (GrinderTargeting.upgradeTier(stack) >= 3 && (lives == 1 || lives == 2)) {
                  Utils.sendMessage("&bAutoGrinder &7Low life item detected: " + name + " (" + lives + " lives)");
                  GrinderControl.release();
                  this.disable();
                  return true;
               }
            }
         }
      }

      return false;
   }

   private void scanMystics() {
      if (this.mystic == null && this.pickUpMystics.isToggled()) {
         EntityPlayerSP player = mc.thePlayer;
         boolean full = true;

         for (ItemStack stack : player.inventory.mainInventory) {
            if (stack == null) {
               full = false;
               break;
            }
         }

         if (!full) {
            EntityItem best = null;
            double bestDistance = Double.MAX_VALUE;

            for (Entity entity : mc.theWorld.loadedEntityList) {
               if (entity instanceof EntityItem item && !item.isDead && !this.mysticBlacklist.contains(item.getEntityId())) {
                  ItemStack stack = item.getEntityItem();
                  if (stack != null && stack.stackSize > 0) {
                     String owner = item.getOwner();
                     String thrower = item.getThrower();
                     String self = player.getName();
                     if ((owner == null || owner.isEmpty() || owner.equals(self)) && (thrower == null || thrower.isEmpty() || thrower.equals(self))) {
                        String name = Utils.stripColor(stack.getDisplayName());
                        if (name.contains("Fresh Pants") || name.contains("Mystic Sword") || name.contains("Mystic Bow")) {
                           double distance = player.getDistanceToEntity(item);
                           if (!(distance > this.mysticDistance.getInput())
                              && GrinderControl.visible(GrinderControl.eyes(player), new Vec3(item.posX, item.posY + 0.25, item.posZ))
                              && distance < bestDistance) {
                              bestDistance = distance;
                              best = item;
                           }
                        }
                     }
                  }
               }
            }

            if (best != null) {
               long now = System.currentTimeMillis();
               this.mystic = best;
               this.mysticSince = this.mysticProgressAt = now;
               this.mysticBest = bestDistance;
            }
         }
      }
   }

   private void trackMystic(long now) {
      if (this.mystic != null) {
         if (!this.mystic.isDead && mc.theWorld.loadedEntityList.contains(this.mystic)) {
            double distance = mc.thePlayer.getDistanceToEntity(this.mystic);
            if (distance < this.mysticBest - 0.2) {
               this.mysticBest = distance;
               this.mysticProgressAt = now;
            }

            if (now - this.mysticSince > 6000L || now - this.mysticProgressAt > 2000L || distance > this.mysticDistance.getInput()) {
               this.mysticBlacklist.add(this.mystic.getEntityId());
               this.mystic = null;
            }
         } else {
            this.mystic = null;
         }
      }
   }

   private void sampleMid() {
      int count = 0;

      for (EntityPlayer player : mc.theWorld.playerEntities) {
         if (player != mc.thePlayer && !player.isDead && !player.isInvisible() && PitWorld.inMid(player, 10.0)) {
            count++;
         }
      }

      this.midSamples.addLast(count);

      while (this.midSamples.size() > 5) {
         this.midSamples.removeFirst();
      }
   }

   private double averageMid() {
      if (this.midSamples.isEmpty()) {
         return Double.MAX_VALUE;
      }

      double total = 0.0;

      for (int sample : this.midSamples) {
         total += sample;
      }

      return total / this.midSamples.size();
   }

   private enum State {
      NONE,
      SPAWN,
      DOWN_MID,
      DOWN_OUTSIDE;
   }
}
