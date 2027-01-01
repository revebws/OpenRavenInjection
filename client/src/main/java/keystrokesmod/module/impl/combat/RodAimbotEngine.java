package keystrokesmod.module.impl.combat;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import keystrokesmod.mixin.impl.accessor.IAccessorPlayerControllerMP;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.player.Scaffold;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemFishingRod;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import org.lwjgl.opengl.GL11;

final class RodAimbotEngine {
   static final int HISTORY = 20;
   static final int RECENT = 7;
   static final int SPOTS = 12;
   static final int MEMORY = 24;
   static final double[] RINGS = new double[]{0.7, 1.4, 2.2, 3.2, 4.5, 6.5};
   static final int INPUTS = 111 + RINGS.length * 12 + 1 + 3;
   static final double TICK = 50.0;
   static final double FINISH_ANGLE = 3.0;
   static final int MAX_UNSEEN = 10;
   static final double SPEED = 1.5;
   static final double DRAG = 0.92;
   static final double FALL = 0.46;
   static final int[] SIZES = new int[]{INPUTS, 512, 512, 256, 7};
   private static final String MODEL_RESOURCE = "/assets/raveninjection/rod-aimbot.dat";
   private static final String DIGITS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz-_";
   private static final HashSet<String> PASSABLE = new HashSet<>(
      Arrays.asList(
         "air",
         "sapling",
         "flowing_water",
         "water",
         "flowing_lava",
         "lava",
         "golden_rail",
         "detector_rail",
         "web",
         "tallgrass",
         "deadbush",
         "yellow_flower",
         "red_flower",
         "brown_mushroom",
         "red_mushroom",
         "torch",
         "fire",
         "redstone_wire",
         "wheat",
         "standing_sign",
         "ladder",
         "rail",
         "wall_sign",
         "lever",
         "stone_pressure_plate",
         "wooden_pressure_plate",
         "unlit_redstone_torch",
         "redstone_torch",
         "stone_button",
         "snow_layer",
         "reeds",
         "portal",
         "pumpkin_stem",
         "melon_stem",
         "vine",
         "nether_wart",
         "tripwire_hook",
         "tripwire",
         "carrots",
         "potatoes",
         "wooden_button",
         "light_weighted_pressure_plate",
         "heavy_weighted_pressure_plate",
         "activator_rail",
         "carpet",
         "double_plant",
         "standing_banner",
         "wall_banner"
      )
   );
   static volatile boolean ready;
   static float[][] weights;
   static float[][] biases;
   private final Minecraft mc = Minecraft.getMinecraft();
   private final Map<Integer, RodAimbotEngine.Track> tracks = new HashMap<>();
   private final Map<Long, Boolean> floor = new HashMap<>();
   private final Random random = new Random();
   private EntityPlayer target;
   private volatile RodAimbotEngine.Shot shot;
   private Vec3 myLast;
   private boolean aiming;
   private boolean watched;
   private int unseen;
   private int floorAge;
   private volatile double newestMove;
   private double arrival;
   private int flying;
   private boolean hookSeen;
   private boolean justCastThisTick;
   private int gap;
   private int rodSlot = -1;
   private int backTo = -1;
   private boolean castArmed;
   private boolean castImmediate;
   private Vec3 box;
   private int boxPlayer;
   private double boxChance;
   private double boxTime;

   static void loadAsync() {
      if (!ready) {
         Thread thread = new Thread(RodAimbotEngine::loadBlocking, "RavenInjection-RodAimbotLoader");
         thread.setDaemon(true);
         thread.start();
      }
   }

   static synchronized boolean loadBlocking() {
      if (ready) {
         return true;
      }

      try (InputStream resourceAsStream = RodAimbotEngine.class.getResourceAsStream("/assets/raveninjection/rod-aimbot.dat")) {
         if (resourceAsStream == null) {
            return false;
         }

         ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream(1048576);
         byte[] byteValues = new byte[16384];

         int index;
         while ((index = resourceAsStream.read(byteValues)) != -1) {
            byteArrayOutputStream.write(byteValues, 0, index);
         }

         byte[] byteValues2 = byteArrayOutputStream.toByteArray();
         int[] indexs = new int[128];
         int index2 = 0;

         while (index2 < 64) {
            indexs["0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz-_".charAt(index2)] = index2++;
         }

         byte byteValue = 0;
         float[][] values = new float[SIZES.length - 1][];
         float[][] values2 = new float[SIZES.length - 1][];

         for (int i = 0; i < values.length; i++) {
            int index3 = SIZES[i];
            int index4 = SIZES[i + 1];
            values[i] = new float[index3 * index4];
            values2[i] = new float[index4];

            for (int j = 0; j < index4; j++) {
               double amount = 0.0;

               for (int k = -2; k <= index3; k++) {
                  int index5 = indexs[byteValues2[byteValue] & 127] * 64 + indexs[byteValues2[byteValue + 1] & 127];
                  byteValue += 2;
                  if (k < 0) {
                     amount = amount * 4096.0 + index5 * 1.0E-9;
                  } else if (k < index3) {
                     values[i][k * index4 + j] = (float)((index5 - 2048) * amount);
                  } else {
                     values2[i][j] = (float)((index5 - 2048) * amount);
                  }
               }
            }
         }

         weights = values;
         biases = values2;
         float[] values3 = new float[INPUTS];

         for (int m = 0; m < 200; m++) {
            Arrays.fill(values3, m * 0.001F);
            predict(values3, 10.0, 2.0);
         }

         ready = true;
         return true;
      } catch (Exception exception) {
         return false;
      }
   }

