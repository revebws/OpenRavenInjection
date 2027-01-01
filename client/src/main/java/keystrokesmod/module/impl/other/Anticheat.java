package keystrokesmod.module.impl.other;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import io.github.raveninjection.client.platform.NativeHooks;
import io.github.raveninjection.client.runtime.ChatMessageRuntime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.UUID;
import keystrokesmod.event.AntiCheatFlagEvent;
import keystrokesmod.event.PreMotionEvent;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.other.AnticheatContext.State;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.BlockUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.block.Block;
import net.minecraft.block.BlockAir;
import net.minecraft.block.BlockBush;
import net.minecraft.block.BlockLeaves;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.event.ClickEvent;
import net.minecraft.event.HoverEvent;
import net.minecraft.event.HoverEvent.Action;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S22PacketMultiBlockChange;
import net.minecraft.network.play.server.S23PacketBlockChange;
import net.minecraft.network.play.server.S25PacketBlockBreakAnim;
import net.minecraft.network.play.server.S22PacketMultiBlockChange.BlockUpdateData;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.util.BlockPos.MutableBlockPos;

public class Anticheat extends Module {
   public static SliderSetting flagInterval;
   public static ButtonSetting addCheatersAsEnemy;
   public static ButtonSetting autoReport;
   public static ButtonSetting disableOutsideMinigames;
   public static ButtonSetting hideChatAlerts;
   public static ButtonSetting ignoreTeammates;
   public static ButtonSetting sendPartyChat;
   public static ButtonSetting shouldPing;
   private static final MutableBlockPos below = new MutableBlockPos();
   private static final HashMap<UUID, Anticheat.Tracker> trackers = new HashMap<>();
   private static final HashMap<UUID, HashMap<Anticheat.Check, Long>> lastFlags = new HashMap<>();
   private static final HashMap<UUID, S25PacketBlockBreakAnim> breakingPlayers = new HashMap<>();
   private static final HashMap<BlockPos, S25PacketBlockBreakAnim> breakingBlocks = new HashMap<>();
   private static final HashSet<String> reported = new HashSet<>();
   private static String partyMessage;
   private static String reportName;
   private static long lastPing;
   private static volatile long lastClientBoundPacket;
   private static final Anticheat.Placement[] keepYPlacements = new Anticheat.Placement[32];
   private static int keepYPlacementCursor;

   public Anticheat() {
      super("AntiCheat", category.other);
      this.liteModule = true;
      this.closetModule = true;
      this.registerSetting(new DescriptionSetting("Detects other cheaters."));
      this.registerSetting(flagInterval = new SliderSetting("Flag interval", " second", 5.0, 0.0, 30.0, 1.0));
      this.registerSetting(addCheatersAsEnemy = new ButtonSetting("Add cheaters as enemy", false));
      this.registerSetting(autoReport = new ButtonSetting("Auto report", false));
      this.registerSetting(disableOutsideMinigames = new ButtonSetting("Disable outside minigames", false));
      this.registerSetting(hideChatAlerts = new ButtonSetting("Hide chat alerts", false));
      this.registerSetting(ignoreTeammates = new ButtonSetting("Ignore teammates", false));
      this.registerSetting(sendPartyChat = new ButtonSetting("Send party chat", false));
      this.registerSetting(shouldPing = new ButtonSetting("Should ping", false));
      this.registerSetting(new DescriptionSetting("Detected cheats"));
      boolean experimental = false;

      for (Anticheat.Check check : Anticheat.Check.values()) {
         if (check != Anticheat.Check.BedNuker) {
            if (check.experimental && !experimental) {
               this.registerSetting(new DescriptionSetting("Experimental"));
               experimental = true;
            }

            String legacyName = check == Anticheat.Check.AutoBlock
               ? "Autoblock"
               : (check == Anticheat.Check.LegitScaffold ? "Legit scaffold" : check.displayName);
            this.registerSetting(check.button = new ButtonSetting(check.displayName, !check.experimental && check != Anticheat.Check.KeepYScaffold, legacyName));
         }
      }
   }

   private static Minecraft mc() {
      return Minecraft.getMinecraft();
   }

