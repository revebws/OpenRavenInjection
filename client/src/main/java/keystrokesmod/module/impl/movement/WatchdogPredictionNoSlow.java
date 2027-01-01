package keystrokesmod.module.impl.movement;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import keystrokesmod.event.ClientRotationEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.lag.api.EnumLagDirection;
import keystrokesmod.lag.handler.AbstractFastTrackProvider;
import keystrokesmod.lag.queue.node.impl.PacketLagNode;
import keystrokesmod.mixin.impl.accessor.IAccessorKeyBinding;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.combat.KillAura;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RiseRotationMath;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.scaffold.ScaffoldSupport;
import keystrokesmod.utility.scaffold.ScaffoldSupport.PlayerUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import net.minecraft.network.play.client.C07PacketPlayerDigging.Action;
import net.minecraft.network.play.server.S1CPacketEntityMetadata;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;

final class WatchdogPredictionNoSlow {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static final AbstractFastTrackProvider REPLAY = new AbstractFastTrackProvider() {
      @Override
      public void forPacket(Packet<?> packet) {
      }
   };
   private final List<Setting> settings = new ArrayList<>();
   final SliderSetting maxPingSpoof;
   final SliderSetting finishEating;
   final ButtonSetting nonBlinkSpeed;
   final ButtonSetting food;
   final ButtonSetting potion;
   final ButtonSetting sword;
   final ButtonSetting bow;
   private final Object lock = new Object();
   private ArrayDeque<PacketLagNode> packets = new ArrayDeque<>();
   private volatile long bufferUntil;
   private EntityPlayerSP player;
   private boolean wasUsing;
   private boolean rotate;
   private int usingTicks;
   private int groundTicks;
   private int lastGroundTick = Integer.MIN_VALUE;
   private int lastUseTick = Integer.MIN_VALUE;
   private final float[] aim = new float[2];

   WatchdogPredictionNoSlow(NoSlow owner) {
      GroupSetting group = this.add(owner, new GroupSetting("Watchdog"));
      this.maxPingSpoof = this.add(owner, new SliderSetting(group, "Max Ping Spoof", 8.0, 0.0, 30.0, 1.0));
      this.finishEating = this.add(owner, new SliderSetting(group, "When to finish eating", 30.0, 20.0, 36.0, 1.0));
      this.nonBlinkSpeed = this.add(owner, new ButtonSetting(group, "Non-Blink Speed Bypass", true));
      this.food = this.add(owner, new ButtonSetting(group, "Food", false));
      this.potion = this.add(owner, new ButtonSetting(group, "Potion", false));
      this.sword = this.add(owner, new ButtonSetting(group, "Sword", false));
      this.bow = this.add(owner, new ButtonSetting(group, "Bow", false));
   }

   private <T extends Setting> T add(NoSlow owner, T setting) {
      this.settings.add(setting);
      owner.registerSetting(setting);
      return setting;
   }

   void visible(NoSlow owner, boolean visible) {
      for (Setting setting : this.settings) {
         setting.setVisible(visible, owner);
      }
   }

   void update() {
      if (!Utils.nullCheck()) {
         this.reset(false);
      } else {
         if (this.player != mc.thePlayer) {
            this.reset(false);
            this.player = mc.thePlayer;
            this.groundTicks = this.player.onGround ? (int)PlayerUtils.groundTicks : 0;
         }

         int tick = this.player.ticksExisted;
         if (this.lastGroundTick != tick) {
            this.lastGroundTick = tick;
            this.groundTicks = this.player.onGround ? this.groundTicks + 1 : 0;
         }

         if (this.bufferUntil != 0L && System.currentTimeMillis() >= this.bufferUntil) {
            this.flush();
         }

         this.releaseExpired();
         ItemStack held = this.player.getHeldItem();
         boolean aura = ModuleManager.killAura != null && ModuleManager.killAura.isEnabled() && KillAura.target != null;
         this.rotate = !aura
            && (!this.player.onGround || this.groundTicks > 2)
            && !Utils.isBindDown(mc.gameSettings.keyBindLeft)
            && !Utils.isBindDown(mc.gameSettings.keyBindRight)
            && !ScaffoldSupport.sinceSetbackTicks(5)
            && this.player.ticksExisted > 5
            && this.player.isUsingItem()
            && held != null
            && !(held.getItem() instanceof ItemSword)
            && !(held.getItem() instanceof ItemBow);
         if (this.rotate) {
            this.computeRotations(RotationUtils.serverRotations[0], RotationUtils.serverRotations[1]);
            RotationHelper.get().claimRotations(this, this.aim[0], this.aim[1], true);
         } else {
            RotationHelper.get().releaseRotations(this);
         }
      }
   }

   void motion(PreMotionEvent event) {
      if (!Utils.nullCheck()) {
         this.reset(false);
      } else {
         if (this.player != mc.thePlayer) {
            this.reset(false);
            this.player = mc.thePlayer;
         }

         ItemStack held = this.player.getHeldItem();
         if (held == null) {
            this.reset(true);
         } else {
            if (this.player.isUsingItem()) {
               if (this.lastUseTick != this.player.ticksExisted) {
                  this.lastUseTick = this.player.ticksExisted;
                  if (this.isBufferedItem(held)) {
                     this.usingTicks++;
                  }
               }

               if (this.isBufferedItem(held) && this.usingTicks > this.maxPingSpoof.getInput()) {
                  this.bufferUntil = System.currentTimeMillis() + 100L;
               }

               this.wasUsing = true;
            } else if (this.wasUsing) {
               this.usingTicks = 0;
               this.wasUsing = false;
               this.flush();
            }

            if (this.usingTicks > this.finishEating.getInput()) {
               ((IAccessorKeyBinding)mc.gameSettings.keyBindUseItem).setPressedState(false);
            }
         }
      }
   }

