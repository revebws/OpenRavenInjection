package keystrokesmod.module.impl.network;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorEntityOtherPlayerMP;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S06PacketUpdateHealth;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S14PacketEntity;
import net.minecraft.network.play.server.S18PacketEntityTeleport;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.network.play.server.S29PacketSoundEffect;
import net.minecraft.network.play.server.S40PacketDisconnect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

final class SlinkyBacktrack {
   private static final int PASS = 0;
   private static final int HOLD = 1;
   private static final int BYPASS = 3;
   private static final int[] FILLED = new int[]{3, 7, 1, 5, 4, 7, 6, 3, 2, 1, 0, 4, 2, 6};
   private static final int[] WIRE = new int[]{0, 1, 1, 5, 5, 4, 4, 0, 2, 3, 3, 7, 7, 6, 6, 2, 0, 2, 1, 3, 4, 6, 5, 7};
   private final Backtrack owner;
   private final Minecraft mc = Minecraft.getMinecraft();
   private final LongSupplier clock;
   private final List<Setting> settings = new ArrayList<>();
   private final GroupSetting general;
   private final SliderSetting targetMin;
   private final SliderSetting targetMax;
   private final SliderSetting maxDelay;
   private final SliderSetting maxHurtTime;
   private final SliderSetting cooldownTicks;
   private final ButtonSetting disableWhenHit;
   private final ButtonSetting indicator;
   private final ColorSetting indicatorColor;
   private final SliderSetting lineWidth;
   private final ButtonSetting filled;
   private final ButtonSetting headRotation;
   private final ButtonSetting mousePressed;
   private final ButtonSetting holdingWeapon;
   private final ArrayDeque<SlinkyBacktrack.Entry> inbound = new ArrayDeque<>();
   private int sequence;
   private EntityPlayer target;
   private double targetDistanceSquared;
   private boolean active;
   private boolean disableOnHit;
   private boolean absolute;
   private boolean hasYaw;
   private boolean render;
   private int targetId;
   private int selfId;
   private int cooldown;
   private int delayedSequence;
   private int releasedSequence;
   private int teleportSequence;
   private int interpolation;
   private long delay;
   private Vec3 offset = zero();
   private Vec3 previous = zero();
   private Vec3 current = zero();
   private Vec3 desired = zero();
   private float delayedYaw;
   private float previousYaw;
   private float currentYaw;
   private float desiredYaw;

   SlinkyBacktrack(Backtrack backtrack) {
      this(backtrack, System::currentTimeMillis);
   }

   SlinkyBacktrack(Backtrack backtrack, LongSupplier longSupplier) {
      this.owner = backtrack;
      this.clock = longSupplier;
      this.general = this.add(new GroupSetting("Slinky"));
      this.general.setOpened(true);
      this.targetMin = this.add(new SliderSetting(this.general, "Target distance (min)", " blocks", 2.0, 0.0, 12.0, 0.1));
      this.targetMax = this.add(new SliderSetting(this.general, "Target distance (max)", " blocks", 5.0, 0.0, 12.0, 0.1));
      this.maxDelay = this.add(new SliderSetting(this.general, "Maximum delay", "ms", 100.0, 10.0, 1000.0, 10.0));
      this.maxHurtTime = this.add(new SliderSetting(this.general, "Maximum hurt time", " ticks", 10.0, 1.0, 10.0, 1.0));
      this.cooldownTicks = this.add(new SliderSetting(this.general, "Slinky cooldown", " ticks", 5.0, 0.0, 100.0, 1.0));
      this.disableWhenHit = this.add(new ButtonSetting(this.general, "Disable when hit", false));
      this.indicator = this.add(new ButtonSetting(this.general, "Real position indicator", false));
      this.indicatorColor = this.add(new ColorSetting(this.general, "Indicator color", 252, 252, 252));
      this.lineWidth = this.add(new SliderSetting(this.general, "Indicator line width", "px", 1.0, 1.0, 4.0, 1.0));
      this.filled = this.add(new ButtonSetting(this.general, "Indicator filled", true));
      this.headRotation = this.add(new ButtonSetting(this.general, "Apply head rotation", true));
      this.mousePressed = this.add(new ButtonSetting(this.general, "Mouse pressed", false));
      this.holdingWeapon = this.add(new ButtonSetting(this.general, "Holding weapon", false));
   }

   private <T extends Setting> T add(T setting) {
      this.settings.add(setting);
      this.owner.registerSetting(setting);
      return (T)setting;
   }

