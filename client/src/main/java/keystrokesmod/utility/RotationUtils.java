package keystrokesmod.utility;

import com.google.common.base.Predicates;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.module.impl.client.Settings;
import net.minecraft.block.Block;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EntitySelectors;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;

public class RotationUtils implements IMinecraftInstance {
   public static float renderPitch;
   public static float prevRenderPitch;
   public static float renderYaw;
   public static float prevRenderYaw;
   public static float[] serverRotations = new float[]{0.0F, 0.0F};
   public static Float[] fakeRotations;
   public static boolean setFakeRotations;
   private static final double BACKUP_FACE_INSET = 0.05;
   private static final int BACKUP_TARGET_TOTAL = 30;
   private static final float FAR_THRESHOLD = 180.0F;

   public static void setFakeRotations(float yaw, float pitch) {
      fakeRotations = new Float[]{yaw, pitch};
      setFakeRotations = true;
   }

   public static void setRenderYaw(float yaw) {
      mc.thePlayer.rotationYawHead = yaw;
      if (Settings.rotateBody.isToggled() && Settings.fullBody.isToggled()) {
         mc.thePlayer.prevRenderYawOffset = prevRenderYaw;
         mc.thePlayer.renderYawOffset = yaw;
      }
   }

   public static float[] getRotations(BlockPos blockPos, float n, float n2) {
      float[] array = getRotations(blockPos);
      return fixRotation(array[0], array[1], n, n2);
   }

   public static float[] getRotationsToBlock(BlockPos blockPos, EnumFacing facing, float yaw, float pitch) {
      float[] array = getRotationsToBlock(blockPos, facing);
      return fixRotation(array[0], array[1], yaw, pitch);
   }

   public static float[] getRotations(BlockPos blockPos) {
      double x = blockPos.getX() + 0.45 - mc.thePlayer.posX;
      double y = blockPos.getY() + 0.45 - (mc.thePlayer.posY + mc.thePlayer.getEyeHeight());
      double z = blockPos.getZ() + 0.45 - mc.thePlayer.posZ;
      float angleToBlock = (float)(Math.atan2(z, x) * (180.0 / Math.PI)) - 90.0F;
      float deltaYaw = MathHelper.wrapAngleTo180_float(angleToBlock - mc.thePlayer.rotationYaw);
      float yaw = mc.thePlayer.rotationYaw + deltaYaw;
      double distance = MathHelper.sqrt_double(x * x + z * z);
      float angleToBlockPitch = (float)(-(Math.atan2(y, distance) * (180.0 / Math.PI)));
      float deltaPitch = MathHelper.wrapAngleTo180_float(angleToBlockPitch - mc.thePlayer.rotationPitch);
      float pitch = mc.thePlayer.rotationPitch + deltaPitch;
      pitch = clampPitch(pitch);
      return new float[]{yaw, pitch};
   }

   public static float[] getRotations(double posX, double posY, double posZ) {
      double x = posX + 1.0 - mc.thePlayer.posX;
      double y = posY + 1.0 - (mc.thePlayer.posY + mc.thePlayer.getEyeHeight());
      double z = posZ + 1.0 - mc.thePlayer.posZ;
      float angleToBlock = (float)(Math.atan2(z, x) * (180.0 / Math.PI)) - 90.0F;
      float deltaYaw = MathHelper.wrapAngleTo180_float(angleToBlock - mc.thePlayer.rotationYaw);
      float yaw = mc.thePlayer.rotationYaw + deltaYaw;
      double distance = MathHelper.sqrt_double(x * x + z * z);
      float angleToBlockPitch = (float)(-(Math.atan2(y, distance) * (180.0 / Math.PI)));
      float deltaPitch = MathHelper.wrapAngleTo180_float(angleToBlockPitch - mc.thePlayer.rotationPitch);
      float pitch = mc.thePlayer.rotationPitch + deltaPitch;
      pitch = clampPitch(pitch);
      return new float[]{yaw, pitch};
   }

   public static float[] getRotations(Vec3 vec3) {
      double x = vec3.xCoord + 1.0 - mc.thePlayer.posX;
      double y = vec3.yCoord + 1.0 - (mc.thePlayer.posY + mc.thePlayer.getEyeHeight());
      double z = vec3.zCoord + 1.0 - mc.thePlayer.posZ;
      float angleToBlock = (float)(Math.atan2(z, x) * (180.0 / Math.PI)) - 90.0F;
      float deltaYaw = MathHelper.wrapAngleTo180_float(angleToBlock - mc.thePlayer.rotationYaw);
      float yaw = mc.thePlayer.rotationYaw + deltaYaw;
      double distance = MathHelper.sqrt_double(x * x + z * z);
      float angleToBlockPitch = (float)(-(Math.atan2(y, distance) * (180.0 / Math.PI)));
      float deltaPitch = MathHelper.wrapAngleTo180_float(angleToBlockPitch - mc.thePlayer.rotationPitch);
      float pitch = mc.thePlayer.rotationPitch + deltaPitch;
      pitch = clampPitch(pitch);
      return new float[]{yaw, pitch};
   }

   public static float[] getRotations(Entity entity, float yaw, float pitch) {
      float[] array = getRotations(entity);
      return array == null ? null : fixRotation(array[0], array[1], yaw, pitch);
   }

   public static float[] getRotationsToBlock(BlockPos pos, EnumFacing facing) {
      double diffX = pos.getX() + 0.45 - mc.thePlayer.posX;
      double diffY = pos.getY() + 0.45 - (mc.thePlayer.posY + mc.thePlayer.getEyeHeight());
      double diffZ = pos.getZ() + 0.45 - mc.thePlayer.posZ;
      if (facing != null) {
         diffX += facing.getDirectionVec().getX() * 0.5;
         diffY += facing.getDirectionVec().getY() * 0.5;
         diffZ += facing.getDirectionVec().getZ() * 0.5;
      }

      double dist = MathHelper.sqrt_double(diffX * diffX + diffZ * diffZ);
      float yaw = (float)(Math.atan2(diffZ, diffX) * (float) (180.0 / Math.PI)) - 90.0F;
      float pitch = (float)(-(Math.atan2(diffY, dist) * (float) (180.0 / Math.PI)));
      return new float[]{
         mc.thePlayer.rotationYaw + MathHelper.wrapAngleTo180_float(yaw - mc.thePlayer.rotationYaw),
         clampPitch(mc.thePlayer.rotationPitch + MathHelper.wrapAngleTo180_float(pitch - mc.thePlayer.rotationPitch))
      };
   }

