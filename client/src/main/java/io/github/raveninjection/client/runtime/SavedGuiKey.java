package io.github.raveninjection.client.runtime;

import java.util.Locale;
import org.lwjgl.input.Keyboard;

final class SavedGuiKey {
   private SavedGuiKey() {
   }

   static Integer parse(String value) {
      value = value.trim();

      try {
         return Integer.valueOf(value);
      } catch (NumberFormatException exception) {
         if (value.startsWith("key.mouse.")) {
            String button = value.substring("key.mouse.".length());
            switch (button) {
               case "left":
                  return -100;
               case "right":
                  return -99;
               case "middle":
                  return -98;
               default:
                  try {
                     int number = Integer.parseInt(button);
                     return number > 0 && number <= 100 ? number - 101 : null;
                  } catch (NumberFormatException invalid) {
                     return null;
                  }
            }
         } else {
            if (!value.startsWith("key.keyboard.")) {
               return null;
            }

            String name = value.substring("key.keyboard.".length());
            if (name.equals("unknown")) {
               return 0;
            }

            int key = Keyboard.getKeyIndex((switch (name) {
               case "left.shift" -> "LSHIFT";
               case "right.shift" -> "RSHIFT";
               case "left.control" -> "LCONTROL";
               case "right.control" -> "RCONTROL";
               case "left.alt" -> "LMENU";
               case "right.alt" -> "RMENU";
               case "left.win", "left.super" -> "LMETA";
               case "right.win", "right.super" -> "RMETA";
               case "enter" -> "RETURN";
               case "backspace" -> "BACK";
               case "left.bracket" -> "LBRACKET";
               case "right.bracket" -> "RBRACKET";
               case "grave.accent" -> "GRAVE";
               case "caps.lock" -> "CAPITAL";
               case "scroll.lock" -> "SCROLL";
               case "num.lock" -> "NUMLOCK";
               case "print.screen" -> "SYSRQ";
               case "page.up" -> "PRIOR";
               case "page.down" -> "NEXT";
               case "menu" -> "APPS";
               case "keypad.add" -> "ADD";
               case "keypad.subtract" -> "SUBTRACT";
               case "keypad.multiply" -> "MULTIPLY";
               case "keypad.divide" -> "DIVIDE";
               case "keypad.decimal" -> "DECIMAL";
               case "keypad.enter" -> "NUMPADENTER";
               case "keypad.equal" -> "NUMPADEQUALS";
               default -> {
                  if (name.startsWith("keypad.") && name.length() == 8 && Character.isDigit(name.charAt(7))) {
                     yield "NUMPAD" + name.charAt(7);
                  }

                  yield name;
               }
            }).toUpperCase(Locale.ROOT));
            return key == 0 ? null : key;
         }
      }
   }
}
