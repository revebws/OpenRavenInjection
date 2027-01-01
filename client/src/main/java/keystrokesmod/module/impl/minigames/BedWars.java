package keystrokesmod.module.impl.minigames;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.ClientChatReceivedEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import io.github.raveninjection.client.event.game.TickEvent;
import io.github.raveninjection.client.event.game.GuiScreenEvent.MouseInputEvent.Pre;
import io.github.raveninjection.client.event.game.PlayerUseItemEvent.Finish;
import io.github.raveninjection.client.platform.NativeHooks;
import io.github.raveninjection.client.platform.NativeSymbols;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import keystrokesmod.Raven;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.minigames.SkyWars.SpawnEggInfo;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.BlockUtils;
import keystrokesmod.utility.DragonDivePrediction;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.DragonDivePrediction.Result;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockObsidian;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemEnderPearl;
import net.minecraft.item.ItemFireball;
import net.minecraft.item.ItemMonsterPlacer;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.server.S23PacketBlockChange;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.StringUtils;
import net.minecraft.util.Vec3;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

public class BedWars extends Module {
   private static final long MAGIC_MILK_DURATION_MS = 30000L;
   private static final long CLOSEST_ENEMY_ANIMATION_DURATION_MS = 100L;
   private static final int DRAGON_COLOR = new Color(214, 91, 191).getRGB();
   private static final int[] DRAGON_BLOCK_FACES = new int[]{0, 1, 3, 2, 4, 6, 7, 5, 0, 4, 5, 1, 2, 3, 7, 6, 0, 2, 6, 4, 1, 5, 7, 3};
   private static final int[] DRAGON_BLOCK_EDGES = new int[]{0, 1, 0, 2, 0, 4, 1, 3, 1, 5, 2, 3, 2, 6, 3, 7, 4, 5, 4, 6, 5, 7, 6, 7};
   private static final Set<String> SHOPS = new HashSet<>(
      Arrays.asList("Quick Buy", "Blocks", "Melee", "Armor", "Tools", "Ranged", "Potions", "Utility", "Rotating Items", "Purchase Enemy Tracker")
   );
   private static final Pattern SCOREBOARD_DATE = Pattern.compile("\\d{1,2}/\\d{1,2}/\\d{2,4}");
   private static final double OWN_BED_PROTECTION_RADIUS_SQ = 800.0;
   private static final int OWN_BED_SEARCH_HORIZONTAL_RADIUS = 24;
   private static final int OWN_BED_SEARCH_VERTICAL_RADIUS = 6;
   private final SliderSetting closestEnemy;
   private final SliderSetting alertInterval;
   private final ButtonSetting instantShop;
   private final ButtonSetting whitelistOwnBed;
   private final ButtonSetting magicMilkTimer;
   private final ButtonSetting dragon;
   private final ButtonSetting removeGameId;
   private final ButtonSetting targetUnicorn;
   private ButtonSetting bow;
   private ButtonSetting diamondArmor;
   private ButtonSetting dreamDefender;
   private ButtonSetting fireball;
   private ButtonSetting enderPearl;
   private ButtonSetting knockbackStick;
   private ButtonSetting magicMilk;
   private ButtonSetting obsidian;
   private ButtonSetting potions;
   private ButtonSetting rotationItems;
   private ButtonSetting waterBucket;
   private ButtonSetting ignoreTeammate;
   private ButtonSetting shouldPing;
   private List<String> armoredPlayer = new ArrayList<>();
   private Map<String, String> lastHeldMap = new ConcurrentHashMap<>();
   private Map<String, Long> lastAlertMap = new ConcurrentHashMap<>();
   private Map<BlockPos, Long> obsidianPos = new HashMap<>();
   public List<SpawnEggInfo> entitySpawnQueue = new ArrayList<>();
   public List<Integer> spawnedMobs = new ArrayList<>();
   private BlockPos spawnAnchor;
   private Vec3 ownBedCenter;
   private boolean ownBedDestroyed;
   private boolean pendingSpawnAnchorCapture;
   private boolean waitingForRespawn;
   private long respawnMessageTime;
   private long magicMilkExpiresAt;
   private double dragonDistance = -1.0;
   private final Map<EntityDragon, DragonDivePrediction> dragonDivePredictions = new HashMap<>();
   private final Map<EntityDragon, BedWars.DragonConeVisual> dragonConeVisuals = new HashMap<>();
   private float closestEnemyPosX = Float.NaN;
   private float closestEnemyPosY = Float.NaN;
   private float closestEnemyRelativePosX = Float.NaN;
   private float closestEnemyRelativePosY = Float.NaN;
   private final BedWars.EnemyHudLayout closestEnemyLayout = new BedWars.EnemyHudLayout();
   private final BedWars.EnemyHudLayout dragonHudLayout = new BedWars.EnemyHudLayout();
   private float dragonPosX = Float.NaN;
   private float dragonPosY = Float.NaN;
   private float dragonRelativePosX = Float.NaN;
   private float dragonRelativePosY = Float.NaN;
   private float magicMilkPosX = Float.NaN;
   private float magicMilkPosY = Float.NaN;
   private float magicMilkRelativePosX = Float.NaN;
   private float magicMilkRelativePosY = Float.NaN;
   private int OBSIDIAN_COLOR = new Color(106, 13, 173).getRGB();

   public BedWars() {
      super("Bed Wars", category.minigames);
      this.registerSetting(this.instantShop = new ButtonSetting("Instant shop", true));
      this.registerSetting(this.removeGameId = new ButtonSetting("Remove game id", false));
      this.registerSetting(this.targetUnicorn = new ButtonSetting("Target unicorn", false));
      this.registerSetting(this.whitelistOwnBed = new ButtonSetting("Whitelist own bed", true));
      this.registerSetting(new DescriptionSetting("Game alerts"));
      this.registerSetting(this.alertInterval = new SliderSetting("Alert interval", " second", 5.0, 0.0, 30.0, 1.0));
      this.registerSetting(this.bow = new ButtonSetting("Bow", true));
      this.registerSetting(this.diamondArmor = new ButtonSetting("Diamond armor", true));
      this.registerSetting(this.dreamDefender = new ButtonSetting("Dream defender", true));
      this.registerSetting(this.fireball = new ButtonSetting("Fireball", false));
      this.registerSetting(this.knockbackStick = new ButtonSetting("Knockback stick", true));
      this.registerSetting(this.magicMilk = new ButtonSetting("Magic milk", true));
      this.registerSetting(this.obsidian = new ButtonSetting("Obsidian", true));
      this.registerSetting(this.enderPearl = new ButtonSetting("Ender pearl", true));
      this.registerSetting(this.potions = new ButtonSetting("Potions", true));
      this.registerSetting(this.rotationItems = new ButtonSetting("Rotation items", true));
      this.registerSetting(this.waterBucket = new ButtonSetting("Water bucket", true));
      this.registerSetting(this.ignoreTeammate = new ButtonSetting("Ignore teammates", false, "Ignore teammate"));
      this.registerSetting(this.shouldPing = new ButtonSetting("Should ping", true));
      this.registerSetting(new DescriptionSetting("HUD"));
      this.registerSetting(this.closestEnemy = new SliderSetting("Closest enemy", true, 1.0, 1.0, 10.0, 1.0));
      this.registerSetting(this.dragon = new ButtonSetting("Dragon", true));
      this.registerSetting(this.magicMilkTimer = new ButtonSetting("Magic milk timer", true));
      this.registerSetting(new ButtonSetting("Edit positions", () -> mc.displayGuiScreen(new BedWars.EditPositionsScreen())));
      this.closetModule = true;
      this.liteModule = true;
   }

   public static boolean shouldTargetUnicorn() {
      return ModuleManager.bedwars != null
         && ModuleManager.bedwars.isEnabled()
         && ModuleManager.bedwars.targetUnicorn.isToggled()
         && Utils.getBedwarsStatus() == 2;
   }

   public String filterScoreboardLine(String line) {
      if (!this.removeGameId.isToggled()) {
         return line;
      }

      String visibleLine = StringUtils.stripControlCodes(line);
      Matcher date = SCOREBOARD_DATE.matcher(visibleLine);
      if (date.find() && !visibleLine.substring(date.end()).trim().isEmpty()) {
         int bedWarsStatus = Utils.getBedwarsStatus();
         if (bedWarsStatus != 1 && bedWarsStatus != 2) {
            return line;
         }

         int rawIndex = 0;
         int visibleIndex = 0;

         while (rawIndex < line.length() && visibleIndex < date.end()) {
            if (line.charAt(rawIndex) == 167 && rawIndex + 1 < line.length()) {
               rawIndex += 2;
            } else {
               rawIndex++;
               visibleIndex++;
            }
         }

         return line.substring(0, rawIndex);
      } else {
         return line;
      }
   }

   @Override
   public void onDisable() {
      this.entitySpawnQueue.clear();
      this.spawnedMobs.clear();
      this.lastAlertMap.clear();
      this.resetSpawnTracking();
      this.magicMilkExpiresAt = 0L;
      this.resetDragonHud();
      this.resetClosestEnemyHud();
   }

   @Override
   public void guiButtonToggled(ButtonSetting setting) {
      if (setting == this.dragon && !this.dragon.isToggled()) {
         this.resetDragonHud();
      }
   }

