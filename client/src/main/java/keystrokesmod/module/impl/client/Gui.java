package keystrokesmod.module.impl.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.raveninjection.client.gui.GuiTheme;
import io.github.raveninjection.client.runtime.GuiKeyBinding;
import io.github.raveninjection.client.runtime.Lifecycle;
import java.awt.Color;
import keystrokesmod.Raven;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.module.setting.impl.StringListSetting;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.font.FontManager;
import keystrokesmod.utility.font.RavenFontRenderer;

public class Gui extends Module {
   private static final double CENTER_DEFAULT_SCALE = 1.5;
   private static final double DROPDOWN_DEFAULT_SCALE = 1.25;
   private static final double BREEZE_DEFAULT_SCALE = 1.0;
   public static SliderSetting guiScale;
   public static SliderSetting centerScale;
   public static SliderSetting breezeScale;
   public static StringListSetting breezeFavorites;
   public static SliderSetting layout;
   public static SliderSetting font;
   public static SliderSetting backgroundBlur;
   public static SliderSetting scrollSpeed;
   public static SliderSetting tooltipDelay;
   public static ButtonSetting centerColumns;
   public static ButtonSetting hidePlayerModel;
   public static ButtonSetting darkBackground;
   public static ButtonSetting hideWatermark;
   public static ButtonSetting rainBowOutlines;
   public static ButtonSetting liteMode;
   public static ButtonSetting loadGuiPositions;
   public static ButtonSetting animations;
   public static ButtonSetting effects;
   public static SliderSetting theme;
   public static ColorSetting themeColor1;
   public static ColorSetting themeColor2;
   public static ColorSetting disabledColor;
   private static long fontGeneration;
   private static String fontFamily;
   private static RavenFontRenderer headerFont;
   private static RavenFontRenderer settingFont;
   public static final int UNSAVED_COLOR = new Color(114, 188, 250).getRGB();
   public static final int INVALID_COLOR = new Color(255, 80, 80).getRGB();
   public static final int INFO_COLOR = new Color(57, 146, 229, 255).getRGB();

   public Gui() {
      super("Gui", category.client, 54);
      this.liteModule = true;
      this.registerSetting(layout = new SliderSetting("Layout", 1, new String[]{"Center", "Dropdown", "Breeze"}) {
         @Override
         public void loadProfile(JsonObject data) {
            this.setValue(1.0);
            super.loadProfile(data);
         }
      });
      this.registerSetting(guiScale = new SliderSetting("Scale", "x", 1.25, 0.5, 2.0, 0.01, "Gui scale") {
         @Override
         public void loadProfile(JsonObject data) {
            this.setValue(1.25);
            super.loadProfile(data);
         }
      });
      this.registerSetting(centerScale = new SliderSetting("Scale", "x", 1.5, 0.5, 2.0, 0.01) {
         @Override
         public String getProfileKey() {
            return "Center scale";
         }

         @Override
         public void loadProfile(JsonObject data) {
            if (data.has(this.getProfileKey())) {
               super.loadProfile(data);
            } else {
               this.setValue(Gui.guiScale.getInput() == 1.25 ? 1.5 : Gui.guiScale.getInput());
            }
         }
      });
      this.registerSetting(breezeScale = new SliderSetting("Scale", "x", 1.0, 0.75, 1.5, 0.05) {
         @Override
         public String getProfileKey() {
            return "Breeze scale";
         }

         @Override
         public void loadProfile(JsonObject data) {
            if (data.has(this.getProfileKey())) {
               super.loadProfile(data);
            } else {
               this.setValue(1.0);
            }
         }
      });
      this.registerSetting(font = new SliderSetting("Font", 1, new String[]{"Inter", "Inter SemiBold", "Product Sans"}) {
         @Override
         public String getProfileKey() {
            return "Interface font";
         }

         @Override
         public void loadProfile(JsonObject data) {
            if (data.has(this.getProfileKey())) {
               super.loadProfile(data);
            } else {
               this.setValue(1.0);
            }
         }
      });
      backgroundBlur = new SliderSetting("Background blur", "%", 0.0, 0.0, 100.0, 1.0);
      hidePlayerModel = new ButtonSetting("Hide player model", false);
      hideWatermark = new ButtonSetting("Hide watermark", false);
      rainBowOutlines = new ButtonSetting("Rainbow outlines", false);
      this.registerSetting(loadGuiPositions = new ButtonSetting("Save category positions", false));
      this.registerSetting(theme = new SliderSetting("Theme", Theme.DEFAULT_CLIENT_THEME.ordinal() - 1, Theme.CLIENT_THEMES) {
         @Override
         public String getProfileKey() {
            return "Client theme";
         }

         @Override
         public boolean setSelectedOption(String option) {
            return super.setSelectedOption("Astralis".equalsIgnoreCase(option) ? "Eclipse" : option);
         }

         @Override
         public void loadProfile(JsonObject data) {
            if (data.has(this.getProfileKey())) {
               super.loadProfile(data);
            } else if (Gui.legacyAccentMode(data) != 0) {
               this.setSelectedOption("Custom");
            } else {
               JsonElement saved = data.get("Theme");
               if (saved != null && saved.isJsonPrimitive()) {
                  if (saved.getAsJsonPrimitive().isNumber()) {
                     this.setSelectedOption(GuiTheme.at(saved.getAsInt()).label);
                     return;
                  }

                  if (this.setSelectedOption(saved.getAsString())) {
                     return;
                  }
               }

               this.setValue(Theme.DEFAULT_CLIENT_THEME.ordinal() - 1);
            }
         }
      });
      this.registerSetting(themeColor1 = new ColorSetting("Theme color 1", 101, 0, 204) {
         @Override
         public String getProfileKey() {
            return "Enabled color";
         }
      });
      this.registerSetting(themeColor2 = new ColorSetting("Theme color 2", 176, 0, 144) {
         @Override
         public String getProfileKey() {
            return "Accent color 2";
         }

         @Override
         public void loadProfile(JsonObject data) {
            super.loadProfile(data);
            if (!data.has(Gui.theme.getProfileKey()) && Gui.legacyAccentMode(data) == 1) {
               this.setColor(Gui.themeColor1.getRed(), Gui.themeColor1.getGreen(), Gui.themeColor1.getBlue());
            }
         }
      });
      this.registerSetting(disabledColor = new ColorSetting("Disabled color", 145, 153, 163));
      this.registerSetting(effects = new ButtonSetting("Glow & shadows", true));
      this.registerSetting(animations = new ButtonSetting("Animations", true));
      this.registerSetting(darkBackground = new ButtonSetting("Dark background", true));
      this.registerSetting(scrollSpeed = new SliderSetting("Scroll speed", 20.0, 2.0, 90.0, 1.0));
      this.registerSetting(centerColumns = new ButtonSetting("Two columns", true));
      this.registerSetting(tooltipDelay = new SliderSetting("Tooltip delay", "ms", 420.0, 0.0, 1500.0, 10.0));
      this.registerSetting(liteMode = new ButtonSetting("Lite mode", false));
      this.registerSetting(new ButtonSetting("Reset positions", () -> Raven.clickGui.resetPositions()));
      this.registerSetting(breezeFavorites = new StringListSetting("Breeze favorites", "Module", 64) {
         @Override
         public void loadProfile(JsonObject data) {
            this.clearEntries();
            super.loadProfile(data);
         }
      });
      this.guiUpdate();
   }