   static double[] predict(float[] values, double amount, double amount2) {
      double amount3 = amount + amount2;
      values[INPUTS - 3] = (float)(amount3 / 20.0);
      values[INPUTS - 2] = (float)(amount / 20.0);
      values[INPUTS - 1] = (float)(1.0 / (1.0 + amount / 5.0));
      float[] values2 = values;

      for (int i = 0; i < weights.length; i++) {
         float[] values3 = weights[i];
         float[] values4 = (float[])biases[i].clone();

         for (int j = 0; j < values2.length; j++) {
            if (values2[j] != 0.0F) {
               add(values4, values3, j * values4.length, values2[j]);
            }
         }

         if (i < weights.length - 1) {
            for (int k = 0; k < values4.length; k++) {
               values4[k] = Math.max(0.0F, values4[k]);
            }
         }

         values2 = values4;
      }

      double amount4 = 0.0;
      double amount5 = 0.0;
      double amount6 = 0.0;

      for (int m = 0; m < 4; m++) {
         amount4 += values[3 * m] / 16.0;
         amount5 += values[3 * m + 1] / 16.0;
         amount6 += values[3 * m + 2] / 16.0;
      }

      double amount7 = amount3 / 10.0;
      return new double[]{
         amount4 * amount3 * sigmoid(values2[0]) + values2[3] * amount7,
         amount5 * amount3 * sigmoid(values2[1]) + values2[4] * amount7,
         amount6 * Math.min(amount3, 12.0) * sigmoid(values2[2]) * 0.5 + values2[5] * amount7,
         sigmoid(values2[6])
      };
   }

   private static void add(float[] values, float[] values2, int index, float value) {
      for (int i = 0; i < values.length; i++) {
         values[i] += values2[index + i] * value;
      }
   }

   private static double sigmoid(double amount) {
      return 1.0 / (1.0 + Math.exp(-amount));
   }

   static double[] arc(double amount, double amount2, double amount3, double amount4, double amount5, double amount6, double amount7) {
      double amount8 = amount4 - amount;
      double amount9 = amount6 - amount3;
      double amount10 = Math.max(0.05, Math.hypot(amount8, amount9));
      double amount11 = amount - amount9 / amount10 * 0.16;
      double amount12 = amount3 + amount8 / amount10 * 0.16;
      amount8 = amount4 - amount11;
      amount9 = amount6 - amount12;
      amount10 = Math.max(0.05, Math.hypot(amount8, amount9));
      double amount13 = amount5 - amount2;
      double amount14 = 0.01;
      double amount15 = 0.5;
      boolean flag = true;

      while (!reaches(amount10, amount13, amount7, amount15)) {
         amount14 = amount15;
         amount15 += 0.5;
         if (amount15 > 40.0) {
            flag = false;
            amount14 = 0.01;
            amount15 = 0.5;
            break;
         }
      }

      for (int i = 0; i < 14; i++) {
         double amount16 = (amount14 + amount15) / 2.0;
         if (reaches(amount10, amount13, amount7, amount16)) {
            amount15 = amount16;
         } else {
            amount14 = amount16;
         }
      }

      double amount17 = (1.0 - Math.pow(0.92, amount15)) / 0.07999999999999996;
      return new double[]{amount15, amount10 / amount17, (amount13 + 0.46 * (amount15 - amount17)) / amount17, amount8 / amount10, amount9 / amount10, amount11, amount12, flag ? 1.0 : 0.0};
   }

   private static boolean reaches(double amount, double amount2, double amount3, double amount4) {
      double amount5 = (1.0 - Math.pow(0.92, amount4)) / 0.07999999999999996;
      double amount6 = amount / amount5;
      double amount7 = (amount2 + 0.46 * (amount4 - amount5)) / amount5;
      return amount6 * amount6 + amount7 * amount7 <= amount3 * amount3;
   }

   void onMovementPacket() {
      this.newestMove = now();
   }

   void cancelCast() {
      this.castArmed = false;
      this.castImmediate = false;
   }

   void reset(boolean flag, double amount) {
      if (flag && this.flying > 0) {
         this.putAway(amount);
      }

      this.tracks.clear();
      this.floor.clear();
      this.target = null;
      this.shot = null;
      this.box = null;
      this.myLast = null;
      this.aiming = false;
      this.watched = false;
      this.unseen = 0;
      this.floorAge = 0;
      this.newestMove = 0.0;
      this.arrival = 0.0;
      this.flying = 0;
      this.hookSeen = false;
      this.justCastThisTick = false;
      this.gap = 0;
      this.rodSlot = -1;
      this.backTo = -1;
      this.castArmed = false;
      this.castImmediate = false;
   }

   void onRenderTick() {
      if (Utils.nullCheck()) {
         if (!this.watched) {
            this.watch();
            this.watched = true;
         }
      }
   }

   void onPreUpdate(double amount, double amount2, double amount3, double amount4, double amount5, boolean flag, boolean flag2, boolean flag3) {
      this.shot = null;
      if (!Utils.nullCheck()) {
         this.target = null;
         this.aiming = false;
         this.castArmed = false;
         this.castImmediate = false;
      } else {
         double newestMove2 = this.newestMove;
         if (this.watched) {
            this.arrival = newestMove2;
         }

         this.watch();
         this.arrival = newestMove2;
         this.watched = false;
         EntityPlayerSP thePlayer2 = this.mc.thePlayer;
         Vec3 vec3 = new Vec3(thePlayer2.posX, thePlayer2.posY, thePlayer2.posZ);
         Vec3 vec32 = this.myLast != null && !(this.myLast.distanceTo(vec3) > 2.0)
            ? new Vec3(vec3.xCoord - this.myLast.xCoord, vec3.yCoord - this.myLast.yCoord, vec3.zCoord - this.myLast.zCoord)
            : new Vec3(0.0, 0.0, 0.0);
         this.myLast = vec3;
         if (this.gap > 0) {
            this.gap--;
         }

         if (this.flying > 0 && thePlayer2.fishEntity != null) {
            this.hookSeen = true;
         }

         if (this.justCastThisTick) {
            this.justCastThisTick = false;
         } else if (this.flying > 0) {
            this.flying--;
            boolean flag4 = thePlayer2.fishEntity != null && thePlayer2.fishEntity.caughtEntity != null;
            if (this.flying <= 0 || thePlayer2.inventory.currentItem != this.rodSlot || flag4 || this.hookSeen && thePlayer2.fishEntity == null || this.conflictActive()) {
               this.putAway(amount);
            }
         }

         if (ready && this.findRod(thePlayer2) >= 0 && !thePlayer2.isDead && this.mc.currentScreen == null && !this.conflictActive()) {
            if (this.flying != 0 || !thePlayer2.isUsingItem() && thePlayer2.fishEntity == null && this.holdingWeapon(thePlayer2, flag)) {
               this.target = this.pickTarget(thePlayer2, vec3, amount3, amount5, flag2, flag3);
               if (this.target != null) {
                  if (vec3.distanceTo(new Vec3(this.target.posX, this.target.posY, this.target.posZ)) < amount4) {
                     this.target = null;
                  } else {
                     this.shot = this.solve(thePlayer2, vec3, vec32, 1.5, amount2 + 50.0);
                     if (this.shot != null && this.shot.chance <= 0.0) {
                        this.shot = null;
                     }
                  }
               }
            } else {
               this.target = null;
               this.castArmed = false;
               this.castImmediate = false;
            }
         } else {
            this.target = null;
            this.castArmed = false;
            this.castImmediate = false;
            if (this.mc.currentScreen != null || this.conflictActive() || thePlayer2.isDead) {
               this.aiming = false;
            }
         }
      }
   }

