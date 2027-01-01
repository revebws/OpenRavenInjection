package io.github.raveninjection.client.alt;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public final class UsernameGenerator {
   private static final String RESOURCE_PATH = "/assets/raveninjection/alt/usernames.txt";
   private static final Random RANDOM = new Random();
   private static final List<String> FALLBACK_WORDS = Collections.unmodifiableList(
      Arrays.asList(
         "shadow", "frost", "blaze", "nova", "amber", "drift", "lunar", "swift", "ember", "storm", "spark", "pixel", "comet", "crest", "ghost", "cobalt"
      )
   );
   private static volatile List<String> cachedWords;

   private UsernameGenerator() {
   }

   public static String generate() {
      String[] result = generate(1);
      return result.length == 0 ? "Player_" + RANDOM.nextInt(1000) : result[0];
   }

   public static String[] generate(int amount) {
      if (amount <= 0) {
         return new String[0];
      }

      List<String> words = loadWords();
      String[] generated = new String[amount];

      for (int i = 0; i < amount; i++) {
         String candidate = "";

         for (int attempt = 0; attempt < 8; attempt++) {
            String prefix = words.get(RANDOM.nextInt(words.size()));
            String suffix = words.get(RANDOM.nextInt(words.size()));
            String combined = applyCaseAndLeet(applyPattern(prefix, suffix));
            combined = sanitize(combined);
            if (combined.length() > 16) {
               combined = combined.substring(0, 16);
            }

            if (AltAccounts.validOfflineName(combined)) {
               candidate = combined;
               break;
            }
         }

         if (!AltAccounts.validOfflineName(candidate)) {
            candidate = "User_" + (100 + RANDOM.nextInt(900));
         }

         generated[i] = candidate;
      }

      return generated;
   }

   private static List<String> loadWords() {
      List<String> existing = cachedWords;
      if (existing != null) {
         return existing;
      }

      List<String> loaded = new ArrayList<>();

      try (InputStream stream = UsernameGenerator.class.getResourceAsStream("/assets/raveninjection/alt/usernames.txt")) {
         if (stream != null) {
            String line;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
               while ((line = reader.readLine()) != null) {
                  String word = line.trim();
                  if (word.length() >= 3 && word.length() <= 6 && word.matches("[A-Za-z0-9]+")) {
                     loaded.add(word);
                  }
               }
            }
         }
      } catch (Exception exception) {
      }

      List<String> resolved = loaded.isEmpty() ? FALLBACK_WORDS : Collections.unmodifiableList(loaded);
      cachedWords = resolved;
      return resolved;
   }

   private static String applyPattern(String prefix, String suffix) {
      int pattern = RANDOM.nextInt(4);
      switch (pattern) {
         case 0:
            return prefix + "_" + suffix;
         case 1:
            String part = suffix.length() >= 2 ? suffix.substring(0, 2) : suffix;
            return prefix + part + RANDOM.nextInt(100);
         case 2:
            int index = RANDOM.nextInt(Math.min(prefix.length(), suffix.length()) + 1);
            return prefix.substring(0, index) + "_" + suffix.substring(index);
         case 3:
            StringBuilder merged = new StringBuilder(prefix).append(suffix);
            if (merged.length() == 0) {
               return prefix;
            }

            int uIndex = RANDOM.nextInt(merged.length() + 1);
            int nIndex = RANDOM.nextInt(merged.length() + 1);
            if (uIndex < nIndex) {
               merged.insert(nIndex, (int)RANDOM.nextInt(100));
               merged.insert(uIndex, "_");
            } else {
               merged.insert(uIndex, "_");
               merged.insert(nIndex, (int)RANDOM.nextInt(100));
            }

            return merged.toString();
         default:
            return prefix + suffix;
      }
   }

   private static String applyCaseAndLeet(String username) {
      if (username != null && !username.isEmpty()) {
         double numberChance = 0.125;
         double upperChance = 0.25;
         char[] chars = username.toCharArray();

         for (int i = 0; i < chars.length; i++) {
            char c = chars[i];
            if (Character.isLetter(c) && (i == 0 || chars[i - 1] == '_' || Character.isDigit(chars[i - 1])) && RANDOM.nextDouble() < upperChance) {
               chars[i] = Character.toUpperCase(c);
            } else {
               char lower = Character.toLowerCase(c);
               char replacement = leetReplacement(lower);
               if (replacement != lower && RANDOM.nextDouble() < numberChance) {
                  chars[i] = replacement;
                  numberChance *= 0.5;
               }
            }
         }

         return new String(chars);
      } else {
         return "";
      }
   }

   private static char leetReplacement(char c) {
      switch (c) {
         case 'a':
            return '4';
         case 'b':
         case 'c':
         case 'd':
         case 'f':
         case 'g':
         case 'h':
         case 'j':
         case 'k':
         case 'l':
         case 'm':
         case 'n':
         case 'p':
         case 'q':
         case 'r':
         default:
            return c;
         case 'e':
            return '3';
         case 'i':
            return '1';
         case 'o':
            return '0';
         case 's':
            return '5';
         case 't':
            return '7';
      }
   }

   private static String sanitize(String value) {
      StringBuilder clean = new StringBuilder(value.length());

      for (int i = 0; i < value.length(); i++) {
         char c = value.charAt(i);
         if (c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_') {
            clean.append(c);
         }
      }

      return clean.toString();
   }
}
