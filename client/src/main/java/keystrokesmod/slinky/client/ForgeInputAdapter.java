package keystrokesmod.slinky.client;

import java.nio.charset.StandardCharsets;
import keystrokesmod.slinky.module.ModuleManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

public final class ForgeInputAdapter {
   public static int keyboard(ModuleManager manager) {
      return (int)manager.gui()
         .dispatchInput(
            2,
            NativeKeyMap.keyboardId(Keyboard.getEventKey()),
            Keyboard.getEventKeyState(),
            0,
            String.valueOf(Keyboard.getEventCharacter()).getBytes(StandardCharsets.UTF_8),
            Mouse.getX(),
            manager.context().minecraft().displayHeight - Mouse.getY() - 1,
            0.0F
         );
   }

   public static int mouse(ModuleManager manager) {
      int button = Mouse.getEventButton();
      int wheel = Mouse.getEventDWheel();
      int kind = button >= 0 ? 2 : (wheel != 0 ? 3 : 1);
      return (int)manager.gui()
         .dispatchInput(
            kind,
            button >= 0 ? NativeKeyMap.mouseId(button) : 0,
            button >= 0 && Mouse.getEventButtonState(),
            0,
            new byte[0],
            Mouse.getEventX(),
            manager.context().minecraft().displayHeight - Mouse.getEventY() - 1,
            wheel / 120.0F
         );
   }

   private ForgeInputAdapter() {
   }
}
