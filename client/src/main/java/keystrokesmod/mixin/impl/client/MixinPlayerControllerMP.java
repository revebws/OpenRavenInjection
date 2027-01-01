package keystrokesmod.mixin.impl.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.raveninjection.client.event.NativeEvents;
import keystrokesmod.event.AttackEvent;
import keystrokesmod.event.UseItemEvent;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.movement.Timer;
import keystrokesmod.module.impl.player.BedAura;
import keystrokesmod.module.impl.player.BetterDefense;
import keystrokesmod.module.impl.player.FastMine;
import keystrokesmod.module.impl.player.Scaffold;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerControllerMP.class)
public class MixinPlayerControllerMP {
   @Shadow
   private int blockHitDelay;
   @Unique
   private IBlockState raven$fastMineTargetState;

   @Inject(
      method = "onPlayerRightClick",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/item/ItemBlock;canPlaceBlockOnSide(Lnet/minecraft/world/World;Lnet/minecraft/util/BlockPos;Lnet/minecraft/util/EnumFacing;Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/item/ItemStack;)Z"
      ),
      cancellable = true
   )
   private void raveninjection$betterDefense(
      EntityPlayerSP player, WorldClient world, ItemStack stack, BlockPos pos, EnumFacing face, Vec3 hit, CallbackInfoReturnable<Boolean> cir
   ) {
      BetterDefense module = ModuleManager.betterDefense;
      if (module != null && module.shouldBlockPlacement(world, stack, pos, face)) {
         cir.setReturnValue(false);
      }
   }

   @ModifyExpressionValue(method = "syncCurrentPlayItem", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/player/InventoryPlayer;currentItem:I"))
   private int raveninjection$scaffoldServerSlot(int original) {
      return Scaffold.serverSlot(original);
   }

   @ModifyExpressionValue(
      method = {"onPlayerRightClick", "sendUseItem"},
      at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/InventoryPlayer;getCurrentItem()Lnet/minecraft/item/ItemStack;")
   )
   private ItemStack raveninjection$scaffoldPacketItem(ItemStack original) {
      return Scaffold.serverHeldItem(original);
   }

   @ModifyVariable(method = "onPlayerRightClick", at = @At("HEAD"), argsOnly = true)
   private ItemStack raveninjection$scaffoldPlacementItem(ItemStack original) {
      return Scaffold.serverHeldItem(original);
   }

   @ModifyVariable(method = "sendUseItem", at = @At("HEAD"), argsOnly = true)
   private ItemStack raveninjection$scaffoldUseItem(ItemStack original) {
      return Scaffold.serverHeldItem(original);
   }

   @Inject(method = {"clickBlock", "onPlayerDamageBlock"}, at = @At("HEAD"))
   private void raven$fastMineCaptureTargetState(BlockPos pos, EnumFacing face, CallbackInfoReturnable<Boolean> cir) {
      World world = Minecraft.getMinecraft().theWorld;
      this.raven$fastMineTargetState = world == null ? null : world.getBlockState(pos);
   }

   @Inject(
      method = "sendUseItem(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/world/World;Lnet/minecraft/item/ItemStack;)Z",
      at = @At("HEAD"),
      cancellable = true
   )
   public void injectUseItemEvent(EntityPlayer p_sendUseItem_1_, World p_sendUseItem_2_, ItemStack p_sendUseItem_3_, CallbackInfoReturnable<Boolean> ci) {
      if (!Timer.shouldProcessPlayerActions()) {
         ci.setReturnValue(false);
      } else {
         UseItemEvent event = new UseItemEvent(p_sendUseItem_3_);
         NativeEvents.EVENT_BUS.post(event);
         if (event.isCanceled()) {
            ci.setReturnValue(false);
         }
      }
   }

   @Inject(method = "attackEntity", at = @At("HEAD"), cancellable = true)
   private void injectAttackEntity(EntityPlayer playerIn, Entity targetEntity, CallbackInfo callbackInfo) {
      if (!Timer.shouldProcessPlayerActions()) {
         callbackInfo.cancel();
      } else {
         AttackEvent event = new AttackEvent(targetEntity, playerIn, true);
         NativeEvents.EVENT_BUS.post(event);
         if (event.isCanceled()) {
            callbackInfo.cancel();
         }
      }
   }

   @Redirect(
      method = "onPlayerDamageBlock",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/block/Block;getPlayerRelativeBlockHardness(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/world/World;Lnet/minecraft/util/BlockPos;)F"
      )
   )
   private float fastMineScaleHardness(Block block, EntityPlayer player, World worldIn, BlockPos pos) {
      float hardness = block.getPlayerRelativeBlockHardness(player, worldIn, pos);
      BedAura bedAura = ModuleManager.bedAura;
      if (bedAura != null && bedAura.shouldOverrideFastMine()) {
         return hardness * bedAura.getBreakSpeedMultiplier();
      }

      FastMine fm = ModuleManager.fastMine;
      return fm == null ? hardness : hardness * fm.getBreakSpeedMultiplier(worldIn.getBlockState(pos));
   }

   @Unique
   private void raven$fastMineApplyBreakDelaySlider() {
      BedAura bedAura = ModuleManager.bedAura;
      if (bedAura != null && bedAura.shouldOverrideFastMine()) {
         int delay = bedAura.getBreakDelayTicks();
         if (delay < 5) {
            this.blockHitDelay = delay;
         }
      } else {
         FastMine fm = ModuleManager.fastMine;
         if (fm != null) {
            int o = fm.getBlockHitDelayOverrideOrMinusOne(this.raven$fastMineTargetState);
            if (o >= 0) {
               this.blockHitDelay = o;
            }
         }
      }
   }

   @Inject(
      method = "clickBlock",
      at = @At(
         value = "FIELD",
         opcode = 181,
         target = "Lnet/minecraft/client/multiplayer/PlayerControllerMP;blockHitDelay:I",
         ordinal = 0,
         shift = Shift.AFTER
      )
   )
   private void raven$fastMineAfterClickBlockSetDelay(BlockPos loc, EnumFacing face, CallbackInfoReturnable<Boolean> cir) {
      this.raven$fastMineApplyBreakDelaySlider();
   }

   @Inject(
      method = "onPlayerDamageBlock",
      at = @At(
         value = "FIELD",
         opcode = 181,
         target = "Lnet/minecraft/client/multiplayer/PlayerControllerMP;blockHitDelay:I",
         ordinal = 1,
         shift = Shift.AFTER
      )
   )
   private void raven$fastMineAfterCreativeMiningSetDelay(BlockPos posBlock, EnumFacing directionFacing, CallbackInfoReturnable<Boolean> cir) {
      this.raven$fastMineApplyBreakDelaySlider();
   }

   @Inject(
      method = "onPlayerDamageBlock",
      at = @At(
         value = "FIELD",
         opcode = 181,
         target = "Lnet/minecraft/client/multiplayer/PlayerControllerMP;blockHitDelay:I",
         ordinal = 2,
         shift = Shift.AFTER
      )
   )
   private void raven$fastMineAfterBreakBlockSetDelay(BlockPos posBlock, EnumFacing directionFacing, CallbackInfoReturnable<Boolean> cir) {
      this.raven$fastMineApplyBreakDelaySlider();
   }
}
