package keystrokesmod.module.impl.other;

import io.github.raveninjection.client.platform.ReflectionAccess;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import keystrokesmod.clickgui.ClickGui;
import keystrokesmod.module.impl.client.Settings;
import keystrokesmod.utility.BlockUtils;
import keystrokesmod.utility.IMinecraftInstance;
import keystrokesmod.utility.Utils;
import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.BlockWall;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiPlayerTabOverlay;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.BlockPos;
import net.minecraft.util.IChatComponent;

final class AnticheatContext implements IMinecraftInstance {
   private static final String HOST = "hypixel.net";
   private static final String LOBBY_MARK = "  §8L";
   private static final char BED_MARK = '✓';

   private AnticheatContext() {
   }

   public static boolean onHypixel() {
      return isHypixelServer();
   }

   public static boolean sameTeam(EntityPlayer player) {
      if (onHypixel() && detect() != AnticheatContext.State.PIT) {
         ScorePlayerTeam team = (ScorePlayerTeam)player.getTeam();
         NetworkPlayerInfo info = mc.getNetHandler() == null ? null : mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
         ScorePlayerTeam own = info == null ? (ScorePlayerTeam)mc.thePlayer.getTeam() : info.getPlayerTeam();
         return team != null && own != null && team.getColorPrefix().equals(own.getColorPrefix());
      } else {
         return false;
      }
   }

   public static boolean skywars() {
      AnticheatContext.State state = detect();
      return state == AnticheatContext.State.SKYWARS_QUEUE
         || state == AnticheatContext.State.SKYWARS_GAME_SOLO
         || state == AnticheatContext.State.SKYWARS_GAME_TEAM;
   }

   public static int buildBattle() {
      List<String> list;
      if (onHypixel() && (list = sidebar()) != null && list.size() > 6 && Utils.stripColor(list.get(0)).contains("BUILD BATTLE")) {
         boolean startsIn = false;
         boolean timeLeft = false;
         boolean theme = false;
         boolean judging = false;

         for (String s : list) {
            if (s.contains("Mode:") && s.contains("Speed Bu")) {
               return 1;
            }

            if (s.contains("Starts In:")) {
               startsIn = true;
            } else if (s.contains("Time Left:")) {
               timeLeft = true;
            } else if (s.contains("Judging:")) {
               judging = true;
            } else if (s.contains("Theme:")) {
               theme = true;
            } else if (s.contains("Perfect Builds:")) {
               if (!theme) {
                  return 2;
               }

               if (startsIn) {
                  boolean items = false;

                  for (int i = 0; i < 9; i++) {
                     if (Minecraft.getMinecraft().thePlayer.inventory.getStackInSlot(i) != null) {
                        items = true;
                        break;
                     }
                  }

                  return items ? 4 : 3;
               }

               if (timeLeft) {
                  return 4;
               }

               if (judging) {
                  return 5;
               }
            }
         }
      }

      return 0;
   }

   public static String tabHeader() {
      try {
         Object o = ReflectionAccess.getPrivateValue(GuiPlayerTabOverlay.class, mc.ingameGUI.getTabList(), "header", "field_175256_i");
         if (o != null) {
            return ((IChatComponent)o).getUnformattedText();
         }
      } catch (Exception exception) {
      }

      return "";
   }

   public static boolean isHypixelServer() {
      if (!mc.isSingleplayer() && mc.getCurrentServerData() != null) {
         return mc.getCurrentServerData().serverIP.toLowerCase(Locale.ROOT).endsWith("hypixel.net")
            ? true
            : tabHeader().toLowerCase(Locale.ROOT).contains("hypixel.net");
      } else {
         return false;
      }
   }

   public static List<String> sidebar() {
      if (mc.theWorld == null) {
         return null;
      }

      Scoreboard sb = mc.theWorld.getScoreboard();
      if (sb == null) {
         return null;
      }

      ScoreObjective obj = sb.getObjectiveInDisplaySlot(1);
      if (obj == null) {
         return null;
      }

      ArrayList<Score> scores = new ArrayList<>(sb.getSortedScores(obj));
      ArrayList<String> out = new ArrayList<>(10);
      out.add(obj.getDisplayName());
      int n = 0;

      for (int i = scores.size() - 1; i >= 0 && n < 15; i--) {
         Score s = scores.get(i);
         String name;
         if (s != null && (name = s.getPlayerName()) != null && !name.startsWith("#")) {
            ScorePlayerTeam team = sb.getPlayersTeam(name);
            out.add(ScorePlayerTeam.formatPlayerName(team, name));
            n++;
         }
      }

      return out;
   }

