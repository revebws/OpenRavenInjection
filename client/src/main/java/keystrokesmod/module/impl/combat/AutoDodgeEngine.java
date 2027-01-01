package keystrokesmod.module.impl.combat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.mixin.impl.accessor.IAccessorEntityArrow;
import keystrokesmod.mixin.impl.accessor.IAccessorKeyBinding;
import keystrokesmod.module.impl.player.Scaffold;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

final class AutoDodgeEngine {
   static final double ARROW_GROW = 0.3;
   static final int LOOKAHEAD = 40;
   static final double FADE_BLOCKS = 4.5;
   static final int RINGS = 48;
   static final double STRAFE_TICKS = 4.5;
   static final int STRAFE_MIN = 6;
   static final int STRAFE_RANDOM = 8;
   static final int STEADY_TICKS = 40;
   static final int RELEASE_AT = 12;
   private final Minecraft mc = Minecraft.getMinecraft();
   private final Map<Integer, Integer> drawTicks = new HashMap<>();
   private final HashSet<Integer> drawing = new HashSet<>();
   private final Map<Integer, AutoDodgeEngine.Trail> trails = new HashMap<>();
   private final Map<Integer, Float> zoneAlpha = new HashMap<>();
   private final HashSet<Integer> leaders = new HashSet<>();
   private final Map<Long, Double> blocks = new HashMap<>();
   private final Random random = new Random();
   private int mode;
   private int calmTicks = 99;
   private double lag;
   private boolean releasing;
   private int strafeSide = 1;
   private int strafeTicks;
   private int strafeAge;
   private boolean keepReleased;
   private float moveForward;
   private float moveStrafe;
   private double dirX;
   private double dirZ;
   private boolean rotated;
   private float flickYaw;
   private double floorY;
   private boolean floorInitialized;
   private long lastFrame;

   boolean isReleasing() {
      return this.releasing;
   }

   boolean isFlicking() {
      return this.mode == 2;
   }

   void reset(boolean flag) {
      this.drawTicks.clear();
      this.drawing.clear();
      if (this.releasing) {
         this.releaseDone(flag);
      }

      this.strafeTicks = 0;
      this.strafeAge = 0;
      this.leaders.clear();
      this.calmTicks = 99;
      this.trails.clear();
      this.zoneAlpha.clear();
      this.blocks.clear();
      this.mode = 0;
      this.rotated = false;
      this.keepReleased = false;
      this.floorInitialized = false;
      this.lastFrame = 0L;
   }

   void onPreUpdate(boolean flag, Object object, double amount, double amount2, boolean flag2, boolean flag3, boolean flag4, boolean flag5, boolean flag6) {
      this.mode = 0;
      this.rotated = false;
      this.calmTicks++;
      this.blocks.clear();
      if (Utils.nullCheck()) {
         EntityPlayerSP thePlayer2 = this.mc.thePlayer;
         Vec3 vec3 = new Vec3(thePlayer2.posX, thePlayer2.posY, thePlayer2.posZ);
         if (thePlayer2.onGround || !this.floorInitialized) {
            this.floorY = vec3.yCoord;
            this.floorInitialized = true;
         }

         this.lag = amount / 50.0;
         EntityPlayer entityPlayer = this.trackShooters(thePlayer2, flag5);
         List list = this.trackArrows(thePlayer2, vec3);
         if (this.releasing && this.calmTicks > 3 && !this.keepReleased) {
            this.releaseDone(flag6);
         }

         this.keepReleased = false;
         if (flag && !thePlayer2.isDead && !thePlayer2.isRiding() && !thePlayer2.capabilities.isFlying && this.mc.currentScreen == null && !Scaffold.active) {
            if (!list.isEmpty() && this.dodge(thePlayer2, vec3, list, amount2, flag2, flag4)) {
               if (this.mode == 2) {
                  this.applyFlickRotation(thePlayer2, object);
               }
            } else {
               if (entityPlayer != null && this.calmTicks > 2 && flag3) {
                  this.strafe(thePlayer2, vec3, entityPlayer, flag4);
               }
            }
         }
      }
   }

   private void applyFlickRotation(EntityPlayerSP entityPlayerSP, Object object) {
      float value = RotationUtils.serverRotations[0];
      float value2 = RotationUtils.serverRotations[1];
      float value3 = yawOf(this.dirX, this.dirZ);
      float value4 = MathHelper.clamp_float(entityPlayerSP.rotationPitch, -80.0F, 80.0F);
      float value5 = value + MathHelper.wrapAngleTo180_float(value3 - value);
      float[] values = RotationUtils.fixRotation(value5, value4, value, value2);
      this.flickYaw = values[0];
      this.rotated = true;
      RotationHelper.get().claimRotations(object, values[0], values[1], true);
   }

