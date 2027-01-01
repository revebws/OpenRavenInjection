package keystrokesmod.module.impl.render;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import io.github.raveninjection.client.event.game.TickEvent;
import java.util.ArrayList;
import java.util.List;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.BlockUtils;
import keystrokesmod.utility.ProjectileTrajectoryRenderer;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.item.EntityEnderPearl;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityLargeFireball;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.BlockPos.MutableBlockPos;
import org.lwjgl.opengl.GL11;

public class Trajectories extends Module {
   private static final int HIT_NONE = 0;
   private static final int HIT_ENTITY = 1;
   private static final int HIT_WALL = 2;
   private static final int HIT_GROUND = 3;
   private ButtonSetting disableUnchargedBow;
   private ButtonSetting highlightEntities;
   private ButtonSetting shortenLine;
   private SliderSetting lineThickness;
   private SliderSetting target;
   private ButtonSetting autoScale;
   private ButtonSetting addPlayerVelocity;
   private ColorSetting defaultColor;
   private ColorSetting enemyColor;
   private ColorSetting wallColor;
   private ColorSetting groundColor;
   private SliderSetting maxTicks;
   private ButtonSetting showLanding;
   private ButtonSetting onlyWhenHolding;
   private ButtonSetting fireball;
   private ButtonSetting fireballThrown;
   private ButtonSetting fireballEnemy;
   private ButtonSetting pearlThrown;
   private ButtonSetting pearlEnemy;
   private ButtonSetting arrowThrown;
   private ButtonSetting arrowEnemy;
   private final ProjectileTrajectoryRenderer projectileRenderer = new ProjectileTrajectoryRenderer();
   private final List<double[]> pointPool = new ArrayList<>();
   private int pointCount;
   private static final double ARROW_WATER_DRAG = 0.6;
   private static final double THROWABLE_WATER_DRAG = 0.8;
   private static final double FISH_HOOK_DRAG = 0.92;
   private static final double WATER_FLOW_ACCELERATION = 0.014;
   private static final double WATER_CHECK_EXPAND_Y = -0.4F;
   private static final double WATER_CHECK_CONTRACT = 0.001;
   private static final double LAVA_CHECK_EXPAND_XZ = -0.1F;
   private static final double LAVA_CHECK_EXPAND_Y = -0.4F;
   private static final int FISH_HOOK_WATER_SLICE_COUNT = 5;
   private static final double FISH_HOOK_BUOYANCY_ACCELERATION = 0.04F;
   private static final double FISH_HOOK_WATER_VERTICAL_DAMPING = 0.8;
   private static final double FISH_HOOK_WATER_DRAG_MULTIPLIER = 0.9;
   private static final double FIRST_PERSON_RENDER_CLIP_DISTANCE = 0.5;
   private static final double COLLISION_EPSILON_SQ = 1.0E-7;
   private static final double ENTITY_HIT_EXPANSION = 0.3;
   private static final float BEDBUG_SNOWBALL_VELOCITY = 1.75F;

   public Trajectories() {
      super("Trajectories", category.render);
      this.registerSetting(this.lineThickness = new SliderSetting("Line thickness", 2.0, 1.0, 5.0, 0.1));
      this.registerSetting(this.maxTicks = new SliderSetting("Max ticks", 100.0, 30.0, 200.0, 10.0));
      this.registerSetting(this.target = new SliderSetting("Target", 0, new String[]{"Cross", "Box"}));
      this.registerSetting(this.defaultColor = new ColorSetting("Default", 170, 0, 255));
      this.registerSetting(this.enemyColor = new ColorSetting("Enemy Hit", 255, 50, 50));
      this.registerSetting(this.wallColor = new ColorSetting("Wall Hit", 50, 255, 50));
      this.registerSetting(this.groundColor = new ColorSetting("Ground Hit", 85, 255, 255));
      this.registerSetting(this.autoScale = new ButtonSetting("Auto-scale", true));
      this.registerSetting(this.disableUnchargedBow = new ButtonSetting("Disable uncharged bow", true));
      this.registerSetting(this.highlightEntities = new ButtonSetting("Highlight on entity", true));
      this.registerSetting(this.shortenLine = new ButtonSetting("Shorten line", false));
      this.registerSetting(this.showLanding = new ButtonSetting("Show landing", true));
      this.registerSetting(this.onlyWhenHolding = new ButtonSetting("Only when holding", true));
      this.registerSetting(this.addPlayerVelocity = new ButtonSetting("Add player velocity", false));
      GroupSetting items = new GroupSetting("Items");
      this.registerSetting(items);
      this.registerSetting(this.fireball = new ButtonSetting(items, "Fireball", true));
      this.registerSetting(this.fireballThrown = new ButtonSetting(items, "Fireball (Thrown)", true));
      this.registerSetting(this.fireballEnemy = new ButtonSetting(items, "Fireball (Enemy)", false));
      this.registerSetting(this.pearlThrown = new ButtonSetting(items, "Pearl (Thrown)", true));
      this.registerSetting(this.pearlEnemy = new ButtonSetting(items, "Pearl (Enemy)", false));
      this.registerSetting(this.arrowThrown = new ButtonSetting(items, "Arrow (Thrown)", true));
      this.registerSetting(this.arrowEnemy = new ButtonSetting(items, "Arrow (Enemy)", false));
      this.liteModule = true;
   }

