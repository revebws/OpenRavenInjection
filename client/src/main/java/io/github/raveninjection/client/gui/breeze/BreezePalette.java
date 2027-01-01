package io.github.raveninjection.client.gui.breeze;

final class BreezePalette {
   static final int WINDOW = -502329836;
   static final int SIDEBAR = -334623470;
   static final int BORDER = -1724172188;
   static final int DIVIDER = -14409177;
   static final int ACCENT = -12303938;
   static final int ACCENT_HOVER = -11646005;
   static final int LOGO = -10330148;
   static final int BRAND_TEXT = -2366216;
   static final int VERSION_TEXT = -6383954;
   static final int NAV_ACTIVE = -2958343;
   static final int NAV_ICON_ACTIVE = -3616524;
   static final int NAV_INACTIVE = -8555376;
   static final int NAV_ICON_INACTIVE = -8095080;
   static final int NAV_HOVER = -15264228;
   static final int PROFILE_TOP = -15066852;
   static final int PROFILE_BOTTOM = -14343130;
   static final int PROFILE_TEXT = -5462853;
   static final int PROFILE_SUBTEXT = -6054990;
   static final int RANK = -5367319;
   static final int UTILITY_ICON = -5726025;
   static final int UTILITY_HOVER = -2304280;
   static final int TITLE = -2234373;
   static final int SEARCH_FILL = -15001316;
   static final int SEARCH_BORDER = -14803936;
   static final int SEARCH_BORDER_FOCUS = -13356710;
   static final int SEARCH_ICON = -5463108;
   static final int PLACEHOLDER = -8752756;
   static final int INPUT_TEXT = -2563852;
   static final int TAB_FILL = -15001058;
   static final int TAB_BORDER = -14869729;
   static final int TAB_HOVER = -14540761;
   static final int TAB_TEXT = -8950136;
   static final int TAB_TEXT_HOVER = -5989450;
   static final int TAB_ACTIVE_TEXT = -4274704;
   static final int CARD_ON_BODY = -14540503;
   static final int CARD_OFF_BODY = -15066849;
   static final int CARD_ON_STRIP = -14145747;
   static final int CARD_OFF_STRIP = -14343127;
   static final int CARD_OFF_STATE = -14277591;
   static final int CARD_ON_NAME = -1905926;
   static final int CARD_OFF_NAME = -3225381;
   static final int CARD_ON_DESC = -6252369;
   static final int CARD_OFF_DESC = -9278846;
   static final int CHECK = -2036993;
   static final int DOT_OFF = -4147502;
   static final int DOTS_ON = -1971201;
   static final int DOTS_OFF = -4147503;
   static final int BADGE = -14080211;
   static final int BADGE_TEXT = -12303938;
   static final int ROW = -15066849;
   static final int ROW_HOVER = -14737883;
   static final int ROW_RAISED = -14540503;
   static final int CONTROL = -14080211;
   static final int CONTROL_HOVER = -13619658;
   static final int TRACK = -13948623;
   static final int TEXT = -2563852;
   static final int MUTED = -7436640;
   static final int FAINT = -10528655;
   static final int DANGER = -1747350;
   static final int DANGER_FILL = -12968666;
   static final int SUCCESS = -10759782;
   static final int FAVORITE = -868018;
   static final int DIM = 1711604745;

   private BreezePalette() {
   }

   static int mix(int first, int second, float amount) {
      if (first == second || amount <= 0.0F) {
         return first;
      }

      if (amount >= 1.0F) {
         return second;
      }

      int a = channel(first >>> 24, second >>> 24, amount);
      int r = channel(first >> 16 & 0xFF, second >> 16 & 0xFF, amount);
      int g = channel(first >> 8 & 0xFF, second >> 8 & 0xFF, amount);
      int b = channel(first & 0xFF, second & 0xFF, amount);
      return a << 24 | r << 16 | g << 8 | b;
   }

   static int alpha(int color, float factor) {
      int a = Math.round((color >>> 24) * Math.max(0.0F, Math.min(1.0F, factor)));
      return a << 24 | color & 16777215;
   }

   static int opaque(int rgb) {
      return 0xFF000000 | rgb & 16777215;
   }

   private static int channel(int first, int second, float amount) {
      return Math.round(first + (second - first) * amount);
   }
}