   void onPrePlayerInput(PrePlayerInputEvent prePlayerInputEvent) {
      if (this.mode != 0 && Utils.nullCheck() && !Scaffold.active && this.mc.currentScreen == null) {
         if (this.mode == 2 && this.rotated) {
            prePlayerInputEvent.setForward(1.0F);
            prePlayerInputEvent.setStrafe(0.0F);
            prePlayerInputEvent.setJump(true);
            prePlayerInputEvent.setSneak(false);
            EntityPlayerSP thePlayer2 = this.mc.thePlayer;
            if (thePlayer2 != null
               && !thePlayer2.isUsingItem()
               && !thePlayer2.isCollidedHorizontally
               && thePlayer2.getFoodStats().getFoodLevel() > 6
               && !thePlayer2.isPotionActive(Potion.blindness)) {
               thePlayer2.setSprinting(true);
            }
         } else {
            prePlayerInputEvent.setForward(this.moveForward);
            prePlayerInputEvent.setStrafe(this.moveStrafe);
         }
      }
   }

   void onPostMotion() {
      this.rotated = false;
   }

   void onRenderWorld(float value, boolean flag, double amount, boolean flag2, boolean flag3) {
      if (Utils.nullCheck() && (flag || flag2 || !this.trails.isEmpty())) {
         if (!flag && !flag2) {
            this.trails.values().removeIf(value2 -> !value2.moving);
         } else {
            EntityPlayerSP thePlayer2 = this.mc.thePlayer;
            long time = System.currentTimeMillis();
            float value3 = this.lastFrame == 0L ? 0.0F : Math.min(200.0F, (float)(time - this.lastFrame));
            this.lastFrame = time;
            float value4 = (float)Math.pow(0.5, value3 / 45.0);
            RenderManager renderManager = this.mc.getRenderManager();
            double viewerPosX2 = renderManager.viewerPosX;
            double viewerPosY2 = renderManager.viewerPosY;
            double viewerPosZ2 = renderManager.viewerPosZ;
            GL11.glPushAttrib(24581);
            GL11.glPushMatrix();

            try {
               GL11.glEnable(3042);
               GL11.glBlendFunc(770, 771);
               GL11.glDisable(3553);
               GL11.glDisable(2896);
               GL11.glDisable(2884);
               GL11.glDisable(3008);
               GL11.glDepthMask(false);
               if (flag) {
                  this.drawZones(thePlayer2, viewerPosX2, viewerPosY2, viewerPosZ2, value, value4, amount, flag3);
               }

               if (flag2) {
                  this.drawTrails(viewerPosX2, viewerPosY2, viewerPosZ2, value, value4);
               } else {
                  this.trails.values().removeIf(value2 -> !value2.moving);
               }
            } finally {
               GL11.glPopMatrix();
               GL11.glPopAttrib();
            }
         }
      }
   }

   private boolean dodge(EntityPlayerSP entityPlayerSP, Vec3 vec3, List<Vec3[]> list, double amount, boolean flag, boolean flag2) {
      int[] indexs = new int[]{Math.max(0, (int)Math.floor(this.lag - 0.5)), (int)Math.floor(this.lag + 1.4)};
      int[] indexs2 = new int[]{(int)Math.floor(this.lag), (int)Math.floor(this.lag + 0.99)};
      float value = (isBindDown(this.mc.gameSettings.keyBindForward) ? 1 : 0) - (isBindDown(this.mc.gameSettings.keyBindBack) ? 1 : 0);
      float value2 = (isBindDown(this.mc.gameSettings.keyBindLeft) ? 1 : 0) - (isBindDown(this.mc.gameSettings.keyBindRight) ? 1 : 0);
      Vec3[] vec3s = null;
      int index = Integer.MAX_VALUE;

      for (Vec3[] vec3s2 : list) {
         int index2 = this.hitTick(entityPlayerSP, Collections.singletonList(vec3s2), value, value2, entityPlayerSP.rotationYaw, false, amount, indexs, 99);
         if (index2 >= 0 && index2 < index) {
            index = index2;
            vec3s = vec3s2;
         }
      }

      if (vec3s == null) {
         return false;
      }

      double amount2 = vec3s[1].xCoord - vec3s[0].xCoord;
      double amount3 = vec3s[1].zCoord - vec3s[0].zCoord;
      double amount4 = Math.sqrt(amount2 * amount2 + amount3 * amount3);
      if (amount4 < 1.0E-4) {
         return false;
      }

      double amount5 = amount3 / amount4;
      double amount6 = -amount2 / amount4;
      double amount7 = (vec3.xCoord - vec3s[0].xCoord) * amount5 + (vec3.zCoord - vec3s[0].zCoord) * amount6;
      double amount8 = entityPlayerSP.motionX * amount5 + entityPlayerSP.motionZ * amount6;
      int index3;
      if (this.calmTicks <= 2) {
         index3 = amount5 * this.dirX + amount6 * this.dirZ >= 0.0 ? 1 : -1;
      } else if (Math.abs(amount7 + amount8 * 2.0) < 0.1) {
         index3 = amount5 * this.dirX + amount6 * this.dirZ > 0.0 ? -1 : 1;
      } else {
         index3 = amount7 + amount8 * 2.0 > 0.0 ? 1 : -1;
      }

      boolean flag3 = entityPlayerSP.isUsingItem();
      boolean flag4 = !entityPlayerSP.isCollidedHorizontally
         && entityPlayerSP.getFoodStats().getFoodLevel() > 6
         && !entityPlayerSP.isPotionActive(Potion.blindness);
      boolean flag5 = flag && entityPlayerSP.onGround && !flag3 && !entityPlayerSP.isSneaking() && flag4;
      double amount9 = Math.min(0.1, amount);
      if (this.tryDodge(entityPlayerSP, list, amount5, amount6, index3, false, amount, indexs, 99)) {
         return true;
      }

      if (flag3 && flag2) {
         this.releasing = true;
         ((IAccessorKeyBinding)this.mc.gameSettings.keyBindUseItem).setPressedState(false);
      }

      int index4 = this.releasing ? 1 : 99;
      double[] amounts = new double[]{amount9, amount9, 0.0, -0.1, -0.2, -0.3, -0.4, -0.5};

      for (int i = 0; i < amounts.length; i++) {
         int[] indexs3 = i == 0 ? indexs : indexs2;
         if (this.tryDodge(entityPlayerSP, list, amount5, amount6, index3, false, amounts[i], indexs3, index4)) {
            return true;
         }

         if (flag5 && this.tryDodge(entityPlayerSP, list, amount5, amount6, index3, true, amounts[i], indexs3, index4)) {
            return true;
         }
      }

      if (this.hitTick(entityPlayerSP, list, 0.0F, 0.0F, entityPlayerSP.rotationYaw, false, 0.0, indexs2, 99) == -1) {
         this.mode = 1;
         this.moveForward = 0.0F;
         this.moveStrafe = 0.0F;
         this.calmTicks = 0;
         return true;
      }

      float[] values = keysFor(amount5 * index3, amount6 * index3, entityPlayerSP.rotationYaw);
      if (this.hasGround(vec3.xCoord + amount5 * index3, vec3.yCoord, vec3.zCoord + amount6 * index3)) {
         this.start(flag5 ? 2 : 1, amount5 * index3, amount6 * index3, values);
      }

      return true;
   }