   @Override
   public void onDisable() {
      this.projectileRenderer.clear();
      this.pointPool.clear();
      this.pointCount = 0;
   }

   @SubscribeEvent
   public void onReceivePacket(ReceivePacketEvent event) {
      if (event.getPacket() instanceof S12PacketEntityVelocity) {
         this.projectileRenderer.onVelocityPacket((S12PacketEntityVelocity)event.getPacket());
      }
   }

   @SubscribeEvent
   public void onClientTick(TickEvent.ClientTickEvent event) {
      if (event.phase == TickEvent.Phase.END) {
         this.projectileRenderer.updateWorld();
      }
   }

   private void renderItemTrajectories(float partialTicks) {
      this.projectileRenderer.updateWorld();
      this.projectileRenderer.configureTarget(this.target.getInput() == 0.0, this.autoScale.isToggled(), (float)this.lineThickness.getInput());
      ItemStack localHeldStack = mc.thePlayer.getHeldItem();
      if (this.fireball.isToggled() && localHeldStack != null && localHeldStack.getItem() == Items.fire_charge) {
         this.projectileRenderer.renderHeld(mc.thePlayer, partialTicks);
      }

      if (this.fireballThrown.isToggled() || this.pearlThrown.isToggled() || this.arrowThrown.isToggled()) {
         for (Entity entity : mc.theWorld.loadedEntityList) {
            if (entity instanceof EntityLargeFireball && this.fireballThrown.isToggled()
               || entity instanceof EntityEnderPearl && this.pearlThrown.isToggled()
               || entity instanceof EntityArrow && this.arrowThrown.isToggled()) {
               this.projectileRenderer.renderThrown(entity, partialTicks);
            }
         }
      }

      if (this.fireballEnemy.isToggled() || this.pearlEnemy.isToggled() || this.arrowEnemy.isToggled()) {
         for (EntityPlayer player : mc.theWorld.playerEntities) {
            if (player != mc.thePlayer
               && !player.isDead
               && player.deathTime == 0
               && !player.isSpectator()
               && !AntiBot.isBot(player)
               && !Utils.isFriended(player)
               && !Utils.isTeammate(player)) {
               ItemStack heldStack = player.getHeldItem();
               if (heldStack != null) {
                  Item item = heldStack.getItem();
                  if (item == Items.fire_charge && this.fireballEnemy.isToggled()
                     || item == Items.ender_pearl && this.pearlEnemy.isToggled()
                     || item == Items.bow && this.arrowEnemy.isToggled()) {
                     this.projectileRenderer.renderHeld(player, partialTicks);
                  }
               }
            }
         }
      }
   }

   private float getBowVelocity(float partialTicks) {
      int timeLeft = mc.thePlayer.getItemInUseCount();
      float drawTicks = 72000 - timeLeft + partialTicks;
      float f = drawTicks / 20.0F;
      f = (f * f + f * 2.0F) / 3.0F;
      if (f > 1.0F) {
         f = 1.0F;
      }

      return f * 2.0F * 1.5F;
   }

   private Trajectories.TrajectoryProps getProjectileProperties(Item item, EntityPlayer player, float partialTicks) {
      if (item == Items.bow) {
         float vel = this.getBowVelocity(partialTicks);
         return new Trajectories.TrajectoryProps(Trajectories.PhysicsModel.ARROW, 0.05, 0.99, 0.6, 0.5, 0.5, 0.5, vel, false, true);
      } else if (item == Items.ender_pearl) {
         return new Trajectories.TrajectoryProps(Trajectories.PhysicsModel.THROWABLE, 0.03, 0.99, 0.8, 0.25, 0.25, 0.25, 1.5, true, false);
      } else if (item == Items.snowball || item == Items.egg) {
         return new Trajectories.TrajectoryProps(Trajectories.PhysicsModel.THROWABLE, 0.03, 0.99, 0.8, 0.25, 0.25, 0.25, 1.5, true, false);
      } else if (item == Items.experience_bottle) {
         return new Trajectories.TrajectoryProps(Trajectories.PhysicsModel.THROWABLE, 0.07, 0.99, 0.8, 0.25, 0.25, 0.25, 0.7, true, false);
      } else if (item == Items.potionitem) {
         return new Trajectories.TrajectoryProps(Trajectories.PhysicsModel.THROWABLE, 0.05, 0.99, 0.8, 0.25, 0.25, 0.25, 0.5, true, false);
      } else {
         return item == Items.fishing_rod
            ? new Trajectories.TrajectoryProps(Trajectories.PhysicsModel.FISH_HOOK, 0.04, 0.92, 0.92, 0.25, 0.25, 0.25, 1.5, false, false)
            : null;
      }
   }

