package keystrokesmod.module.impl.movement;

import io.github.raveninjection.client.event.SubscribeEvent;
import keystrokesmod.event.PlayerTeleportEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.StrafeEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.movement.rewound.RewoundSpeed;
import keystrokesmod.module.impl.player.SafeWalk;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.BlockUtils;
import keystrokesmod.utility.ModuleUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.block.Block;
import net.minecraft.block.BlockCarpet;
import net.minecraft.block.BlockSnow;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.BlockPos;

public class Speed extends Module {
   public SliderSetting speed;
   public static SliderSetting multiplier;
   private ButtonSetting onlyForward;
   private ButtonSetting onlyStrafe;
   private String[] speedOptions = new String[]{"Vanilla", "Float", "Rewound"};
   private final RewoundSpeed rewound;
   private boolean rewoundActive;
   private boolean canFloat;
   private boolean requireJump;
   private double[] floatSpeedLevels = new double[]{0.2, 0.22, 0.28, 0.29, 0.3};

   public Speed() {
      super("Speed", category.movement, 0);
      this.registerSetting(this.speed = new SliderSetting("Speed", 0, this.speedOptions));
      this.registerSetting(multiplier = new SliderSetting("Multiplier", "x", 1.2, 1.0, 1.5, 0.01));
      this.registerSetting(this.onlyForward = new ButtonSetting("Only forward", false));
      this.registerSetting(this.onlyStrafe = new ButtonSetting("Only strafe", false));
      this.rewound = new RewoundSpeed(this);
   }

   @SubscribeEvent
   public void onPreMotion(PreMotionEvent e) {
      if (!this.syncRewound()) {
         double horizontalSpeed = Utils.getHorizontalSpeed();
         if (horizontalSpeed != 0.0) {
            if (mc.thePlayer.onGround && !mc.thePlayer.capabilities.isFlying) {
               if (mc.thePlayer.hurtTime != mc.thePlayer.maxHurtTime || mc.thePlayer.maxHurtTime <= 0) {
                  if (!Utils.jumpDown()) {
                     if (this.settingsMet()) {
                        if (this.speed.getInput() == 0.0) {
                           double val = multiplier.getInput() - (multiplier.getInput() - 1.0) * 0.5;
                           Utils.setSpeed(horizontalSpeed * val, true);
                        } else if (this.speed.getInput() == 1.0) {
                           if (ModuleUtils.groundTicks <= 8 || this.floatConditions()) {
                              this.canFloat = true;
                           }

                           if (!this.floatConditions()) {
                              this.canFloat = false;
                           }

                           if (!mc.thePlayer.onGround) {
                              this.requireJump = false;
                           }

                           if (this.canFloat && this.floatConditions() && !this.requireJump) {
                              e.setPosY(e.getPosY() + ModuleUtils.offsetValue);
                              if (Utils.isMoving()) {
                                 Utils.setSpeed(this.getFloatSpeed(this.getSpeedLevel()));
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   public boolean settingsMet() {
      return this.onlyForward.isToggled() && !Utils.isBindDown(mc.gameSettings.keyBindForward)
         ? false
         : !this.onlyStrafe.isToggled() || mc.thePlayer.moveStrafing != 0.0F;
   }

   private boolean floatConditions() {
      int edgeY = (int)Math.round(mc.thePlayer.posY % 1.0 * 100.0);
      if (ModuleUtils.stillTicks > 20) {
         this.requireJump = true;
         return false;
      } else if (mc.thePlayer.posY % 1.0 != 0.0 && edgeY >= 10 && !this.allowedBlocks()) {
         this.requireJump = true;
         return false;
      } else if (SafeWalk.canSafeWalk()) {
         this.requireJump = true;
         return false;
      } else if (ModuleManager.bHop.isEnabled()) {
         this.requireJump = true;
         return false;
      } else if (!mc.thePlayer.onGround) {
         return false;
      } else if (Utils.jumpDown()) {
         return false;
      } else {
         return LongJump.function ? false : !Utils.isBindDown(mc.gameSettings.keyBindSneak);
      }
   }

   private boolean allowedBlocks() {
      Block block = BlockUtils.getBlock(new BlockPos(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ));
      return block instanceof BlockSnow ? true : block instanceof BlockCarpet;
   }

   private double getFloatSpeed(int speedLevel) {
      double min = 0.0;
      if (mc.thePlayer.moveStrafing != 0.0F && mc.thePlayer.moveForward != 0.0F) {
         min = 0.003;
      }

      return speedLevel >= 0 && speedLevel < this.floatSpeedLevels.length ? this.floatSpeedLevels[speedLevel] - min : this.floatSpeedLevels[0] - min;
   }

   private int getSpeedLevel() {
      for (PotionEffect potionEffect : mc.thePlayer.getActivePotionEffects()) {
         if (potionEffect.getEffectName().equals("potion.moveSpeed")) {
            return potionEffect.getAmplifier() + 1;
         }
      }

      return 0;
   }

   @Override
   public void onEnable() {
      this.rewoundActive = this.speed.getInput() == 2.0;
      if (this.rewoundActive) {
         this.rewound.enable();
      }
   }

   @Override
   public void onDisable() {
      if (this.rewoundActive) {
         this.rewoundActive = false;
         this.rewound.disable();
      }
   }

   @Override
   public void guiUpdate() {
      boolean selected = this.speed.getInput() == 2.0;
      multiplier.setVisible(!selected, this);
      this.onlyForward.setVisible(!selected, this);
      this.onlyStrafe.setVisible(!selected, this);
      this.rewound.visible(selected);
   }

   private boolean syncRewound() {
      boolean selected = this.speed.getInput() == 2.0;
      if (selected != this.rewoundActive) {
         this.rewoundActive = selected;
         if (selected) {
            this.rewound.enable();
         } else {
            this.rewound.disable();
         }
      }

      return selected;
   }

   @SubscribeEvent
   public void onRewoundStrafe(StrafeEvent event) {
      if (Utils.nullCheck() && this.syncRewound()) {
         this.rewound.strafe(event);
      }
   }

   @SubscribeEvent
   public void onRewoundReceive(ReceivePacketEvent event) {
      if (Utils.nullCheck() && this.syncRewound()) {
         this.rewound.receive(event);
      }
   }

   @SubscribeEvent
   public void onRewoundTeleport(PlayerTeleportEvent event) {
      if (Utils.nullCheck() && this.syncRewound()) {
         this.rewound.teleport();
      }
   }
}