   void visibility(boolean flag) {
      for (Setting setting : this.settings) {
         setting.setVisible(flag, this.owner);
      }

      if (flag) {
         boolean flag2 = this.indicator.isToggled();
         this.indicatorColor.setVisible(flag2, this.owner);
         this.lineWidth.setVisible(flag2, this.owner);
         this.filled.setVisible(flag2, this.owner);
         this.headRotation.setVisible(flag2, this.owner);
         Utils.correctValue(this.targetMin, this.targetMax);
      }
   }

   boolean owns(Setting setting) {
      return this.settings.contains(setting);
   }

   String info() {
      return (int)this.maxDelay.getInput() + "ms";
   }

   synchronized boolean holding() {
      return this.active;
   }

   synchronized EntityLivingBase activeTarget() {
      return this.active && this.target != null && !this.target.isDead && this.target.getEntityId() == this.targetId ? this.target : null;
   }

   synchronized Vec3 realPosition() {
      return this.activeTarget() == null ? null : this.current;
   }

   synchronized boolean isRendering(EntityLivingBase entityLivingBase) {
      return this.render && entityLivingBase != null && entityLivingBase.getEntityId() == this.targetId;
   }

   void receive(ReceivePacketEvent receivePacketEvent) {
      synchronized (this) {
         Packet packet = receivePacketEvent.getPacket();
         if (!(packet instanceof S40PacketDisconnect) && !(packet instanceof S01PacketJoinGame) && !(packet instanceof S07PacketRespawn)) {
            int index = this.sequence++;
            int index2 = this.classify(packet, 0L, index);
            if (index2 == 1 || index2 == 0 && !this.inbound.isEmpty()) {
               this.inbound.addLast(new SlinkyBacktrack.Entry(packet, this.clock.getAsLong(), index));
               receivePacketEvent.setCanceled(true);
            }
         } else {
            this.inbound.clear();
            this.target = null;
            this.targetDistanceSquared = 0.0;
            this.reset();
         }
      }
   }

   void poll() {
      ArrayList arrayList = new ArrayList();
      synchronized (this) {
         long asLong = this.clock.getAsLong();

         while (!this.inbound.isEmpty()) {
            SlinkyBacktrack.Entry entry = this.inbound.peekFirst();
            if (this.classify(entry.packet, asLong - entry.added, entry.sequence) == 1) {
               break;
            }

            arrayList.add(this.inbound.removeFirst().packet);
         }
      }

      this.owner.process(arrayList);
   }

   void release() {
      ArrayList arrayList = new ArrayList();
      synchronized (this) {
         this.active = this.render = false;

         while (!this.inbound.isEmpty()) {
            arrayList.add(this.inbound.removeFirst().packet);
         }
      }

      this.owner.process(arrayList);
   }

   void clear(boolean flag) {
      if (flag) {
         this.release();
      }

      synchronized (this) {
         this.inbound.clear();
         this.target = null;
         this.targetDistanceSquared = 0.0;
         this.reset();
      }
   }

   synchronized void selectTarget() {
      if (this.mc.thePlayer != null && this.mc.theWorld != null) {
         Vec3 vec3 = new Vec3(this.mc.thePlayer.posX, this.mc.thePlayer.posY + 1.62, this.mc.thePlayer.posZ);
         EntityPlayer entityPlayer = null;
         MovingObjectPosition objectMouseOver2 = this.mc.objectMouseOver;
         if (objectMouseOver2 != null && objectMouseOver2.typeOfHit == MovingObjectType.ENTITY && objectMouseOver2.entityHit instanceof EntityOtherPlayerMP) {
            EntityPlayer entityHit2 = (EntityPlayer)objectMouseOver2.entityHit;
            if (hostile(entityHit2) && !(0.0F >= entityHit2.getHealth())) {
               entityPlayer = entityHit2;
            }
         }

         if (entityPlayer == null && ModuleManager.aimAssist != null && ModuleManager.aimAssist.isEnabled()) {
            Entity aimAssistTarget = ModuleManager.aimAssist.getAimAssistTarget();
            if (aimAssistTarget instanceof EntityPlayer) {
               entityPlayer = (EntityPlayer)aimAssistTarget;
            }
         }

         if (entityPlayer != null) {
            this.target = entityPlayer;
            this.targetDistanceSquared = boxDistance(vec3, entityPlayer);
         } else {
            double amount = 225.0;

            for (EntityPlayer entityPlayer2 : this.mc.theWorld.playerEntities) {
               if (entityPlayer2 != this.mc.thePlayer && hostile(entityPlayer2) && !(0.0F >= entityPlayer2.getHealth()) && !entityPlayer2.isPlayerSleeping()) {
                  double amount2 = boxDistance(vec3, entityPlayer2);
                  if (!(amount2 > amount)) {
                     float[] values = angles(vec3, new Vec3(entityPlayer2.posX, entityPlayer2.posY, entityPlayer2.posZ));
                     float value = MathHelper.wrapAngleTo180_float(values[0] - this.mc.thePlayer.rotationYaw);
                     float value2 = values[1] - this.mc.thePlayer.rotationPitch;
                     float value3 = value * value;
                     value3 += value2;
                     value3 += value2;
                     if (!(value3 > 4900.0F)) {
                        amount = amount2;
                        entityPlayer = entityPlayer2;
                     }
                  }
               }
            }

            this.target = entityPlayer;
            if (entityPlayer != null) {
               this.targetDistanceSquared = amount;
            }
         }
      } else {
         this.target = null;
      }
   }

