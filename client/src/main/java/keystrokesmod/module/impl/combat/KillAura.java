package keystrokesmod.module.impl.combat;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import io.github.raveninjection.client.event.game.LivingSetAttackTargetEvent;
import io.github.raveninjection.client.platform.NativeSymbols;
import io.github.raveninjection.client.protocol.InClientVia;
import io.github.raveninjection.client.protocol.backend.viamcp.fixes.AttackOrder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.event.PrePlayerInteractEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.mixin.impl.accessor.IAccessorEntityRenderer;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.minigames.BedWars;
import keystrokesmod.module.impl.minigames.SkyWars;
import keystrokesmod.module.impl.movement.Timer;
import keystrokesmod.module.impl.player.AutoBlockin;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.ReflectionUtils;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.monster.EntityGiantZombie;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.monster.EntityPigZombie;
import net.minecraft.entity.monster.EntitySilverfish;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import org.lwjgl.input.Mouse;

public class KillAura extends Module {
   private SliderSetting targetCPS;
   private SliderSetting fov;
   private SliderSetting attackRange;
   private SliderSetting swingRange;
   private SliderSetting aimRange;
   public SliderSetting rotationMode;
   private SliderSetting speed;
   private SliderSetting multipointHorizontal;
   private SliderSetting multipointVertical;
   private SliderSetting randomization;
   private SliderSetting sortMode;
   private SliderSetting switchDelay;
   private SliderSetting targets;
   private ButtonSetting attackMobs;
   private ButtonSetting targetInvis;
   private ButtonSetting disableInInventory;
   private ButtonSetting disableWhileMining;
   private ButtonSetting aimThroughBlocks;
   private ButtonSetting aimThroughEntities;
   private ButtonSetting ignoreTeammates;
   private ButtonSetting prioritizeEnemies;
   private ButtonSetting notUsingItem;
   private ButtonSetting requireMouseDown;
   private ButtonSetting weaponOnly;
   private String[] rotationModes = new String[]{"Silent", "Lock view", "None"};
   private String[] sortModes = new String[]{"Distance", "Health", "Hurt time", "Yaw"};
   public static EntityLivingBase target;
   public static EntityLivingBase attackingEntity;
   private HashMap<Integer, Integer> hitMap = new HashMap<>();
   private List<Entity> hostileMobs = new ArrayList<>();
   private Map<Integer, Boolean> golems = new HashMap<>();
   private static final long MAX_PENDING_CLICK_AGE = TimeUnit.MILLISECONDS.toNanos(100L);
   private long nextClickTime;
   private boolean clickScheduled;
   private EntityLivingBase pendingClickTarget;
   private long pendingClickTime;
   private Random rand;
   private double targetDistance = Double.MAX_VALUE;
   private EntityLivingBase rotationTarget;

   public boolean isRequireMouseDown() {
      return this.requireMouseDown.isToggled();
   }

   public EntityLivingBase getRenderTarget() {
      return this.isEnabled() && target != null && this.targetDistance <= this.swingRange.getInput() ? target : null;
   }

   public boolean wantsToAttack() {
      return this.isEnabled()
            && target != null
            && !this.notUsingItem.isToggled()
            && !(this.targetDistance > this.swingRange.getInput())
            && !target.isDead
            && target.deathTime == 0
            && this.basicCondition()
            && this.settingCondition()
            && mc.inGameHasFocus
            && !this.bedAuraHasPriority()
         ? this.pendingClickTarget != null || !this.clickScheduled || System.nanoTime() >= this.nextClickTime
         : false;
   }

   public boolean wantsToHit() {
      return this.wantsToAttack() && attackingEntity != null && attackingEntity == target;
   }