   public static double distanceFromYaw(Entity entity, boolean b) {
      return Math.abs(
         MathHelper.wrapAngleTo180_double(i(entity.posX, entity.posZ) - (b && PreMotionEvent.setRenderYaw() ? renderYaw : mc.thePlayer.rotationYaw))
      );
   }

   public static float i(double n, double n2) {
      return (float)(Math.atan2(n - mc.thePlayer.posX, n2 - mc.thePlayer.posZ) * (float) (180.0 / Math.PI) * -1.0);
   }

   public static boolean isPossibleToHit(Entity target, double reach, float[] rotations) {
      Vec3 eyePosition = mc.thePlayer.getPositionEyes(1.0F);
      float yaw = rotations[0];
      float pitch = rotations[1];
      float radianYaw = -yaw * (float) (Math.PI / 180.0) - (float) Math.PI;
      float radianPitch = -pitch * (float) (Math.PI / 180.0);
      float cosYaw = MathHelper.cos(radianYaw);
      float sinYaw = MathHelper.sin(radianYaw);
      float cosPitch = -MathHelper.cos(radianPitch);
      float sinPitch = MathHelper.sin(radianPitch);
      Vec3 lookVector = new Vec3(sinYaw * cosPitch, sinPitch, cosYaw * cosPitch);
      double lookVecX = lookVector.xCoord * reach;
      double lookVecY = lookVector.yCoord * reach;
      double lookVecZ = lookVector.zCoord * reach;
      Vec3 endPosition = eyePosition.addVector(lookVecX, lookVecY, lookVecZ);
      Entity renderViewEntity = mc.getRenderViewEntity();
      AxisAlignedBB expandedBox = renderViewEntity.getEntityBoundingBox().addCoord(lookVecX, lookVecY, lookVecZ).expand(1.0, 1.0, 1.0);

      for (Entity entity : mc.theWorld.getEntitiesWithinAABBExcludingEntity(renderViewEntity, expandedBox)) {
         if (entity == target && entity.canBeCollidedWith()) {
            float borderSize = entity.getCollisionBorderSize();
            AxisAlignedBB entityBox = entity.getEntityBoundingBox().expand(borderSize, borderSize, borderSize);
            MovingObjectPosition intercept = entityBox.calculateIntercept(eyePosition, endPosition);
            return intercept != null;
         }
      }

      return false;
   }

   public static boolean inRange(BlockPos blockPos, double n) {
      float[] array = getRotations(blockPos);
      Vec3 getPositionEyes = mc.thePlayer.getPositionEyes(1.0F);
      float n2 = -array[0] * (float) (Math.PI / 180.0);
      float n3 = -array[1] * (float) (Math.PI / 180.0);
      float cos = MathHelper.cos(n2 - (float) Math.PI);
      float sin = MathHelper.sin(n2 - (float) Math.PI);
      float n4 = -MathHelper.cos(n3);
      Vec3 vec3 = new Vec3(sin * n4, MathHelper.sin(n3), cos * n4);
      Block block = BlockUtils.getBlock(blockPos);
      IBlockState blockState = BlockUtils.getBlockState(blockPos);
      if (block != null && blockState != null) {
         AxisAlignedBB boundingBox = block.getCollisionBoundingBox(mc.theWorld, blockPos, blockState);
         if (boundingBox != null) {
            Vec3 targetVec = getPositionEyes.addVector(vec3.xCoord * n, vec3.yCoord * n, vec3.zCoord * n);
            MovingObjectPosition intercept = boundingBox.calculateIntercept(getPositionEyes, targetVec);
            if (intercept != null) {
               return true;
            }
         }
      }

      return false;
   }

   public static float[] getRotations(Entity entity) {
      return getRotations(entity, RotationUtils.PLAYER_OFFSETS.NONE);
   }

   public static float[] getRotations(Entity entity, RotationUtils.PLAYER_OFFSETS playerOffset) {
      if (entity == null) {
         return null;
      }

      double deltaX = entity.posX - mc.thePlayer.posX;
      double deltaZ = entity.posZ - mc.thePlayer.posZ;
      double deltaY;
      if (entity instanceof EntityLivingBase entityLivingBase) {
         deltaY = entityLivingBase.posY + playerOffset.getHeightOffset(entityLivingBase) * 0.9 - (mc.thePlayer.posY + mc.thePlayer.getEyeHeight());
      } else {
         deltaY = (entity.getEntityBoundingBox().minY + entity.getEntityBoundingBox().maxY) / 2.0 - (mc.thePlayer.posY + mc.thePlayer.getEyeHeight());
      }

      return new float[]{
         mc.thePlayer.rotationYaw
            + MathHelper.wrapAngleTo180_float((float)(Math.atan2(deltaZ, deltaX) * (float) (180.0 / Math.PI)) - 90.0F - mc.thePlayer.rotationYaw),
         clampPitch(
            mc.thePlayer.rotationPitch
               + MathHelper.wrapAngleTo180_float(
                  (float)(-(Math.atan2(deltaY, MathHelper.sqrt_double(deltaX * deltaX + deltaZ * deltaZ)) * (float) (180.0 / Math.PI)))
                     - mc.thePlayer.rotationPitch
               )
               + 3.0F
         )
      };
   }

   public static float[] getRotationsToPoint(double x, double y, double z) {
      return getRotationsToPoint(x, y, z, mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch);
   }

   public static float[] getRotationsToPoint(double x, double y, double z, float baseYaw, float basePitch) {
      return getRotationsToPoint(x, y, z, baseYaw, basePitch, 3.0F);
   }

   public static float[] getRotationsToPoint(double x, double y, double z, float baseYaw, float basePitch, float pitchOffset) {
      double deltaX = x - mc.thePlayer.posX;
      double deltaZ = z - mc.thePlayer.posZ;
      double deltaY = y - (mc.thePlayer.posY + mc.thePlayer.getEyeHeight());
      double horizDistSq = deltaX * deltaX + deltaZ * deltaZ;
      float yaw;
      float targetPitch;
      if (horizDistSq < 1.0E-12) {
         yaw = baseYaw;
         targetPitch = (float)(-(Math.atan2(deltaY, 0.0) * (float) (180.0 / Math.PI)));
      } else {
         float targetYaw = (float)(Math.atan2(deltaZ, deltaX) * (float) (180.0 / Math.PI)) - 90.0F;
         yaw = baseYaw + MathHelper.wrapAngleTo180_float(targetYaw - baseYaw);
         double horizDist = MathHelper.sqrt_double(horizDistSq);
         targetPitch = (float)(-(Math.atan2(deltaY, horizDist) * (float) (180.0 / Math.PI)));
      }

      float pitch = basePitch + MathHelper.wrapAngleTo180_float(targetPitch - basePitch) + pitchOffset;
      return new float[]{yaw, clampPitch(pitch)};
   }