   synchronized void tick() {
      if (this.mc.thePlayer != null && this.mc.theWorld != null) {
         if (this.cooldown <= 0 || --this.cooldown == 0) {
            EntityPlayer target2 = this.target;
            float input = (float)this.targetMin.getInput();
            float input2 = (float)this.targetMax.getInput();
            boolean flag = this.mc.inGameHasFocus
               && (!this.mousePressed.isToggled() || this.attackPressed())
               && (!this.holdingWeapon.isToggled() || Utils.holdingWeapon())
               && this.mc.thePlayer.ticksExisted - this.mc.thePlayer.getLastAttackerTime() <= 20
               && target2 != null
               && !(target2.hurtTime > this.maxHurtTime.getInput())
               && !(input * input > this.targetDistanceSquared)
               && !(this.targetDistanceSquared > input2 * input2);
            if (!flag) {
               if (this.active) {
                  this.cooldown = (int)this.cooldownTicks.getInput();
               }

               this.active = this.render = false;
            } else {
               Vec3 vec3 = position(this.mc.thePlayer);
               Vec3 vec32 = server(target2);
               int targetId2 = this.targetId;
               this.delay = (long)this.maxDelay.getInput();
               this.targetId = target2.getEntityId();
               this.selfId = this.mc.thePlayer.getEntityId();
               this.disableOnHit = this.disableWhenHit.isToggled();
               if (!this.active) {
                  if (!(0.01 < vec3.distanceTo(vec32) - vec3.distanceTo(position(target2)))) {
                     this.render = false;
                  } else {
                     this.active = true;
                     this.offset = zero();
                     this.absolute = this.hasYaw = false;
                     this.previous = this.current = this.desired = position(target2);
                     this.previousYaw = this.currentYaw = this.desiredYaw = target2.rotationYaw;
                     this.render = this.indicator.isToggled();
                  }
               } else {
                  Vec3 vec33 = this.absolute ? this.offset : this.offset.add(vec32);
                  if (!(-0.05 > metric(vec3, vec32, vec33)) && targetId2 == this.targetId) {
                     this.updatePosition(vec33, this.hasYaw ? this.delayedYaw : target2.rotationYaw);
                  } else {
                     this.offset = zero();
                     this.absolute = this.hasYaw = false;
                     this.active = this.render = false;
                     this.cooldown = (int)this.cooldownTicks.getInput();
                  }
               }
            }
         }
      }
   }

   void render(float value) {
      Vec3 vec3;
      Vec3 vec32;
      float value2;
      float value3;
      synchronized (this) {
         if (!this.render || this.mc.theWorld == null) {
            return;
         }

         vec3 = this.previous;
         vec32 = this.current;
         value2 = this.previousYaw;
         value3 = this.currentYaw;
      }

      RenderManager renderManager = this.mc.getRenderManager();
      Vec3 vec33 = new Vec3(
         vec3.xCoord + (vec32.xCoord - vec3.xCoord) * value,
         vec3.yCoord + (vec32.yCoord - vec3.yCoord) * value,
         vec3.zCoord + (vec32.zCoord - vec3.zCoord) * value
      );
      float red = this.indicatorColor.getRed() / 255.0F;
      float green = this.indicatorColor.getGreen() / 255.0F;
      float blue = this.indicatorColor.getBlue() / 255.0F;
      GL11.glPushAttrib(1048575);
      GL11.glPushMatrix();

      try {
         GL11.glDisable(3553);
         GL11.glDisable(2896);
         GL11.glEnable(3042);
         GL11.glBlendFunc(770, 771);
         GL11.glLineWidth((float)this.lineWidth.getInput());
         GL11.glTranslatef((float)(vec33.xCoord - renderManager.viewerPosX), (float)(vec33.yCoord - renderManager.viewerPosY + 1.0), (float)(vec33.zCoord - renderManager.viewerPosZ));
         GL11.glScalef(0.3F, 1.0F, 0.3F);
         if (this.headRotation.isToggled()) {
            GL11.glRotatef(180.0F - ((value3 - value2) * value + value2), 0.0F, 1.0F, 0.0F);
         }

         if (this.filled.isToggled()) {
            GL11.glColor4f(red, green, blue, 0.4F);
            vertices(5, FILLED);
         }

         GL11.glColor3f(red, green, blue);
         vertices(1, WIRE);
      } finally {
         GL11.glPopMatrix();
         GL11.glPopAttrib();
      }
   }

