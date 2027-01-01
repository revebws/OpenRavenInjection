package keystrokesmod.module.impl.other;

import com.google.common.collect.Multimap;
import com.mojang.authlib.GameProfile;
import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import io.github.raveninjection.client.platform.NativeHooks;
import io.github.raveninjection.client.platform.NativeSymbols;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map.Entry;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.utility.BlockUtils;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.client.C0EPacketClickWindow;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import net.minecraft.network.play.client.C13PacketPlayerAbilities;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;

public class Debug extends Module {
   private ButtonSetting debugBlock;
   public ButtonSetting debugBPS;
   public ButtonSetting debugEntities;
   private ButtonSetting debugAttacked;
   private ButtonSetting debugHeld;
   private ButtonSetting alertPost;
   private ButtonSetting spawnDummy;
   private static final int HELD_MAX_LINE_WIDTH = 300;
   private static final int HELD_LINE_HEIGHT = 10;
   private final ArrayDeque<String> postQueue = new ArrayDeque<>();
   public EntityOtherPlayerMP fakeEntity = null;
   private boolean sentFlying;

   public Debug() {
      super("Debug", category.other);
      this.registerSetting(this.spawnDummy = new ButtonSetting("Spawn dummy", true));
      this.registerSetting(new DescriptionSetting("Visuals"));
      this.registerSetting(this.alertPost = new ButtonSetting("Alert post", false));
      this.registerSetting(this.debugBlock = new ButtonSetting("Debug block", true));
      this.registerSetting(this.debugHeld = new ButtonSetting("Debug held", false));
      this.registerSetting(this.debugBPS = new ButtonSetting("Show speed", true));
      this.registerSetting(this.debugEntities = new ButtonSetting("Render all entities", false));
      this.registerSetting(this.debugAttacked = new ButtonSetting("Debug attacked", true));
   }

   @Override
   public void onDisable() {
      this.resetState();
      if (this.fakeEntity != null) {
         mc.theWorld.removeEntity(this.fakeEntity);
         this.fakeEntity = null;
      }
   }