   private static void check(EntityPlayer p, Anticheat.Tracker t) {
      Minecraft mc = mc();
      int n = p.ticksExisted;
      boolean adventure = !mc.thePlayer.capabilities.allowEdit;
      if (Anticheat.Check.AimAssist.enabled() && p.rotationPitch > -80.0F && p.rotationPitch < 80.0F && t.yawTicks >= 25 && n - t.lastPitchTick >= 25) {
         flag(p, Anticheat.Check.AimAssist, "&b" + t.yawTicks + " " + (n - t.lastPitchTick));
      } else {
         ItemStack held;
         if (!Anticheat.Check.AutoClicker.enabled()
            || adventure
            || t.quickSwings < 10
            || !(mc.thePlayer.getDistanceSqToEntity(p) < 700.0)
            || (held = p.getHeldItem()) != null && held.getItem() == Items.fishing_rod) {
            if (Anticheat.Check.AutoBlock.enabled() && t.swingBlockTicks >= 15) {
               flag(p, Anticheat.Check.AutoBlock, "&b" + t.swingBlockTicks);
            } else if (Anticheat.Check.Blink.enabled()
               && !adventure
               && t.lastSprintTicks >= 2
               && t.lastRestTicks >= 6
               && t.maxHorizontal > 0.5
               && t.maxHorizontal < 3.0
               && System.currentTimeMillis() - lastClientBoundPacket < 100L) {
               flag(p, Anticheat.Check.Blink, "&b" + t.lastSprintTicks + " " + t.lastRestTicks + " " + t.maxHorizontal);
            } else if (Anticheat.Check.LegitScaffold.enabled() && t.perfectSneaks >= 3) {
               flag(p, Anticheat.Check.LegitScaffold, "&b" + t.perfectSneaks);
            } else {
               if (Anticheat.Check.NoFall.enabled()) {
                  if (t.stillTicks == 10 && t.belowBlock == Blocks.air) {
                     t.fallStart = new Vec3(p.posX, p.posY, p.posZ);
                  }

                  if (t.fallStart != null) {
                     if (p.hurtTime != 0) {
                        t.fallStart = null;
                     } else if (t.lastFallingTicks > 0
                        && t.lastFallingTicks < 6
                        && t.belowBlock != Blocks.air
                        && !AnticheatContext.isItem(p.getHeldItem(), Item.getItemFromBlock(Blocks.ladder))) {
                        double dx = p.posX - t.fallStart.xCoord;
                        double dz = p.posZ - t.fallStart.zCoord;
                        double h = dx * dx + dz * dz;
                        double dy = p.posY - t.fallStart.yCoord;
                        t.fallStart = null;
                        if (h < 144.0
                           && dy <= -5.0
                           && AnticheatContext.detect() != State.LOBBY
                           && AnticheatContext.detect() != State.PIT
                           && AnticheatContext.detect() != State.REPLAY
                           && !AnticheatContext.skywars()
                           && AnticheatContext.buildBattle() == 0) {
                           flag(p, Anticheat.Check.NoFall, "&b" + dy + "m");
                           return;
                        }
                     }
                  }
               }

               if (Anticheat.Check.NoSlow.enabled() && t.useSprintTicks >= 11 && t.maxHorizontal >= 0.08 && n - t.lastStopUsingTick >= 35) {
                  flag(p, Anticheat.Check.NoSlow, "&b" + t.useSprintTicks + " " + (n - t.lastStopUsingTick));
               } else {
                  if (Anticheat.Check.Scaffold.enabled()
                     && t.scaffoldTicks > 0
                     && n - t.lastSneakTick >= 25
                     && (n - t.lastDeltaYTick >= 20 || t.scaffoldTicks > 25)
                     && AnticheatContext.buildBattle() == 0) {
                     boolean air = true;
                     BlockPos pos = p.getPosition().down(2);

                     for (int i = 0; i < 4; i++) {
                        if (!(BlockUtils.getBlock(pos) instanceof BlockAir)) {
                           air = false;
                           break;
                        }

                        pos = pos.down();
                     }

                     if (air) {
                        flag(p, Anticheat.Check.Scaffold, "&b" + t.scaffoldTicks + " " + (n - t.lastSneakTick));
                        return;
                     }
                  }

                  if (Anticheat.Check.Protocol.enabled() && Math.abs(p.rotationPitch) >= 92.0F) {
                     flag(p, Anticheat.Check.Protocol, "&bp:" + p.rotationPitch);
                  }
               }
            }
         } else {
            flag(p, Anticheat.Check.AutoClicker, "&b" + t.quickSwings);
         }
      }
   }