   void onClientRotation(ClientRotationEvent clientRotationEvent, Object object, double amount, double amount2, double amount3, double amount4, boolean flag) {
      if (Utils.nullCheck() && this.mc.currentScreen == null && !this.mc.thePlayer.isDead && !this.conflictActive()) {
         EntityPlayerSP thePlayer2 = this.mc.thePlayer;
         RodAimbotEngine.Shot shot2 = this.shot;
         if (shot2 != null) {
            this.aiming = true;
         }

         if (!this.aiming) {
            this.castArmed = false;
            this.castImmediate = false;
         } else {
            float value = clientRotationEvent.yaw != null ? clientRotationEvent.yaw : RotationUtils.serverRotations[0];
            float value2 = clientRotationEvent.pitch != null ? clientRotationEvent.pitch : RotationUtils.serverRotations[1];
            double amount5 = wrap((shot2 != null ? shot2.yaw : thePlayer2.rotationYaw) - value);
            double amount6 = (shot2 != null ? shot2.pitch : thePlayer2.rotationPitch) - value2;
            double amount7 = Math.hypot(amount5, amount6);
            if (shot2 == null && amount7 < 10.0) {
               this.aiming = false;
               this.castArmed = false;
               this.castImmediate = false;
            } else {
               boolean flag2 = shot2 != null
                  && amount7 <= 3.0
                  && this.goodMoment(shot2, amount, amount2)
                  && !thePlayer2.isUsingItem()
                  && thePlayer2.fishEntity == null
                  && this.holdingWeapon(thePlayer2, flag)
                  && this.findRod(thePlayer2) >= 0;
               if (flag2) {
                  double amount8 = Math.hypot(wrap(shot2.yaw - RotationUtils.serverRotations[0]), shot2.pitch - RotationUtils.serverRotations[1]);
                  if (!(amount8 <= 1.0) && !this.castArmed) {
                     this.castImmediate = false;
                     this.castArmed = true;
                  } else {
                     this.castImmediate = true;
                  }
               } else {
                  this.castImmediate = false;
                  this.castArmed = false;
                  double[] amounts = this.turn(amount5, amount6, 0.05, amount3, amount4);
                  amount5 = amounts[0];
                  amount6 = amounts[1];
               }

               float value3 = RotationUtils.serverRotations[0];
               float value4 = RotationUtils.serverRotations[1];
               float value5 = (float)(value + amount5);
               float value6 = (float)clamp(value2 + amount6, -90.0, 90.0);
               float value7 = value3 + MathHelper.wrapAngleTo180_float(value5 - value3);
               float[] values = RotationUtils.fixRotation(value7, value6, value3, value4);
               clientRotationEvent.claimExactRotations(values[0], values[1], false, object);
               RotationHelper.get().forceMovementFix = true;
            }
         }
      } else {
         this.castArmed = false;
         this.castImmediate = false;
         this.aiming = false;
      }
   }

   void onPrePlayerInteract(double amount, double amount2, boolean flag) {
      if (this.castImmediate) {
         this.castImmediate = false;
         if (Utils.nullCheck() && this.mc.playerController != null && this.mc.currentScreen == null) {
            EntityPlayerSP thePlayer2 = this.mc.thePlayer;
            if (!thePlayer2.isDead && !this.conflictActive() && !thePlayer2.isUsingItem() && thePlayer2.fishEntity == null && this.holdingWeapon(thePlayer2, flag)) {
               RodAimbotEngine.Shot shot2 = this.shot;
               if (shot2 != null
                  && this.goodMoment(shot2, amount, amount2)
                  && !(Math.hypot(wrap(shot2.yaw - RotationUtils.serverRotations[0]), shot2.pitch - RotationUtils.serverRotations[1]) > 3.0)) {
                  int rod = this.findRod(thePlayer2);
                  if (rod < 0) {
                     this.castArmed = false;
                  } else {
                     this.castArmed = false;
                     this.rodSlot = rod;
                     this.backTo = thePlayer2.inventory.currentItem;
                     if (this.backTo == this.rodSlot) {
                        this.backTo = (this.rodSlot + 1) % 9;

                        for (int i = 8; i >= 0; i--) {
                           if (this.isWeapon(thePlayer2.inventory.getStackInSlot(i))) {
                              this.backTo = i;
                           }
                        }
                     }

                     ItemStack stackInSlot = thePlayer2.inventory.getStackInSlot(this.rodSlot);
                     if (stackInSlot != null && stackInSlot.getItem() instanceof ItemFishingRod) {
                        thePlayer2.inventory.currentItem = this.rodSlot;
                        if (this.mc.playerController.sendUseItem(thePlayer2, this.mc.theWorld, stackInSlot)
                           && this.mc.entityRenderer != null
                           && this.mc.entityRenderer.itemRenderer != null) {
                           this.mc.entityRenderer.itemRenderer.resetEquippedProgress2();
                        }

                        ((IAccessorMinecraft)this.mc).setRightClickDelayTimer(4);
                        this.flying = (int)Math.ceil(shot2.ticks) + 1;
                        this.hookSeen = false;
                        this.justCastThisTick = true;
                     }
                  }
               } else {
                  this.castArmed = false;
               }
            } else {
               this.castArmed = false;
            }
         } else {
            this.castArmed = false;
         }
      }
   }

