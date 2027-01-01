package keystrokesmod.mixin.impl.network;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.raveninjection.client.event.NativeEvents;
import keystrokesmod.event.PlayerTeleportEvent;
import keystrokesmod.event.PreEntityVelocityEvent;
import keystrokesmod.event.PreExplosionPacketEvent;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.combat.Displace;
import keystrokesmod.module.impl.player.Scaffold;
import keystrokesmod.utility.astralis.HypixelServerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraft.network.play.server.S3FPacketCustomPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetHandlerPlayClient.class)
public class MixinNetHandlerPlayClient {
   @Inject(method = "handleCustomPayload", at = @At("HEAD"))
   private void raveninjection$hypixelLocation(S3FPacketCustomPayload packet, CallbackInfo ci) {
      Minecraft client = Minecraft.getMinecraft();
      if (client.isCallingFromMinecraftThread() && client.getNetHandler() == (Object)this) {
         HypixelServerContext.INSTANCE.payload(packet);
      }
   }

   @WrapOperation(
      method = "handleHeldItemChange",
      at = @At(value = "FIELD", target = "Lnet/minecraft/entity/player/InventoryPlayer;currentItem:I", opcode = 181)
   )
   private void raveninjection$visibleSlot(InventoryPlayer inventory, int slot, Operation<Void> original) {
      if (!Scaffold.retainVisibleSlot(slot)) {
         original.call(new Object[]{inventory, slot});
      }
   }

   @Inject(method = "handlePlayerPosLook", at = @At("HEAD"))
   public void handlePlayerPosLookPre(S08PacketPlayerPosLook packetIn, CallbackInfo ci) {
      PlayerTeleportEvent e = new PlayerTeleportEvent(packetIn);
      NativeEvents.EVENT_BUS.post(e);
      if (e.isCanceled()) {
         ci.cancel();
      }
   }

   @Inject(method = "handlePlayerPosLook", at = @At("RETURN"))
   public void handlePlayerPosLook(S08PacketPlayerPosLook packetIn, CallbackInfo ci) {
      ModuleManager.noRotate.handlePlayerPosLook(packetIn);
   }

   @Inject(method = "handleEntityVelocity", at = @At("HEAD"), cancellable = true)
   public void handleEntityVelocityInjection(S12PacketEntityVelocity packet, CallbackInfo ci) {
      PreEntityVelocityEvent preEntityVelocityEvent = new PreEntityVelocityEvent(packet);
      NativeEvents.EVENT_BUS.post(preEntityVelocityEvent);
      if (preEntityVelocityEvent.isCanceled()) {
         ci.cancel();
      }
   }

   @Inject(method = "handleEntityVelocity", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;setVelocity(DDD)V", shift = Shift.AFTER))
   private void onEntityVelocityApplied(S12PacketEntityVelocity packet, CallbackInfo ci) {
      if (ModuleManager.velocity != null) {
         ModuleManager.velocity.onEntityVelocityApplied(packet);
      }
   }

   @Inject(method = "handleEntityStatus", at = @At("RETURN"))
   private void onEntityStatusApplied(S19PacketEntityStatus packet, CallbackInfo ci) {
      Minecraft client = Minecraft.getMinecraft();
      Displace displace = ModuleManager.displace;
      if (packet.getOpCode() == 2 && displace != null && client.theWorld != null && client.getNetHandler() == (Object)this) {
         displace.onEntityHurt(packet.getEntity(client.theWorld));
      }
   }

   @Inject(method = "handleExplosion", at = @At("HEAD"), cancellable = true)
   public void handleExplosionInjection(S27PacketExplosion packet, CallbackInfo ci) {
      PreExplosionPacketEvent event = new PreExplosionPacketEvent(packet);
      NativeEvents.EVENT_BUS.post(event);
      if (event.isCanceled()) {
         ci.cancel();
      }
   }
}