   private boolean tryDodge(
      EntityPlayerSP entityPlayerSP, List<Vec3[]> list, double amount, double amount2, int index, boolean flag, double amount3, int[] indexs, int index2
   ) {
      int[] indexs2 = new int[]{index, -index};
      int[] indexs3 = new int[]{0, 25, -25, 50, -50};

      for (int i : indexs2) {
         for (int j : indexs3) {
            double amount4 = Math.toRadians(j);
            double amount5 = Math.sin(amount4);
            double amount6 = Math.cos(amount4);
            double amount7 = (amount * amount6 - amount2 * amount5) * i;
            double amount8 = (amount2 * amount6 + amount * amount5) * i;
            float[] values = keysFor(amount7, amount8, entityPlayerSP.rotationYaw);
            int index3 = flag
               ? this.hitTick(entityPlayerSP, list, 1.0F, 0.0F, yawOf(amount7, amount8), true, amount3, indexs, index2)
               : this.hitTick(entityPlayerSP, list, values[0], values[1], entityPlayerSP.rotationYaw, false, amount3, indexs, index2);
            if (index3 == -1) {
               this.start(flag ? 2 : 1, amount7, amount8, values);
               return true;
            }
         }
      }

      return false;
   }

   private void start(int index, double amount, double amount2, float[] values) {
      this.mode = index;
      this.dirX = amount;
      this.dirZ = amount2;
      this.moveForward = values[0];
      this.moveStrafe = values[1];
      this.calmTicks = 0;
   }

   private void releaseDone(boolean flag) {
      this.releasing = false;
      if (!flag && this.mc.gameSettings != null && this.mc.currentScreen == null && isBindDown(this.mc.gameSettings.keyBindUseItem)) {
         ((IAccessorKeyBinding)this.mc.gameSettings.keyBindUseItem).setPressedState(true);
      }
   }