   private boolean dragonFeaturesEnabled() {
      return this.dragon.isToggled() && (Raven.DEBUG || Utils.getBedwarsStatus() == 2);
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onRenderWorld(RenderWorldLastEvent e) {
      this.dragonDistance = -1.0;
      if (Utils.nullCheck() && this.dragonFeaturesEnabled()) {
         boolean bedWarsRules = Utils.getBedwarsStatus() == 2;
         Set<EntityDragon> activeDragons = new HashSet<>();

         for (Entity entity : mc.theWorld.loadedEntityList) {
            if (entity instanceof EntityDragon dragonEntity) {
               activeDragons.add(dragonEntity);
               this.renderDragon(dragonEntity, e.partialTicks);
               DragonDivePrediction prediction = this.dragonDivePredictions.computeIfAbsent(dragonEntity, DragonDivePrediction::new);
               this.renderDragonDive(dragonEntity, prediction.update(bedWarsRules), e.partialTicks);
               double distance = Math.sqrt(mc.thePlayer.getDistanceSqToEntity(entity));
               if (this.dragonDistance < 0.0 || distance < this.dragonDistance) {
                  this.dragonDistance = distance;
               }
            }
         }

         this.dragonDivePredictions.keySet().retainAll(activeDragons);
         this.dragonConeVisuals.keySet().retainAll(activeDragons);
      } else {
         this.dragonDivePredictions.clear();
         this.dragonConeVisuals.clear();
      }

      if (Utils.nullCheck() && this.obsidian.isToggled()) {
         if (this.obsidianPos.isEmpty()) {
            return;
         }

         try {
            List<BlockPos> blocksToRender = new ArrayList<>();
            Iterator<Entry<BlockPos, Long>> iterator = this.obsidianPos.entrySet().iterator();

            while (iterator.hasNext()) {
               Entry<BlockPos, Long> entry = iterator.next();
               BlockPos blockPos = entry.getKey();
               Long receivedMs = entry.getValue();
               if (!(mc.theWorld.getBlockState(blockPos).getBlock() instanceof BlockObsidian)
                  && Utils.timeBetween(System.currentTimeMillis(), receivedMs) >= 500L) {
                  iterator.remove();
               } else {
                  blocksToRender.add(blockPos);
               }
            }

            this.renderObsidianOverlays(this.mergeObsidianBounds(blocksToRender));
         } catch (Exception exception) {
         }
      }
   }

   private void renderDragon(EntityDragon entity, float partialTicks) {
      RenderManager renderManager = mc.getRenderManager();
      double x = entity.lastTickPosX + (entity.posX - entity.lastTickPosX) * partialTicks - renderManager.viewerPosX;
      double y = entity.lastTickPosY + (entity.posY - entity.lastTickPosY) * partialTicks - renderManager.viewerPosY;
      double z = entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ) * partialTicks - renderManager.viewerPosZ;
      AxisAlignedBB bounds = entity.getEntityBoundingBox().expand(2.0, 0.0, 2.0);
      AxisAlignedBB box = new AxisAlignedBB(
         bounds.minX - entity.posX + x,
         bounds.minY - entity.posY + y,
         bounds.minZ - entity.posZ + z,
         bounds.maxX - entity.posX + x,
         bounds.maxY - entity.posY + y - 3.0,
         bounds.maxZ - entity.posZ + z
      );
      GL11.glPushAttrib(1048575);

      try {
         GL11.glBlendFunc(770, 771);
         GL11.glEnable(3042);
         GL11.glDisable(3553);
         GL11.glDisable(2929);
         GL11.glDepthMask(false);
         GL11.glColor4f((DRAGON_COLOR >> 16 & 0xFF) / 255.0F, (DRAGON_COLOR >> 8 & 0xFF) / 255.0F, (DRAGON_COLOR & 0xFF) / 255.0F, 1.0F);
         GL11.glEnable(2848);
         GL11.glLineWidth(2.0F);
         RenderGlobal.drawSelectionBoundingBox(box);
      } finally {
         GL11.glPopAttrib();
      }
   }

   private void renderDragonDive(EntityDragon entity, Result prediction, float partialTicks) {
      BedWars.DragonConeVisual visual = this.dragonConeVisuals.computeIfAbsent(entity, ignored -> new BedWars.DragonConeVisual());
      Vec3 markerImpact = visual.update(prediction);
      if (markerImpact != null || !prediction.blocks.isEmpty()) {
         RenderManager renderManager = mc.getRenderManager();
         GL11.glPushAttrib(1048575);

         try {
            GL11.glEnable(3042);
            GL11.glBlendFunc(770, 771);
            GL11.glDisable(3553);
            GL11.glDisable(2896);
            GL11.glDisable(2912);
            GL11.glDisable(2884);
            GL11.glDisable(2929);
            GL11.glDepthMask(false);
            GL11.glEnable(2848);
            GL11.glLineWidth(1.5F);
            GL11.glColor4f(0.62F, 0.25F, 1.0F, 0.14F);
            GL11.glBegin(7);

            for (BlockPos pos : prediction.blocks) {
               if (!mc.theWorld.isAirBlock(pos)) {
                  this.emitDragonBlockVertices(pos, DRAGON_BLOCK_FACES, renderManager);
               }
            }

            GL11.glEnd();
            GL11.glColor4f(0.72F, 0.36F, 1.0F, 0.65F);
            GL11.glBegin(1);

            for (BlockPos pos : prediction.blocks) {
               if (!mc.theWorld.isAirBlock(pos)) {
                  this.emitDragonBlockVertices(pos, DRAGON_BLOCK_EDGES, renderManager);
               }
            }

            GL11.glEnd();
            if (markerImpact != null) {
               AxisAlignedBB head = entity.dragonPartHead.getEntityBoundingBox();
               Vec3 headOrigin = new Vec3(
                  (head.minX + head.maxX) * 0.5 + (entity.lastTickPosX - entity.posX) * (1.0 - partialTicks),
                  (head.minY + head.maxY) * 0.5 + (entity.lastTickPosY - entity.posY) * (1.0 - partialTicks),
                  (head.minZ + head.maxZ) * 0.5 + (entity.lastTickPosZ - entity.posZ) * (1.0 - partialTicks)
               );
               GL11.glColor4f(0.68F, 0.3F, 1.0F, 0.65F);
               GL11.glBegin(3);

               for (int i = 0; i < prediction.path.size(); i++) {
                  Vec3 point = i == prediction.path.size() - 1 ? markerImpact : (i == 0 ? headOrigin : prediction.path.get(i));
                  GL11.glVertex3d(point.xCoord - renderManager.viewerPosX, point.yCoord - renderManager.viewerPosY, point.zCoord - renderManager.viewerPosZ);
               }

               GL11.glEnd();
               double x = markerImpact.xCoord - renderManager.viewerPosX;
               double y = markerImpact.yCoord - renderManager.viewerPosY;
               double z = markerImpact.zCoord - renderManager.viewerPosZ;
               double rotation = (entity.ticksExisted + partialTicks) * 0.1;
               double directionX = markerImpact.xCoord - headOrigin.xCoord;
               double directionY = markerImpact.yCoord - headOrigin.yCoord;
               double directionZ = markerImpact.zCoord - headOrigin.zCoord;
               double yaw = Math.toDegrees(Math.atan2(directionX, -directionZ));
               double pitch = Math.toDegrees(Math.atan2(directionY, Math.sqrt(directionX * directionX + directionZ * directionZ)));
               double radius = 0.85;
               double length = 1.8;
               int sides = 16;
               GL11.glPushMatrix();

               try {
                  GL11.glTranslated(x, y, z);
                  GL11.glRotated(-yaw, 0.0, 1.0, 0.0);
                  GL11.glRotated(pitch, 1.0, 0.0, 0.0);
                  GL11.glRotated(Math.toDegrees(rotation), 0.0, 0.0, 1.0);
                  GL11.glBegin(4);

                  for (int i = 0; i < sides; i++) {
                     double angle = i * Math.PI * 2.0 / sides;
                     double nextAngle = (i + 1) * Math.PI * 2.0 / sides;
                     float shade = i % 2 == 0 ? 1.0F : 0.72F;
                     GL11.glColor4f(0.62F * shade, 0.25F * shade, shade, 0.42F);
                     GL11.glVertex3d(0.0, 0.0, 0.0);
                     GL11.glVertex3d(Math.cos(angle) * radius, Math.sin(angle) * radius, length);
                     GL11.glVertex3d(Math.cos(nextAngle) * radius, Math.sin(nextAngle) * radius, length);
                  }

                  GL11.glEnd();
                  GL11.glColor4f(0.82F, 0.5F, 1.0F, 0.95F);
                  GL11.glLineWidth(2.0F);
                  GL11.glBegin(2);

                  for (int i = 0; i < sides; i++) {
                     double angle = i * Math.PI * 2.0 / sides;
                     GL11.glVertex3d(Math.cos(angle) * radius, Math.sin(angle) * radius, length);
                  }

                  GL11.glEnd();
                  GL11.glBegin(1);

                  for (int i = 0; i < sides; i += 4) {
                     double angle = i * Math.PI * 2.0 / sides;
                     GL11.glVertex3d(0.0, 0.0, 0.0);
                     GL11.glVertex3d(Math.cos(angle) * radius, Math.sin(angle) * radius, length);
                  }

                  GL11.glEnd();
                  return;
               } finally {
                  GL11.glPopMatrix();
               }
            }
         } finally {
            GL11.glPopAttrib();
         }
      }
   }

