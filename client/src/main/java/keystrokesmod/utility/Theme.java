package keystrokesmod.utility;

import io.github.raveninjection.client.gui.GuiTheme;
import java.awt.Color;
import java.util.Arrays;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.module.impl.client.Settings;

public enum Theme {
   Default(null, null),
   Rainbow(null, null),
   Aurora(new Color(120, 0, 200), new Color(0, 255, 180)),
   Cherry(new Color(255, 200, 200), new Color(243, 58, 106)),
   Cotton_candy(new Color(99, 249, 255), new Color(255, 104, 204)),
   Flare(new Color(241, 39, 17), new Color(245, 175, 25)),
   Flower(new Color(215, 166, 231), new Color(211, 90, 232)),
   Forest(new Color(34, 139, 34), new Color(154, 205, 50)),
   Frost(new Color(253, 253, 253), new Color(210, 225, 230)),
   Gold(new Color(255, 250, 0), new Color(255, 253, 195)),
   Grayscale(new Color(240, 240, 240), new Color(110, 110, 110)),
   Inferno(new Color(255, 51, 0), new Color(50, 0, 0)),
   Royal(new Color(125, 204, 241), new Color(30, 71, 170)),
   Sandstorm(new Color(194, 178, 128), new Color(255, 236, 179)),
   Sky(new Color(140, 254, 250), new Color(14, 210, 247)),
   Vine(new Color(0, 255, 25), new Color(180, 255, 180)),
   Ember(GuiTheme.EMBER),
   Jade(GuiTheme.JADE),
   Glacier(GuiTheme.GLACIER),
   Rosewood(GuiTheme.ROSEWOOD),
   Graphite(GuiTheme.GRAPHITE),
   Eclipse(GuiTheme.ECLIPSE),
   Custom(null, null),
   Midnight(GuiTheme.MIDNIGHT),
   Ocean(GuiTheme.OCEAN),
   Lagoon(GuiTheme.LAGOON),
   Seafoam(GuiTheme.SEAFOAM),
   Matcha(GuiTheme.MATCHA),
   Sage(GuiTheme.SAGE),
   Citrus(GuiTheme.CITRUS),
   Amber(GuiTheme.AMBER),
   Peach(GuiTheme.PEACH),
   Sunset(GuiTheme.SUNSET),
   Blush(GuiTheme.BLUSH),
   Ruby(GuiTheme.RUBY),
   Orchid(GuiTheme.ORCHID),
   Iris(GuiTheme.IRIS),
   Amethyst(GuiTheme.AMETHYST),
   Lavender(GuiTheme.LAVENDER),
   Ice(GuiTheme.ICE),
   Moonstone(GuiTheme.MOONSTONE),
   Mocha(GuiTheme.MOCHA),
   Sand(GuiTheme.SAND),
   Neon(GuiTheme.NEON),
   Mint(GuiTheme.MINT),
   Coral(GuiTheme.CORAL),
   Plum(GuiTheme.PLUM),
   Crimson(GuiTheme.CRIMSON),
   Cobalt(GuiTheme.COBALT),
   Teal(GuiTheme.TEAL),
   Lime(GuiTheme.LIME),
   Tangerine(GuiTheme.TANGERINE),
   Bubblegum(GuiTheme.BUBBLEGUM),
   Storm(GuiTheme.STORM),
   Steel(GuiTheme.STEEL),
   Copper(GuiTheme.COPPER),
   Bronze(GuiTheme.BRONZE),
   Pine(GuiTheme.PINE),
   Moss(GuiTheme.MOSS),
   Cyber(GuiTheme.CYBER),
   Vapor(GuiTheme.VAPOR),
   Dusk(GuiTheme.DUSK),
   Dawn(GuiTheme.DAWN),
   Arctic(GuiTheme.ARCTIC),
   Cocoa(GuiTheme.COCOA),
   Wine(GuiTheme.WINE),
   Electric(GuiTheme.ELECTRIC),
   Toxic(GuiTheme.TOXIC),
   Magma(GuiTheme.MAGMA),
   Nebula(GuiTheme.NEBULA),
   Galaxy(GuiTheme.GALAXY),
   Honey(GuiTheme.HONEY),
   Slate(GuiTheme.SLATE),
   Sapphire(GuiTheme.SAPPHIRE),
   Emerald(GuiTheme.EMERALD),
   Scarlet(GuiTheme.SCARLET),
   Fuchsia(GuiTheme.FUCHSIA),
   Sakura(GuiTheme.SAKURA),
   Watermelon(GuiTheme.WATERMELON),
   Tropical(GuiTheme.TROPICAL),
   Lemonade(GuiTheme.LEMONADE),
   Mango(GuiTheme.MANGO),
   Blueberry(GuiTheme.BLUEBERRY),
   Grape(GuiTheme.GRAPE),
   Raspberry(GuiTheme.RASPBERRY),
   Pistachio(GuiTheme.PISTACHIO),
   Caramel(GuiTheme.CARAMEL),
   Cinnamon(GuiTheme.CINNAMON),
   Pearl(GuiTheme.PEARL),
   Holographic(GuiTheme.HOLOGRAPHIC),
   Reef(GuiTheme.REEF),
   Twilight(GuiTheme.TWILIGHT),
   Horizon(GuiTheme.HORIZON),
   Sunrise(GuiTheme.SUNRISE),
   Phantom(GuiTheme.PHANTOM),
   Venom(GuiTheme.VENOM),
   Peacock(GuiTheme.PEACOCK),
   Synthwave(GuiTheme.SYNTHWAVE),
   Plasma(GuiTheme.PLASMA),
   Matrix(GuiTheme.MATRIX),
   Denim(GuiTheme.DENIM),
   Champagne(GuiTheme.CHAMPAGNE),
   Olive(GuiTheme.OLIVE);

