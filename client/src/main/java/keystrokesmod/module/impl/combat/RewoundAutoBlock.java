package keystrokesmod.module.impl.combat;

import keystrokesmod.utility.ReflectionUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.client.C02PacketUseEntity.Action;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;

public final class RewoundAutoBlock {
   private boolean blocking;
   private boolean eligible;
   private int sinceAttack;

   public void enable() {
      this.blocking = this.eligible = false;
      this.sinceAttack = 0;
   }

   public void disable() {
      this.release();
      this.eligible = false;
      this.sinceAttack = 0;
   }

   public void conditions(boolean eligible) {
      this.eligible = eligible;
      if (!eligible) {
         this.release();
      }
   }

   public void motion() {
      if (this.sinceAttack < Integer.MAX_VALUE) {
         this.sinceAttack++;
      }

      if (this.eligible && this.sinceAttack == 1) {
         EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
         if (player != null && player.sendQueue != null && player.getHeldItem() != null) {
            player.sendQueue.addToSendQueue(new C08PacketPlayerBlockPlacement(player.getHeldItem()));
            this.blocking = true;
         }
      }
   }

   public void packet(Packet<?> packet) {
      if (packet instanceof C02PacketUseEntity use && use.getAction() == Action.ATTACK) {
         this.sinceAttack = 0;
      }

      if (packet instanceof C09PacketHeldItemChange) {
         this.blocking = false;
         this.eligible = false;
      }

      if (packet instanceof C07PacketPlayerDigging dig && dig.getStatus() == net.minecraft.network.play.client.C07PacketPlayerDigging.Action.RELEASE_USE_ITEM) {
         this.blocking = false;
      }
   }

   public void animation(boolean enabled) {
      ReflectionUtils.setItemInUse(enabled && this.eligible && this.blocking);
   }

   public boolean eligible() {
      return this.eligible;
   }

   public boolean blocking() {
      return this.blocking;
   }

   private void release() {
      if (this.blocking) {
         this.blocking = false;
         Minecraft mc = Minecraft.getMinecraft();
         if (mc.getNetHandler() != null) {
            mc.getNetHandler()
               .addToSendQueue(
                  new C07PacketPlayerDigging(net.minecraft.network.play.client.C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN)
               );
         }

         ReflectionUtils.setItemInUse(false);
      }
   }
}