   private boolean isHypixelBedwars() {
      if (Utils.isHypixel() && mc.theWorld != null) {
         Scoreboard sb = mc.theWorld.getScoreboard();
         if (sb == null) {
            return false;
         }

         ScoreObjective objective = sb.getObjectiveInDisplaySlot(1);
         return objective != null && Utils.stripString(objective.getDisplayName()).contains("BED WARS");
      } else {
         return false;
      }
   }

   private boolean isBedbugSnowball(ItemStack stack) {
      if (stack != null && stack.getItem() == Items.snowball) {
         String name = stack.getDisplayName();
         return name == null ? false : Utils.stripString(name).toLowerCase().contains("bedbug");
      } else {
         return false;
      }
   }

   private Trajectories.FluidState sampleFluidState(double posX, double posY, double posZ, Trajectories.TrajectoryProps props) {
      AxisAlignedBB entityBox = this.getEntityBox(posX, posY, posZ, props);
      AxisAlignedBB waterCheckBox = entityBox.expand(0.0, -0.4F, 0.0).contract(0.001, 0.001, 0.001);
      int minX = MathHelper.floor_double(waterCheckBox.minX);
      int maxX = MathHelper.floor_double(waterCheckBox.maxX + 1.0);
      int minY = MathHelper.floor_double(waterCheckBox.minY);
      int maxY = MathHelper.floor_double(waterCheckBox.maxY + 1.0);
      int minZ = MathHelper.floor_double(waterCheckBox.minZ);
      int maxZ = MathHelper.floor_double(waterCheckBox.maxZ + 1.0);
      if (!mc.theWorld.isAreaLoaded(new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ), true)) {
         return new Trajectories.FluidState(false, false, new Vec3(0.0, 0.0, 0.0));
      }

      boolean inWater = false;
      Vec3 flowDirection = new Vec3(0.0, 0.0, 0.0);
      MutableBlockPos mutablePos = new MutableBlockPos();

      for (int x = minX; x < maxX; x++) {
         for (int y = minY; y < maxY; y++) {
            for (int z = minZ; z < maxZ; z++) {
               mutablePos.set(x, y, z);
               IBlockState blockState = mc.theWorld.getBlockState(mutablePos);
               if (blockState.getBlock().getMaterial() == Material.water) {
                  double liquidSurfaceY = y + 1 - BlockLiquid.getLiquidHeightPercent(blockState.getValue(BlockLiquid.LEVEL));
                  if (maxY >= liquidSurfaceY) {
                     inWater = true;
                     flowDirection = blockState.getBlock().modifyAcceleration(mc.theWorld, mutablePos, mc.thePlayer, flowDirection);
                  }
               }
            }
         }
      }

      if (flowDirection.lengthVector() > 0.0) {
         flowDirection = flowDirection.normalize();
      }