   private void emitDragonBlockVertices(BlockPos pos, int[] vertices, RenderManager renderManager) {
      double x = pos.getX() - renderManager.viewerPosX;
      double y = pos.getY() - renderManager.viewerPosY;
      double z = pos.getZ() - renderManager.viewerPosZ;

      for (int vertex : vertices) {
         GL11.glVertex3d(x + ((vertex & 1) == 0 ? -0.002 : 1.002), y + ((vertex & 2) == 0 ? -0.002 : 1.002), z + ((vertex & 4) == 0 ? -0.002 : 1.002));
      }
   }

   private List<AxisAlignedBB> mergeObsidianBounds(List<BlockPos> blocks) {
      List<AxisAlignedBB> bounds = new ArrayList<>();

      for (BlockPos pos : blocks) {
         bounds.add(new AxisAlignedBB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1.0, pos.getY() + 1.0, pos.getZ() + 1.0));
      }

      boolean merged;
      label32:
      do {
         merged = false;

         for (int i = 0; i < bounds.size(); i++) {
            for (int j = i + 1; j < bounds.size(); j++) {
               AxisAlignedBB combined = this.mergeAdjacentBounds(bounds.get(i), bounds.get(j));
               if (combined != null) {
                  bounds.set(i, combined);
                  bounds.remove(j);
                  merged = true;
                  continue label32;
               }
            }
         }
      } while (merged);