   private static int legacyAccentMode(JsonObject data) {
      JsonElement mode = data.get("Accent mode");
      if (mode != null && mode.isJsonPrimitive()) {
         return switch (mode.getAsString()) {
            case "Solid", "1" -> 1;
            case "Gradient", "2" -> 2;
            default -> 0;
         };
      } else {
         ColorSetting legacy = new ColorSetting("Enabled color", 233, 180, 123);
         legacy.loadProfile(data);
         return legacy.getRGB() == 15316091 ? 0 : 1;
      }
   }

   @Override
   public void onEnable() {
      if (mc.currentScreen != Raven.clickGui) {
         Lifecycle.requestGui();
      }

      this.disable();
   }

   @Override
   public int getKeycode() {
      return GuiKeyBinding.moduleKey();
   }

   @Override
   public void setBind(int key) {
      GuiKeyBinding.setModuleKey(key);
   }

   public static RavenFontRenderer getClickGuiHeaderFontRenderer() {
      refreshFonts();
      return headerFont;
   }

   public static RavenFontRenderer getClickGuiSettingFontRenderer() {
      refreshFonts();
      return settingFont;
   }

   private static void refreshFonts() {
      long generation = FontManager.getGeneration();
      String family = getSelectedFontName();
      if (generation != fontGeneration || !family.equals(fontFamily)) {
         headerFont = FontManager.getClickGuiHeaderRenderer(family);
         settingFont = FontManager.getClickGuiSettingRenderer(family);
         fontGeneration = generation;
         fontFamily = family;
      }
   }

   public static String getSelectedFontName() {
      if (Rise.isActive()) {
         return "Product Sans";
      } else {
         return font == null ? "Inter SemiBold" : font.getSelectedOption();
      }
   }

   public static float getClickGuiScale() {
      if (usesBreeze()) {
         return breezeScale == null ? 1.0F : (float)Math.max(0.75, Math.min(1.5, breezeScale.getInput()));
      }

      boolean dropdown = usesDropdown();
      SliderSetting scale = dropdown ? guiScale : centerScale;
      return scale == null ? (float)(dropdown ? 1.25 : 1.5) : (float)Math.max(0.5, Math.min(2.0, scale.getInput()));
   }

   public static boolean isLiteModeEnabled() {
      return liteMode != null && liteMode.isToggled();
   }

   public static boolean usesDropdown() {
      return layout != null && layout.getInput() == 1.0;
   }

   public static boolean usesBreeze() {
      return layout != null && layout.getInput() == 2.0;
   }

   public static boolean usesCenter() {
      return !usesDropdown() && !usesBreeze();
   }

   public static boolean shouldShowModule(Module module) {
      if (!Slinky.isVisible(module)) {
         return false;
      } else {
         return !(module instanceof Slinky) && !Slinky.isVisualModule(module)
            ? module.moduleCategory() == category.profiles || module.moduleCategory() == category.scripts || !isLiteModeEnabled() || module.liteModule
            : true;
      }
   }

   @Override
   public void guiUpdate() {
      boolean custom = Theme.selected() == Theme.Custom;
      boolean dropdown = usesDropdown();
      boolean breeze = usesBreeze();
      centerScale.setVisible(!dropdown && !breeze, this);
      centerColumns.setVisible(!dropdown && !breeze, this);
      tooltipDelay.setVisible(!dropdown && !breeze, this);
      guiScale.setVisible(dropdown, this);
      breezeScale.setVisible(breeze, this);
      breezeFavorites.setVisible(false, this);
      themeColor1.setVisible(custom, this);
      themeColor2.setVisible(custom, this);
      loadGuiPositions.setVisible(dropdown, this);
   }

   @Override
   public void guiButtonToggled(ButtonSetting setting) {
      if (setting == liteMode && Raven.clickGui != null) {
         Raven.clickGui.reloadModulesForCurrentMode();
      }
   }
}
