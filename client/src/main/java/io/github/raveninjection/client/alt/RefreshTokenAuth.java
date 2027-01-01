package io.github.raveninjection.client.alt;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class RefreshTokenAuth {
   private static final Pattern MICROSOFT_REFRESH_TOKEN = Pattern.compile("M\\.C[A-Za-z0-9._!*$\\-]+");

   private RefreshTokenAuth() {
   }

   public static List<String> extractRefreshTokens(String input) {
      List<String> tokens = new ArrayList<>();
      if (input == null) {
         return tokens;
      }

      String normalized = input.trim();
      if (normalized.isEmpty()) {
         return tokens;
      }

      for (String line : normalized.split("[\\r\\n]+")) {
         String trimmed = stripPrefix(line.trim());
         if (!trimmed.isEmpty()) {
            Matcher matcher = MICROSOFT_REFRESH_TOKEN.matcher(trimmed);

            while (matcher.find()) {
               String token = matcher.group();
               if (token.length() >= 50 && !tokens.contains(token)) {
                  tokens.add(token);
               }
            }
         }
      }

      if (!tokens.isEmpty()) {
         return tokens;
      }

      String body = stripPrefix(normalized);
      String collapsed = body.replaceAll("\\s+", "");
      Matcher matcher = MICROSOFT_REFRESH_TOKEN.matcher(collapsed);

      while (matcher.find()) {
         String token = matcher.group();
         if (token.length() >= 50 && !tokens.contains(token)) {
            tokens.add(token);
         }
      }

      return tokens;
   }

   private static String stripPrefix(String text) {
      return text.toLowerCase(Locale.ROOT).startsWith("refreshtoken:") ? text.substring(text.indexOf(58) + 1).trim() : text;
   }

   public static AltAccount authenticate(String refreshToken, MicrosoftAuth.Progress progress) throws IOException {
      if (refreshToken != null && !refreshToken.trim().isEmpty()) {
         String trimmed = refreshToken.trim();

         MicrosoftAuth.Result result;
         try {
            result = MicrosoftAuth.refresh(trimmed, "00000000402b5328", progress);
         } catch (IOException legacyFailure) {
            String message = legacyFailure.getMessage() == null ? "" : legacyFailure.getMessage().toLowerCase(Locale.ROOT);
            if (!message.contains("different app") && !message.contains("invalid or expired")) {
               throw legacyFailure;
            }

            result = MicrosoftAuth.refresh(trimmed, "8112e52c-0e69-4db2-8988-a49b528d4e4b", progress);
         }

         return new AltAccount(
            AccountType.REFRESH,
            result.name(),
            result.uuid(),
            result.accessToken(),
            result.refreshToken(),
            result.oauthClientId(),
            0L,
            System.currentTimeMillis()
         );
      } else {
         throw new MicrosoftAuth.AuthException("Refresh token cannot be empty.");
      }
   }
}
