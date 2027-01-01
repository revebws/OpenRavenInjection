package keystrokesmod.module.impl.movement;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import keystrokesmod.event.PlayerMoveEvent;
import keystrokesmod.event.PlayerTeleportEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.PushOutOfBlocksEvent;
import keystrokesmod.event.StrafeEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorS08PacketPlayerPosLook;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.rewound.RewoundMovement;
import net.minecraft.block.BlockAir;
import net.minecraft.block.state.IBlockState;
import net.minecraft.network.play.client.C03PacketPlayer.C04PacketPlayerPosition;
import net.minecraft.network.play.server.S08PacketPlayerPosLook.EnumFlags;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;

public final class Phase extends Module {
   private final SliderSetting mode = new SliderSetting("Mode", 0, new String[]{"Rewound"});
   private boolean corrected;
   private boolean entered;
   private int stage = -1;
   private int rotationTicks;
   private float movementYaw;

   public Phase() {
      super("Phase", category.movement);
      this.registerSetting(this.mode);
   }

   @Override
   public String getInfo() {
      return "Rewound";
   }

   @Override
   public void onEnable() {
      this.corrected = this.entered = false;
      this.rotationTicks = 0;
      this.stage = -1;
      if (mc.thePlayer != null) {
         this.movementYaw = mc.thePlayer.rotationYaw;
      }

      if (Utils.nullCheck() && mc.thePlayer.isCollidedHorizontally) {
         this.begin();
      }
   }

   @Override
   public void onDisable() {
      this.corrected = this.entered = false;
      this.stage = -1;
   }

   @SubscribeEvent
   public void onMove(PlayerMoveEvent event) {
      if (Utils.nullCheck()) {
         boolean inside = insideBlock();
         if (this.stage >= 0 && inside) {
            this.entered = true;
         }

         if (this.stage >= 0 && this.entered && !inside) {
            this.corrected = false;
            this.stage = -1;
         } else {
            if (mc.thePlayer.isCollidedHorizontally && this.stage != 0) {
               this.begin();
            }

            if (this.stage >= 0) {
               if (this.stage == 0) {
                  this.horizontal(event, 0.0);
                  if (RewoundMovement.moving()) {
                     double yaw = RewoundMovement.direction(this.movementYaw);
                     mc.thePlayer
                        .setPosition(
                           mc.thePlayer.posX - Math.sin(yaw) * 6.000000238415E-4, mc.thePlayer.posY, mc.thePlayer.posZ + Math.cos(yaw) * 6.000000238415E-4
                        );
                  }
               } else {
                  if (!inside) {
                     this.corrected = false;
                     this.horizontal(event, 0.0);
                     return;
                  }

                  this.horizontal(event, this.corrected ? 0.617 : 0.03);
               }

               this.stage++;
            }
         }
      }
   }

   @SubscribeEvent
   public void onMotion(PreMotionEvent event) {
      if (Utils.nullCheck()) {
         float yaw = event.getYaw();
         float pitch = event.getPitch();
         boolean rotate = false;
         if (mc.gameSettings.keyBindSneak.isKeyDown() && !RewoundMovement.moving()) {
            double y = mc.thePlayer.posY;
            boolean below = !mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, mc.thePlayer.getEntityBoundingBox().offset(0.0, -0.001F, 0.0)).isEmpty();
            if (below && !insideBlock()) {
               mc.thePlayer.setPosition(mc.thePlayer.posX, y - 1.0, mc.thePlayer.posZ);
               event.setPosY(y - 1.0);
               event.setForcePosition(true);
               yaw += 10.0F;
               rotate = true;
               mc.thePlayer.motionY = 0.0;
            } else if (y == (int)y) {
               mc.thePlayer.setPosition(mc.thePlayer.posX, y - 0.3, mc.thePlayer.posZ);
            }
         }

         if (this.stage > 0 && this.corrected && insideBlock()) {
            this.rotationTicks++;
            yaw += (float)Math.sin(this.rotationTicks) * 5.0F;
            pitch += (float)Math.cos(this.rotationTicks) * 5.0F;
            rotate = true;
         }

         if (rotate) {
            event.setRotations(yaw, pitch);
         }

         if (this.stage >= 0) {
            event.setForcePosition(true);
         }
      }
   }

   @SubscribeEvent
   public void onTeleport(PlayerTeleportEvent event) {
      if (Utils.nullCheck()) {
         IAccessorS08PacketPlayerPosLook packet = (IAccessorS08PacketPlayerPosLook)event.packet;
         packet.setYaw(event.packet.func_179834_f().contains(EnumFlags.Y_ROT) ? 0.0F : mc.thePlayer.rotationYaw);
         packet.setPitch(event.packet.func_179834_f().contains(EnumFlags.X_ROT) ? 0.0F : mc.thePlayer.rotationPitch);
         this.corrected = true;
      }
   }

   @SubscribeEvent
   public void onPushOut(PushOutOfBlocksEvent event) {
      event.setCanceled(true);
   }

   private void begin() {
      if (this.stage < 0) {
         this.entered = false;
      }

      this.stage = 0;
      if (mc.thePlayer.onGround && mc.thePlayer.sendQueue != null) {
         mc.thePlayer.sendQueue.addToSendQueue(new C04PacketPlayerPosition(mc.thePlayer.posX, mc.thePlayer.posY + 0.0626, mc.thePlayer.posZ, false));
      }
   }

   private void horizontal(PlayerMoveEvent event, double speed) {
      RewoundMovement.phaseHorizontal(event, speed, this.movementYaw);
      mc.thePlayer.motionX = event.x;
      mc.thePlayer.motionZ = event.z;
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onStrafe(StrafeEvent event) {
      this.movementYaw = event.getYaw();
   }

   private static boolean insideBlock() {
      if (mc.thePlayer.ticksExisted < 5) {
         return false;
      }

      AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox();

      for (int x = MathHelper.floor_double(box.minX); x < MathHelper.floor_double(box.maxX) + 1; x++) {
         for (int y = MathHelper.floor_double(box.minY); y < MathHelper.floor_double(box.maxY) + 1; y++) {
            for (int z = MathHelper.floor_double(box.minZ); z < MathHelper.floor_double(box.maxZ) + 1; z++) {
               BlockPos pos = new BlockPos(x, y, z);
               IBlockState state = mc.theWorld.getBlockState(pos);
               if (!(state.getBlock() instanceof BlockAir)) {
                  AxisAlignedBB collision = state.getBlock().getCollisionBoundingBox(mc.theWorld, pos, state);
                  if (collision != null && box.intersectsWith(collision)) {
                     return true;
                  }
               }
            }
         }
      }

      return false;
   }
}
