package keystrokesmod.lazify.bridge;

import com.mojang.authlib.GameProfile;
import io.github.raveninjection.client.runtime.ChatMessageRuntime;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import keystrokesmod.lazify.bridge.LazifyGui.Font;
import keystrokesmod.lazify.bridge.LazifyGui.NativeScreen;
import keystrokesmod.lazify.bridge.LazifyGui.Screen;
import net.minecraft.block.Block;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings.GameType;

public final class LazifyPlatform {
   private LazifyPlatform() {
   }

   public static final class Component {
      public final IChatComponent nativeComponent;

      public Component(IChatComponent value) {
         this.nativeComponent = value;
      }

      public static LazifyPlatform.Component literal(String text) {
         return new LazifyPlatform.Component(new ChatComponentText(text == null ? "" : text));
      }

      public String getString() {
         return this.nativeComponent.getUnformattedText();
      }

      public LazifyPlatform.Style getStyle() {
         return new LazifyPlatform.Style(this.nativeComponent.getChatStyle().getColor());
      }
   }

   public static final class Connection {
      private final NetHandlerPlayClient delegate;

      Connection(NetHandlerPlayClient delegate) {
         this.delegate = delegate;
      }

      public Collection<LazifyPlatform.PlayerInfo> getOnlinePlayers() {
         List<LazifyPlatform.PlayerInfo> result = new ArrayList<>();

         for (NetworkPlayerInfo info : this.delegate.getPlayerInfoMap()) {
            result.add(new LazifyPlatform.PlayerInfo(info));
         }

         return result;
      }

      public LazifyPlatform.PlayerInfo getPlayerInfo(UUID uuid) {
         NetworkPlayerInfo info = this.delegate.getPlayerInfo(uuid);
         return info == null ? null : new LazifyPlatform.PlayerInfo(info);
      }

      public void sendCommand(String command) {
         if (LazifyPlatform.Minecraft.nativeGame().thePlayer != null) {
            LazifyPlatform.Minecraft.nativeGame().thePlayer.sendChatMessage("/" + command);
         }
      }
   }

   public enum DisplaySlot {
      SIDEBAR;
   }

   public static final class Formatting {
      private final EnumChatFormatting value;

      Formatting(EnumChatFormatting value) {
         this.value = value;
      }

      public String getSerializedName() {
         return this.value.name().toLowerCase(Locale.ROOT);
      }
   }

   public static final class Gui {
      public Screen screen() {
         GuiScreen screen = LazifyPlatform.Minecraft.nativeGame().currentScreen;
         return screen == null ? null : (screen instanceof Screen ? (Screen)screen : new NativeScreen(screen));
      }
   }

   public static final class Identifier {
      public final ResourceLocation nativeLocation;

      public Identifier(ResourceLocation location) {
         this.nativeLocation = location;
      }
   }

   public enum Item {
      OAK_PLANKS,
      SPRUCE_PLANKS,
      BIRCH_PLANKS,
      JUNGLE_PLANKS,
      ACACIA_PLANKS,
      DARK_OAK_PLANKS,
      OAK_LOG,
      SPRUCE_LOG,
      BIRCH_LOG,
      JUNGLE_LOG,
      ACACIA_LOG,
      DARK_OAK_LOG,
      OTHER;
   }

   public static final class ItemStack {
      private final net.minecraft.item.ItemStack delegate;

      ItemStack(net.minecraft.item.ItemStack delegate) {
         this.delegate = delegate;
      }

      public boolean isEmpty() {
         return this.delegate == null || this.delegate.stackSize <= 0;
      }

      public LazifyPlatform.Item getItem() {
         if (this.isEmpty()) {
            return LazifyPlatform.Item.OTHER;
         } else {
            Block block = Block.getBlockFromItem(this.delegate.getItem());
            int meta = this.delegate.getMetadata();
            if (block == Blocks.planks && meta >= 0 && meta < 6) {
               return LazifyPlatform.Item.values()[meta];
            } else if (block == Blocks.log) {
               return LazifyPlatform.Item.values()[6 + (meta & 3)];
            } else {
               return block == Blocks.log2 ? LazifyPlatform.Item.values()[10 + (meta & 1)] : LazifyPlatform.Item.OTHER;
            }
         }
      }
   }

   public static final class Items {
      public static final LazifyPlatform.Item OAK_PLANKS = LazifyPlatform.Item.OAK_PLANKS;
      public static final LazifyPlatform.Item SPRUCE_PLANKS = LazifyPlatform.Item.SPRUCE_PLANKS;
      public static final LazifyPlatform.Item BIRCH_PLANKS = LazifyPlatform.Item.BIRCH_PLANKS;
      public static final LazifyPlatform.Item JUNGLE_PLANKS = LazifyPlatform.Item.JUNGLE_PLANKS;
      public static final LazifyPlatform.Item ACACIA_PLANKS = LazifyPlatform.Item.ACACIA_PLANKS;
      public static final LazifyPlatform.Item DARK_OAK_PLANKS = LazifyPlatform.Item.DARK_OAK_PLANKS;
      public static final LazifyPlatform.Item OAK_LOG = LazifyPlatform.Item.OAK_LOG;
      public static final LazifyPlatform.Item SPRUCE_LOG = LazifyPlatform.Item.SPRUCE_LOG;
      public static final LazifyPlatform.Item BIRCH_LOG = LazifyPlatform.Item.BIRCH_LOG;
      public static final LazifyPlatform.Item JUNGLE_LOG = LazifyPlatform.Item.JUNGLE_LOG;
      public static final LazifyPlatform.Item ACACIA_LOG = LazifyPlatform.Item.ACACIA_LOG;
      public static final LazifyPlatform.Item DARK_OAK_LOG = LazifyPlatform.Item.DARK_OAK_LOG;
   }

