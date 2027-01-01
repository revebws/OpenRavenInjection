package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import java.util.ArrayList;
import java.util.List;
import keystrokesmod.event.PostMotionEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.utility.PacketUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S01PacketJoinGame;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S32PacketConfirmTransaction;
import net.minecraft.network.play.server.S40PacketDisconnect;

public class VelocityBuffer extends Module {
   private final ButtonSetting renderTimer;
   private final int color = -3079935;
   private final List<Packet<?>> packets = new ArrayList<>();
   public volatile boolean delaying = false;
   private int timeout = 0;
   private volatile boolean s08;

   public VelocityBuffer() {
      super("VelocityBuffer", category.player);
      this.registerSetting(this.renderTimer = new ButtonSetting("Render Timer", false));
   }

   @Override
   public void onDisable() {
      this.flush();
   }

   @SubscribeEvent
   public void onWorldUnload(Unload unload) {
      synchronized (this.packets) {
         this.packets.clear();
      }

      this.delaying = false;
      this.timeout = 0;
      this.s08 = false;
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onReceivePacket(ReceivePacketEvent receivePacketEvent) {
      if (!receivePacketEvent.isCanceled() && Utils.nullCheck()) {
         Packet packet = receivePacketEvent.getPacket();
         if (!(packet instanceof S01PacketJoinGame) && !(packet instanceof S07PacketRespawn) && !(packet instanceof S40PacketDisconnect)) {
            if (!this.delaying && packet instanceof S08PacketPlayerPosLook) {
               this.s08 = true;
            }

            if (packet instanceof S12PacketEntityVelocity && ((S12PacketEntityVelocity)packet).getEntityID() == mc.thePlayer.getEntityId()) {
               if (this.s08) {
                  this.s08 = false;
                  return;
               }

               this.delaying = true;
            }

            if (this.delaying
               && (packet instanceof S12PacketEntityVelocity || packet instanceof S32PacketConfirmTransaction || packet instanceof S08PacketPlayerPosLook)) {
               synchronized (this.packets) {
                  this.packets.add(packet);
               }

               receivePacketEvent.setCanceled(true);
            }
         } else {
            synchronized (this.packets) {
               this.packets.clear();
            }

            this.delaying = false;
            this.s08 = false;
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.NORMAL)
   public void onPostMotion(PostMotionEvent postMotionEvent) {
      if (this.delaying && ++this.timeout >= 300) {
         this.flush();
         Utils.sendMessage("&cVelocityBuffer timed out.");
      }

      this.s08 = false;
   }

   @SubscribeEvent
   public void onRenderTick(RenderTickEvent renderTickEvent) {
      if (Utils.nullCheck() && this.timeout != 0 && this.renderTimer.isToggled() && renderTickEvent.phase == Phase.END && mc.currentScreen == null) {
         this.ticksTimer(this.timeout);
      }
   }

   private void ticksTimer(int index) {
      int index2 = index < 10 ? 4 : (index < 100 ? 7 : (index < 1000 ? 10 : 13));
      String text = String.valueOf(index);
      int stringWidth = mc.fontRendererObj.getStringWidth(text);
      ScaledResolution scaledResolution = new ScaledResolution(mc);
      float value = 8.0F;
      if (ModuleManager.blink != null && ModuleManager.blink.isEnabled()) {
         value = 18.0F;
      }

      mc.fontRendererObj.drawString(text, scaledResolution.getScaledWidth() / 2 - stringWidth + index2, scaledResolution.getScaledHeight() / 2 + value, -3079935, true);
   }

   public void flush() {
      ArrayList<Packet> arrayList;
      synchronized (this.packets) {
         arrayList = new ArrayList<>(this.packets);
         this.packets.clear();
      }

      if (mc.getNetHandler() != null && mc.getNetHandler().getNetworkManager().isChannelOpen()) {
         for (Packet packet : arrayList) {
            PacketUtils.receivePacketNoEvent(packet);
         }
      }

      this.delaying = false;
      this.timeout = 0;
   }
}