      boolean inLava = mc.theWorld.isMaterialInBB(entityBox.expand(-0.1F, -0.4F, -0.1F), Material.lava);
      return new Trajectories.FluidState(inWater, inLava, flowDirection);
   }

   private AxisAlignedBB getEntityBox(double posX, double posY, double posZ, Trajectories.TrajectoryProps props) {
      return new AxisAlignedBB(
         posX - props.width * 0.5, posY, posZ - props.width * 0.5, posX + props.width * 0.5, posY + props.height, posZ + props.width * 0.5
      );
   }

   private double sampleWaterSubmersion(double posX, double posY, double posZ, Trajectories.TrajectoryProps props) {
      AxisAlignedBB entityBox = this.getEntityBox(posX, posY, posZ, props);
      double submersion = 0.0;

      for (int slice = 0; slice < 5; slice++) {
         double boxHeight = entityBox.maxY - entityBox.minY;
         double minSliceY = entityBox.minY + boxHeight * slice / 5.0;
         double maxSliceY = entityBox.minY + boxHeight * (slice + 1) / 5.0;
         AxisAlignedBB sliceBox = new AxisAlignedBB(entityBox.minX, minSliceY, entityBox.minZ, entityBox.maxX, maxSliceY, entityBox.maxZ);
         if (mc.theWorld.isAABBInMaterial(sliceBox, Material.water)) {
            submersion += 0.2;
         }
      }

      return submersion;
   }

   private void applyWaterFlowAcceleration(Trajectories.FluidState fluidState, double[] mot) {
      if (fluidState.inWater && !(fluidState.flowDirection.lengthVector() <= 0.0)) {
         mot[0] += fluidState.flowDirection.xCoord * 0.014;
         mot[1] += fluidState.flowDirection.yCoord * 0.014;
         mot[2] += fluidState.flowDirection.zCoord * 0.014;
      }
   }

   private void tickVelocity(Trajectories.TrajectoryProps props, Trajectories.FluidState fluidState, double[] mot) {
      double drag = fluidState.inWater ? props.dragInWater : props.drag;
      mot[0] *= drag;
      mot[1] *= drag;
      mot[2] *= drag;
      mot[1] -= props.gravity;
   }

   private void tickFishingHookVelocity(double posX, double posY, double posZ, Trajectories.TrajectoryProps props, double[] mot) {
      double drag = props.drag;
      double waterSubmersion = this.sampleWaterSubmersion(posX, posY, posZ, props);
      double buoyancy = waterSubmersion * 2.0 - 1.0;
      mot[1] += 0.04F * buoyancy;
      if (waterSubmersion > 0.0) {
         drag *= 0.9;
         mot[1] *= 0.8;
      }

      mot[0] *= drag;
      mot[1] *= drag;
      mot[2] *= drag;
   }

   private void tickPostMoveVelocity(
      double posX, double posY, double posZ, Trajectories.TrajectoryProps props, Trajectories.FluidState fluidState, double[] mot
   ) {
      if (props.physicsModel == Trajectories.PhysicsModel.FISH_HOOK) {
         this.tickFishingHookVelocity(posX, posY, posZ, props, mot);
      } else {
         if (fluidState.inLava && !fluidState.inWater) {
         }

         this.tickVelocity(props, fluidState, mot);
      }
   }

   private AxisAlignedBB expandEntityCollisionBox(AxisAlignedBB box) {
      return box.expand(0.3, 0.3, 0.3);
   }

   private AxisAlignedBB getBlockSweepBounds(Vec3 start, Vec3 end) {
      return new AxisAlignedBB(
         Math.min(start.xCoord, end.xCoord),
         Math.min(start.yCoord, end.yCoord),
         Math.min(start.zCoord, end.zCoord),
         Math.max(start.xCoord, end.xCoord),
         Math.max(start.yCoord, end.yCoord),
         Math.max(start.zCoord, end.zCoord)
      );
   }

   private AxisAlignedBB getVanillaProjectileBounds(Block block, BlockPos pos) {
      block.setBlockBoundsBasedOnState(mc.theWorld, pos);
      return block.getSelectedBoundingBox(mc.theWorld, pos);
   }

   private AxisAlignedBB intersectBoxes(AxisAlignedBB first, AxisAlignedBB second) {
      double minX = Math.max(first.minX, second.minX);
      double minY = Math.max(first.minY, second.minY);
      double minZ = Math.max(first.minZ, second.minZ);
      double maxX = Math.min(first.maxX, second.maxX);
      double maxY = Math.min(first.maxY, second.maxY);
      double maxZ = Math.min(first.maxZ, second.maxZ);
      return !(maxX - minX <= 1.0E-7) && !(maxY - minY <= 1.0E-7) && !(maxZ - minZ <= 1.0E-7) ? new AxisAlignedBB(minX, minY, minZ, maxX, maxY, maxZ) : null;
   }

   private Trajectories.BlockCollisionResult rayTraceBlockCollisionBoxes(Vec3 start, Vec3 end, Trajectories.TrajectoryProps props) {
      AxisAlignedBB sweepBounds = this.getBlockSweepBounds(start, end);
      int minX = MathHelper.floor_double(sweepBounds.minX);
      int maxX = MathHelper.floor_double(sweepBounds.maxX + 1.0);
      int minY = MathHelper.floor_double(sweepBounds.minY);
      int maxY = MathHelper.floor_double(sweepBounds.maxY + 1.0);
      int minZ = MathHelper.floor_double(sweepBounds.minZ);
      int maxZ = MathHelper.floor_double(sweepBounds.maxZ + 1.0);
      if (!mc.theWorld.isAreaLoaded(new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ), true)) {
         return new Trajectories.BlockCollisionResult(null, Double.MAX_VALUE);
      }

      List<AxisAlignedBB> collisionBoxes = new ArrayList<>();
      MutableBlockPos mutablePos = new MutableBlockPos();
      MovingObjectPosition bestHit = null;
      double bestDistanceSq = Double.MAX_VALUE;

      for (int x = minX; x < maxX; x++) {
         for (int y = minY; y < maxY; y++) {
            for (int z = minZ; z < maxZ; z++) {
               mutablePos.set(x, y, z);
               IBlockState blockState = mc.theWorld.getBlockState(mutablePos);
               Block block = blockState.getBlock();
               if ((!props.ignoreBlockWithoutBoundingBox || block.getCollisionBoundingBox(mc.theWorld, mutablePos, blockState) != null)
                  && block.canCollideCheck(blockState, false)) {
                  collisionBoxes.clear();
                  AxisAlignedBB vanillaProjectileBounds = this.getVanillaProjectileBounds(block, mutablePos);
                  block.addCollisionBoxesToList(mc.theWorld, mutablePos, blockState, sweepBounds, collisionBoxes, null);

                  for (AxisAlignedBB collisionBox : collisionBoxes) {
                     AxisAlignedBB projectileCollisionBox = this.intersectBoxes(collisionBox, vanillaProjectileBounds);
                     if (projectileCollisionBox != null) {
                        MovingObjectPosition hit = projectileCollisionBox.calculateIntercept(start, end);
                        if (hit != null) {
                           double distanceSq = start.squareDistanceTo(hit.hitVec);
                           if (distanceSq + 1.0E-7 < bestDistanceSq) {
                              bestDistanceSq = distanceSq;
                              bestHit = new MovingObjectPosition(hit.hitVec, hit.sideHit, new BlockPos(mutablePos));
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      return new Trajectories.BlockCollisionResult(bestHit, bestDistanceSq);
   }

   private Trajectories.BlockCollisionResult getNearestBlockCollision(Vec3 start, Vec3 end, Trajectories.TrajectoryProps props) {
      MovingObjectPosition vanillaHit = mc.theWorld.rayTraceBlocks(start, end, false, props.ignoreBlockWithoutBoundingBox, false);
      double vanillaDistanceSq = vanillaHit != null ? start.squareDistanceTo(vanillaHit.hitVec) : Double.MAX_VALUE;
      Trajectories.BlockCollisionResult collisionBoxHit = this.rayTraceBlockCollisionBoxes(start, end, props);
      return collisionBoxHit.hit != null && collisionBoxHit.distanceSq + 1.0E-7 < vanillaDistanceSq
         ? collisionBoxHit
         : new Trajectories.BlockCollisionResult(vanillaHit, vanillaDistanceSq);
   }

   private List<double[]> clipRenderPoints(List<double[]> renderPoints, double hiddenDistance) {
      if (!(hiddenDistance <= 0.0) && renderPoints.size() >= 2) {
         List<double[]> clippedPoints = new ArrayList<>();
         double remainingDistance = hiddenDistance;
         double[] previousPoint = renderPoints.get(0);

         for (int i = 1; i < renderPoints.size(); i++) {
            double[] currentPoint = renderPoints.get(i);
            double deltaX = currentPoint[0] - previousPoint[0];
            double deltaY = currentPoint[1] - previousPoint[1];
            double deltaZ = currentPoint[2] - previousPoint[2];
            double segmentLength = Math.sqrt(deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ);
            if (remainingDistance > 0.0) {
               if (segmentLength <= 1.0E-7) {
                  previousPoint = currentPoint;
                  continue;
               }

               if (segmentLength <= remainingDistance) {
                  remainingDistance -= segmentLength;
                  previousPoint = currentPoint;
                  continue;
               }

               double t = remainingDistance / segmentLength;
               clippedPoints.add(new double[]{previousPoint[0] + deltaX * t, previousPoint[1] + deltaY * t, previousPoint[2] + deltaZ * t});
               clippedPoints.add(currentPoint);
               remainingDistance = 0.0;
            } else {
               clippedPoints.add(currentPoint);
            }

            previousPoint = currentPoint;
         }

         return clippedPoints;
      } else {
         return renderPoints;
      }
   }

   private ItemStack getHeldProjectile(EntityPlayer player) {
      ItemStack held = player.getHeldItem();
      if (held == null) {
         return null;
      } else {
         Item item = held.getItem();
         if (item == Items.ender_pearl || item == Items.snowball || item == Items.egg || item == Items.experience_bottle) {
            return held;
         } else if (item == Items.potionitem) {
            return ItemPotion.isSplash(held.getMetadata()) ? held : null;
         } else if (item instanceof ItemBow) {
            return held;
         } else {
            return item == Items.fishing_rod ? held : null;
         }
      }
   }

   @SubscribeEvent
   public void onRenderWorld(RenderWorldLastEvent e) {
      if (Utils.nullCheck() && mc.theWorld != null) {
         this.renderItemTrajectories(e.partialTicks);
         EntityPlayer player = mc.thePlayer;
         float partialTicks = e.partialTicks;
         ItemStack heldStack = this.getHeldProjectile(player);
         if (!this.onlyWhenHolding.isToggled() || heldStack != null) {
            if (heldStack != null) {
               Item item = heldStack.getItem();
               Trajectories.TrajectoryProps props = this.getProjectileProperties(item, player, partialTicks);
               if (props != null) {
                  double velocity = props.initialVelocity;
                  if (item == Items.snowball && this.isHypixelBedwars() && this.isBedbugSnowball(heldStack)) {
                     velocity = 1.75;
                  }

                  if (item != Items.bow || !this.disableUnchargedBow.isToggled() || player.isUsingItem() && !(velocity < 0.1)) {
                     float yaw = (float)Math.toRadians(player.rotationYaw);
                     float pitch = (float)Math.toRadians(player.rotationPitch);
                     double posX = player.lastTickPosX + (player.posX - player.lastTickPosX) * partialTicks - MathHelper.cos(yaw) * 0.16F;
                     double posY = player.lastTickPosY + (player.posY - player.lastTickPosY) * partialTicks + player.getEyeHeight() - 0.1;
                     double posZ = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * partialTicks - MathHelper.sin(yaw) * 0.16F;
                     double hiddenRenderDistance = mc.gameSettings.thirdPersonView == 0 ? 0.5 : 0.0;
                     double motX = -MathHelper.sin(yaw) * MathHelper.cos(pitch);
                     double motY = -MathHelper.sin(pitch);
                     double motZ = MathHelper.cos(yaw) * MathHelper.cos(pitch);
                     double len = Math.sqrt(motX * motX + motY * motY + motZ * motZ);
                     motX /= len;
                     motY /= len;
                     motZ /= len;
                     motX *= velocity;
                     motY *= velocity;
                     motZ *= velocity;
                     if (this.addPlayerVelocity.isToggled()) {
                        motX += player.motionX;
                        motY += player.onGround ? 0.0 : player.motionY;
                        motZ += player.motionZ;
                     }

                     double[] mot = new double[]{motX, motY, motZ};
                     if (props.requiresInitialTickCorrection) {
                        Trajectories.FluidState fluidState = this.sampleFluidState(posX, posY, posZ, props);
                        this.applyWaterFlowAcceleration(fluidState, mot);
                        this.tickVelocity(props, fluidState, mot);
                        motX = mot[0];
                        motY = mot[1];
                        motZ = mot[2];
                     }

                     this.pointCount = 0;
                     MovingObjectPosition hitBlock = null;
                     Entity hitEntity = null;
                     AxisAlignedBB hitEntityBox = null;
                     int hitType = 0;
                     Vec3 hitPos = null;
                     EnumFacing hitFace = EnumFacing.UP;
                     Vec3 terminalPos = null;
                     RenderManager rm = mc.getRenderManager();
                     int maxSteps = (int)this.maxTicks.getInput();
                     int SUB = 4;
                     double hw = props.hitboxRadius;

                     for (int i = 0; i < maxSteps; i++) {
                        Trajectories.FluidState fluidState = this.sampleFluidState(posX, posY, posZ, props);
                        mot[0] = motX;
                        mot[1] = motY;
                        mot[2] = motZ;
                        this.applyWaterFlowAcceleration(fluidState, mot);
                        motX = mot[0];
                        motY = mot[1];
                        motZ = mot[2];
                        double nextX = posX + motX;
                        double nextY = posY + motY;
                        double nextZ = posZ + motZ;
                        Vec3 start = new Vec3(posX, posY, posZ);
                        Vec3 end = new Vec3(nextX, nextY, nextZ);
                        Trajectories.BlockCollisionResult blockCollision = this.getNearestBlockCollision(start, end, props);
                        MovingObjectPosition blockMop = blockCollision.hit;
                        double blockDistSq = blockCollision.distanceSq;
                        Vec3 clampedEnd = blockMop != null ? new Vec3(blockMop.hitVec.xCoord, blockMop.hitVec.yCoord, blockMop.hitVec.zCoord) : end;
                        AxisAlignedBB broadBox = new AxisAlignedBB(posX - hw, posY - hw, posZ - hw, posX + hw, posY + hw, posZ + hw)
                           .addCoord(motX, motY, motZ)
                           .expand(1.0, 1.0, 1.0);
                        List<Entity> candidates = mc.theWorld.getEntitiesWithinAABBExcludingEntity(mc.getRenderViewEntity(), broadBox);
                        Entity bestEntity = null;
                        Vec3 bestHitVec = null;
                        EnumFacing bestHitFace = null;
                        AxisAlignedBB bestBox = null;
                        double bestDistSq = blockDistSq;

                        for (Entity en : candidates) {
                           if (en instanceof EntityLivingBase
                              && !(en instanceof EntityArmorStand)
                              && en.canBeCollidedWith()
                              && ((EntityLivingBase)en).deathTime == 0
                              && (!(en instanceof EntityPlayer) || !AntiBot.isBot(en))) {
                              AxisAlignedBB entityBox = en.getEntityBoundingBox();
                              AxisAlignedBB expandedEntityBox = this.expandEntityCollisionBox(entityBox);
                              MovingObjectPosition mop = expandedEntityBox.calculateIntercept(start, clampedEnd);
                              if (mop != null) {
                                 double dSq = start.squareDistanceTo(mop.hitVec);
                                 if (dSq + 1.0E-7 < bestDistSq) {
                                    bestDistSq = dSq;
                                    bestEntity = en;
                                    bestHitVec = mop.hitVec;
                                    bestHitFace = mop.sideHit;
                                    bestBox = expandedEntityBox;
                                 }
                              }
                           }
                        }

                        if (bestEntity != null) {
                           double hitT = Math.sqrt(bestDistSq) / Math.sqrt(motX * motX + motY * motY + motZ * motZ);
                           hitT = Math.max(0.0, Math.min(1.0, hitT));
                           int subCount = (int)Math.ceil(hitT * 4.0);

                           for (int s = 0; s < subCount; s++) {
                              double t = s / 4.0;
                              this.addPoint(posX + motX * t - rm.viewerPosX, posY + motY * t - rm.viewerPosY, posZ + motZ * t - rm.viewerPosZ);
                           }

                           this.addPoint(bestHitVec.xCoord - rm.viewerPosX, bestHitVec.yCoord - rm.viewerPosY, bestHitVec.zCoord - rm.viewerPosZ);
                           hitEntity = bestEntity;
                           hitEntityBox = bestBox;
                           hitType = 1;
                           hitPos = bestHitVec;
                           hitFace = bestHitFace;
                           break;
                        }

                        if (blockMop != null) {
                           Vec3 hitVec = blockMop.hitVec;
                           int side = blockMop.sideHit.getIndex();
                           hitType = side != 0 && side != 1 ? 2 : 3;
                           hitPos = hitVec;
                           hitFace = blockMop.sideHit;
                           double segLenSq = motX * motX + motY * motY + motZ * motZ;
                           double hitDx = hitVec.xCoord - posX;
                           double hitDy = hitVec.yCoord - posY;
                           double hitDz = hitVec.zCoord - posZ;
                           double hitT = segLenSq > 0.0 ? Math.sqrt((hitDx * hitDx + hitDy * hitDy + hitDz * hitDz) / segLenSq) : 0.0;
                           hitT = Math.max(0.0, Math.min(1.0, hitT));
                           int subCount = (int)Math.ceil(hitT * 4.0);

                           for (int s = 0; s < subCount; s++) {
                              double t = s / 4.0;
                              this.addPoint(posX + motX * t - rm.viewerPosX, posY + motY * t - rm.viewerPosY, posZ + motZ * t - rm.viewerPosZ);
                           }

                           this.addPoint(hitVec.xCoord - rm.viewerPosX, hitVec.yCoord - rm.viewerPosY, hitVec.zCoord - rm.viewerPosZ);
                           hitBlock = blockMop;
                           break;
                        }

                        for (int s = 0; s < 4; s++) {
                           double t = s / 4.0;
                           this.addPoint(posX + motX * t - rm.viewerPosX, posY + motY * t - rm.viewerPosY, posZ + motZ * t - rm.viewerPosZ);
                        }

                        posX = nextX;
                        posY = nextY;
                        posZ = nextZ;
                        terminalPos = new Vec3(posX, posY, posZ);
                        mot[0] = motX;
                        mot[1] = motY;
                        mot[2] = motZ;
                        this.tickPostMoveVelocity(posX, posY, posZ, props, fluidState, mot);
                        motX = mot[0];
                        motY = mot[1];
                        motZ = mot[2];
                        if (posY < -64.0) {
                           break;
                        }
                     }

                     if (hitPos == null && props.physicsModel == Trajectories.PhysicsModel.FISH_HOOK && terminalPos != null) {
                        hitPos = terminalPos;
                     }
                     int index = switch (hitType) {
                        case 1 -> this.enemyColor.getColor();
                        case 2 -> this.wallColor.getColor();
                        case 3 -> this.groundColor.getColor();
                        default -> this.defaultColor.getColor();
                     };
                     float r = (index >> 16 & 0xFF) / 255.0F;
                     float g = (index >> 8 & 0xFF) / 255.0F;
                     float b = (index & 0xFF) / 255.0F;
                     GL11.glPushMatrix();
                     GL11.glEnable(2848);
                     GL11.glBlendFunc(770, 771);
                     GL11.glEnable(3042);
                     GL11.glDisable(3553);
                     GL11.glDisable(2929);
                     GL11.glDepthMask(false);
                     float lineW = (float)this.lineThickness.getInput();
                     GL11.glColor4f(r, g, b, 1.0F);
                     GL11.glLineWidth(lineW);
                     GL11.glBegin(3);
                     boolean first = true;

                     for (double[] pt : this.clipRenderPoints(this.pointPool.subList(0, this.pointCount), hiddenRenderDistance)) {
                        if (first && this.shortenLine.isToggled()) {
                           first = false;
                        } else {
                           first = false;
                           GL11.glVertex3d(pt[0], pt[1], pt[2]);
                        }
                     }

                     GL11.glEnd();
                     if (hitEntity != null && this.highlightEntities.isToggled() && hitEntityBox != null) {
                        double ex = hitEntity.lastTickPosX + (hitEntity.posX - hitEntity.lastTickPosX) * partialTicks;
                        double ey = hitEntity.lastTickPosY + (hitEntity.posY - hitEntity.lastTickPosY) * partialTicks;
                        double ez = hitEntity.lastTickPosZ + (hitEntity.posZ - hitEntity.lastTickPosZ) * partialTicks;
                        AxisAlignedBB renderBox = new AxisAlignedBB(
                           hitEntityBox.minX - hitEntity.posX + ex,
                           hitEntityBox.minY - hitEntity.posY + ey,
                           hitEntityBox.minZ - hitEntity.posZ + ez,
                           hitEntityBox.maxX - hitEntity.posX + ex,
                           hitEntityBox.maxY - hitEntity.posY + ey,
                           hitEntityBox.maxZ - hitEntity.posZ + ez
                        );
                        GL11.glColor4f(r, g, b, 1.0F);
                        RenderUtils.drawOutlinedBox(renderBox, rm.viewerPosX, rm.viewerPosY, rm.viewerPosZ);
                     } else if (hitBlock != null && !this.showLanding.isToggled()) {
                        BlockPos bpos = hitBlock.getBlockPos();
                        AxisAlignedBB selBox = BlockUtils.getBlockSelectionBox(bpos);
                        if (selBox != null) {
                           GL11.glColor4f(r, g, b, 1.0F);
                           RenderUtils.drawOutlinedBox(selBox, rm.viewerPosX, rm.viewerPosY, rm.viewerPosZ);
                        }
                     }

                     if (this.showLanding.isToggled() && hitPos != null) {
                        this.renderLandingIndicator(hitPos, hitFace, rm.viewerPosX, rm.viewerPosY, rm.viewerPosZ, r, g, b, hitType);
                     }

                     GL11.glDisable(3042);
                     GL11.glEnable(3553);
                     GL11.glEnable(2929);
                     GL11.glDepthMask(true);
                     GL11.glDisable(2848);
                     GL11.glPopMatrix();
                  }
               }
            }
         }
      }
   }

   private void addPoint(double x, double y, double z) {
      if (this.pointCount == this.pointPool.size()) {
         this.pointPool.add(new double[3]);
      }

      double[] point = this.pointPool.get(this.pointCount++);
      point[0] = x;
      point[1] = y;
      point[2] = z;
   }

   private void renderLandingIndicator(Vec3 hitPos, EnumFacing hitFace, double camX, double camY, double camZ, float r, float g, float b, int hitType) {
      if (this.target.getInput() == 0.0) {
         ProjectileTrajectoryRenderer.renderCrossIndicator(
            hitPos, hitFace, camX, camY, camZ, r, g, b, this.autoScale.isToggled(), (float)this.lineThickness.getInput()
         );
      } else {
         double boxSize = hitType == 1 ? 0.4 : 0.2;
         AxisAlignedBB worldBox = new AxisAlignedBB(
            hitPos.xCoord - boxSize,
            hitPos.yCoord - boxSize,
            hitPos.zCoord - boxSize,
            hitPos.xCoord + boxSize,
            hitPos.yCoord + boxSize,
            hitPos.zCoord + boxSize
         );
         GL11.glLineWidth(2.0F);
         GL11.glColor4f(r, g, b, 1.0F);
         RenderUtils.drawOutlinedBox(worldBox, camX, camY, camZ);
         AxisAlignedBB renderBox = worldBox.offset(-camX, -camY, -camZ);
         GL11.glColor4f(r, g, b, 0.3F);
         RenderUtils.drawBoundingBox(renderBox, r, g, b, 0.3F);
         double x = hitPos.xCoord - camX;
         double y = hitPos.yCoord - camY;
         double z = hitPos.zCoord - camZ;
         double crossSize = hitType == 1 ? 0.5 : 0.3;
         GL11.glLineWidth(1.5F);
         GL11.glColor4f(r, g, b, 1.0F);
         GL11.glBegin(1);
         GL11.glVertex3d(x - crossSize, y, z);
         GL11.glVertex3d(x + crossSize, y, z);
         GL11.glVertex3d(x, y - crossSize, z);
         GL11.glVertex3d(x, y + crossSize, z);
         GL11.glVertex3d(x, y, z - crossSize);
         GL11.glVertex3d(x, y, z + crossSize);
         GL11.glEnd();
      }
   }

   private static final class BlockCollisionResult {
      final MovingObjectPosition hit;
      final double distanceSq;

      BlockCollisionResult(MovingObjectPosition hit, double distanceSq) {
         this.hit = hit;
         this.distanceSq = distanceSq;
      }
   }

   private static final class FluidState {
      final boolean inWater;
      final boolean inLava;
      final Vec3 flowDirection;

      FluidState(boolean inWater, boolean inLava, Vec3 flowDirection) {
         this.inWater = inWater;
         this.inLava = inLava;
         this.flowDirection = flowDirection;
      }
   }

   private enum PhysicsModel {
      ARROW,
      THROWABLE,
      FISH_HOOK;
   }

   private static final class TrajectoryProps {
      final Trajectories.PhysicsModel physicsModel;
      final double gravity;
      final double drag;
      final double dragInWater;
      final double hitboxRadius;
      final double width;
      final double height;
      final double initialVelocity;
      final boolean requiresInitialTickCorrection;
      final boolean ignoreBlockWithoutBoundingBox;

      TrajectoryProps(
         Trajectories.PhysicsModel physicsModel,
         double gravity,
         double drag,
         double dragInWater,
         double hitboxRadius,
         double width,
         double height,
         double initialVelocity,
         boolean requiresInitialTickCorrection,
         boolean ignoreBlockWithoutBoundingBox
      ) {
         this.physicsModel = physicsModel;
         this.gravity = gravity;
         this.drag = drag;
         this.dragInWater = dragInWater;
         this.hitboxRadius = hitboxRadius;
         this.width = width;
         this.height = height;
         this.initialVelocity = initialVelocity;
         this.requiresInitialTickCorrection = requiresInitialTickCorrection;
         this.ignoreBlockWithoutBoundingBox = ignoreBlockWithoutBoundingBox;
      }
   }
}
