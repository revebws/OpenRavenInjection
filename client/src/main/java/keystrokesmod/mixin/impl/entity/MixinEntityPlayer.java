package keystrokesmod.mixin.impl.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.raveninjection.client.platform.NativeHooks;
import keystrokesmod.module.impl.combat.AttackSlowdown;
import keystrokesmod.utility.BlockAnimationUtils;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = EntityPlayer.class, priority = 900)
public abstract class MixinEntityPlayer extends EntityLivingBase {
   public MixinEntityPlayer(World p_i1594_1_) {
      super(p_i1594_1_);
   }

   @Shadow
   @Override
   public abstract ItemStack getHeldItem();

   @Inject(method = "attackTargetEntityWithCurrentItem", at = @At("HEAD"), cancellable = true)
   private void raven$attackEvent(Entity targetEntity, CallbackInfo ci) {
      if (!NativeHooks.onPlayerAttackTarget((EntityPlayer)(Object)this, targetEntity)) {
         ci.cancel();
      } else {
         AttackSlowdown.begin((EntityPlayer)(Object)this, targetEntity);
      }
   }

   @WrapOperation(
      method = "attackTargetEntityWithCurrentItem",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/EntityPlayer;setSprinting(Z)V")
   )
   private void raven$attackSprint(EntityPlayer player, boolean sprinting, Operation<Void> original) {
      if (AttackSlowdown.resetsSprint(player)) {
         original.call(new Object[]{player, sprinting});
      }
   }

   @Inject(method = "isBlocking", at = @At("RETURN"), cancellable = true)
   private void isBlocking(CallbackInfoReturnable<Boolean> cir) {
      if (!(Boolean)cir.getReturnValue() && BlockAnimationUtils.shouldForceBlockAnimation((EntityPlayer)(Object)this, this.getHeldItem())) {
         cir.setReturnValue(true);
      }
   }
}