   private void strafe(EntityPlayerSP entityPlayerSP, Vec3 vec3, EntityPlayer entityPlayer, boolean flag) {
      if (!isBindDown(this.mc.gameSettings.keyBindLeft) && !isBindDown(this.mc.gameSettings.keyBindRight)) {
         double amount = vec3.xCoord - entityPlayer.posX;
         double amount2 = vec3.zCoord - entityPlayer.posZ;
         double amount3 = Math.sqrt(amount * amount + amount2 * amount2);
         if (!(amount3 < 1.5) && !(amount3 > 3.0 * (this.lag + 4.5))) {
            double amount4 = amount2 / amount3;
            double amount5 = -amount / amount3;
            if (--this.strafeTicks <= 0) {
               this.strafeSide = -this.strafeSide;
               this.strafeAge = 0;
               this.strafeTicks = this.leaders.contains(entityPlayer.getEntityId()) ? 6 + this.random.nextInt(8) : 40;
            }

            if (++this.strafeAge >= 6) {
               double amount6 = Math.toRadians(entityPlayer.rotationYaw);
               double amount7 = (amount5 * Math.cos(amount6) - amount4 * Math.sin(amount6)) * amount3 * this.strafeSide;
               double amount8 = 0.2 * (amount3 / 6.0 - 2.0 - this.lag / 2.0 - (2.0 + this.lag) / 2.0);
               boolean flag2 = amount7 > amount8;
               if (flag2 != this.leaders.contains(entityPlayer.getEntityId())) {
                  if (flag2) {
                     this.leaders.add(entityPlayer.getEntityId());
                  } else {
                     this.leaders.remove(entityPlayer.getEntityId());
                  }

                  this.strafeTicks = flag2 ? Math.min(this.strafeTicks, 1 + this.random.nextInt(4)) : 40;
               }
            }

            if (!this.canStep(vec3, amount4 * this.strafeSide, amount5 * this.strafeSide)) {
               this.strafeSide = -this.strafeSide;
               this.strafeTicks = 6;
               this.strafeAge = 0;
               if (!this.canStep(vec3, amount4 * this.strafeSide, amount5 * this.strafeSide)) {
                  return;
               }
            }

            Integer entityId = this.drawTicks.get(entityPlayer.getEntityId());
            if (entityId != null && entityId >= 12 && flag) {
               this.keepReleased = true;
               if (entityPlayerSP.isUsingItem()) {
                  this.releasing = true;
                  ((IAccessorKeyBinding)this.mc.gameSettings.keyBindUseItem).setPressedState(false);
               }
            }

            float[] values = keysFor(amount4 * this.strafeSide, amount5 * this.strafeSide, entityPlayerSP.rotationYaw);
            this.mode = 1;
            this.moveForward = values[0];
            this.moveStrafe = values[1];
         }
      }
   }

   private boolean canStep(Vec3 vec3, double amount, double amount2) {
      return this.hasGround(vec3.xCoord + amount * 1.3, vec3.yCoord, vec3.zCoord + amount2 * 1.3)
         && !this.solid(vec3.xCoord + amount * 0.8, vec3.yCoord + 0.6, vec3.zCoord + amount2 * 0.8)
         && !this.solid(vec3.xCoord + amount * 0.8, vec3.yCoord + 1.6, vec3.zCoord + amount2 * 0.8);
   }

   private EntityPlayer trackShooters(EntityPlayerSP entityPlayerSP, boolean flag) {
      Vec3 vec3 = new Vec3(entityPlayerSP.posX, entityPlayerSP.posY, entityPlayerSP.posZ);
      EntityPlayer entityPlayer = null;
      double amount = 32.0;

      for (EntityPlayer entityPlayer2 : this.mc.theWorld.playerEntities) {
         if (entityPlayer2 != entityPlayerSP) {
            ItemStack heldItem = entityPlayer2.getHeldItem();
            if (heldItem != null && heldItem.getItem() instanceof ItemBow && entityPlayer2.isUsingItem() && !entityPlayer2.isDead) {
               int entityId = entityPlayer2.getEntityId();
               this.drawTicks.put(entityId, this.drawing.add(entityId) ? 1 : this.drawTicks.getOrDefault(entityId, 0) + 1);
               if (!AntiBot.isBot(entityPlayer2) && !Utils.isFriended(entityPlayer2) && (!flag || !Utils.isTeammate(entityPlayer2))) {
                  Vec3 vec32 = new Vec3(entityPlayer2.posX, entityPlayer2.posY, entityPlayer2.posZ);
                  double amount2 = Math.abs(yawOf(vec3.xCoord - vec32.xCoord, vec3.zCoord - vec32.zCoord) - entityPlayer2.rotationYaw) % 360.0;
                  double amount3 = vec32.distanceTo(vec3);
                  if (Math.min(amount2, 360.0 - amount2) < 30.0 && amount3 < amount) {
                     amount = amount3;
                     entityPlayer = entityPlayer2;
                  }
               }
            } else {
               this.drawing.remove(entityPlayer2.getEntityId());
            }
         }
      }

      return entityPlayer;
   }

