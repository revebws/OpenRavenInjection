package keystrokesmod.module.impl.combat;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.GuiOpenEvent;
import io.github.raveninjection.client.event.game.MouseEvent;
import io.github.raveninjection.client.event.game.TickEvent.ClientTickEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.TickEvent.RenderTickEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import io.github.raveninjection.client.protocol.InClientVia;
import io.github.raveninjection.client.protocol.backend.viamcp.fixes.AttackOrder;
import keystrokesmod.Raven;
import keystrokesmod.event.PreAttackEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.PrePlayerInteractEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.event.RightClickMouseEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.event.UseItemEvent;
import keystrokesmod.lag.api.EnumLagDirection;
import keystrokesmod.lag.api.LagRequest;
import keystrokesmod.lag.timeout.ModuleBackedTimeout;
import keystrokesmod.mixin.impl.accessor.IAccessorS19PacketEntityStatus;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.combat.slinky.SlinkyAutoBlock;
import keystrokesmod.module.impl.movement.Timer;
import keystrokesmod.module.impl.player.AutoBlockin;
import keystrokesmod.module.impl.player.Scaffold;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.BlockUtils;
import keystrokesmod.utility.CombatTargeting;
import keystrokesmod.utility.ReflectionUtils;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.client.C02PacketUseEntity.Action;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import org.lwjgl.input.Mouse;

public class Autoblock extends Module {
   private static final String[] MODES = new String[]{"Vanilla", "Lag", "Rewound", "Hypixel", "Swap", "Slinky"};
   private static final int MODE_VANILLA = 0;
   private static final int MODE_LAG = 1;
   private static final int MODE_REWOUND = 2;
   private static final int MODE_HYPIXEL = 3;
   private static final int MODE_WATCHDOG = 4;
   private static final int MODE_SLINKY = 5;
   private final RewoundAutoBlock rewound = new RewoundAutoBlock();
   private final HypixelAutoBlock hypixel = new HypixelAutoBlock();
   private final WatchdogAutoBlock watchdog = new WatchdogAutoBlock();
   private final SlinkyAutoBlock slinky = new SlinkyAutoBlock();
   private volatile int activeMode = -1;
   private static final String[] UNBLOCK_OUT_OF_RANGE_MODES = new String[]{"Once", "Always", "Fake"};
   private static final int UNBLOCK_ONCE = 0;
   private static final int UNBLOCK_ALWAYS = 1;
   private static final int UNBLOCK_ALWAYS_FAKE = 2;
   private final SliderSetting mode;
   private final SliderSetting range;
   private final SliderSetting maxHurtTimeMs;
   private final SliderSetting maxHoldMs;
   private final SliderSetting cooldownMs;
   private final SliderSetting unblockOutOfRange;
   private final ButtonSetting requireLmb;
   private final ButtonSetting requireRmb;
   private final ButtonSetting holdRightClick;
   private final ButtonSetting onlyWhenDamaged;
   private final ButtonSetting ignoreTeammates;
   private final SliderSetting lagChance;
   private final SliderSetting lagMaxDuration;
   private final ButtonSetting preventDelayAttacks;
   private final ButtonSetting blockAgainImmediately;
   private final ButtonSetting forceBlockAnimation;
   private final ButtonSetting onlyWithinRange;
   private final ButtonSetting forceAttack;
   private int pendingForceAttacks;
   private boolean forceAttackUnblocked;
   private boolean isBlocking;
   private boolean controlsUseKey;
   private boolean manualBlock;
   private boolean targetWasInRange;
   private boolean unblockedAfterLeavingRange;
   private boolean allowingAlwaysInteraction;
   private int blockStartTick = -1;
   private long lastBlockEndTimeMs;
   private EntityPlayer currentTarget;
   private int lastSelfHurtTime;
   private boolean isLagging;
   private int lagStartTick = -1;
   private LagRequest outboundLag;
   private int tickCounter;

   public Autoblock() {
      super("Auto Block", category.combat);
      this.liteModule = true;
      this.registerSetting(this.mode = new SliderSetting("Mode", 0, MODES));
      this.registerSetting(this.range = new SliderSetting("Range", 4.0, 2.0, 6.0, 0.1));
      this.registerSetting(this.maxHurtTimeMs = new SliderSetting("Maximum hurt time", "ms", 200.0, 50.0, 500.0, 10.0));
      this.registerSetting(this.maxHoldMs = new SliderSetting("Maximum hold duration", "ms", 150.0, 50.0, 500.0, 10.0));
      this.registerSetting(this.cooldownMs = new SliderSetting("Cooldown", "ms", 0.0, 0.0, 500.0, 50.0));
      this.registerSetting(this.lagChance = new SliderSetting("Lag chance", "%", 100.0, 0.0, 100.0, 5.0));
      this.registerSetting(this.lagMaxDuration = new SliderSetting("Lag max duration", "ms", 200.0, 50.0, 500.0, 10.0));
      this.registerSetting(this.unblockOutOfRange = new SliderSetting("Unblock out of range", true, 0, UNBLOCK_OUT_OF_RANGE_MODES));
      this.registerSetting(this.preventDelayAttacks = new ButtonSetting("Prevent delaying attacks", true));
      this.registerSetting(this.blockAgainImmediately = new ButtonSetting("Block again immediately", true));
      this.registerSetting(this.forceAttack = new ButtonSetting("Force attack", false));
      this.registerSetting(this.forceBlockAnimation = new ButtonSetting("Force block animation", true));
      this.registerSetting(this.onlyWithinRange = new ButtonSetting("Only within range", false));
      this.registerSetting(this.requireLmb = new ButtonSetting("Require left mouse", true));
      this.registerSetting(this.requireRmb = new ButtonSetting("Require right mouse", false));
      this.registerSetting(this.holdRightClick = new ButtonSetting("Hold right click", false));
      this.registerSetting(this.onlyWhenDamaged = new ButtonSetting("Damaged", false));
      this.registerSetting(this.ignoreTeammates = new ButtonSetting("Ignore teammates", true));
      this.closetModule = true;
      this.guiUpdate();
   }