   @SubscribeEvent
   public void onPreMotion(PreMotionEvent e) {
      Minecraft mc = mc();
      if (active()) {
         if (partyMessage != null) {
            mc.thePlayer.sendChatMessage("/pc " + partyMessage);
            partyMessage = null;
         } else if (reportName != null) {
            mc.thePlayer.sendChatMessage("/report " + reportName + " cheating");
            reportName = null;
         }

         boolean keepY = Anticheat.Check.KeepYScaffold.enabled() && AnticheatContext.buildBattle() == 0;
         int tick = mc.thePlayer.ticksExisted;
         if (!keepY) {
            clearKeepYPlacements();
         }

         for (EntityPlayer p : mc.theWorld.playerEntities) {
            if (!ignored(p)) {
               Anticheat.Tracker t = trackers.get(p.getUniqueID());
               if (t == null) {
                  t = new Anticheat.Tracker();
               }

               t.update(p);
               updateKeepY(p, t, tick, keepY);
               check(p, t);
               t.endTick(p);
               trackers.put(p.getUniqueID(), t);
            }
         }

         if (keepY) {
            finishKeepY(tick);
         }
      }
   }

   private static void updateKeepY(EntityPlayer player, Anticheat.Tracker tracker, int tick, boolean enabled) {
      if (!enabled) {
         tracker.keepY = null;
      } else {
         if (tracker.keepY == null) {
            tracker.keepY = new KeepYScaffoldCheck();
         }

         if (player.hurtTime > 0) {
            tracker.keepYHurtUntil = tick + 10;
         }

         ItemStack held = player.getHeldItem();
         int block = held != null && held.getItem() instanceof ItemBlock ? Block.getIdFromBlock(((ItemBlock)held.getItem()).getBlock()) : 0;
         boolean eligible = block > 0
            && tick >= tracker.keepYHurtUntil
            && !player.capabilities.isFlying
            && !player.isRiding()
            && !player.isInWater()
            && !player.isInLava()
            && !player.isOnLadder()
            && !player.isSpectator();
         tracker.keepY
            .sample(
               tick,
               player.posX,
               player.posY,
               player.posZ,
               player.rotationYaw,
               player.rotationPitch,
               player.onGround,
               hasKeepYSupport(player, tracker.belowBlock),
               player.isSwingInProgress,
               block,
               eligible
            );
      }
   }

   private static boolean solid(Block block) {
      return block != null && block != Blocks.air && block.getMaterial().isSolid() && block.isFullCube();
   }

   private static boolean hasKeepYSupport(EntityPlayer player, Block center) {
      if (solid(center)) {
         return true;
      }

      if (Math.abs(player.posY - Math.rint(player.posY)) > 0.2) {
         return false;
      }

      int y = MathHelper.floor_double(player.posY - 1.0);

      for (int x = -1; x <= 1; x += 2) {
         for (int z = -1; z <= 1; z += 2) {
            below.set(MathHelper.floor_double(player.posX + x * 0.29), y, MathHelper.floor_double(player.posZ + z * 0.29));
            if (solid(BlockUtils.getBlock(below))) {
               return true;
            }
         }
      }

      return false;
   }

   private static void finishKeepY(int tick) {
      for (Anticheat.Placement placement : keepYPlacements) {
         if (placement != null && placement.pos != null) {
            if (tick - placement.tick <= 6 && tick >= placement.tick) {
               KeepYScaffoldCheck owner = null;
               boolean ambiguous = false;

               for (EntityPlayer player : mc().theWorld.playerEntities) {
                  if (!ignored(player)) {
                     Anticheat.Tracker tracker = trackers.get(player.getUniqueID());
                     if (tracker != null
                        && tracker.keepY != null
                        && tracker.keepY.canPlace(placement.tick, placement.pos.getX(), placement.pos.getY(), placement.pos.getZ(), placement.block)) {
                        if (owner != null) {
                           ambiguous = true;
                           break;
                        }

                        owner = tracker.keepY;
                     }
                  }
               }

               if (ambiguous) {
                  placement.pos = null;
               } else if (owner != null) {
                  owner.placed(placement.tick, placement.pos.getX(), placement.pos.getY(), placement.pos.getZ(), placement.block);
                  placement.pos = null;
               }
            } else {
               placement.pos = null;
            }
         }
      }

      for (EntityPlayer player : mc().theWorld.playerEntities) {
         if (!ignored(player)) {
            Anticheat.Tracker tracker = trackers.get(player.getUniqueID());
            if (tracker != null && tracker.keepY != null) {
               tracker.keepY.finishTick(tick);
               if (tracker.keepY.consumeViolation()) {
                  flag(player, Anticheat.Check.KeepYScaffold, "&b" + tracker.keepY.consecutiveCycles() + " jumps");
               }
            }
         }
      }
   }