   public KillAura() {
      super("KillAura", category.combat);
      this.liteModule = true;
      this.registerSetting(this.targetCPS = new SliderSetting("Target CPS", 10.0, 1.0, 20.0, 0.5));
      this.registerSetting(this.fov = new SliderSetting("FOV", "°", 360.0, 30.0, 360.0, 4.0));
      this.registerSetting(this.attackRange = new SliderSetting("Range (attack)", 3.0, 3.0, 6.0, 0.05));
      this.registerSetting(this.swingRange = new SliderSetting("Range (swing)", 4.5, 3.0, 8.0, 0.05));
      this.registerSetting(this.aimRange = new SliderSetting("Range (aim)", 4.5, 3.0, 8.0, 0.05));
      this.registerSetting(this.rotationMode = new SliderSetting("Rotation mode", 0, this.rotationModes));
      this.registerSetting(this.speed = new SliderSetting("Speed", 10.0, 1.0, 30.0, 1.0));
      this.registerSetting(this.multipointHorizontal = new SliderSetting("Multipoint horizontal", "%", 100.0, 0.0, 100.0, 1.0));
      this.registerSetting(this.multipointVertical = new SliderSetting("Multipoint vertical", "%", 100.0, 0.0, 100.0, 1.0));
      this.registerSetting(this.randomization = new SliderSetting("Randomization", "%", 0.0, 0.0, 100.0, 1.0));
      this.registerSetting(this.sortMode = new SliderSetting("Sort mode", 0, this.sortModes));
      this.registerSetting(this.switchDelay = new SliderSetting("Switch delay", "ms", 200.0, 50.0, 1000.0, 25.0));
      this.registerSetting(this.targets = new SliderSetting("Targets", 3.0, 1.0, 10.0, 1.0));
      this.registerSetting(this.targetInvis = new ButtonSetting("Target invis", true));
      this.registerSetting(this.attackMobs = new ButtonSetting("Attack mobs", false));
      this.registerSetting(this.aimThroughBlocks = new ButtonSetting("Hit through walls", false));
      this.registerSetting(this.aimThroughEntities = new ButtonSetting("Hit through entities", false));
      this.registerSetting(this.disableInInventory = new ButtonSetting("Disable in inventory", true));
      this.registerSetting(this.disableWhileMining = new ButtonSetting("Disable while mining", false));
      this.registerSetting(this.ignoreTeammates = new ButtonSetting("Ignore teammates", true));
      this.registerSetting(this.notUsingItem = new ButtonSetting("Not using item", false));
      this.registerSetting(this.prioritizeEnemies = new ButtonSetting("Prioritize enemies", false));
      this.registerSetting(this.requireMouseDown = new ButtonSetting("Require mouse down", false));
      this.registerSetting(this.weaponOnly = new ButtonSetting("Weapon only", false));
   }

   @Override
   public String getInfo() {
      return this.rotationMode.getInput() == 2.0 ? (int)this.fov.getInput() + this.fov.getSuffix() : this.rotationModes[(int)this.rotationMode.getInput()];
   }

   @Override
   public void onEnable() {
      this.rand = new Random();
      this.setTarget(null);
   }

