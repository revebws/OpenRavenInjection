package io.github.raveninjection.client.alt;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.util.Session;

public final class TokenAuth {
   private static final Pattern UUID_PATTERN = Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");
   private static final Pattern UUID_COMPACT_PATTERN = Pattern.compile("^[0-9a-fA-F]{32}$");
   private static final Pattern KEYED_TOKEN_PATTERN = Pattern.compile("(?:Accesstoken|Mctoken)\\s*:\\s*([a-zA-Z0-9\\-_\\.]+)", 2);
   private static final Pattern KEYED_NAME_PATTERN = Pattern.compile("McName\\s*:\\s*([a-zA-Z0-9_]{3,16})", 2);
   private static final Pattern FULL_EXTRACTION_PATTERN = Pattern.compile(
      "(?:.*?)?(?:Accesstoken|accesstoken|Mctoken|mctoken):([a-zA-Z0-9\\-_\\.]+)(?:\\s*\\|McName:([a-zA-Z0-9_]+))?(?:\\s*\\|([a-zA-Z0-9_]+))?(?:\\s*\\|([0-9a-fA-F-]{32,36}))?|([a-zA-Z0-9\\-_\\.]+)\\|([a-zA-Z0-9_]+)\\|?([0-9a-fA-F-]{32,36})?",
      34
   );
   private static final Pattern JWT_TOKEN_PATTERN = Pattern.compile("eyJ[a-zA-Z0-9_-]*\\.eyJ[a-zA-Z0-9_-]*\\.[a-zA-Z0-9_-]*");
   private static final Pattern TOKEN_LIKE_PATTERN = Pattern.compile("[a-zA-Z0-9\\-_]{20,}(?:\\.[a-zA-Z0-9\\-_]+){2,}|[a-zA-Z0-9\\-_]{100,}");

   private TokenAuth() {
   }

   public static List<TokenAuth.Entry> extractEntries(String fullInput) {
      List<TokenAuth.Entry> entries = new ArrayList<>();
      if (fullInput != null && !fullInput.trim().isEmpty()) {
         String cleaned = fullInput.trim();
         if (cleaned.regionMatches(true, 0, "Bearer ", 0, 7)) {
            cleaned = cleaned.substring(7).trim();
         }

         Set<String> seenTokens = new LinkedHashSet<>();
         String[] lines = cleaned.split("[\\r\\n]+");

         for (String rawLine : lines) {
            String line = rawLine.trim();
            if (!line.isEmpty()) {
               if (line.regionMatches(true, 0, "Bearer ", 0, 7)) {
                  line = line.substring(7).trim();
               }

               String lower = line.toLowerCase(Locale.ROOT);
               boolean structured = lower.contains("mcname:") || lower.contains("accesstoken:") || lower.contains("mctoken:");
               if (structured) {
                  TokenAuth.Entry parsed = parseStructuredEntry(line);
                  if (parsed != null && seenTokens.add(parsed.token)) {
                     entries.add(parsed);
                     continue;
                  }
               }

               if (line.contains("|")) {
                  TokenAuth.Entry piped = parsePipeEntry(line);
                  if (piped != null && seenTokens.add(piped.token)) {
                     entries.add(piped);
                     continue;
                  }
               }

               Matcher lineJwt = JWT_TOKEN_PATTERN.matcher(line);

               boolean matchedJwt;
               for (matchedJwt = false; lineJwt.find(); matchedJwt = true) {
                  String token = lineJwt.group();
                  if (seenTokens.add(token)) {
                     entries.add(new TokenAuth.Entry(token, null, null));
                  }
               }

               if (!matchedJwt && TOKEN_LIKE_PATTERN.matcher(line).matches() && seenTokens.add(line)) {
                  entries.add(new TokenAuth.Entry(line, null, null));
               }
            }
         }

         Matcher globalJwt = JWT_TOKEN_PATTERN.matcher(cleaned);

         while (globalJwt.find()) {
            String token = globalJwt.group();
            if (seenTokens.add(token)) {
               entries.add(new TokenAuth.Entry(token, null, null));
            }
         }

         Matcher blockMatcher = FULL_EXTRACTION_PATTERN.matcher(cleaned);

         while (blockMatcher.find()) {
            if (blockMatcher.group(1) != null || blockMatcher.group(5) != null) {
               TokenAuth.Entry parsed = parseStructuredEntry(blockMatcher.group(0).trim());
               if (parsed != null && seenTokens.add(parsed.token)) {
                  entries.add(parsed);
               }
            }
         }

         if (entries.isEmpty()) {
            String collapsed = cleaned.replaceAll("[\\r\\n]+", "");
            if (TOKEN_LIKE_PATTERN.matcher(collapsed).matches() && seenTokens.add(collapsed)) {
               entries.add(new TokenAuth.Entry(collapsed, null, null));
            }
         }

         return entries;
      } else {
         return entries;
      }
   }