   private static void queueKeepY(BlockPos pos, Block block) {
      if (solid(block) && BlockUtils.getBlock(pos).isReplaceable(mc().theWorld, pos)) {
         boolean nearby = false;

         for (EntityPlayer player : mc().theWorld.playerEntities) {
            if (!ignored(player) && player.getDistanceSq(pos) <= 49.0) {
               nearby = true;
               break;
            }
         }

         if (nearby) {
            for (Anticheat.Placement pending : keepYPlacements) {
               if (pending != null && pos.equals(pending.pos)) {
                  return;
               }
            }

            int index = keepYPlacementCursor;
            keepYPlacementCursor = (index + 1) % keepYPlacements.length;
            Anticheat.Placement placement = keepYPlacements[index];
            if (placement == null) {
               keepYPlacements[index] = placement = new Anticheat.Placement();
            }

            placement.pos = pos;
            placement.block = Block.getIdFromBlock(block);
            placement.tick = mc().thePlayer.ticksExisted;
         }
      }
   }

   private static void clearKeepYPlacements() {
      for (Anticheat.Placement placement : keepYPlacements) {
         if (placement != null) {
            placement.pos = null;
         }
      }

      keepYPlacementCursor = 0;
   }

   @Override
   public void guiButtonToggled(ButtonSetting button) {
      if (button == Anticheat.Check.KeepYScaffold.button) {
         for (Anticheat.Tracker tracker : trackers.values()) {
            tracker.keepY = null;
         }

         clearKeepYPlacements();
      }
   }

   @Override
   public void onDisable() {
      trackers.clear();
      lastFlags.clear();
      breakingPlayers.clear();
      breakingBlocks.clear();
      reported.clear();
      partyMessage = null;
      reportName = null;
      lastPing = 0L;
      lastClientBoundPacket = 0L;
      clearKeepYPlacements();
   }

   private static boolean ignored(EntityPlayer p) {
      return p == null || p == mc().thePlayer || p.deathTime != 0 || AntiBot.isBot(p);
   }

   @SubscribeEvent
   public void onJoin(EntityJoinWorldEvent e) {
      if (e.entity == mc().thePlayer) {
         this.onDisable();
      }
   }