   public static float[] getRotations(Entity entity, double horizontalMultipoint, double verticalMultipoint, float baseYaw, float basePitch) {
      return getRotations(entity, horizontalMultipoint, verticalMultipoint, baseYaw, basePitch, 3.0F);
   }

   public static float[] getRotations(Entity entity, double horizontalMultipoint, double verticalMultipoint, float baseYaw, float basePitch, float pitchOffset) {
      Vec3 aimPoint = getAimPoint(entity, horizontalMultipoint, verticalMultipoint);
      return aimPoint == null ? null : getRotationsToPoint(aimPoint.xCoord, aimPoint.yCoord, aimPoint.zCoord, baseYaw, basePitch, pitchOffset);
   }

   public static Vec3 getAimPoint(Entity entity, double horizontalMultipoint, double verticalMultipoint) {
      if (entity != null && mc.thePlayer != null) {
         float borderSize = entity.getCollisionBorderSize();
         AxisAlignedBB bb = entity.getEntityBoundingBox().expand(borderSize, borderSize, borderSize);
         double centerX = (bb.minX + bb.maxX) / 2.0;
         double centerY;
         if (entity instanceof EntityLivingBase) {
            centerY = entity.posY + ((EntityLivingBase)entity).getEyeHeight();
         } else {
            centerY = (bb.minY + bb.maxY) / 2.0;
         }

         double centerZ = (bb.minZ + bb.maxZ) / 2.0;
         Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
         if (bb.isVecInside(eye)) {
            return new Vec3(centerX, eye.yCoord, centerZ);
         }

         Vec3 cl = closestPointOnAabb(bb, eye);
         double tH = Math.max(0.0, Math.min(1.0, horizontalMultipoint / 100.0));
         double tV = Math.max(0.0, Math.min(1.0, verticalMultipoint / 100.0));
         double targetX = centerX + (cl.xCoord - centerX) * tH;
         double targetY = centerY + (cl.yCoord - centerY) * tV;
         double targetZ = centerZ + (cl.zCoord - centerZ) * tH;
         return new Vec3(targetX, targetY, targetZ);
      } else {
         return null;
      }
   }

   public static Vec3 closestPointOnAabb(AxisAlignedBB box, Vec3 point) {
      double x = Math.max(box.minX, Math.min(box.maxX, point.xCoord));
      double y = Math.max(box.minY, Math.min(box.maxY, point.yCoord));
      double z = Math.max(box.minZ, Math.min(box.maxZ, point.zCoord));
      return new Vec3(x, y, z);
   }

   public static List<Vec3> buildBackupPoints(Entity entity, Vec3 eye) {
      if (entity != null && mc.thePlayer != null) {
         float borderSize = entity.getCollisionBorderSize();
         AxisAlignedBB bb = entity.getEntityBoundingBox().expand(borderSize, borderSize, borderSize);
         double sizeX = bb.maxX - bb.minX;
         double sizeY = bb.maxY - bb.minY;
         double sizeZ = bb.maxZ - bb.minZ;
         boolean xPos = eye.xCoord > bb.maxX;
         boolean xNeg = eye.xCoord < bb.minX;
         boolean yPos = eye.yCoord > bb.maxY;
         boolean yNeg = eye.yCoord < bb.minY;
         boolean zPos = eye.zCoord > bb.maxZ;
         boolean zNeg = eye.zCoord < bb.minZ;
         int visibleFaceCount = (!xPos && !xNeg ? 0 : 1) + (!yPos && !yNeg ? 0 : 1) + (!zPos && !zNeg ? 0 : 1);
         if (visibleFaceCount == 0) {
            return new ArrayList<>();
         }

         int pointsPerFace = 30 / visibleFaceCount;
         List<Vec3> points = new ArrayList<>(36);
         if (xPos || xNeg) {
            double fixedX = xPos ? bb.maxX - 0.05 : bb.minX + 0.05;
            addFaceGrid(points, 0, fixedX, bb.minY + 0.05, bb.maxY - 0.05, bb.minZ + 0.05, bb.maxZ - 0.05, pointsPerFace, sizeY, sizeZ);
         }

         if (yPos || yNeg) {
            double fixedY = yPos ? bb.maxY - 0.05 : bb.minY + 0.05;
            addFaceGrid(points, 1, fixedY, bb.minX + 0.05, bb.maxX - 0.05, bb.minZ + 0.05, bb.maxZ - 0.05, pointsPerFace, sizeX, sizeZ);
         }

         if (zPos || zNeg) {
            double fixedZ = zPos ? bb.maxZ - 0.05 : bb.minZ + 0.05;
            addFaceGrid(points, 2, fixedZ, bb.minX + 0.05, bb.maxX - 0.05, bb.minY + 0.05, bb.maxY - 0.05, pointsPerFace, sizeX, sizeY);
         }

         return points;
      } else {
         return new ArrayList<>();
      }
   }

   private static void addFaceGrid(
      List<Vec3> out, int fixedAxis, double fixedVal, double uMin, double uMax, double vMin, double vMax, int targetPoints, double dimU, double dimV
   ) {
      if (!(dimU < 1.0E-4) && !(dimV < 1.0E-4)) {
         double ratio = dimU / dimV;
         int gridU = Math.max(2, (int)Math.round(Math.sqrt(targetPoints * ratio)));
         int gridV = Math.max(2, (int)Math.round(Math.sqrt(targetPoints / ratio)));

         for (int i = 0; i < gridU; i++) {
            double u = uMin + (uMax - uMin) * i / (gridU - 1);

            for (int j = 0; j < gridV; j++) {
               double v = vMin + (vMax - vMin) * j / (gridV - 1);
               switch (fixedAxis) {
                  case 0:
                     out.add(new Vec3(fixedVal, u, v));
                     break;
                  case 1:
                     out.add(new Vec3(u, fixedVal, v));
                     break;
                  case 2:
                     out.add(new Vec3(u, v, fixedVal));
               }
            }
         }
      } else {
         double uMid = (uMin + uMax) / 2.0;
         double vMid = (vMin + vMax) / 2.0;
         switch (fixedAxis) {
            case 0:
               out.add(new Vec3(fixedVal, uMid, vMid));
               break;
            case 1:
               out.add(new Vec3(uMid, fixedVal, vMid));
               break;
            case 2:
               out.add(new Vec3(uMid, vMid, fixedVal));
         }
      }
   }

