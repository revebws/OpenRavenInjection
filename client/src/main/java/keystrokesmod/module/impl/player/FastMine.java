package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorPlayerControllerMP;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.BlockListSetting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemShears;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import org.lwjgl.input.Mouse;

public class FastMine extends Module {
   private static final String[] MODES = new String[]{"Pre", "Post", "Increment", "Skip", "Raven"};
   public final SliderSetting mode;
   private final SliderSetting delay;
   public final SliderSetting multiplier;
   private final ButtonSetting creativeDisable;
   private final ButtonSetting decreaseBreakDelay;
   private final ButtonSetting ignoreShears;
   private final ButtonSetting blockBlacklistToggle;
   private final BlockListSetting blockBlacklist;
   private float savedProgress;
   private float lastDamage;
   private int passiveBlockHitLastSeen;
   private IBlockState blockHitDelayState;

   public FastMine() {
      super("Fast Mine", category.player);
      this.liteModule = true;
      this.registerSetting(new DescriptionSetting("Vanilla is 250ms delay & 1x speed."));
      this.registerSetting(this.mode = new SliderSetting("Mode", 3, MODES) {
         @Override
         public boolean setSelectedOption(String text) {
            if ("Slinky".equalsIgnoreCase(text)) {
               text = "Skip";
            }

            return super.setSelectedOption(text);
         }
      });
      this.registerSetting(this.delay = new SliderSetting("Break delay", "ms", 250.0, 0.0, 250.0, 50.0));
      this.registerSetting(this.multiplier = new SliderSetting("Break speed", "x", 1.0, 1.0, 2.0, 0.02));
      this.registerSetting(this.creativeDisable = new ButtonSetting("Disable in creative", true));
      this.registerSetting(this.decreaseBreakDelay = new ButtonSetting("Decrease break delay", false));
      this.registerSetting(this.ignoreShears = new ButtonSetting("Ignore shears", false));
      this.registerSetting(this.blockBlacklistToggle = new ButtonSetting("Block blacklist", false));
      this.registerSetting(this.blockBlacklist = new BlockListSetting("Blacklisted blocks"));
      this.closetModule = true;
   }

   public static float acceleratedProgress(float value, float value2) {
      if (value > 0.0F && !(value < 1.0E-6F)) {
         double amount = value2;
         if (!(amount > 1.0)) {
            return value;
         }

         if (amount > 64.0) {
            amount = 64.0;
         }

         long time = (long)Math.ceil(1.0F / value);
         long time2 = (long)Math.ceil((float)(1.0 / amount / value));
         long time3 = time - time2 + 1L;
         if (time3 <= 1L) {
            return value;
         }

         float value3 = (float)time3 * value;
         return value3 > 1.0F ? 1.0F : value3;
      } else {
         return value;
      }
   }

   @Override
   public void guiUpdate() {
      this.blockBlacklist.setVisible(this.blockBlacklistToggle.isToggled(), this);
   }

   @Override
   public void guiButtonToggled(ButtonSetting buttonSetting) {
      if (buttonSetting == this.blockBlacklistToggle) {
         this.guiUpdate();
      }
   }

   @Override
   public void onDisable() {
      this.clearState();
   }

   @SubscribeEvent
   public void onWorldUnload(Unload unload) {
      this.clearState();
   }

   @SubscribeEvent
   public void onPreUpdate(PreUpdateEvent preUpdateEvent) {
      if (!this.isRavenMode()) {
         if (!Utils.nullCheck()) {
            this.clearState();
         } else {
            boolean flag = Mouse.isButtonDown(0) || mc.gameSettings.keyBindAttack.isKeyDown();
            if (flag && mc.playerController != null) {
               IAccessorPlayerControllerMP playerController2 = (IAccessorPlayerControllerMP)mc.playerController;
               if (playerController2.getCurBlockDamageMP() <= 0.0F) {
                  this.lastDamage = 0.0F;
               }
            } else {
               this.lastDamage = 0.0F;
            }
         }
      }
   }

   private void clearState() {
      this.savedProgress = 0.0F;
      this.lastDamage = 0.0F;
      this.passiveBlockHitLastSeen = 0;
      this.blockHitDelayState = null;
   }