   private void putAway(double amount) {
      if (Utils.nullCheck() && this.mc.currentScreen == null && this.mc.thePlayer.inventory.currentItem == this.rodSlot && this.backTo >= 0 && this.backTo < 9) {
         this.mc.thePlayer.inventory.currentItem = this.backTo;
         if (this.mc.playerController != null) {
            ((IAccessorPlayerControllerMP)this.mc.playerController).callSyncCurrentPlayItem();
         }
      }

      this.flying = 0;
      this.hookSeen = false;
      this.justCastThisTick = false;
      this.gap = 1 + (int)Math.round(amount / 50.0);
   }

   private boolean goodMoment(RodAimbotEngine.Shot shot, double amount, double amount2) {
      if (shot != null && this.target != null && this.flying <= 0 && this.gap <= 0 && !(shot.chance * 100.0 < amount)) {
         RodAimbotEngine.Track entityId = this.tracks.get(this.target.getEntityId());
         return entityId != null && now() - entityId.hurt + amount2 + 50.0 + shot.ticks * 50.0 >= 500.0;
      } else {
         return false;
      }
   }

   private boolean conflictActive() {
      if (Scaffold.active) {
         return true;
      } else if (ModuleManager.bedAura != null && ModuleManager.bedAura.isEnabled() && ModuleManager.bedAura.isActivelyMining()) {
         return true;
      } else {
         return ModuleManager.autoblock == null
               || !ModuleManager.autoblock.isEnabled()
               || !ModuleManager.autoblock.isActive() && !ModuleManager.autoblock.isWatchdogActive() && !ModuleManager.autoblock.isSlinkyPacketActive()
            ? ModuleManager.killAura != null && ModuleManager.killAura.isEnabled() && ModuleManager.killAura.wantsToAttack()
            : true;
      }
   }

   private int findRod(EntityPlayerSP entityPlayerSP) {
      for (int i = 0; i < 9; i++) {
         ItemStack stackInSlot = entityPlayerSP.inventory.getStackInSlot(i);
         if (stackInSlot != null && stackInSlot.getItem() instanceof ItemFishingRod) {
            return i;
         }
      }

      return -1;
   }

   private boolean isWeapon(ItemStack itemStack) {
      return itemStack != null && (itemStack.getItem() instanceof ItemSword || itemStack.getItem() instanceof ItemAxe || itemStack.getItem() == Items.stick);
   }

   private boolean holdingWeapon(EntityPlayerSP entityPlayerSP, boolean flag) {
      return !flag || this.isWeapon(entityPlayerSP.getHeldItem());
   }

