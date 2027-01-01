package keystrokesmod.module.impl.combat.slinky;

import java.util.ArrayDeque;
import java.util.ArrayList;
import keystrokesmod.event.RightClickMouseEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorKeyBinding;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.combat.KillAura;
import keystrokesmod.module.impl.player.AutoBlockin;
import keystrokesmod.module.impl.player.Scaffold;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.utility.PacketUtils;
import keystrokesmod.utility.ReflectionUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import net.minecraft.world.World;
import org.lwjgl.input.Mouse;

public final class SlinkyAutoBlock {
   private static final double SEARCH_RANGE_SQ = 225.0;
   private static final float FOV_LIMIT_SQ = 4900.0F;
   private final Minecraft mc = Minecraft.getMinecraft();
   private final SlinkyRandom random = SlinkyRandom.SHARED;
   private final ArrayDeque<Packet<?>> heldPackets = new ArrayDeque<>();
   private boolean blocking;
   private boolean useKeyForced;
   private int reBlockCooldown;
   private int ticksHeld;
   private int ticksSinceTargetHit;
   private int lastTargetId;
   private boolean rightMouseRequired;
   private volatile int lagTicksLeft;
   private boolean fakeAnimationThisTick;
   private volatile boolean flushing;
   private World lastWorld;

   public void onTick(
      double amount,
      double amount2,
      double amount3,
      double amount4,
      double amount5,
      boolean flag,
      boolean flag2,
      boolean flag3,
      boolean flag4,
      boolean flag5,
      boolean flag6,
      boolean flag7,
      boolean flag8
   ) {
      if (this.mc.theWorld != this.lastWorld) {
         this.hardReset();
         this.lastWorld = this.mc.theWorld;
      }

      this.fakeAnimationThisTick = false;
      if (this.reBlockCooldown > 0) {
         this.reBlockCooldown--;
      }

      boolean flag9 = Utils.nullCheck() && !this.mc.thePlayer.isDead && this.mc.currentScreen == null && this.mc.inGameHasFocus;
      if (!flag9) {
         if (this.useKeyForced && this.mc.gameSettings != null) {
            IAccessorKeyBinding keyBindUseItem2 = (IAccessorKeyBinding)this.mc.gameSettings.keyBindUseItem;
            keyBindUseItem2.setPressedState(false);
            keyBindUseItem2.setPressTime(0);
            this.useKeyForced = false;
         }

         this.blocking = false;
         this.rightMouseRequired = false;
         this.stopLagging(this.mc.getNetHandler() != null && this.mc.theWorld != null);
         ReflectionUtils.setItemInUse(false);
      } else {
         int hurtTime2 = this.mc.thePlayer.hurtTime;
         boolean flag10 = Utils.holdingSword();
         this.rightMouseRequired = false;
         SlinkyAutoBlock.TargetResult targetResult = this.selectTarget(flag8);
         boolean flag11 = targetResult != null && targetResult.distSq < amount * amount;
         boolean flag12 = ModuleManager.killAura != null && ModuleManager.killAura.isEnabled() && !ModuleManager.killAura.isRequireMouseDown() && targetResult != null;
         boolean flag13 = Mouse.isButtonDown(0) || flag12;
         boolean flag14 = Mouse.isButtonDown(1);
         boolean flag15 = false;
         boolean flag16 = false;
         boolean flag17 = false;
         boolean flag18 = false;
         boolean flag19 = true;
         if (!flag10) {
            flag18 = this.useKeyForced;
            if (!flag18) {
               flag19 = false;
            }
         } else if ((!flag5 || flag13) && !this.isYielding()) {
            this.rightMouseRequired = flag6;
            if (flag6 != flag14) {
               flag18 = true;
            } else {
               flag15 = true;
               if (hurtTime2 == 0 && flag7) {
                  flag18 = true;
               } else if (hurtTime2 > this.randomRound((float)(amount2 / 50.0))) {
                  flag18 = true;
               } else {
                  flag18 = false;
               }
            }
         } else {
            flag18 = true;
         }

         if (flag19) {
            KeyBinding keyBindUseItem3 = this.mc.gameSettings.keyBindUseItem;
            if (!flag18) {
               ((IAccessorKeyBinding)keyBindUseItem3).setPressedState(this.blocking);
               flag16 = true;
               if (this.blocking) {
                  pressUseKey(keyBindUseItem3);
               }
            } else {
               ((IAccessorKeyBinding)keyBindUseItem3).setPressedState(!this.rightMouseRequired && Utils.isBindDown(keyBindUseItem3));
               flag16 = false;
            }

            this.useKeyForced = flag16;
            if (flag15 && flag3) {
               flag17 = !flag4 || flag11;
            }
         }

         this.fakeAnimationThisTick = flag17;
         if (hurtTime2 == 10) {
            this.reBlockCooldown = 0;
         }

         this.ticksSinceTargetHit++;
         boolean flag20 = false;
         if (this.ticksSinceTargetHit >= 10) {
            flag20 = this.mc.thePlayer.ticksExisted == this.mc.thePlayer.getLastAttackerTime() + 1;
            if (flag20) {
               this.ticksSinceTargetHit = 0;
            }
         }

         int index = targetResult != null ? targetResult.entity.getEntityId() : 0;
         if (index != this.lastTargetId) {
            this.lastTargetId = index;
            this.ticksSinceTargetHit = 0;
            flag20 = true;
         }

         if (this.lagTicksLeft > 0) {
            if (flag20 && flag) {
               this.stopLagging(true);
            } else {
               this.lagTicksLeft--;
               if (this.lagTicksLeft <= 0) {
                  this.stopLagging(true);
               }
            }

            if (flag2 && this.lagTicksLeft == 0) {
               this.reBlockCooldown = 0;
            }
         }

         if (this.blocking) {
            this.ticksHeld++;
            int index2 = this.randomRound((float)(amount3 / 50.0));
            if (!flag16 || this.ticksHeld >= index2) {
               IAccessorKeyBinding keyBindUseItem4 = (IAccessorKeyBinding)this.mc.gameSettings.keyBindUseItem;
               keyBindUseItem4.setPressedState(false);
               keyBindUseItem4.setPressTime(0);
               this.useKeyForced = true;
               if (this.random.chance((float)(amount4 / 100.0))) {
                  int index3 = this.randomRound((float)(amount5 / 50.0));
                  if (index3 > 0) {
                     this.lagTicksLeft = index3;
                  }
               }

               this.blocking = false;
            }
         } else if (flag16 && this.reBlockCooldown == 0 && flag11) {
            KeyBinding keyBindUseItem5 = this.mc.gameSettings.keyBindUseItem;
            ((IAccessorKeyBinding)keyBindUseItem5).setPressedState(true);
            pressUseKey(keyBindUseItem5);
            this.useKeyForced = true;
            this.blocking = true;
            this.reBlockCooldown = 10;
            this.ticksHeld = 0;
            this.stopLagging(true);
         }
      }
   }