   private final Color firstGradient;
   private final Color secondGradient;
   private final GuiTheme palette;
   private static final Theme[] THEMES = values();
   public static Color[] DESCRIPTOR = new Color[]{new Color(95, 235, 255), new Color(68, 102, 250)};
   public static Color[] HIDDEN_BIND = new Color[]{new Color(245, 33, 33), new Color(229, 21, 98)};
   public static final int DEFAULT_THEME_INDEX = Default.ordinal();
   public static final Theme DEFAULT_CLIENT_THEME = Cotton_candy;
   public static final String[] CLIENT_THEMES = Arrays.stream(THEMES)
      .skip(1L)
      .map(theme -> theme == Cotton_candy ? "Cotton Candy" : theme.name().replace('_', ' '))
      .toArray(String[]::new);

   Theme(Color firstGradient, Color secondGradient) {
      this(firstGradient, secondGradient, GuiTheme.ECLIPSE);
   }

   Theme(Color firstGradient, Color secondGradient, GuiTheme palette) {
      this.firstGradient = firstGradient;
      this.secondGradient = secondGradient;
      this.palette = palette;
   }

   Theme(GuiTheme palette) {
      this(new Color(palette.first), new Color(palette.second), palette);
   }

   public static Theme selected() {
      return Gui.theme == null ? DEFAULT_CLIENT_THEME : THEMES[(int)Gui.theme.getInput() + 1];
   }

   public GuiTheme palette() {
      return GuiTheme.ECLIPSE;
   }

   public int firstColor() {
      if (this == Rainbow) {
         return getChromaOffset(2L, 0L);
      } else if (this == Custom) {
         return Gui.themeColor1 == null ? this.palette.first : Gui.themeColor1.getColor();
      } else {
         return this.firstGradient == null ? this.palette.first : this.firstGradient.getRGB();
      }
   }

   public int secondColor() {
      if (this == Rainbow) {
         return getChromaOffset(2L, 1500L);
      } else if (this == Custom) {
         return Gui.themeColor2 == null ? this.palette.second : Gui.themeColor2.getColor();
      } else {
         return this.secondGradient == null ? this.palette.second : this.secondGradient.getRGB();
      }
   }

   public static int resolveThemeIndex(int index) {
      return index == DEFAULT_THEME_INDEX ? selected().ordinal() : index;
   }

   public static Theme byIndex(int index) {
      return THEMES[index];
   }

   public static int getGradient(int index, double delay) {
      index = resolveThemeIndex(index);
      if (index == Rainbow.ordinal()) {
         return getChromaOffset(2L, (long)delay);
      } else {
         Theme[] values = THEMES;
         if (index > DEFAULT_THEME_INDEX && index < values.length) {
            Theme theme = values[index];
            int first = theme.firstColor();
            int second = theme.secondColor();
            return first == second
               ? 0xFF000000 | first & 16777215
               : blendRgb(
                  first,
                  second,
                  (Math.sin(System.currentTimeMillis() / 1.0E8 * Settings.timeMultiplier.getInput() * 400000.0 + delay * Settings.offset.getInput()) + 1.0)
                     * 0.5
               );
         } else {
            return -1;
         }
      }
   }

   public static int getChromaOffset(long speed, long delay) {
      double offset = Settings.offset.getInput() * delay;
      long time = System.currentTimeMillis() + (long)offset;
      float hue = (float)(time % (15000L / speed)) / (15000.0F / (float)speed);
      return Color.HSBtoRGB(hue, 1.0F, 1.0F);
   }

   public static int getGradient(Color firstGradient, Color secondGradient, double delay) {
      return blendRgb(firstGradient, secondGradient, (Math.sin(System.currentTimeMillis() / 1.0E8 * 0.5 * 400000.0 + delay * 0.55F) + 1.0) * 0.5);
   }

   private static int blendRgb(Color first, Color second, double weight) {
      return blendRgb(first.getRGB(), second.getRGB(), weight);
   }

   public static int blendRgb(int first, int second, double weight) {
      double rest = 1.0 - weight;
      int red = (int)((first >> 16 & 0xFF) * weight + (second >> 16 & 0xFF) * rest);
      int green = (int)((first >> 8 & 0xFF) * weight + (second >> 8 & 0xFF) * rest);
      int blue = (int)((first & 0xFF) * weight + (second & 0xFF) * rest);
      return 0xFF000000 | red << 16 | green << 8 | blue;
   }

   public static Color convert(Color color, Color color2, double delay) {
      double n2 = 1.0 - delay;
      return new Color(
         (int)(color.getRed() * delay + color2.getRed() * n2),
         (int)(color.getGreen() * delay + color2.getGreen() * n2),
         (int)(color.getBlue() * delay + color2.getBlue() * n2)
      );
   }

   public static int[] getGradients(int index) {
      index = resolveThemeIndex(index);
      Theme[] values = THEMES;
      return index > DEFAULT_THEME_INDEX && index < values.length ? new int[]{values[index].firstColor(), values[index].secondColor()} : new int[]{0, 0};
   }
}