   private static void vertices(int index, int[] indexs) {
      GL11.glBegin(index);

      for (int i : indexs) {
         GL11.glVertex3f((i & 4) == 0 ? -1.0F : 1.0F, (i & 2) == 0 ? -1.0F : 1.0F, (i & 1) == 0 ? -1.0F : 1.0F);
      }

      GL11.glEnd();
   }

   private int classify(Packet<?> packet, long time, int index) {
      if (!this.active) {
         return 0;
      }

      if (packet instanceof S19PacketEntityStatus) {
         Entity entity = this.mc.theWorld == null ? null : ((S19PacketEntityStatus)packet).getEntity(this.mc.theWorld);
         if (entity != null && entity.getEntityId() == this.targetId) {
            return 3;
         }
      } else if (packet instanceof S06PacketUpdateHealth || packet instanceof S29PacketSoundEffect) {
         return 3;
      }

      if (packet instanceof S12PacketEntityVelocity) {
         if (this.disableOnHit && ((S12PacketEntityVelocity)packet).getEntityID() == this.selfId) {
            this.active = false;
            return 0;
         }
      } else if (packet instanceof S08PacketPlayerPosLook) {
         this.active = false;
         return 0;
      }

      if (time <= this.delay) {
         if (index > this.delayedSequence) {
            this.delayedSequence = index;
            this.publish(packet, index, false);
         }

         return 1;
      } else {
         if (index > this.releasedSequence) {
            this.publish(packet, index, true);
            this.releasedSequence = index;
         }

         return 0;
      }
   }

   private void publish(Packet<?> packet, int index, boolean flag) {
      if (!flag || this.teleportSequence <= index) {
         boolean flag2 = packet instanceof S14PacketEntity;
         if (flag2 || packet instanceof S18PacketEntityTeleport) {
            S14PacketEntity s14PacketEntity = flag2 ? (S14PacketEntity)packet : null;
            S18PacketEntityTeleport s18PacketEntityTeleport = flag2 ? null : (S18PacketEntityTeleport)packet;
            if (flag2) {
               Entity entity = this.mc.theWorld == null ? null : s14PacketEntity.getEntity(this.mc.theWorld);
               if (entity == null || entity.getEntityId() != this.targetId) {
                  return;
               }
            } else if (s18PacketEntityTeleport.getEntityId() != this.targetId) {
               return;
            }

            Vec3 vec3 = flag2
               ? new Vec3(s14PacketEntity.func_149062_c() * 0.03125, s14PacketEntity.func_149061_d() * 0.03125, s14PacketEntity.func_149064_e() * 0.03125)
               : new Vec3(s18PacketEntityTeleport.getX() * 0.03125, s18PacketEntityTeleport.getY() * 0.03125, s18PacketEntityTeleport.getZ() * 0.03125);
            if (flag) {
               this.offset = this.offset.subtract(vec3);
               if (!flag2) {
                  this.absolute = false;
               }
            } else {
               if (flag2) {
                  this.offset = this.offset.add(vec3);
                  if (!s14PacketEntity.func_149060_h()) {
                     return;
                  }
               } else {
                  this.offset = vec3;
                  this.absolute = true;
               }

               this.delayedYaw = (flag2 ? s14PacketEntity.func_149066_f() : s18PacketEntityTeleport.getYaw()) * 360.0F * 0.00390625F;
               this.hasYaw = true;
               if (!flag2) {
                  this.teleportSequence = index;
               }
            }
         }
      }
   }