   public void onRightClickMouse(RightClickMouseEvent rightClickMouseEvent) {
      if (!Utils.holdingSword()) {
         this.stopLagging(true);
      }

      if (this.rightMouseRequired && !this.blocking) {
         rightClickMouseEvent.setCanceled(true);
      }
   }

   public void onSendPacket(SendPacketEvent sendPacketEvent) {
      if (!this.flushing && !sendPacketEvent.isCanceled() && sendPacketEvent.getPacket() != null && this.lagTicksLeft > 0) {
         if (!(sendPacketEvent.getPacket() instanceof C00PacketKeepAlive)) {
            synchronized (this.heldPackets) {
               if (this.lagTicksLeft <= 0) {
                  return;
               }

               this.heldPackets.add(sendPacketEvent.getPacket());
            }

            sendPacketEvent.setCanceled(true);
         }
      }
   }

   private void stopLagging(boolean flag) {
      ArrayList<Packet> arrayList = null;
      synchronized (this.heldPackets) {
         this.lagTicksLeft = 0;
         if (!this.heldPackets.isEmpty()) {
            arrayList = new ArrayList<>(this.heldPackets);
            this.heldPackets.clear();
         }
      }

      if (flag && arrayList != null && this.mc.getNetHandler() != null && this.mc.getNetHandler().getNetworkManager().isChannelOpen()) {
         this.flushing = true;

         try {
            for (Packet packet : arrayList) {
               PacketUtils.sendPacketNoEvent(packet);
            }
         } finally {
            this.flushing = false;
         }
      }
   }

   public void disable() {
      if (this.useKeyForced && this.mc.gameSettings != null) {
         boolean flag = this.mc.currentScreen == null && this.mc.inGameHasFocus && Utils.isBindDown(this.mc.gameSettings.keyBindUseItem);
         ((IAccessorKeyBinding)this.mc.gameSettings.keyBindUseItem).setPressedState(flag);
         this.useKeyForced = false;
      }

      this.blocking = false;
      this.rightMouseRequired = false;
      this.fakeAnimationThisTick = false;
      this.stopLagging(true);
      ReflectionUtils.setItemInUse(false);
   }

   public void onGuiOpen() {
      if (this.useKeyForced && this.mc.gameSettings != null) {
         IAccessorKeyBinding keyBindUseItem2 = (IAccessorKeyBinding)this.mc.gameSettings.keyBindUseItem;
         keyBindUseItem2.setPressedState(false);
         keyBindUseItem2.setPressTime(0);
         this.useKeyForced = false;
      }

      this.blocking = false;
      this.rightMouseRequired = false;
      this.fakeAnimationThisTick = false;
      this.stopLagging(true);
      ReflectionUtils.setItemInUse(false);
   }

   public void hardReset() {
      this.stopLagging(false);
      this.blocking = false;
      this.useKeyForced = false;
      this.reBlockCooldown = 0;
      this.ticksHeld = 0;
      this.ticksSinceTargetHit = 0;
      this.lastTargetId = 0;
      this.rightMouseRequired = false;
      this.fakeAnimationThisTick = false;
      this.lastWorld = this.mc.theWorld;
      ReflectionUtils.setItemInUse(false);
   }

