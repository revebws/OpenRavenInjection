package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import io.github.raveninjection.client.event.game.MouseEvent;
import io.github.raveninjection.client.event.game.TickEvent;
import io.github.raveninjection.client.platform.NativeSymbols;
import java.util.HashMap;
import java.util.Map;
import keystrokesmod.event.KeyEvent;
import keystrokesmod.event.PostMotionEvent;
import keystrokesmod.event.PostPlayerInputEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.player.autoplace.TellyScript;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.script.model.Entity;
import keystrokesmod.script.model.PlayerState;
import keystrokesmod.script.packet.clientbound.SPacket;
import keystrokesmod.script.packet.serverbound.CPacket;
import keystrokesmod.script.packet.serverbound.PacketHandler;
import keystrokesmod.utility.Utils;

public class AutoPlace extends Module {
   private final Map<String, ButtonSetting> buttons = new HashMap<>();
   private final Map<String, SliderSetting> sliders = new HashMap<>();
   private final TellyScript telly;

   public AutoPlace() {
      super("AutoPlace", category.player);
      this.button("Telly", false);
      this.button("Speed Telly", false);
      SliderSetting sliderSetting = new SliderSetting("randomization", 0.0, 0.0, 1.0, 0.01);
      this.registerSetting(sliderSetting);
      this.sliders.put("randomization", sliderSetting);
      this.button("Diagonal Speed Telly", false);
      this.button("Real View", true);
      this.button("Debug", false);
      this.telly = new TellyScript(this);
   }

   private void button(String text, boolean flag) {
      ButtonSetting buttonSetting = new ButtonSetting(text, flag);
      this.registerSetting(buttonSetting);
      this.buttons.put(text, buttonSetting);
   }

   public boolean button(String text) {
      ButtonSetting buttonSetting = this.buttons.get(text);
      return buttonSetting != null && buttonSetting.isToggled();
   }

   public double slider(String text) {
      SliderSetting sliderSetting = this.sliders.get(text);
      return sliderSetting == null ? 0.0 : sliderSetting.getInput();
   }

   @Override
   public void onEnable() {
      this.telly.onEnable();
   }

   @Override
   public void onDisable() {
      this.telly.onDisable();
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onSendPacket(SendPacketEvent sendPacketEvent) {
      if (!sendPacketEvent.isCanceled()
         && sendPacketEvent.getPacket() != null
         && !NativeSymbols.simpleName(sendPacketEvent.getPacket().getClass()).startsWith("S")) {
         CPacket packet = PacketHandler.convertServerBound(sendPacketEvent.getPacket());
         if (packet != null && !this.telly.onPacketSent(packet)) {
            sendPacketEvent.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onReceivePacket(ReceivePacketEvent receivePacketEvent) {
      if (!receivePacketEvent.isCanceled() && receivePacketEvent.getPacket() != null) {
         SPacket packet = PacketHandler.convertClientBound(receivePacketEvent.getPacket());
         if (packet != null && !this.telly.onPacketReceived(packet)) {
            receivePacketEvent.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onKey(KeyEvent keyEvent) {
      if (!keyEvent.isCanceled()) {
         this.telly.onKey(keyEvent.keyName, keyEvent.keyCode, keyEvent.state, keyEvent.inGui);
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onMouse(MouseEvent mouseEvent) {
      if (mouseEvent.button != -1 || mouseEvent.dwheel != 0) {
         boolean flag = mouseEvent.button == -1 ? mouseEvent.dwheel > 0 : mouseEvent.buttonstate;
         if (!this.telly.onMouse(mouseEvent.button, flag, mouseEvent.x, mouseEvent.y)) {
            mouseEvent.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onPreUpdate(PreUpdateEvent preUpdateEvent) {
      this.telly.onPreUpdate();
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onPostPlayerInput(PostPlayerInputEvent postPlayerInputEvent) {
      this.telly.onPostPlayerInput();
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onPreMotion(PreMotionEvent preMotionEvent) {
      PlayerState playerState = new PlayerState(preMotionEvent, (byte)0);
      this.telly.onPreMotion(playerState);
      if (!preMotionEvent.isEquals(playerState)) {
         if (preMotionEvent.getYaw() != playerState.yaw) {
            preMotionEvent.setYaw(playerState.yaw);
         }

         preMotionEvent.setPitch(playerState.pitch);
         preMotionEvent.setPosX(playerState.x);
         preMotionEvent.setPosY(playerState.y);
         preMotionEvent.setPosZ(playerState.z);
         preMotionEvent.setOnGround(playerState.onGround);
         preMotionEvent.setSprinting(playerState.isSprinting);
         preMotionEvent.setSneaking(playerState.isSneaking);
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onPostMotion(PostMotionEvent postMotionEvent) {
      this.telly.onPostMotion();
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onRenderTick(TickEvent.RenderTickEvent renderTickEvent) {
      if (renderTickEvent.phase == TickEvent.Phase.END && Utils.nullCheck()) {
         this.telly.onRenderTick(renderTickEvent.renderTickTime);
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onWorldJoin(EntityJoinWorldEvent entityJoinWorldEvent) {
      if (entityJoinWorldEvent.entity != null) {
         this.telly.onWorldJoin(Entity.convert(entityJoinWorldEvent.entity));
      }
   }
}
