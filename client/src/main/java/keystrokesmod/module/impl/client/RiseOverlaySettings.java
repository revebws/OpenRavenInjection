package keystrokesmod.module.impl.client;

import java.util.ArrayList;
import java.util.List;
import keystrokesmod.module.impl.client.RisePresentation.DrawUtil;
import keystrokesmod.module.impl.client.RisePresentation.RiseFont;
import keystrokesmod.module.impl.client.RisePresentation.RiseInterfaceModule;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.TextSetting;
import net.minecraft.client.Minecraft;

final class RiseOverlaySettings {
   final ButtonSetting arrayList;
   final ButtonSetting watermark;
   final ButtonSetting subtext;
   final ButtonSetting version;
   final ButtonSetting username;
   final ButtonSetting coordinates;
   final ButtonSetting potions;
   final TextSetting watermarkText;
   final TextSetting watermarkSubtext;
   final TextSetting versionText;
   final TextSetting usernameText;
   private final RiseInterfaceModule owner;

   RiseOverlaySettings(RiseInterfaceModule owner) {
      this.owner = owner;
      owner.registerSetting(this.arrayList = new ButtonSetting("ArrayList", true));
      owner.registerSetting(this.watermark = new ButtonSetting("Watermark", true));
      owner.registerSetting(this.watermarkText = new TextSetting("Watermark text", "", "Rise", 128));
      owner.registerSetting(this.subtext = new ButtonSetting("Show subtext", true));
      owner.registerSetting(this.watermarkSubtext = new TextSetting("Watermark subtext", "", "Subtext...", 128));
      owner.registerSetting(this.version = new ButtonSetting("Version", true));
      owner.registerSetting(this.versionText = new TextSetting("Version text", "", "Version: {version}", 128));
      owner.registerSetting(this.username = new ButtonSetting("Username", true));
      owner.registerSetting(this.usernameText = new TextSetting("Username text", "", "User: {username}", 128));
      owner.registerSetting(this.coordinates = new ButtonSetting("Coordinates", true));
      owner.registerSetting(this.potions = new ButtonSetting("Potions", true));
   }

   void updateVisibility(boolean modern, boolean classic, boolean creida) {
      this.watermarkText.setVisible(this.watermark.isToggled(), this.owner);
      this.subtext.setVisible(modern && this.watermark.isToggled(), this.owner);
      this.watermarkSubtext.setVisible(modern && this.watermark.isToggled() && this.subtext.isToggled(), this.owner);
      this.version.setVisible(modern || creida || "Wurst".equals(this.owner.getModeName()), this.owner);
      this.versionText.setVisible(this.version.visible && this.version.isToggled(), this.owner);
      this.username.setVisible(modern || creida, this.owner);
      this.usernameText.setVisible(this.username.visible && this.username.isToggled(), this.owner);
      this.coordinates.setVisible(modern || classic, this.owner);
      this.potions.setVisible(modern, this.owner);
   }

   String title(String fallback) {
      return resolve(this.watermarkText, fallback);
   }

   String version(String fallback) {
      return resolve(this.versionText, fallback);
   }

   String username(String fallback) {
      return resolve(this.usernameText, fallback);
   }

   private static String resolve(TextSetting setting, String fallback) {
      String raw = setting.getText();
      if (raw.isEmpty()) {
         raw = fallback;
      }

      if (raw.contains("{version}")) {
         raw = raw.replace("{version}", "6.9.7");
      }

      if (raw.contains("{username}")) {
         raw = raw.replace("{username}", Minecraft.getMinecraft().getSession().getUsername());
      }

      return raw;
   }

   void drawModernWatermark(boolean minecraft) {
      if (this.watermark.isToggled()) {
         String title = this.title("Rise");
         if (minecraft) {
            RiseFont.F32.drawShadow(title, 6.0, 6.0, RisePresentation.activeTheme.firstColor().getRGB());
         } else {
            DrawUtil.drawThemeGradientText(RiseFont.F36, title, 6.0, 6.0, true);
         }

         String secondary = this.watermarkSubtext.getText();
         if (this.subtext.isToggled() && !secondary.isEmpty()) {
            RiseFont.F18.draw(secondary, 6.0F + RiseFont.F36.width(title) + 2.0F, 6.0, RisePresentation.activeTheme.secondColor().getRGB());
         }
      }
   }

   void drawBottomInfo(float width, float y, String position, int color) {
      if (!RisePresentation.isChatScreenOpen()) {
         if (this.coordinates.isToggled()) {
            RiseFont.F18.drawShadow("XYZ:", 5.0, y, color);
            RiseFont.F18.drawShadow(position, 7.0F + RiseFont.F18.width("XYZ:"), y, color);
         }

         String user = this.username.isToggled() ? this.username("User: {username}") : "";
         String build = this.version.isToggled() ? this.version("Version: {version}") : "";
         float right = width - 5.0F;
         if (!user.isEmpty()) {
            right -= RiseFont.F18.width(user);
            RiseFont.F18.drawShadow(user, right, y, color);
            right -= 5.0F;
         }

         if (!build.isEmpty()) {
            RiseFont.F18.drawShadow(build, right - RiseFont.F18.width(build), y, color);
         }
      }
   }

   String creidaText(String time) {
      List<String> parts = new ArrayList<>(4);
      if (this.watermark.isToggled()) {
         parts.add(this.title("Rise Client"));
      }

      if (this.version.isToggled()) {
         parts.add(this.version("6.9.7"));
      }

      if (this.username.isToggled()) {
         parts.add(this.username("{username}"));
      }

      if (!parts.isEmpty()) {
         parts.add(time);
      }

      return String.join(" | ", parts);
   }
}
