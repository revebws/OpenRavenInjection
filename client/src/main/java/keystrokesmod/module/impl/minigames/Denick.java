package keystrokesmod.module.impl.minigames;

import com.mojang.authlib.GameProfile;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.TickEvent.ClientTickEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.hypixel.HypixelLocation;
import keystrokesmod.utility.hypixel.HypixelSession;
import keystrokesmod.utility.hypixel.NickSkins;
import keystrokesmod.utility.hypixel.NickSkins.Texture;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

public class Denick extends Module {
   private static final String[] TAGS = new String[]{"Normal", "Asterisk", "Text"};
   private static final String[] COLORS = new String[]{"Dark Purple", "Dark Red", "Dark Blue", "Dark Aqua"};
   private static final EnumChatFormatting[] COLOR_CODES = new EnumChatFormatting[]{
      EnumChatFormatting.DARK_PURPLE, EnumChatFormatting.DARK_RED, EnumChatFormatting.DARK_BLUE, EnumChatFormatting.DARK_AQUA
   };
   private static Denick instance;
   private final ButtonSetting ignoreTeammates;
   private final ButtonSetting nickMessage;
   private final ButtonSetting nickTag;
   private final SliderSetting tag;
   private final SliderSetting color;
   private final Set<String> parsed = new HashSet<>();
   private World world;

   public Denick() {
      super("Denick", category.minigames);
      this.registerSetting(new DescriptionSetting("Tells you the name of a nicked player using their real skin."));
      this.registerSetting(this.ignoreTeammates = new ButtonSetting("Ignore teammates", false));
      this.registerSetting(this.nickMessage = new ButtonSetting("Nick message", true));
      this.registerSetting(this.nickTag = new ButtonSetting("Nick tag", true));
      this.registerSetting(this.tag = new SliderSetting("Tag", 0, TAGS));
      this.registerSetting(this.color = new SliderSetting("Color", 0, COLORS));
      this.closetModule = true;
      instance = this;
   }

   @Override
   public void guiUpdate() {
      this.tag.setVisible(this.nickTag.isToggled(), this);
      this.color.setVisible(this.nickTag.isToggled(), this);
   }

   @Override
   public void onDisable() {
      this.parsed.clear();
      this.world = null;
   }

   @SubscribeEvent
   public void onClientTick(ClientTickEvent clientTickEvent) {
      if (clientTickEvent.phase == Phase.END && Utils.nullCheck() && mc.getNetHandler() != null) {
         if (mc.theWorld != this.world) {
            this.world = mc.theWorld;
            this.parsed.clear();
         }

         ArrayList<NetworkPlayerInfo> arrayList = new ArrayList<>();

         for (NetworkPlayerInfo networkPlayerInfo : mc.getNetHandler().getPlayerInfoMap()) {
            GameProfile gameProfile = networkPlayerInfo.getGameProfile();
            if (NickSkins.nicked(gameProfile) && !this.parsed.contains(gameProfile.getName())) {
               arrayList.add(networkPlayerInfo);
            }
         }

         if (!arrayList.isEmpty()) {
            HypixelSession hypixelSession = HypixelSession.current();
            if (!hypixelSession.megaWalls && !hypixelSession.murderMystery) {
               for (NetworkPlayerInfo networkPlayerInfo2 : arrayList) {
                  GameProfile gameProfile2 = networkPlayerInfo2.getGameProfile();
                  EntityPlayer playerEntityByUUID = mc.theWorld.getPlayerEntityByUUID(gameProfile2.getId());
                  if (!this.ignoreTeammates.isToggled() || playerEntityByUUID == null || !Utils.isTeammate(playerEntityByUUID)) {
                     Texture texture2 = NickSkins.texture(gameProfile2);
                     if (texture2 != null) {
                        this.parsed.add(gameProfile2.getName());
                        String displayName = networkPlayerInfo2.getDisplayName() != null ? HypixelLocation.plain(networkPlayerInfo2.getDisplayName().getUnformattedText()) : gameProfile2.getName();
                        this.alert(texture2, displayName);
                     }
                  }
               }
            }
         }
      }
   }

   private void alert(Texture texture, String text) {
      if (this.nickMessage.isToggled()) {
         if (!NickSkins.sharedNickSkin(texture.hash) && !texture.profileName.isEmpty()) {
            if (!texture.profileName.equals(mc.thePlayer.getName())) {
               Utils.sendMessage("&6" + texture.profileName + "&5 is nicked as &c" + text + "&5.");
            }
         } else {
            Utils.sendMessage("&c" + text + "&5 is nicked.");
         }
      }
   }

   private String icon() {
      EnumChatFormatting enumChatFormatting = COLOR_CODES[Math.max(0, Math.min(COLOR_CODES.length - 1, (int)this.color.getInput()))];
      switch ((int)this.tag.getInput()) {
         case 1:
            return enumChatFormatting.toString() + EnumChatFormatting.BOLD + " *";
         case 2:
            return enumChatFormatting + " [NICKED]";
         default:
            return enumChatFormatting.toString() + EnumChatFormatting.BOLD + " ✧";
      }
   }

   public static String tabName(NetworkPlayerInfo networkPlayerInfo, String text) {
      Denick denick = instance;
      return denick != null
            && text != null
            && networkPlayerInfo != null
            && denick.isEnabled()
            && denick.nickTag.isToggled()
            && NickSkins.nicked(networkPlayerInfo.getGameProfile())
         ? text + denick.icon()
         : text;
   }
}