   public static final class Key {
      private final boolean tab;

      Key(boolean tab) {
         this.tab = tab;
      }

      public boolean isDown() {
         GameSettings settings = LazifyPlatform.Minecraft.nativeGame().gameSettings;
         return settings != null && (this.tab ? settings.keyBindPlayerList : settings.keyBindSneak).isKeyDown();
      }
   }

   public static final class Level {
      private final World delegate;

      Level(World delegate) {
         this.delegate = delegate;
      }

      public LazifyPlatform.Scoreboard getScoreboard() {
         return new LazifyPlatform.Scoreboard(this.delegate.getScoreboard());
      }

      public List<LazifyPlatform.Player> players() {
         List<LazifyPlatform.Player> result = new ArrayList<>();

         for (EntityPlayer player : this.delegate.playerEntities) {
            result.add(new LazifyPlatform.Player(player));
         }

         return result;
      }
   }

   public static final class Minecraft {
      private static final LazifyPlatform.Minecraft INSTANCE = new LazifyPlatform.Minecraft();
      public LazifyPlatform.Player player;
      public LazifyPlatform.Level level;
      public Font font;
      public final LazifyPlatform.Gui gui = new LazifyPlatform.Gui();
      public final LazifyPlatform.Options options = new LazifyPlatform.Options();
      private LazifyPlatform.Connection connection;

      public static LazifyPlatform.Minecraft getInstance() {
         net.minecraft.client.Minecraft game = nativeGame();
         if (game != null) {
            INSTANCE.player = game.thePlayer == null ? null : new LazifyPlatform.Player(game.thePlayer);
            INSTANCE.level = game.theWorld == null ? null : new LazifyPlatform.Level(game.theWorld);
            INSTANCE.font = new Font(game.fontRendererObj);
         }

         return INSTANCE;
      }

      public static net.minecraft.client.Minecraft nativeGame() {
         return net.minecraft.client.Minecraft.getMinecraft();
      }

      public static Path configDir() {
         return nativeGame().mcDataDir.toPath().resolve("config");
      }

      public LazifyPlatform.Connection getConnection() {
         NetHandlerPlayClient current = nativeGame().getNetHandler();
         if (current == null) {
            this.connection = null;
            return null;
         }

         if (this.connection == null || this.connection.delegate != current) {
            this.connection = new LazifyPlatform.Connection(current);
         }

         return this.connection;
      }

      public void execute(Runnable runnable) {
         nativeGame().addScheduledTask(() -> {
            getInstance();
            runnable.run();
         });
      }

      public void setScreenAndShow(Screen screen) {
         nativeGame().displayGuiScreen(screen instanceof NativeScreen ? ((NativeScreen)screen).delegate : screen);
      }
   }

   public static final class Objective {
      private final ScoreObjective delegate;

      Objective(ScoreObjective delegate) {
         this.delegate = delegate;
      }

      public LazifyPlatform.Component getDisplayName() {
         return LazifyPlatform.Component.literal(this.delegate.getDisplayName());
      }
   }

   public static final class Options {
      public final LazifyPlatform.Key keyPlayerList = new LazifyPlatform.Key(true);
      public final LazifyPlatform.Key keyShift = new LazifyPlatform.Key(false);
   }

   public static final class Player {
      private final EntityPlayer delegate;
      public final LazifyPlatform.Connection connection;

      Player(EntityPlayer delegate) {
         this.delegate = delegate;
         this.connection = LazifyPlatform.Minecraft.INSTANCE.getConnection();
      }

      public UUID getUUID() {
         return this.delegate.getUniqueID();
      }

      public LazifyPlatform.Component getName() {
         return LazifyPlatform.Component.literal(this.delegate.getName());
      }

      public LazifyPlatform.Component getDisplayName() {
         return new LazifyPlatform.Component(this.delegate.getDisplayName());
      }

      public LazifyPlatform.ItemStack getMainHandItem() {
         return new LazifyPlatform.ItemStack(this.delegate.getHeldItem());
      }

      public void sendSystemMessage(LazifyPlatform.Component message) {
         ChatMessageRuntime.message(this.delegate, message.nativeComponent);
      }

      public void playSound(String sound, float volume, float pitch) {
         this.delegate.playSound(sound, volume, pitch);
      }
   }

   public static final class PlayerInfo {
      private final NetworkPlayerInfo delegate;