   public boolean isActive() {
      return this.blocking || this.lagTicksLeft > 0;
   }

   public boolean isLagging() {
      return this.lagTicksLeft > 0;
   }

   public boolean isFlushing() {
      return this.flushing;
   }

   public boolean isFakeAnimationThisTick() {
      return this.fakeAnimationThisTick;
   }

   private int randomRound(float value) {
      int index = (int)value;
      return index + (this.random.chance(value - index) ? 1 : 0);
   }

   private static void pressUseKey(KeyBinding keyBinding) {
      IAccessorKeyBinding iAccessorKeyBinding = (IAccessorKeyBinding)keyBinding;
      iAccessorKeyBinding.setPressTime(iAccessorKeyBinding.getPressTime() + 1);
   }

   private boolean isYielding() {
      if (ModuleManager.timerRange != null && ModuleManager.timerRange.frozenOrAdvancing()) {
         return true;
      }

      if (ModuleManager.bedAura != null && ModuleManager.bedAura.isActivelyMining()) {
         return true;
      }

      if (AutoBlockin.active) {
         return true;
      }

      Scaffold module = (Scaffold)ModuleManager.getModule(Scaffold.class);
      return Scaffold.active || module != null && (module.isEnabled() || module.isControllingUse());
   }

   private boolean isHostile(EntityPlayer entityPlayer, boolean flag) {
      return entityPlayer != null
         && entityPlayer != this.mc.thePlayer
         && entityPlayer.getHealth() > 0.0F
         && !entityPlayer.isDead
         && !AntiBot.isBot(entityPlayer)
         && !Utils.isFriended(entityPlayer)
         && (!flag || !Utils.isTeammate(entityPlayer));
   }

   private SlinkyAutoBlock.TargetResult selectTarget(boolean flag) {
      Vec3 vec3 = new Vec3(this.mc.thePlayer.posX, this.mc.thePlayer.posY + this.mc.thePlayer.getEyeHeight(), this.mc.thePlayer.posZ);
      MovingObjectPosition objectMouseOver2 = this.mc.objectMouseOver;
      if (objectMouseOver2 != null && objectMouseOver2.typeOfHit == MovingObjectType.ENTITY && objectMouseOver2.entityHit instanceof EntityOtherPlayerMP) {
         EntityPlayer entityHit2 = (EntityPlayer)objectMouseOver2.entityHit;
         if (this.isHostile(entityHit2, flag)) {
            return new SlinkyAutoBlock.TargetResult(entityHit2, SlinkyAutoClicker.boxDistance(vec3, entityHit2));
         }
      }

      if (ModuleManager.killAura != null
         && ModuleManager.killAura.isEnabled()
         && KillAura.target instanceof EntityPlayer
         && KillAura.target.worldObj == this.mc.theWorld) {
         EntityPlayer target2 = (EntityPlayer)KillAura.target;
         if (this.isHostile(target2, flag)) {
            return new SlinkyAutoBlock.TargetResult(target2, SlinkyAutoClicker.boxDistance(vec3, target2));
         }
      }

      if (ModuleManager.aimAssist != null) {
         EntityPlayer slinkyTarget = ModuleManager.aimAssist.getSlinkyTarget();
         if (slinkyTarget != null && slinkyTarget.worldObj == this.mc.theWorld && this.isHostile(slinkyTarget, flag)) {
            return new SlinkyAutoBlock.TargetResult(slinkyTarget, SlinkyAutoClicker.boxDistance(vec3, slinkyTarget));
         }
      }

      EntityPlayer entityPlayer = null;
      double amount = 225.0;

      for (EntityPlayer entityPlayer2 : this.mc.theWorld.playerEntities) {
         if (this.isHostile(entityPlayer2, flag) && !entityPlayer2.isPlayerSleeping()) {
            double amount2 = SlinkyAutoClicker.boxDistance(vec3, entityPlayer2);
            if (!(amount2 > amount)) {
               float[] values = SlinkyAimAssist.angles(vec3, new Vec3(entityPlayer2.posX, entityPlayer2.posY, entityPlayer2.posZ));
               float value = SlinkyAimAssist.wrap(values[0] - this.mc.thePlayer.rotationYaw);
               float value2 = values[1] - this.mc.thePlayer.rotationPitch;
               if (!(value * value + value2 * value2 > 4900.0F)) {
                  amount = amount2;
                  entityPlayer = entityPlayer2;
               }
            }
         }
      }

      return entityPlayer != null ? new SlinkyAutoBlock.TargetResult(entityPlayer, amount) : null;
   }

   private static final class TargetResult {
      final EntityPlayer entity;
      final double distSq;

      TargetResult(EntityPlayer entityPlayer, double amount) {
         this.entity = entityPlayer;
         this.distSq = amount;
      }
   }
}