   @Override
   public void onDisable() {
      this.hitMap.clear();
      this.setTarget(null);
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onClientRotation(ClientRotationEvent e) {
      this.rotationTarget = null;
      if (!this.basicCondition() || !this.settingCondition()) {
         this.setTarget(null);
      } else if (this.bedAuraHasPriority()) {
         this.setTarget(null);
      } else {
         this.handleTarget();
         if (target != null) {
            this.targetDistance = RotationUtils.distanceFromEyeToClosestOnAABB(target);
            attackingEntity = this.targetDistance <= this.attackRange.getInput() ? target : null;
            if (this.rotationMode.getInput() == 0.0) {
               float baseYaw = e.yaw != null ? e.yaw : RotationUtils.serverRotations[0];
               float basePitch = e.pitch != null ? e.pitch : RotationUtils.serverRotations[1];
               float[] rot = this.getTargetRotations(baseYaw, basePitch);
               if (rot != null) {
                  e.yaw = rot[0];
                  e.pitch = rot[1];
                  this.rotationTarget = target;
               }
            } else if (this.rotationMode.getInput() == 1.0) {
               float baseYaw = mc.thePlayer.rotationYaw;
               float basePitch = mc.thePlayer.rotationPitch;
               float[] rot = this.getTargetRotations(baseYaw, basePitch);
               if (rot != null) {
                  rot = RotationUtils.fixRotation(rot[0], rot[1], baseYaw, basePitch);
                  mc.thePlayer.rotationYaw = rot[0];
                  mc.thePlayer.rotationPitch = rot[1];
                  this.rotationTarget = target;
               }
            }
         }
      }
   }

   private float[] getTargetRotations(float baseYaw, float basePitch) {
      double range = this.aimRange.getInput();
      if (this.targetDistance > range) {
         return null;
      }

      boolean throughBlocks = this.aimThroughBlocks.isToggled();
      boolean throughEntities = this.aimThroughEntities.isToggled();
      double multipointH = this.multipointHorizontal.getInput();
      double multipointV = this.multipointVertical.getInput();
      float[] rot = throughBlocks && throughEntities
         ? RotationUtils.getRotations(target, multipointH, multipointV, baseYaw, basePitch, 0.0F)
         : RotationUtils.getRotationsWithBackup(target, multipointH, multipointV, baseYaw, basePitch, range, throughBlocks, throughEntities, true, 0.0F);
      return rot == null
         ? null
         : RotationUtils.smoothRotation(baseYaw, basePitch, rot[0], rot[1], (int)this.speed.getInput(), (float)this.randomization.getInput());
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onPrePlayerInteract(PrePlayerInteractEvent e) {
      if (!this.basicCondition()
         || !this.settingCondition()
         || target == null
         || !mc.inGameHasFocus
         || mc.currentScreen != null && !mc.currentScreen.allowUserInput
         || this.bedAuraHasPriority()) {
         this.resetClickState();
      } else if (target.isDead || target.deathTime != 0 || mc.theWorld.getEntityByID(target.getEntityId()) != target) {
         this.setTarget(null);
      } else if (ModuleManager.autoblock != null && ModuleManager.autoblock.isWatchdogControllingAttacks()) {
         this.resetClickState();
      } else {
         this.targetDistance = RotationUtils.distanceFromEyeToClosestOnAABB(target);
         if (!(this.targetDistance > this.swingRange.getInput()) && (!this.notUsingItem.isToggled() || !mc.thePlayer.isUsingItem())) {
            long now = System.nanoTime();
            if (!this.clickScheduled) {
               this.nextClickTime = now;
               this.clickScheduled = true;
            }

            if (this.pendingClickTarget != null && (this.pendingClickTarget != target || now - this.pendingClickTime > MAX_PENDING_CLICK_AGE)) {
               this.pendingClickTarget = null;
            }

            if (now - this.nextClickTime >= 0L) {
               if (this.pendingClickTarget == null) {
                  this.pendingClickTarget = target;
                  this.pendingClickTime = now;
               }

               long delay = this.nextDelay();
               this.nextClickTime += delay;
               if (now - this.nextClickTime >= 0L) {
                  this.nextClickTime = now + delay;
               }
            }

            if (this.pendingClickTarget != null
               && !mc.thePlayer.isUsingItem()
               && (ModuleManager.velocity == null || !ModuleManager.velocity.reduceAttackedThisTick())
               && (ModuleManager.antiKnockback == null || !ModuleManager.antiKnockback.shouldDisableAttack())
               && ((IAccessorMinecraft)mc).getLeftClickCounter() <= 0
               && Timer.shouldProcessPlayerActions()) {
               this.pendingClickTarget = null;
               KeyBinding.onTick(mc.gameSettings.keyBindAttack.getKeyCode());
               ReflectionUtils.setButton(0, true);
            }
         } else {
            this.resetClickState();
         }
      }
   }

   @SubscribeEvent
   public void onSetAttackTarget(LivingSetAttackTargetEvent e) {
      if (e.entity != null && !this.hostileMobs.contains(e.entity)) {
         if (!(e.target instanceof EntityPlayer) || !e.target.getName().equals(mc.thePlayer.getName())) {
            return;
         }

         if (Utils.getBedwarsStatus() == 2 && e.entity instanceof EntityPigZombie) {
            return;
         }

         this.hostileMobs.add(e.entity);
      }

      if (e.target == null && this.hostileMobs.contains(e.entity)) {
         this.hostileMobs.remove(e.entity);
      }
   }

   @SubscribeEvent
   public void onWorldJoin(EntityJoinWorldEvent e) {
      if (e.entity == mc.thePlayer) {
         this.hitMap.clear();
         this.hostileMobs.clear();
         this.golems.clear();
         this.setTarget(null);
      }
   }

   private void setTarget(Entity entity) {
      EntityLivingBase nextTarget = entity instanceof EntityLivingBase ? (EntityLivingBase)entity : null;
      if (target != nextTarget) {
         this.pendingClickTarget = null;
         this.rotationTarget = null;
      }

      target = nextTarget;
      if (target == null) {
         this.rotationTarget = null;
         attackingEntity = null;
         this.targetDistance = Double.MAX_VALUE;
         this.resetClickState();
      }
   }

   private void resetClickState() {
      this.nextClickTime = 0L;
      this.clickScheduled = false;
      this.pendingClickTarget = null;
      this.pendingClickTime = 0L;
   }

   private boolean bedAuraHasPriority() {
      return ModuleManager.bedAura != null && ModuleManager.bedAura.shouldOverrideMouseOver() && !ModuleManager.bedAura.isPrioritizingKillAura();
   }

   private void handleTarget() {
      double maxRange = Math.max(this.attackRange.getInput(), this.aimRange.getInput());
      float fovValue = (float)this.fov.getInput();
      List<KillAura.KillAuraTarget> candidates = new ArrayList<>();

      for (Entity entity : mc.theWorld.loadedEntityList) {
         KillAura.Candidate candidate = this.getCandidateTarget(entity, maxRange, fovValue);
         if (candidate != null) {
            KillAura.KillAuraTarget auraTarget = this.buildKillAuraTarget(candidate.entity, candidate.distance, maxRange);
            if (auraTarget != null) {
               candidates.add(auraTarget);
            }
         }
      }

      if (this.prioritizeEnemies.isToggled()) {
         List<KillAura.KillAuraTarget> enemies = new ArrayList<>();

         for (KillAura.KillAuraTarget candidate : candidates) {
            if (candidate.isEnemy) {
               enemies.add(candidate);
            }
         }

         if (!enemies.isEmpty()) {
            candidates = enemies;
         }
      }

      candidates.sort(this.getTargetComparator().thenComparingDouble(c -> c.distance));
      double attackRangeValue = this.attackRange.getInput();
      List<KillAura.KillAuraTarget> attackTargets = new ArrayList<>();

      for (KillAura.KillAuraTarget candidate : candidates) {
         if (candidate.distance <= attackRangeValue) {
            attackTargets.add(candidate);
         }
      }

      if (!attackTargets.isEmpty()) {
         KillAura.KillAuraTarget selectedAttackTarget = this.selectAttackTarget(attackTargets);
         if (selectedAttackTarget != null) {
            this.setTarget(selectedAttackTarget.entity);
         }
      } else if (!candidates.isEmpty()) {
         this.setTarget(candidates.get(0).entity);
      } else {
         this.setTarget(null);
      }
   }

   private KillAura.Candidate getCandidateTarget(Entity entity, double maxRange, float fovValue) {
      if (entity instanceof EntityLivingBase && entity != mc.thePlayer && !entity.isDead) {
         boolean targetableUnicorn = entity instanceof EntityHorse && BedWars.shouldTargetUnicorn();
         if (entity instanceof EntityPlayer player) {
            if (Utils.isFriended(player) || player.deathTime != 0) {
               return null;
            }

            if (AntiBot.isBot(entity) || this.ignoreTeammates.isToggled() && Utils.isTeammate(entity)) {
               return null;
            }
         } else if (targetableUnicorn) {
            if (((EntityHorse)entity).deathTime != 0) {
               return null;
            }
         } else {
            if (!(entity instanceof EntityCreature) || !this.attackMobs.isToggled()) {
               return null;
            }

            EntityCreature creature = (EntityCreature)entity;
            if (creature.tasks == null || creature.isAIDisabled() || creature.deathTime != 0) {
               return null;
            }

            String canonicalName = NativeSymbols.className(entity.getClass());
            if (canonicalName == null || !canonicalName.startsWith("net.minecraft.entity.monster.")) {
               return null;
            }
         }

         if (entity.isInvisible() && !this.targetInvis.isToggled()) {
            return null;
         }

         if (fovValue != 360.0F && !Utils.inFov(fovValue, entity)) {
            return null;
         }

         double distance = RotationUtils.distanceFromEyeToClosestOnAABB(entity);
         return distance > maxRange ? null : new KillAura.Candidate((EntityLivingBase)entity, distance);
      } else {
         return null;
      }
   }

   private KillAura.KillAuraTarget buildKillAuraTarget(EntityLivingBase entity, double distanceToBoundingBox, double maxRange) {
      boolean targetableUnicorn = entity instanceof EntityHorse && BedWars.shouldTargetUnicorn();
      if (entity instanceof EntityCreature && !targetableUnicorn && this.attackMobs.isToggled() && !this.isHostile((EntityCreature)entity)) {
         return null;
      }

      double multipointH = this.multipointHorizontal.getInput();
      double multipointV = this.multipointVertical.getInput();
      if (!RotationUtils.hasValidAimPoint(
         entity, multipointH, multipointV, maxRange, this.aimThroughBlocks.isToggled(), this.aimThroughEntities.isToggled(), true
      )) {
         return null;
      }

      boolean isEnemyPlayer = entity instanceof EntityPlayer && Utils.isEnemy((EntityPlayer)entity);
      return new KillAura.KillAuraTarget(
         entity, distanceToBoundingBox, entity.getHealth(), entity.hurtTime, RotationUtils.distanceFromYaw(entity, false), entity.getEntityId(), isEnemyPlayer
      );
   }

   private Comparator<KillAura.KillAuraTarget> getTargetComparator() {
      switch ((int)this.sortMode.getInput()) {
         case 0:
         default:
            return Comparator.comparingDouble(target -> target.distance);
         case 1:
            return Comparator.comparingDouble(target -> target.health);
         case 2:
            return Comparator.comparingInt(target -> target.hurttime);
         case 3:
            return Comparator.comparingDouble(target -> target.yawDelta);
      }
   }

   private KillAura.KillAuraTarget selectAttackTarget(List<KillAura.KillAuraTarget> attackTargets) {
      int ticksExisted = mc.thePlayer.ticksExisted;
      int switchDelayTicks = (int)(this.switchDelay.getInput() / 50.0);
      long noHitTicks = (long)Math.min(attackTargets.size(), this.targets.getInput()) * switchDelayTicks;

      for (KillAura.KillAuraTarget candidate : attackTargets) {
         Integer firstHitTick = this.hitMap.get(candidate.entityId);
         if (firstHitTick != null && ticksExisted - firstHitTick < switchDelayTicks) {
            return candidate;
         }
      }

      for (KillAura.KillAuraTarget candidate : attackTargets) {
         Integer firstHitTick = this.hitMap.get(candidate.entityId);
         if (firstHitTick == null || ticksExisted >= firstHitTick.intValue() + noHitTicks) {
            this.hitMap.put(candidate.entityId, ticksExisted);
            return candidate;
         }
      }

      return null;
   }

   private boolean isHostile(EntityCreature entityCreature) {
      if (SkyWars.onlyAuraHostiles()) {
         return entityCreature instanceof EntityGiantZombie ? false : !ModuleManager.skyWars.spawnedMobs.contains(entityCreature.getEntityId());
      }

      if (entityCreature instanceof EntitySilverfish) {
         String teamColor = Utils.getFirstColorCode(entityCreature.getCustomNameTag());
         String teamColorSelf = Utils.getFirstColorCode(mc.thePlayer.getDisplayName().getFormattedText());
         return teamColor.isEmpty() || !teamColorSelf.equals(teamColor) && !Utils.isTeammate(entityCreature);
      }

      if (!(entityCreature instanceof EntityIronGolem)) {
         return entityCreature instanceof EntityPigZombie && Utils.getBedwarsStatus() != 2 ? false : this.hostileMobs.contains(entityCreature);
      }

      if (Utils.getBedwarsStatus() != 2) {
         return true;
      }

      if (this.golems.containsKey(entityCreature.getEntityId())) {
         return !this.golems.getOrDefault(entityCreature.getEntityId(), false);
      }

      double nearestDistance = -1.0;
      EntityArmorStand nearestArmorStand = null;

      for (Entity entity : mc.theWorld.loadedEntityList) {
         if (entity instanceof EntityArmorStand) {
            String stripped = Utils.stripString(entity.getDisplayName().getFormattedText());
            if (stripped.contains("[") && stripped.endsWith("]")) {
               double distanceSq = entity.getDistanceSq(entityCreature.posX, entityCreature.posY, entityCreature.posZ);
               if (distanceSq < nearestDistance || nearestDistance == -1.0) {
                  nearestDistance = distanceSq;
                  nearestArmorStand = (EntityArmorStand)entity;
               }
            }
         }
      }

      if (nearestArmorStand == null) {
         return !ModuleManager.bedwars.spawnedMobs.contains(entityCreature.getEntityId());
      }

      String teamColor = Utils.getFirstColorCode(nearestArmorStand.getDisplayName().getFormattedText());
      String teamColorSelf = Utils.getFirstColorCode(mc.thePlayer.getDisplayName().getFormattedText());
      boolean isTeam = !teamColor.isEmpty() && (teamColorSelf.equals(teamColor) || Utils.isTeammate(nearestArmorStand));
      this.golems.put(entityCreature.getEntityId(), isTeam);
      return !isTeam;
   }

   private boolean basicCondition() {
      return !Utils.nullCheck() ? false : !mc.thePlayer.isDead && !AutoBlockin.active;
   }

   private boolean settingCondition() {
      if (this.requireMouseDown.isToggled() && !Mouse.isButtonDown(0)) {
         return false;
      } else if (this.weaponOnly.isToggled() && !Utils.holdingWeapon()) {
         return false;
      } else {
         return this.disableWhileMining.isToggled() && Utils.isMining() ? false : !this.disableInInventory.isToggled() || mc.currentScreen == null;
      }
   }

   private long nextDelay() {
      double cps = Math.max(1.0, this.targetCPS.getInput());
      double delay = Math.max(33.0, 1000.0 / cps + this.rand.nextInt(21) - 10.0);
      return Math.round(delay * TimeUnit.MILLISECONDS.toNanos(1L));
   }

   public boolean performWatchdogAttack() {
      if (!this.isEnabled()
         || !this.basicCondition()
         || !this.settingCondition()
         || target == null
         || !mc.inGameHasFocus
         || mc.currentScreen != null && !mc.currentScreen.allowUserInput
         || this.bedAuraHasPriority()) {
         return false;
      }

      if (this.notUsingItem.isToggled() && mc.thePlayer.isUsingItem() && !Utils.holdingSword()) {
         return false;
      }

      if (target.isDead || target.deathTime != 0 || mc.theWorld.getEntityByID(target.getEntityId()) != target) {
         this.setTarget(null);
         return false;
      }

      if ((ModuleManager.velocity == null || !ModuleManager.velocity.reduceAttackedThisTick())
         && (ModuleManager.antiKnockback == null || !ModuleManager.antiKnockback.shouldDisableAttack())
         && Timer.shouldProcessPlayerActions()) {
         this.targetDistance = RotationUtils.distanceFromEyeToClosestOnAABB(target);
         if (this.targetDistance > this.attackRange.getInput()) {
            return false;
         }

         boolean flag = mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == MovingObjectType.ENTITY && mc.objectMouseOver.entityHit == target;
         if (!flag && this.rotationMode.getInput() == 2.0 && ModuleManager.reach != null && ModuleManager.reach.isEnabled() && Reach.call()) {
            flag = mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == MovingObjectType.ENTITY && mc.objectMouseOver.entityHit == target;
         }

         boolean input = this.rotationMode.getInput() != 2.0 && this.isAimingAtRotationTarget();
         if (!flag && !input) {
            return false;
         }

         if (InClientVia.ready()) {
            AttackOrder.sendFixedAttack(mc.thePlayer, target);
         } else {
            mc.thePlayer.swingItem();
            mc.playerController.attackEntity(mc.thePlayer, target);
         }

         return true;
      } else {
         return false;
      }
   }

   public SliderSetting getAttackRangeSetting() {
      return this.attackRange;
   }

   public SliderSetting getSwingRangeSetting() {
      return this.swingRange;
   }

   public SliderSetting getAimRangeSetting() {
      return this.aimRange;
   }

   public EntityLivingBase getRotationTarget() {
      return this.isEnabled()
            && this.rotationMode.getInput() != 2.0
            && target != null
            && target == this.rotationTarget
            && this.basicCondition()
            && this.settingCondition()
            && !this.bedAuraHasPriority()
            && target.isEntityAlive()
            && target.worldObj == mc.theWorld
            && mc.theWorld.getEntityByID(target.getEntityId()) == target
            && !(RotationUtils.distanceFromEyeToClosestOnAABB(target) > this.aimRange.getInput())
         ? target
         : null;
   }

   public float getRotationYaw() {
      Float yaw = RotationHelper.get().getServerYaw();
      if (yaw != null && Float.isFinite(yaw)) {
         return yaw;
      }

      float fallback = this.rotationMode.getInput() == 0.0 ? RotationUtils.serverRotations[0] : mc.thePlayer.rotationYaw;
      return Float.isFinite(fallback) ? fallback : mc.thePlayer.rotationYaw;
   }

   public boolean isAimingAtRotationTarget() {
      EntityLivingBase aimed = this.getRotationTarget();
      if (aimed == null) {
         return false;
      }

      Float pitch = RotationHelper.get().getServerPitch();
      float resolvedPitch = pitch != null && Float.isFinite(pitch)
         ? pitch
         : (this.rotationMode.getInput() == 0.0 ? RotationUtils.serverRotations[1] : mc.thePlayer.rotationPitch);
      if (!Float.isFinite(resolvedPitch)) {
         return false;
      }

      Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
      Vec3 look = Utils.getLookVec(this.getRotationYaw(), resolvedPitch);
      double reach = this.aimRange.getInput();
      Vec3 end = eyes.addVector(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach);
      float border = aimed.getCollisionBorderSize();
      AxisAlignedBB bounds = aimed.getEntityBoundingBox().expand(border, border, border);
      MovingObjectPosition hit = bounds.calculateIntercept(eyes, end);
      if (!bounds.isVecInside(eyes) && hit == null) {
         return false;
      }

      Vec3 point = hit == null ? eyes : hit.hitVec;
      if (!this.aimThroughBlocks.isToggled()) {
         MovingObjectPosition block = RotationUtils.rayTraceBlocksIgnoringOpenFenceGates(eyes, point, false, false, true);
         if (block != null && block.typeOfHit == MovingObjectType.BLOCK) {
            return false;
         }
      }

      return this.aimThroughEntities.isToggled() || !RotationUtils.isPathBlockedByEntity(eyes, point, aimed);
   }

   public boolean shouldOverrideMouseOver() {
      return this.isEnabled()
         && Utils.nullCheck()
         && attackingEntity != null
         && target == attackingEntity
         && this.basicCondition()
         && this.settingCondition()
         && !this.bedAuraHasPriority()
         && this.targetDistance <= this.swingRange.getInput();
   }

   public void modifyMouseOverFromGetMouseOver(float partialTicks) {
      if (this.shouldOverrideMouseOver()) {
         Entity viewEntity = mc.getRenderViewEntity();
         if (viewEntity != null) {
            Vec3 eyes = viewEntity.getPositionEyes(partialTicks);
            Vec3 look = viewEntity.getLook(partialTicks);
            double reach = this.attackRange.getInput();
            Vec3 rayEnd = eyes.addVector(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach);
            float border = attackingEntity.getCollisionBorderSize();
            AxisAlignedBB bb = attackingEntity.getEntityBoundingBox().expand(border, border, border);
            MovingObjectPosition intercept = bb.calculateIntercept(eyes, rayEnd);
            boolean inside = bb.isVecInside(eyes);
            if (inside || intercept != null) {
               Vec3 hitVec = inside ? (intercept == null ? eyes : intercept.hitVec) : intercept.hitVec;
               if (!this.aimThroughBlocks.isToggled()) {
                  MovingObjectPosition blockHit = RotationUtils.rayTraceBlocksIgnoringOpenFenceGates(eyes, hitVec, false, false, true);
                  if (blockHit != null && blockHit.typeOfHit == MovingObjectType.BLOCK) {
                     return;
                  }
               }

               if (this.aimThroughEntities.isToggled() || !RotationUtils.isPathBlockedByEntity(eyes, hitVec, attackingEntity)) {
                  mc.objectMouseOver = new MovingObjectPosition(attackingEntity, hitVec);
                  mc.pointedEntity = attackingEntity;
                  EntityRenderer renderer = mc.entityRenderer;
                  if (renderer instanceof IAccessorEntityRenderer) {
                     ((IAccessorEntityRenderer)renderer).setPointedEntity(attackingEntity);
                  }
               }
            }
         }
      }
   }

   private static final class Candidate {
      final EntityLivingBase entity;
      final double distance;

      Candidate(EntityLivingBase entity, double distance) {
         this.entity = entity;
         this.distance = distance;
      }
   }

   static class KillAuraTarget {
      final EntityLivingBase entity;
      final double distance;
      final float health;
      final int hurttime;
      final double yawDelta;
      final int entityId;
      final boolean isEnemy;

      public KillAuraTarget(EntityLivingBase entity, double distance, float health, int hurttime, double yawDelta, int entityId, boolean isEnemy) {
         this.entity = entity;
         this.distance = distance;
         this.health = health;
         this.hurttime = hurttime;
         this.yawDelta = yawDelta;
         this.entityId = entityId;
         this.isEnemy = isEnemy;
      }
   }
}