      public PlayerInfo(NetworkPlayerInfo delegate) {
         this.delegate = delegate;
      }

      public GameProfile getProfile() {
         return this.delegate.getGameProfile();
      }

      public LazifyPlatform.PlayerTeam getTeam() {
         return LazifyPlatform.PlayerTeam.wrap(this.delegate.getPlayerTeam());
      }

      public int getLatency() {
         return this.delegate.getResponseTime();
      }

      public GameType getGameMode() {
         return this.delegate.getGameType();
      }

      public LazifyPlatform.Component getTabListDisplayName() {
         return this.delegate.getDisplayName() == null ? null : new LazifyPlatform.Component(this.delegate.getDisplayName());
      }

      public LazifyPlatform.Skin getSkin() {
         return new LazifyPlatform.Skin(new LazifyPlatform.Identifier(this.delegate.getLocationSkin()));
      }

      public boolean showHat() {
         return true;
      }
   }

   public static final class PlayerScoreEntry {
      private final String owner;
      private final int value;

      PlayerScoreEntry(String owner, int value) {
         this.owner = owner;
         this.value = value;
      }

      public String owner() {
         return this.owner;
      }

      public int value() {
         return this.value;
      }
   }

   public static final class PlayerTeam {
      private final ScorePlayerTeam delegate;

      PlayerTeam(ScorePlayerTeam delegate) {
         this.delegate = delegate;
      }

      static LazifyPlatform.PlayerTeam wrap(ScorePlayerTeam delegate) {
         return delegate == null ? null : new LazifyPlatform.PlayerTeam(delegate);
      }

      public String getName() {
         return this.delegate.getRegisteredName();
      }

      public LazifyPlatform.Component getPlayerPrefix() {
         return LazifyPlatform.Component.literal(this.delegate.getColorPrefix());
      }

      public LazifyPlatform.Component getPlayerSuffix() {
         return LazifyPlatform.Component.literal(this.delegate.getColorSuffix());
      }

      public Optional<LazifyPlatform.Formatting> getColor() {
         EnumChatFormatting format = this.delegate.getChatFormat();
         return format != null && format.getColorIndex() >= 0 ? Optional.of(new LazifyPlatform.Formatting(format)) : Optional.empty();
      }
   }

   public static final class Scoreboard {
      private final net.minecraft.scoreboard.Scoreboard delegate;

      Scoreboard(net.minecraft.scoreboard.Scoreboard delegate) {
         this.delegate = delegate;
      }

      public LazifyPlatform.Objective getDisplayObjective(LazifyPlatform.DisplaySlot slot) {
         ScoreObjective objective = this.delegate.getObjectiveInDisplaySlot(1);
         return objective == null ? null : new LazifyPlatform.Objective(objective);
      }

      public LazifyPlatform.PlayerTeam getPlayersTeam(String player) {
         return LazifyPlatform.PlayerTeam.wrap(this.delegate.getPlayersTeam(player));
      }

      public Collection<LazifyPlatform.PlayerScoreEntry> listPlayerScores(LazifyPlatform.Objective objective) {
         if (objective == null) {
            return Collections.emptyList();
         }

         List<LazifyPlatform.PlayerScoreEntry> result = new ArrayList<>();

         for (Score score : this.delegate.getSortedScores(objective.delegate)) {
            if (score.getPlayerName() != null && !score.getPlayerName().startsWith("#")) {
               result.add(new LazifyPlatform.PlayerScoreEntry(score.getPlayerName(), score.getScorePoints()));
            }
         }

         return result;
      }
   }

   public static final class Skin {
      private final LazifyPlatform.Identifier texture;

      Skin(LazifyPlatform.Identifier texture) {
         this.texture = texture;
      }

      public LazifyPlatform.Skin body() {
         return this;
      }

      public LazifyPlatform.Identifier texturePath() {
         return this.texture;
      }
   }

   public static final class SoundEvents {
      public static final LazifyPlatform.SoundEvents NOTE_BLOCK_PLING = new LazifyPlatform.SoundEvents();

      public String value() {
         return "note.pling";
      }
   }

   public static final class Style {
      public static final LazifyPlatform.Style EMPTY = new LazifyPlatform.Style(null);
      private final EnumChatFormatting color;

      Style(EnumChatFormatting color) {
         this.color = color;
      }

      public LazifyPlatform.TextColor getColor() {
         return this.color == null ? null : new LazifyPlatform.TextColor(this.color.getColorIndex());
      }
   }

   public static final class TextColor {
      public static final LazifyPlatform.TextColor GRAY = new LazifyPlatform.TextColor(7);
      private static final int[] COLORS = new int[]{
         0, 170, 43520, 43690, 11141120, 11141290, 16755200, 11184810, 5592405, 5592575, 5635925, 5636095, 16733525, 16733695, 16777045, 16777215
      };
      private final int index;

      TextColor(int index) {
         this.index = index;
      }

      public int getValue() {
         return this.index >= 0 && this.index < COLORS.length ? COLORS[this.index] : 16777215;
      }
   }
}
