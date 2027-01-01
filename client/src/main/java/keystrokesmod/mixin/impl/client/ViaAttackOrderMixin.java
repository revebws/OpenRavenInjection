package keystrokesmod.mixin.impl.client;

import io.github.raveninjection.client.protocol.InClientVia;
import io.github.raveninjection.client.protocol.backend.viamcp.fixes.AttackOrder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Minecraft.class)
public abstract class ViaAttackOrderMixin {
   @Redirect(method = "clickMouse", require = 0, at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/client/entity/EntityPlayerSP;swingItem()V"))
   private void viaSwing0(EntityPlayerSP player) {
      if (!InClientVia.ready()) {
         player.swingItem();
      } else {
         AttackOrder.sendConditionalSwing(Minecraft.getMinecraft().objectMouseOver);
      }
   }

   @Redirect(method = "clickMouse", require = 0, at = @At(value = "INVOKE", ordinal = 1, target = "Lnet/minecraft/client/entity/EntityPlayerSP;swingItem()V"))
   private void viaSwing1(EntityPlayerSP player) {
      if (!InClientVia.ready()) {
         player.swingItem();
      } else {
         AttackOrder.sendConditionalSwing(Minecraft.getMinecraft().objectMouseOver);
      }
   }

   @Redirect(
      method = "clickMouse",
      require = 0,
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/multiplayer/PlayerControllerMP;attackEntity(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/entity/Entity;)V"
      )
   )
   private void viaAttack(PlayerControllerMP controller, EntityPlayer player, Entity target) {
      if (!InClientVia.ready()) {
         controller.attackEntity(player, target);
      } else {
         AttackOrder.sendFixedAttack(player, target);
      }
   }
}