   @Override
   public void onEnable() {
      if (this.spawnDummy.isToggled()) {
         this.fakeEntity = new EntityOtherPlayerMP(mc.theWorld, new GameProfile(mc.thePlayer.getUniqueID(), "Dummy"));
         this.fakeEntity.copyLocationAndAnglesFrom(mc.thePlayer);
         mc.theWorld.addEntityToWorld(-8008, this.fakeEntity);
         this.fakeEntity.inventory.armorInventory[0] = new ItemStack(Items.golden_helmet);
         this.fakeEntity.setCurrentItemOrArmor(0, new ItemStack(Blocks.wool));
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onSendPacket(SendPacketEvent e) {
      if (!this.alertPost.isToggled()) {
         this.resetState();
      } else if (!Utils.nullCheck()) {
         this.resetState();
      } else if (!e.isCanceled()) {
         Packet<?> packet = e.getPacket();
         if (packet != null) {
            if (isTickPacket(packet)) {
               this.postQueue.clear();
               this.sentFlying = true;
            } else if (isTransactionPacket(packet)) {
               if (this.sentFlying && !this.postQueue.isEmpty()) {
                  Utils.sendMessage("&7Post packet: &b" + this.postQueue.peekFirst());
               }

               this.postQueue.clear();
               this.sentFlying = false;
            } else {
               if (this.sentFlying && isPostCheckPacket(packet)) {
                  this.postQueue.add(NativeSymbols.simpleName(packet.getClass()));
               }
            }
         }
      }
   }

   @SubscribeEvent
   public void onRenderTick(RenderTickEvent ev) {
      if (ev.phase == Phase.END && Utils.nullCheck()) {
         if (this.debugBlock.isToggled()) {
            this.renderBlockDebug();
         }

         if (this.debugHeld.isToggled()) {
            this.renderHeldDebug();
         }
      }
   }

   private void renderBlockDebug() {
      MovingObjectPosition mouse = RotationUtils.rayCast(
         mc.playerController.getBlockReachDistance(), mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch, false
      );
      if (mouse != null && mouse.typeOfHit == MovingObjectType.BLOCK && mouse.getBlockPos() != null) {
         BlockPos pos = mouse.getBlockPos();
         Block block = BlockUtils.getBlock(pos);
         if (block != null && block != Blocks.air) {
            IBlockState state = mc.theWorld.getBlockState(pos);
            mc.fontRendererObj.drawStringWithShadow("§7BlockPos: §b" + pos.getX() + "§7, §b" + pos.getY() + "§7, §b" + pos.getZ(), 30.0F, 20.0F, -1);
            mc.fontRendererObj
               .drawStringWithShadow(
                  "§7HitVec: §b"
                     + Utils.round(mouse.hitVec.xCoord, 3)
                     + "§7, §b"
                     + Utils.round(mouse.hitVec.yCoord, 3)
                     + "§7, §b"
                     + Utils.round(mouse.hitVec.zCoord, 3),
                  30.0F,
                  30.0F,
                  -1
               );
            mc.fontRendererObj.drawStringWithShadow("§7Face: §b" + mouse.sideHit.name(), 30.0F, 40.0F, -1);
            mc.fontRendererObj.drawStringWithShadow("§7Unlocalized Name: §b" + block.getUnlocalizedName(), 30.0F, 50.0F, -1);
            mc.fontRendererObj.drawStringWithShadow("§7Registry Name: §b" + NativeHooks.registryName(block), 30.0F, 60.0F, -1);
            int y = 70;

            for (IProperty<?> property : block.getBlockState().getProperties()) {
               Class<?> valueClass = property.getValueClass();
               String propName = property.getName();
               Object currentValue = state.getValue(property);
               Collection<?> allowedValues = property.getAllowedValues();
               mc.fontRendererObj.drawStringWithShadow("§7Property Name: §b" + propName, 30.0F, y, -1);
               y += 10;
               mc.fontRendererObj.drawStringWithShadow("§7Value Type: §b" + valueClass.getName(), 30.0F, y, -1);
               y += 10;
               if (currentValue != null) {
                  mc.fontRendererObj.drawStringWithShadow("§7Current Value: §b" + currentValue, 30.0F, y, -1);
                  y += 10;
                  if (valueClass.isEnum()) {
                     Enum<?> enumValue = (Enum<?>)currentValue;
                     mc.fontRendererObj.drawStringWithShadow("§7Current Enum Name: §b" + enumValue.name(), 30.0F, y, -1);
                     y += 10;
                     mc.fontRendererObj.drawStringWithShadow("§7Current Enum Ordinal: §b" + enumValue.ordinal(), 30.0F, y, -1);
                     y += 10;
                  }
               }

               mc.fontRendererObj.drawStringWithShadow("§7Allowed Values: §b" + allowedValues, 30.0F, y, -1);
               y += 10;
               if (valueClass.isEnum()) {
                  Object[] enumConstants = valueClass.getEnumConstants();
                  if (Arrays.toString(enumConstants).equals(allowedValues.toString())) {
                     break;
                  }

                  mc.fontRendererObj.drawStringWithShadow("§7Enum Constants: §b" + Arrays.toString(enumConstants), 30.0F, y, -1);
                  y += 10;
               }

               y += 5;
            }
         }
      }
   }

   private void renderHeldDebug() {
      ItemStack stack = mc.thePlayer.getHeldItem();
      if (stack != null) {
         List<String> lines = this.buildHeldDebugLines(stack);
         ScaledResolution resolution = new ScaledResolution(mc);
         int width = 0;

         for (String line : lines) {
            width = Math.max(width, mc.fontRendererObj.getStringWidth(line));
         }

         int x = Math.max(30, resolution.getScaledWidth() - width - 30);
         int y = 20;

         for (String line : lines) {
            mc.fontRendererObj.drawStringWithShadow(line, x, y, -1);
            y += 10;
         }
      }
   }

   private List<String> buildHeldDebugLines(ItemStack stack) {
      List<String> lines = new ArrayList<>();
      Item item = stack.getItem();
      this.addHeldLine(lines, "§7Display Name: §b" + stack.getDisplayName());
      this.addHeldLine(lines, "§7Registry Name: §b" + Item.itemRegistry.getNameForObject(item));
      this.addHeldLine(lines, "§7Numeric ID: §b" + Item.getIdFromItem(item));
      this.addHeldLine(lines, "§7Metadata: §b" + stack.getMetadata());
      this.addHeldLine(lines, "§7Unlocalized Name: §b" + stack.getUnlocalizedName());
      this.addHeldLine(lines, "§7Class: §b" + item.getClass().getName());
      this.addHeldLine(lines, "§7Held Slot: §b" + (mc.thePlayer.inventory.currentItem + 1));
      this.addHeldLine(lines, "§7Stack Size: §b" + stack.stackSize + "§7/§b" + stack.getMaxStackSize());
      this.addHeldLine(lines, "§7Rarity: §b" + stack.getRarity().rarityName);
      this.addHeldLine(lines, "§7Damage: §b" + stack.getItemDamage() + "§7/§b" + stack.getMaxDamage());
      this.addHeldLine(lines, "§7Damageable: §b" + stack.isItemStackDamageable());
      if (stack.isItemStackDamageable()) {
         this.addHeldLine(lines, "§7Durability Remaining: §b" + (stack.getMaxDamage() - stack.getItemDamage()));
      }

      this.addHeldLine(lines, "§7Repair Cost: §b" + stack.getRepairCost());
      this.addHeldLine(lines, "§7Enchanted: §b" + stack.isItemEnchanted());
      this.addHeldLine(lines, "§7Enchantability: §b" + item.getItemEnchantability());
      this.addHeldLine(lines, "§7Has Effect: §b" + stack.hasEffect());
      this.addHeldLine(lines, "§7Use Action: §b" + stack.getItemUseAction());
      this.addHeldLine(lines, "§7Max Use Duration: §b" + stack.getMaxItemUseDuration());
      Multimap<String, AttributeModifier> modifiers = stack.getAttributeModifiers();
      this.addHeldLine(lines, "§7Attribute Modifiers: §b" + modifiers.size());
      if (modifiers.isEmpty()) {
         this.addHeldLine(lines, "§7Attributes: §bNone");
      } else {
         for (Entry<String, AttributeModifier> entry : modifiers.entries()) {
            AttributeModifier modifier = entry.getValue();
            this.addHeldLine(lines, "§7Attribute Name: §b" + entry.getKey());
            this.addHeldLine(lines, "§7Modifier Name: §b" + modifier.getName());
            this.addHeldLine(lines, "§7Amount: §b" + Utils.round(modifier.getAmount(), 6));
            this.addHeldLine(lines, "§7Operation: §b" + modifier.getOperation());
            this.addHeldLine(lines, "§7UUID: §b" + modifier.getID());
         }
      }

      this.addHeldLine(lines, "§7NBT: §b" + (stack.hasTagCompound() ? stack.getTagCompound() : "None"));
      return lines;
   }

   private void addHeldLine(List<String> lines, String line) {
      List<String> wrapped = mc.fontRendererObj.listFormattedStringToWidth(line, 300);
      if (wrapped.isEmpty()) {
         lines.add("");
      } else {
         lines.addAll(wrapped);
      }
   }

   public boolean shouldDebugAttacked() {
      return this.debugAttacked.isToggled();
   }

   private static boolean isPostCheckPacket(Packet<?> packet) {
      return packet instanceof C13PacketPlayerAbilities
         || packet instanceof C09PacketHeldItemChange
         || packet instanceof C02PacketUseEntity
         || packet instanceof C08PacketPlayerBlockPlacement
         || packet instanceof C07PacketPlayerDigging
         || packet instanceof C0APacketAnimation
         || packet instanceof C0EPacketClickWindow
         || packet instanceof C0BPacketEntityAction;
   }

   private static boolean isTickPacket(Packet<?> packet) {
      return packet instanceof C03PacketPlayer;
   }

   private static boolean isTransactionPacket(Packet<?> packet) {
      return packet instanceof C0FPacketConfirmTransaction;
   }

   private void resetState() {
      this.postQueue.clear();
      this.sentFlying = false;
   }
}