   private static boolean active() {
      return Utils.nullCheck()
         && !mc().isSingleplayer()
         && (!disableOutsideMinigames.isToggled() || AnticheatContext.onHypixel() && AnticheatContext.detect() != State.LOBBY);
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onReceivePacket(ReceivePacketEvent event) {
      lastClientBoundPacket = System.currentTimeMillis();
      Packet<?> packet = event.getPacket();
      if (packet instanceof S25PacketBlockBreakAnim || packet instanceof S23PacketBlockChange || packet instanceof S22PacketMultiBlockChange) {
         WorldClient world = mc.theWorld;
         if (world != null) {
            if (mc.isCallingFromMinecraftThread()) {
               processPacket(packet);
            } else {
               mc.addScheduledTask(() -> {
                  if (this.isEnabled() && mc.theWorld == world) {
                     processPacket(packet);
                  }
               });
            }
         }
      }
   }

   private static boolean processPacket(Packet<?> packet) {
      Minecraft mc = mc();
      if (!active()) {
         return true;
      }

      if (Anticheat.Check.KeepYScaffold.enabled()) {
         if (packet instanceof S23PacketBlockChange change) {
            queueKeepY(change.getBlockPosition(), change.getBlockState().getBlock());
         } else if (packet instanceof S22PacketMultiBlockChange) {
            for (BlockUpdateData change : ((S22PacketMultiBlockChange)packet).getChangedBlocks()) {
               queueKeepY(change.getPos(), change.getBlockState().getBlock());
            }
         }
      }

      Entity entity;
      if (packet instanceof S25PacketBlockBreakAnim
         && (Anticheat.Check.AutoClicker.enabled() || Anticheat.Check.FastMine.enabled())
         && (entity = mc.theWorld.getEntityByID(((S25PacketBlockBreakAnim)packet).getBreakerId())) instanceof EntityPlayer) {
         Anticheat.Tracker t = trackers.get(entity.getUniqueID());
         if (t != null) {
            t.onBreakAnim((EntityPlayer)entity, (S25PacketBlockBreakAnim)packet);
         }
      }

      if (packet instanceof S23PacketBlockChange p) {
         if (p.getBlockState().getBlock() instanceof BlockAir) {
            BlockPos pos = p.getBlockPosition();
            Block block = BlockUtils.getBlock(pos);
            if (block == Blocks.air || block == Blocks.bed || block == Blocks.ladder || block instanceof BlockBush || block instanceof BlockLeaves) {
               return true;
            }

            EntityPlayer breaker = null;
            S25PacketBlockBreakAnim anim = breakingBlocks.get(pos);
            if (anim != null) {
               Entity e = mc.theWorld.getEntityByID(anim.getBreakerId());
               if (e instanceof EntityPlayer) {
                  breaker = (EntityPlayer)e;
                  if (anim.getProgress() > 4 && anim.getProgress() < 10) {
                     flag(breaker, Anticheat.Check.FastMine, "&b" + anim.getProgress());
                  }
               }

               breakingBlocks.remove(anim);
            }

            if (Anticheat.Check.Nuker.enabled()) {
               if (AnticheatContext.exposed(pos)) {
                  return true;
               }

               double d = -1.0;
               if (breaker == null && (ModuleManager.bedAura == null || !ModuleManager.bedAura.isEnabled() || !(mc.thePlayer.getDistanceSq(pos) <= 36.0))) {
                  for (EntityPlayer other : mc.theWorld.playerEntities) {
                     if (!ignored(other)) {
                        double d2 = other.getDistanceSq(pos);
                        if (d == -1.0 || d2 < d) {
                           d = d2;
                           breaker = other;
                        }
                     }
                  }
               }

               if (breaker != null) {
                  flag(
                     breaker,
                     Anticheat.Check.Nuker,
                     "&b" + NativeHooks.registryName(block) + " " + pos.getX() + "," + pos.getY() + "," + pos.getZ() + "," + Utils.round(d, 3)
                  );
               }
            }
         }
      } else if (packet instanceof S22PacketMultiBlockChange && Anticheat.Check.Nuker.enabled()) {
         S22PacketMultiBlockChange p = (S22PacketMultiBlockChange)packet;
         if (p.getChangedBlocks().length != 2) {
            return true;
         }

         if (!(p.getChangedBlocks()[0].getBlockState().getBlock() instanceof BlockAir)) {
            return true;
         }

         BlockPos a = p.getChangedBlocks()[0].getPos();
         BlockPos b = p.getChangedBlocks()[1].getPos();
         if (AnticheatContext.exposed(a) || AnticheatContext.exposed(b)) {
            return true;
         }

         EntityPlayer breaker = null;

         for (EntityPlayer other : mc.theWorld.playerEntities) {
            if (other == mc.thePlayer
               && ModuleManager.bedAura != null
               && ModuleManager.bedAura.isEnabled()
               && (other.getDistanceSq(a) <= 36.0 || other.getDistanceSq(b) <= 36.0)) {
               break;
            }

            if (!ignored(other) && (!(other.getDistanceSq(a) > 36.0) || !(other.getDistanceSq(b) > 36.0))) {
               breaker = other;
               break;
            }
         }

         if (breaker != null) {
            flag(breaker, Anticheat.Check.BedNuker, "");
         }
      }

      return true;
   }

   private static void flag(EntityPlayer p, Anticheat.Check check, String info) {
      Minecraft mc = mc();
      if (!Utils.isFriended(p) && (!ignoreTeammates.isToggled() || !AnticheatContext.sameTeam(p))) {
         if (addCheatersAsEnemy.isToggled()) {
            Utils.addEnemy(p.getName());
         }

         long now = System.currentTimeMillis();
         if (flagInterval.getInput() > 0.0) {
            HashMap<Anticheat.Check, Long> flags = lastFlags.get(p.getUniqueID());
            if (flags == null) {
               flags = new HashMap<>();
            } else {
               Long last = flags.get(check);
               if (last != null && Math.abs(now - last) <= flagInterval.getInput() * 1000.0) {
                  return;
               }
            }

            flags.put(check, now);
            lastFlags.put(p.getUniqueID(), flags);
         }

         boolean hypixel = AnticheatContext.onHypixel();
         String name = p.getName();
         if (hypixel) {
            if (name.endsWith("§r")) {
               name = Utils.stripColor(p.getDisplayName().getUnformattedText()).trim();
            }

            if (autoReport.isToggled() && !reported.contains(name) && !AnticheatContext.screenOpen()) {
               reportName = name;
               reported.add(reportName);
            }
         }

         double d = mc.thePlayer.getDistanceToEntity(p);
         String s = p.getDisplayName().getUnformattedText() + " &7detected for &d" + check.displayName + " " + AnticheatContext.distance(d);
         ChatComponentText text = new ChatComponentText(Utils.formatColor("&7[&dR&7]&r " + s));
         if (hypixel && sendPartyChat.isToggled()) {
            partyMessage = Utils.stripColor(text.getUnformattedText());
         }

         if (!hideChatAlerts.isToggled()) {
            if (hypixel) {
               ChatStyle style = new ChatStyle();
               style.setChatHoverEvent(new HoverEvent(Action.SHOW_TEXT, new ChatComponentText(Utils.formatColor("&7/report &c" + name + " &7cheating"))));
               style.setChatClickEvent(new ClickEvent(net.minecraft.event.ClickEvent.Action.RUN_COMMAND, "/report " + name + " cheating"));
               text.appendSibling(new ChatComponentText(Utils.formatColor(" &7[&cWDR&7]")).setChatStyle(style));
            }

            ChatMessageRuntime.message(mc.thePlayer, text);
         }

         if (shouldPing.isToggled() && now - lastPing > 1500L) {
            mc.thePlayer.playSound("note.pling", 1.0F, 1.0F);
            lastPing = now;
         }

         postAntiCheatFlagEvent(check.displayName, p);
      }
   }

   public static void postAntiCheatFlagEvent(String flag, Entity entity) {
      NativeEvents.EVENT_BUS.post(new AntiCheatFlagEvent(flag, entity));
   }

   public enum Check {
      AutoBlock("AutoBlock", false),
      LegitScaffold("Legit Scaffold", false),
      NoSlow("NoSlow", false),
      Nuker("Nuker", false),
      BedNuker("Bed Nuker", false),
      Scaffold("Scaffold", false),
      KeepYScaffold("Keep-Y Scaffold", false),
      AimAssist("AimAssist", true),
      AutoClicker("AutoClicker", true),
      Blink("Blink", true),
      FastMine("FastMine", true),
      NoFall("NoFall", true),
      Protocol("Protocol", true);

      public final String displayName;
      public final boolean experimental;
      ButtonSetting button;

      Check(String displayName, boolean experimental) {
         this.displayName = displayName;
         this.experimental = experimental;
      }

      public boolean enabled() {
         return this.button != null && this.button.isToggled();
      }
   }

   private static final class Placement {
      BlockPos pos;
      int block;
      int tick;

      Placement() {
      }
   }

   static class Tracker {
      KeepYScaffoldCheck keepY;
      int keepYHurtUntil;
      Block belowBlock;
      int quickSwings;
      int lastPitchTick;
      int lastSwing;
      int lastMoveTick;
      int yawTicks;
      int restTicks;
      int sprintTicks;
      int lastRestTicks;
      int lastSprintTicks;
      int lastStopUsingTick;
      int lastFallingTicks;
      int lastDeltaYTick;
      int stillTicks;
      int lastBreakAnim = -1;
      int lastSneakTick;
      int swingBlockTicks;
      int useSprintTicks;
      int lastHorizontalMoveTick;
      int perfectSneaks;
      int fallingTicks;
      int scaffoldTicks;
      int horizontalTicks;
      boolean wasUsing;
      boolean wasSneaking;
      double maxHorizontal;
      final double[] motionX = new double[1];
      final double[] motionY = new double[1];
      final double[] motionZ = new double[1];
      Vec3 fallStart;

      void update(EntityPlayer p) {
         int n = p.ticksExisted;
         this.updateMotion(p);
         Anticheat.below.set(MathHelper.floor_double(p.posX), MathHelper.floor_double(p.posY - 1.0), MathHelper.floor_double(p.posZ));
         this.belowBlock = BlockUtils.getBlock(Anticheat.below);
         this.maxHorizontal = Math.max(Math.abs(this.motionX[0]), Math.abs(this.motionZ[0]));
         if (this.maxHorizontal == 0.0 && this.motionY[0] == 0.0) {
            this.restTicks++;
         } else {
            this.restTicks = 0;
            this.lastMoveTick = n;
         }

         if (this.maxHorizontal >= 0.07) {
            this.horizontalTicks++;
            this.lastHorizontalMoveTick = n;
         } else {
            this.horizontalTicks = 0;
         }

         if (Math.abs(this.motionY[0]) >= 0.1) {
            this.lastDeltaYTick = n;
         }

         this.fallingTicks = this.motionY[0] < 0.0 && this.belowBlock == Blocks.air ? ++this.fallingTicks : 0;
         if (p.isSneaking()) {
            this.lastSneakTick = n;
         }

         if (p.rotationPitch != p.prevRotationPitch) {
            this.lastPitchTick = n;
         }

         if (!p.isUsingItem() && this.wasUsing) {
            this.lastStopUsingTick = n;
         }

         this.yawTicks = Math.abs(p.rotationYaw - p.prevRotationYaw) >= 1.0F ? ++this.yawTicks : 0;
         this.swingBlockTicks = p.isSwingInProgress && p.isBlocking() ? ++this.swingBlockTicks : 0;
         this.sprintTicks = p.isSprinting() ? ++this.sprintTicks : 0;
         this.useSprintTicks = p.isSprinting() && p.isUsingItem() && !p.isRiding() && !p.isInWater() ? ++this.useSprintTicks : 0;
         if (p.isSwingInProgress && p.rotationPitch >= 65.0F && AnticheatContext.isBlock(p.getHeldItem())) {
            this.scaffoldTicks = this.horizontalTicks >= 15 ? ++this.scaffoldTicks : 0;
            if (p.swingProgressInt == 1) {
               this.perfectSneaks = !this.wasSneaking && p.isSneaking() ? ++this.perfectSneaks : 0;
            }
         } else {
            this.perfectSneaks = 0;
            this.scaffoldTicks = 0;
         }

         if (p.isSwingInProgress && (this.lastBreakAnim == -1 || this.lastBreakAnim == 255)) {
            if (p.swingProgressInt == 0) {
               this.quickSwings = this.lastSwing == 3 ? ++this.quickSwings : 0;
            }
         } else {
            this.quickSwings = 0;
         }

         this.stillTicks = !p.isSneaking()
               && !p.isSwingInProgress
               && this.maxHorizontal == 0.0
               && this.motionY[0] == 0.0
               && p.rotationYaw == p.prevRotationYaw
               && p.rotationPitch == p.prevRotationPitch
            ? ++this.stillTicks
            : 0;
      }

      void endTick(EntityPlayer p) {
         this.lastRestTicks = this.restTicks;
         this.lastSprintTicks = this.sprintTicks;
         this.lastFallingTicks = this.fallingTicks;
         this.wasSneaking = p.isSneaking();
         this.lastSwing = p.swingProgressInt;
         this.wasUsing = p.isUsingItem();
      }

      void onBreakAnim(EntityPlayer p, S25PacketBlockBreakAnim anim) {
         this.lastBreakAnim = anim.getProgress();
         if (Anticheat.Check.FastMine.enabled()) {
            S25PacketBlockBreakAnim previous = Anticheat.breakingPlayers.get(p.getUniqueID());
            if (previous != null && anim.getProgress() == 255) {
               Anticheat.breakingBlocks.put(anim.getPosition(), previous);
            }

            Anticheat.breakingPlayers.put(p.getUniqueID(), anim);
         }
      }

      void updateMotion(EntityPlayer p) {
         this.motionX[0] = p.posX - p.lastTickPosX;
         this.motionY[0] = p.posY - p.lastTickPosY;
         this.motionZ[0] = p.posZ - p.lastTickPosZ;
      }
   }
}