   @Override
   public String getInfo() {
      return MODES[this.getSelectedMode()];
   }

   @Override
   public void guiUpdate() {
      int m = this.getSelectedMode();
      boolean legacy = m == 0 || m == 1;
      boolean lagMode = m == 1;
      boolean hypixelMode = m == 3;
      boolean flag = m == 4;
      boolean flag2 = m == 5;
      this.maxHurtTimeMs.setVisible(legacy || flag2, this);
      this.maxHoldMs.setVisible(legacy || flag2, this);
      this.cooldownMs.setVisible(legacy, this);
      this.onlyWhenDamaged.setVisible(legacy || flag2, this);
      this.unblockOutOfRange.setVisible(legacy || flag, this);
      this.forceAttack.setVisible(legacy, this);
      this.lagChance.setVisible(lagMode || flag2, this);
      this.lagMaxDuration.setVisible(lagMode || flag2, this);
      this.preventDelayAttacks.setVisible(lagMode || flag2, this);
      this.blockAgainImmediately.setVisible(lagMode || flag2, this);
      this.onlyWithinRange.setVisible(flag2 && this.forceBlockAnimation.isToggled(), this);
      this.requireLmb.setVisible(!hypixelMode, this);
      this.requireRmb.setVisible(!hypixelMode, this);
      this.holdRightClick.setVisible(hypixelMode, this);
      if (this.isEnabled()) {
         this.syncMode();
      }
   }

   @Override
   public void guiButtonToggled(ButtonSetting buttonSetting) {
      this.guiUpdate();
   }

   @Override
   public void onSlide(SliderSetting sliderSetting) {
      this.guiUpdate();
   }

   @Override
   public void onEnable() {
      this.tickCounter = 0;
      this.activeMode = -1;
      this.resetState(false);
      this.syncMode();
   }

   private static int msToTicks(double ms) {
      return ms <= 0.0 ? 0 : (int)Math.ceil(ms / 50.0);
   }

