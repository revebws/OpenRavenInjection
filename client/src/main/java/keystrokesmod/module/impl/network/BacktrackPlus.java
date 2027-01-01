package keystrokesmod.module.impl.network;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;
import keystrokesmod.clickgui.ClickGui;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.combat.KillAura;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S13PacketDestroyEntities;
import net.minecraft.network.play.server.S14PacketEntity;
import net.minecraft.network.play.server.S18PacketEntityTeleport;
import net.minecraft.network.play.server.S40PacketDisconnect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import org.lwjgl.opengl.GL11;

final class BacktrackPlus {
   private static final int MAX_PENDING = 256;
   private final Backtrack owner;
   private final Minecraft mc = Minecraft.getMinecraft();
   private final LongSupplier clock;
   private final List<Setting> settings = new ArrayList<>();
   private final GroupSetting general;
   private final SliderSetting delay;
   private final SliderSetting minDistance;
   private final SliderSetting maxDistance;
   private final SliderSetting fov;
   private final SliderSetting cooldown;
   private final ButtonSetting adaptiveDelay;
   private final ButtonSetting onlyMovingAway;
   private final ButtonSetting weaponOnly;
   private final ButtonSetting ignoreTeammates;
   private final ButtonSetting flushOnDamage;
   private final ButtonSetting renderTarget;
   private final ColorSetting targetColor;
   private final ArrayDeque<BacktrackPlus.Pending> pending = new ArrayDeque<>();
   private EntityPlayer target;
   private int targetId = -1;
   private Vec3 serverPos;
   private long armedUntil;
   private long cooldownUntil;
   private long waitNanos;
   private int ownHurt;

   BacktrackPlus(Backtrack backtrack) {
      this(backtrack, System::nanoTime);
   }