      return bounds;
   }

   private AxisAlignedBB mergeAdjacentBounds(AxisAlignedBB first, AxisAlignedBB second) {
      boolean sameX = first.minX == second.minX && first.maxX == second.maxX;
      boolean sameY = first.minY == second.minY && first.maxY == second.maxY;
      boolean sameZ = first.minZ == second.minZ && first.maxZ == second.maxZ;
      if (!sameY || !sameZ || first.maxX != second.minX && second.maxX != first.minX) {
         if (!sameX || !sameZ || first.maxY != second.minY && second.maxY != first.minY) {
            return !sameX || !sameY || first.maxZ != second.minZ && second.maxZ != first.minZ
               ? null
               : new AxisAlignedBB(first.minX, first.minY, Math.min(first.minZ, second.minZ), first.maxX, first.maxY, Math.max(first.maxZ, second.maxZ));
         } else {
            return new AxisAlignedBB(first.minX, Math.min(first.minY, second.minY), first.minZ, first.maxX, Math.max(first.maxY, second.maxY), first.maxZ);
         }
      } else {
         return new AxisAlignedBB(Math.min(first.minX, second.minX), first.minY, first.minZ, Math.max(first.maxX, second.maxX), first.maxY, first.maxZ);
      }
   }

   private void renderObsidianOverlays(List<AxisAlignedBB> obsidianBounds) {
      if (!obsidianBounds.isEmpty()) {
         float red = (this.OBSIDIAN_COLOR >> 16 & 0xFF) / 255.0F;
         float green = (this.OBSIDIAN_COLOR >> 8 & 0xFF) / 255.0F;
         float blue = (this.OBSIDIAN_COLOR & 0xFF) / 255.0F;
         RenderManager renderManager = mc.getRenderManager();
         GL11.glPushMatrix();
         GL11.glBlendFunc(770, 771);
         GL11.glEnable(3042);
         GL11.glDisable(3553);
         GL11.glDisable(2929);
         GL11.glDepthMask(false);

         try {
            for (AxisAlignedBB bounds : obsidianBounds) {
               AxisAlignedBB renderedBounds = bounds.offset(-renderManager.viewerPosX, -renderManager.viewerPosY, -renderManager.viewerPosZ);
               RenderUtils.drawBoundingBox(renderedBounds, red, green, blue, 0.25F);
            }
         } finally {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glEnable(3553);
            GL11.glEnable(2929);
            GL11.glDepthMask(true);
            GL11.glDisable(3042);
            GL11.glPopMatrix();
         }
      }
   }

   @SubscribeEvent
   public void onRenderTick(TickEvent.RenderTickEvent event) {
      if (event.phase == TickEvent.Phase.END && Utils.nullCheck() && !Utils.hudScreenOpen() && (!mc.gameSettings.showDebugInfo || Raven.DEBUG)) {
         boolean playingBedWars = Utils.getBedwarsStatus() == 2;
         long remainingMilkTime = this.magicMilkExpiresAt - System.currentTimeMillis();
         boolean showMagicMilkTimer = !mc.gameSettings.showDebugInfo
            && playingBedWars
            && this.magicMilkTimer.isToggled()
            && this.magicMilkExpiresAt > 0L
            && remainingMilkTime > -2000L;
         boolean showClosestEnemy = !mc.gameSettings.showDebugInfo && playingBedWars && this.closestEnemy.getInput() != -1.0;
         boolean showDragon = this.dragonFeaturesEnabled() && this.dragonDistance >= 0.0;
         if (showClosestEnemy || showMagicMilkTimer || showDragon) {
            ScaledResolution resolution = new ScaledResolution(mc);
            this.syncHudPositions(resolution);
            if (showDragon) {
               this.drawDragonHudBox(this.dragonDistance, this.dragonPosX, this.dragonPosY);
            }

            if (showClosestEnemy) {
               Vec3 bedReference = !this.ownBedDestroyed ? this.getOwnBedReference() : null;
               List<EntityPlayer> enemies = this.findClosestEnemies(bedReference, (int)this.closestEnemy.getInput());
               List<BedWars.EnemyHudEntry> entries = new ArrayList<>();

               for (EntityPlayer enemy : enemies) {
                  double distance = this.distanceToReference(enemy, bedReference);
                  String name = enemy.getDisplayName().getUnformattedText();
                  String distanceText = this.formatDistance(distance);
                  entries.add(new BedWars.EnemyHudEntry(name, distanceText, enemy.getHeldItem()));
               }

               this.drawEnemyHudBox(entries, this.closestEnemyPosX, this.closestEnemyPosY);
            }

            if (showMagicMilkTimer) {
               String text = remainingMilkTime > 0L
                  ? String.format(Locale.ROOT, "§7Magic Milk: §a%.1fs", remainingMilkTime / 1000.0)
                  : "§7Magic milk: §cFinished";
               this.drawHudBox(text, this.magicMilkPosX, this.magicMilkPosY);
            }
         }
      }
   }

   private BedWars.HudBoxBounds drawHudBox(String text, float x, float textY) {
      float horizontalPadding = 3.0F;
      float verticalPadding = 4.0F;
      float textX = x + horizontalPadding;
      float textWidth = mc.fontRendererObj.getStringWidth(text);
      float left = x - 10.0F;
      float top = textY - verticalPadding;
      float right = textX + textWidth + horizontalPadding + 1.0F;
      float bottom = textY + mc.fontRendererObj.FONT_HEIGHT + verticalPadding - 1.0F;
      RenderUtils.drawRoundedRectangle(left, top, right, bottom, 7.0F, 2013265920);
      this.enableClosestEnemyAlphaBlending();

      try {
         mc.fontRendererObj.drawString(text, textX, textY, Color.WHITE.getRGB(), true);
      } finally {
         GlStateManager.disableBlend();
      }

      return new BedWars.HudBoxBounds(left, top, right, bottom);
   }

   private BedWars.HudBoxBounds drawDragonHudBox(double distance, float x, float textY) {
      char color = (char)(distance <= 25.0 ? 99 : (distance <= 50.0 ? 54 : (distance <= 75.0 ? 101 : (distance <= 125.0 ? 97 : 50))));
      String text = "§7Dragon: §" + color + (int)distance + "m";
      this.dragonHudLayout.update(mc.fontRendererObj.getStringWidth(text), 0.0F, 0.0F);
      ScaledResolution resolution = new ScaledResolution(mc);
      float left = x - 5.0F;
      float right = x + this.dragonHudLayout.width + 4.0F;
      float top = textY - 5.0F;
      float bottom = textY + mc.fontRendererObj.FONT_HEIGHT + 3.5F;
      if (left <= 0.0F) {
         left = -3.0F;
      }

      if (right > resolution.getScaledWidth()) {
         right = resolution.getScaledWidth() + 3.0F;
      }

      right -= 0.5F;
      GL11.glPushAttrib(548865);

      try {
         this.enableClosestEnemyAlphaBlending();
         RenderUtils.drawRoundedRectangle(left, top, right, bottom, 8.0F, 2097152000);
         this.scissorEnemyHud(left, top, right, bottom, resolution);
         mc.fontRendererObj.drawString(text, x, textY, -1, true);
      } finally {
         GL11.glPopAttrib();
         GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
         GlStateManager.enableBlend();
         GlStateManager.disableBlend();
      }

      return new BedWars.HudBoxBounds(left, top, right, bottom);
   }

   private void resetDragonHud() {
      this.dragonDistance = -1.0;
      this.dragonHudLayout.initialized = false;
      this.dragonDivePredictions.clear();
      this.dragonConeVisuals.clear();
   }

   private void renderHeldItem(ItemStack heldItem, float x, float y) {
      if (heldItem.getItem() != null) {
         RenderItem renderItem = mc.getRenderItem();
         float previousZLevel = renderItem.zLevel;
         boolean previousDepthEnabled = GL11.glIsEnabled(2929);
         boolean previousDepthMask = GL11.glGetBoolean(2930);
         int previousDepthFunc = GL11.glGetInteger(2932);
         boolean previousAlphaEnabled = GL11.glIsEnabled(3008);
         int previousAlphaFunc = GL11.glGetInteger(3009);
         float previousAlphaRef = GL11.glGetFloat(3010);
         RenderHelper.enableGUIStandardItemLighting();
         renderItem.zLevel = -100.0F;
         IBakedModel model = renderItem.getItemModelMesher().getItemModel(heldItem);
         GlStateManager.pushMatrix();
         mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
         mc.getTextureManager().getTexture(TextureMap.locationBlocksTexture).setBlurMipmap(false, false);

         try {
            GlStateManager.enableAlpha();
            GlStateManager.alphaFunc(516, 0.1F);
            GlStateManager.enableDepth();
            GlStateManager.depthMask(true);
            GlStateManager.depthFunc(515);
            GlStateManager.clearDepth(1.0);
            GlStateManager.clear(256);
            GlStateManager.enableRescaleNormal();
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(770, 771);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            GlStateManager.translate(x, y, 100.0F + renderItem.zLevel);
            GlStateManager.translate(8.0F, 8.0F, 0.0F);
            GlStateManager.scale(1.0F, 1.0F, -1.0F);
            GlStateManager.scale(0.5F, 0.5F, 0.5F);
            if (model.isGui3d()) {
               GlStateManager.scale(40.0F, 40.0F, 40.0F);
               GlStateManager.rotate(210.0F, 1.0F, 0.0F, 0.0F);
               GlStateManager.rotate(-135.0F, 0.0F, 1.0F, 0.0F);
               GlStateManager.enableLighting();
            } else {
               GlStateManager.scale(64.0F, 64.0F, 64.0F);
               GlStateManager.rotate(180.0F, 1.0F, 0.0F, 0.0F);
               GlStateManager.disableLighting();
            }

            model = NativeHooks.handleCameraTransforms(model, TransformType.GUI);
            renderItem.renderItem(heldItem, model);
         } finally {
            GlStateManager.disableBlend();
            GlStateManager.disableRescaleNormal();
            GlStateManager.disableLighting();
            GlStateManager.popMatrix();
            mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
            mc.getTextureManager().getTexture(TextureMap.locationBlocksTexture).restoreLastBlurMipmap();
            renderItem.zLevel = previousZLevel;
            RenderHelper.disableStandardItemLighting();
            GlStateManager.depthFunc(previousDepthFunc);
            GlStateManager.depthMask(previousDepthMask);
            GlStateManager.clearDepth(1.0);
            if (previousDepthEnabled) {
               GlStateManager.enableDepth();
            } else {
               GlStateManager.disableDepth();
            }

            GlStateManager.alphaFunc(previousAlphaFunc, previousAlphaRef);
            if (previousAlphaEnabled) {
               GlStateManager.enableAlpha();
            } else {
               GlStateManager.disableAlpha();
            }
         }
      }
   }

   @SubscribeEvent
   public void onShopMouseInput(Pre event) {
      if (this.instantShop.isToggled()
         && Utils.nullCheck()
         && Utils.getBedwarsStatus() == 2
         && event.gui instanceof GuiChest
         && mc.thePlayer.openContainer instanceof ContainerChest
         && Mouse.getEventButton() == 0
         && Mouse.getEventButtonState()
         && !GuiScreen.isShiftKeyDown()
         && (ModuleManager.inventory == null || !ModuleManager.inventory.shouldCancelManualInventoryInput())) {
         ContainerChest container = (ContainerChest)mc.thePlayer.openContainer;
         IInventory chest = container.getLowerChestInventory();
         if (SHOPS.contains(chest.getName())) {
            GuiChest gui = (GuiChest)event.gui;
            int guiLeft = (gui.width - 176) / 2;
            int guiTop = (gui.height - (114 + chest.getSizeInventory() / 9 * 18)) / 2;
            int mouseX = Mouse.getEventX() * gui.width / mc.displayWidth - guiLeft;
            int mouseY = gui.height - Mouse.getEventY() * gui.height / mc.displayHeight - 1 - guiTop;

            for (Slot slot : container.inventorySlots) {
               if (mouseX >= slot.xDisplayPosition - 1
                  && mouseX < slot.xDisplayPosition + 17
                  && mouseY >= slot.yDisplayPosition - 1
                  && mouseY < slot.yDisplayPosition + 17) {
                  int index = Opsec.shopSlot(slot.slotNumber);
                  if (index >= 0) {
                     mc.playerController.windowClick(container.windowId, index, 2, 3, mc.thePlayer);
                  }

                  event.setCanceled(true);
                  return;
               }
            }
         }
      }
   }

   @SubscribeEvent
   public void onItemUseFinish(Finish event) {
      if (this.magicMilkTimer.isToggled()
         && Utils.nullCheck()
         && Utils.getBedwarsStatus() == 2
         && event.entityPlayer == mc.thePlayer
         && event.item != null
         && event.item.getItem() == Items.milk_bucket) {
         this.magicMilkExpiresAt = System.currentTimeMillis() + 30000L;
      }
   }

   @SubscribeEvent
   public void onWorldJoin(EntityJoinWorldEvent e) {
      if (e.entity == mc.thePlayer) {
         this.armoredPlayer.clear();
         this.lastHeldMap.clear();
         this.lastAlertMap.clear();
         this.obsidianPos.clear();
         this.entitySpawnQueue.clear();
         this.spawnedMobs.clear();
         this.resetSpawnTracking();
         this.magicMilkExpiresAt = 0L;
         this.resetDragonHud();
         this.resetClosestEnemyHud();
      } else if (e.entity instanceof EntityIronGolem) {
         if (Utils.getBedwarsStatus() != 2) {
            return;
         }

         Vec3 spawnPosition = new Vec3(e.entity.posX, e.entity.posY, e.entity.posZ);

         for (SpawnEggInfo eggInfo : this.entitySpawnQueue) {
            if (eggInfo.spawnPos.distanceTo(spawnPosition) > 3.0 || Utils.timeBetween(mc.thePlayer.ticksExisted, eggInfo.tickSpawned) > 60L) {
               return;
            }

            if (!this.entitySpawnQueue.remove(eggInfo)) {
               return;
            }

            this.spawnedMobs.add(e.entity.getEntityId());
         }
      }
   }

   @Override
   public void onUpdate() {
      if (Utils.nullCheck()) {
         if (this.pendingSpawnAnchorCapture && Utils.getBedwarsStatus() == 2) {
            this.spawnAnchor = mc.thePlayer.getPosition();
            this.ownBedCenter = this.findOwnBedCenter();
            this.pendingSpawnAnchorCapture = false;
         }

         if (Utils.getBedwarsStatus() == 2
            && (
               this.bow.isToggled()
                  || this.diamondArmor.isToggled()
                  || this.dreamDefender.isToggled()
                  || this.enderPearl.isToggled()
                  || this.fireball.isToggled()
                  || this.knockbackStick.isToggled()
                  || this.magicMilk.isToggled()
                  || this.obsidian.isToggled()
                  || this.potions.isToggled()
                  || this.rotationItems.isToggled()
                  || this.waterBucket.isToggled()
            )) {
            for (EntityPlayer p : mc.theWorld.playerEntities) {
               if (p != null && p != mc.thePlayer && !AntiBot.isBot(p) && (!this.ignoreTeammate.isToggled() || !Utils.isTeammate(p))) {
                  String name = p.getName();
                  ItemStack item = p.getHeldItem();
                  if (this.diamondArmor.isToggled()) {
                     ItemStack leggings = p.inventory.armorInventory[1];
                     if (!this.armoredPlayer.contains(name) && leggings != null && leggings.getItem() != null && leggings.getItem() == Items.diamond_leggings) {
                        this.armoredPlayer.add(name);
                        double distance = mc.thePlayer.getDistanceToEntity(p);
                        Utils.sendMessage(p.getDisplayName().getUnformattedText() + " &7has purchased &bDiamond Armor " + this.formatDistance(distance));
                        this.ping();
                     }
                  }

                  if (item != null && !this.lastHeldMap.containsKey(name)) {
                     String itemType = this.getItemType(item);
                     if (itemType != null) {
                        this.lastHeldMap.put(name, itemType);
                        double distance = mc.thePlayer.getDistanceToEntity(p);
                        this.handleAlert(p, itemType, distance);
                     }
                  } else if (this.lastHeldMap.containsKey(name)) {
                     String itemType = this.lastHeldMap.get(name);
                     if (!itemType.equals(this.getItemType(item))) {
                        this.lastHeldMap.remove(name);
                     }
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent
   public void onChat(ClientChatReceivedEvent event) {
      if (Utils.nullCheck()) {
         String strippedMessage = Utils.stripColor(event.message.getUnformattedText());
         if (strippedMessage.startsWith(" ") && strippedMessage.contains("Protect your bed and destroy the enemy beds.")) {
            this.ownBedDestroyed = false;
            this.ownBedCenter = null;
            this.pendingSpawnAnchorCapture = true;
            this.waitingForRespawn = false;
            this.magicMilkExpiresAt = 0L;
         } else if (strippedMessage.equals("You will respawn because you still have a bed!")) {
            this.waitingForRespawn = true;
            this.respawnMessageTime = System.currentTimeMillis();
         } else if (strippedMessage.equals("You have respawned!")
            && this.waitingForRespawn
            && Utils.timeBetween(System.currentTimeMillis(), this.respawnMessageTime) <= 12000L) {
            this.pendingSpawnAnchorCapture = true;
            this.waitingForRespawn = false;
         }

         if (strippedMessage.trim().startsWith("BED DESTRUCTION > Your Bed")) {
            this.ownBedDestroyed = true;
            this.waitingForRespawn = false;
         }
      }
   }

   public boolean isOwnBed(BlockPos[] pair) {
      return this.ownBedCenter != null
         && Utils.getBedwarsStatus() == 2
         && pair != null
         && pair.length >= 2
         && this.bedCenter(pair).squareDistanceTo(this.ownBedCenter) <= 0.25;
   }

   public void removeOwnBedPair(List<BlockPos[]> bedPairs) {
      if (this.shouldWhitelistOwnBed() && !bedPairs.isEmpty()) {
         BlockPos[] ownBedPair = null;
         double closestDistance = Double.POSITIVE_INFINITY;
         Vec3 spawnCenter = this.spawnAnchorCenter();

         for (BlockPos[] pair : bedPairs) {
            double distance = spawnCenter.squareDistanceTo(this.bedCenter(pair));
            if (distance < closestDistance) {
               closestDistance = distance;
               ownBedPair = pair;
            }
         }

         if (ownBedPair != null) {
            this.ownBedCenter = this.bedCenter(ownBedPair);
            bedPairs.remove(ownBedPair);
         }
      }
   }

   @SubscribeEvent
   public void onSendPacket(SendPacketEvent e) {
      if (e.getPacket() instanceof C08PacketPlayerBlockPlacement) {
         C08PacketPlayerBlockPlacement p = (C08PacketPlayerBlockPlacement)e.getPacket();
         if (p.getPlacedBlockDirection() != 255
            && p.getStack() != null
            && p.getStack().getItem() != null
            && p.getStack().getItem() instanceof ItemMonsterPlacer) {
            Class<? extends Entity> oclass = EntityList.stringToClassMapping.get(NativeHooks.spawnEggName(p.getStack()));
            if (oclass == null) {
               return;
            }

            if (NativeSymbols.simpleName(oclass).equals("EntityIronGolem")) {
               this.entitySpawnQueue.add(new SpawnEggInfo(p.getPosition(), mc.thePlayer.ticksExisted));
            }
         }
      }
   }

   @SubscribeEvent
   public void onReceivePacket(ReceivePacketEvent e) {
      if (e.getPacket() instanceof S23PacketBlockChange) {
         S23PacketBlockChange p = (S23PacketBlockChange)e.getPacket();
         if (p.getBlockState() != null && p.getBlockState().getBlock() instanceof BlockObsidian && this.isNextToBed(p.getBlockPosition())) {
            this.obsidianPos.put(p.getBlockPosition(), System.currentTimeMillis());
         }
      }
   }

   private boolean isNextToBed(BlockPos blockPos) {
      for (EnumFacing enumFacing : EnumFacing.values()) {
         BlockPos offset = blockPos.offset(enumFacing);
         if (BlockUtils.getBlock(offset) instanceof BlockBed) {
            return true;
         }
      }

      return false;
   }

   private boolean shouldWhitelistOwnBed() {
      return this.whitelistOwnBed.isToggled()
         && this.spawnAnchor != null
         && Utils.getBedwarsStatus() == 2
         && mc.thePlayer.getDistanceSq(this.spawnAnchor) <= 800.0;
   }

   private Vec3 spawnAnchorCenter() {
      return new Vec3(this.spawnAnchor.getX() + 0.5, this.spawnAnchor.getY() + 0.5, this.spawnAnchor.getZ() + 0.5);
   }

   private Vec3 getOwnBedReference() {
      return this.ownBedCenter != null ? this.ownBedCenter : (this.spawnAnchor == null ? null : this.spawnAnchorCenter());
   }

   private Vec3 findOwnBedCenter() {
      if (this.spawnAnchor == null) {
         return null;
      }

      Vec3 spawnCenter = this.spawnAnchorCenter();
      Vec3 closestBedCenter = null;
      double closestDistance = Double.POSITIVE_INFINITY;

      for (int x = -24; x <= 24; x++) {
         for (int y = -6; y <= 6; y++) {
            for (int z = -24; z <= 24; z++) {
               BlockPos position = this.spawnAnchor.add(x, y, z);
               if (BlockUtils.getBlock(position) instanceof BlockBed) {
                  Vec3 center = new Vec3(position.getX() + 0.5, position.getY() + 0.5, position.getZ() + 0.5);
                  double distance = spawnCenter.squareDistanceTo(center);
                  if (distance < closestDistance) {
                     closestDistance = distance;
                     closestBedCenter = center;
                  }
               }
            }
         }
      }

      return closestBedCenter;
   }

   private List<EntityPlayer> findClosestEnemies(Vec3 bedReference, int players) {
      Map<UUID, EntityPlayer> enemiesById = new LinkedHashMap<>();

      for (EntityPlayer player : mc.theWorld.playerEntities) {
         if (player != null
            && player != mc.thePlayer
            && player.isEntityAlive()
            && !player.isSpectator()
            && !AntiBot.isBot(player)
            && !Utils.isTeammate(player)
            && !Utils.isFriended(player)) {
            UUID playerId = player.getUniqueID();
            EntityPlayer existing = enemiesById.get(playerId);
            if (existing == null
               || player.ticksExisted < existing.ticksExisted
               || player.ticksExisted == existing.ticksExisted && player.getEntityId() > existing.getEntityId()) {
               enemiesById.put(playerId, player);
            }
         }
      }

      List<EntityPlayer> enemies = new ArrayList<>(enemiesById.values());
      enemies.sort(Comparator.comparingDouble(player -> this.distanceToReference(player, bedReference)));
      int amount = Math.min(Math.max(players, 0), enemies.size());
      return new ArrayList<>(enemies.subList(0, amount));
   }

   private double distanceToReference(EntityPlayer player, Vec3 bedReference) {
      return bedReference == null
         ? mc.thePlayer.getDistanceToEntity(player)
         : player.getDistance(bedReference.xCoord, bedReference.yCoord, bedReference.zCoord);
   }

   private Vec3 bedCenter(BlockPos[] pair) {
      return new Vec3(
         (pair[0].getX() + pair[1].getX() + 1.0) * 0.5, (pair[0].getY() + pair[1].getY() + 1.0) * 0.5, (pair[0].getZ() + pair[1].getZ() + 1.0) * 0.5
      );
   }

   private void resetSpawnTracking() {
      this.spawnAnchor = null;
      this.ownBedCenter = null;
      this.ownBedDestroyed = false;
      this.pendingSpawnAnchorCapture = false;
      this.waitingForRespawn = false;
      this.respawnMessageTime = 0L;
   }

   private void resetClosestEnemyHud() {
      this.closestEnemyLayout.initialized = false;
   }

   private String getItemType(ItemStack item) {
      if (item == null || item.getItem() == null) {
         return null;
      }

      if (item.getItem() instanceof ItemEnderPearl && this.enderPearl.isToggled()) {
         return "&3Ender Pearl";
      }

      if (!(item.getItem() instanceof ItemBow) || !this.bow.isToggled()) {
         if (item.getItem() == Items.milk_bucket && this.magicMilk.isToggled()) {
            return "&fMagic Milk";
         }

         if (item.getItem() == Items.stick && item.isItemEnchanted() && this.knockbackStick.isToggled()) {
            return "&6Knockback Stick";
         }

         if (item.getItem() instanceof ItemMonsterPlacer && item.getDisplayName().contains("Dream Defender") && this.dreamDefender.isToggled()) {
            return "&fDream Defender";
         }

         if (item.getItem() instanceof ItemPotion && this.potions.isToggled()) {
            String potionType = this.getPotionType(item);
            if (potionType != null) {
               String color = potionType.equals("Invis") ? "&d" : (potionType.equals("Jump") ? "&a" : "&b");
               return color + potionType + " &7Potion";
            }
         } else {
            if (item.getItem() == Items.water_bucket && this.waterBucket.isToggled()) {
               return "&bWater Bucket";
            }

            if (item.getItem() == Item.getItemFromBlock(Blocks.obsidian) && this.obsidian.isToggled()) {
               return "&dObsidian";
            }

            if (item.getItem() instanceof ItemFireball && this.fireball.isToggled()) {
               return "&6Fireball";
            }

            if (this.rotationItems.isToggled()) {
               if (item.getItem() == Items.prismarine_shard) {
                  return "&3Block Zapper";
               }

               if (item.getItem() == Items.golden_horse_armor) {
                  return "&eCharlie Unicorn";
               }

               if (item.getItem() == Item.getItemFromBlock(Blocks.ice)) {
                  return "&bIce Bridge";
               }

               if (item.getItem() == Items.snowball && item.getDisplayName().contains("Sleeping Dust")) {
                  return "&fSleeping Dust";
               }
            }
         }

         return null;
      } else if (EnchantmentHelper.getEnchantmentLevel(Enchantment.punch.effectId, item) > 0) {
         return "&6Punch Bow";
      } else {
         return EnchantmentHelper.getEnchantmentLevel(Enchantment.power.effectId, item) > 0 ? "&6Power Bow" : "&6Bow";
      }
   }

   private String getPotionType(ItemStack item) {
      List<PotionEffect> effects = ((ItemPotion)item.getItem()).getEffects(item);
      if (effects == null) {
         return null;
      }

      for (PotionEffect effect : effects) {
         if (effect.getPotionID() == Potion.moveSpeed.id) {
            return "Speed";
         }

         if (effect.getPotionID() == Potion.invisibility.id) {
            return "Invis";
         }

         if (effect.getPotionID() == Potion.jump.id) {
            return "Jump";
         }
      }

      return null;
   }

   private void handleAlert(EntityPlayer player, String itemType, double distance) {
      long currentTime = System.currentTimeMillis();
      long interval = Math.round(this.alertInterval.getInput() * 1000.0);
      String alertKey = player.getUniqueID() + ":" + itemType;
      Long lastAlert = this.lastAlertMap.get(alertKey);
      if (lastAlert == null || currentTime - lastAlert >= interval) {
         this.lastAlertMap.put(alertKey, currentTime);
         String alert = player.getDisplayName().getUnformattedText() + " &7is holding " + itemType + " " + this.formatDistance(distance);
         Utils.sendMessage(alert);
         this.ping();
      }
   }

   private String formatDistance(double distance) {
      char color = (char)(distance <= 10.0 ? 99 : (distance <= 25.0 ? 54 : (distance <= 50.0 ? 101 : (distance <= 100.0 ? 97 : 50))));
      return "§" + color + (int)distance + "m";
   }

   public float getClosestEnemyPosX() {
      this.syncHudPositions();
      return this.closestEnemyPosX;
   }

   public float getClosestEnemyPosY() {
      this.syncHudPositions();
      return this.closestEnemyPosY;
   }

   public float getClosestEnemyRelativePosX() {
      this.syncHudPositions();
      return this.closestEnemyRelativePosX;
   }

   public float getClosestEnemyRelativePosY() {
      this.syncHudPositions();
      return this.closestEnemyRelativePosY;
   }

   public void setClosestEnemyRelativePosition(float normalizedX, float normalizedY) {
      this.closestEnemyRelativePosX = normalizedX;
      this.closestEnemyRelativePosY = normalizedY;
      this.syncHudPositions();
   }

   public void setClosestEnemyAbsolutePosition(float absoluteX, float absoluteY) {
      this.setClosestEnemyAbsolutePosition(absoluteX, absoluteY, new ScaledResolution(mc));
   }

   public float getDragonPosX() {
      this.syncHudPositions();
      return this.dragonPosX;
   }

   public float getDragonPosY() {
      this.syncHudPositions();
      return this.dragonPosY;
   }

   public float getDragonRelativePosX() {
      this.syncHudPositions();
      return this.dragonRelativePosX;
   }

   public float getDragonRelativePosY() {
      this.syncHudPositions();
      return this.dragonRelativePosY;
   }

   public void setDragonRelativePosition(float normalizedX, float normalizedY) {
      this.dragonRelativePosX = normalizedX;
      this.dragonRelativePosY = normalizedY;
      this.syncHudPositions();
   }

   public void setDragonAbsolutePosition(float absoluteX, float absoluteY) {
      this.setDragonAbsolutePosition(absoluteX, absoluteY, new ScaledResolution(mc));
   }

   public float getMagicMilkPosX() {
      this.syncHudPositions();
      return this.magicMilkPosX;
   }

   public float getMagicMilkPosY() {
      this.syncHudPositions();
      return this.magicMilkPosY;
   }

   public float getMagicMilkRelativePosX() {
      this.syncHudPositions();
      return this.magicMilkRelativePosX;
   }

   public float getMagicMilkRelativePosY() {
      this.syncHudPositions();
      return this.magicMilkRelativePosY;
   }

   public void setMagicMilkRelativePosition(float normalizedX, float normalizedY) {
      this.magicMilkRelativePosX = normalizedX;
      this.magicMilkRelativePosY = normalizedY;
      this.syncHudPositions();
   }

   public void setMagicMilkAbsolutePosition(float absoluteX, float absoluteY) {
      this.setMagicMilkAbsolutePosition(absoluteX, absoluteY, new ScaledResolution(mc));
   }

   private void syncHudPositions() {
      this.syncHudPositions(new ScaledResolution(mc));
   }

   private void syncHudPositions(ScaledResolution resolution) {
      int scaledWidth = Math.max(1, resolution.getScaledWidth());
      int scaledHeight = Math.max(1, resolution.getScaledHeight());
      float defaultClosestEnemyY = scaledHeight / 4.0F - mc.fontRendererObj.FONT_HEIGHT / 2.0F;
      if (Float.isNaN(this.closestEnemyRelativePosX) || Float.isNaN(this.closestEnemyRelativePosY)) {
         if (Float.isNaN(this.closestEnemyPosX) || Float.isNaN(this.closestEnemyPosY)) {
            this.closestEnemyPosX = 0.0F;
            this.closestEnemyPosY = defaultClosestEnemyY;
         }

         this.closestEnemyRelativePosX = this.closestEnemyPosX / scaledWidth;
         this.closestEnemyRelativePosY = this.closestEnemyPosY / scaledHeight;
      }

      this.closestEnemyPosX = this.closestEnemyRelativePosX * scaledWidth;
      this.closestEnemyPosY = this.closestEnemyRelativePosY * scaledHeight;
      if (Float.isNaN(this.dragonRelativePosX) || Float.isNaN(this.dragonRelativePosY)) {
         if (Float.isNaN(this.dragonPosX) || Float.isNaN(this.dragonPosY)) {
            this.dragonPosX = this.closestEnemyPosX;
            this.dragonPosY = Math.max(5.0F, this.closestEnemyPosY - mc.fontRendererObj.FONT_HEIGHT - 9.0F);
         }

         this.dragonRelativePosX = this.dragonPosX / scaledWidth;
         this.dragonRelativePosY = this.dragonPosY / scaledHeight;
      }

      this.dragonPosX = this.dragonRelativePosX * scaledWidth;
      this.dragonPosY = this.dragonRelativePosY * scaledHeight;
      if (Float.isNaN(this.magicMilkRelativePosX) || Float.isNaN(this.magicMilkRelativePosY)) {
         if (Float.isNaN(this.magicMilkPosX) || Float.isNaN(this.magicMilkPosY)) {
            this.magicMilkPosX = 0.0F;
            this.magicMilkPosY = defaultClosestEnemyY + mc.fontRendererObj.FONT_HEIGHT + 9.0F;
         }

         this.magicMilkRelativePosX = this.magicMilkPosX / scaledWidth;
         this.magicMilkRelativePosY = this.magicMilkPosY / scaledHeight;
      }

      this.magicMilkPosX = this.magicMilkRelativePosX * scaledWidth;
      this.magicMilkPosY = this.magicMilkRelativePosY * scaledHeight;
   }

   private void setClosestEnemyAbsolutePosition(float absoluteX, float absoluteY, ScaledResolution resolution) {
      this.closestEnemyPosX = absoluteX;
      this.closestEnemyPosY = absoluteY;
      this.closestEnemyRelativePosX = absoluteX / Math.max(1, resolution.getScaledWidth());
      this.closestEnemyRelativePosY = absoluteY / Math.max(1, resolution.getScaledHeight());
   }

   private void setDragonAbsolutePosition(float absoluteX, float absoluteY, ScaledResolution resolution) {
      this.dragonPosX = absoluteX;
      this.dragonPosY = absoluteY;
      this.dragonRelativePosX = absoluteX / Math.max(1, resolution.getScaledWidth());
      this.dragonRelativePosY = absoluteY / Math.max(1, resolution.getScaledHeight());
   }

   private void setMagicMilkAbsolutePosition(float absoluteX, float absoluteY, ScaledResolution resolution) {
      this.magicMilkPosX = absoluteX;
      this.magicMilkPosY = absoluteY;
      this.magicMilkRelativePosX = absoluteX / Math.max(1, resolution.getScaledWidth());
      this.magicMilkRelativePosY = absoluteY / Math.max(1, resolution.getScaledHeight());
   }

   private void resetHudPositions(ScaledResolution resolution) {
      float closestEnemyY = resolution.getScaledHeight() / 4.0F - mc.fontRendererObj.FONT_HEIGHT / 2.0F;
      this.setClosestEnemyAbsolutePosition(0.0F, closestEnemyY, resolution);
      this.setDragonAbsolutePosition(0.0F, Math.max(5.0F, closestEnemyY - mc.fontRendererObj.FONT_HEIGHT - 9.0F), resolution);
      this.setMagicMilkAbsolutePosition(0.0F, closestEnemyY + mc.fontRendererObj.FONT_HEIGHT + 9.0F, resolution);
   }

   private void ping() {
      if (this.shouldPing.isToggled()) {
         mc.thePlayer.playSound("note.pling", 1.0F, 1.0F);
      }
   }

   private BedWars.HudBoxBounds drawEnemyHudBox(List<BedWars.EnemyHudEntry> entries, float x, float textY) {
      if (entries.isEmpty()) {
         return null;
      }

      float gap = mc.fontRendererObj.getCharWidth(' ') * 2.0F;
      float maxNameWidth = 0.0F;
      float maxDistanceWidth = 0.0F;
      boolean hasItem = false;

      for (BedWars.EnemyHudEntry entry : entries) {
         maxNameWidth = Math.max(maxNameWidth, mc.fontRendererObj.getStringWidth(entry.name));
         maxDistanceWidth = Math.max(maxDistanceWidth, mc.fontRendererObj.getStringWidth(entry.distance));
         hasItem |= entry.heldItem != null;
      }

      float width = maxNameWidth + gap + maxDistanceWidth + (hasItem ? gap + 10.0F : 0.0F);
      this.closestEnemyLayout.update(width, maxNameWidth, maxDistanceWidth);
      float animatedWidth = this.closestEnemyLayout.width;
      float nameWidth = this.closestEnemyLayout.nameWidth;
      float distanceWidth = this.closestEnemyLayout.distanceWidth;
      ScaledResolution resolution = new ScaledResolution(mc);
      float left = x - 5.0F;
      float right = x + animatedWidth + 4.0F;
      float top = textY - 5.0F;
      float bottom = textY + (entries.size() - 1) * 12.0F + mc.fontRendererObj.FONT_HEIGHT + 3.5F;
      if (left <= 0.0F) {
         left = -3.0F;
      }

      if (right > resolution.getScaledWidth()) {
         right = resolution.getScaledWidth() + 3.0F;
      }

      right -= 0.5F;
      GL11.glPushAttrib(549121);

      try {
         this.enableClosestEnemyAlphaBlending();
         RenderUtils.drawRoundedRectangle(left, top, right, bottom, 8.0F, 2097152000);
         this.scissorEnemyHud(x, top, x + nameWidth + 1.0F, bottom, resolution);

         for (int i = 0; i < entries.size(); i++) {
            mc.fontRendererObj.drawString(entries.get(i).name, x, textY + i * 12.0F, -1, true);
         }

         this.scissorEnemyHud(left, top, right, bottom, resolution);
         float distanceX = x + nameWidth + gap;

         for (int i = 0; i < entries.size(); i++) {
            BedWars.EnemyHudEntry entry = entries.get(i);
            mc.fontRendererObj
               .drawString(entry.distance, distanceX + distanceWidth - mc.fontRendererObj.getStringWidth(entry.distance), textY + i * 12.0F, -1, true);
         }

         if (hasItem) {
            float itemX = (distanceX + distanceWidth + gap) * 1.6F;
            GlStateManager.pushMatrix();

            try {
               GlStateManager.scale(0.625F, 0.625F, 0.625F);

               for (int i = 0; i < entries.size(); i++) {
                  BedWars.EnemyHudEntry entry = entries.get(i);
                  if (entry.heldItem != null) {
                     this.renderHeldItem(entry.heldItem, itemX, (textY + i * 12.0F - 0.5F) * 1.6F);
                  }
               }
            } finally {
               GlStateManager.popMatrix();
            }
         }
      } finally {
         GL11.glPopAttrib();
         GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
         GlStateManager.enableBlend();
         GlStateManager.disableBlend();
      }

      return new BedWars.HudBoxBounds(left, top, right, bottom);
   }

   private void scissorEnemyHud(float left, float top, float right, float bottom, ScaledResolution resolution) {
      int scale = resolution.getScaleFactor();
      int x1 = Math.max(0, (int)Math.floor(left * scale));
      int x2 = Math.min(mc.displayWidth, (int)Math.ceil(right * scale));
      int y1 = Math.max(0, (int)Math.floor(mc.displayHeight - bottom * scale));
      int y2 = Math.min(mc.displayHeight, (int)Math.ceil(mc.displayHeight - top * scale));
      GL11.glEnable(3089);
      GL11.glScissor(x1, y1, Math.max(0, x2 - x1), Math.max(0, y2 - y1));
   }

   private void enableClosestEnemyAlphaBlending() {
      GlStateManager.enableBlend();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
   }

   private static final class DragonConeVisual {
      private Vec3 position;
      private long lastRenderNanos;

      DragonConeVisual() {
      }

      private Vec3 update(Result prediction) {
         if (prediction.impact == null) {
            this.position = null;
            this.lastRenderNanos = 0L;
            return null;
         }

         long now = System.nanoTime();
         Vec3 target = prediction.impact;
         if (this.position != null && !(this.position.squareDistanceTo(target) > 16.0)) {
            double elapsed = Math.min(0.1, Math.max(0.0, (now - this.lastRenderNanos) / 1.0E9));
            double progress = 1.0 - Math.exp(-elapsed / 0.045);
            this.position = new Vec3(
               this.position.xCoord + (target.xCoord - this.position.xCoord) * progress,
               this.position.yCoord + (target.yCoord - this.position.yCoord) * progress,
               this.position.zCoord + (target.zCoord - this.position.zCoord) * progress
            );
         } else {
            this.position = target;
         }

         this.lastRenderNanos = now;
         AxisAlignedBB surface = prediction.impactSurface;
         double x = Math.max(surface.minX, Math.min(surface.maxX, this.position.xCoord));
         double y = Math.max(surface.minY, Math.min(surface.maxY, this.position.yCoord));
         double z = Math.max(surface.minZ, Math.min(surface.maxZ, this.position.zCoord));
         switch (prediction.impactFace) {
            case WEST:
               x = surface.minX - 0.04;
               break;
            case EAST:
               x = surface.maxX + 0.04;
               break;
            case DOWN:
               y = surface.minY - 0.04;
               break;
            case UP:
               y = surface.maxY + 0.04;
               break;
            case NORTH:
               z = surface.minZ - 0.04;
               break;
            case SOUTH:
               z = surface.maxZ + 0.04;
         }

         this.position = new Vec3(x, y, z);
         return this.position;
      }
   }

   private class EditPositionsScreen extends GuiScreen {
      private static final int DRAG_NONE = 0;
      private static final int DRAG_CLOSEST_ENEMY = 1;
      private static final int DRAG_MAGIC_MILK = 2;
      private static final int DRAG_DRAGON = 3;
      private static final long ARROW_HOLD_DELAY_MS = 300L;
      private static final long ARROW_INITIAL_REPEAT_MS = 120L;
      private static final long ARROW_MIN_REPEAT_MS = 40L;
      private static final double ARROW_ACCELERATION_HALF_LIFE_MS = 1500.0;
      private GuiButton resetPositions;
      private BedWars.HudBoxBounds closestEnemyBounds;
      private BedWars.HudBoxBounds magicMilkBounds;
      private BedWars.HudBoxBounds dragonBounds;
      private int dragging = 0;
      private float closestEnemyX;
      private float closestEnemyY;
      private float magicMilkX;
      private float magicMilkY;
      private float dragonX;
      private float dragonY;
      private float dragStartX;
      private float dragStartY;
      private int lastMouseX;
      private int lastMouseY;
      private int heldArrowBox = 0;
      private int heldArrowKey;
      private long arrowHoldStartedAt;
      private long lastArrowNudgeAt;

      EditPositionsScreen() {
      }

      @Override
      public void initGui() {
         super.initGui();
         this.buttonList.add(this.resetPositions = new GuiButton(1, this.width - 95, this.height - 25, 90, 20, "Reset positions"));
         BedWars.this.syncHudPositions(new ScaledResolution(this.mc));
         this.syncEditorPositions();
      }

      @Override
      public void drawScreen(int mouseX, int mouseY, float partialTicks) {
         ScaledResolution resolution = new ScaledResolution(this.mc);
         if (this.dragging == 0) {
            BedWars.this.syncHudPositions(resolution);
            this.syncEditorPositions();
         }

         this.updateHeldArrowMovement();
         drawRect(0, 0, this.width, this.height, -1308622848);
         BedWars.this.setClosestEnemyAbsolutePosition(this.closestEnemyX, this.closestEnemyY, resolution);
         BedWars.this.setMagicMilkAbsolutePosition(this.magicMilkX, this.magicMilkY, resolution);
         BedWars.this.setDragonAbsolutePosition(this.dragonX, this.dragonY, resolution);
         List<BedWars.EnemyHudEntry> previewEntries = new ArrayList<>();
         int previewPlayers = Math.max(1, (int)BedWars.this.closestEnemy.getInput());

         for (int i = 0; i < previewPlayers; i++) {
            String name = this.mc.thePlayer.getDisplayName().getUnformattedText();
            String distance = BedWars.this.formatDistance(16 + i * 3);
            previewEntries.add(new BedWars.EnemyHudEntry(name, distance, this.mc.thePlayer.getHeldItem()));
         }

         this.closestEnemyBounds = BedWars.this.drawEnemyHudBox(previewEntries, this.closestEnemyX, this.closestEnemyY);
         this.magicMilkBounds = BedWars.this.drawHudBox("§7Magic Milk: §a30.0s", this.magicMilkX, this.magicMilkY);
         this.dragonBounds = BedWars.this.drawDragonHudBox(50.0, this.dragonX, this.dragonY);
         String message = "Drag a box to reposition it.";
         int messageX = resolution.getScaledWidth() / 2 - this.fontRendererObj.getStringWidth(message) / 2;
         int messageY = resolution.getScaledHeight() / 2 - 10;
         GlStateManager.enableAlpha();
         GlStateManager.alphaFunc(516, 0.1F);
         BedWars.this.enableClosestEnemyAlphaBlending();

         try {
            RenderUtils.drawColoredString(message, '-', messageX, messageY, 2L, 0L, true, this.fontRendererObj);
         } finally {
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            GlStateManager.disableBlend();
         }

         super.drawScreen(mouseX, mouseY, partialTicks);
      }

      @Override
      protected void keyTyped(char typedChar, int keyCode) {
         if (keyCode != 203 && keyCode != 205 && keyCode != 200 && keyCode != 208) {
            super.keyTyped(typedChar, keyCode);
         } else {
            if (!Keyboard.isRepeatEvent() && this.dragging == 0) {
               int mouseX = Mouse.getX() * this.width / this.mc.displayWidth;
               int mouseY = this.height - Mouse.getY() * this.height / this.mc.displayHeight - 1;
               int hoveredBox = this.hoveredBox(mouseX, mouseY);
               this.clearHeldArrowMovement();
               if (hoveredBox != 0) {
                  this.heldArrowBox = hoveredBox;
                  this.heldArrowKey = keyCode;
                  this.arrowHoldStartedAt = this.lastArrowNudgeAt = System.currentTimeMillis();
                  this.moveBoxWithArrow(hoveredBox, keyCode);
               }
            }
         }
      }

      private int hoveredBox(int mouseX, int mouseY) {
         if (this.closestEnemyBounds != null && this.closestEnemyBounds.contains(mouseX, mouseY)) {
            return 1;
         } else if (this.magicMilkBounds != null && this.magicMilkBounds.contains(mouseX, mouseY)) {
            return 2;
         } else {
            return this.dragonBounds != null && this.dragonBounds.contains(mouseX, mouseY) ? 3 : 0;
         }
      }

      private void updateHeldArrowMovement() {
         if (this.heldArrowBox != 0) {
            if (this.dragging == 0 && Keyboard.isKeyDown(this.heldArrowKey)) {
               long now = System.currentTimeMillis();
               long acceleratingDuration = now - this.arrowHoldStartedAt - 300L;
               if (acceleratingDuration >= 0L) {
                  long repeatDelay = Math.max(40L, Math.round(120.0 * Math.pow(0.5, acceleratingDuration / 1500.0)));
                  if (now - this.lastArrowNudgeAt >= repeatDelay) {
                     this.moveBoxWithArrow(this.heldArrowBox, this.heldArrowKey);
                     this.lastArrowNudgeAt = now;
                  }
               }
            } else {
               this.clearHeldArrowMovement();
            }
         }
      }

      private void moveBoxWithArrow(int box, int keyCode) {
         int offsetX = keyCode == 203 ? -1 : (keyCode == 205 ? 1 : 0);
         int offsetY = keyCode == 200 ? -1 : (keyCode == 208 ? 1 : 0);
         ScaledResolution resolution = new ScaledResolution(this.mc);
         if (box == 1) {
            this.closestEnemyX += offsetX;
            this.closestEnemyY += offsetY;
            BedWars.this.setClosestEnemyAbsolutePosition(this.closestEnemyX, this.closestEnemyY, resolution);
         } else if (box == 2) {
            this.magicMilkX += offsetX;
            this.magicMilkY += offsetY;
            BedWars.this.setMagicMilkAbsolutePosition(this.magicMilkX, this.magicMilkY, resolution);
         } else if (box == 3) {
            this.dragonX += offsetX;
            this.dragonY += offsetY;
            BedWars.this.setDragonAbsolutePosition(this.dragonX, this.dragonY, resolution);
         }
      }

      private void clearHeldArrowMovement() {
         this.heldArrowBox = 0;
         this.heldArrowKey = 0;
         this.arrowHoldStartedAt = 0L;
         this.lastArrowNudgeAt = 0L;
      }

      @Override
      protected void mouseClickMove(int mouseX, int mouseY, int button, long timeSinceLastClick) {
         super.mouseClickMove(mouseX, mouseY, button, timeSinceLastClick);
         if (button == 0) {
            if (this.dragging == 1) {
               this.closestEnemyX = this.dragStartX + mouseX - this.lastMouseX;
               this.closestEnemyY = this.dragStartY + mouseY - this.lastMouseY;
            } else if (this.dragging == 2) {
               this.magicMilkX = this.dragStartX + mouseX - this.lastMouseX;
               this.magicMilkY = this.dragStartY + mouseY - this.lastMouseY;
            } else if (this.dragging == 3) {
               this.dragonX = this.dragStartX + mouseX - this.lastMouseX;
               this.dragonY = this.dragStartY + mouseY - this.lastMouseY;
            } else if (this.closestEnemyBounds != null && this.closestEnemyBounds.contains(mouseX, mouseY)) {
               this.beginDragging(1, this.closestEnemyX, this.closestEnemyY, mouseX, mouseY);
            } else if (this.magicMilkBounds != null && this.magicMilkBounds.contains(mouseX, mouseY)) {
               this.beginDragging(2, this.magicMilkX, this.magicMilkY, mouseX, mouseY);
            } else if (this.dragonBounds != null && this.dragonBounds.contains(mouseX, mouseY)) {
               this.beginDragging(3, this.dragonX, this.dragonY, mouseX, mouseY);
            }
         }
      }

      private void beginDragging(int element, float elementX, float elementY, int mouseX, int mouseY) {
         this.clearHeldArrowMovement();
         this.dragging = element;
         this.dragStartX = elementX;
         this.dragStartY = elementY;
         this.lastMouseX = mouseX;
         this.lastMouseY = mouseY;
      }

      @Override
      protected void mouseReleased(int mouseX, int mouseY, int state) {
         super.mouseReleased(mouseX, mouseY, state);
         if (state == 0) {
            this.dragging = 0;
         }
      }

      @Override
      public void actionPerformed(GuiButton button) {
         if (button == this.resetPositions) {
            this.clearHeldArrowMovement();
            this.dragging = 0;
            BedWars.this.resetHudPositions(new ScaledResolution(this.mc));
            this.syncEditorPositions();
         }
      }

      private void syncEditorPositions() {
         this.closestEnemyX = BedWars.this.closestEnemyPosX;
         this.closestEnemyY = BedWars.this.closestEnemyPosY;
         this.magicMilkX = BedWars.this.magicMilkPosX;
         this.magicMilkY = BedWars.this.magicMilkPosY;
         this.dragonX = BedWars.this.dragonPosX;
         this.dragonY = BedWars.this.dragonPosY;
      }

      @Override
      public void onGuiClosed() {
         this.clearHeldArrowMovement();
         super.onGuiClosed();
      }

      @Override
      public boolean doesGuiPauseGame() {
         return false;
      }
   }

   private static final class EnemyHudEntry {
      private final String name;
      private final String distance;
      private final ItemStack heldItem;

      EnemyHudEntry(String name, String distance, ItemStack heldItem) {
         this.name = name;
         this.distance = distance;
         this.heldItem = heldItem;
      }
   }

   private static final class EnemyHudLayout {
      private boolean initialized;
      private float width;
      private float nameWidth;
      private float distanceWidth;
      private float fromWidth;
      private float fromNameWidth;
      private float fromDistanceWidth;
      private float targetWidth;
      private float targetNameWidth;
      private float targetDistanceWidth;
      private long startedAt;

      EnemyHudLayout() {
      }

      private void update(float newWidth, float newNameWidth, float newDistanceWidth) {
         long now = System.currentTimeMillis();
         if (!this.initialized) {
            this.width = this.fromWidth = this.targetWidth = newWidth;
            this.nameWidth = this.fromNameWidth = this.targetNameWidth = newNameWidth;
            this.distanceWidth = this.fromDistanceWidth = this.targetDistanceWidth = newDistanceWidth;
            this.startedAt = now;
            this.initialized = true;
         } else {
            float progress = Math.min(1.0F, (float)(now - this.startedAt) / 100.0F);
            float eased = progress * progress * (3.0F - 2.0F * progress);
            this.width = this.fromWidth + (this.targetWidth - this.fromWidth) * eased;
            this.nameWidth = this.fromNameWidth + (this.targetNameWidth - this.fromNameWidth) * eased;
            this.distanceWidth = this.fromDistanceWidth + (this.targetDistanceWidth - this.fromDistanceWidth) * eased;
            if (Float.compare(this.targetWidth, newWidth) != 0
               || Float.compare(this.targetNameWidth, newNameWidth) != 0
               || Float.compare(this.targetDistanceWidth, newDistanceWidth) != 0) {
               this.fromWidth = this.width;
               this.fromNameWidth = this.nameWidth;
               this.fromDistanceWidth = this.distanceWidth;
               this.targetWidth = newWidth;
               this.targetNameWidth = newNameWidth;
               this.targetDistanceWidth = newDistanceWidth;
               this.startedAt = now;
            }
         }
      }
   }

   private static final class HudBoxBounds {
      private final float left;
      private final float top;
      private final float right;
      private final float bottom;

      HudBoxBounds(float left, float top, float right, float bottom) {
         this.left = left;
         this.top = top;
         this.right = right;
         this.bottom = bottom;
      }

      private boolean contains(int mouseX, int mouseY) {
         return mouseX >= this.left && mouseX <= this.right && mouseY >= this.top && mouseY <= this.bottom;
      }
   }
}