   @Override
   public void onDisable() {
      int prev = this.activeMode;
      this.activeMode = -1;
      if (prev == 2) {
         this.rewound.disable();
         this.resetState(false);
      } else if (prev == 3) {
         this.hypixel.reset(true);
         this.resetState(false);
      } else if (prev == 4) {
         this.watchdog.disable();
         this.resetState(false);
      } else if (prev == 5) {
         this.slinky.disable();
         this.resetState(false);
      } else {
         this.resetState(true);
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onMouse(MouseEvent e) {
      int m = this.syncMode();
      if (m == 2) {
         if (e.button == 1 && this.rewound.eligible()) {
            e.setCanceled(true);
         }
      } else if (m != 3 && m != 5) {
         if (m == 4) {
            if (Utils.holdingSword()) {
               if (e.button == 1) {
                  if (this.watchdog.isActive() || this.watchdog.isVisualBlocking()) {
                     e.setCanceled(true);
                     return;
                  }

                  if (!this.hasGameplayInput() || !Utils.holdingSword() || this.isWatchdogYielding()) {
                     return;
                  }

                  if (this.isAlwaysUnblockMode() && this.currentTarget == null) {
                     if (!e.buttonstate && this.allowingAlwaysInteraction) {
                        this.allowingAlwaysInteraction = false;
                        return;
                     }

                     if (e.buttonstate && this.canInteractWhileAlwaysUnblocked()) {
                        this.allowingAlwaysInteraction = true;
                        return;
                     }
                  }

                  if (this.shouldSuppressWatchdogVanillaUse() || e.buttonstate && this.findWatchdogTarget() != null) {
                     e.setCanceled(true);
                  }
               }
            }
         } else if (this.hasGameplayInput() && Utils.holdingSword()) {
            if (ModuleManager.bedAura == null || !ModuleManager.bedAura.isActivelyMining()) {
               if (e.button == 1) {
                  if (this.isAlwaysUnblockMode()) {
                     if (!e.buttonstate && this.allowingAlwaysInteraction) {
                        this.allowingAlwaysInteraction = false;
                        return;
                     }

                     if (e.buttonstate && this.canInteractWhileAlwaysUnblocked()) {
                        this.releaseLag();
                        this.stopBlocking();
                        this.manualBlock = false;
                        this.allowingAlwaysInteraction = true;
                        return;
                     }
                  }

                  if (mc.gameSettings.keyBindUseItem.getKeyCode() == e.button - 100) {
                     this.controlsUseKey = true;
                  }

                  e.setCanceled(true);
               }
            }
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onRightClickMouse(RightClickMouseEvent e) {
      int m = this.syncMode();
      if (m == 2) {
         if (this.rewound.eligible()) {
            e.setCanceled(true);
         }
      } else if (m == 3) {
         if (this.hypixel.shouldSuppressUseDown()) {
            e.setCanceled(true);
         }
      } else if (m == 5) {
         this.slinky.onRightClickMouse(e);
      } else if (m == 4) {
         if (Utils.holdingSword()) {
            if (this.watchdog.isActive() || this.watchdog.isVisualBlocking() || this.shouldSuppressWatchdogVanillaUse()) {
               e.setCanceled(true);
            }
         }
      } else {
         if (this.shouldBlockVanillaUse()) {
            e.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onPreAttack(PreAttackEvent e) {
      int index = this.syncMode();
      if (index == 3 && this.hypixel.shouldCancelAttackClick() || index == 4 && this.watchdog.shouldCancelAttackClick()) {
         e.setCanceled(true);
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onUseItem(UseItemEvent e) {
      int m = this.syncMode();
      if (m == 2) {
         if (this.rewound.eligible()) {
            e.setCanceled(true);
         }
      } else if (m != 3 && m != 5) {
         if (m == 4) {
            if (Utils.holdingSword()) {
               if (this.watchdog.isActive() || this.watchdog.isVisualBlocking() || this.shouldSuppressWatchdogVanillaUse()) {
                  e.setCanceled(true);
               }
            }
         } else {
            if (this.hasGameplayInput() && (this.allowingAlwaysInteraction || this.shouldBlockVanillaUse() || this.isFakeBlockOutOfRange())) {
               e.setCanceled(true);
            }
         }
      }
   }

   @SubscribeEvent
   public void onRenderTick(RenderTickEvent e) {
      if (e.phase == Phase.START) {
         int m = this.syncMode();
         if (m == 2) {
            this.rewound.animation(this.forceBlockAnimation.isToggled() && mc.currentScreen == null);
         } else if (m != 3) {
            if (m == 4) {
               this.syncWatchdogBlockAnimation();
            } else if (m == 5) {
               this.syncSlinkyBlockAnimation();
            } else if (!this.hasGameplayInput()) {
               this.resetState(false);
            } else if (ModuleManager.bedAura != null && ModuleManager.bedAura.isActivelyMining()) {
               ReflectionUtils.setItemInUse(false);
            } else {
               this.syncBlockAnimation();
            }
         } else {
            ReflectionUtils.setItemInUse(this.forceBlockAnimation.isToggled() && mc.currentScreen == null && this.hypixel.isVisualBlocking());
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void onSendPacket(SendPacketEvent e) {
      int m = this.syncMode();
      if (m == 2) {
         this.rewound.packet(e.getPacket());
      } else if (m == 3) {
         if (e.getPacket() instanceof C09PacketHeldItemChange) {
            this.hypixel.reset(false);
         }
      } else if (m != 4 && m != 5) {
         if (ModuleManager.bedAura != null && ModuleManager.bedAura.isActivelyMining()) {
            this.releaseLag();
         } else if (this.isLagging && this.preventDelayAttacks.isToggled()) {
            if (e.getPacket() instanceof C02PacketUseEntity) {
               if (((C02PacketUseEntity)e.getPacket()).getAction() == Action.ATTACK) {
                  this.releaseLag();
                  if (this.blockAgainImmediately.isToggled() && Utils.holdingSword()) {
                     this.startBlocking(this.tickCounter);
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onWatchdogSendPacket(SendPacketEvent sendPacketEvent) {
      if (this.activeMode == 4) {
         this.watchdog.onSendPacket(sendPacketEvent);
      } else if (this.activeMode == 5) {
         this.slinky.onSendPacket(sendPacketEvent);
      }
   }

   @SubscribeEvent
   public void onReceivePacket(ReceivePacketEvent receivePacketEvent) {
      if (!receivePacketEvent.isCanceled() && this.activeMode == 4 && this.watchdog.isShouldBlock()) {
         if (receivePacketEvent.getPacket() instanceof S19PacketEntityStatus) {
            S19PacketEntityStatus packet = (S19PacketEntityStatus)receivePacketEvent.getPacket();
            if (packet.getOpCode() == 2 && mc.thePlayer != null && mc.theWorld != null) {
               if (((IAccessorS19PacketEntityStatus)packet).getEntityId() == mc.thePlayer.getEntityId()) {
                  this.watchdog.onPlayerHurt();
               }
            }
         }
      }
   }

   @SubscribeEvent
   public void onWorldUnload(Unload e) {
      if (this.activeMode == 4) {
         this.watchdog.hardReset();
         this.targetWasInRange = false;
         this.unblockedAfterLeavingRange = false;
         this.allowingAlwaysInteraction = false;
         this.currentTarget = null;
         ReflectionUtils.setItemInUse(false);
      } else if (this.activeMode == 5) {
         this.slinky.hardReset();
      } else {
         this.interruptInput(false);
      }
   }

   @SubscribeEvent
   public void onGuiOpen(GuiOpenEvent e) {
      if (e.gui != null) {
         this.interruptInput(true);
      }
   }

   private void interruptInput(boolean openingGui) {
      if (this.activeMode == 3) {
         this.hypixel.reset(openingGui);
      } else if (this.activeMode == 4) {
         this.watchdog.setShouldBlock(false);
         this.watchdog.stop(true);
         this.allowingAlwaysInteraction = false;
         ReflectionUtils.setItemInUse(false);
      } else if (this.activeMode == 5) {
         this.slinky.onGuiOpen();
      } else if (this.activeMode == 0 || this.activeMode == 1) {
         this.resetState(false);
      }
   }

   public void onRunTickMouseOver() {
      if (this.isEnabled() && this.syncMode() == 5) {
         this.slinky
            .onTick(
               this.range.getInput(),
               this.maxHurtTimeMs.getInput(),
               this.maxHoldMs.getInput(),
               this.lagChance.getInput(),
               this.lagMaxDuration.getInput(),
               this.preventDelayAttacks.isToggled(),
               this.blockAgainImmediately.isToggled(),
               this.forceBlockAnimation.isToggled(),
               this.onlyWithinRange.isToggled(),
               this.requireLmb.isToggled(),
               this.requireRmb.isToggled(),
               this.onlyWhenDamaged.isToggled(),
               this.ignoreTeammates.isToggled()
            );
      }
   }

   private boolean hasGameplayInput() {
      return Utils.nullCheck() && !mc.thePlayer.isDead && mc.currentScreen == null && mc.inGameHasFocus;
   }

   @SubscribeEvent(priority = EventPriority.HIGH)
   public void onWatchdogPrePlayerInteract(PrePlayerInteractEvent prePlayerInteractEvent) {
      if (this.syncMode() == 4) {
         this.watchdog.beginTick();
         if (!this.hasGameplayInput() || !mc.thePlayer.isEntityAlive() || !Utils.holdingSword() || this.isWatchdogYielding()) {
            this.watchdog.setShouldBlock(false);
            this.watchdog.stop(true);
            this.currentTarget = null;
            this.targetWasInRange = false;
            this.unblockedAfterLeavingRange = false;
            this.allowingAlwaysInteraction = false;
         } else if (this.allowingAlwaysInteraction) {
            this.watchdog.setShouldBlock(false);
            this.watchdog.stop(true);
         } else {
            EntityLivingBase watchdogTarget = this.findWatchdogTarget();
            this.currentTarget = watchdogTarget instanceof EntityPlayer ? (EntityPlayer)watchdogTarget : null;
            boolean flag = ModuleManager.killAura != null && ModuleManager.killAura.isEnabled();
            boolean flag2 = flag && !ModuleManager.killAura.isRequireMouseDown() && watchdogTarget != null;
            boolean flag3 = Mouse.isButtonDown(1);
            boolean flag4 = Mouse.isButtonDown(0) || flag2;
            boolean flag5 = watchdogTarget != null;
            boolean flag6 = this.targetWasInRange && !flag5;
            this.targetWasInRange = flag5;
            int input = (int)this.unblockOutOfRange.getInput();
            if (input != 0 || !flag3 || flag5) {
               this.unblockedAfterLeavingRange = false;
            }

            if (input == 0 && flag3 && flag6) {
               this.unblockedAfterLeavingRange = true;
            }

            boolean flag7 = flag5 && this.checkConditions(flag4, flag3);
            this.watchdog.setShouldBlock(flag7);
            if (!flag7) {
               this.watchdog.stop(true);
            } else {
               this.watchdog.tick(this::performWatchdogAttack);
            }
         }
      }
   }

   @SubscribeEvent
   public void onClientTick(ClientTickEvent clientTickEvent) {
      if (clientTickEvent.phase == Phase.END && this.activeMode == 4) {
         this.watchdog.tickEnd();
      }
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onHypixelPrePlayerInteract(PrePlayerInteractEvent e) {
      if (this.syncMode() == 3) {
         this.hypixel.tick(this.range.getInput(), this.ignoreTeammates.isToggled(), this.holdRightClick.isToggled());
      }
   }

   @SubscribeEvent
   public void onPrePlayerInteract(PrePlayerInteractEvent e) {
      int m = this.syncMode();
      if (m == 2) {
         this.rewound.conditions(this.rewoundConditions());
      } else if (m != 3 && m != 4 && m != 5) {
         this.forceAttackUnblocked = false;
         if (!this.hasGameplayInput()) {
            this.resetState(false);
         } else if (ModuleManager.bedAura != null && ModuleManager.bedAura.isActivelyMining()) {
            this.resetState(true);
         } else {
            int selfHurtTime = mc.thePlayer.hurtTime;
            boolean hurtAgain = selfHurtTime > this.lastSelfHurtTime;
            this.lastSelfHurtTime = selfHurtTime;
            if (!Utils.holdingSword()) {
               this.resetState(true);
            } else if (this.allowingAlwaysInteraction) {
               this.releaseLag();
               this.stopBlocking();
               this.manualBlock = false;
            } else {
               this.tickCounter++;
               int currentTick = this.tickCounter;
               if (!this.forceAttack.isToggled() || !mc.inGameHasFocus) {
                  this.pendingForceAttacks = 0;
               }

               if (this.hardResetHolding()) {
                  this.releaseLag();
                  this.manualBlock = false;
                  if (!this.isBlocking) {
                     this.startBlocking(currentTick);
                  }
               } else if (this.pendingForceAttacks > 0) {
                  this.forceAttackUnblocked = true;
                  this.releaseLag();
                  this.stopBlocking();
                  this.manualBlock = false;
               } else {
                  if (!this.isLagMode() && this.isLagging) {
                     this.releaseLag();
                  }

                  this.currentTarget = CombatTargeting.findTarget(this.range.getInput() * this.range.getInput(), this.ignoreTeammates.isToggled());
                  boolean killAuraAttacking = ModuleManager.killAura != null
                     && ModuleManager.killAura.isEnabled()
                     && !ModuleManager.killAura.isRequireMouseDown()
                     && this.currentTarget != null;
                  boolean rmbDown = Mouse.isButtonDown(1);
                  boolean lmbDown = Mouse.isButtonDown(0) || killAuraAttacking;
                  boolean hasTarget = this.currentTarget != null;
                  boolean conditionsMet = hasTarget && this.checkConditions(lmbDown, rmbDown);
                  boolean leftTargetRange = this.targetWasInRange && !hasTarget;
                  this.targetWasInRange = hasTarget;
                  int unblockMode = (int)this.unblockOutOfRange.getInput();
                  if (unblockMode != 0 || !rmbDown || hasTarget) {
                     this.unblockedAfterLeavingRange = false;
                  }

                  if (this.isAlwaysUnblockMode() && !hasTarget) {
                     this.releaseLag();
                     this.stopBlocking();
                     this.manualBlock = false;
                  } else if (unblockMode == 0 && rmbDown && leftTargetRange) {
                     if (this.isLagging) {
                        this.releaseLag();
                     }

                     this.stopBlocking();
                     this.manualBlock = false;
                     this.unblockedAfterLeavingRange = true;
                  } else {
                     if (hurtAgain) {
                        this.releaseLag();
                        this.stopBlocking();
                        this.manualBlock = false;
                     }

                     if (!conditionsMet && rmbDown) {
                        if (!this.unblockedAfterLeavingRange) {
                           if (this.isLagging) {
                              this.releaseLag();
                           }

                           if (!this.isBlocking) {
                              this.startBlocking(currentTick);
                           }

                           this.manualBlock = true;
                        }
                     } else {
                        if (this.manualBlock) {
                           this.stopBlocking();
                           this.manualBlock = false;
                        }

                        if (this.isLagging) {
                           int lagMaxTicks = msToTicks(this.lagMaxDuration.getInput());
                           boolean lagExpired = lagMaxTicks > 0 && this.lagStartTick >= 0 && currentTick - this.lagStartTick >= lagMaxTicks;
                           if (lagExpired || !conditionsMet) {
                              this.releaseLag();
                              if (lagExpired && this.blockAgainImmediately.isToggled() && conditionsMet) {
                                 this.startBlocking(currentTick);
                              }
                           }
                        }

                        if (!conditionsMet) {
                           this.stopBlocking();
                        } else {
                           if (!this.isBlocking && !this.isLagging && this.shouldPredictiveBlock()) {
                              this.startBlocking(currentTick);
                           }

                           if (this.isBlocking) {
                              int maxHoldTicks = msToTicks(this.maxHoldMs.getInput());
                              boolean timeExpired = maxHoldTicks > 0 && this.blockStartTick >= 0 && currentTick - this.blockStartTick >= maxHoldTicks;
                              if (timeExpired) {
                                 if (this.shouldStartLag()) {
                                    this.startLag(currentTick);
                                 }

                                 this.stopBlocking();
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

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onForceAttack(PrePlayerInteractEvent e) {
      int m = this.syncMode();
      if (m != 2 && m != 3 && m != 4 && m != 5) {
         if (this.forceAttack.isToggled() && Utils.nullCheck() && !mc.thePlayer.isDead && mc.currentScreen == null && mc.inGameHasFocus && Utils.holdingSword()
            )
          {
            if (ModuleManager.bedAura == null || !ModuleManager.bedAura.isActivelyMining()) {
               if (this.allowingAlwaysInteraction) {
                  this.pendingForceAttacks = 0;
               } else {
                  KeyBinding attackKey = mc.gameSettings.keyBindAttack;
                  if (this.hardResetHolding()) {
                     while (attackKey.isPressed()) {
                        this.pendingForceAttacks++;
                     }
                  } else if (this.pendingForceAttacks > 0 && !mc.thePlayer.isUsingItem()) {
                     for (int i = 0; i < this.pendingForceAttacks; i++) {
                        KeyBinding.onTick(attackKey.getKeyCode());
                     }

                     this.pendingForceAttacks = 0;
                  } else if (this.isBlocking || this.isLagging || mc.thePlayer.isBlocking() || this.pendingForceAttacks != 0) {
                     boolean attackPressed = attackKey.isPressed();
                     if (attackPressed || this.pendingForceAttacks != 0) {
                        if (mc.thePlayer.isUsingItem()) {
                           if (attackPressed) {
                              this.pendingForceAttacks++;
                           }

                           while (attackKey.isPressed()) {
                              this.pendingForceAttacks++;
                           }
                        } else {
                           KeyBinding.onTick(attackKey.getKeyCode());
                        }

                        this.forceAttackUnblocked = true;
                        this.releaseLag();
                        this.stopBlocking();
                        this.manualBlock = false;
                     }
                  }
               }
            }
         }
      }
   }

   private boolean checkConditions(boolean lmbDown, boolean rmbDown) {
      return this.requireLmb.isToggled() && !lmbDown ? false : !this.requireRmb.isToggled() || rmbDown;
   }

   private boolean shouldPredictiveBlock() {
      int ourHurtTime = mc.thePlayer.hurtTime;
      int triggerTick = (int)Math.round(this.maxHurtTimeMs.getInput() / 50.0);
      triggerTick = Math.max(1, Math.min(10, triggerTick));
      return ourHurtTime == triggerTick || !this.onlyWhenDamaged.isToggled() && ourHurtTime == 0;
   }

   private boolean shouldBlockVanillaUse() {
      return this.isEnabled() && (this.isLagging || this.forceAttackUnblocked) && this.hasGameplayInput() && Utils.holdingSword();
   }

   private void startBlocking(int currentTick) {
      if (!this.forceAttackUnblocked && Utils.holdingSword() && (!this.isCooldownActive() || this.hardResetHolding())) {
         int keyCode = mc.gameSettings.keyBindUseItem.getKeyCode();
         KeyBinding.setKeyBindState(keyCode, true);
         this.controlsUseKey = true;
         KeyBinding.onTick(keyCode);
         this.isBlocking = true;
         this.blockStartTick = currentTick;
         this.syncBlockAnimation();
      }
   }

   private void stopBlocking() {
      boolean wasBlocking = this.isBlocking;
      KeyBinding useKey = mc.gameSettings.keyBindUseItem;
      if (useKey.isKeyDown()) {
         this.controlsUseKey = true;
      }

      KeyBinding.setKeyBindState(useKey.getKeyCode(), false);
      this.isBlocking = false;
      this.blockStartTick = -1;
      if (wasBlocking) {
         this.lastBlockEndTimeMs = System.currentTimeMillis();
      }

      this.syncBlockAnimation();
   }

   private boolean isCooldownActive() {
      double cooldown = this.cooldownMs.getInput();
      return cooldown > 0.0 && this.lastBlockEndTimeMs > 0L && System.currentTimeMillis() - this.lastBlockEndTimeMs < cooldown;
   }

   private boolean shouldStartLag() {
      if (!this.isLagMode()) {
         return false;
      } else {
         double chance = this.lagChance.getInput();
         if (chance <= 0.0) {
            return false;
         } else {
            return chance >= 100.0 ? true : Math.random() * 100.0 < chance;
         }
      }
   }

   private void startLag(int currentTick) {
      if (!this.isLagging) {
         int lagReferenceTick = this.blockStartTick >= 0 ? this.blockStartTick : currentTick;
         int lagMaxTicks = msToTicks(this.lagMaxDuration.getInput());
         if (lagMaxTicks <= 0 || currentTick - lagReferenceTick < lagMaxTicks) {
            this.outboundLag = new LagRequest(EnumLagDirection.ONLY_OUTBOUND, new ModuleBackedTimeout(this));
            Raven.lagHandler.requestLag(this.outboundLag);
            this.isLagging = true;
            this.lagStartTick = lagReferenceTick;
            this.syncBlockAnimation();
         }
      }
   }

   private void releaseLag() {
      if (this.isLagging) {
         this.clearLag();
         this.syncBlockAnimation();
      }
   }

   private void clearLag() {
      if (this.outboundLag != null) {
         this.outboundLag.getTimeout().forceTimeOut();
         this.outboundLag = null;
      }

      this.isLagging = false;
      this.lagStartTick = -1;
   }

   public boolean isWatchdogMode() {
      return this.isEnabled() && this.activeMode == 4;
   }

   public double getRange() {
      return this.range.getInput();
   }

   public boolean isWatchdogControllingAttacks() {
      return this.isEnabled() && this.activeMode == 4 && this.watchdog.isControllingAttacks();
   }

   public boolean isWatchdogActive() {
      return this.isEnabled() && this.activeMode == 4 && this.watchdog.isActive();
   }

   public boolean isWatchdogClientVisualOnly() {
      return this.isEnabled() && this.activeMode == 4 && Utils.nullCheck() && Utils.holdingSword() && this.watchdog.isClientVisualOnly();
   }

   public boolean shouldForceUseDown() {
      if (!this.isEnabled()) {
         return false;
      } else if (this.activeMode == 3) {
         return this.hypixel.shouldForceUseDown();
      } else {
         return this.activeMode == 4 ? this.watchdog.shouldForceUseDown() : false;
      }
   }

   public boolean shouldSuppressUseDown() {
      if (!this.isEnabled()) {
         return false;
      } else if (this.activeMode == 3) {
         return this.hypixel.shouldSuppressUseDown();
      } else {
         return this.activeMode != 4 ? false : !this.watchdog.shouldForceUseDown() && this.shouldSuppressWatchdogVanillaUse();
      }
   }

   public boolean isActive() {
      if (!this.isEnabled()) {
         return false;
      } else if (this.activeMode == 3) {
         return this.hypixel.isHoldingUse() || this.hypixel.isUnblockingForAttack();
      } else if (this.activeMode == 4) {
         return this.watchdog.isActive();
      } else if (this.activeMode == 5) {
         return this.slinky.isActive();
      } else {
         return this.activeMode == 2 ? this.rewound.blocking() : this.isBlocking || this.isLagging;
      }
   }

   private boolean isLagMode() {
      return this.getSelectedMode() == 1;
   }

   public boolean isLagGuarding() {
      return this.isEnabled() && (this.activeMode == 1 && (this.isBlocking || this.isLagging) || this.activeMode == 5 && this.slinky.isLagging());
   }

   public boolean isSlinkyPacketActive() {
      return this.isEnabled() && this.activeMode == 5 && (this.slinky.isLagging() || this.slinky.isFlushing());
   }

   private boolean hardResetHolding() {
      return this.isLagMode() && ModuleManager.velocity != null && ModuleManager.velocity.isHardResetHolding();
   }

   private boolean isAlwaysUnblockMode() {
      int unblockMode = (int)this.unblockOutOfRange.getInput();
      return unblockMode == 1 || unblockMode == 2;
   }

   private boolean isFakeBlockOutOfRange() {
      return this.isEnabled()
         && (int)this.unblockOutOfRange.getInput() == 2
         && this.currentTarget == null
         && Utils.nullCheck()
         && !mc.thePlayer.isDead
         && mc.currentScreen == null
         && Utils.holdingSword()
         && (ModuleManager.bedAura == null || !ModuleManager.bedAura.isActivelyMining());
   }

   private boolean canInteractWhileAlwaysUnblocked() {
      MovingObjectPosition hit = mc.objectMouseOver;
      if (hit == null) {
         return false;
      } else if (hit.typeOfHit == MovingObjectType.BLOCK) {
         return BlockUtils.isInteractable(hit);
      } else if (hit.typeOfHit == MovingObjectType.ENTITY && hit.entityHit != null) {
         Entity entity = hit.entityHit;
         return !(entity instanceof EntityPlayer) || AntiBot.isBot(entity);
      } else {
         return false;
      }
   }

   private void syncBlockAnimation() {
      int m = this.getSelectedMode();
      if (m == 2) {
         this.rewound.animation(this.isEnabled() && this.forceBlockAnimation.isToggled() && mc.currentScreen == null);
      } else if (m == 3) {
         ReflectionUtils.setItemInUse(this.isEnabled() && this.forceBlockAnimation.isToggled() && mc.currentScreen == null && this.hypixel.isVisualBlocking());
      } else if (m == 4) {
         this.syncWatchdogBlockAnimation();
      } else if (m == 5) {
         this.syncSlinkyBlockAnimation();
      } else {
         boolean killAuraAttacking = ModuleManager.killAura != null
            && ModuleManager.killAura.isEnabled()
            && !ModuleManager.killAura.isRequireMouseDown()
            && this.currentTarget != null;
         boolean requiredMouseButtonsDown = this.checkConditions(Mouse.isButtonDown(0) || killAuraAttacking, Mouse.isButtonDown(1));
         boolean continuousUndamagedBlock = !this.onlyWhenDamaged.isToggled() && this.currentTarget != null && !this.allowingAlwaysInteraction;
         boolean shouldAnimate = this.forceBlockAnimation.isToggled()
            && Utils.nullCheck()
            && mc.currentScreen == null
            && Utils.holdingSword()
            && requiredMouseButtonsDown
            && (continuousUndamagedBlock || this.isBlocking || this.isLagging);
         boolean fakeBlock = this.isFakeBlockOutOfRange()
            && mc.inGameHasFocus
            && !this.allowingAlwaysInteraction
            && Utils.isBindDown(mc.gameSettings.keyBindUseItem);
         ReflectionUtils.setItemInUse(shouldAnimate || fakeBlock);
      }
   }

   private void resetState(boolean restorePhysicalUse) {
      this.pendingForceAttacks = 0;
      this.forceAttackUnblocked = false;
      this.clearLag();
      if (this.controlsUseKey) {
         KeyBinding useKey = mc.gameSettings.keyBindUseItem;
         boolean held = restorePhysicalUse && this.hasGameplayInput() && Utils.isBindDown(useKey);
         KeyBinding.setKeyBindState(useKey.getKeyCode(), held);
         this.controlsUseKey = false;
      }

      this.isBlocking = false;
      this.blockStartTick = -1;
      this.manualBlock = false;
      this.targetWasInRange = false;
      this.unblockedAfterLeavingRange = false;
      this.allowingAlwaysInteraction = false;
      this.lastBlockEndTimeMs = 0L;
      this.currentTarget = null;
      this.lastSelfHurtTime = 0;
      ReflectionUtils.setItemInUse(false);
   }

   private int getSelectedMode() {
      int m = (int)this.mode.getInput();
      return m >= 0 && m <= 5 ? m : 0;
   }

   private int syncMode() {
      int selected = this.getSelectedMode();
      if (selected == this.activeMode) {
         return selected;
      }

      int prev = this.activeMode;
      this.activeMode = selected;
      if (prev == 2) {
         this.rewound.disable();
      } else if (prev == 3) {
         this.hypixel.reset(true);
      } else if (prev == 4) {
         this.watchdog.disable();
      } else if (prev == 5) {
         this.slinky.disable();
      } else if (prev == 0 || prev == 1) {
         if (selected == 2 || selected == 3 || selected == 4 || selected == 5) {
            this.resetState(true);
         } else if (selected == 0 && this.isLagging) {
            this.releaseLag();
         }
      }

      if (selected == 2) {
         this.rewound.enable();
      } else if (selected == 3) {
         this.hypixel.reset(false);
      } else if (selected == 4) {
         this.watchdog.hardReset();
         this.resetState(false);
      } else if (selected == 5) {
         this.slinky.hardReset();
         this.resetState(false);
      } else if (prev == 2 || prev == 3 || prev == 4 || prev == 5) {
         this.resetState(false);
      }

      return selected;
   }

   private void syncSlinkyBlockAnimation() {
      boolean flag = this.isEnabled()
         && this.forceBlockAnimation.isToggled()
         && mc.currentScreen == null
         && Utils.nullCheck()
         && Utils.holdingSword()
         && this.slinky.isFakeAnimationThisTick();
      ReflectionUtils.setItemInUse(flag);
   }

   private void syncWatchdogBlockAnimation() {
      boolean flag = this.isWatchdogFakeBlockOutOfRange();
      boolean flag2 = this.isEnabled()
         && this.forceBlockAnimation.isToggled()
         && mc.currentScreen == null
         && Utils.nullCheck()
         && Utils.holdingSword()
         && (this.watchdog.isVisualBlocking() || flag);
      ReflectionUtils.setItemInUse(flag2);
   }

   private void performWatchdogAttack() {
      if (ModuleManager.killAura != null && ModuleManager.killAura.isEnabled() && KillAura.target != null) {
         ModuleManager.killAura.performWatchdogAttack();
      } else if (Timer.shouldProcessPlayerActions()) {
         if ((ModuleManager.velocity == null || !ModuleManager.velocity.reduceAttackedThisTick())
            && (ModuleManager.antiKnockback == null || !ModuleManager.antiKnockback.shouldDisableAttack())) {
            MovingObjectPosition objectMouseOver2 = mc.objectMouseOver;
            if ((objectMouseOver2 == null || objectMouseOver2.typeOfHit != MovingObjectType.ENTITY) && ModuleManager.reach != null && ModuleManager.reach.isEnabled() && Reach.call()) {
               objectMouseOver2 = mc.objectMouseOver;
            }

            if (objectMouseOver2 != null && objectMouseOver2.typeOfHit == MovingObjectType.ENTITY && objectMouseOver2.entityHit instanceof EntityLivingBase entityLivingBase) {
               if (entityLivingBase.isEntityAlive() && entityLivingBase != mc.thePlayer) {
                  if (!(
                     entityLivingBase instanceof EntityPlayer entityPlayer
                        && (AntiBot.isBot(entityPlayer) || Utils.isFriended(entityPlayer) || this.ignoreTeammates.isToggled() && Utils.isTeammate(entityPlayer))
                  )) {
                     if (InClientVia.ready()) {
                        AttackOrder.sendFixedAttack(mc.thePlayer, entityLivingBase);
                     } else {
                        mc.thePlayer.swingItem();
                        mc.playerController.attackEntity(mc.thePlayer, entityLivingBase);
                     }
                  }
               }
            }
         }
      }
   }

   private EntityLivingBase findWatchdogTarget() {
      double input = this.range.getInput();
      KillAura killAura2 = ModuleManager.killAura;
      return killAura2 == null
            || !killAura2.isEnabled()
            || KillAura.target == null
            || KillAura.target.isDead
            || !KillAura.target.isEntityAlive()
            || KillAura.target.worldObj != mc.theWorld
            || !(RotationUtils.distanceFromEyeToClosestOnAABB(KillAura.target) <= input)
            || this.ignoreTeammates.isToggled() && KillAura.target instanceof EntityPlayer && Utils.isTeammate(KillAura.target)
         ? CombatTargeting.findTarget(input * input, this.ignoreTeammates.isToggled())
         : KillAura.target;
   }

   private boolean isWatchdogYielding() {
      Scaffold module = (Scaffold)ModuleManager.getModule(Scaffold.class);
      if (!Scaffold.active && (module == null || !module.isEnabled() && !module.isControllingUse())) {
         return ModuleManager.bedAura != null && ModuleManager.bedAura.isActivelyMining() ? true : AutoBlockin.active;
      } else {
         return true;
      }
   }

   private boolean shouldSuppressWatchdogVanillaUse() {
      if (!this.isEnabled() || this.activeMode != 4 || !this.hasGameplayInput() || !Utils.holdingSword() || this.isWatchdogYielding()) {
         return false;
      } else if (this.allowingAlwaysInteraction) {
         return false;
      } else {
         return this.currentTarget == null && this.isAlwaysUnblockMode()
            ? true
            : (int)this.unblockOutOfRange.getInput() == 0 && this.unblockedAfterLeavingRange;
      }
   }

   private boolean isWatchdogFakeBlockOutOfRange() {
      return this.isEnabled()
         && this.activeMode == 4
         && (int)this.unblockOutOfRange.getInput() == 2
         && this.currentTarget == null
         && Utils.nullCheck()
         && !mc.thePlayer.isDead
         && mc.currentScreen == null
         && mc.inGameHasFocus
         && Utils.holdingSword()
         && !this.isWatchdogYielding()
         && !this.allowingAlwaysInteraction
         && Utils.isBindDown(mc.gameSettings.keyBindUseItem);
   }

   private boolean rewoundConditions() {
      if (!Utils.nullCheck() || mc.thePlayer.isDead || mc.currentScreen != null || !Utils.holdingSword()) {
         return false;
      }

      if (ModuleManager.bedAura != null && ModuleManager.bedAura.isActivelyMining()) {
         return false;
      }

      if (AutoBlockin.active) {
         return false;
      }

      Scaffold scaffold = (Scaffold)ModuleManager.getModule(Scaffold.class);
      if (scaffold != null && scaffold.isControllingUse()) {
         return false;
      }

      EntityLivingBase target = ModuleManager.killAura != null && ModuleManager.killAura.isEnabled() ? KillAura.target : null;
      if (target == null || target.isDead || mc.thePlayer.getDistanceSqToEntity(target) > this.range.getInput() * this.range.getInput()) {
         target = CombatTargeting.findTarget(this.range.getInput() * this.range.getInput(), this.ignoreTeammates.isToggled());
      }

      if (target != null && !target.isDead) {
         if (this.ignoreTeammates.isToggled() && target instanceof EntityPlayer player && Utils.isTeammate(player)) {
            return false;
         } else {
            boolean automatic = ModuleManager.killAura != null && ModuleManager.killAura.isEnabled() && !ModuleManager.killAura.isRequireMouseDown();
            return this.checkConditions(
               !this.requireLmb.isToggled() || automatic || Mouse.isButtonDown(0), !this.requireRmb.isToggled() || Mouse.isButtonDown(1)
            );
         }
      } else {
         return false;
      }
   }

   @SubscribeEvent
   public void onRewoundMotion(PreMotionEvent event) {
      if (this.syncMode() == 2) {
         this.rewound.conditions(this.rewoundConditions());
         this.rewound.motion();
         this.rewound.animation(this.forceBlockAnimation.isToggled());
      }
   }
}