   private void updatePosition(Vec3 vec3, float value) {
      if (!sameBits(this.desired, vec3) || value != this.desiredYaw) {
         this.interpolation = 3;
      }

      this.desired = vec3;
      this.previous = this.current;
      this.previousYaw = this.currentYaw;
      this.desiredYaw = value;
      if (this.interpolation < 1) {
         this.current = vec3;
      } else {
         double amount = 1.0 / this.interpolation;
         Vec3 vec32 = vec3.subtract(this.current);
         this.current = this.current.addVector(vec32.xCoord * amount, vec32.yCoord * amount, vec32.zCoord * amount);
         value = (float)(MathHelper.wrapAngleTo180_float(this.desiredYaw - this.currentYaw) * amount) + this.currentYaw;
         this.interpolation--;
      }

      this.currentYaw = value;
   }

   private void reset() {
      this.active = this.disableOnHit = this.absolute = this.hasYaw = this.render = false;
      this.targetId = this.selfId = this.cooldown = this.delayedSequence = this.releasedSequence = this.teleportSequence = this.interpolation = 0;
      this.delay = 0L;
      this.offset = this.previous = this.current = this.desired = zero();
      this.delayedYaw = this.previousYaw = this.currentYaw = this.desiredYaw = 0.0F;
   }

   private boolean attackPressed() {
      return Mouse.isButtonDown(this.mc.gameSettings.keyBindAttack.getKeyCode() == -99 ? 1 : 0);
   }

   private static boolean hostile(EntityPlayer entityPlayer) {
      return !Utils.isFriended(entityPlayer) && !Utils.isTeammate(entityPlayer) && !AntiBot.isBot(entityPlayer);
   }

   private static double metric(Vec3 vec3, Vec3 vec32, Vec3 vec33) {
      return vec3.distanceTo(vec33) - vec3.distanceTo(vec32);
   }

   private static Vec3 position(Entity entity) {
      return new Vec3(entity.posX, entity.posY, entity.posZ);
   }

   private static Vec3 server(Entity entity) {
      if (!(entity instanceof EntityOtherPlayerMP)) {
         return position(entity);
      }

      IAccessorEntityOtherPlayerMP iAccessorEntityOtherPlayerMP = (IAccessorEntityOtherPlayerMP)entity;
      return new Vec3(iAccessorEntityOtherPlayerMP.getOtherPlayerMPX(), iAccessorEntityOtherPlayerMP.getOtherPlayerMPY(), iAccessorEntityOtherPlayerMP.getOtherPlayerMPZ());
   }

   private static double boxDistance(Vec3 vec3, Entity entity) {
      AxisAlignedBB entityBoundingBox = entity.getEntityBoundingBox().expand(0.1, 0.1, 0.1);
      double amount = MathHelper.clamp_double(vec3.xCoord, entityBoundingBox.minX, entityBoundingBox.maxX) - vec3.xCoord;
      double amount2 = MathHelper.clamp_double(vec3.yCoord, entityBoundingBox.minY, entityBoundingBox.maxY) - vec3.yCoord;
      double amount3 = MathHelper.clamp_double(vec3.zCoord, entityBoundingBox.minZ, entityBoundingBox.maxZ) - vec3.zCoord;
      return amount3 * amount3 + (amount * amount + amount2 * amount2);
   }

   private static float[] angles(Vec3 vec3, Vec3 vec32) {
      double amount = vec32.xCoord - vec3.xCoord;
      double amount2 = vec32.yCoord - vec3.yCoord;
      double amount3 = vec32.zCoord - vec3.zCoord;
      double amount4 = Math.sqrt(amount * amount + amount3 * amount3);
      float value = (float)(Math.atan2(amount3, amount) * 180.0 / Math.PI + -90.0);
      float value2 = (float)(Math.atan2(amount2, amount4) * -180.0 / Math.PI);
      return new float[]{value, value2};
   }

   private static boolean sameBits(Vec3 vec3, Vec3 vec32) {
      return Double.doubleToRawLongBits(vec3.xCoord) == Double.doubleToRawLongBits(vec32.xCoord)
         && Double.doubleToRawLongBits(vec3.yCoord) == Double.doubleToRawLongBits(vec32.yCoord)
         && Double.doubleToRawLongBits(vec3.zCoord) == Double.doubleToRawLongBits(vec32.zCoord);
   }

   private static Vec3 zero() {
      return new Vec3(0.0, 0.0, 0.0);
   }

   private static final class Entry {
      final Packet<?> packet;
      final long added;
      final int sequence;

      Entry(Packet<?> packet, long time, int index) {
         this.packet = packet;
         this.added = time;
         this.sequence = index;
      }
   }
}