   void sprint() {
      if (Utils.nullCheck()
         && mc.thePlayer.isUsingItem()
         && mc.thePlayer.moveForward > 0.0F
         && this.nonBlinkSpeed.isToggled()
         && this.usingTicks <= this.maxPingSpoof.getInput()) {
         mc.thePlayer.setSprinting(true);
      }
   }

   private boolean isBufferedItem(ItemStack held) {
      Item item = held.getItem();
      return item instanceof ItemFood && this.food.isToggled() && this.player.isEating()
         || item instanceof ItemBow && this.bow.isToggled()
         || item instanceof ItemPotion && !ItemPotion.isSplash(held.getItemDamage()) && this.potion.isToggled() && this.player.isEating();
   }

   float slowdown() {
      if (Utils.nullCheck() && mc.thePlayer.isUsingItem() && mc.thePlayer.getHeldItem() != null) {
         Item item = mc.thePlayer.getHeldItem().getItem();
         if (item instanceof ItemSword && this.sword.isToggled()) {
            if (!NoSlow.isSwapAutoBlockActive()) {
               mc.thePlayer.sendQueue.addToSendQueue(new C07PacketPlayerDigging(Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
               mc.thePlayer.sendQueue.addToSendQueue(new C08PacketPlayerBlockPlacement(mc.thePlayer.getHeldItem()));
            }

            return 1.0F;
         } else {
            return !(this.usingTicks > this.maxPingSpoof.getInput())
                  || (!(item instanceof ItemFood) || !this.food.isToggled())
                     && (!(item instanceof ItemPotion) || !this.potion.isToggled())
                     && (!(item instanceof ItemBow) || !this.bow.isToggled())
               ? 0.2F
               : 1.0F;
         }
      } else {
         return 0.2F;
      }
   }

   void rotations(ClientRotationEvent event) {
      if (this.rotate && Utils.nullCheck()) {
         float yaw = event.yaw == null ? RotationUtils.serverRotations[0] : event.yaw;
         float pitch = event.pitch == null ? RotationUtils.serverRotations[1] : event.pitch;
         this.computeRotations(yaw, pitch);
         event.claimExactRotations(this.aim[0], this.aim[1], true, this);
      }
   }

   void input(PrePlayerInputEvent event) {
      if (this.rotate && Utils.nullCheck() && RotationHelper.get().ownsRotations(this)) {
         RotationHelper.correctInput(event, mc.thePlayer.rotationYaw, RotationHelper.get().getServerYaw());
      }
   }

   private void computeRotations(float yaw, float pitch) {
      RiseRotationMath.smooth(
         mc.thePlayer.rotationYaw + 45.0F,
         mc.thePlayer.rotationPitch,
         yaw,
         pitch,
         10.0,
         mc.thePlayer.rotationYaw,
         mc.thePlayer.rotationPitch,
         mc.gameSettings.mouseSensitivity,
         this.aim
      );
   }

   boolean buffer(Packet<?> packet, EnumLagDirection direction) {
      if (!NoSlow.isSwapAutoBlockActive() && this.bufferUntil != 0L && System.currentTimeMillis() < this.bufferUntil) {
         boolean eligible = direction == EnumLagDirection.OUTBOUND
            ? packet instanceof C03PacketPlayer
               || packet instanceof C0APacketAnimation
               || packet instanceof C00PacketKeepAlive
               || packet instanceof C0FPacketConfirmTransaction
            : packet instanceof S1CPacketEntityMetadata;
         if (!eligible) {
            return false;
         }

         synchronized (this.lock) {
            if (this.bufferUntil != 0L && System.currentTimeMillis() < this.bufferUntil) {
               this.packets.addLast(new PacketLagNode(packet, direction));
               return true;
            } else {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   void teleport() {
      ScaffoldSupport.recordSetback();
   }

   void reset(boolean release) {
      RotationHelper.get().releaseRotations(this);
      if (release) {
         this.flush();
      } else {
         synchronized (this.lock) {
            this.bufferUntil = 0L;
            this.packets.clear();
         }
      }

      this.player = null;
      this.wasUsing = this.rotate = false;
      this.usingTicks = this.groundTicks = 0;
      this.lastGroundTick = this.lastUseTick = Integer.MIN_VALUE;
   }

   private void flush() {
      ArrayDeque<PacketLagNode> pending;
      synchronized (this.lock) {
         this.bufferUntil = 0L;
         if (this.packets.isEmpty()) {
            return;
         }

         pending = this.packets;
         this.packets = new ArrayDeque<>();
      }

      for (PacketLagNode packet : pending) {
         packet.goThrough(REPLAY);
      }
   }

   private void releaseExpired() {
      long oldest = System.currentTimeMillis() - 30000L;
      List<PacketLagNode> expired = null;
      synchronized (this.lock) {
         for (; !this.packets.isEmpty() && this.packets.peekFirst().getQueuedAtMs() < oldest; expired.add(this.packets.removeFirst())) {
            if (expired == null) {
               expired = new ArrayList<>();
            }
         }
      }

      if (expired != null) {
         for (PacketLagNode packet : expired) {
            packet.goThrough(REPLAY);
         }
      }
   }
}