   private boolean isBlacklisted(IBlockState state) {
      if (this.blockBlacklistToggle.isToggled() && state != null) {
         Block block = state.getBlock();
         ResourceLocation registryName = Block.blockRegistry.getNameForObject(block);
         if (registryName == null) {
            return false;
         }

         String registryId = registryName.toString();
         int meta = block.getMetaFromState(state);
         String storageId = meta != 0 ? registryId + ":" + meta : registryId;
         return this.blockBlacklist.contains(storageId) || this.blockBlacklist.contains(registryId);
      } else {
         return false;
      }
   }

   private boolean isTargetBlacklisted() {
      return mc.theWorld != null
         && mc.objectMouseOver != null
         && mc.objectMouseOver.typeOfHit == MovingObjectType.BLOCK
         && this.isBlacklisted(mc.theWorld.getBlockState(mc.objectMouseOver.getBlockPos()));
   }

   public float getBreakSpeedMultiplier(IBlockState state) {
      if (!this.isEnabled() || this.isBlacklisted(state)) {
         return 1.0F;
      }

      if (this.creativeDisable.isToggled() && mc.thePlayer != null && mc.thePlayer.capabilities.isCreativeMode) {
         return 1.0F;
      }

      if (this.ignoreShears.isToggled()
         && mc.thePlayer != null
         && mc.thePlayer.getHeldItem() != null
         && mc.thePlayer.getHeldItem().getItem() instanceof ItemShears) {
         return 1.0F;
      }

      if ((int)this.mode.getInput() != 4) {
         return 1.0F;
      }

      float m = (float)this.multiplier.getInput();
      return m > 1.0F ? m : 1.0F;
   }

   private boolean isRavenMode() {
      return (int)this.mode.getInput() == 4;
   }

   public boolean shouldPassiveDecreaseBlockHitDelay() {
      return this.isEnabled()
         && this.decreaseBreakDelay.isToggled()
         && Utils.nullCheck()
         && !this.isBlacklisted(this.blockHitDelayState)
         && !this.isTargetBlacklisted();
   }

   public void tickPassiveBlockHitDecay(Minecraft mc) {
      if (mc.playerController != null) {
         IAccessorPlayerControllerMP acc = (IAccessorPlayerControllerMP)mc.playerController;
         int delay = acc.getBlockHitDelay();
         if (delay <= 0) {
            this.blockHitDelayState = null;
         }

         if (!this.shouldPassiveDecreaseBlockHitDelay()) {
            this.passiveBlockHitLastSeen = delay;
         } else {
            if (delay > 0 && delay == this.passiveBlockHitLastSeen) {
               acc.setBlockHitDelay(delay - 1);
            }

            this.passiveBlockHitLastSeen = delay;
         }
      }
   }

   public void onBeforeClickBlock(Minecraft minecraft) {
      if (this.isRavenMode()) {
         this.savedProgress = 0.0F;
         this.lastDamage = 0.0F;
      } else if (minecraft.playerController != null && this.isEnabled() && Utils.nullCheck()) {
         IAccessorPlayerControllerMP playerController2 = (IAccessorPlayerControllerMP)minecraft.playerController;
         this.savedProgress = playerController2.getCurBlockDamageMP();
         int blockHitDelay = playerController2.getBlockHitDelay();
         if (blockHitDelay <= 0) {
            this.blockHitDelayState = null;
         }

         double input = this.delay.getInput() / 50.0;
         if (!(input >= 0.0)) {
            input = 0.0;
         }

         int index = Math.min(50, (int)input);
         if (blockHitDelay > index && !this.isBlacklisted(this.blockHitDelayState) && !this.isTargetBlacklisted()) {
            playerController2.setBlockHitDelay(index);
            blockHitDelay = index;
         } else if (this.shouldPassiveDecreaseBlockHitDelay() && blockHitDelay > 0 && blockHitDelay == this.passiveBlockHitLastSeen) {
            playerController2.setBlockHitDelay(blockHitDelay - 1);
            blockHitDelay--;
         }

         this.passiveBlockHitLastSeen = blockHitDelay;
      } else {
         this.savedProgress = 0.0F;
         this.lastDamage = 0.0F;
      }
   }

   public void onAfterClickBlock(Minecraft minecraft) {
      if (this.isRavenMode()) {
         this.savedProgress = 0.0F;
         this.lastDamage = 0.0F;
         this.tickPassiveBlockHitDecay(minecraft);
      } else if (minecraft.playerController != null && this.isEnabled() && Utils.nullCheck()) {
         this.handleBlockDamage((IAccessorPlayerControllerMP)minecraft.playerController);
      } else {
         this.savedProgress = 0.0F;
         this.lastDamage = 0.0F;
      }
   }