   private List<Vec3[]> trackArrows(EntityPlayerSP entityPlayerSP, Vec3 vec3) {
      ArrayList arrayList = new ArrayList();

      for (AutoDodgeEngine.Trail trail : this.trails.values()) {
         trail.moving = false;
      }

      for (Entity entity : this.mc.theWorld.loadedEntityList) {
         if (entity instanceof EntityArrow && !entity.isDead) {
            EntityArrow entityArrow = (EntityArrow)entity;
            if (!((IAccessorEntityArrow)entityArrow).getInGround()) {
               Vec3 vec32 = new Vec3(entityArrow.posX, entityArrow.posY, entityArrow.posZ);
               Vec3 vec33 = new Vec3(entityArrow.lastTickPosX, entityArrow.lastTickPosY, entityArrow.lastTickPosZ);
               boolean flag = entityArrow.ticksExisted == 0;
               double amount;
               double amount2;
               double amount3;
               if (flag) {
                  double amount4 = entityArrow.motionX * entityArrow.motionX + entityArrow.motionY * entityArrow.motionY + entityArrow.motionZ * entityArrow.motionZ;
                  if (amount4 > 0.04) {
                     amount = entityArrow.motionX;
                     amount2 = entityArrow.motionY;
                     amount3 = entityArrow.motionZ;
                  } else {
                     double amount5 = 3.0 * this.drawPower(vec32, entityPlayerSP);
                     double amount6 = Math.toRadians(entityArrow.rotationYaw);
                     double amount7 = Math.toRadians(entityArrow.rotationPitch);
                     amount = Math.sin(amount6) * Math.cos(amount7) * amount5;
                     amount2 = Math.sin(amount7) * amount5;
                     amount3 = Math.cos(amount6) * Math.cos(amount7) * amount5;
                  }

                  vec33 = vec32;
               } else {
                  amount = (vec32.xCoord - vec33.xCoord) * 0.99;
                  amount2 = (vec32.yCoord - vec33.yCoord) * 0.99 - 0.05;
                  amount3 = (vec32.zCoord - vec33.zCoord) * 0.99;
                  if (amount * amount + amount3 * amount3 < 1.0E-4 && Math.abs(vec32.yCoord - vec33.yCoord) < 0.001) {
                     continue;
                  }
               }

               AutoDodgeEngine.Trail entityId = this.trails.get(entityArrow.getEntityId());
               if (entityId == null) {
                  entityId = new AutoDodgeEngine.Trail();
                  entityId.arrow = entityArrow;
                  entityId.own = entityArrow.shootingEntity == entityPlayerSP
                     || entityArrow.ticksExisted <= 2
                        && Math.min(vec32.distanceTo(vec3), vec33.distanceTo(vec3)) < 2.5
                        && amount * (vec3.xCoord - vec33.xCoord) + amount3 * (vec3.zCoord - vec33.zCoord) <= 0.5;
                  if (!flag) {
                     entityId.points.add(vec33);
                  }

                  this.trails.put(entityArrow.getEntityId(), entityId);
               }

               entityId.moving = true;
               entityId.points.add(vec32);
               if (!entityId.own && !(amount * (vec3.xCoord - vec32.xCoord) + amount3 * (vec3.zCoord - vec32.zCoord) <= 0.0)) {
                  arrayList.add(this.predict(vec32, amount, amount2, amount3));
               }
            }
         }
      }

      return arrayList;
   }

   private double drawPower(Vec3 vec3, EntityPlayerSP entityPlayerSP) {
      double amount = 4.0;
      int index = 20;

      for (EntityPlayer entityPlayer : this.mc.theWorld.playerEntities) {
         if (entityPlayer != entityPlayerSP) {
            double amount2 = new Vec3(entityPlayer.posX, entityPlayer.posY, entityPlayer.posZ).distanceTo(vec3);
            Integer entityId = this.drawTicks.get(entityPlayer.getEntityId());
            if (!(amount2 >= amount) && entityId != null) {
               amount = amount2;
               index = entityId;
            }
         }
      }

      double amount3 = index / 20.0;
      return Math.max(0.3, Math.min(1.0, (amount3 * amount3 + amount3 * 2.0) / 3.0));
   }

   private Vec3[] predict(Vec3 vec3, double amount, double amount2, double amount3) {
      ArrayList arrayList = new ArrayList();
      arrayList.add(vec3);
      double xCoord2 = vec3.xCoord;
      double yCoord2 = vec3.yCoord;
      double zCoord2 = vec3.zCoord;

      for (int i = 0; i < 40; i++) {
         boolean flag = false;

         for (int j = 1; j <= 4 && !flag; j++) {
            flag = this.solid(xCoord2 + amount * j / 4.0, yCoord2 + amount2 * j / 4.0, zCoord2 + amount3 * j / 4.0);
         }

         xCoord2 += amount;
         yCoord2 += amount2;
         zCoord2 += amount3;
         arrayList.add(new Vec3(xCoord2, yCoord2, zCoord2));
         if (flag) {
            break;
         }

         amount *= 0.99;
         amount2 = amount2 * 0.99 - 0.05;
         amount3 *= 0.99;
      }

      return (Vec3[])arrayList.toArray(new Vec3[0]);
   }

