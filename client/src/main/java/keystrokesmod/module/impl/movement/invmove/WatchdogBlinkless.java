package keystrokesmod.module.impl.movement.invmove;

import java.util.ArrayDeque;
import java.util.Queue;
import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorC0DPacketCloseWindow;
import keystrokesmod.utility.IMinecraftInstance;
import keystrokesmod.utility.PacketUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.client.C0DPacketCloseWindow;
import net.minecraft.network.play.client.C0EPacketClickWindow;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.network.play.client.C0BPacketEntityAction.Action;
import net.minecraft.network.play.client.C16PacketClientStatus.EnumState;

public final class WatchdogBlinkless implements IMinecraftInstance {
   private final Queue<Packet<?>> clicks = new ArrayDeque<>();
   private boolean interacting;
   private EntityPlayerSP player;
   private WorldClient world;

   private boolean session() {
      if (!Utils.nullCheck()) {
         this.clear();
         return false;
      }

      if (this.player != mc.thePlayer || this.world != mc.theWorld) {
         this.clear();
         this.player = mc.thePlayer;
         this.world = mc.theWorld;
      }

      return true;
   }

   public void tick(boolean allowInventory, boolean moveInScreen, boolean overrideSneak) {
      if (this.session()) {
         if (moveInScreen) {
            this.restoreKeys(overrideSneak);
         }

         if (allowInventory
            && mc.currentScreen instanceof GuiInventory
            && !this.player.isUsingItem()
            && !this.pendingInteraction()
            && this.player.ticksExisted % 4 == 1) {
            PacketUtils.sendPacketNoEvent(new C0DPacketCloseWindow(this.player.inventoryContainer.windowId));
         }
      }
   }

   public void input(boolean allowInventory, boolean moveInScreen, boolean overrideSneak, PrePlayerInputEvent event) {
      if (this.session()) {
         if (allowInventory && mc.currentScreen instanceof GuiInventory && this.pendingInteraction()) {
            if (!this.interacting) {
               this.interacting = true;
               this.stopSprint();
            }

            event.setSprintPressed(false);
            this.player.setSprinting(false);
         } else if (this.clicks.isEmpty()) {
            this.interacting = false;
         }

         if (moveInScreen) {
            this.restoreKeys(overrideSneak);
            if (overrideSneak) {
               event.setSneak(false);
            }
         }

         if (this.interacting) {
            event.setSprintPressed(false);
         }
      }
   }

   public boolean suppressSprint() {
      return this.interacting;
   }

   public void send(boolean allowInventory, SendPacketEvent event) {
      if (this.session() && !event.isCanceled()) {
         Packet<?> packet = event.getPacket();
         if (allowInventory && packet instanceof C16PacketClientStatus && ((C16PacketClientStatus)packet).getStatus() == EnumState.OPEN_INVENTORY_ACHIEVEMENT) {
            event.setCanceled(true);
         } else if (this.interacting && packet instanceof C0BPacketEntityAction && ((C0BPacketEntityAction)packet).getAction() == Action.START_SPRINTING) {
            event.setCanceled(true);
            this.player.setSprinting(false);
         } else if (packet instanceof C0DPacketCloseWindow
            && ((IAccessorC0DPacketCloseWindow)packet).raveninjection$getWindowId() == this.player.inventoryContainer.windowId) {
            if (!(mc.currentScreen instanceof GuiInventory) || !this.interacting && this.clicks.isEmpty()) {
               if (!this.clicks.isEmpty()) {
                  this.flush();
               }

               this.interacting = false;
            } else {
               event.setCanceled(true);
            }
         } else if (packet instanceof C0EPacketClickWindow click) {
            if (click.getWindowId() == this.player.inventoryContainer.windowId) {
               if (click.getMode() != 5) {
                  if (!this.interacting && (click.getMode() == 1 || click.getMode() == 2 || click.getMode() == 4)) {
                     this.player.sendQueue.addToSendQueue(new C0DPacketCloseWindow(click.getWindowId()));
                  }
               } else {
                  int stage = click.getUsedButton() & 3;
                  if (this.interacting || stage == 0) {
                     if (this.interacting || allowInventory && mc.currentScreen instanceof GuiInventory) {
                        if (stage == 0) {
                           this.clicks.clear();
                           this.interacting = true;
                           this.stopSprint();
                        }

                        event.setCanceled(true);
                        this.clicks.add(click);
                        if (stage == 2) {
                           this.flush();
                           this.interacting = this.carrying();
                        }
                     }
                  }
               }
            }
         }
      }
   }

   public void disable() {
      if (this.player == mc.thePlayer && this.world == mc.theWorld && Utils.nullCheck() && !this.clicks.isEmpty()) {
         this.flush();
      }

      if (this.player != null) {
         this.restoreKeys(false);
      }

      this.clear();
   }

   private boolean carrying() {
      return this.player.inventory.getItemStack() != null;
   }

   private boolean pendingInteraction() {
      return this.carrying() || !this.clicks.isEmpty();
   }

   private void stopSprint() {
      this.player.setSprinting(false);
      PacketUtils.sendPacketNoEvent(new C0BPacketEntityAction(this.player, Action.STOP_SPRINTING));
   }

   private void flush() {
      this.stopSprint();

      Packet<?> packet;
      while ((packet = this.clicks.poll()) != null) {
         PacketUtils.sendPacketNoEvent(packet);
      }
   }

   private void restoreKeys(boolean overrideSneak) {
      for (KeyBinding binding : mc.gameSettings.keyBindings) {
         KeyBinding.setKeyBindState(binding.getKeyCode(), Utils.isBindDown(binding));
      }

      if (overrideSneak) {
         KeyBinding.setKeyBindState(mc.gameSettings.keyBindSneak.getKeyCode(), false);
      }
   }

   private void clear() {
      this.clicks.clear();
      this.interacting = false;
      this.player = null;
      this.world = null;
   }
}
