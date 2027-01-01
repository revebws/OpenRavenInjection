package keystrokesmod.module.impl.player.autoplace;

import java.util.HashSet;
import keystrokesmod.module.impl.player.AutoPlace;
import keystrokesmod.script.ScriptDefaults;
import keystrokesmod.script.model.Block;
import keystrokesmod.script.model.Entity;
import keystrokesmod.script.model.ItemStack;
import keystrokesmod.script.model.PlayerState;
import keystrokesmod.script.model.Vec3;
import keystrokesmod.script.packet.clientbound.S23;
import keystrokesmod.script.packet.clientbound.SPacket;
import keystrokesmod.script.packet.serverbound.C02;
import keystrokesmod.script.packet.serverbound.C07;
import keystrokesmod.script.packet.serverbound.C08;
import keystrokesmod.script.packet.serverbound.C0B;
import keystrokesmod.script.packet.serverbound.CPacket;

public final class TellyScript extends ScriptDefaults {
   private final AutoPlace settings;
   int activeTellyMode = 0;
   boolean speed_flatMode = false;
   boolean speed_diagonalMode = false;
   int lastPlacementMissTick = Integer.MIN_VALUE;
   int speed_lastPlacementMissTick = Integer.MIN_VALUE;
   int[] authorizedSupport = null;
   int authorizedFace = -1;
   boolean autoStartBlocked = false;
   String normalWaitReason = "";
   boolean cameraActive = false;
   boolean cameraSwapped = false;
   int cameraStartTick = 0;
   float cameraStartYaw;
   float cameraStartPitch;
   float cameraEaseTargetYaw;
   float cameraHandoffArc = 0.0F;
   float cameraYaw;
   float cameraPitch;
   float cameraPrevYaw;
   float cameraPrevPitch;
   float cameraShownYaw;
   float cameraShownPitch;
   float cameraAimYaw;
   float cameraAimPitch;
   boolean armed = false;
   boolean running = false;
   int normalHand = 1;
   boolean normalPreparing = false;
   int normalPrepareTicks = 0;
   int cyclePhase = 0;
   float baseYaw = 0.0F;
   int travelX = 0;
   int travelZ = 0;
   int laneAxis = 0;
   int laneStart = 0;
   int laneY = 0;
   int cycleCount = 0;
   int dbgPlaced = 0;
   int dbgMissed = 0;
   int[] lastPlacedPos = null;
   boolean wasOnGround = false;
   boolean phaseLocked = false;
   double spacingTarget = 0.0;
   boolean spacingTargetValid = false;
   int spacingActionPhase = -1;
   float spacingActionForward = 0.0F;
   double spacingLastError = 0.0;
   int currentTick = Integer.MIN_VALUE;
   int placedTick = Integer.MIN_VALUE;
   long c08Count = 0L;
   HashSet<String> ghostBlocks = new HashSet<>();
   float appliedYaw = 0.0F;
   float appliedPitch = 0.0F;
   long freezeLastTickAt = 0L;
   int initialHolds = 0;
   final float PITCH_OFFSET = -5.5F;
   final int LOCK_PHASE = 13;
   final int SPACING_LEARN_CYCLE = 3;
   final double SPACING_DEADBAND = 0.09;
   final double SPACING_SANE_BAND = 0.6;
   final double SPACING_IMPULSE = 0.222;
   final int[] SPACING_PHASES = new int[]{3, 4, 5, 7, 17, 19};
   final String[] MOVEMENT_KEYS = new String[]{"forward", "back", "left", "right", "jump", "sneak", "sprint"};
   final String REPLACEABLE_NAMES = ",air,water,flowing_water,lava,flowing_lava,fire,tallgrass,deadbush,snow_layer,double_plant,vine,sapling,yellow_flower,red_flower,brown_mushroom,red_mushroom,wheat,carrots,potatoes,nether_wart,reeds,";
   final String UNPLACEABLE_NAMES = ",snow_layer,daylight_detector,beacon,end_portal_frame,end_portal,lever,double_plant,waterlily,tripwire_hook,tallgrass,ladder,gravel,clay,sand,soul_sand,chest,trapped_chest,ender_chest,furnace,lit_furnace,jukebox,enchanting_table,dropper,dispenser,hopper,anvil,noteblock,crafting_table,mob_spawner,brewing_stand,bed,";
   final String[] UNPLACEABLE_CONTAINS = "stairs slab fence pane rail door torch pumpkin flower sapling banner button skull web carpet cactus sign mushroom"
      .split(" ");
   final String[] FACE_NAMES = new String[]{"DOWN", "UP", "NORTH", "SOUTH", "WEST", "EAST"};
   final int[][] FACE_OFFSETS = new int[][]{{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
   float[] yawCurve = new float[]{
      91.68F,
      98.88F,
      78.94F,
      37.45F,
      1.61F,
      -21.69F,
      -33.98F,
      -35.8F,
      -34.64F,
      -33.85F,
      -33.06F,
      -31.55F,
      -29.26F,
      -26.65F,
      -24.19F,
      -21.07F,
      -18.84F,
      -17.06F,
      -8.87F,
      2.61F,
      41.94F
   };
   float[] pitchCurve = new float[]{
      64.31F,
      59.95F,
      60.57F,
      61.46F,
      60.64F,
      58.89F,
      56.91F,
      56.63F,
      58.65F,
      61.63F,
      64.2F,
      66.74F,
      68.69F,
      70.64F,
      73.01F,
      75.37F,
      77.46F,
      78.56F,
      78.9F,
      77.22F,
      72.25F
   };
   float[] forwardCurve = new float[]{
      1.0F, 1.0F, 0.0F, 0.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, 1.0F
   };
   float[] strafeCurve = new float[]{
      -1.0F, -1.0F, -1.0F, -1.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -1.0F, -1.0F, -1.0F, -1.0F
   };
   boolean speed_armed = false;
   boolean speed_running = false;
   boolean speed_entryMode = true;
   int speed_phase = 0;
   float speed_baseYaw = 0.0F;
   float speed_entryLaneYaw = 0.0F;
   int speed_hand = 1;
   int speed_travelX = 0;
   int speed_travelZ = 0;
   int speed_laneAxis = 0;
   int[] speed_anchor = null;
   int[][] speed_targets = null;
   int[][] speed_supports = null;
   int[] speed_faces = null;
   int speed_cycleCount = 0;
   int speed_dbgPlaced = 0;
   int speed_dbgMissed = 0;
   boolean speed_wasOnGround = false;
   boolean speed_runUp = false;
   int speed_runUpTicks = 0;
   int speed_launchHold = 0;
   double speed_lastLaunchGap = 0.0;
   boolean speed_driftTrimActive = false;
   boolean speed_glideTrimActive = false;
   int flat_laneActionPhase = -1;
   float flat_laneActionStrafe = -1.0F;
   int speed_rescueHold = 0;
   int[] speed_lipBlock = null;
   int speed_currentTick = Integer.MIN_VALUE;
   int speed_placedTick = Integer.MIN_VALUE;
   long speed_c08Count = 0L;
   long speed_startUseSuppressionUntil = 0L;
   HashSet<String> speed_ghostBlocks = new HashSet<>();
   float speed_appliedYaw = 0.0F;
   float speed_appliedPitch = 0.0F;
   boolean speed_appliedValid = false;
   float speed_lastPitch = 60.0F;
   boolean speed_lastPitchValid = false;
   float speed_solvedYaw = 0.0F;
   float speed_solvedPitch = 60.0F;
   float speed_yawTrim = 0.0F;
   float speed_pitchTrim = 0.0F;
   long speed_freezeLastTickAt = 0L;
   int speed_initialHolds = 0;
   final float speed_PITCH_DEVIATION = 9.0F;
   final float speed_AIM_BIAS = 8.0F;
   final float speed_YAW_DEVIATION = 14.0F;
   final float speed_PITCH_RATE = 14.0F;
   final float speed_YAW_TRIM_RATE = 12.0F;
   final float speed_PITCH_TRIM_RATE = 7.0F;
   final float flat_YAW_DEVIATION = 42.0F;
   final float flat_YAW_TRIM_RATE = 18.0F;
   final float flat_PITCH_DEVIATION = 16.0F;
   float[] flat_yawCurve = new float[]{-18.0F, -86.5F, -147.0F, -150.0F, -146.0F, -141.5F, -137.0F, -139.0F, -96.0F, -31.0F, -18.0F};
   float[] flat_pitchCurve = new float[]{42.0F, 54.0F, 65.0F, 70.5F, 75.0F, 75.0F, 77.5F, 77.0F, 68.0F, 51.0F, 42.0F};
   float[] flat_forwardCurve = new float[]{1.0F, 0.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, 1.0F, 1.0F, 1.0F};
   float[] flat_strafeCurve = new float[]{-1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F};
   float[] speed_yawCurve = new float[]{-13.0F, -40.0F, -112.0F, -161.0F, -160.0F, -155.0F, -146.0F, -145.0F, -147.0F, -53.0F, -20.0F};
   float[] speed_pitchCurve = new float[]{37.0F, 43.0F, 57.0F, 62.0F, 63.0F, 63.0F, 64.0F, 69.0F, 68.5F, 59.0F, 45.0F};
   float[] speed_forwardCurve = new float[]{1.0F, 1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, 1.0F, 1.0F};
   float[] speed_strafeCurve = new float[]{-1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F};
   float[] speed_entryYaw = new float[]{0.0F, -4.0F, -28.0F, -75.0F, -130.0F, -164.0F, -165.0F, -156.0F, -138.0F, -133.0F, -128.0F, -79.0F, -28.0F};
   float[] speed_entryPitch = new float[]{45.0F, 45.0F, 47.0F, 51.0F, 51.0F, 54.0F, 65.0F, 75.0F, 80.0F, 81.0F, 76.0F, 72.0F, 58.0F};
   float[] speed_entryForward = new float[]{1.0F, 1.0F, 0.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, 1.0F, 1.0F};
   float[] speed_entryStrafe = new float[]{0.0F, 0.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F, -1.0F};
   final int speed_CYCLE_AIR_LAST = 8;
   final int speed_CYCLE_LAND = 9;
   final int speed_ENTRY_AIR_LAST = 11;
   final int speed_ENTRY_LAND = 12;
   final double speed_DRIFT_HOLD = 0.6;
   final double speed_GLIDE_HOLD = 0.15;
   final int speed_GLIDE_TRIM_FROM = 4;
   final int speed_GLIDE_TRIM_TO = 7;
   final int speed_RUNUP_LIMIT = 80;
   final double speed_LAUNCH_EDGE = 0.18;
   final double speed_ENTRY_LAUNCH_EDGE = 0.18;
   final int speed_LAUNCH_HOLD_LIMIT = 4;
   final int speed_ENTRY_RESCUE_FROM = 10;
   final float speed_RESCUE_YAW_RATE = 25.0F;
   final float speed_CLUTCH_PITCH_DEVIATION = 16.0F;
   final int speed_PITCH_SOLVE_FROM_CYCLE = 3;
   final int speed_PITCH_SOLVE_FROM_ENTRY = 4;
   final float flat_ENTRY_YAW_RATE = 32.0F;
   final float flat_ENTRY_PITCH_RATE = 10.0F;
   float flat_entryYawStep = 0.0F;
   float flat_entryPitchStep = 0.0F;
   final int speed_SWEEP_STEPS = 6;
   float[] diagonal_yawCurve = new float[]{22.6F, 80.8F, 157.2F, 172.1F, 171.8F, 170.5F, 169.8F, 169.9F, 136.7F, 53.5F};
   float[] diagonal_pitchCurve = new float[]{42.7F, 54.6F, 64.9F, 68.6F, 69.4F, 70.1F, 71.9F, 73.9F, 72.2F, 56.9F};
   final double diagonal_LAUNCH_ALONG = 0.8;
   static final double diagonal_LAND_ALONG = 0.25;
   int diagonal_lastInputTick = Integer.MIN_VALUE;

   public TellyScript(AutoPlace autoPlace) {
      this.settings = autoPlace;
   }

   boolean button(String text) {
      return this.settings.button(text);
   }

   double slider(String text) {
      return this.settings.slider(text);
   }

   void ignoreMouseLook(Entity entity) {
      if (this.cameraActive && !this.cameraSwapped && entity != null && this.button("Real View")) {
         float yaw = entity.getYaw() - this.cameraShownYaw;
         float pitch = entity.getPitch() - this.cameraShownPitch;
         entity.setPrevYaw(entity.getPrevYaw() - yaw);
         entity.setPrevPitch(entity.getPrevPitch() - pitch);
         entity.setYaw(this.cameraShownYaw);
         entity.setPitch(this.cameraShownPitch);
      }
   }

   void captureCamera(Entity entity) {
      this.ignoreMouseLook(entity);
      this.cameraYaw = entity.getYaw();
      this.cameraPitch = entity.getPitch();
      this.cameraPrevYaw = entity.getPrevYaw();
      this.cameraPrevPitch = entity.getPrevPitch();
      this.cameraSwapped = true;
   }

   void beginCameraTick() {
      Entity player = ScriptDefaults.client.getPlayer();
      if (this.cameraActive && !this.cameraSwapped && player != null) {
         this.captureCamera(player);
         player.setYaw(this.cameraAimYaw);
         player.setPitch(this.cameraAimPitch);
      }
   }

   void writeTellyRotation(Entity entity, float value, float value2) {
      if (!this.cameraActive) {
         this.cameraActive = true;
         this.cameraStartTick = this.placementTick(entity);
         this.cameraEaseTargetYaw = this.cameraStartYaw = this.cameraShownYaw = entity.getYaw();
         this.cameraStartPitch = this.cameraShownPitch = entity.getPitch();
      }

      if (!this.cameraSwapped) {
         this.captureCamera(entity);
      }

      this.cameraHandoffArc = 0.0F;
      this.cameraEaseTargetYaw = this.cameraEaseTargetYaw + this.cameraArc(value - this.cameraEaseTargetYaw);
      this.cameraAimYaw = value;
      this.cameraAimPitch = value2;
      entity.setYaw(value);
      entity.setPitch(value2);
   }

   float cameraArc(float value) {
      float value2 = this.wrapAngle(value);
      return value2 == -180.0F && value > 0.0F ? 180.0F : value2;
   }

   void finishCameraTick() {
      Entity player = ScriptDefaults.client.getPlayer();
      if (this.cameraActive && this.cameraSwapped && player != null) {
         if (!this.button("Real View")) {
            player.setYaw(this.cameraYaw);
            player.setPitch(this.cameraPitch);
            player.setPrevYaw(this.cameraPrevYaw);
            player.setPrevPitch(this.cameraPrevPitch);
            ScriptDefaults.client.setRenderArmYaw(this.cameraYaw);
            ScriptDefaults.client.setRenderArmPitch(this.cameraPitch);
         } else {
            boolean flag = this.activeTellyMode == 1 && this.running;
            float value = flag ? 1.0F : this.clamp((this.placementTick(player) - this.cameraStartTick) / 5.0F, 0.0F, 1.0F);
            float value2 = value * value * (3.0F - 2.0F * value);
            float value3 = value < 1.0F ? this.cameraStartYaw + (this.cameraEaseTargetYaw - this.cameraStartYaw) * value2 : this.cameraEaseTargetYaw;
            float value4 = this.cameraYaw + this.cameraArc(value3 - this.cameraYaw);
            if (this.cameraHandoffArc != 0.0F) {
               float value5 = this.cameraYaw + this.cameraHandoffArc;
               value4 = value5 + this.cameraArc(this.cameraAimYaw - value5);
            }

            float value6 = value < 1.0F ? this.cameraStartPitch + (this.cameraAimPitch - this.cameraStartPitch) * value2 : this.cameraAimPitch;
            player.setYaw(value4);
            player.setPitch(value6);
            if (this.cameraHandoffArc != 0.0F) {
               player.setPrevYaw(this.cameraYaw);
            } else if (!flag && this.placementTick(player) - this.cameraStartTick > 5) {
               player.setPrevYaw(value4 - this.cameraArc(value4 - player.getPrevYaw()));
            } else {
               player.setPrevYaw(value4 - this.cameraArc(value4 - this.cameraYaw));
               player.setPrevPitch(this.cameraPitch);
               ScriptDefaults.client.setRenderArmYaw(value4);
               ScriptDefaults.client.setRenderArmPitch(value6);
            }
         }

         this.cameraShownYaw = player.getYaw();
         this.cameraShownPitch = player.getPitch();
         this.cameraHandoffArc = 0.0F;
         this.cameraSwapped = false;
      }
   }

   void releaseCamera() {
      if (!this.running && !this.speed_running) {
         Entity player = ScriptDefaults.client.getPlayer();
         if (this.cameraSwapped && player != null) {
            player.setYaw(this.cameraYaw);
            player.setPitch(this.cameraPitch);
            player.setPrevYaw(this.cameraPrevYaw);
            player.setPrevPitch(this.cameraPrevPitch);
            ScriptDefaults.client.setRenderArmYaw(this.cameraYaw);
            ScriptDefaults.client.setRenderArmPitch(this.cameraPitch);
         }

         this.cameraActive = this.cameraSwapped = false;
      }
   }

   boolean physicalMoveKey(String text) {
      int keyCode = ScriptDefaults.keybinds.getKeyCode(text);
      return keyCode >= 0 && ScriptDefaults.keybinds.isKeyDown(keyCode);
   }

   void tryAutoStart() {
      boolean flag = this.physicalMoveKey("forward");
      boolean flag2 = this.physicalMoveKey("back");
      boolean flag3 = this.physicalMoveKey("right");
      boolean flag4 = this.physicalMoveKey("left");
      if (!flag && !flag2) {
         this.autoStartBlocked = false;
         this.normalWaitReason = "";
      }

      Entity player2 = ScriptDefaults.client.getPlayer();
      if (!this.autoStartBlocked
         && player2 != null
         && !player2.isDead()
         && player2.onGround()
         && ScriptDefaults.client.getScreen().isEmpty()
         && !ScriptDefaults.client.isSneak()
         && !this.physicalMoveKey("sneak")
         && !this.physicalMoveKey("jump")
         && (!flag4 || !flag3)
         && flag != flag2) {
         if (flag2) {
            if ((flag3 || flag4) && this.tellyEnabled()) {
               int[] indexs = this.normalEdgeSupport(player2);
               if (indexs != null) {
                  if (!this.isUsableBlockStack(player2.getHeldItem())) {
                     this.handleAutoSwap(player2);
                  }

                  if (!this.isUsableBlockStack(player2.getHeldItem())) {
                     this.normalWaiting("no usable blocks in the hotbar");
                  } else {
                     this.normalWaitReason = "";
                     this.beginAutomation(indexs, player2.getYaw());
                     if (this.running) {
                        this.activeTellyMode = 1;
                        this.disarmInactiveSpeedTelly();
                        this.autoStartBlocked = true;
                     }
                  }
               }
            }
         } else if (!flag3 && !flag4 && this.isUsableBlockStack(player2.getHeldItem())) {
            float yaw = Math.round(player2.getYaw() / 45.0F) * 45.0F;
            boolean flag5 = Math.abs(this.wrapAngle(yaw - Math.round(yaw / 90.0F) * 90.0F)) > 22.5F;
            if (this.button(flag5 ? "Diagonal Speed Telly" : "Speed Telly")) {
               int[] indexs2 = this.speed_travelFromYawFor(flag5, yaw);
               Vec3 position = player2.getPosition();
               Vec3 motion = ScriptDefaults.client.getMotion();
               if (motion != null && !(motion.x * indexs2[0] + motion.z * indexs2[1] <= 0.03)) {
                  int index = this.floor(position.y - 0.01);
                  if (!(Math.abs(position.y - index - 1.0) > 0.05)) {
                     int[] indexs3 = null;
                     double width = player2.getWidth() / 2.0 - 0.01;
                     double[][] amounts = new double[][]{{0.0, 0.0}, {width, width}, {width, -width}, {-width, width}, {-width, -width}};

                     for (double[] amounts2 : amounts) {
                        int index2 = this.floor(position.x + amounts2[0]);
                        int index3 = this.floor(position.z + amounts2[1]);
                        if (this.isSupportAvailable(index2, index, index3)) {
                           indexs3 = new int[]{index2, index, index3};
                           break;
                        }
                     }

                     if (indexs3 != null) {
                        double amount = position.x - indexs3[0] - 0.5;
                        double amount2 = position.z - indexs3[2] - 0.5;
                        double amount3 = amount * indexs2[0] + amount2 * indexs2[1];
                        double amount4 = (-amount * indexs2[1] + amount2 * indexs2[0]) / (flag5 ? Math.sqrt(2.0) : 1.0);
                        if (!(amount3 < -0.15) && !(Math.abs(amount4) > 0.45)) {
                           if (this.isReplaceable(indexs3[0] + indexs2[0], index, indexs3[2] + indexs2[1])
                              && this.isReplaceable(indexs3[0] + indexs2[0], index + 1, indexs3[2] + indexs2[1])
                              && this.isReplaceable(indexs3[0] + indexs2[0], index + 2, indexs3[2] + indexs2[1])) {
                              this.speed_beginAutomation(indexs3, yaw, flag5);
                              if (this.speed_running) {
                                 this.activeTellyMode = 2;
                                 this.disarmInactiveTelly();
                                 this.autoStartBlocked = true;
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      } else {
         if (flag2 && (flag4 || flag3) && this.tellyEnabled()) {
            if (this.autoStartBlocked) {
               this.normalWaiting("release movement before trying again");
            } else if (player2 == null || player2.isDead()) {
               this.normalWaiting("player unavailable");
            } else if (!ScriptDefaults.client.getScreen().isEmpty()) {
               this.normalWaiting("close the open screen");
            } else if (!player2.onGround()) {
               this.normalWaiting("waiting for solid ground");
            } else {
               this.normalWaiting("release conflicting movement keys");
            }
         }
      }
   }

   void normalWaiting(String text) {
      if (!text.equals(this.normalWaitReason)) {
         this.normalWaitReason = text;
         this.printStatus("Waiting: " + text);
      }
   }

   int[] normalEdgeSupport(Entity entity) {
      Vec3 position = entity.getPosition();
      Vec3 motion = ScriptDefaults.client.getMotion();
      int[] yaw = this.normalTravelFromYaw(entity.getYaw(), this.physicalMoveKey("left") ? -1 : 1);
      if (motion == null) {
         this.normalWaiting("movement unavailable");
         return null;
      }

      double amount = motion.x * yaw[0] + motion.z * yaw[1];
      if (amount <= 0.03) {
         this.normalWaiting("move toward an edge");
         return null;
      }

      int index = this.floor(position.y - 0.01);
      if (Math.abs(position.y - index - 1.0) > 0.05) {
         this.normalWaiting("stand on a full-height block");
         return null;
      }

      double width = entity.getWidth() / 2.0 - 0.001;
      double amount2 = Math.max(1.65, amount * 6.0 + 0.6);
      double amount3 = position.x + yaw[0] * amount2;
      double amount4 = position.z + yaw[1] * amount2;

      for (int i = this.floor(amount3 - width); i <= this.floor(amount3 + width); i++) {
         for (int j = this.floor(amount4 - width); j <= this.floor(amount4 + width); j++) {
            if (this.isSupportAvailable(i, index, j)) {
               this.normalWaiting("approaching an edge");
               return null;
            }
         }
      }

      int[] indexs = null;
      double amount5 = Double.POSITIVE_INFINITY;
      double amount6 = amount2 - width;

      for (int k = this.floor(position.x + Math.min(0.0, yaw[0] * amount6) - width); k <= this.floor(position.x + Math.max(0.0, yaw[0] * amount6) + width); k++) {
         for (int m = this.floor(position.z + Math.min(0.0, yaw[1] * amount6) - width);
            m <= this.floor(position.z + Math.max(0.0, yaw[1] * amount6) + width);
            m++
         ) {
            if (this.isSupportAvailable(k, index, m)
               && this.isReplaceable(k + yaw[0], index, m + yaw[1])
               && this.isReplaceable(k + yaw[0], index + 1, m + yaw[1])
               && this.isReplaceable(k + yaw[0], index + 2, m + yaw[1])) {
               int index2 = Math.max(0, (k - this.floor(position.x)) * yaw[0] + (m - this.floor(position.z)) * yaw[1]);
               boolean flag = true;

               for (int n = 1; n <= index2; n++) {
                  if (!this.isSupportAvailable(k - yaw[0] * n, index, m - yaw[1] * n)) {
                     flag = false;
                  }
               }

               if (flag) {
                  double amount7 = position.x - k - 0.5;
                  double amount8 = position.z - m - 0.5;
                  double amount9 = amount7 * amount7 + amount8 * amount8;
                  if (amount9 < amount5) {
                     amount5 = amount9;
                     indexs = new int[]{k, index, m};
                  }
               }
            }
         }
      }

      if (indexs == null) {
         this.normalWaiting("approaching a clear edge");
      }

      return indexs;
   }

   void syncSpeedButtons() {
      boolean flag = this.button("Diagonal Speed Telly");
      if (!this.speed_running && this.speed_diagonalMode != flag) {
         if (this.speed_armed) {
            this.speed_onDisable();
         }

         if (this.activeTellyMode == 2) {
            this.activeTellyMode = 0;
         }

         this.speed_diagonalMode = flag;
      }
   }

   Object[] crosshairPlacementRay(Entity entity, double amount) {
      if (entity == null) {
         return null;
      }

      Object[] objects = ScriptDefaults.client.raycastBlock(amount, entity.getYaw(), entity.getPitch());
      return this.validBlockRay(objects) ? objects : null;
   }

   boolean validBlockRay(Object[] objects) {
      return objects != null && objects.length >= 3 && objects[0] instanceof Vec3 && objects[1] instanceof Vec3 && objects[2] instanceof String;
   }

   boolean authorizedPlacement(C08 c08) {
      return this.authorizedSupport != null
         && c08.position != null
         && c08.direction == this.authorizedFace
         && this.posEquals(this.posFromVec(c08.position), this.authorizedSupport);
   }

   boolean tellyEnabled() {
      return this.button("Telly");
   }

   boolean speedTellyEnabled() {
      return this.button("Speed Telly") || this.button("Diagonal Speed Telly");
   }

   void disarmInactiveTelly() {
      this.armed = false;
   }

   void disarmInactiveSpeedTelly() {
      this.speed_armed = false;
   }

   public void onEnable() {
      this.activeTellyMode = 0;
      this.autoStartBlocked = false;
      this.normalWaitReason = "";
      this.syncSpeedButtons();
      if (this.tellyEnabled()) {
         this.telly_onEnable();
      }

      if (this.speedTellyEnabled()) {
         this.speed_onEnable();
      }
   }

   public void onDisable() {
      this.telly_onDisable();
      this.speed_onDisable();
      this.activeTellyMode = 0;
      this.autoStartBlocked = false;
      this.normalWaitReason = "";
   }

   public void onWorldJoin(Entity entity) {
      if (entity != null && entity.isUser) {
         this.autoStartBlocked = true;
         this.cameraActive = this.cameraSwapped = false;
      }

      if (this.activeTellyMode == 1) {
         this.telly_onWorldJoin(entity);
      } else if (this.activeTellyMode == 2) {
         this.speed_onWorldJoin(entity);
      } else {
         if (this.tellyEnabled()) {
            this.telly_onWorldJoin(entity);
         }

         if (this.speedTellyEnabled()) {
            this.speed_onWorldJoin(entity);
         }
      }
   }

   public void onPreUpdate() {
      this.syncSpeedButtons();
      if (!this.tellyEnabled() && this.activeTellyMode != 1 && this.armed) {
         this.telly_onDisable();
      }

      if (!this.speedTellyEnabled() && this.activeTellyMode != 2 && this.speed_armed) {
         this.speed_onDisable();
      }

      if (this.activeTellyMode == 1 && !this.tellyEnabled()) {
         this.telly_onDisable();
         this.activeTellyMode = 0;
      } else if (this.activeTellyMode == 2 && !this.speedTellyEnabled()) {
         this.speed_onDisable();
         this.activeTellyMode = 0;
      }

      if (this.activeTellyMode == 1) {
         this.telly_onPreUpdate();
         if (this.running) {
            return;
         }

         this.activeTellyMode = 0;
      }

      if (this.activeTellyMode == 2) {
         this.speed_onPreUpdate();
         if (this.speed_running) {
            return;
         }

         this.activeTellyMode = 0;
      }

      if (this.tellyEnabled() && !this.armed) {
         this.telly_onEnable();
      }

      if (this.speedTellyEnabled() && !this.speed_armed) {
         this.speed_onEnable();
      }

      this.tryAutoStart();
      this.finishCameraTick();
   }

   public void onPostPlayerInput() {
      this.beginCameraTick();
      if (this.activeTellyMode == 1) {
         this.telly_onPostPlayerInput();
      } else if (this.activeTellyMode == 2) {
         this.speed_onPostPlayerInput();
      }
   }

   public void onPreMotion(PlayerState playerState) {
      if (this.cameraActive && (this.running || this.speed_running)) {
         playerState.yaw = this.cameraAimYaw;
         playerState.pitch = this.cameraAimPitch;
         if (!this.button("Real View")) {
            ScriptDefaults.client.setRotations(playerState.yaw, playerState.pitch);
         }
      }
   }

   public void onPostMotion() {
      this.beginCameraTick();
      if (this.activeTellyMode == 2 || this.speed_running) {
         this.speed_onPostMotion();
      }

      this.finishCameraTick();
   }

   public void onRenderTick(float value) {
      this.finishCameraTick();
      this.ignoreMouseLook(ScriptDefaults.client.getPlayer());
   }

   public boolean onMouse(int index, boolean flag, int index2, int index3) {
      if (!this.activeRun()) {
         this.activeTellyMode = 0;
         return true;
      }

      if (index == 0) {
         ScriptDefaults.keybinds.setPressed("attack", false);
      }

      if (index == 1) {
         ScriptDefaults.keybinds.setPressed("use", false);
      }

      return index != 0 && index != 1;
   }

   public boolean onKey(String text, int index, boolean flag, boolean flag2) {
      if (!this.activeRun()) {
         return true;
      }

      if (index != ScriptDefaults.keybinds.getKeyCode("drop") && (text == null || !text.toLowerCase().contains("drop"))) {
         return this.handleMovementKey(index, flag, flag2);
      }

      ScriptDefaults.keybinds.setPressed("drop", false);
      return false;
   }

   boolean activeRun() {
      return this.activeTellyMode == 1 ? this.running : this.activeTellyMode == 2 && this.speed_running;
   }

   public boolean onPacketReceived(SPacket sPacket) {
      if (this.activeTellyMode == 0) {
         return true;
      }

      boolean flag = this.activeTellyMode == 2;
      if ((flag ? this.speed_running : this.running) && sPacket != null && "S08PacketPlayerPosLook".equals(sPacket.name)) {
         if (flag) {
            this.speed_stopAutomation(true);
         } else {
            this.stopAutomation(true);
         }
      } else if (sPacket instanceof S23 && ((S23)sPacket).position != null) {
         (flag ? this.speed_ghostBlocks : this.ghostBlocks).remove(this.posKey(this.posFromVec(((S23)sPacket).position)));
      }

      return true;
   }

   void telly_onEnable() {
      ScriptDefaults.keybinds.setPressed("attack", false);
      this.armAutomation();
   }

   void telly_onDisable() {
      this.stopAutomation(false);
      this.armed = false;
      this.restorePhysicalUse();
      ScriptDefaults.keybinds.setPressed("attack", false);
   }

   void telly_onWorldJoin(Entity entity) {
      if (entity != null && entity.isUser) {
         this.stopAutomation(false);
      }
   }

   void telly_onPreUpdate() {
      if (this.running && !ScriptDefaults.client.getScreen().isEmpty()) {
         this.stopAutomation(true);
      } else {
         if (this.running) {
            ScriptDefaults.keybinds.setPressed("attack", false);
            ScriptDefaults.keybinds.setPressed("use", false);
         }

         if (this.running) {
            long time2 = ScriptDefaults.client.time();
            if (this.freezeLastTickAt != 0L && time2 - this.freezeLastTickAt > 300L) {
               this.stopAutomation(true);
            } else {
               this.freezeLastTickAt = time2;
               Entity player = ScriptDefaults.client.getPlayer();
               if (player != null && !player.isDead() && !(player.getFallDistance() > 7.0F)) {
                  this.handleAutoSwap(player);
                  if (!player.isHoldingBlock()) {
                     this.stopAutomation(true);
                  }
               } else {
                  this.stopAutomation(true);
               }
            }
         }
      }
   }

   void telly_onPostPlayerInput() {
      if (this.running) {
         if (!ScriptDefaults.client.getScreen().isEmpty()) {
            this.stopAutomation(true);
         } else {
            Entity player = ScriptDefaults.client.getPlayer();
            if (player != null) {
               if (!this.cancelOnMovementPress()) {
                  this.currentTick = this.placementTick(player);
                  if (!this.normalPreparing || this.driveNormalRunUp(player)) {
                     this.suppressSneakInput();
                     boolean flag = player.onGround();
                     if (flag) {
                        this.laneY = this.floor(player.getPosition().y) - 1;
                     }

                     boolean flag2 = flag && !this.wasOnGround;
                     this.wasOnGround = flag;
                     int cyclePhase2 = this.cyclePhase;
                     if (flag2 && !this.phaseLocked && cyclePhase2 != 13 && cyclePhase2 >= 11 && cyclePhase2 <= 15) {
                        cyclePhase2 += cyclePhase2 < 13 ? 1 : -1;
                        this.cyclePhase = cyclePhase2;
                        this.phaseLocked = true;
                        this.printStatus("t" + this.currentTick % 1000 + " lock " + cyclePhase2);
                     }

                     if (cyclePhase2 == 7) {
                        this.phaseLocked = false;
                        this.cycleCount++;
                        this.updateSpacingTrim(player);
                        this.printStatus(
                           "cycle "
                              + this.cycleCount
                              + " placed="
                              + this.dbgPlaced
                              + " missed="
                              + this.dbgMissed
                              + " floorY="
                              + this.laneY
                              + " drift="
                              + this.round2(this.laneDrift(player, this.travelX, this.laneAxis))
                              + " gap="
                              + this.round2(this.laneGap(player))
                              + " want="
                              + this.round2(this.spacingTarget)
                              + " err="
                              + this.round2(this.spacingLastError)
                              + " adj="
                              + this.spacingActionPhase
                        );
                        this.dbgPlaced = 0;
                        this.dbgMissed = 0;
                     }

                     this.applyMovement(this.travelDrive(cyclePhase2), this.normalHand * this.strafeCurve[cyclePhase2], cyclePhase2 >= 1 && cyclePhase2 <= 19, cyclePhase2 <= 1);
                     this.setRotation(this.baseYaw + this.normalHand * this.yawCurve[cyclePhase2], this.pitchCurve[cyclePhase2] + -5.5F);
                     this.runPlacement(player);
                     this.cyclePhase = (cyclePhase2 + 1) % this.yawCurve.length;
                  }
               }
            }
         }
      }
   }

   boolean driveNormalRunUp(Entity entity) {
      Vec3 position = entity.getPosition();
      Vec3 motion = ScriptDefaults.client.getMotion();
      int[] lastPlacedPos2 = this.lastPlacedPos;
      if (lastPlacedPos2 != null
         && motion != null
         && entity.onGround()
         && ++this.normalPrepareTicks <= 80
         && !(Math.abs(position.y - this.laneY - 1.0) > 0.05)
         && this.isSupportAvailable(lastPlacedPos2[0], lastPlacedPos2[1], lastPlacedPos2[2])) {
         int index = this.travelFace(this.travelX, this.travelZ);
         int[] indexs = this.offsetPos(lastPlacedPos2, index);
         if (this.isReplaceable(indexs[0], this.laneY, indexs[2])
            && this.isReplaceable(indexs[0], this.laneY + 1, indexs[2])
            && this.isReplaceable(indexs[0], this.laneY + 2, indexs[2])) {
            double amount = lastPlacedPos2[0] * this.travelX + lastPlacedPos2[2] * this.travelZ + (this.travelX + this.travelZ > 0 ? 1 : 0);
            double amount2 = position.x * this.travelX + position.z * this.travelZ - amount;
            double amount3 = this.normalHand
               * (this.travelX != 0 ? (position.z - this.laneAxis - 0.5) * this.travelX : (this.laneAxis + 0.5 - position.x) * this.travelZ);
            double amount4 = motion.x * this.travelX + motion.z * this.travelZ;
            double amount5 = this.normalHand * (-motion.x * this.travelZ + motion.z * this.travelX);
            double amount6 = amount2 + 3.1 * (amount4 - 0.120179902);
            if ((amount6 >= -0.064 && amount6 <= 0.018 || amount6 >= 0.146 && amount6 <= 0.161)
               && amount3 >= 0.24
               && amount3 <= 0.26
               && Math.abs(amount5) < 0.004
               && amount4 > 0.1177
               && amount4 < 0.121) {
               this.normalPreparing = false;
               this.printStatus("Started [S+" + (this.normalHand == -1 ? "A" : "D") + "]");
               return true;
            }

            double width = entity.getWidth() / 2.0 - 0.002;
            boolean flag = amount2 > 1.0E-4 && amount2 < width;
            float yaw = entity.getYaw();
            float pitch = entity.getPitch();
            float value = this.baseYaw + this.normalHand * this.clamp((float)(140.0 * (0.251 - amount3 - 1.2 * amount5)), -38.0F, 38.0F);
            float value2 = yaw + this.clamp(this.wrapAngle(value - yaw), -14.0F, 14.0F);
            double amount7 = 0.1 * Math.cos(Math.toRadians(this.wrapAngle(value2 - this.baseYaw)));
            float value3 = Math.max(pitch, 84.0F);
            if (flag) {
               double amount8 = Math.cos(Math.toRadians(this.wrapAngle(value2 - this.baseYaw + this.normalHand * 45.0F)));
               if (amount8 > 0.0) {
                  double amount9 = amount2 / amount8;
                  double amount10 = position.y + entity.getEyeHeight() - this.laneY;
                  float value4 = (float)Math.toDegrees(Math.atan2(amount10 - 0.95, amount9));
                  float value5 = (float)Math.toDegrees(Math.atan2(amount10 - 0.05, amount9));
                  value3 = this.clamp(pitch, value4, value5);
               }
            }

            value3 = pitch + this.clamp(value3 - pitch, -32.0F, 32.0F);
            this.applyMovement(-1.0F, -this.normalHand, false, false);
            this.setRotation(value2, value3);
            if (flag && this.hitsFace(this.crosshairPlacementRay(entity, this.reach()), lastPlacedPos2, index)) {
               this.runPlacement(entity);
            }

            if (this.lastPlacedPos == lastPlacedPos2 && amount2 + amount4 + amount7 >= width) {
               this.stopAutomation(true);
               this.printStatus("Walk-in could not extend the floor");
            }

            return false;
         } else {
            this.stopAutomation(true);
            this.printStatus("Walk-in path is blocked");
            return false;
         }
      } else {
         this.stopAutomation(true);
         this.printStatus("Walk-in lost floor support or timed out");
         return false;
      }
   }

   void handleAutoSwap(Entity entity) {
      ItemStack heldItem = entity.getHeldItem();
      int index = this.isUsableBlockStack(heldItem) ? heldItem.stackSize : 0;
      if (index <= 5) {
         int index2 = -1;
         int index3 = index;

         for (int i = 0; i <= 8; i++) {
            if (i != ScriptDefaults.inventory.getSlot()) {
               ItemStack stackInSlot = ScriptDefaults.inventory.getStackInSlot(i);
               if (this.isUsableBlockStack(stackInSlot) && stackInSlot.stackSize > index3) {
                  index3 = stackInSlot.stackSize;
                  index2 = i;
               }
            }
         }

         if (index2 != -1) {
            ScriptDefaults.inventory.setSlot(index2);
         }
      }
   }

   void setRotation(float value, float value2) {
      Entity player = ScriptDefaults.client.getPlayer();
      if (player != null) {
         float yaw = player.getYaw();
         this.appliedYaw = yaw + this.wrapAngle(value - yaw);
         this.appliedPitch = this.clamp(value2, -90.0F, 90.0F);
         this.writeTellyRotation(player, this.appliedYaw, this.appliedPitch);
      }
   }

   void runPlacement(Entity entity) {
      this.runPlacement(entity, false);
   }

   void runPlacement(Entity entity, boolean flag) {
      boolean flag2 = flag ? this.speed_running : this.running;
      int index = flag ? this.speed_currentTick : this.currentTick;
      if (entity != null && flag2 && index == this.placementTick(entity)) {
         if ((flag ? this.speed_placedTick : this.placedTick) != index) {
            if (ScriptDefaults.client.getScreen().isEmpty()) {
               if (this.isUsableBlockStack(entity.getHeldItem())) {
                  Object[] objects = this.crosshairPlacementRay(entity, this.reach());
                  int index2 = this.validBlockRay(objects) ? this.faceFromName((String)objects[2]) : -1;
                  int[] indexs = index2 < 0 ? null : this.posFromVec((Vec3)objects[0]);
                  int[] indexs2 = indexs == null ? null : this.offsetPos(indexs, index2);
                  String text = indexs2 == null ? (objects == null ? "noray" : "noface") : this.placementBlocker(entity, flag, indexs, indexs2, index2);
                  if (!flag && !this.button("Real View") && !"ok".equals(text)) {
                     Object[] objects2 = this.normalLandingAim(entity);
                     if (objects2 != null) {
                        objects = objects2;
                        index2 = this.faceFromName((String)objects[2]);
                        indexs = this.posFromVec((Vec3)objects[0]);
                        indexs2 = this.offsetPos(indexs, index2);
                        text = "ok";
                     }
                  }

                  if (!"ok".equals(text)) {
                     this.placementMiss(flag, text, indexs2);
                  } else {
                     if (flag) {
                        if (!this.speed_diagonalMode) {
                           this.speed_keepSweep(entity, indexs, index2);
                        }

                        objects = this.crosshairPlacementRay(entity, this.reach());
                        if (!this.hitsFace(objects, indexs, index2)) {
                           this.placementMiss(true, "raychanged", indexs2);
                           return;
                        }
                     }

                     Vec3 vec3 = new Vec3(indexs[0], indexs[1], indexs[2]);
                     if (flag && this.speed_diagonalMode && !ScriptDefaults.client.canPlaceBlock(entity.getHeldItem(), vec3, this.faceName(index2))) {
                        this.placementMiss(true, "cantplace", indexs2);
                     } else {
                        Vec3 vec32 = (Vec3)objects[1];
                        long time = flag ? this.speed_c08Count : this.c08Count;
                        this.authorizedSupport = indexs;
                        this.authorizedFace = index2;

                        try {
                           ScriptDefaults.client.placeBlock(vec3, this.faceName(index2), new Vec3(vec3.x + vec32.x, vec3.y + vec32.y, vec3.z + vec32.z));
                        } finally {
                           this.authorizedSupport = null;
                           this.authorizedFace = -1;
                        }

                        if ((flag ? this.speed_c08Count : this.c08Count) == time) {
                           this.placementMiss(flag, "reject", indexs2);
                        } else {
                           ScriptDefaults.client.swing();
                           String text2 = "t" + index % 1000 + " place " + this.posKey(indexs2) + " " + this.faceName(index2);
                           if (flag) {
                              this.speed_placedTick = index;
                              this.speed_dbgPlaced++;
                              this.speed_printStatus(text2 + " speed_phase=" + this.speed_phase);
                           } else {
                              this.lastPlacedPos = indexs2;
                              this.placedTick = index;
                              this.dbgPlaced++;
                              this.printStatus(
                                 text2 + " phase=" + this.cyclePhase + " y=" + this.floor(entity.getPosition().y) + " ground=" + entity.onGround()
                              );
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   Object[] normalLandingAim(Entity entity) {
      if (!this.normalPreparing && !entity.onGround()) {
         Vec3 position = entity.getPosition();
         Vec3 motion = ScriptDefaults.client.getMotion();
         if (motion != null
            && !(motion.y >= 0.0)
            && !(position.y < this.laneY + 1.0)
            && !(position.y + motion.y >= this.laneY + 1.0)
            && !(motion.x * this.travelX + motion.z * this.travelZ <= 0.0)) {
            double width = entity.getWidth() / 2.0 - 0.001;

            for (int i = this.floor(position.x - width); i <= this.floor(position.x + width); i++) {
               for (int j = this.floor(position.z - width); j <= this.floor(position.z + width); j++) {
                  for (int k = this.laneY; k < this.floor(position.y); k++) {
                     if (this.isSupportAvailable(i, k, j)) {
                        return null;
                     }
                  }
               }
            }

            int index = this.travelX != 0 ? this.floor(position.x - width * this.travelX) : this.laneAxis;
            int index2 = this.travelZ != 0 ? this.floor(position.z - width * this.travelZ) : this.laneAxis;
            if ((this.travelX != 0 ? Math.abs(position.z - index2 - 0.5) : Math.abs(position.x - index - 0.5)) >= 0.5 + width) {
               return null;
            }

            int[] indexs = new int[]{index, this.laneY, index2};
            int index3 = this.travelFace(this.travelX, this.travelZ);
            int[] indexs2 = this.offsetPos(indexs, index3 ^ 1);
            if (!"ok".equals(this.placementBlocker(entity, false, indexs2, indexs, index3))) {
               return null;
            }

            float yaw = entity.getYaw();
            float pitch = entity.getPitch();
            double amount = Math.toRadians(yaw);
            double amount2 = -Math.sin(amount);
            double amount3 = Math.cos(amount);
            double amount4 = amount2 * this.travelX + amount3 * this.travelZ;
            if (amount4 >= -1.0E-4) {
               return null;
            }

            double amount5 = this.travelX != 0 ? indexs2[0] + (this.travelX > 0 ? 1 : 0) - position.x : indexs2[2] + (this.travelZ > 0 ? 1 : 0) - position.z;
            double amount6 = amount5 / (this.travelX != 0 ? amount2 : amount3);
            if (!(amount6 <= 0.0) && !(amount6 > this.reach())) {
               double amount7 = position.y + entity.getEyeHeight();
               float value = (float)Math.toDegrees(Math.atan2(amount7 - indexs2[1] - 0.98, amount6));
               float value2 = (float)Math.toDegrees(Math.atan2(amount7 - indexs2[1] - 0.02, amount6));
               float value3 = this.clamp(pitch, value, value2);
               if (Math.abs(value3 - pitch) > 6.0F) {
                  return null;
               }

               Object[] objects = ScriptDefaults.client.raycastBlock(this.reach(), yaw, value3);
               if (!this.hitsFace(objects, indexs2, index3)) {
                  return null;
               }

               this.setRotation(yaw, value3);
               return objects;
            } else {
               return null;
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   void placementMiss(boolean flag, String text, int[] indexs) {
      if (flag) {
         this.speed_placeMiss(text, indexs);
      } else if (this.lastPlacementMissTick != this.currentTick) {
         this.lastPlacementMissTick = this.currentTick;
         this.dbgMissed++;
         this.printStatus(
            "t"
               + this.currentTick % 1000
               + " miss phase="
               + this.cyclePhase
               + " "
               + text
               + (indexs == null ? "" : " " + this.posKey(indexs))
               + " look="
               + (int)this.wrapAngle(this.appliedYaw)
               + "/"
               + (int)this.appliedPitch
               + " y="
               + this.floor(ScriptDefaults.client.getPlayer().getPosition().y)
         );
      }
   }

   String placementBlocker(Entity entity, boolean flag, int[] indexs, int[] indexs2, int index) {
      if (indexs != null && indexs2 != null) {
         String text = flag ? this.speedTargetBlocker(indexs, indexs2, index) : this.normalTargetBlocker(entity, indexs2);
         if (!"ok".equals(text)) {
            return text;
         } else if (!this.isReplaceable(indexs2[0], indexs2[1], indexs2[2])) {
            return "full";
         } else if ((flag ? this.speed_ghostBlocks : this.ghostBlocks).contains(this.posKey(indexs))) {
            return "ghost";
         } else if (!this.isWithinReach(entity, indexs)) {
            return "far";
         } else if (!this.isSupportAvailable(indexs[0], indexs[1], indexs[2])) {
            return "nosup";
         } else {
            return this.intersectsPlayer(entity, indexs2) ? "self" : "ok";
         }
      } else {
         return "none";
      }
   }

   String normalTargetBlocker(Entity entity, int[] indexs) {
      if (!this.isLaneTarget(indexs)) {
         return "lane";
      }

      int index = Math.min(this.laneY, this.floor(entity.getPosition().y) - 1);
      if (indexs[1] > index + 1) {
         return "above";
      }

      if (indexs[1] < index) {
         return "low";
      }

      if (indexs[1] > index && this.isReplaceable(indexs[0], index, indexs[2])) {
         if (this.cyclePhase < 18 && this.cyclePhase > 1) {
            return "nolow";
         }

         int[] indexs2 = this.offsetPos(indexs, this.travelFace(this.travelX, this.travelZ) ^ 1);
         if (this.isReplaceable(indexs2[0], index, indexs2[2])) {
            return "nolow";
         }
      }

      return "ok";
   }

   boolean isWithinReach(Entity entity, int[] indexs) {
      Vec3 position = entity.getPosition();
      double amount = position.y + entity.getEyeHeight();
      double amount2 = position.x - Math.max(indexs[0], Math.min(position.x, indexs[0] + 1.0));
      double amount3 = amount - Math.max(indexs[1], Math.min(amount, indexs[1] + 1.0));
      double amount4 = position.z - Math.max(indexs[2], Math.min(position.z, indexs[2] + 1.0));
      return amount2 * amount2 + amount3 * amount3 + amount4 * amount4 <= this.reach() * this.reach();
   }

   boolean intersectsPlayer(Entity entity, int[] indexs) {
      Vec3 position = entity.getPosition();
      double width = entity.getWidth() / 2.0;
      return indexs[0] + 1.0 > position.x - width
         && indexs[0] < position.x + width
         && indexs[2] + 1.0 > position.z - width
         && indexs[2] < position.z + width
         && indexs[1] + 1.0 > position.y
         && indexs[1] < position.y + entity.getHeight();
   }

   boolean isLaneTarget(int[] indexs) {
      if (this.running && indexs != null) {
         return (this.travelX != 0 ? indexs[2] : indexs[0]) != this.laneAxis ? false : indexs[0] * this.travelX + indexs[2] * this.travelZ >= this.laneStart;
      } else {
         return true;
      }
   }

   float travelDrive(int index) {
      return index == this.spacingActionPhase ? this.spacingActionForward : this.forwardCurve[index];
   }

   void updateSpacingTrim(Entity entity) {
      this.spacingActionPhase = -1;
      this.spacingActionForward = 0.0F;
      if (this.lastPlacedPos == null) {
         this.spacingTargetValid = false;
         this.spacingLastError = 0.0;
      } else {
         double amount = this.laneGap(entity);
         if (!this.spacingTargetValid) {
            if (this.cycleCount >= 3) {
               this.spacingTarget = amount;
               this.spacingTargetValid = true;
               this.spacingLastError = 0.0;
            }
         } else {
            double amount2 = amount - this.spacingTarget;
            if (!(Math.abs(amount2) > 0.6)) {
               this.spacingLastError = amount2;
               if (!(Math.abs(amount2) <= 0.09)) {
                  double amount3 = this.laneDrift(entity, this.travelX, this.laneAxis);
                  double amount4 = 0.0;

                  for (int i = 0; i < this.SPACING_PHASES.length; i++) {
                     int index = this.SPACING_PHASES[i];
                     float value = this.forwardCurve[index] < 0.0F ? 0.0F : -1.0F;
                     double[] amounts = this.driveVector(index, this.forwardCurve[index], this.strafeCurve[index]);
                     double[] amounts2 = this.driveVector(index, value, this.strafeCurve[index]);
                     double amount5 = (amounts2[0] - amounts[0]) * this.travelX + (amounts2[1] - amounts[1]) * this.travelZ;
                     if (amount2 > 0.0 ? !(amount5 > -0.05) : !(amount5 < 0.05)) {
                        double amount6 = this.travelX != 0 ? amounts2[1] - amounts[1] : amounts2[0] - amounts[0];
                        double amount7 = Math.abs(amount3) - Math.abs(amount3 + amount6 * 0.222);
                        if (this.spacingActionPhase < 0 || amount7 > amount4) {
                           amount4 = amount7;
                           this.spacingActionPhase = index;
                           this.spacingActionForward = value;
                        }
                     }
                  }
               }
            }
         }
      }
   }

   double[] driveVector(int index, float value, float value2) {
      return this.movementVector(this.baseYaw + this.normalHand * this.yawCurve[index], value, this.normalHand * value2);
   }

   void resetSpacingTrim() {
      this.spacingTarget = 0.0;
      this.spacingTargetValid = false;
      this.spacingActionPhase = -1;
      this.spacingActionForward = 0.0F;
      this.spacingLastError = 0.0;
   }

   double laneGap(Entity entity) {
      if (this.lastPlacedPos == null) {
         return 0.0;
      }

      Vec3 position = entity.getPosition();
      return position.x * this.travelX + position.z * this.travelZ - (this.lastPlacedPos[0] * this.travelX + this.lastPlacedPos[2] * this.travelZ);
   }

   double round2(double amount) {
      return (int)(amount * 100.0) / 100.0;
   }

   double laneDrift(Entity entity, int index, int index2) {
      if (entity == null) {
         return 0.0;
      }

      Vec3 position = entity.getPosition();
      return (index != 0 ? position.z : position.x) - (index2 + 0.5);
   }

   int travelFace(int index, int index2) {
      return index > 0 ? 5 : (index < 0 ? 4 : (index2 > 0 ? 3 : 2));
   }

   double alongTravel(double amount, double amount2, int index, int index2) {
      return amount * index + amount2 * index2;
   }

   void calculateTravelDirection(float value) {
      int[] indexs = this.normalTravelFromYaw(value, this.normalHand);
      this.travelX = indexs[0];
      this.travelZ = indexs[1];
   }

   void applyMovement(float value, float value2, boolean flag, boolean flag2) {
      float value3 = value > 0.03F ? 1.0F : (value < -0.03F ? -1.0F : 0.0F);
      float value4 = value2 > 0.5F ? 1.0F : (value2 < -0.5F ? -1.0F : 0.0F);
      ScriptDefaults.keybinds.setPressed("forward", value3 > 0.0F);
      ScriptDefaults.keybinds.setPressed("back", value3 < 0.0F);
      ScriptDefaults.keybinds.setPressed("left", value4 > 0.0F);
      ScriptDefaults.keybinds.setPressed("right", value4 < 0.0F);
      ScriptDefaults.keybinds.setPressed("jump", flag);
      ScriptDefaults.keybinds.setPressed("sprint", flag2);
      ScriptDefaults.client.setForward(value3);
      ScriptDefaults.client.setStrafe(value4);
      ScriptDefaults.client.setJump(flag);
      ScriptDefaults.client.setSneak(false);
      ScriptDefaults.client.setSprinting(flag2);
   }

   void suppressSneakInput() {
      ScriptDefaults.keybinds.setPressed("sneak", false);
      ScriptDefaults.client.setSneak(false);
   }

   void releaseMovementKeys() {
      for (String text : this.MOVEMENT_KEYS) {
         int keyCode = ScriptDefaults.keybinds.getKeyCode(text);
         ScriptDefaults.keybinds.setPressed(text, keyCode >= 0 && ScriptDefaults.keybinds.isKeyDown(keyCode));
      }
   }

   void restorePhysicalUse() {
      ScriptDefaults.keybinds.setPressed("use", ScriptDefaults.keybinds.isMouseDown(1));
   }

   int movementKeyIndex(int index) {
      for (int i = 0; i < this.MOVEMENT_KEYS.length; i++) {
         if (index == ScriptDefaults.keybinds.getKeyCode(this.MOVEMENT_KEYS[i])) {
            return i;
         }
      }

      return -1;
   }

   int captureMovementHolds() {
      int index = 0;

      for (int i = 0; i < this.MOVEMENT_KEYS.length; i++) {
         if (this.physicalMoveKey(this.MOVEMENT_KEYS[i])) {
            index |= 1 << i;
         }
      }

      return index;
   }

   void stopForMovementPress() {
      if (this.running) {
         this.stopAutomation(true);
         this.printStatus("Stopped by movement key");
      } else if (this.speed_running) {
         this.speed_stopAutomation(true);
         this.speed_printStatus("Stopped by movement key");
      }
   }

   boolean cancelOnMovementPress() {
      if (!this.running && !this.speed_running) {
         return false;
      }

      int index = this.captureMovementHolds();
      int index2 = this.running ? this.initialHolds : this.speed_initialHolds;
      if (this.running) {
         this.initialHolds &= index;
      } else {
         this.speed_initialHolds &= index;
      }

      if ((index & ~index2) == 0) {
         return false;
      }

      this.stopForMovementPress();
      return true;
   }

   boolean handleMovementKey(int index, boolean flag, boolean flag2) {
      int index2 = this.movementKeyIndex(index);
      if (index2 < 0) {
         return true;
      }

      int index3 = 1 << index2;
      if (!flag) {
         if (this.running) {
            this.initialHolds &= ~index3;
         } else {
            this.speed_initialHolds &= ~index3;
         }

         return flag2;
      } else {
         int index4 = this.running ? this.initialHolds : this.speed_initialHolds;
         if ((index4 & index3) == 0) {
            this.stopForMovementPress();
            return true;
         } else {
            return flag2;
         }
      }
   }

   public boolean onPacketSent(CPacket cPacket) {
      if (!this.activeRun()) {
         return true;
      }

      boolean flag = this.activeTellyMode == 2;
      if (cPacket instanceof C07) {
         String text = String.valueOf(((C07)cPacket).status).toUpperCase();
         if (text.contains("DROP") || text.contains("DESTROY")) {
            return false;
         }
      }

      if (cPacket instanceof C02 && "ATTACK".equals(((C02)cPacket).action)) {
         return false;
      }

      if (cPacket instanceof C0B && "START_SNEAKING".equals(((C0B)cPacket).action)) {
         return false;
      }

      if (cPacket instanceof C08 c08) {
         if (flag && this.authorizedSupport == null && ScriptDefaults.client.time() < this.speed_startUseSuppressionUntil) {
            return false;
         }

         if (c08.position == null || c08.direction < 0 || c08.direction > 5) {
            return false;
         }

         int[] indexs = this.offsetPos(this.posFromVec(c08.position), c08.direction);
         HashSet hashSet = flag ? this.speed_ghostBlocks : this.ghostBlocks;
         if (!this.authorizedPlacement(c08) || (flag ? this.speed_targetIndex(indexs) < 0 : !this.isLaneTarget(indexs))) {
            hashSet.add(this.posKey(indexs));
            return false;
         }

         hashSet.remove(this.posKey(indexs));
         if (flag) {
            this.speed_c08Count++;
         } else {
            this.c08Count++;
         }
      }

      return true;
   }

   void armAutomation() {
      this.armed = true;
      this.running = false;
      this.normalPreparing = false;
      this.cyclePhase = 0;
      this.printStatus("Armed. Hold back + left or right and walk toward an edge");
   }

   void beginAutomation(int[] indexs, float value) {
      Entity player = ScriptDefaults.client.getPlayer();
      if (player != null && player.isHoldingBlock()) {
         this.normalHand = this.physicalMoveKey("left") ? -1 : 1;
         this.baseYaw = this.snapNormalYaw(value);
         this.calculateTravelDirection(this.baseYaw);
         this.laneAxis = this.travelX != 0 ? indexs[2] : indexs[0];
         this.laneStart = indexs[0] * this.travelX + indexs[2] * this.travelZ;
         this.laneY = indexs[1];
         this.lastPlacedPos = new int[]{indexs[0], indexs[1], indexs[2]};
         this.ghostBlocks.clear();
         this.cyclePhase = 0;
         this.armed = false;
         this.running = true;
         this.normalPreparing = true;
         this.normalPrepareTicks = 0;
         this.freezeLastTickAt = ScriptDefaults.client.time();
         this.initialHolds = this.captureMovementHolds();
         this.cycleCount = 1;
         this.wasOnGround = false;
         this.phaseLocked = false;
         this.resetSpacingTrim();
         this.dbgPlaced = 0;
         this.dbgMissed = 0;
         this.placedTick = Integer.MIN_VALUE;
         this.currentTick = this.placementTick(player);
         ScriptDefaults.keybinds.setPressed("attack", false);
         ScriptDefaults.keybinds.setPressed("use", false);
         this.printStatus("Walking in [S+" + (this.normalHand == -1 ? "A" : "D") + "]");
      } else {
         this.printStatus("Hold blocks before starting");
      }
   }

   void stopAutomation(boolean flag) {
      this.armed = false;
      this.running = false;
      this.releaseCamera();
      this.normalPreparing = false;
      this.normalPrepareTicks = 0;
      this.cyclePhase = 0;
      this.lastPlacedPos = null;
      this.cycleCount = 0;
      this.wasOnGround = false;
      this.phaseLocked = false;
      this.resetSpacingTrim();
      this.freezeLastTickAt = 0L;
      this.initialHolds = 0;
      this.placedTick = Integer.MIN_VALUE;
      this.currentTick = Integer.MIN_VALUE;

      try {
         this.ghostBlocks.clear();
         ScriptDefaults.client.setForward(0.0F);
         ScriptDefaults.client.setStrafe(0.0F);
         ScriptDefaults.client.setJump(false);
         ScriptDefaults.client.setSneak(this.physicalMoveKey("sneak"));
         ScriptDefaults.client.setSprinting(false);
         this.releaseMovementKeys();
         this.restorePhysicalUse();
         ScriptDefaults.keybinds.setPressed("attack", ScriptDefaults.keybinds.isMouseDown(0));
      } catch (Exception exception) {
      }

      this.armed = true;
      if (flag) {
         this.printStatus("Stopped. Release movement before approaching an edge again");
      }
   }

   float snapNormalYaw(float value) {
      return Math.round((value - 45.0F) / 90.0F) * 90.0F + 45.0F;
   }

   int[] normalTravelFromYaw(float value, int index) {
      int[] indexs = this.travelDirectionFromYaw(this.snapNormalYaw(value));
      return index == -1 ? new int[]{-indexs[1], indexs[0]} : indexs;
   }

   int[] travelDirectionFromYaw(float value) {
      double amount = Math.toRadians(value);
      double amount2 = Math.sin(amount) - Math.cos(amount);
      double amount3 = -Math.cos(amount) - Math.sin(amount);
      return Math.abs(amount2) >= Math.abs(amount3) ? new int[]{amount2 >= 0.0 ? 1 : -1, 0} : new int[]{0, amount3 >= 0.0 ? 1 : -1};
   }

   void printStatus(String text) {
      try {
         if (this.button("Debug")) {
            ScriptDefaults.client.print("Telly | " + text);
         }
      } catch (Exception exception) {
      }
   }

   boolean isUsableBlockStack(ItemStack itemStack) {
      if (itemStack != null && itemStack.isBlock && itemStack.name != null && itemStack.stackSize > 0) {
         String text = itemStack.name.toLowerCase();
         if (",snow_layer,daylight_detector,beacon,end_portal_frame,end_portal,lever,double_plant,waterlily,tripwire_hook,tallgrass,ladder,gravel,clay,sand,soul_sand,chest,trapped_chest,ender_chest,furnace,lit_furnace,jukebox,enchanting_table,dropper,dispenser,hopper,anvil,noteblock,crafting_table,mob_spawner,brewing_stand,bed,"
            .contains("," + text + ",")) {
            return false;
         }

         for (String text2 : this.UNPLACEABLE_CONTAINS) {
            if (text.contains(text2)) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   boolean isReplaceableBlock(Block block) {
      return block != null && block.name != null
         ? ",air,water,flowing_water,lava,flowing_lava,fire,tallgrass,deadbush,snow_layer,double_plant,vine,sapling,yellow_flower,red_flower,brown_mushroom,red_mushroom,wheat,carrots,potatoes,nether_wart,reeds,"
            .contains("," + block.name.toLowerCase() + ",")
         : true;
   }

   boolean isReplaceable(int index, int index2, int index3) {
      return this.isReplaceableBlock(ScriptDefaults.world.getBlockAt(index, index2, index3));
   }

   boolean isSupportAvailable(int index, int index2, int index3) {
      Block blockAt = ScriptDefaults.world.getBlockAt(index, index2, index3);
      return blockAt != null && !blockAt.interactable && !this.isReplaceableBlock(blockAt);
   }

   double reach() {
      return ScriptDefaults.client.isCreative() ? 5.0 : 4.5;
   }

   int placementTick(Entity entity) {
      return entity.getTicksExisted();
   }

   int floor(double amount) {
      int index = (int)amount;
      return amount < index ? index - 1 : index;
   }

   float clamp(float value, float value2, float value3) {
      return value < value2 ? value2 : (value > value3 ? value3 : value);
   }

   float wrapAngle(float value) {
      value %= 360.0F;
      if (value >= 180.0F) {
         value -= 360.0F;
      }

      if (value < -180.0F) {
         value += 360.0F;
      }

      return value;
   }

   boolean posEquals(int[] indexs, int[] indexs2) {
      return indexs != null && indexs2 != null && indexs[0] == indexs2[0] && indexs[1] == indexs2[1] && indexs[2] == indexs2[2];
   }

   String posKey(int[] indexs) {
      return indexs[0] + "," + indexs[1] + "," + indexs[2];
   }

   int[] posFromVec(Vec3 vec3) {
      return new int[]{this.floor(vec3.x), this.floor(vec3.y), this.floor(vec3.z)};
   }

   int[] offsetPos(int[] indexs, int index) {
      int[] indexs2 = this.FACE_OFFSETS[index >= 0 && index <= 5 ? index : 5];
      return new int[]{indexs[0] + indexs2[0], indexs[1] + indexs2[1], indexs[2] + indexs2[2]};
   }

   String faceName(int index) {
      return this.FACE_NAMES[index >= 0 && index <= 5 ? index : 5];
   }

   int faceFromName(String text) {
      if (text == null) {
         return -1;
      }

      String text2 = text.toUpperCase();

      for (int i = 0; i < this.FACE_NAMES.length; i++) {
         if (this.FACE_NAMES[i].equals(text2)) {
            return i;
         }
      }

      return -1;
   }

   void speed_onEnable() {
      ScriptDefaults.keybinds.setPressed("attack", false);
      this.speed_armAutomation();
   }

   void speed_onDisable() {
      this.speed_stopAutomation(false);
      this.speed_armed = false;
      this.restorePhysicalUse();
      ScriptDefaults.keybinds.setPressed("attack", false);
   }

   void speed_onWorldJoin(Entity entity) {
      if (entity != null && entity.isUser) {
         this.speed_stopAutomation(false);
      }
   }

   void speed_onPreUpdate() {
      if (this.speed_diagonalMode && this.speed_running && !ScriptDefaults.client.getScreen().isEmpty()) {
         this.speed_stopAutomation(true);
      } else {
         if (this.speed_running) {
            ScriptDefaults.keybinds.setPressed("attack", false);
            ScriptDefaults.keybinds.setPressed("use", false);
         }

         if (this.speed_running) {
            long time2 = ScriptDefaults.client.time();
            if (this.speed_freezeLastTickAt != 0L && time2 - this.speed_freezeLastTickAt > 300L) {
               this.speed_stopAutomation(true);
            } else {
               this.speed_freezeLastTickAt = time2;
               Entity player = ScriptDefaults.client.getPlayer();
               if (player != null && !player.isDead() && !(player.getFallDistance() > 7.0F)) {
                  this.handleAutoSwap(player);
                  if (!player.isHoldingBlock()) {
                     this.speed_stopAutomation(true);
                  }
               } else {
                  this.speed_stopAutomation(true);
               }
            }
         }
      }
   }

   void speed_onPostPlayerInput() {
      if (this.speed_running) {
         Entity player = ScriptDefaults.client.getPlayer();
         if (player != null) {
            if (!this.cancelOnMovementPress()) {
               if (this.speed_diagonalMode) {
                  this.diagonal_onPostPlayerInput(player);
               } else {
                  this.suppressSneakInput();
                  this.speed_currentTick = this.placementTick(player);
                  boolean flag = player.onGround();
                  boolean flag2 = flag && !this.speed_wasOnGround;
                  this.speed_wasOnGround = flag;
                  if (this.speed_runUp) {
                     this.speed_driveRunUp(player, flag);
                     if (this.speed_runUp || !this.speed_running) {
                        return;
                     }
                  }

                  if (!flag2 || this.speed_syncOnLanding(player)) {
                     boolean flag3 = false;
                     if (flag && this.speed_phase >= (this.speed_entryMode ? 12 : 9)) {
                        int[] indexs = this.speed_targets[this.speed_targets.length - 1];
                        double amount = this.speed_edgeGap(player, indexs);
                        if (amount >= 0.18 || ++this.speed_launchHold > 4) {
                           this.speed_launchHold = 0;
                           this.speed_lastLaunchGap = amount;
                           flag3 = this.speed_entryMode;
                           this.speed_entryMode = false;
                           this.speed_beginCycle(indexs);
                           if (!this.speed_running) {
                              return;
                           }

                           this.speed_phase = 0;
                           if (flag3) {
                              this.speed_printStatus("entry done");
                           }
                        }
                     }

                     this.speed_rescueHold = this.speed_phase == (this.speed_entryMode ? 11 : 8) && !flag ? this.speed_rescueHold + 1 : 0;
                     int speed_phase2 = this.speed_phase;
                     float[] values = this.speed_entryMode ? this.speed_entryYaw : (this.speed_flatMode ? this.flat_yawCurve : this.speed_yawCurve);
                     float[] values2 = this.speed_entryMode ? this.speed_entryPitch : (this.speed_flatMode ? this.flat_pitchCurve : this.speed_pitchCurve);
                     float[] values3 = this.speed_entryMode ? this.speed_entryForward : (this.speed_flatMode ? this.flat_forwardCurve : this.speed_forwardCurve);
                     float[] values4 = this.speed_entryMode ? this.speed_entryStrafe : (this.speed_flatMode ? this.flat_strafeCurve : this.speed_strafeCurve);
                     if (speed_phase2 >= values.length) {
                        speed_phase2 = values.length - 1;
                     }

                     float value = this.speed_hand * values4[speed_phase2];
                     boolean flag4 = speed_phase2 == 0;
                     boolean flag5 = speed_phase2 == 0 || speed_phase2 >= (this.speed_entryMode ? 12 : 9);
                     if (speed_phase2 == 0) {
                        this.flat_entryYawStep = 0.0F;
                        this.flat_entryPitchStep = 0.0F;
                     }

                     boolean speed_entryMode2 = this.speed_entryMode;
                     if (speed_entryMode2) {
                        if (this.speed_nextTargetIndex() >= 0) {
                           this.flat_solveEntryRotation(player);
                        } else {
                           if (!this.speed_rescueAim(player, values[speed_phase2])) {
                              this.speed_solveRotation(player, speed_phase2, values[speed_phase2], values2[speed_phase2]);
                           }

                           if (speed_phase2 >= 1) {
                              this.flat_easeEntryRotation(player, this.speed_solvedYaw, this.speed_solvedPitch, true);
                           }
                        }

                        this.speed_setRotation(this.speed_solvedYaw, this.speed_solvedPitch);
                        this.flat_driveEntry(player, flag4, flag5);
                     } else {
                        this.applyMovement(values3[speed_phase2], this.speed_strafeDrive(speed_phase2, value, player), flag4, flag5);
                        if (!this.speed_rescueAim(player, values[speed_phase2])) {
                           this.speed_solveRotation(player, speed_phase2, values[speed_phase2], values2[speed_phase2]);
                        }

                        this.speed_setRotation(this.speed_solvedYaw, this.speed_solvedPitch, flag3);
                     }

                     this.speed_runPlacement(player);
                     if (this.speed_running && this.speed_flatMode && !this.speed_entryMode && !flag && speed_phase2 >= 2 && speed_phase2 <= 7) {
                        float value2 = this.flat_correctFlight(player, values3[speed_phase2], value);
                        this.applyMovement(values3[speed_phase2], value2, flag4, flag5);
                     }

                     this.speed_advancePhase(player, flag);
                  }
               }
            }
         }
      }
   }

   void speed_driveRunUp(Entity entity, boolean flag) {
      if (!flag) {
         this.speed_stopAutomation(true);
         this.speed_printStatus("Left the block before the jump");
      } else if (++this.speed_runUpTicks > 80) {
         this.speed_stopAutomation(true);
         this.speed_printStatus("Never reached the edge");
      } else {
         Vec3 position = entity.getPosition();
         int[] indexs = this.speed_travelX != 0
            ? new int[]{this.floor(position.x), this.speed_lipBlock[1], this.speed_laneAxis}
            : new int[]{this.speed_laneAxis, this.speed_lipBlock[1], this.floor(position.z)};
         if (!this.posEquals(indexs, this.speed_anchor) && this.isSupportAvailable(indexs[0], indexs[1], indexs[2])) {
            this.speed_anchor = indexs;
            this.speed_buildTargets();
         }

         if (this.speed_edgeGap(entity, this.speed_anchor) >= 0.18
            && this.isReplaceable(this.speed_targets[0][0], this.speed_targets[0][1], this.speed_targets[0][2])) {
            this.speed_runUp = false;
            this.speed_phase = 0;
            this.speed_printStatus("launch tick=" + this.speed_runUpTicks + " gap=" + this.round2(this.speed_edgeGap(entity, this.speed_anchor)));
         } else {
            this.applyMovement(1.0F, 0.0F, false, true);
            this.speed_setRotation(this.speed_baseYaw, this.speed_entryPitch[0]);
            this.speed_lastPitch = this.speed_entryPitch[0];
            this.speed_lastPitchValid = true;
         }
      }
   }

   double speed_edgeGap(Entity entity, int[] indexs) {
      Vec3 position = entity.getPosition();
      return this.alongTravel(position.x, position.z, this.speed_travelX, this.speed_travelZ) - this.speed_frontEdgeAlong(indexs);
   }

   double speed_frontEdgeAlong(int[] indexs) {
      return this.alongTravel(indexs[0], indexs[2], this.speed_travelX, this.speed_travelZ) + (this.speed_travelX <= 0 && this.speed_travelZ <= 0 ? 0.0 : 1.0);
   }

   void speed_advancePhase(Entity entity, boolean flag) {
      int index = this.speed_entryMode ? 11 : 8;
      if (this.speed_phase >= index && !flag) {
         double amount = this.speed_anchor[1];
         if (entity.getPosition().y < amount + 0.8) {
            this.speed_stopAutomation(true);
            this.speed_printStatus("Fell past the landing block");
         }
      } else {
         int index2 = this.speed_entryMode ? this.speed_entryYaw.length - 1 : this.speed_yawCurve.length - 1;
         if (this.speed_phase < index2) {
            this.speed_phase++;
         }
      }
   }

   boolean speed_syncOnLanding(Entity entity) {
      int index = this.speed_entryMode ? 12 : 9;
      if (this.speed_phase >= index - 4 && this.speed_phase <= index + 1) {
         this.speed_phase = index;
         return true;
      } else {
         this.speed_stopAutomation(true);
         this.speed_printStatus("Landed on speed_phase " + this.speed_phase + ", expected " + index);
         return false;
      }
   }

   void speed_beginCycle(int[] indexs) {
      if (this.speed_flatMode && this.speed_targets != null) {
         for (int[] indexs2 : this.speed_targets) {
            if (!this.isSupportAvailable(indexs2[0], indexs2[1], indexs2[2]) || this.speed_ghostBlocks.contains(this.posKey(indexs2))) {
               this.speed_stopAutomation(true);
               this.speed_printStatus("Incomplete Flat Speed Telly cycle");
               return;
            }
         }
      }

      if (!this.isSupportAvailable(indexs[0], indexs[1], indexs[2])) {
         this.speed_stopAutomation(true);
         this.speed_printStatus("Missed the landing block " + this.posKey(indexs));
      } else {
         this.speed_anchor = new int[]{indexs[0], indexs[1], indexs[2]};
         this.speed_flatMode = !this.speed_diagonalMode && Math.random() < this.slider("randomization");
         this.speed_buildTargets();
         this.speed_cycleCount++;
         this.speed_updateDriftTrim();
         this.speed_printStatus(
            "cycle "
               + this.speed_cycleCount
               + " speed_anchor="
               + this.posKey(this.speed_anchor)
               + " placed="
               + this.speed_dbgPlaced
               + " missed="
               + this.speed_dbgMissed
               + " drift="
               + this.round2(this.laneDrift(ScriptDefaults.client.getPlayer(), this.speed_travelX, this.speed_laneAxis))
               + " launch="
               + this.round2(this.speed_lastLaunchGap)
               + " trim="
               + (
                  this.speed_flatMode
                     ? (
                        this.flat_laneActionPhase < 0
                           ? "-"
                           : (this.flat_laneActionStrafe > 0.5F ? "A@" : (this.flat_laneActionStrafe < -0.5F ? "D@" : "release@")) + this.flat_laneActionPhase
                     )
                     : (this.speed_driftTrimActive ? "out" : (this.speed_glideTrimActive ? "in" : "-"))
               )
         );
         this.flat_laneActionPhase = -1;
         this.flat_laneActionStrafe = -1.0F;
         this.speed_dbgPlaced = 0;
         this.speed_dbgMissed = 0;
      }
   }

   void speed_buildTargets() {
      if (this.speed_diagonalMode) {
         this.diagonal_buildTargets();
      } else {
         int index = this.travelFace(this.speed_travelX, this.speed_travelZ);
         if (!this.speed_entryMode) {
            if (this.speed_flatMode) {
               this.speed_targets = new int[][]{
                  this.speed_laneBlock(1, 0), this.speed_laneBlock(1, 1), this.speed_laneBlock(2, 0), this.speed_laneBlock(2, 1), this.speed_laneBlock(3, 1)
               };
               this.speed_supports = new int[][]{
                  this.speed_laneBlock(0, 0), this.speed_laneBlock(1, 0), this.speed_laneBlock(1, 0), this.speed_laneBlock(2, 0), this.speed_laneBlock(2, 1)
               };
               this.speed_faces = new int[]{index, 1, index, 1, index};
            } else {
               this.speed_targets = new int[][]{
                  this.speed_laneBlock(1, 0), this.speed_laneBlock(1, 1), this.speed_laneBlock(2, 1), this.speed_laneBlock(2, 2), this.speed_laneBlock(3, 1)
               };
               this.speed_supports = new int[][]{
                  this.speed_laneBlock(0, 0), this.speed_laneBlock(1, 0), this.speed_laneBlock(1, 1), this.speed_laneBlock(2, 1), this.speed_laneBlock(2, 1)
               };
               this.speed_faces = new int[]{index, 1, index, 1, index};
            }
         } else {
            this.speed_targets = new int[4][];
            this.speed_supports = new int[4][];
            this.speed_faces = new int[]{index, index, index, index};

            for (int i = 0; i < 4; i++) {
               this.speed_targets[i] = this.speed_laneBlock(i + 1, 0);
               this.speed_supports[i] = this.speed_laneBlock(i, 0);
            }
         }
      }
   }

   int[] speed_laneBlock(int index, int index2) {
      return new int[]{this.speed_anchor[0] + this.speed_travelX * index, this.speed_anchor[1] + index2, this.speed_anchor[2] + this.speed_travelZ * index};
   }

   double[] speed_aimPoint(int index, Vec3 vec3) {
      int[] indexs = this.speed_supports[index];
      int index2 = this.speed_faces[index];
      double amount = indexs[0] + 0.5 + (index2 == 1 ? 0.0 : this.FACE_OFFSETS[index2][0] * 0.5);
      double amount2 = indexs[2] + 0.5 + (index2 == 1 ? 0.0 : this.FACE_OFFSETS[index2][2] * 0.5);
      double amount3 = indexs[1] + (index2 == 1 ? 1.0 : 0.5);
      return new double[]{
         amount,
         amount3,
         amount2,
         this.alongTravel(vec3.x, vec3.z, this.speed_travelX, this.speed_travelZ) - this.alongTravel(amount, amount2, this.speed_travelX, this.speed_travelZ),
         Math.toDegrees(Math.atan2(-(amount - vec3.x), amount2 - vec3.z))
      };
   }

   float speed_aimPitch(double amount, double amount2, double amount3, float value) {
      double amount4 = Math.toRadians(this.wrapAngle(value - (this.speed_baseYaw + 180.0F)));
      double amount5 = amount3 / Math.max(0.2, Math.abs(Math.cos(amount4)));
      return (float)Math.toDegrees(Math.atan2(amount - amount2, amount5));
   }

   void flat_solveEntryRotation(Entity entity) {
      int i = this.speed_nextTargetIndex();
      if (i >= 0) {
         int[] indexs = this.speed_supports[i];
         int index = this.speed_faces[i];
         Vec3 position = entity.getPosition();
         double amount = position.y + entity.getEyeHeight();
         double[] amounts = this.speed_aimPoint(i, position);
         float yaw = entity.getYaw();
         float pitch = entity.getPitch();
         float value = (float)amounts[4];
         double amount2 = amounts[0] - position.x;
         double amount3 = amounts[2] - position.z;
         float value2 = (float)Math.toDegrees(Math.atan2(amount - amounts[1], Math.sqrt(amount2 * amount2 + amount3 * amount3)));
         float value3 = this.speed_entryMode && i == 0 && this.speed_phase <= 4 && this.flat_entryYawStep == 0.0F
            ? this.speed_hand * this.speed_firstTurnOffset(false)
            : 0.0F;
         double amount4 = Double.POSITIVE_INFINITY;
         int index2 = -1;

         for (int j = 0; j < 5; j++) {
            double amount5 = 0.2 + (this.speed_hand == 1 ? j : 4 - j) * 0.15;

            for (int k = 0; k < 5; k++) {
               double amount6 = indexs[0] + (index == 4 ? 0.0 : (index == 5 ? 1.0 : amount5));
               double amount7 = indexs[2] + (index == 2 ? 0.0 : (index == 3 ? 1.0 : amount5));
               double amount8 = indexs[1] + 0.2 + k * 0.15;
               amount2 = amount6 - position.x;
               amount3 = amount7 - position.z;
               double amount9 = amount - amount8;
               if (!(amount2 * amount2 + amount9 * amount9 + amount3 * amount3 > this.reach() * this.reach())) {
                  float value4 = (float)Math.toDegrees(Math.atan2(-amount2, amount3));
                  float value5 = (float)Math.toDegrees(Math.atan2(amount9, Math.sqrt(amount2 * amount2 + amount3 * amount3)));
                  if (this.speed_sightsFace(value4, value5, indexs, index)) {
                     for (int m = 0; m < 2; m++) {
                        float value6 = this.speed_wrapYawDelta(value4 - yaw);
                        float value7 = value5 - pitch;
                        float value8 = m == 0 ? 1.0F : 1.3333334F;
                        float value9 = yaw + value6 * value8;
                        float value10 = pitch + value7 * value8;
                        float value11 = this.flat_entryStep(this.speed_wrapYawDelta(value9 - yaw), this.flat_entryYawStep, this.flat_entryYawRate(), 10.0F);
                        float value12 = this.flat_entryStep(value10 - pitch, this.flat_entryPitchStep, 10.0F, 3.0F);
                        boolean flag = this.speed_sightsFace(yaw + value11, pitch + value12, indexs, index);
                        if (m == 0 || flag) {
                           double amount10 = flag
                              ? Math.abs(value11) / 32.0F + Math.abs(value12) / 10.0F
                              : Math.max(Math.abs(value6) / 32.0F, Math.abs(value7) / 10.0F);
                           amount10 += flag ? k * 2.0 + 0.001 * Math.abs(j - 2) : 0.001 * (Math.abs(j - 2) + Math.abs(k - 2));
                           boolean flag2 = Math.abs(value6) > 90.0F && value6 * value3 < 0.0F;
                           int index3 = flag ? 2 : (flag2 ? 0 : 1);
                           if (index3 > index2 || index3 == index2 && amount10 < amount4) {
                              amount4 = amount10;
                              index2 = index3;
                              value = value9;
                              value2 = value10;
                           }
                        }
                     }
                  }
               }
            }
         }

         boolean flag3 = index2 == 2;
         if (!flag3 && i == 0 && this.speed_phase <= 4) {
            value2 = Math.min(value2, 67.0F);
         }

         if (!flag3 && i == this.speed_targets.length - 1 && this.speed_phase >= 10) {
            this.speed_solvedYaw = yaw + this.clamp(this.speed_wrapYawDelta(value - yaw), -45.0F, 45.0F);
            this.speed_solvedPitch = this.clamp(value2, pitch - 14.0F, pitch + 14.0F);
            this.speed_lastPitch = this.speed_solvedPitch;
            this.speed_lastPitchValid = true;
            this.speed_yawTrim = 0.0F;
            this.speed_pitchTrim = 0.0F;
         } else {
            this.flat_easeEntryRotation(entity, value, value2, false);
            this.speed_yawTrim = 0.0F;
            this.speed_pitchTrim = 0.0F;
         }
      }
   }

   boolean flat_openingTurn() {
      return this.speed_entryMode && this.speed_phase <= 4 && this.speed_nextTargetIndex() == 0;
   }

   float flat_entryYawRate() {
      return this.flat_openingTurn() ? 36.0F : 32.0F;
   }

   float flat_entryStep(float value, float value2, float value3, float value4) {
      float value5 = this.clamp(value * 0.75F, -value3, value3);
      float value6 = this.clamp(value5, value2 - value4, value2 + value4);
      if (value6 * value > 0.0F && Math.abs(value6) > Math.abs(value)) {
         value6 = value;
      }

      return value6;
   }

   void flat_easeEntryRotation(Entity entity, float value, float value2, boolean flag) {
      float value3 = flag ? this.speed_entryReturnYaw(value) - entity.getYaw() : this.speed_wrapYawDelta(value - entity.getYaw());
      if (flag && this.flat_entryYawStep * value3 <= 0.0F) {
         this.flat_entryYawStep = 0.0F;
      }

      float value4 = value2 - entity.getPitch();
      this.flat_entryYawStep = this.flat_entryStep(value3, this.flat_entryYawStep, this.flat_entryYawRate(), 10.0F);
      this.flat_entryPitchStep = this.flat_entryStep(value4, this.flat_entryPitchStep, 10.0F, 3.0F);
      this.speed_solvedYaw = entity.getYaw() + this.flat_entryYawStep;
      this.speed_solvedPitch = this.clamp(entity.getPitch() + this.flat_entryPitchStep, -90.0F, 90.0F);
      this.speed_lastPitch = this.speed_solvedPitch;
      this.speed_lastPitchValid = true;
   }

   void flat_driveEntry(Entity entity, boolean flag, boolean flag2) {
      Vec3 motion = ScriptDefaults.client.getMotion();
      double amount = motion == null ? 0.0 : (this.speed_travelX == 0 ? motion.x : motion.z);
      double amount2 = Math.max(-0.35, Math.min(0.35, -this.laneDrift(entity, this.speed_travelX, this.speed_laneAxis) * 0.4 - amount * 4.0));
      double amount3 = this.speed_travelX + (this.speed_travelX == 0 ? amount2 : 0.0);
      double amount4 = this.speed_travelZ + (this.speed_travelZ == 0 ? amount2 : 0.0);
      double amount5 = Math.sqrt(amount3 * amount3 + amount4 * amount4);
      double yaw = Math.toRadians(entity.getYaw());
      float value = (float)((-Math.sin(yaw) * amount3 + Math.cos(yaw) * amount4) / amount5);
      float value2 = (float)((Math.cos(yaw) * amount3 + Math.sin(yaw) * amount4) / amount5);
      this.applyMovement(value, value2, flag, flag2);
      if (flag) {
         this.speed_printStatus(
            "takeoff cycle="
               + this.speed_cycleCount
               + " drift="
               + this.round2(this.laneDrift(entity, this.speed_travelX, this.speed_laneAxis))
               + " sideways="
               + this.round2(amount)
               + " headingError="
               + this.round2(this.wrapAngle(entity.getYaw() - this.speed_baseYaw))
         );
      }
   }

   void speed_solveRotation(Entity entity, int index, float value, float value2) {
      float value3 = this.speed_yawFromOffset(value);
      float value4 = 0.0F;
      float value5 = 0.0F;
      boolean flag = false;
      double amount = 0.0;
      double amount2 = 0.0;
      double amount3 = 0.0;
      int index2 = index >= (this.speed_entryMode ? 4 : 3) ? this.speed_nextTargetIndex() : -1;
      if (index2 >= 0) {
         Vec3 position = entity.getPosition();
         amount = position.y + entity.getEyeHeight();
         double[] amounts = this.speed_aimPoint(index2, position);
         amount2 = amounts[1];
         amount3 = amounts[3];
         flag = amount3 > 0.05;
         if (flag) {
            float value6 = this.speed_flatMode && !this.speed_entryMode ? 42.0F : 14.0F;
            float value7 = (float)amounts[4] + (this.speed_flatMode && !this.speed_entryMode ? 0.0F : this.speed_hand * 8.0F);
            value4 = this.clamp(this.speed_wrapYawDelta(value7 - value3), -value6, value6);
         }
      }

      float value8 = this.speed_flatMode && !this.speed_entryMode ? 18.0F : 12.0F;
      this.speed_yawTrim = this.clamp(value4, this.speed_yawTrim - value8, this.speed_yawTrim + value8);
      this.speed_solvedYaw = value3 + this.speed_yawTrim;
      if (flag) {
         float value9 = this.speed_aimPitch(amount, amount2, amount3, this.speed_solvedYaw);
         float value10 = this.speed_flatMode && !this.speed_entryMode ? 16.0F : (this.speed_entryMode && index2 == this.speed_targets.length - 1 ? 16.0F : 9.0F);
         value5 = this.clamp(value9 - value2, -value10, value10);
      }

      this.speed_pitchTrim = this.clamp(value5, this.speed_pitchTrim - 7.0F, this.speed_pitchTrim + 7.0F);
      float value11 = value2 + this.speed_pitchTrim;
      if (this.speed_lastPitchValid) {
         value11 = this.clamp(value11, this.speed_lastPitch - 14.0F, this.speed_lastPitch + 14.0F);
      }

      this.speed_lastPitch = value11;
      this.speed_lastPitchValid = true;
      this.speed_solvedPitch = value11;
   }

   boolean speed_rescueAim(Entity entity, float value) {
      if (this.speed_targets != null && this.speed_anchor != null && this.speed_appliedValid) {
         int index = this.speed_nextTargetIndex();
         if (index != this.speed_targets.length - 1) {
            return false;
         }

         if (this.speed_entryMode ? this.speed_phase >= 10 : this.speed_rescueHold >= 2) {
            Vec3 position = entity.getPosition();
            if (position.y < this.speed_anchor[1] + 0.9) {
               return false;
            }

            double amount = position.y + entity.getEyeHeight();
            double[] amounts = this.speed_aimPoint(index, position);
            double amount2 = amounts[3];
            if (amount2 <= 0.08) {
               return false;
            }

            this.speed_solvedYaw = this.speed_appliedYaw + this.clamp(this.speed_wrapYawDelta((float)amounts[4] - this.speed_appliedYaw), -25.0F, 25.0F);
            float value2 = this.speed_aimPitch(amount, amounts[1], amount2, this.speed_solvedYaw);
            float value3 = this.speed_lastPitchValid ? this.clamp(value2, this.speed_lastPitch - 14.0F, this.speed_lastPitch + 14.0F) : value2;
            this.speed_lastPitch = value3;
            this.speed_lastPitchValid = true;
            this.speed_solvedPitch = value3;
            this.speed_yawTrim = this.clamp(this.speed_wrapYawDelta(this.speed_solvedYaw - this.speed_yawFromOffset(value)), -14.0F, 14.0F);
            this.speed_printStatus(
               "rescue speed_phase=" + this.speed_phase + " look=" + (int)this.wrapAngle(this.speed_solvedYaw) + "/" + (int)this.speed_solvedPitch
            );
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   int speed_nextTargetIndex() {
      if (this.speed_targets == null) {
         return -1;
      }

      for (int i = 0; i < this.speed_targets.length; i++) {
         if (this.isReplaceable(this.speed_targets[i][0], this.speed_targets[i][1], this.speed_targets[i][2])
            && (this.speed_diagonalMode || this.speed_flatMode || this.speed_entryMode || i != 3 || this.speed_phase < 8)) {
            return i;
         }
      }

      return -1;
   }

   void speed_setRotation(float value, float value2) {
      this.speed_setRotation(value, value2, false);
   }

   float speed_entryReturnYaw(float value) {
      return this.speed_entryLaneYaw + this.speed_wrapYawDelta(value - this.speed_baseYaw);
   }

   void speed_setRotation(float value, float value2, boolean flag) {
      Entity player = ScriptDefaults.client.getPlayer();
      if (player != null) {
         float yaw = player.getYaw();
         this.speed_appliedYaw = flag ? this.speed_entryReturnYaw(value) : yaw + this.speed_wrapYawDelta(value - yaw);
         this.speed_appliedPitch = this.clamp(value2, -90.0F, 90.0F);
         this.writeTellyRotation(player, this.speed_appliedYaw, this.speed_appliedPitch);
         if (flag && Math.abs(this.speed_appliedYaw - yaw) >= 180.0F) {
            this.cameraHandoffArc = this.speed_appliedYaw - yaw;
            this.cameraEaseTargetYaw = this.speed_appliedYaw;
         }

         this.speed_appliedValid = true;
      }
   }

   void speed_runPlacement(Entity entity) {
      this.runPlacement(entity, true);
   }

   void speed_placeMiss(String text, int[] indexs) {
      if (this.speed_lastPlacementMissTick != this.speed_currentTick) {
         this.speed_lastPlacementMissTick = this.speed_currentTick;
         this.speed_dbgMissed++;
         this.speed_printStatus(
            "t"
               + this.speed_currentTick % 1000
               + " miss speed_phase="
               + this.speed_phase
               + " "
               + text
               + (indexs == null ? "" : " " + this.posKey(indexs))
               + " look="
               + (int)this.wrapAngle(this.speed_appliedYaw)
               + "/"
               + (int)this.speed_appliedPitch
               + (this.speed_flatMode ? this.flat_positionDiagnostic() : "")
         );
      }
   }

   String flat_positionDiagnostic() {
      Entity player = ScriptDefaults.client.getPlayer();
      if (player == null) {
         return "";
      }

      Vec3 position = player.getPosition();
      Vec3 motion = ScriptDefaults.client.getMotion();
      return " pos="
         + this.round2(position.x)
         + ","
         + this.round2(position.y)
         + ","
         + this.round2(position.z)
         + " next="
         + this.speed_nextTargetIndex()
         + (motion == null ? "" : " sideways=" + this.round2(this.speed_travelX == 0 ? motion.x : motion.z));
   }

   void speed_keepSweep(Entity entity, int[] indexs, int index) {
      float prevYaw = entity.getPrevYaw();
      float prevPitch = entity.getPrevPitch();
      float value = this.speed_appliedYaw - prevYaw;
      float value2 = this.speed_wrapYawDelta(value);
      if (value2 != value) {
         prevYaw = this.speed_appliedYaw - value2;
      }

      if (this.speed_sightsFace(prevYaw, prevPitch, indexs, index)) {
         entity.setPrevYaw(prevYaw);
      } else {
         float value3 = 0.0F;
         float value4 = 1.0F;

         for (int i = 0; i < 6; i++) {
            float value5 = (value3 + value4) * 0.5F;
            if (this.speed_sightsFace(prevYaw + value2 * value5, prevPitch + (this.speed_appliedPitch - prevPitch) * value5, indexs, index)) {
               value4 = value5;
            } else {
               value3 = value5;
            }
         }

         entity.setPrevYaw(prevYaw + value2 * value4);
         entity.setPrevPitch(prevPitch + (this.speed_appliedPitch - prevPitch) * value4);
      }
   }

   boolean speed_sightsFace(float value, float value2, int[] indexs, int index) {
      return this.hitsFace(ScriptDefaults.client.raycastBlock(this.reach(), value, value2), indexs, index);
   }

   boolean hitsFace(Object[] objects, int[] indexs, int index) {
      return this.validBlockRay(objects) && this.faceFromName((String)objects[2]) == index && this.posEquals(this.posFromVec((Vec3)objects[0]), indexs);
   }

   String speedTargetBlocker(int[] indexs, int[] indexs2, int index) {
      int index2 = this.speed_targetIndex(indexs2);
      if (index2 < 0) {
         return "notarget";
      } else if (!this.speed_diagonalMode && !this.speed_flatMode && !this.speed_entryMode && index2 == 3 && this.speed_phase >= 8) {
         return "late";
      } else {
         return this.speed_faces[index2] == index && this.posEquals(this.speed_supports[index2], indexs) ? "ok" : "badface";
      }
   }

   int speed_targetIndex(int[] indexs) {
      if (this.speed_targets != null && indexs != null) {
         for (int i = 0; i < this.speed_targets.length; i++) {
            if (this.posEquals(this.speed_targets[i], indexs)) {
               return i;
            }
         }

         return -1;
      } else {
         return -1;
      }
   }

   float speed_strafeDrive(int index, float value, Entity entity) {
      if (this.speed_entryMode) {
         return value;
      } else if (this.speed_flatMode) {
         return value;
      } else if (index == 0 && this.speed_driftTrimActive) {
         return 0.0F;
      } else {
         return index >= 4 && index <= 7 && this.speed_glideTrimActive ? 0.0F : value;
      }
   }

   void speed_updateDriftTrim() {
      Entity player = ScriptDefaults.client.getPlayer();
      if (player == null || this.speed_anchor == null) {
         this.speed_resetDriftTrim();
      } else if (this.speed_flatMode) {
         this.speed_driftTrimActive = false;
         this.speed_glideTrimActive = false;
      } else {
         double amount = this.laneDrift(player, this.speed_travelX, this.speed_laneAxis) * this.speed_driftSignOfStrafe();
         this.speed_driftTrimActive = amount > 0.6;
         this.speed_glideTrimActive = amount < 0.15;
      }
   }

   float flat_correctFlight(Entity entity, float value, float value2) {
      Vec3 motion = ScriptDefaults.client.getMotion();
      if (motion == null) {
         return value2;
      }

      double amount = this.laneDrift(entity, this.speed_travelX, this.speed_laneAxis);
      double amount2 = this.speed_travelX != 0 ? motion.z : motion.x;
      double amount3 = Math.max(-0.04, Math.min(0.04, -amount * 0.2));
      double[] yaw = this.movementVector(entity.getYaw(), value, value2);
      double amount4 = this.speed_travelX != 0 ? yaw[1] : yaw[0];
      double amount5 = Math.abs(amount2 + amount4 * 0.02 - amount3);
      float value3 = value2;
      float[] values = new float[]{0.0F, this.speed_hand};

      for (float value4 : values) {
         double[] yaw2 = this.movementVector(entity.getYaw(), value, value4);
         double amount6 = (yaw2[0] - yaw[0]) * this.speed_travelX + (yaw2[1] - yaw[1]) * this.speed_travelZ;
         if (!(amount6 < -0.2)) {
            double amount7 = this.speed_travelX != 0 ? yaw2[1] : yaw2[0];
            double amount8 = Math.abs(amount2 + amount7 * 0.02 - amount3);
            if (!(amount8 + 0.002 >= amount5)) {
               amount5 = amount8;
               value3 = value4;
            }
         }
      }

      if (value3 != value2) {
         this.flat_laneActionPhase = this.speed_phase;
         this.flat_laneActionStrafe = value3;
         String text = value3 > 0.5F ? "A" : (value3 < -0.5F ? "D" : (this.speed_hand == 1 ? "release-D" : "release-A"));
         this.speed_printStatus("lane phase=" + this.speed_phase + " key=" + text + " drift=" + this.round2(amount) + " sideways=" + this.round2(amount2));
      }

      return value3;
   }

   double[] movementVector(float value, float value2, float value3) {
      double amount = Math.toRadians(value);
      double amount2 = Math.sin(amount);
      double amount3 = Math.cos(amount);
      double amount4 = Math.sqrt(value3 * value3 + value2 * value2);
      if (amount4 < 1.0) {
         amount4 = 1.0;
      }

      return new double[]{(value3 * amount3 - value2 * amount2) / amount4, (value2 * amount3 + value3 * amount2) / amount4};
   }

   double speed_driftSignOfStrafe() {
      float value = this.speed_yawFromOffset(this.speed_flatMode ? this.flat_yawCurve[0] : this.speed_yawCurve[0]);
      float value2 = this.speed_flatMode ? this.flat_forwardCurve[0] : this.speed_forwardCurve[0];
      float value3 = this.speed_hand * (this.speed_flatMode ? this.flat_strafeCurve[0] : this.speed_strafeCurve[0]);
      double[] amounts = this.movementVector(value, value2, value3);
      double[] amounts2 = this.movementVector(value, value2, 0.0F);
      int index = this.speed_travelX != 0 ? 1 : 0;
      return amounts[index] >= amounts2[index] ? 1.0 : -1.0;
   }

   void speed_armAutomation() {
      this.speed_armed = true;
      this.speed_running = false;
      this.speed_entryMode = true;
      this.speed_phase = 0;
      this.speed_printStatus("Armed. Walk forward toward an edge, facing straight or diagonal");
   }

   int speed_selectHand(float value, float value2, boolean flag) {
      float value3 = this.wrapAngle(value - value2);
      if (value3 != 0.0F && value3 != -180.0F) {
         return value3 * this.speed_firstTurnOffset(flag) < 0.0F ? -1 : 1;
      } else {
         return 1;
      }
   }

   float speed_firstTurnOffset(boolean flag) {
      float[] values = flag ? this.diagonal_yawCurve : this.speed_entryYaw;

      for (float value : values) {
         if (Math.abs(value) >= 10.0F) {
            return value;
         }
      }

      return 0.0F;
   }

   float speed_yawFromOffset(float value) {
      return this.speed_baseYaw + this.speed_hand * value;
   }

   float speed_wrapYawDelta(float value) {
      float value2 = this.wrapAngle(value);
      return this.speed_hand == -1 && value2 == -180.0F ? 180.0F : value2;
   }

   void speed_beginAutomation(int[] indexs, float value, boolean flag) {
      Entity player = ScriptDefaults.client.getPlayer();
      if (player == null || !player.isHoldingBlock()) {
         this.speed_printStatus("Hold blocks before starting");
      } else if (indexs != null) {
         float yaw = player.getYaw();
         float value2 = flag ? Math.round((value - 45.0F) / 90.0F) * 90.0F + 45.0F : Math.round(value / 90.0F) * 90.0F;
         int index = this.speed_selectHand(yaw, value2, flag);
         if (flag) {
            int[] indexs2 = this.speed_travelFromYawFor(true, value2);
            if (!this.diagonal_firstStepClear(indexs, indexs2, index)) {
               index = -index;
               if (!this.diagonal_firstStepClear(indexs, indexs2, index)) {
                  return;
               }
            }
         }

         this.speed_diagonalMode = flag;
         this.speed_flatMode = false;
         this.speed_baseYaw = value2;
         this.speed_calculateTravelDirection(this.speed_baseYaw);
         this.speed_entryLaneYaw = yaw + this.wrapAngle(this.speed_baseYaw - yaw);
         int[] indexs3 = indexs;
         this.speed_hand = index;
         this.speed_lipBlock = new int[]{indexs3[0], indexs3[1], indexs3[2]};
         this.speed_laneAxis = this.speed_travelX != 0 ? indexs3[2] : indexs3[0];
         this.speed_ghostBlocks.clear();
         this.speed_entryMode = true;
         this.speed_phase = 0;
         this.speed_armed = false;
         this.speed_running = true;
         this.speed_startUseSuppressionUntil = ScriptDefaults.client.time() + 300L;
         this.speed_freezeLastTickAt = ScriptDefaults.client.time();
         this.speed_initialHolds = 0;
         this.speed_cycleCount = 0;
         this.speed_wasOnGround = true;
         this.speed_lastLaunchGap = 0.0;
         this.speed_runUp = true;
         this.speed_runUpTicks = 0;
         this.speed_launchHold = 0;
         this.speed_rescueHold = 0;
         this.speed_resetDriftTrim();
         this.speed_dbgPlaced = 0;
         this.speed_dbgMissed = 0;
         this.speed_placedTick = Integer.MIN_VALUE;
         this.speed_currentTick = this.placementTick(player);
         this.speed_appliedValid = false;
         this.speed_lastPitch = this.speed_entryPitch[0];
         this.speed_lastPitchValid = false;
         this.speed_yawTrim = 0.0F;
         this.speed_pitchTrim = 0.0F;
         this.speed_anchor = new int[]{indexs3[0], indexs3[1], indexs3[2]};
         if (this.speed_diagonalMode) {
            this.diagonal_lastInputTick = Integer.MIN_VALUE;
            this.speed_entryMode = false;
         }

         this.speed_buildTargets();
         this.speed_initialHolds = this.captureMovementHolds();
         ScriptDefaults.keybinds.setPressed("attack", false);
         ScriptDefaults.keybinds.setPressed("use", false);
         this.speed_printStatus(
            (this.speed_diagonalMode ? "[diagonal-control-v1] Started at " : "[flat-control-v9] Started at ")
               + this.posKey(this.speed_anchor)
               + " travel="
               + this.speed_travelX
               + ","
               + this.speed_travelZ
               + " motion="
               + (this.speed_hand == 1 ? "original" : "mirrored")
         );
      }
   }

   void speed_stopAutomation(boolean flag) {
      this.diagonal_lastInputTick = Integer.MIN_VALUE;
      this.speed_armed = false;
      this.speed_running = false;
      this.releaseCamera();
      this.speed_entryMode = true;
      this.speed_phase = 0;
      this.speed_anchor = null;
      this.speed_targets = null;
      this.speed_supports = null;
      this.speed_faces = null;
      this.speed_cycleCount = 0;
      this.speed_wasOnGround = false;
      this.speed_runUp = false;
      this.speed_runUpTicks = 0;
      this.speed_lipBlock = null;
      this.speed_launchHold = 0;
      this.speed_lastLaunchGap = 0.0;
      this.speed_rescueHold = 0;
      this.speed_resetDriftTrim();
      this.speed_appliedValid = false;
      this.speed_lastPitchValid = false;
      this.speed_yawTrim = 0.0F;
      this.speed_pitchTrim = 0.0F;
      this.speed_freezeLastTickAt = 0L;
      this.speed_initialHolds = 0;
      this.speed_placedTick = Integer.MIN_VALUE;
      this.speed_currentTick = Integer.MIN_VALUE;
      this.speed_startUseSuppressionUntil = 0L;

      try {
         this.speed_ghostBlocks.clear();
         ScriptDefaults.client.setForward(0.0F);
         ScriptDefaults.client.setStrafe(0.0F);
         ScriptDefaults.client.setJump(false);
         ScriptDefaults.client.setSprinting(false);
         this.releaseMovementKeys();
         this.restorePhysicalUse();
         ScriptDefaults.keybinds.setPressed("attack", ScriptDefaults.keybinds.isMouseDown(0));
      } catch (Exception exception) {
      }

      this.speed_armed = true;
      if (flag) {
         this.speed_printStatus("Stopped. Release movement before approaching an edge again");
      }
   }

   void speed_resetDriftTrim() {
      this.speed_driftTrimActive = false;
      this.speed_glideTrimActive = false;
      this.flat_laneActionPhase = -1;
      this.flat_laneActionStrafe = -1.0F;
   }

   void speed_calculateTravelDirection(float value) {
      int[] indexs = this.speed_travelFromYaw(value);
      this.speed_travelX = indexs[0];
      this.speed_travelZ = indexs[1];
   }

   int[] speed_travelFromYaw(float value) {
      return this.speed_travelFromYawFor(this.speed_diagonalMode, value);
   }

   int[] speed_travelFromYawFor(boolean flag, float value) {
      if (flag) {
         double amount = Math.toRadians(Math.round((value - 45.0F) / 90.0F) * 90.0F + 45.0F);
         return new int[]{Math.sin(amount) < 0.0 ? 1 : -1, Math.cos(amount) > 0.0 ? 1 : -1};
      } else {
         double amount2 = Math.toRadians(Math.round(value / 90.0F) * 90.0F);
         int index = (int)Math.round(-Math.sin(amount2));
         int index2 = (int)Math.round(Math.cos(amount2));
         return Math.abs(index) >= Math.abs(index2) ? new int[]{index, 0} : new int[]{0, index2};
      }
   }

   void speed_printStatus(String text) {
      try {
         if (this.button("Debug")) {
            ScriptDefaults.client.print(
               (this.speed_diagonalMode ? "DiagonalSpeedTelly | " : (this.speed_flatMode ? "FlatSpeedTelly | " : "SpeedTelly | ")) + text
            );
         }
      } catch (Exception exception) {
      }
   }

   int[] diagonal_firstStep(int index, int index2, int index3) {
      int index4 = (index - index2) / 2;
      int index5 = (index + index2) / 2;
      return index3 == -1 ? new int[]{index - index4, index2 - index5} : new int[]{index4, index5};
   }

   boolean diagonal_firstStepClear(int[] indexs, int[] indexs2, int index) {
      int[] indexs3 = this.diagonal_firstStep(indexs2[0], indexs2[1], index);
      return this.isReplaceable(indexs[0] + indexs3[0], indexs[1], indexs[2] + indexs3[1]);
   }

   int[] diagonal_block(int[] indexs, int index, int index2, int index3) {
      return new int[]{
         this.speed_anchor[0] + indexs[0] * index + (this.speed_travelX - indexs[0]) * index2,
         this.speed_anchor[1] + index3,
         this.speed_anchor[2] + indexs[1] * index + (this.speed_travelZ - indexs[1]) * index2
      };
   }

   void diagonal_buildTargets() {
      int[] indexs = this.diagonal_firstStep(this.speed_travelX, this.speed_travelZ, this.speed_hand);
      int index = this.travelFace(indexs[0], indexs[1]);
      int index2 = this.travelFace(this.speed_travelX - indexs[0], this.speed_travelZ - indexs[1]);
      this.speed_targets = new int[][]{
         this.diagonal_block(indexs, 1, 0, 0),
         this.diagonal_block(indexs, 1, 0, 1),
         this.diagonal_block(indexs, 1, 1, 0),
         this.diagonal_block(indexs, 1, 1, 1),
         this.diagonal_block(indexs, 2, 1, 1),
         this.diagonal_block(indexs, 2, 2, 1)
      };
      this.speed_supports = new int[][]{
         this.diagonal_block(indexs, 0, 0, 0),
         this.diagonal_block(indexs, 1, 0, 0),
         this.diagonal_block(indexs, 1, 0, 0),
         this.diagonal_block(indexs, 1, 1, 0),
         this.diagonal_block(indexs, 1, 1, 1),
         this.diagonal_block(indexs, 2, 1, 1)
      };
      this.speed_faces = new int[]{index, 1, index2, 1, index, index2};
   }

   double diagonal_along(Vec3 vec3, int[] indexs) {
      return (vec3.x - indexs[0] - 0.5) * this.speed_travelX + (vec3.z - indexs[2] - 0.5) * this.speed_travelZ;
   }

   double diagonal_drift(Vec3 vec3, int[] indexs) {
      return ((vec3.x - indexs[0] - 0.5) * -this.speed_travelZ + (vec3.z - indexs[2] - 0.5) * this.speed_travelX) / Math.sqrt(2.0);
   }

   void diagonal_driveRunUp(Entity entity) {
      if (entity.onGround()
         && ++this.speed_runUpTicks <= 80
         && this.isSupportAvailable(this.speed_lipBlock[0], this.speed_lipBlock[1], this.speed_lipBlock[2])
         && !(Math.abs(entity.getPosition().y - this.speed_lipBlock[1] - 1.0) > 0.05)) {
         double position2 = this.diagonal_along(entity.getPosition(), this.speed_lipBlock);
         if (position2 >= 0.8) {
            Vec3 motion = ScriptDefaults.client.getMotion();
            double amount = motion == null ? 0.0 : (motion.x * this.speed_travelX + motion.z * this.speed_travelZ) / Math.sqrt(2.0);
            if (!(amount < 0.12) && !(position2 > 1.55) && !(Math.abs(this.diagonal_drift(entity.getPosition(), this.speed_lipBlock)) > 0.45)) {
               this.speed_runUp = false;
               this.speed_phase = 0;
            } else {
               this.speed_stopAutomation(true);
               this.speed_printStatus("Unsafe diagonal takeoff speed or position");
            }
         } else if (Math.abs(this.diagonal_drift(entity.getPosition(), this.speed_lipBlock)) > 0.45) {
            this.speed_stopAutomation(true);
         } else {
            this.speed_setRotation(this.speed_baseYaw, this.diagonal_pitchCurve[0]);
            this.applyMovement(1.0F, 0.0F, false, true);
         }
      } else {
         this.speed_stopAutomation(true);
      }
   }

   boolean diagonal_targetsComplete() {
      if (this.speed_targets == null) {
         return false;
      }

      for (int[] indexs : this.speed_targets) {
         if (!this.isSupportAvailable(indexs[0], indexs[1], indexs[2]) || this.speed_ghostBlocks.contains(this.posKey(indexs))) {
            return false;
         }
      }

      return true;
   }

   boolean diagonal_onLandingBlock(Entity entity) {
      Vec3 position = entity.getPosition();
      double width = entity.getWidth() / 2.0;

      for (int i = 4; i < 6; i++) {
         int[] indexs = this.speed_targets[i];
         if (this.isSupportAvailable(indexs[0], indexs[1], indexs[2])
            && !this.speed_ghostBlocks.contains(this.posKey(indexs))
            && Math.abs(position.y - indexs[1] - 1.0) < 0.05
            && position.x + width > indexs[0]
            && position.x - width < indexs[0] + 1.0
            && position.z + width > indexs[2]
            && position.z - width < indexs[2] + 1.0) {
            return true;
         }
      }

      return false;
   }

   void diagonal_onPostPlayerInput(Entity entity) {
      if (!ScriptDefaults.client.getScreen().isEmpty()) {
         this.speed_stopAutomation(true);
      } else {
         int index = this.placementTick(entity);
         if (this.diagonal_lastInputTick != index) {
            this.diagonal_lastInputTick = index;
            this.speed_currentTick = index;
            this.suppressSneakInput();
            boolean flag = entity.onGround();
            if (this.speed_runUp) {
               this.diagonal_driveRunUp(entity);
               if (!this.speed_running || this.speed_runUp) {
                  return;
               }
            }

            boolean flag2 = flag && !this.speed_wasOnGround;
            this.speed_wasOnGround = flag;
            if (flag2) {
               if (this.speed_phase < 7 || !this.diagonal_onLandingBlock(entity)) {
                  this.speed_stopAutomation(true);
                  this.speed_printStatus("Wrong diagonal landing height or support");
                  return;
               }

               this.speed_phase = 9;
               this.speed_launchHold = 0;
            }

            if (flag && this.speed_phase > 0) {
               if (!this.diagonal_onLandingBlock(entity) || ++this.speed_launchHold > 6) {
                  this.speed_stopAutomation(true);
                  this.speed_printStatus("Incomplete or unsafe diagonal landing");
                  return;
               }

               int[] indexs = this.speed_targets[5];
               double position = this.diagonal_along(entity.getPosition(), indexs);
               if (this.diagonal_targetsComplete() && position >= 0.25) {
                  if (position > 1.55 || Math.abs(this.diagonal_drift(entity.getPosition(), indexs)) > 0.55) {
                     this.speed_stopAutomation(true);
                     return;
                  }

                  this.speed_anchor = new int[]{indexs[0], indexs[1], indexs[2]};
                  this.diagonal_buildTargets();
                  this.speed_phase = 0;
                  this.speed_launchHold = 0;
                  this.speed_cycleCount++;
                  this.speed_printStatus(
                     "cycle "
                        + this.speed_cycleCount
                        + " anchor="
                        + this.posKey(this.speed_anchor)
                        + " placed="
                        + this.speed_dbgPlaced
                        + " missed="
                        + this.speed_dbgMissed
                  );
                  this.speed_dbgPlaced = 0;
                  this.speed_dbgMissed = 0;
               }
            }

            label216: {
               if (!flag) {
                  if (this.speed_phase > 11) {
                     break label216;
                  }

                  double amount = this.speed_anchor[1];
                  if (entity.getPosition().y < amount + 1.85 && this.speed_phase >= 8) {
                     break label216;
                  }
               }

               int index2 = Math.min(this.speed_phase, 9);
               boolean flag3 = index2 >= 8 && (this.diagonal_targetsComplete() || this.diagonal_onLandingBlock(entity));
               int index3 = flag && !flag2 ? 0 : 9;
               float value = this.speed_yawFromOffset(this.diagonal_yawCurve[flag3 ? index3 : index2]);
               float value2 = flag3 ? this.diagonal_pitchCurve[index3] : this.diagonal_pitchCurve[index2];
               if (index2 >= 2 && !flag3) {
                  this.diagonal_solveRotation(entity, value, value2);
               } else {
                  this.speed_solvedYaw = value;
                  this.speed_solvedPitch = value2;
               }

               if (flag3) {
                  this.diagonal_easeReturnRotation(entity);
               }

               this.speed_setRotation(this.speed_solvedYaw, this.speed_solvedPitch);
               float value3 = index2 != 0 && !flag3 ? -1.0F : 1.0F;
               float value4 = index2 > 1 && !flag3 ? 0.0F : this.speed_hand;
               if (index2 >= 2 && index2 <= 7) {
                  value4 = this.diagonal_flightStrafe(entity);
               }

               this.applyMovement(value3, value4, index2 == 0 && flag, index2 == 0 || flag3 && flag);
               if (index2 >= 2 && !flag3) {
                  this.speed_runPlacement(entity);
               }

               this.speed_phase++;
               return;
            }

            this.speed_stopAutomation(true);
            this.speed_printStatus("Missed the raised diagonal landing");
         }
      }
   }

   void speed_onPostMotion() {
      if (this.speed_running && this.speed_diagonalMode && !this.speed_runUp) {
         Entity player = ScriptDefaults.client.getPlayer();
         if (player != null && ScriptDefaults.client.getScreen().isEmpty()) {
            int index = Math.min(this.speed_phase, 9);
            if (index <= 7) {
               if (index < 2) {
                  this.speed_setRotation(this.speed_yawFromOffset(this.diagonal_yawCurve[index]), this.diagonal_pitchCurve[index]);
               } else {
                  int index2 = this.speed_nextTargetIndex();
                  if (index2 >= 0) {
                     this.diagonal_solveRotation(player, this.speed_yawFromOffset(this.diagonal_yawCurve[index]), this.diagonal_pitchCurve[index]);
                     if (this.speed_sightsFace(this.speed_solvedYaw, this.speed_solvedPitch, this.speed_supports[index2], this.speed_faces[index2])) {
                        this.speed_setRotation(this.speed_solvedYaw, this.speed_solvedPitch);
                     }
                  }
               }
            }
         }
      }
   }

   void diagonal_solveRotation(Entity entity, float value, float value2) {
      int index = this.speed_nextTargetIndex();
      this.speed_solvedYaw = value;
      this.speed_solvedPitch = value2;
      if (index >= 0) {
         int[] indexs = this.speed_supports[index];
         int index2 = this.speed_faces[index];
         Vec3 position = entity.getPosition();
         double amount = Double.POSITIVE_INFINITY;
         float value3 = this.speed_phase >= 8 ? this.speed_yawFromOffset(this.diagonal_yawCurve[7]) : value;
         boolean flag = this.speed_hand == -1 && index2 == 1;
         boolean flag2 = this.speed_hand == -1 && this.speed_travelX != this.speed_travelZ;

         for (int i = 0; i < 5; i++) {
            for (int j = 0; j < 5; j++) {
               byte byteValue = (byte)(flag ? j : i);
               byte byteValue2 = (byte)(flag ? i : j);
               double amount2 = 0.15 + (flag2 ? 4 - byteValue : byteValue) * 0.175;
               double amount3 = 0.15 + (flag2 && index2 == 1 ? 4 - byteValue2 : byteValue2) * 0.175;
               double amount4 = indexs[0] + (index2 == 4 ? 0.0 : (index2 == 5 ? 1.0 : amount2));
               double amount5 = indexs[1] + (index2 == 1 ? 1.0 : amount3);
               double amount6 = indexs[2] + (index2 == 2 ? 0.0 : (index2 == 3 ? 1.0 : (index2 == 1 ? amount3 : amount2)));
               double amount7 = amount4 - position.x;
               double amount8 = amount6 - position.z;
               double amount9 = position.y + entity.getEyeHeight() - amount5;
               if (!(amount7 * amount7 + amount9 * amount9 + amount8 * amount8 > this.reach() * this.reach())) {
                  float value4 = (float)Math.toDegrees(Math.atan2(-amount7, amount8));
                  float value5 = (float)Math.toDegrees(Math.atan2(amount9, Math.sqrt(amount7 * amount7 + amount8 * amount8)));
                  float value6 = Math.abs(this.wrapAngle(value4 - value3));
                  if (!(value6 > (this.speed_phase >= 7 ? 65.0F : 30.0F))
                     && !(Math.abs(this.wrapAngle(value4 - entity.getYaw())) > 100.0F)
                     && !(Math.abs(value5 - entity.getPitch()) > 18.0F)) {
                     double amount10 = Math.abs(this.wrapAngle(value4 - entity.getYaw())) + Math.abs(value5 - entity.getPitch()) * 0.5;
                     double amount11 = value6 + Math.abs(value5 - value2) * 0.5 + amount10 * 0.2;
                     if (!(amount11 >= amount) && this.speed_sightsFace(value4, value5, indexs, index2)) {
                        amount = amount11;
                        this.speed_solvedYaw = value4;
                        this.speed_solvedPitch = value5;
                     }
                  }
               }
            }
         }

         if (amount == Double.POSITIVE_INFINITY && this.speed_phase >= 8) {
            this.speed_solvedYaw = value3;
            this.speed_solvedPitch = this.diagonal_pitchCurve[7];
         }
      }
   }

   void diagonal_easeReturnRotation(Entity entity) {
      float value = this.speed_wrapYawDelta(this.speed_solvedYaw - entity.getYaw());
      float value2 = this.speed_solvedPitch - entity.getPitch();
      this.speed_solvedYaw = entity.getYaw() + this.clamp(value, -55.0F, 55.0F);
      this.speed_solvedPitch = entity.getPitch() + this.clamp(value2, -14.0F, 14.0F);
   }

   float diagonal_flightStrafe(Entity entity) {
      Vec3 motion = ScriptDefaults.client.getMotion();
      if (motion == null) {
         return 0.0F;
      }

      double position = this.diagonal_drift(entity.getPosition(), this.speed_anchor);
      double amount = (-motion.x * this.speed_travelZ + motion.z * this.speed_travelX) / Math.sqrt(2.0);
      float value = 0.0F;
      double amount2 = Double.POSITIVE_INFINITY;
      float[] values = new float[]{0.0F, this.speed_hand, -this.speed_hand};

      for (float value2 : values) {
         double[] yaw = this.movementVector(entity.getYaw(), -1.0F, value2);
         double amount3 = (yaw[0] * this.speed_travelX + yaw[1] * this.speed_travelZ) / Math.sqrt(2.0);
         if (!(amount3 < 0.65)) {
            double amount4 = (-yaw[0] * this.speed_travelZ + yaw[1] * this.speed_travelX) / Math.sqrt(2.0);
            double amount5 = Math.abs(amount + amount4 * 0.02 + Math.max(-0.04, Math.min(0.04, position * 0.15)));
            if (value2 != 0.0F) {
               amount5 += 0.003;
            }

            if (amount5 < amount2) {
               amount2 = amount5;
               value = value2;
            }
         }
      }

      return value;
   }
}