   private int hitTick(
      EntityPlayerSP entityPlayerSP, List<Vec3[]> list, float value, float value2, float value3, boolean flag, double amount, int[] indexs, int index
   ) {
      double amount2 = 0.6 + amount;
      double posX2 = entityPlayerSP.posX;
      double posY2 = entityPlayerSP.posY;
      double posZ2 = entityPlayerSP.posZ;
      double motionX2 = entityPlayerSP.motionX;
      double motionY2 = entityPlayerSP.motionY;
      double motionZ2 = entityPlayerSP.motionZ;
      boolean onGround2 = entityPlayerSP.onGround;
      double attributeValue = entityPlayerSP.getEntityAttribute(SharedMonsterAttributes.movementSpeed).getAttributeValue();
      boolean flag2 = entityPlayerSP.isSprinting();
      if (flag2 && value < 0.8F) {
         attributeValue /= 1.3;
         flag2 = false;
      }

      if (flag && !flag2) {
         attributeValue *= 1.3;
         flag2 = true;
      }

      boolean flag3 = entityPlayerSP.isUsingItem();
      double amount3 = entityPlayerSP.isSneaking() ? 0.3 : 1.0;
      double amount4 = Math.sin(Math.toRadians(value3));
      double amount5 = Math.cos(Math.toRadians(value3));
      boolean flag4 = value != 0.0F || value2 != 0.0F;
      boolean flag5 = this.hasGround(posX2, posY2, posZ2);
      int index2 = 0;

      for (Vec3[] vec3s : list) {
         index2 = Math.max(index2, vec3s.length - 1 - indexs[0]);
      }

      for (int i = 0; i < index2; i++) {
         if (flag && i == 0) {
            motionY2 = 0.42;
            motionX2 -= amount4 * 0.2;
            motionZ2 += amount5 * 0.2;
         }

         double amount6 = flag3 && i < index ? amount3 * 0.2 : amount3;
         double amount7 = value * 0.98 * amount6;
         double amount8 = value2 * 0.98 * amount6;
         double amount9 = Math.sqrt(amount7 * amount7 + amount8 * amount8);
         if (amount9 > 1.0) {
            amount7 /= amount9;
            amount8 /= amount9;
         }

         double amount10 = onGround2 ? attributeValue : (flag2 ? 0.026 : 0.02);
         motionX2 += (amount8 * amount5 - amount7 * amount4) * amount10;
         motionZ2 += (amount7 * amount5 + amount8 * amount4) * amount10;
         double amount11 = onGround2 ? 0.546 : 0.91;
         if (this.solid(posX2 + motionX2 + Math.signum(motionX2) * 0.3, posY2 + 0.6, posZ2)
            || this.solid(posX2 + motionX2 + Math.signum(motionX2) * 0.3, posY2 + 1.6, posZ2)) {
            motionX2 = 0.0;
         }

         if (this.solid(posX2, posY2 + 0.6, posZ2 + motionZ2 + Math.signum(motionZ2) * 0.3)
            || this.solid(posX2, posY2 + 1.6, posZ2 + motionZ2 + Math.signum(motionZ2) * 0.3)) {
            motionZ2 = 0.0;
         }

         posX2 += motionX2;
         posZ2 += motionZ2;
         if (!onGround2 || flag && i == 0) {
            onGround2 = false;
            posY2 += motionY2;
            if (motionY2 < 0.0 && this.solid(posX2, posY2 - 0.01, posZ2)) {
               posY2 = Math.floor(posY2 - 0.01) + 1.0;
               motionY2 = 0.0;
               onGround2 = true;
            } else {
               motionY2 = (motionY2 - 0.08) * 0.98;
            }
         }

         motionX2 *= amount11;
         motionZ2 *= amount11;
         if (flag4 && flag5 && !this.hasGround(posX2, posY2, posZ2)) {
            return -3;
         }

         for (Vec3[] vec3s2 : list) {
            for (int j = i + indexs[0]; j <= i + indexs[1] && j + 1 < vec3s2.length; j++) {
               if (crosses(vec3s2[j], vec3s2[j + 1], posX2, posY2, posZ2, amount2)) {
                  return i;
               }
            }
         }
      }

      return -1;
   }

   private boolean hasGround(double amount, double amount2, double amount3) {
      for (int i = 0; i <= 4; i++) {
         for (int j = 0; j < 4; j++) {
            if (this.solid(amount + (j % 2 == 0 ? -0.3 : 0.3), amount2 - 0.1 - i, amount3 + (j < 2 ? -0.3 : 0.3))) {
               return true;
            }
         }
      }

      return false;
   }

   private boolean solid(double amount, double amount2, double amount3) {
      int index = MathHelper.floor_double(amount);
      int index2 = MathHelper.floor_double(amount2);
      int index3 = MathHelper.floor_double(amount3);
      long time = (index & 67108863L) << 38 | (index3 & 67108863L) << 12 | index2 & 4095L;
      Double double2 = this.blocks.get(time);
      if (double2 == null) {
         BlockPos blockPos = new BlockPos(index, index2, index3);
         if (!this.mc.theWorld.isBlockLoaded(blockPos)) {
            double2 = 0.0;
         } else {
            IBlockState blockState = this.mc.theWorld.getBlockState(blockPos);
            Block block = blockState.getBlock();
            AxisAlignedBB axisAlignedBB = block == null ? null : block.getCollisionBoundingBox(this.mc.theWorld, blockPos, blockState);
            double2 = axisAlignedBB == null ? 0.0 : axisAlignedBB.maxY - index2;
         }

         this.blocks.put(time, double2);
      }

      return amount2 - index2 < double2;
   }