   BacktrackPlus(Backtrack backtrack, LongSupplier longSupplier) {
      this.owner = backtrack;
      this.clock = longSupplier;
      this.general = this.add(new GroupSetting("Watchdog"));
      this.general.setOpened(true);
      this.delay = this.add(new SliderSetting(this.general, "Delay", "ms", 150.0, 50.0, 350.0, 10.0));
      this.minDistance = this.add(new SliderSetting(this.general, "Minimum distance", " blocks", 2.7, 1.0, 4.0, 0.1));
      this.maxDistance = this.add(new SliderSetting(this.general, "Maximum distance", " blocks", 5.0, 3.0, 6.0, 0.1));
      this.fov = this.add(new SliderSetting(this.general, "FOV", "°", 180.0, 20.0, 360.0, 5.0));
      this.cooldown = this.add(new SliderSetting(this.general, "Cooldown", "ms", 150.0, 0.0, 1000.0, 25.0));
      this.adaptiveDelay = this.add(new ButtonSetting(this.general, "Adaptive delay", true));
      this.onlyMovingAway = this.add(new ButtonSetting(this.general, "Only moving away", true));
      this.weaponOnly = this.add(new ButtonSetting(this.general, "Weapon only", false));
      this.ignoreTeammates = this.add(new ButtonSetting(this.general, "Ignore teammates", true));
      this.flushOnDamage = this.add(new ButtonSetting(this.general, "Flush on damage", true));
      this.renderTarget = this.add(new ButtonSetting(this.general, "Render target", true));
      this.targetColor = this.add(new ColorSetting(this.general, "Target color", 0, 170, 255, 170));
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
         this.targetColor.setVisible(this.renderTarget.isToggled(), this.owner);
         Utils.correctValue(this.minDistance, this.maxDistance);
      }
   }

   boolean owns(Setting setting) {
      return this.settings.contains(setting);
   }

   String info() {
      return (int)this.delay.getInput() + "ms";
   }

   synchronized boolean holding() {
      return this.armedUntil > 0L && !this.pending.isEmpty();
   }

   synchronized EntityLivingBase activeTarget() {
      return this.holding() && this.target != null && !this.target.isDead && this.target.getEntityId() == this.targetId ? this.target : null;
   }

   synchronized Vec3 realPosition() {
      return this.activeTarget() == null ? null : this.serverPos;
   }

   synchronized boolean isRendering(EntityLivingBase entityLivingBase) {
      return this.renderTarget.isToggled() && entityLivingBase != null && this.activeTarget() == entityLivingBase && this.serverPos != null;
   }

   void receive(ReceivePacketEvent receivePacketEvent) {
      Packet packet2 = receivePacketEvent.getPacket();
      if (packet2 != null) {
         if (!(packet2 instanceof S01PacketJoinGame) && !(packet2 instanceof S07PacketRespawn) && !(packet2 instanceof S40PacketDisconnect)) {
            List list = null;
            synchronized (this) {
               if (this.armedUntil == 0L) {
                  return;
               }

               long asLong = this.clock.getAsLong();
               boolean flag = packet2 instanceof S08PacketPlayerPosLook
                  || this.flushOnDamage.isToggled()
                     && packet2 instanceof S12PacketEntityVelocity
                     && this.mc.thePlayer != null
                     && ((S12PacketEntityVelocity)packet2).getEntityID() == this.mc.thePlayer.getEntityId()
                  || packet2 instanceof S18PacketEntityTeleport && ((S18PacketEntityTeleport)packet2).getEntityId() == this.targetId
                  || destroysTarget(packet2, this.targetId)
                  || asLong >= this.armedUntil;
               if (flag) {
                  list = this.drainLocked(asLong, false);
               } else {
                  for (; !this.pending.isEmpty() && this.pending.peekFirst().deadline <= asLong; list.add(this.pending.removeFirst().packet)) {
                     if (list == null) {
                        list = new ArrayList();
                     }
                  }

                  if (packet2 instanceof S14PacketEntity s14PacketEntity) {
                     Entity entity = this.mc.theWorld != null ? s14PacketEntity.getEntity(this.mc.theWorld) : null;
                     if (entity != null && entity.getEntityId() == this.targetId) {
                        if (this.serverPos != null) {
                           this.serverPos = this.serverPos.addVector(s14PacketEntity.func_149062_c() / 32.0, s14PacketEntity.func_149061_d() / 32.0, s14PacketEntity.func_149064_e() / 32.0);
                        }

                        if (this.pending.size() >= 256) {
                           List list2 = this.drainLocked(asLong, false);
                           if (list == null) {
                              list = list2;
                           } else {
                              list.addAll(list2);
                           }
                        } else {
                           long time = asLong + this.waitNanos;
                           if (!this.pending.isEmpty()) {
                              time = Math.max(time, this.pending.peekLast().deadline);
                           }

                           this.pending.addLast(new BacktrackPlus.Pending(packet2, time));
                           receivePacketEvent.setCanceled(true);
                        }
                     }
                  }
               }
            }

            if (list != null && !list.isEmpty()) {
               this.owner.process(list);
            }
         } else {
            this.clear(false);
         }
      }
   }

   void poll() {
      ArrayList arrayList = new ArrayList();
      synchronized (this) {
         long asLong = this.clock.getAsLong();

         while (!this.pending.isEmpty() && this.pending.peekFirst().deadline <= asLong) {
            arrayList.add(this.pending.removeFirst().packet);
         }
      }

      this.owner.process(arrayList);
   }

   void release() {
      List list;
      synchronized (this) {
         list = this.drainLocked(this.clock.getAsLong(), false);
      }

      this.owner.process(list);
   }

   private void flushWithCooldown() {
      List list;
      synchronized (this) {
         list = this.drainLocked(this.clock.getAsLong(), true);
      }

      this.owner.process(list);
   }

   void clear(boolean flag) {
      if (flag) {
         this.release();
      }

      synchronized (this) {
         this.pending.clear();
         this.target = null;
         this.targetId = -1;
         this.serverPos = null;
         this.armedUntil = 0L;
         this.cooldownUntil = 0L;
         this.waitNanos = 0L;
         this.ownHurt = 0;
      }
   }

   void tick() {
      if (Utils.nullCheck() && !this.mc.isSingleplayer()) {
         if (!this.mc.thePlayer.isDead
            && (this.mc.currentScreen == null || this.mc.currentScreen instanceof ClickGui)
            && !this.mc.thePlayer.capabilities.isFlying
            && (!this.weaponOnly.isToggled() || Utils.holdingWeapon())
            && this.owner.canStartExternal()) {
            int hurtTime2 = this.mc.thePlayer.hurtTime;
            if (this.flushOnDamage.isToggled() && hurtTime2 > this.ownHurt) {
               this.flushWithCooldown();
            }

            this.ownHurt = hurtTime2;
            this.poll();
            EntityPlayer entityPlayer = this.selectTarget();
            List list = null;
            synchronized (this) {
               if (this.target != null && (entityPlayer == null || entityPlayer.getEntityId() != this.targetId)) {
                  list = this.drainLocked(this.clock.getAsLong(), false);
                  this.target = null;
                  this.targetId = -1;
                  this.serverPos = null;
               }

               this.target = entityPlayer;
               this.targetId = entityPlayer != null ? entityPlayer.getEntityId() : -1;
               if (this.target != null) {
                  long asLong = this.clock.getAsLong();
                  if (this.armedUntil != 0L && asLong >= this.armedUntil) {
                     List list2 = this.drainLocked(asLong, false);
                     if (!list2.isEmpty()) {
                        if (list != null && !list.isEmpty()) {
                           list.addAll(list2);
                        } else {
                           list = list2;
                        }
                     }
                  } else if (this.armedUntil == 0L && asLong >= this.cooldownUntil) {
                     boolean flag = true;
                     if (this.onlyMovingAway.isToggled()) {
                        double amount = this.target.posX - this.mc.thePlayer.posX;
                        double amount2 = this.target.posZ - this.mc.thePlayer.posZ;
                        double amount3 = (amount * (this.target.posX - this.target.lastTickPosX) + amount2 * (this.target.posZ - this.target.lastTickPosZ))
                           / Math.max(0.1, Math.hypot(amount, amount2));
                        flag = amount3 >= 0.025;
                     }

                     if (flag) {
                        double input = this.delay.getInput();
                        if (this.adaptiveDelay.isToggled()) {
                           input *= Math.max(0.35, Math.min(1.0, (this.distance(this.target) - 2.2) / 1.5));
                        }

                        this.waitNanos = (long)(input * 1000000.0);
                        this.armedUntil = asLong + (long)(Math.max(250.0, input * 2.0) * 1000000.0);
                        this.serverPos = new Vec3(this.target.serverPosX / 32.0, this.target.serverPosY / 32.0, this.target.serverPosZ / 32.0);
                     }
                  }
               }
            }

            if (list != null && !list.isEmpty()) {
               this.owner.process(list);
            }
         } else {
            this.flushAndResetTarget();
         }
      } else {
         this.clear(false);
      }
   }

   private void flushAndResetTarget() {
      List list;
      synchronized (this) {
         list = this.drainLocked(this.clock.getAsLong(), false);
         this.target = null;
         this.targetId = -1;
         this.serverPos = null;
      }

      this.owner.process(list);
   }

   private List<Packet<?>> drainLocked(long time, boolean flag) {
      boolean flag2 = this.armedUntil != 0L || !this.pending.isEmpty();
      ArrayList arrayList = new ArrayList(this.pending.size());

      while (!this.pending.isEmpty()) {
         arrayList.add(this.pending.removeFirst().packet);
      }

      this.armedUntil = 0L;
      if (flag2 || flag) {
         this.cooldownUntil = time + (long)(this.cooldown.getInput() * 1000000.0);
      }

      return arrayList;
   }

   private static boolean destroysTarget(Packet<?> packet, int index) {
      if (packet instanceof S13PacketDestroyEntities && index >= 0) {
         for (int i : ((S13PacketDestroyEntities)packet).getEntityIDs()) {
            if (i == index) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private EntityPlayer selectTarget() {
      if (ModuleManager.killAura != null
         && ModuleManager.killAura.isEnabled()
         && KillAura.target instanceof EntityPlayer
         && this.valid((EntityPlayer)KillAura.target)) {
         return (EntityPlayer)KillAura.target;
      }

      if (ModuleManager.aimAssist != null && ModuleManager.aimAssist.isEnabled()) {
         Entity aimAssistTarget = ModuleManager.aimAssist.getAimAssistTarget();
         if (aimAssistTarget instanceof EntityPlayer && this.valid((EntityPlayer)aimAssistTarget)) {
            return (EntityPlayer)aimAssistTarget;
         }
      }

      EntityPlayer entityPlayer;
      synchronized (this) {
         entityPlayer = this.target;
      }

      if (this.valid(entityPlayer)) {
         return entityPlayer;
      }

      EntityPlayer entityPlayer2 = null;
      double amount = Double.MAX_VALUE;

      for (EntityPlayer entityPlayer3 : this.mc.theWorld.playerEntities) {
         if (this.valid(entityPlayer3)) {
            double amount2 = this.distance(entityPlayer3);
            if (amount2 < amount) {
               amount = amount2;
               entityPlayer2 = entityPlayer3;
            }
         }
      }

      return entityPlayer2;
   }

   private boolean valid(EntityPlayer entityPlayer) {
      if (entityPlayer != null
         && this.mc.thePlayer != null
         && this.mc.theWorld != null
         && entityPlayer != this.mc.thePlayer
         && !entityPlayer.isDead
         && entityPlayer.deathTime == 0
         && !entityPlayer.isInvisible()
         && this.mc.theWorld.getEntityByID(entityPlayer.getEntityId()) != null
         && !AntiBot.isBot(entityPlayer)
         && !Utils.isFriended(entityPlayer)
         && (!this.ignoreTeammates.isToggled() || !Utils.isTeammate(entityPlayer))
         && this.mc.thePlayer.canEntityBeSeen(entityPlayer)) {
         double amount = this.distance(entityPlayer);
         double input = Math.min(this.minDistance.getInput(), this.maxDistance.getInput());
         double input2 = Math.max(this.minDistance.getInput(), this.maxDistance.getInput());
         if (!(amount < input) && !(amount > input2)) {
            double amount2 = entityPlayer.posX - this.mc.thePlayer.posX;
            double amount3 = entityPlayer.posZ - this.mc.thePlayer.posZ;
            double amount4 = MathHelper.wrapAngleTo180_double(Math.toDegrees(Math.atan2(amount3, amount2)) - 90.0 - this.mc.thePlayer.rotationYaw);
            return Math.abs(amount4) <= this.fov.getInput() * 0.5;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private double distance(Entity entity) {
      if (entity != null && this.mc.thePlayer != null) {
         double amount = entity.width * 0.5;
         double amount2 = Math.max(0.0, Math.abs(this.mc.thePlayer.posX - entity.posX) - amount);
         double amount3 = Math.max(0.0, Math.abs(this.mc.thePlayer.posZ - entity.posZ) - amount);
         double amount4 = this.mc.thePlayer.posY + this.mc.thePlayer.getEyeHeight();
         double amount5 = Math.max(entity.posY - amount4, Math.max(0.0, amount4 - entity.posY - entity.height));
         return Math.sqrt(amount2 * amount2 + amount5 * amount5 + amount3 * amount3);
      } else {
         return Double.MAX_VALUE;
      }
   }

   void render(float value) {
      EntityPlayer entityPlayer;
      Vec3 vec3;
      synchronized (this) {
         if (!this.renderTarget.isToggled() || !this.holding() || this.target == null || this.serverPos == null || this.mc.theWorld == null) {
            return;
         }

         entityPlayer = this.target;
         vec3 = this.serverPos;
      }

      RenderManager renderManager = this.mc.getRenderManager();
      double amount = entityPlayer.width * 0.5 + 0.1;
      double amount2 = vec3.xCoord - renderManager.viewerPosX;
      double amount3 = vec3.yCoord - renderManager.viewerPosY;
      double amount4 = vec3.zCoord - renderManager.viewerPosZ;
      AxisAlignedBB axisAlignedBB = new AxisAlignedBB(amount2 - amount, amount3, amount4 - amount, amount2 + amount, amount3 + entityPlayer.height + 0.1, amount4 + amount);
      float red = this.targetColor.getRed() / 255.0F;
      float green = this.targetColor.getGreen() / 255.0F;
      float blue = this.targetColor.getBlue() / 255.0F;
      float alpha = this.targetColor.getAlpha() / 255.0F;
      GL11.glPushAttrib(24577);
      GL11.glPushMatrix();

      try {
         GL11.glDisable(3553);
         GL11.glDisable(2896);
         GL11.glEnable(3042);
         GL11.glBlendFunc(770, 771);
         GL11.glDisable(2929);
         GL11.glDepthMask(false);
         Tessellator tessellator = Tessellator.getInstance();
         WorldRenderer worldRenderer = tessellator.getWorldRenderer();
         worldRenderer.begin(7, DefaultVertexFormats.POSITION_COLOR);
         double[][] amounts = new double[][]{
            {axisAlignedBB.minX, axisAlignedBB.minY, axisAlignedBB.minZ},
            {axisAlignedBB.minX, axisAlignedBB.maxY, axisAlignedBB.minZ},
            {axisAlignedBB.maxX, axisAlignedBB.maxY, axisAlignedBB.minZ},
            {axisAlignedBB.maxX, axisAlignedBB.minY, axisAlignedBB.minZ},
            {axisAlignedBB.minX, axisAlignedBB.minY, axisAlignedBB.maxZ},
            {axisAlignedBB.maxX, axisAlignedBB.minY, axisAlignedBB.maxZ},
            {axisAlignedBB.maxX, axisAlignedBB.maxY, axisAlignedBB.maxZ},
            {axisAlignedBB.minX, axisAlignedBB.maxY, axisAlignedBB.maxZ},
            {axisAlignedBB.minX, axisAlignedBB.minY, axisAlignedBB.minZ},
            {axisAlignedBB.minX, axisAlignedBB.minY, axisAlignedBB.maxZ},
            {axisAlignedBB.minX, axisAlignedBB.maxY, axisAlignedBB.maxZ},
            {axisAlignedBB.minX, axisAlignedBB.maxY, axisAlignedBB.minZ},
            {axisAlignedBB.maxX, axisAlignedBB.minY, axisAlignedBB.minZ},
            {axisAlignedBB.maxX, axisAlignedBB.maxY, axisAlignedBB.minZ},
            {axisAlignedBB.maxX, axisAlignedBB.maxY, axisAlignedBB.maxZ},
            {axisAlignedBB.maxX, axisAlignedBB.minY, axisAlignedBB.maxZ},
            {axisAlignedBB.minX, axisAlignedBB.minY, axisAlignedBB.minZ},
            {axisAlignedBB.maxX, axisAlignedBB.minY, axisAlignedBB.minZ},
            {axisAlignedBB.maxX, axisAlignedBB.minY, axisAlignedBB.maxZ},
            {axisAlignedBB.minX, axisAlignedBB.minY, axisAlignedBB.maxZ},
            {axisAlignedBB.minX, axisAlignedBB.maxY, axisAlignedBB.minZ},
            {axisAlignedBB.minX, axisAlignedBB.maxY, axisAlignedBB.maxZ},
            {axisAlignedBB.maxX, axisAlignedBB.maxY, axisAlignedBB.maxZ},
            {axisAlignedBB.maxX, axisAlignedBB.maxY, axisAlignedBB.minZ}
         };

         for (double[] amounts2 : amounts) {
            worldRenderer.pos(amounts2[0], amounts2[1], amounts2[2]).color(red, green, blue, alpha).endVertex();
         }

         tessellator.draw();
      } finally {
         GL11.glPopMatrix();
         GL11.glPopAttrib();
      }
   }

   private static final class Pending {
      final Packet<?> packet;
      final long deadline;

      Pending(Packet<?> packet, long time) {
         this.packet = packet;
         this.deadline = time;
      }
   }
}
