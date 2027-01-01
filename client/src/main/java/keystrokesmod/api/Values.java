package keystrokesmod.api;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class Values {
   public static final int KEYSTROKE_DEFAULT_X = 0;
   public static final int KEYSTROKE_DEFAULT_Y = 0;
   public static final int KEYSTROKE_DEFAULT_COLOR_INDEX = 0;
   public static final boolean KEYSTROKE_DEFAULT_SHOW_MOUSE = false;
   public static final boolean KEYSTROKE_DEFAULT_ENABLED = true;
   public static final boolean KEYSTROKE_DEFAULT_OUTLINE = false;
   public static final List<String> KEYSTROKE_COLOR_NAMES = Collections.unmodifiableList(
      Arrays.asList("White", "Red", "Green", "Blue", "Yellow", "Purple", "Rainbow")
   );
   public static final List<Integer> KEYSTROKE_COLORS = Collections.unmodifiableList(Arrays.asList(16777215, 16711680, 65280, 255, 16776960, 11141290));
   public static final int KEYSTROKE_RAINBOW_COLOR_INDEX = 6;
   public static final long KEYSTROKE_RAINBOW_CYCLE_MS = 3750L;
   public static final int KEYSTROKE_KEY_UP_X = 26;
   public static final int KEYSTROKE_KEY_UP_Y = 2;
   public static final int KEYSTROKE_KEY_DOWN_X = 26;
   public static final int KEYSTROKE_KEY_DOWN_Y = 26;
   public static final int KEYSTROKE_KEY_LEFT_X = 2;
   public static final int KEYSTROKE_KEY_LEFT_Y = 26;
   public static final int KEYSTROKE_KEY_RIGHT_X = 50;
   public static final int KEYSTROKE_KEY_RIGHT_Y = 26;
   public static final int KEYSTROKE_MOUSE_LEFT_INDEX = 0;
   public static final int KEYSTROKE_MOUSE_RIGHT_INDEX = 1;
   public static final int KEYSTROKE_MOUSE_LEFT_X = 2;
   public static final int KEYSTROKE_MOUSE_RIGHT_X = 38;
   public static final int KEYSTROKE_MOUSE_Y = 50;
   public static final int KEYSTROKE_WIDTH = 74;
   public static final int KEYSTROKE_HEIGHT = 50;
   public static final int KEYSTROKE_HEIGHT_WITH_MOUSE = 74;
   public static final int KEYSTROKE_KEY_SIZE = 22;
   public static final int KEYSTROKE_MOUSE_WIDTH = 34;
   public static final int KEYSTROKE_MOUSE_HEIGHT = 22;
   public static final int KEYSTROKE_BORDER_THICKNESS = 1;
   public static final int KEYSTROKE_MAX_CHANNEL_VALUE = 255;
   public static final long KEYSTROKE_FADE_RATE = 2L;
   public static final double KEYSTROKE_FADE_DURATION_MS = 20.0;
   public static final int KEYSTROKE_BACKGROUND_COLOR = 2013265920;
   public static final int KEYSTROKE_TEXT_BASE_COLOR = -16777216;
   public static final int KEYSTROKE_TEXT_OFFSET_X = 8;
   public static final int KEYSTROKE_MOUSE_TEXT_OFFSET_Y = 4;
   public static final List<String> KEYSTROKE_MOUSE_LABELS = Collections.unmodifiableList(Arrays.asList("LMB", "RMB"));
   public static final String KEYSTROKE_CPS_SUFFIX = " CPS";
   public static final float KEYSTROKE_CPS_SCALE = 0.5F;
   public static final int KEYSTROKE_CPS_SCALE_RESET = 2;
   public static final int KEYSTROKE_CPS_CENTER_X = 17;
   public static final int KEYSTROKE_CPS_Y = 14;
   public static final int KEYSTROKE_GUI_BUTTON_WIDTH = 140;
   public static final int KEYSTROKE_GUI_BUTTON_HEIGHT = 20;
   public static final int KEYSTROKE_GUI_BUTTON_CENTER_OFFSET_X = 70;
   public static final int KEYSTROKE_GUI_MODE_BUTTON_ID = 0;
   public static final int KEYSTROKE_GUI_COLOR_BUTTON_ID = 1;
   public static final int KEYSTROKE_GUI_MOUSE_BUTTON_ID = 2;
   public static final int KEYSTROKE_GUI_OUTLINE_BUTTON_ID = 3;
   public static final int KEYSTROKE_GUI_MODE_BUTTON_Y = -28;
   public static final int KEYSTROKE_GUI_COLOR_BUTTON_Y = -6;
   public static final int KEYSTROKE_GUI_MOUSE_BUTTON_Y = 16;
   public static final int KEYSTROKE_GUI_OUTLINE_BUTTON_Y = 38;
   public static final String KEYSTROKE_GUI_MODE_LABEL = "Mod: ";
   public static final String KEYSTROKE_GUI_ENABLED_LABEL = "Enabled";
   public static final String KEYSTROKE_GUI_DISABLED_LABEL = "Disabled";
   public static final String KEYSTROKE_GUI_COLOR_LABEL = "Text color: ";
   public static final String KEYSTROKE_GUI_MOUSE_LABEL = "Show mouse buttons: ";
   public static final String KEYSTROKE_GUI_OUTLINE_LABEL = "Outline: ";
   public static final String KEYSTROKE_GUI_ON_LABEL = "On";
   public static final String KEYSTROKE_GUI_OFF_LABEL = "Off";
   public static final String KEYSTROKE_COMMAND_NAME = "keystrokesmod";
   public static final String KEYSTROKE_COMMAND_USAGE = "/keystrokesmod";

   private Values() {
   }
}