   private void drawZones(EntityPlayerSP entityPlayerSP, double amount, double amount2, double amount3, float value, float value2, double amount4, boolean flag) {
      Vec3 vec3 = lerp(
         entityPlayerSP.lastTickPosX,
         entityPlayerSP.lastTickPosY,
         entityPlayerSP.lastTickPosZ,
         entityPlayerSP.posX,
         entityPlayerSP.posY,
         entityPlayerSP.posZ,
         value
      );
      HashSet hashSet = new HashSet();

      for (EntityPlayer entityPlayer : this.mc.theWorld.playerEntities) {
         if (entityPlayer != entityPlayerSP && !entityPlayer.isDead) {
            ItemStack heldItem = entityPlayer.getHeldItem();
            boolean flag2 = heldItem != null
               && heldItem.getItem() instanceof ItemBow
               && entityPlayer.isUsingItem()
               && !AntiBot.isBot(entityPlayer)
               && !Utils.isFriended(entityPlayer)
               && (!flag || !Utils.isTeammate(entityPlayer));
            float entityId = this.zoneAlpha.getOrDefault(entityPlayer.getEntityId(), 0.0F);
            float value3 = flag2 ? 1.0F : 0.0F;
            entityId = value3 + (entityId - value3) * value2;
            hashSet.add(entityPlayer.getEntityId());
            this.zoneAlpha.put(entityPlayer.getEntityId(), entityId);
            if (!(entityId < 0.01F)) {
               Vec3 vec32 = lerp(entityPlayer.lastTickPosX, entityPlayer.lastTickPosY, entityPlayer.lastTickPosZ, entityPlayer.posX, entityPlayer.posY, entityPlayer.posZ, value);
               double amount5 = Math.max(amount4, Math.hypot(vec3.xCoord - vec32.xCoord, vec3.zCoord - vec32.zCoord));
               double amount6 = Math.toDegrees(Math.atan2(vec3.zCoord - vec32.zCoord, vec3.xCoord - vec32.xCoord));
               this.drawZone(vec32.xCoord - amount, this.floorY + 0.02 - amount2, vec32.zCoord - amount3, amount5, Math.round(amount6 / 5.0) * 5.0, entityId);
            }
         }
      }

      this.zoneAlpha.keySet().retainAll(hashSet);
   }

   private void drawZone(double amount, double amount2, double amount3, double amount4, double amount5, float value) {
      double amount6 = Math.max(0.0, amount4 - 4.5);
      double amount7 = (amount4 - amount6) / 48.0;
      double[] amounts = new double[10];
      double[] amounts2 = new double[10];

      for (int i = 0; i < 10; i++) {
         double amount8 = Math.toRadians(amount5 - 22.5 + i * 5.0);
         amounts[i] = Math.cos(amount8);
         amounts2[i] = Math.sin(amount8);
      }

      Tessellator tessellator = Tessellator.getInstance();
      WorldRenderer worldRenderer = tessellator.getWorldRenderer();
      worldRenderer.begin(7, DefaultVertexFormats.POSITION_COLOR);

      for (int j = 0; j < 48; j++) {
         double amount9 = amount6 + j * amount7;
         double amount10 = amount9 + amount7;
         float value2 = 0.8F * value * (j + 0.5F) / 48.0F;

         for (int k = 0; k < 9; k++) {
            worldRenderer.pos(amount + amounts[k] * amount9, amount2, amount3 + amounts2[k] * amount9).color(0.37254903F, 1.0F, 0.6666667F, value2).endVertex();
            worldRenderer.pos(amount + amounts[k] * amount10, amount2, amount3 + amounts2[k] * amount10).color(0.37254903F, 1.0F, 0.6666667F, value2).endVertex();
            worldRenderer.pos(amount + amounts[k + 1] * amount10, amount2, amount3 + amounts2[k + 1] * amount10).color(0.37254903F, 1.0F, 0.6666667F, value2).endVertex();
            worldRenderer.pos(amount + amounts[k + 1] * amount9, amount2, amount3 + amounts2[k + 1] * amount9).color(0.37254903F, 1.0F, 0.6666667F, value2).endVertex();
         }
      }

      tessellator.draw();
   }

   private void drawTrails(double amount, double amount2, double amount3, float value, float value2) {
      Iterator iterator2 = this.trails.values().iterator();

      while (iterator2.hasNext()) {
         AutoDodgeEngine.Trail trail = (AutoDodgeEngine.Trail)iterator2.next();
         if (!trail.moving) {
            trail.alpha = trail.alpha * (float)Math.sqrt(value2);
         }

         if (trail.alpha < 0.02F || trail.arrow == null) {
            iterator2.remove();
         } else if (!trail.own) {
            Vec3 vec3 = new Vec3(trail.arrow.posX, trail.arrow.posY, trail.arrow.posZ);
            Vec3 vec32 = trail.moving && trail.arrow.ticksExisted > 0
               ? lerp(trail.arrow.lastTickPosX, trail.arrow.lastTickPosY, trail.arrow.lastTickPosZ, trail.arrow.posX, trail.arrow.posY, trail.arrow.posZ, value)
               : vec3;
            GL11.glEnable(2848);
            GL11.glLineWidth(1.5F);
            Tessellator tessellator = Tessellator.getInstance();
            WorldRenderer worldRenderer = tessellator.getWorldRenderer();
            float value3 = 0.8F * trail.alpha;
            worldRenderer.begin(3, DefaultVertexFormats.POSITION_COLOR);

            for (Vec3 vec33 : trail.points) {
               worldRenderer.pos(vec33.xCoord - amount, vec33.yCoord - amount2, vec33.zCoord - amount3).color(1.0F, 0.92F, 0.86F, value3).endVertex();
            }

            worldRenderer.pos(vec32.xCoord - amount, vec32.yCoord - amount2, vec32.zCoord - amount3).color(1.0F, 0.92F, 0.86F, value3).endVertex();
            tessellator.draw();
            GL11.glDisable(2848);
            if (trail.moving) {
               drawBox(vec32.xCoord - amount, vec32.yCoord - amount2, vec32.zCoord - amount3, 0.25, 0.45F);
               drawBox(vec32.xCoord - amount, vec32.yCoord - amount2, vec32.zCoord - amount3, 0.35, 0.15F);
            }
         }
      }
   }