   public static AnticheatContext.State detect() {
      if (!isHypixelServer()) {
         return AnticheatContext.State.NOT_HYPIXEL;
      }

      List<String> lines = sidebar();
      if (lines == null) {
         return mc.theWorld.provider.getDimensionId() == 1 ? AnticheatContext.State.LIMBO : AnticheatContext.State.UNKNOWN;
      }

      boolean bedwars = false;
      boolean skywars = false;
      boolean skyPlayers = false;
      boolean duels = false;
      boolean murder = false;

      for (int i = 0; i < lines.size(); i++) {
         String line = lines.get(i);
         if (i == 0) {
            String t = Utils.stripColor(line);
            if (t.equals("REPLAY")) {
               return AnticheatContext.State.REPLAY;
            }

            if (t.equals("BED WARS PRACTICE")) {
               return AnticheatContext.State.BRIDGE_PRACTICE;
            }

            if (t.equals("THE HYPIXEL PIT")) {
               return AnticheatContext.State.PIT;
            }

            if (t.equals("BED WARS")) {
               bedwars = true;
            } else if (t.equals("SKYWARS")) {
               skywars = true;
            } else if (t.equals("DUELS")) {
               duels = true;
            } else if (t.equals("MURDER MYSTERY")) {
               murder = true;
            }
         } else {
            if (i == 1 && line.contains("  §8L")) {
               return AnticheatContext.State.LOBBY;
            }

            if (bedwars) {
               if (i >= 5) {
                  if (i == 8 && line.startsWith("Mode")) {
                     return AnticheatContext.State.BEDWARS_PREGAME;
                  }

                  if (line.endsWith(" YOU")) {
                     return line.indexOf(10003) != -1 ? AnticheatContext.State.BEDWARS_GAME_BED : AnticheatContext.State.BEDWARS_GAME_NO_BED;
                  }
               }
            } else if (skywars) {
               if (i == 3) {
                  if (line.startsWith("Player")) {
                     return AnticheatContext.State.SKYWARS_QUEUE;
                  }
               } else if (i == 6) {
                  if (line.startsWith("Player")) {
                     skyPlayers = true;
                  }
               } else if (i == 7 && skyPlayers) {
                  return !line.startsWith("Team") ? AnticheatContext.State.SKYWARS_GAME_SOLO : AnticheatContext.State.SKYWARS_GAME_TEAM;
               }
            } else if (murder) {
               if (i == 3 && line.startsWith("Role")) {
                  return AnticheatContext.State.MURDER_MYSTERY_GAME;
               }
            } else if (duels) {
               if (i == 3) {
                  if (line.startsWith("Time")) {
                     return AnticheatContext.State.DUELS_GAME;
                  }
               } else if (i == 6) {
                  if (line.startsWith("Waiting.")) {
                     return AnticheatContext.State.DUELS_QUEUE;
                  }

                  if (line.startsWith("Starting ")) {
                     return AnticheatContext.State.DUELS_QUEUE;
                  }
               }
            }
         }
      }

      return AnticheatContext.State.UNKNOWN;
   }

   public static boolean screenOpen() {
      return mc.currentScreen != null
         && !(mc.currentScreen instanceof ClickGui)
         && (Settings.setChatAsInventory.isToggled() || !(mc.currentScreen instanceof GuiChat));
   }

   public static String distance(double distance) {
      char color = (char)(distance <= 10.0 ? 99 : (distance <= 25.0 ? 54 : (distance <= 50.0 ? 101 : (distance <= 100.0 ? 97 : 50))));
      String text = "&" + color + (int)distance + "m";
      return Settings.addBracketsToDistance.isToggled() ? "&7(" + text + "&7)" : text;
   }

   public static boolean isBlock(ItemStack stack) {
      return stack != null && stack.getItem() instanceof ItemBlock;
   }

   public static boolean isItem(ItemStack stack, Item item) {
      return stack != null && stack.getItem() == item;
   }

   public static BlockPos offset(int n, BlockPos pos) {
      if (n == 0) {
         return pos.up();
      } else if (n == 1) {
         return pos.down();
      } else if (n == 2) {
         return pos.north();
      } else if (n == 3) {
         return pos.south();
      } else {
         return n == 4 ? pos.east() : pos.west();
      }
   }

   public static boolean exposed(BlockPos pos) {
      boolean bed = pos != null && BlockUtils.getBlock(pos) == Blocks.bed;
      int i = 0;

      while (i < 6) {
         Block b = BlockUtils.getBlock(offset(i, pos));
         if (b != Blocks.air
            && !(b instanceof BlockLiquid)
            && b != Blocks.fire
            && b != Blocks.ladder
            && b != Blocks.iron_bars
            && b != Blocks.ender_chest
            && b != Blocks.enchanting_table
            && b != Blocks.skull
            && b != Blocks.anvil
            && b != Blocks.tripwire
            && b != Blocks.vine
            && b != Blocks.flower_pot
            && !(b instanceof BlockChest)
            && !(b instanceof BlockDoor)
            && !(b instanceof BlockTrapDoor)
            && !(b instanceof BlockFence)
            && !(b instanceof BlockFenceGate)
            && !(b instanceof BlockWall)
            && !(b instanceof BlockStairs)) {
            if (i != 1 && b instanceof BlockSlab) {
               return true;
            }

            if (i < 2 || (bed || b != Blocks.bed) && b != Blocks.end_portal_frame) {
               i++;
               continue;
            }

            return true;
         }

         return true;
      }

      return false;
   }

   public enum State {
      NOT_HYPIXEL,
      UNKNOWN,
      LIMBO,
      LOBBY,
      REPLAY,
      BRIDGE_PRACTICE,
      PIT,
      MURDER_MYSTERY_GAME,
      BEDWARS_PREGAME,
      BEDWARS_GAME_BED,
      BEDWARS_GAME_NO_BED,
      SKYWARS_QUEUE,
      SKYWARS_GAME_SOLO,
      SKYWARS_GAME_TEAM,
      DUELS_QUEUE,
      DUELS_GAME;
   }
}