   private void handleBlockDamage(IAccessorPlayerControllerMP iAccessorPlayerControllerMP) {
      if (!mc.inGameHasFocus) {
         this.savedProgress = 0.0F;
         this.lastDamage = 0.0F;
      } else if (this.creativeDisable.isToggled() && mc.thePlayer.capabilities.isCreativeMode) {
         this.savedProgress = 0.0F;
         this.lastDamage = 0.0F;
      } else if (this.ignoreShears.isToggled() && mc.thePlayer.getHeldItem() != null && mc.thePlayer.getHeldItem().getItem() instanceof ItemShears) {
         this.savedProgress = 0.0F;
         this.lastDamage = 0.0F;
      } else if (this.isTargetBlacklisted()) {
         this.savedProgress = 0.0F;
         this.lastDamage = 0.0F;
      } else {
         boolean flag = Mouse.isButtonDown(0) || mc.gameSettings.keyBindAttack.isKeyDown();
         float curBlockDamageMP = iAccessorPlayerControllerMP.getCurBlockDamageMP();
         if (flag && !(curBlockDamageMP <= 0.0F)) {
            float input = (float)this.multiplier.getInput();
            if (input <= 1.0F) {
               this.savedProgress = curBlockDamageMP;
               this.lastDamage = curBlockDamageMP;
            } else {
               int input2 = (int)this.mode.getInput();
               switch (input2) {
                  case 0:
                     double amount = 1.0 - 1.0 / input;
                     if (curBlockDamageMP > 0.0F && curBlockDamageMP < amount) {
                        iAccessorPlayerControllerMP.setCurBlockDamageMP((float)amount);
                        curBlockDamageMP = (float)amount;
                     }
                     break;
                  case 1:
                     double amount2 = 1.0 / input;
                     if (curBlockDamageMP < 1.0F && curBlockDamageMP >= amount2) {
                        iAccessorPlayerControllerMP.setCurBlockDamageMP(1.0F);
                        curBlockDamageMP = 1.0F;
                     }
                     break;
                  case 2:
                     if (curBlockDamageMP < 1.0F && curBlockDamageMP > this.lastDamage && mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == MovingObjectType.BLOCK) {
                        BlockPos blockPos = mc.objectMouseOver.getBlockPos();
                        IBlockState blockState = mc.theWorld.getBlockState(blockPos);
                        if (!this.isBlacklisted(blockState)) {
                           float playerRelativeBlockHardness = blockState.getBlock().getPlayerRelativeBlockHardness(mc.thePlayer, mc.theWorld, blockPos);
                           float value = (float)(this.lastDamage + playerRelativeBlockHardness * (input - 0.2152857 * (input - 1.0)));
                           if (value != -1.0F && curBlockDamageMP > 0.0F) {
                              iAccessorPlayerControllerMP.setCurBlockDamageMP(value);
                              curBlockDamageMP = value;
                           }
                        }
                     }
                     break;
                  case 3:
                     if (curBlockDamageMP > 0.0F && this.savedProgress == 0.0F) {
                        float value2 = acceleratedProgress(curBlockDamageMP, input);
                        if (value2 > curBlockDamageMP) {
                           iAccessorPlayerControllerMP.setCurBlockDamageMP(value2);
                           curBlockDamageMP = value2;
                        }
                     }
                  case 4:
               }

               this.savedProgress = curBlockDamageMP;
               this.lastDamage = curBlockDamageMP;
            }
         } else {
            this.savedProgress = 0.0F;
            this.lastDamage = 0.0F;
         }
      }
   }

   public int getBlockHitDelayOverrideOrMinusOne(IBlockState state) {
      this.blockHitDelayState = state;
      if (!this.isEnabled() || !Utils.nullCheck() || !mc.inGameHasFocus || this.isBlacklisted(state)) {
         return -1;
      }

      if (this.creativeDisable.isToggled() && mc.thePlayer != null && mc.thePlayer.capabilities.isCreativeMode) {
         return -1;
      }

      int ticks = (int)(this.delay.getInput() / 50.0);
      return ticks >= 5 ? -1 : ticks;
   }

   @Override
   public String getInfo() {
      return MODES[(int)this.mode.getInput()]
         + " "
         + ((int)this.multiplier.getInput() == this.multiplier.getInput() ? (int)this.multiplier.getInput() + "" : this.multiplier.getInput())
         + this.multiplier.getSuffix();
   }
}