   private static TokenAuth.Entry parsePipeEntry(String line) {
      String[] parts = line.split("\\|");
      String token = null;
      String username = null;
      String uuid = null;

      for (String rawPart : parts) {
         String part = rawPart.trim();
         if (!part.isEmpty()) {
            if (JWT_TOKEN_PATTERN.matcher(part).matches() || TOKEN_LIKE_PATTERN.matcher(part).matches()) {
               token = part;
            } else if (isValidUuid(part)) {
               uuid = part;
            } else if (part.matches("[A-Za-z0-9_]{3,16}") && username == null) {
               username = part;
            } else if (token == null && part.matches("[a-zA-Z0-9\\-_\\.]{20,}")) {
               token = part;
            }
         }
      }

      return token != null && token.length() >= 20 ? new TokenAuth.Entry(token, username, uuid) : null;
   }

   private static TokenAuth.Entry parseStructuredEntry(String entryText) {
      if (entryText != null && !entryText.isEmpty()) {
         String token = null;
         String username = null;
         String uuid = null;
         Matcher jwtMatcher = JWT_TOKEN_PATTERN.matcher(entryText);
         if (jwtMatcher.find()) {
            token = jwtMatcher.group();
         }

         if (token == null) {
            Matcher keyedToken = KEYED_TOKEN_PATTERN.matcher(entryText);
            if (keyedToken.find()) {
               token = keyedToken.group(1);
            }
         }

         Matcher keyedName = KEYED_NAME_PATTERN.matcher(entryText);
         if (keyedName.find()) {
            username = keyedName.group(1);
         }

         for (String rawSegment : entryText.split("[|\\s]+")) {
            String segment = rawSegment.trim();
            if (!segment.isEmpty()) {
               if (isValidUuid(segment)) {
                  if (uuid == null) {
                     uuid = segment;
                  }
               } else if (token != null || !JWT_TOKEN_PATTERN.matcher(segment).matches() && !TOKEN_LIKE_PATTERN.matcher(segment).matches()) {
                  if (username == null && !segment.contains(":") && segment.matches("[A-Za-z0-9_]{3,16}")) {
                     username = segment;
                  }
               } else {
                  token = segment;
               }
            }
         }

         return token != null && (token.length() >= 20 || token.contains(".")) ? new TokenAuth.Entry(token, username, uuid) : null;
      } else {
         return null;
      }
   }

   private static boolean isValidUuid(String value) {
      return value != null && (UUID_PATTERN.matcher(value).matches() || UUID_COMPACT_PATTERN.matcher(value).matches());
   }

   public static AltAccount authenticate(TokenAuth.Entry entry, MicrosoftAuth.Progress progress) throws IOException {
      if (entry == null || entry.token == null || entry.token.trim().isEmpty()) {
         throw new MicrosoftAuth.AuthException("Access token cannot be empty.");
      }

      if (entry.username != null && !entry.username.isEmpty() && entry.uuid != null && !entry.uuid.isEmpty()) {
         Session direct = MicrosoftAuth.createDirectSession(entry.token, entry.username, entry.uuid);
         return new AltAccount(AccountType.TOKEN, direct.getUsername(), direct.getPlayerID(), direct.getToken(), null, null, 0L, System.currentTimeMillis());
      }

      if (progress != null) {
         progress.update("Checking Minecraft access token...");
      }

      MicrosoftAuth.AccessTokenCheck check = MicrosoftAuth.checkAccessToken(entry.token);
      if (check.isValid()) {
         Session session = check.getSession();
         return new AltAccount(AccountType.TOKEN, session.getUsername(), session.getPlayerID(), session.getToken(), null, null, 0L, System.currentTimeMillis());
      } else {
         throw new MicrosoftAuth.AuthException(check.getMessage() != null ? check.getMessage() : "Unable to verify Minecraft access token.");
      }
   }

   public static final class Entry {
      public final String token;
      public final String username;
      public final String uuid;

      public Entry(String token, String username, String uuid) {
         this.token = token;
         this.username = username;
         this.uuid = uuid;
      }
   }
}