   private static void drawBox(double amount, double amount2, double amount3, double amount4, float value) {
      Tessellator tessellator = Tessellator.getInstance();
      WorldRenderer worldRenderer = tessellator.getWorldRenderer();
      worldRenderer.begin(7, DefaultVertexFormats.POSITION_COLOR);

      for (int i = 0; i < 3; i++) {
         for (byte byteValue = -1; byteValue <= 1; byteValue += 2) {
            for (int j = 0; j < 4; j++) {
               double amount5 = j != 0 && j != 3 ? amount4 : -amount4;
               double amount6 = j < 2 ? -amount4 : amount4;
               double amount7 = amount + (i == 0 ? byteValue * amount4 : amount5);
               double amount8 = amount2 + (i == 1 ? byteValue * amount4 : (i == 0 ? amount5 : amount6));
               double amount9 = amount3 + (i == 2 ? byteValue * amount4 : amount6);
               worldRenderer.pos(amount7, amount8, amount9).color(1.0F, 0.92F, 0.88F, value).endVertex();
            }
         }
      }

      tessellator.draw();
   }

   private static Vec3 lerp(double amount, double amount2, double amount3, double amount4, double amount5, double amount6, float value) {
      return new Vec3(amount + (amount4 - amount) * value, amount2 + (amount5 - amount2) * value, amount3 + (amount6 - amount3) * value);
   }

   private static boolean isBindDown(KeyBinding keyBinding) {
      if (keyBinding == null) {
         return false;
      }

      int keyCode = keyBinding.getKeyCode();
      return keyCode < 0 ? Mouse.isButtonDown(keyCode + 100) : keyCode > 0 && keyCode < 256 && Keyboard.isKeyDown(keyCode);
   }

   static boolean crosses(Vec3 vec3, Vec3 vec32, double amount, double amount2, double amount3, double amount4) {
      double[] amounts = new double[]{vec3.xCoord, vec3.yCoord, vec3.zCoord};
      double[] amounts2 = new double[]{vec32.xCoord, vec32.yCoord, vec32.zCoord};
      double[] amounts3 = new double[]{amount - amount4, amount2 - 0.3, amount3 - amount4};
      double[] amounts4 = new double[]{amount + amount4, amount2 + 1.8 + 0.3, amount3 + amount4};
      double amount5 = 0.0;
      double amount6 = 1.0;

      for (int i = 0; i < 3; i++) {
         double amount7 = amounts2[i] - amounts[i];
         if (Math.abs(amount7) < 1.0E-9) {
            if (amounts[i] < amounts3[i] || amounts[i] > amounts4[i]) {
               return false;
            }
         } else {
            double amount8 = (amounts3[i] - amounts[i]) / amount7;
            double amount9 = (amounts4[i] - amounts[i]) / amount7;
            amount5 = Math.max(amount5, Math.min(amount8, amount9));
            amount6 = Math.min(amount6, Math.max(amount8, amount9));
            if (amount5 > amount6) {
               return false;
            }
         }
      }

      return true;
   }

   static float[] keysFor(double amount, double amount2, float value) {
      double amount3 = Math.sin(Math.toRadians(value));
      double amount4 = Math.cos(Math.toRadians(value));
      float[] values = new float[]{0.0F, 0.0F};
      double amount5 = -2.0;

      for (int i = -1; i <= 1; i++) {
         for (int j = -1; j <= 1; j++) {
            if (i != 0 || j != 0) {
               double amount6 = ((j * amount4 - i * amount3) * amount + (i * amount4 + j * amount3) * amount2) / Math.sqrt(i * i + j * j);
               if (amount6 > amount5 + 1.0E-6) {
                  amount5 = amount6;
                  values = new float[]{i, j};
               }
            }
         }
      }

      return values;
   }

   static float yawOf(double amount, double amount2) {
      return (float)Math.toDegrees(Math.atan2(-amount, amount2));
   }

   private static final class Trail {
      final List<Vec3> points = new ArrayList<>();
      boolean own;
      boolean moving;
      float alpha = 1.0F;
      EntityArrow arrow;

      Trail() {
      }
   }
}