   public static double distanceSqFromEyeToClosestOnAABB(Entity entity) {
      if (entity != null && mc.thePlayer != null) {
         Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
         float borderSize = entity.getCollisionBorderSize();
         AxisAlignedBB bb = entity.getEntityBoundingBox().expand(borderSize, borderSize, borderSize);
         Vec3 closest = closestPointOnAabb(bb, eye);
         double dx = eye.xCoord - closest.xCoord;
         double dy = eye.yCoord - closest.yCoord;
         double dz = eye.zCoord - closest.zCoord;
         return dx * dx + dy * dy + dz * dz;
      } else {
         return Double.MAX_VALUE;
      }
   }

   public static double distanceFromEyeToClosestOnAABB(Entity entity) {
      double dSq = distanceSqFromEyeToClosestOnAABB(entity);
      return dSq == Double.MAX_VALUE ? Double.MAX_VALUE : Math.sqrt(dSq);
   }

   public static double distanceFromEyeToClosestOnAABB(Entity entity, Vec3 position) {
      double dSq = distanceSqFromEyeToClosestOnAABB(entity, position);
      return dSq == Double.MAX_VALUE ? Double.MAX_VALUE : Math.sqrt(dSq);
   }

   public static double distanceSqFromEyeToClosestOnAABB(Entity entity, Vec3 position) {
      if (entity != null && position != null && mc.thePlayer != null) {
         Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
         float borderSize = entity.getCollisionBorderSize();
         double offsetX = position.xCoord - entity.posX;
         double offsetY = position.yCoord - entity.posY;
         double offsetZ = position.zCoord - entity.posZ;
         AxisAlignedBB bb = entity.getEntityBoundingBox().offset(offsetX, offsetY, offsetZ).expand(borderSize, borderSize, borderSize);
         Vec3 closest = closestPointOnAabb(bb, eye);
         double dx = eye.xCoord - closest.xCoord;
         double dy = eye.yCoord - closest.yCoord;
         double dz = eye.zCoord - closest.zCoord;
         return dx * dx + dy * dy + dz * dz;
      } else {
         return Double.MAX_VALUE;
      }
   }

   public static boolean canAimAtPoint(Vec3 eye, Vec3 point, Entity target, double range) {
      return canAimAtPoint(eye, point, target, range, false, true);
   }

   public static boolean canAimAtPoint(Vec3 eye, Vec3 point, Entity target, double range, boolean allowThroughBlocks, boolean allowThroughEntities) {
      return canAimAtPoint(eye, point, target, range, allowThroughBlocks, allowThroughEntities, false);
   }

   public static boolean canAimAtPoint(
      Vec3 eye, Vec3 point, Entity target, double range, boolean allowThroughBlocks, boolean allowThroughEntities, boolean ignoreOpenFenceGates
   ) {
      if (target == null) {
         return false;
      }

      double dx = point.xCoord - eye.xCoord;
      double dy = point.yCoord - eye.yCoord;
      double dz = point.zCoord - eye.zCoord;
      double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
      if (len < 1.0E-6) {
         return false;
      }

      double scale = range / len;
      Vec3 end = new Vec3(eye.xCoord + dx * scale, eye.yCoord + dy * scale, eye.zCoord + dz * scale);
      float borderSize = target.getCollisionBorderSize();
      AxisAlignedBB aabb = target.getEntityBoundingBox().expand(borderSize, borderSize, borderSize);
      MovingObjectPosition entityHit = aabb.calculateIntercept(eye, end);
      if (entityHit == null) {
         return false;
      }

      double entityDistSq = eye.squareDistanceTo(entityHit.hitVec);
      if (!allowThroughBlocks) {
         MovingObjectPosition blockHit = ignoreOpenFenceGates
            ? rayTraceBlocksIgnoringOpenFenceGates(eye, end, false, false, false)
            : mc.theWorld.rayTraceBlocks(eye, end, false, false, false);
         if (blockHit != null && blockHit.typeOfHit == MovingObjectType.BLOCK) {
            double blockDistSq = eye.squareDistanceTo(blockHit.hitVec);
            if (blockDistSq < entityDistSq) {
               return false;
            }
         }
      }

      return allowThroughEntities || !hasEntityBlockingPath(eye, end, target, entityDistSq);
   }