   void onRenderWorld(float value, boolean flag) {
      RodAimbotEngine.Shot shot2 = this.shot;
      EntityPlayer target2 = this.target;
      if (flag && shot2 != null && target2 != null && Utils.nullCheck()) {
         Vec3 vec3 = new Vec3(target2.lastTickPosX, target2.lastTickPosY, target2.lastTickPosZ);
         Vec3 vec32 = new Vec3(target2.posX, target2.posY, target2.posZ);
         double amount = now();
         double amount2 = 1.0 - Math.exp(-(amount - this.boxTime) / 120.0);
         if (this.box == null || this.boxPlayer != target2.getEntityId()) {
            amount2 = 1.0;
         }

         if (amount2 == 1.0) {
            this.box = new Vec3(0.0, 0.0, 0.0);
            this.boxChance = 0.0;
         }

         this.box = new Vec3(
            this.box.xCoord + (shot2.x - vec32.xCoord - this.box.xCoord) * amount2,
            this.box.yCoord + (shot2.y - vec32.yCoord - this.box.yCoord) * amount2,
            this.box.zCoord + (shot2.z - vec32.zCoord - this.box.zCoord) * amount2
         );
         this.boxChance = this.boxChance + (shot2.chance - this.boxChance) * amount2;
         this.boxPlayer = target2.getEntityId();
         this.boxTime = amount;
         double amount3 = clamp((this.boxChance - 0.2) / 0.6, 0.0, 1.0) * 2.0;
         RenderManager renderManager = this.mc.getRenderManager();
         double amount4 = vec3.xCoord + (vec32.xCoord - vec3.xCoord) * value + this.box.xCoord - renderManager.viewerPosX;
         double amount5 = vec3.yCoord + (vec32.yCoord - vec3.yCoord) * value + this.box.yCoord - renderManager.viewerPosY;
         double amount6 = vec3.zCoord + (vec32.zCoord - vec3.zCoord) * value + this.box.zCoord - renderManager.viewerPosZ;
         float value2 = (float)(0.2 + 0.8 * Math.min(1.0, 2.0 - amount3));
         float value3 = (float)(0.2 + 0.8 * Math.min(1.0, amount3));
         float value4 = 0.2F;
         GL11.glPushAttrib(24581);
         GL11.glPushMatrix();

         try {
            GL11.glEnable(3042);
            GL11.glBlendFunc(770, 771);
            GL11.glDisable(3553);
            GL11.glDisable(2896);
            GL11.glDisable(2929);
            GL11.glDepthMask(false);
            GL11.glLineWidth(2.0F);
            Tessellator tessellator = Tessellator.getInstance();
            WorldRenderer worldRenderer = tessellator.getWorldRenderer();
            worldRenderer.begin(1, DefaultVertexFormats.POSITION_COLOR);
            double[][] amounts = new double[][]{{-0.3, -0.3}, {0.3, -0.3}, {0.3, 0.3}, {-0.3, 0.3}};

            for (int i = 0; i < 4; i++) {
               double[] amounts2 = amounts[i];
               double[] amounts3 = amounts[(i + 1) % 4];

               for (int j = 0; j < 2; j++) {
                  worldRenderer.pos(amount4 + amounts2[0], amount5 + j * 1.8, amount6 + amounts2[1]).color(value2, value3, value4, 1.0F).endVertex();
                  worldRenderer.pos(amount4 + amounts3[0], amount5 + j * 1.8, amount6 + amounts3[1]).color(value2, value3, value4, 1.0F).endVertex();
               }

               worldRenderer.pos(amount4 + amounts2[0], amount5, amount6 + amounts2[1]).color(value2, value3, value4, 1.0F).endVertex();
               worldRenderer.pos(amount4 + amounts2[0], amount5 + 1.8, amount6 + amounts2[1]).color(value2, value3, value4, 1.0F).endVertex();
            }

            tessellator.draw();
         } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
         }
      } else {
         this.box = null;
      }
   }

   private void watch() {
      for (RodAimbotEngine.Track track : this.tracks.values()) {
         track.present = false;
      }

      double amount = now();

      for (EntityPlayer entityPlayer : this.mc.theWorld.playerEntities) {
         if (entityPlayer != this.mc.thePlayer) {
            Vec3 vec3 = new Vec3(entityPlayer.posX, entityPlayer.posY, entityPlayer.posZ);
            double rotationYaw2 = entityPlayer.rotationYaw;
            double rotationPitch2 = entityPlayer.rotationPitch;
            int ticksExisted2 = entityPlayer.ticksExisted;
            RodAimbotEngine.Track entityId = this.tracks.get(entityPlayer.getEntityId());
            if (entityId == null || ticksExisted2 < entityId.age) {
               entityId = new RodAimbotEngine.Track();
               entityId.add(amount - 500.0, vec3, Math.toRadians(rotationYaw2 + 90.0));
               entityId.goal = vec3;
               entityId.goalYaw = rotationYaw2;
               entityId.pitch = rotationPitch2;
               this.tracks.put(entityPlayer.getEntityId(), entityId);
            } else if (ticksExisted2 != entityId.age) {
               if (ticksExisted2 > entityId.age + 1) {
                  entityId.left = 0;
               }

               this.step(entityId, vec3, rotationYaw2, rotationPitch2);
            }

            entityId.present = true;
            entityId.age = ticksExisted2;
            entityId.shown = vec3;
            entityId.shownYaw = rotationYaw2;
            entityId.shownPitch = rotationPitch2;
            entityId.ground = entityPlayer.onGround;
            if (entityPlayer.hurtTime > 0) {
               entityId.hurt = amount - (10 - entityPlayer.hurtTime) * 50.0;
            }

            if (entityPlayer.isSwingInProgress || entityPlayer.swingProgress > 0.0F) {
               entityId.swing = amount - Math.max(0.0F, entityPlayer.swingProgress) * 50.0;
            }
         }
      }

      Iterator iterator2 = this.tracks.values().iterator();

      while (iterator2.hasNext()) {
         if (!((RodAimbotEngine.Track)iterator2.next()).present) {
            iterator2.remove();
         }
      }
   }

   private void step(RodAimbotEngine.Track track, Vec3 vec3, double amount, double amount2) {
      Vec3 shown2 = track.shown;
      double amount3 = track.left > 0 ? 1.0 / track.left : 0.0;
      boolean flag = same(vec3.xCoord, shown2.xCoord + (track.goal.xCoord - shown2.xCoord) * amount3)
         && same(vec3.yCoord, shown2.yCoord + (track.goal.yCoord - shown2.yCoord) * amount3)
         && same(vec3.zCoord, shown2.zCoord + (track.goal.zCoord - shown2.zCoord) * amount3)
         && Math.abs(wrap(amount - track.shownYaw - wrap(track.goalYaw - track.shownYaw) * amount3)) < 0.01;
      if (track.left > 0) {
         track.left--;
      }

      if (!flag) {
         int index = 3;

         for (int i = 3; i > 0; i--) {
            if (grid(shown2.xCoord + (vec3.xCoord - shown2.xCoord) * i)
               && grid(shown2.yCoord + (vec3.yCoord - shown2.yCoord) * i)
               && grid(shown2.zCoord + (vec3.zCoord - shown2.zCoord) * i)) {
               index = i;
               break;
            }
         }

         track.goal = new Vec3(
            shown2.xCoord + (vec3.xCoord - shown2.xCoord) * index,
            shown2.yCoord + (vec3.yCoord - shown2.yCoord) * index,
            shown2.zCoord + (vec3.zCoord - shown2.zCoord) * index
         );
         track.goalYaw = Math.rint((track.shownYaw + wrap(amount - track.shownYaw) * index) / 1.40625) * 1.40625;
         track.pitch = track.shownPitch + (amount2 - track.shownPitch) * index;
         track.left = index - 1;
         track.add(this.arrival > 0.0 ? this.arrival : now() - 25.0, track.goal, Math.toRadians(track.goalYaw + 90.0));
      }
   }

   private EntityPlayer pickTarget(EntityPlayerSP entityPlayerSP, Vec3 vec3, double amount, double amount2, boolean flag, boolean flag2) {
      if (this.target != null && this.valid(entityPlayerSP, vec3, this.target, amount, amount2, flag, flag2)) {
         this.unseen = entityPlayerSP.canEntityBeSeen(this.target) ? 0 : this.unseen + 1;
         if (this.unseen <= 10) {
            return this.target;
         }
      }

      this.unseen = 0;
      EntityPlayer entityPlayer = null;
      double amount3 = 1.0E9;

      for (EntityPlayer entityPlayer2 : this.mc.theWorld.playerEntities) {
         if (this.valid(entityPlayerSP, vec3, entityPlayer2, amount, amount2, flag, flag2)) {
            double amount4 = vec3.distanceTo(new Vec3(entityPlayer2.posX, entityPlayer2.posY, entityPlayer2.posZ));
            double amount5 = this.angleTo(entityPlayerSP, vec3, entityPlayer2) + amount4 * 0.15;
            if (amount5 < amount3 && entityPlayerSP.canEntityBeSeen(entityPlayer2)) {
               amount3 = amount5;
               entityPlayer = entityPlayer2;
            }
         }
      }

      return entityPlayer;
   }

   private boolean valid(EntityPlayerSP entityPlayerSP, Vec3 vec3, EntityPlayer entityPlayer, double amount, double amount2, boolean flag, boolean flag2) {
      if (entityPlayer != null
         && entityPlayer != entityPlayerSP
         && !entityPlayer.isDead
         && entityPlayer.deathTime == 0
         && !(entityPlayer.getHealth() <= 0.0F)
         && this.tracks.containsKey(entityPlayer.getEntityId())) {
         double amount3 = vec3.distanceTo(new Vec3(entityPlayer.posX, entityPlayer.posY, entityPlayer.posZ));
         if (amount3 > amount2 || this.angleTo(entityPlayerSP, vec3, entityPlayer) > amount) {
            return false;
         } else if (flag && entityPlayer.isInvisible()) {
            return false;
         } else {
            return !AntiBot.isBot(entityPlayer) && !Utils.isFriended(entityPlayer) && (!flag2 || !Utils.isTeammate(entityPlayer))
               ? this.mc.isSingleplayer() || this.mc.getNetHandler() != null && this.mc.getNetHandler().getPlayerInfo(entityPlayer.getUniqueID()) != null
               : false;
         }
      } else {
         return false;
      }
   }

   private double angleTo(EntityPlayerSP entityPlayerSP, Vec3 vec3, EntityPlayer entityPlayer) {
      return Math.abs(wrap(Math.toDegrees(Math.atan2(entityPlayer.posZ - vec3.zCoord, entityPlayer.posX - vec3.xCoord)) - 90.0 - entityPlayerSP.rotationYaw));
   }

   private double[] turn(double amount, double amount2, double amount3, double amount4, double amount5) {
      double amount6 = amount4 / 2.0;
      double amount7 = amount5 / 2.0;
      amount6 = Math.max(6.25, amount6 * amount6) * (0.9 + 0.2 * this.random.nextDouble());
      amount7 = Math.max(6.25, amount7 * amount7) * (0.9 + 0.2 * this.random.nextDouble());
      double amount8 = 40.0 + 80.0 * this.random.nextDouble();
      double amount9 = 0.0;
      double amount10 = 0.0;
      int index = Math.max(1, (int)Math.ceil(amount3 / 0.005));

      for (int i = 0; i < index; i++) {
         double amount11 = amount3 / index;
         double amount12 = amount - amount9;
         amount9 += amount12 * Math.min(1.0, amount6 * amount11);
         amount10 += (amount2 - amount10) * Math.max(0.0, 1.0 - Math.abs(amount12) / amount8) * Math.min(1.0, amount7 * amount11);
      }

      return new double[]{amount9, amount10 + (this.random.nextDouble() * 2.0 - 1.0) * Math.abs(amount9) * 0.02};
   }

   private RodAimbotEngine.Shot solve(EntityPlayerSP entityPlayerSP, Vec3 vec3, Vec3 vec32, double amount, double amount2) {
      RodAimbotEngine.Track entityId = this.tracks.get(this.target.getEntityId());
      if (entityId == null) {
         return null;
      }

      if (++this.floorAge >= 10) {
         this.floorAge = 0;
         this.floor.clear();
      }

      double amount3 = vec3.xCoord + vec32.xCoord;
      double amount4 = vec3.yCoord + (entityPlayerSP.onGround ? 0.0 : (vec32.yCoord - 0.08) * 0.98);
      double amount5 = vec3.zCoord + vec32.zCoord;
      double amount6 = entityId.x[0] - amount3;
      double amount7 = entityId.z[0] - amount5;
      double amount8 = Math.max(0.1, Math.hypot(amount6, amount7));
      double amount9 = amount6 / amount8;
      double amount10 = amount7 / amount8;
      double amount11 = clamp(now() - entityId.at(0), 0.0, 600.0);
      double amount12 = (amount11 + amount2) / 50.0 - 0.5;
      float[] values = this.inputs(amount3, amount4, amount5, entityId, amount11, amount2, amount8, amount9, amount10);
      double amount13 = amount4 + entityPlayerSP.getEyeHeight() - 0.1;
      double amount14 = entityId.x[0];
      double amount15 = entityId.y[0];
      double amount16 = entityId.z[0];
      double amount17 = 0.0;

      for (int i = 0; i < 4; i++) {
         double[] amounts = predict(values, arc(amount3, amount13, amount5, amount14, amount15 + 0.9, amount16, amount)[0], amount12);
         amount14 = entityId.x[0] + amounts[0] * amount9 - amounts[1] * amount10;
         amount16 = entityId.z[0] + amounts[0] * amount10 + amounts[1] * amount9;
         amount15 = entityId.y[0] + amounts[2];
         amount17 = amounts[3];
      }

      double[] amounts2 = arc(amount3, amount13, amount5, amount14, amount15 + 0.9, amount16, amount);
      if (amounts2[7] == 0.0) {
         return null;
      }

      RodAimbotEngine.Shot shot = new RodAimbotEngine.Shot();
      shot.x = amount14;
      shot.y = amount15;
      shot.z = amount16;
      shot.chance = amount17;
      shot.ticks = amounts2[0];
      shot.startX = amounts2[5];
      shot.startY = amount13;
      shot.startZ = amounts2[6];
      shot.speedX = amounts2[1] * amounts2[3];
      shot.speedY = amounts2[2];
      shot.speedZ = amounts2[1] * amounts2[4];
      shot.yaw = Math.toDegrees(Math.atan2(amounts2[4], amounts2[3])) - 90.0;
      shot.pitch = -Math.toDegrees(Math.atan2(amounts2[2], amounts2[1]));
      if (this.blocked(shot)) {
         shot.chance = 0.0;
      }

      return shot;
   }

   private float[] inputs(
      double amount,
      double amount2,
      double amount3,
      RodAimbotEngine.Track track,
      double amount4,
      double amount5,
      double amount6,
      double amount7,
      double amount8
   ) {
      float[] values = new float[INPUTS];
      int index2 = 0;
      double[][] amounts = new double[21][];

      for (int i = 0; i <= 20; i++) {
         amounts[i] = this.past(track, track.at(0) - 50.0 * i);
      }

      for (int j = 0; j < 20; j++) {
         double amount9 = amounts[j][0] - amounts[j + 1][0];
         double amount10 = amounts[j][1] - amounts[j + 1][1];
         double amount11 = amounts[j][2] - amounts[j + 1][2];
         values[index2++] = (float)((amount9 * amount7 + amount11 * amount8) * 4.0);
         values[index2++] = (float)((amount11 * amount7 - amount9 * amount8) * 4.0);
         values[index2++] = (float)(amount10 * 4.0);
      }

      for (int k = 0; k < 7; k++) {
         int index3 = track.index(k);
         int index4 = track.index(k + 1);
         double amount12 = track.x[index3] - track.x[index4];
         double amount13 = track.z[index3] - track.z[index4];
         values[index2++] = (float)((amount12 * amount7 + amount13 * amount8) * 2.0);
         values[index2++] = (float)((amount13 * amount7 - amount12 * amount8) * 2.0);
         values[index2++] = (float)((track.y[index3] - track.y[index4]) * 2.0);
      }

      for (int m = 0; m < 7; m++) {
         values[index2++] = (float)(Math.min(400.0, track.at(m) - track.at(m + 1)) / 100.0);
      }

      double amount14 = track.yaw[0] - Math.atan2(track.z[0] - amount3, track.x[0] - amount);
      values[index2++] = (float)(amount4 / 100.0);
      values[index2++] = (float)Math.cos(amount14);
      values[index2++] = (float)Math.sin(amount14);
      values[index2++] = (float)(track.pitch / 90.0);
      values[index2++] = (float)((track.y[0] - amount2) / 20.0);
      values[index2++] = (float)(amount6 / 30.0);
      values[index2++] = (float)(amount5 / 150.0);
      double amount15 = clamp(Math.rint((track.at(0) - track.hurt) / 50.0), 0.0, 40.0);
      double amount16 = clamp(Math.rint((track.at(0) - track.swing) / 50.0), 0.0, 40.0);
      values[index2++] = (float)Math.exp(-(amount15 + Math.floor(amount4 / 50.0)) / 8.0);
      values[index2++] = (float)Math.exp(-amount16 / 6.0);
      int[] indexs = new int[]{1, 2, 4, 8, 16};
      double[] amounts2 = new double[]{3.0, 2.0, 1.5, 1.0, 1.0};

      for (int n = 0; n < indexs.length; n++) {
         values[index2++] = (float)(wrapRadians(amounts[0][3] - amounts[indexs[n]][3]) * amounts2[n]);
      }

      values[index2++] = this.target.isSprinting() ? 1.0F : 0.0F;
      values[index2++] = track.ground ? 1.0F : 0.0F;
      values[index2++] = this.target.isSneaking() ? 1.0F : 0.0F;
      values[index2++] = this.target.isUsingItem() ? 1.0F : 0.0F;
      RodAimbotEngine.Track track2 = this.nearest(track);
      if (track2 != null) {
         double amount17 = track2.x[0] - track.x[0];
         double amount18 = track2.y[0] - track.y[0];
         double amount19 = track2.z[0] - track.z[0];
         values[index2] = (float)clamp((amount17 * amount7 + amount19 * amount8) / 6.0, -3.0, 3.0);
         values[index2 + 1] = (float)clamp((amount19 * amount7 - amount17 * amount8) / 6.0, -3.0, 3.0);
         values[index2 + 2] = (float)clamp(amount18 / 6.0, -3.0, 3.0);
         values[index2 + 3] = (float)Math.exp(-Math.sqrt(amount17 * amount17 + amount18 * amount18 + amount19 * amount19) / 4.0);
         values[index2 + 4] = 1.0F;
      }

      index2 += 5;
      double amount20 = track.y[0];
      int index5 = MathHelper.floor_double(amount20 + 0.01);

      for (double amount21 : RINGS) {
         for (int p = 0; p < 12; p++) {
            double amount22 = amount21 * Math.cos(p * 2.0 * Math.PI / 12.0);
            double amount23 = amount21 * Math.sin(p * 2.0 * Math.PI / 12.0);
            int index6 = MathHelper.floor_double(track.x[0] + amount22 * amount7 - amount23 * amount8);
            int index7 = MathHelper.floor_double(track.z[0] + amount22 * amount8 + amount23 * amount7);
            double amount24 = -5.0;

            for (int q = 2; q > -6; q--) {
               if (this.solid(index6, index5 + q, index7)) {
                  amount24 = index5 + q + 1 - amount20;
                  break;
               }
            }

            values[index2++] = (float)(clamp(amount24, -5.0, 3.0) / 2.0);
         }
      }

      values[index2] = 1.0F;
      return values;
   }

   private double[] past(RodAimbotEngine.Track track, double amount) {
      int index2 = 0;

      while (index2 < 23 && track.at(index2) > amount + 0.01) {
         index2++;
      }

      int index3 = track.index(index2);
      int index4 = track.index(Math.max(0, index2 - 1));
      double amount2 = 0.0;
      if (index2 > 0) {
         double amount3 = track.at(index2 - 1);
         double amount4 = Math.max(1.0, amount3 - track.at(index2));
         double amount5 = amount4 > 160.0 ? 100.0 : amount4;
         amount2 = clamp((amount - (amount3 - amount5)) / amount5, 0.0, 1.0);
      }

      return new double[]{
         track.x[index3] + (track.x[index4] - track.x[index3]) * amount2,
         track.y[index3] + (track.y[index4] - track.y[index3]) * amount2,
         track.z[index3] + (track.z[index4] - track.z[index3]) * amount2,
         track.yaw[index3] + wrapRadians(track.yaw[index4] - track.yaw[index3]) * amount2
      };
   }

   private RodAimbotEngine.Track nearest(RodAimbotEngine.Track track) {
      RodAimbotEngine.Track track2 = null;
      double amount = 1.0E9;

      for (RodAimbotEngine.Track track3 : this.tracks.values()) {
         if (track3 != track) {
            double amount2 = track3.x[0] - track.x[0];
            double amount3 = track3.y[0] - track.y[0];
            double amount4 = track3.z[0] - track.z[0];
            double amount5 = amount2 * amount2 + amount3 * amount3 + amount4 * amount4;
            if (amount5 < amount && Math.abs(amount2) <= 30.0 && Math.abs(amount3) <= 30.0 && Math.abs(amount4) <= 30.0) {
               amount = amount5;
               track2 = track3;
            }
         }
      }

      return track2;
   }

   private boolean blocked(RodAimbotEngine.Shot shot) {
      double startX2 = shot.startX;
      double startY2 = shot.startY;
      double startZ2 = shot.startZ;
      double speedX2 = shot.speedX;
      double speedY2 = shot.speedY;
      double speedZ2 = shot.speedZ;

      for (double amount = shot.ticks - 0.3; amount > 0.0; amount--) {
         for (int i = 1; i <= 8; i++) {
            double amount2 = Math.min(1.0, amount) * i / 8.0;
            double amount3 = startY2 + speedY2 * amount2;
            int index = MathHelper.floor_double(startX2 + speedX2 * amount2);
            int index2 = MathHelper.floor_double(amount3);
            int index3 = MathHelper.floor_double(startZ2 + speedZ2 * amount2);
            if (this.solid(index, index2, index3)) {
               BlockPos blockPos = new BlockPos(index, index2, index3);
               if (!this.mc.theWorld.isBlockLoaded(blockPos)) {
                  return false;
               }

               Block block = this.mc.theWorld.getBlockState(blockPos).getBlock();
               if (block != null) {
                  block.setBlockBoundsBasedOnState(this.mc.theWorld, blockPos);
                  if (amount3 - index2 < block.getBlockBoundsMaxY()) {
                     return true;
                  }
               }
            }
         }

         startX2 += speedX2;
         startY2 += speedY2;
         startZ2 += speedZ2;
         speedX2 *= 0.92;
         speedY2 = (speedY2 - 0.04) * 0.92;
         speedZ2 *= 0.92;
      }

      return false;
   }

   private boolean solid(int index, int index2, int index3) {
      long time = (index & 67108863L) << 38 | (index3 & 67108863L) << 12 | index2 & 4095L;
      Boolean boolean2 = this.floor.get(time);
      if (boolean2 == null) {
         BlockPos blockPos = new BlockPos(index, index2, index3);
         if (!this.mc.theWorld.isBlockLoaded(blockPos)) {
            boolean2 = false;
         } else {
            Block block = this.mc.theWorld.getBlockState(blockPos).getBlock();
            if (block == null) {
               boolean2 = false;
            } else {
               ResourceLocation nameForObject = Block.blockRegistry.getNameForObject(block);
               boolean2 = nameForObject != null && !PASSABLE.contains(nameForObject.getResourcePath());
            }
         }

         this.floor.put(time, boolean2);
      }

      return boolean2;
   }

   private static boolean same(double amount, double amount2) {
      return Math.abs(amount - amount2) < 1.0E-6;
   }

   private static boolean grid(double amount) {
      return Math.abs(amount * 32.0 - Math.rint(amount * 32.0)) < 0.001;
   }

   private static double now() {
      return System.nanoTime() / 1000000.0;
   }

   private static double clamp(double amount, double amount2, double amount3) {
      return Math.max(amount2, Math.min(amount3, amount));
   }

   private static double wrap(double amount) {
      amount %= 360.0;
      return amount >= 180.0 ? amount - 360.0 : (amount < -180.0 ? amount + 360.0 : amount);
   }

   private static double wrapRadians(double amount) {
      amount %= Math.PI * 2;
      return amount >= Math.PI ? amount - (Math.PI * 2) : (amount < -Math.PI ? amount + (Math.PI * 2) : amount);
   }

   private static final class Shot {
      double x;
      double y;
      double z;
      double chance;
      double yaw;
      double pitch;
      double startX;
      double startY;
      double startZ;
      double speedX;
      double speedY;
      double speedZ;
      double ticks;

      Shot() {
      }
   }

   private static final class Track {
      final double[] time = new double[24];
      final double[] x = new double[24];
      final double[] y = new double[24];
      final double[] z = new double[24];
      final double[] yaw = new double[24];
      int count;
      double pitch;
      double hurt = -1.0E9;
      double swing = -1.0E9;
      boolean ground;
      boolean present;
      int age;
      int left;
      Vec3 shown;
      Vec3 goal;
      double shownYaw;
      double goalYaw;
      double shownPitch;

      Track() {
      }

      void add(double amount, Vec3 vec3, double amount2) {
         if (this.count > 0) {
            if (Math.abs(vec3.xCoord - this.x[0]) + Math.abs(vec3.yCoord - this.y[0]) + Math.abs(vec3.zCoord - this.z[0]) > 8.0) {
               this.count = 0;
            } else {
               amount = Math.max(amount, this.time[0] + 1.0);
            }
         }

         int index2 = Math.min(this.count, 23);

         for (int i = index2; i > 0; i--) {
            this.time[i] = this.time[i - 1];
            this.x[i] = this.x[i - 1];
            this.y[i] = this.y[i - 1];
            this.z[i] = this.z[i - 1];
            this.yaw[i] = this.yaw[i - 1];
         }

         this.time[0] = amount;
         this.x[0] = vec3.xCoord;
         this.y[0] = vec3.yCoord;
         this.z[0] = vec3.zCoord;
         this.yaw[0] = amount2;
         this.count = index2 + 1;
      }

      int index(int index) {
         return Math.min(index, this.count - 1);
      }

      double at(int index) {
         return index < this.count ? this.time[index] : this.time[this.count - 1] - 1000.0;
      }
   }
}
