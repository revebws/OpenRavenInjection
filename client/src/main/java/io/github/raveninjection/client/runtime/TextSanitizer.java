package io.github.raveninjection.client.runtime;

public final class TextSanitizer {
   private TextSanitizer() {
   }

   public static String scoreboard(String text) {
      if (text == null) {
         return "";
      }

      int length = text.length();

      int first;
      for (first = 0; first < length; first++) {
         char c = text.charAt(first);
         if (c <= 20 || c >= 127) {
            break;
         }
      }

      if (first == length) {
         return text;
      }

      StringBuilder output = new StringBuilder(length);
      output.append(text, 0, first);

      for (int i = first; i < length; i++) {
         char c = text.charAt(i);
         if (c == 167 && i + 1 < length && formatCode(text.charAt(i + 1))) {
            i++;
         } else if (c > 20 && c < 127) {
            output.append(c);
         }
      }

      return output.toString();
   }

   private static boolean formatCode(char c) {
      if (c >= 'A' && c <= 'Z') {
         c = (char)(c + ' ');
      }

      return c >= '0' && c <= '9' || c >= 'a' && c <= 'f' || c >= 'k' && c <= 'o' || c == 'r';
   }
}