   public static MovingObjectPosition rayTraceBlocksIgnoringOpenFenceGates(
      Vec3 start, Vec3 end, boolean stopOnLiquid, boolean ignoreBlockWithoutBoundingBox, boolean returnLastUncollidableBlock
   ) {
      if (mc.theWorld != null && start != null && end != null) {
         Vec3 traceStart = start;

         for (int ignoredGates = 0; ignoredGates < 200; ignoredGates++) {
            MovingObjectPosition hit = mc.theWorld.rayTraceBlocks(traceStart, end, stopOnLiquid, ignoreBlockWithoutBoundingBox, returnLastUncollidableBlock);
            if (!isOpenFenceGateHit(hit)) {
               return hit;
            }

            traceStart = movePastBlock(hit.hitVec, end, hit.getBlockPos());
            if (traceStart == null) {
               return null;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private static boolean isOpenFenceGateHit(MovingObjectPosition hit) {
      if (hit != null && hit.typeOfHit == MovingObjectType.BLOCK && hit.getBlockPos() != null) {
         IBlockState state = mc.theWorld.getBlockState(hit.getBlockPos());
         return state.getBlock() instanceof BlockFenceGate && state.getValue(BlockFenceGate.OPEN);
      } else {
         return false;
      }
   }

   private static Vec3 movePastBlock(Vec3 hitVec, Vec3 end, BlockPos blockPos) {
      if (hitVec != null && end != null && blockPos != null) {
         double dx = end.xCoord - hitVec.xCoord;
         double dy = end.yCoord - hitVec.yCoord;
         double dz = end.zCoord - hitVec.zCoord;
         double remainingDistance = Math.sqrt(dx * dx + dy * dy + dz * dz);
         if (remainingDistance < 1.0E-7) {
            return null;
         }

         dx /= remainingDistance;
         dy /= remainingDistance;
         dz /= remainingDistance;
         double distanceToExit = Double.POSITIVE_INFINITY;
         if (dx > 1.0E-7) {
            distanceToExit = Math.min(distanceToExit, (blockPos.getX() + 1.0 - hitVec.xCoord) / dx);
         } else if (dx < -1.0E-7) {
            distanceToExit = Math.min(distanceToExit, (blockPos.getX() - hitVec.xCoord) / dx);
         }

         if (dy > 1.0E-7) {
            distanceToExit = Math.min(distanceToExit, (blockPos.getY() + 1.0 - hitVec.yCoord) / dy);
         } else if (dy < -1.0E-7) {
            distanceToExit = Math.min(distanceToExit, (blockPos.getY() - hitVec.yCoord) / dy);
         }

         if (dz > 1.0E-7) {
            distanceToExit = Math.min(distanceToExit, (blockPos.getZ() + 1.0 - hitVec.zCoord) / dz);
         } else if (dz < -1.0E-7) {
            distanceToExit = Math.min(distanceToExit, (blockPos.getZ() - hitVec.zCoord) / dz);
         }

         double advance = Math.max(0.0, distanceToExit) + 1.0E-5;
         return !Double.isInfinite(distanceToExit) && !Double.isNaN(distanceToExit) && !(advance >= remainingDistance)
            ? hitVec.addVector(dx * advance, dy * advance, dz * advance)
            : null;
      } else {
         return null;
      }
   }

   private static boolean hasEntityBlockingPath(Vec3 eye, Vec3 end, Entity target, double targetDistSq) {
      if (mc.thePlayer != null && mc.theWorld != null) {
         Vec3 delta = end.subtract(eye);
         AxisAlignedBB searchBox = mc.thePlayer.getEntityBoundingBox().addCoord(delta.xCoord, delta.yCoord, delta.zCoord).expand(1.0, 1.0, 1.0);

         for (Entity entity : mc.theWorld
            .getEntitiesInAABBexcluding(mc.thePlayer, searchBox, Predicates.and(EntitySelectors.NOT_SPECTATING, Entity::canBeCollidedWith))) {
            if (entity != null && entity != target && !entity.isDead) {
               float border = entity.getCollisionBorderSize();
               AxisAlignedBB bb = entity.getEntityBoundingBox().expand(border, border, border);
               MovingObjectPosition hit = bb.calculateIntercept(eye, end);
               if (bb.isVecInside(eye)) {
                  return true;
               }

               if (hit != null) {
                  double entityDistSq = eye.squareDistanceTo(hit.hitVec);
                  if (entityDistSq < targetDistSq - 1.0E-7) {
                     return true;
                  }
               }
            }
         }

         return false;
      } else {
         return false;
      }
   }

   public static boolean isPathBlockedByEntity(Vec3 eye, Vec3 hitVec, Entity target) {
      if (eye != null && hitVec != null && target != null) {
         double targetDistSq = eye.squareDistanceTo(hitVec);
         return hasEntityBlockingPath(eye, hitVec, target, targetDistSq);
      } else {
         return false;
      }
   }

   public static boolean isEyeInsideEntityAABB(Entity entity) {
      if (entity != null && mc.thePlayer != null) {
         Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
         float borderSize = entity.getCollisionBorderSize();
         AxisAlignedBB bb = entity.getEntityBoundingBox().expand(borderSize, borderSize, borderSize);
         return bb.isVecInside(eye);
      } else {
         return false;
      }
   }

   private static boolean mainRayHitsTargetAABB(Vec3 eye, Vec3 point, Entity target, double range) {
      double dx = point.xCoord - eye.xCoord;
      double dy = point.yCoord - eye.yCoord;
      double dz = point.zCoord - eye.zCoord;
      double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
      if (len < 1.0E-6) {
         return false;
      }

      double scale = range / len;
      Vec3 end = new Vec3(eye.xCoord + dx * scale, eye.yCoord + dy * scale, eye.zCoord + dz * scale);
      float borderSize = target.getCollisionBorderSize();
      AxisAlignedBB aabb = target.getEntityBoundingBox().expand(borderSize, borderSize, borderSize);
      return aabb.calculateIntercept(eye, end) != null;
   }

   public static boolean hasValidAimPoint(Entity entity, double hMult, double vMult, double range) {
      return hasValidAimPoint(entity, hMult, vMult, range, false, true);
   }

   public static boolean hasValidAimPoint(Entity entity, double hMult, double vMult, double range, boolean allowThroughBlocks, boolean allowThroughEntities) {
      return hasValidAimPoint(entity, hMult, vMult, range, allowThroughBlocks, allowThroughEntities, false);
   }

   public static boolean hasValidAimPoint(
      Entity entity, double hMult, double vMult, double range, boolean allowThroughBlocks, boolean allowThroughEntities, boolean ignoreOpenFenceGates
   ) {
      if (entity != null && mc.thePlayer != null) {
         Vec3 mainPoint = getAimPoint(entity, hMult, vMult);
         if (mainPoint == null) {
            return false;
         }

         Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
         if (eye.squareDistanceTo(mainPoint) < 1.0E-6) {
            return true;
         }

         if (!mainRayHitsTargetAABB(eye, mainPoint, entity, range)) {
            return false;
         }

         if (canAimAtPoint(eye, mainPoint, entity, range, allowThroughBlocks, allowThroughEntities, ignoreOpenFenceGates)) {
            return true;
         }

         List<Vec3> backups = buildBackupPoints(entity, eye);
         Collections.sort(backups, Comparator.comparingDouble(px -> {
            double dx = px.xCoord - eye.xCoord;
            double dy = px.yCoord - eye.yCoord;
            double dz = px.zCoord - eye.zCoord;
            return dx * dx + dy * dy + dz * dz;
         }));

         for (Vec3 p : backups) {
            if (canAimAtPoint(eye, p, entity, range, allowThroughBlocks, allowThroughEntities, ignoreOpenFenceGates)) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   public static float[] getRotationsWithBackup(
      Entity entity, double horizontalMultipoint, double verticalMultipoint, float baseYaw, float basePitch, double range
   ) {
      return getRotationsWithBackup(entity, horizontalMultipoint, verticalMultipoint, baseYaw, basePitch, range, false, true);
   }

   public static float[] getRotationsWithBackup(
      Entity entity,
      double horizontalMultipoint,
      double verticalMultipoint,
      float baseYaw,
      float basePitch,
      double range,
      boolean allowThroughBlocks,
      boolean allowThroughEntities
   ) {
      return getRotationsWithBackup(
         entity, horizontalMultipoint, verticalMultipoint, baseYaw, basePitch, range, allowThroughBlocks, allowThroughEntities, false
      );
   }

   public static float[] getRotationsWithBackup(
      Entity entity,
      double horizontalMultipoint,
      double verticalMultipoint,
      float baseYaw,
      float basePitch,
      double range,
      boolean allowThroughBlocks,
      boolean allowThroughEntities,
      boolean ignoreOpenFenceGates
   ) {
      return getRotationsWithBackup(
         entity, horizontalMultipoint, verticalMultipoint, baseYaw, basePitch, range, allowThroughBlocks, allowThroughEntities, ignoreOpenFenceGates, 3.0F
      );
   }

   public static float[] getRotationsWithBackup(
      Entity entity,
      double horizontalMultipoint,
      double verticalMultipoint,
      float baseYaw,
      float basePitch,
      double range,
      boolean allowThroughBlocks,
      boolean allowThroughEntities,
      boolean ignoreOpenFenceGates,
      float pitchOffset
   ) {
      if (entity != null && mc.thePlayer != null) {
         Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
         float borderSize = entity.getCollisionBorderSize();
         AxisAlignedBB bb = entity.getEntityBoundingBox().expand(borderSize, borderSize, borderSize);
         if (bb.isVecInside(eye)) {
            double centerX = (bb.minX + bb.maxX) / 2.0;
            double centerZ = (bb.minZ + bb.maxZ) / 2.0;
            return getRotationsToPoint(centerX, eye.yCoord, centerZ, baseYaw, basePitch, pitchOffset);
         }

         Vec3 mainPoint = getAimPoint(entity, horizontalMultipoint, verticalMultipoint);
         if (mainPoint == null) {
            return null;
         }

         if (eye.squareDistanceTo(mainPoint) < 1.0E-6) {
            return null;
         }

         if (!mainRayHitsTargetAABB(eye, mainPoint, entity, range)) {
            return getRotationsToPoint(mainPoint.xCoord, mainPoint.yCoord, mainPoint.zCoord, baseYaw, basePitch, pitchOffset);
         }

         if (canAimAtPoint(eye, mainPoint, entity, range, allowThroughBlocks, allowThroughEntities, ignoreOpenFenceGates)) {
            return getRotationsToPoint(mainPoint.xCoord, mainPoint.yCoord, mainPoint.zCoord, baseYaw, basePitch, pitchOffset);
         }

         List<Vec3> backups = buildBackupPoints(entity, eye);
         Collections.sort(backups, Comparator.comparingDouble(px -> {
            double dx = px.xCoord - eye.xCoord;
            double dy = px.yCoord - eye.yCoord;
            double dz = px.zCoord - eye.zCoord;
            return dx * dx + dy * dy + dz * dz;
         }));

         for (Vec3 p : backups) {
            if (canAimAtPoint(eye, p, entity, range, allowThroughBlocks, allowThroughEntities, ignoreOpenFenceGates)) {
               return getRotationsToPoint(p.xCoord, p.yCoord, p.zCoord, baseYaw, basePitch, pitchOffset);
            }
         }

         return null;
      } else {
         return null;
      }
   }

   public static float[] getRotationsPredicated(Entity entity, int ticks) {
      if (entity == null) {
         return null;
      }

      if (ticks == 0) {
         return getRotations(entity);
      }

      double posX = entity.posX;
      double posY = entity.posY;
      double posZ = entity.posZ;
      double n2 = posX - entity.lastTickPosX;
      double n3 = posZ - entity.lastTickPosZ;

      for (int i = 0; i < ticks; i++) {
         posX += n2;
         posZ += n3;
      }

      double n4 = posX - mc.thePlayer.posX;
      double n5;
      if (entity instanceof EntityLivingBase) {
         n5 = posY + entity.getEyeHeight() * 0.9 - (mc.thePlayer.posY + mc.thePlayer.getEyeHeight());
      } else {
         n5 = (entity.getEntityBoundingBox().minY + entity.getEntityBoundingBox().maxY) / 2.0 - (mc.thePlayer.posY + mc.thePlayer.getEyeHeight());
      }

      double n6 = posZ - mc.thePlayer.posZ;
      return new float[]{
         applyVanilla(
            mc.thePlayer.rotationYaw
               + MathHelper.wrapAngleTo180_float((float)(Math.atan2(n6, n4) * (float) (180.0 / Math.PI)) - 90.0F - mc.thePlayer.rotationYaw)
         ),
         clampPitch(
            mc.thePlayer.rotationPitch
               + MathHelper.wrapAngleTo180_float(
                  (float)(-(Math.atan2(n5, MathHelper.sqrt_double(n4 * n4 + n6 * n6)) * (float) (180.0 / Math.PI))) - mc.thePlayer.rotationPitch
               )
               + 3.0F
         )
      };
   }

   public static float[] smoothRotation(float baseYaw, float basePitch, float targetYaw, float targetPitch, int speed) {
      return smoothRotation(baseYaw, basePitch, targetYaw, targetPitch, speed, 0.0F);
   }

   public static float[] smoothRotation(float baseYaw, float basePitch, float targetYaw, float targetPitch, int speed, float randomizationPercent) {
      if (speed <= 0) {
         return new float[]{baseYaw, clampPitch(basePitch)};
      }

      if (speed >= 30) {
         return new float[]{targetYaw, clampPitch(targetPitch)};
      }

      float deltaYaw = MathHelper.wrapAngleTo180_float(targetYaw - baseYaw);
      float deltaPitch = targetPitch - basePitch;
      float magnitude = MathHelper.sqrt_double(deltaYaw * deltaYaw + deltaPitch * deltaPitch);
      if (magnitude < 0.001F) {
         return new float[]{targetYaw, clampPitch(targetPitch)};
      }

      float t = speed / 30.0F;
      float stepSize = t * t * 180.0F;
      float range = 0.6F * (float)(randomizationPercent / 100.0);
      float multiplier = range <= 0.001F ? 1.0F : 1.0F - range / 2.0F + (float)(Math.random() * range);
      stepSize *= multiplier;
      float proximityFactor = Math.min(1.0F, magnitude / 180.0F);
      proximityFactor = (float)Math.pow(proximityFactor, 0.7);
      float maxSlowdown = (float)(randomizationPercent / 100.0);
      float proximityMult = Math.max(0.8F, 1.0F - maxSlowdown * (1.0F - proximityFactor));
      stepSize *= proximityMult;
      float stepLength = Math.min(stepSize, magnitude);
      float scale = stepLength / magnitude;
      float stepYaw = deltaYaw * scale;
      float stepPitch = deltaPitch * scale;
      float yaw = baseYaw + stepYaw;
      float pitch = basePitch + stepPitch;
      return new float[]{yaw, clampPitch(pitch)};
   }

   public static float clampPitch(float n) {
      return MathHelper.clamp_float(n, -90.0F, 90.0F);
   }

   public static float[] fixRotation(float targetYaw, float targetPitch, float yaw, float pitch) {
      targetYaw = RotationHelper.unwrapYaw(targetYaw, yaw);
      float n5 = targetYaw - yaw;
      float abs = Math.abs(n5);
      float n7 = targetPitch - pitch;
      float n8 = mc.gameSettings.mouseSensitivity * 0.6F + 0.2F;
      double n9 = n8 * n8 * n8 * 1.2;
      float n10 = (float)(Math.round(n5 / n9) * n9);
      float n11 = (float)(Math.round(n7 / n9) * n9);
      targetYaw = yaw + n10;
      targetPitch = pitch + n11;
      return new float[]{targetYaw, clampPitch(targetPitch)};
   }

   public static float angle(double n, double n2) {
      return (float)(Math.atan2(n - mc.thePlayer.posX, n2 - mc.thePlayer.posZ) * (float) (180.0 / Math.PI) * -1.0);
   }

   public static float deltaAngle(double n, double n2) {
      return (float)(Math.atan2(n, n2) * (float) (180.0 / Math.PI) * -1.0);
   }

   public static MovingObjectPosition rayCast(double distance, float yaw, float pitch, boolean collisionCheck) {
      Vec3 getPositionEyes = mc.thePlayer.getPositionEyes(1.0F);
      float n4 = -yaw * (float) (Math.PI / 180.0);
      float n5 = -pitch * (float) (Math.PI / 180.0);
      float cos = MathHelper.cos(n4 - (float) Math.PI);
      float sin = MathHelper.sin(n4 - (float) Math.PI);
      float n6 = -MathHelper.cos(n5);
      Vec3 vec3 = new Vec3(sin * n6, MathHelper.sin(n5), cos * n6);
      return mc.theWorld
         .rayTraceBlocks(
            getPositionEyes, getPositionEyes.addVector(vec3.xCoord * distance, vec3.yCoord * distance, vec3.zCoord * distance), true, collisionCheck, true
         );
   }

   public static MovingObjectPosition rayCastBlock(double distance, float yaw, float pitch) {
      Vec3 eyeVec = mc.thePlayer.getPositionEyes(1.0F);
      Vec3 lookVec = Utils.getLookVec(yaw, pitch);
      Vec3 sumVec = eyeVec.addVector(lookVec.xCoord * distance, lookVec.yCoord * distance, lookVec.zCoord * distance);
      MovingObjectPosition mop = mc.theWorld.rayTraceBlocks(eyeVec, sumVec, false, false, false);
      return mop != null && mop.typeOfHit == MovingObjectType.BLOCK ? mop : null;
   }

   public static MovingObjectPosition rayTraceCustom(double blockReachDistance, float yaw, float pitch) {
      Vec3 vec3 = mc.thePlayer.getPositionEyes(1.0F);
      Vec3 vec31 = getVectorForRotation(pitch, yaw);
      Vec3 vec32 = vec3.addVector(vec31.xCoord * blockReachDistance, vec31.yCoord * blockReachDistance, vec31.zCoord * blockReachDistance);
      return mc.theWorld.rayTraceBlocks(vec3, vec32, false, false, true);
   }

   public static MovingObjectPosition rayTraceBlockIfNoEntityInFront(double reach, float yaw, float pitch) {
      return mc.thePlayer != null && mc.theWorld != null
         ? rayTraceBlockIfNoEntityInFront(reach, yaw, pitch, mc.thePlayer.getPositionEyes(1.0F), mc.thePlayer.getEntityBoundingBox())
         : null;
   }

   public static MovingObjectPosition rayTraceBlockIfNoEntityInFront(double reach, float yaw, float pitch, Vec3 eyes, AxisAlignedBB playerBounds) {
      if (mc.thePlayer != null && mc.theWorld != null) {
         Vec3 lookVec = getVectorForRotation(pitch, yaw);
         Vec3 end = eyes.addVector(lookVec.xCoord * reach, lookVec.yCoord * reach, lookVec.zCoord * reach);
         MovingObjectPosition blockHit = mc.theWorld.rayTraceBlocks(eyes, end, false, false, true);
         if (blockHit != null && blockHit.typeOfHit == MovingObjectType.BLOCK) {
            double blockDist = blockHit.hitVec.distanceTo(eyes);

            for (Entity entity : mc.theWorld
               .getEntitiesInAABBexcluding(
                  mc.thePlayer,
                  playerBounds.addCoord(lookVec.xCoord * reach, lookVec.yCoord * reach, lookVec.zCoord * reach).expand(1.0, 1.0, 1.0),
                  Predicates.and(EntitySelectors.NOT_SPECTATING, Entity::canBeCollidedWith)
               )) {
               float border = entity.getCollisionBorderSize();
               AxisAlignedBB aabb = entity.getEntityBoundingBox().expand(border, border, border);
               MovingObjectPosition entityHit = aabb.calculateIntercept(eyes, end);
               if (aabb.isVecInside(eyes)) {
                  return null;
               }

               if (entityHit != null) {
                  double entityDist = eyes.distanceTo(entityHit.hitVec);
                  if (entityDist < blockDist) {
                     return null;
                  }
               }
            }

            return blockHit;
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   public static Vec3 getVectorForRotation(float pitch, float yaw) {
      float f = MathHelper.cos(-yaw * (float) (Math.PI / 180.0) - (float) Math.PI);
      float f1 = MathHelper.sin(-yaw * (float) (Math.PI / 180.0) - (float) Math.PI);
      float f2 = -MathHelper.cos(-pitch * (float) (Math.PI / 180.0));
      float f3 = MathHelper.sin(-pitch * (float) (Math.PI / 180.0));
      return new Vec3(f1 * f2, f3, f * f2);
   }

   public static float applyVanilla(float yaw, boolean stop) {
      if (stop) {
         return yaw;
      }

      int scaleFactor = (int)Math.floor(serverRotations[0] / 360.0F);
      float unwrappedYaw = yaw + 360 * scaleFactor;
      if (unwrappedYaw < serverRotations[0] - 180.0F) {
         unwrappedYaw += 360.0F;
      } else if (unwrappedYaw > serverRotations[0] + 180.0F) {
         unwrappedYaw -= 360.0F;
      }

      float deltaYaw = unwrappedYaw - serverRotations[0];
      return serverRotations[0] + deltaYaw;
   }

   public static MovingObjectPosition rayTrace(double range, float partialTicks, float[] rotations, EntityLivingBase ignoreCollision) {
      if (ignoreCollision != null) {
         MovingObjectPosition target = rayTraceIgnore(range, partialTicks, rotations, ignoreCollision);
         if (target != null) {
            return target;
         }
      }

      Entity targetEntity = null;
      double d0 = range;
      if (rotations == null) {
         rotations = new float[]{mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch};
      }

      MovingObjectPosition hitObject = rayTraceCustom(d0, rotations[0], rotations[1]);
      double distanceTo = d0;
      Vec3 vec3 = mc.thePlayer.getPositionEyes(partialTicks);
      if (mc.playerController.extendedReach()) {
         d0 = 6.0;
         distanceTo = 6.0;
      }

      if (hitObject != null) {
         distanceTo = hitObject.hitVec.distanceTo(vec3);
      }

      Vec3 vec31 = getVectorForRotation(rotations[1], rotations[0]);
      Vec3 vec32 = vec3.addVector(vec31.xCoord * d0, vec31.yCoord * d0, vec31.zCoord * d0);
      Vec3 vec33 = null;
      float f = 1.0F;
      List<Entity> list = mc.theWorld
         .getEntitiesInAABBexcluding(
            mc.thePlayer,
            mc.thePlayer.getEntityBoundingBox().addCoord(vec31.xCoord * d0, vec31.yCoord * d0, vec31.zCoord * d0).expand(f, f, f),
            Predicates.and(EntitySelectors.NOT_SPECTATING, Entity::canBeCollidedWith)
         );
      double d2 = distanceTo;

      for (int j = 0; j < list.size(); j++) {
         Entity entity1 = list.get(j);
         float f1 = entity1.getCollisionBorderSize();
         AxisAlignedBB axisalignedbb = entity1.getEntityBoundingBox().expand(f1, f1, f1);
         MovingObjectPosition movingobjectposition = axisalignedbb.calculateIntercept(vec3, vec32);
         if (axisalignedbb.isVecInside(vec3)) {
            if (d2 >= 0.0) {
               targetEntity = entity1;
               vec33 = movingobjectposition == null ? vec3 : movingobjectposition.hitVec;
               d2 = 0.0;
            }
         } else if (movingobjectposition != null) {
            double d3 = vec3.distanceTo(movingobjectposition.hitVec);
            if (d3 < d2 || d2 == 0.0) {
               if (entity1 == mc.thePlayer.ridingEntity) {
                  if (d2 == 0.0) {
                     targetEntity = entity1;
                     vec33 = movingobjectposition.hitVec;
                  }
               } else {
                  targetEntity = entity1;
                  vec33 = movingobjectposition.hitVec;
                  d2 = d3;
               }
            }
         }
      }

      return targetEntity != null && d2 < distanceTo ? new MovingObjectPosition(targetEntity, vec33) : null;
   }

   public static MovingObjectPosition rayTraceIgnore(double range, float partialTicks, float[] rotations, EntityLivingBase ignoreCollision) {
      MovingObjectPosition blockHit = rayTraceCustom(range, rotations[0], rotations[1]);
      Vec3 start = mc.thePlayer.getPositionEyes(partialTicks);
      double blockDistance = range;
      if (blockHit != null) {
         blockDistance = blockHit.hitVec.distanceTo(start);
      }

      if (ignoreCollision != null) {
         if (rotations == null) {
            rotations = new float[]{mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch};
         }

         Vec3 lookVec = getVectorForRotation(rotations[1], rotations[0]);
         Vec3 end = start.addVector(lookVec.xCoord * range, lookVec.yCoord * range, lookVec.zCoord * range);
         float f1 = ignoreCollision.getCollisionBorderSize();
         AxisAlignedBB aabb = ignoreCollision.getEntityBoundingBox().expand(f1, f1, f1);
         MovingObjectPosition ignoreMOP = aabb.calculateIntercept(start, end);
         if (aabb.isVecInside(start)) {
            return new MovingObjectPosition(ignoreCollision, start);
         }

         if (ignoreMOP != null) {
            double ignoreDist = start.distanceTo(ignoreMOP.hitVec);
            if (ignoreDist < blockDistance) {
               return new MovingObjectPosition(ignoreCollision, ignoreMOP.hitVec);
            }
         }
      }

      return blockHit != null ? blockHit : null;
   }

   public static float applyVanilla(float yaw) {
      return applyVanilla(yaw, false);
   }

   public static float[] getRotationsFromEye(Vec3 eye, double tx, double ty, double tz) {
      double dx = tx - eye.xCoord;
      double dy = ty - eye.yCoord;
      double dz = tz - eye.zCoord;
      double dist = Math.sqrt(dx * dx + dz * dz);
      float yaw = (float)Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
      float pitch = (float)(-Math.toDegrees(Math.atan2(dy, dist)));
      return new float[]{yaw, pitch};
   }

   public enum PLAYER_OFFSETS {
      EYE,
      CHEST,
      FOOT,
      NONE;

      public double getHeightOffset(Entity entity) {
         switch (this) {
            case EYE:
            case NONE:
               return entity.getEyeHeight();
            case CHEST:
               return entity.height / 2.0F;
            case FOOT:
               return 0.0;
            default:
               return entity.getEyeHeight();
         }
      }
   }
}
