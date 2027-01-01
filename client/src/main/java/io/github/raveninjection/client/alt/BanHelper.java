package io.github.raveninjection.client.alt;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;

public final class BanHelper {
   private static final Pattern COLOR_CODE = Pattern.compile("§.");
   private static final Pattern DURATION_PART = Pattern.compile("(\\d+)([dhms])", 2);
   private static final Pattern TEMP_BAN = Pattern.compile("(?:temporarily banned|temporarily blocked) for\\s+(.+?)\\s+from this server", 2);

   private BanHelper() {
   }

   public static Long parseDisconnectMessage(String message) {
      if (message != null && !message.isEmpty()) {
         String firstBlock = message.split("\\n\\n")[0].trim();
         if (!firstBlock.equals("§r§cYou are permanently banned from this server!") && !firstBlock.equals("§r§cYour account has been blocked.")) {
            if (firstBlock.matches("§r§cYou are temporarily banned for §r§f.*§r§c from this server!")
               || firstBlock.matches("§r§cYour account is temporarily blocked for §r§f.*§r§c from this server!")) {
               Long endTime = parseDurationEndTime(StringUtils.substringBetween(firstBlock, "§r§f", "§r§c"));
               if (endTime != null) {
                  return endTime;
               }
            }

            String strippedFormatted = stripColorCodes(firstBlock).trim();
            Long fromFormatted = parsePlainBanMessage(strippedFormatted);
            if (fromFormatted != null) {
               return fromFormatted;
            }

            String duration = StringUtils.substringBetween(firstBlock, "§f", "§c");
            if (duration == null) {
               duration = StringUtils.substringBetween(firstBlock, "§r§f", "§r§c");
            }

            if (duration != null) {
               Long endTime = parseDurationEndTime(duration);
               if (endTime != null && looksLikeTempBan(strippedFormatted)) {
                  return endTime;
               }
            }

            return parsePlainBanMessage(stripColorCodes(message.split("\\n")[0]).trim());
         } else {
            return -1L;
         }
      } else {
         return null;
      }
   }

   private static boolean looksLikeTempBan(String text) {
      String lower = text.toLowerCase(Locale.ROOT);
      return lower.contains("temporarily banned") || lower.contains("temporarily blocked");
   }

   private static Long parsePlainBanMessage(String text) {
      if (text != null && !text.isEmpty()) {
         String lower = text.toLowerCase(Locale.ROOT);
         if (!lower.contains("permanently banned from this server") && !lower.contains("your account has been blocked")) {
            Matcher tempBan = TEMP_BAN.matcher(text);
            return tempBan.find() ? parseDurationEndTime(tempBan.group(1)) : null;
         } else {
            return -1L;
         }
      } else {
         return null;
      }
   }

   public static boolean isPermanent(long unbanTime) {
      return unbanTime < 0L;
   }

   public static boolean isBanned(long unbanTime) {
      return unbanTime < 0L || unbanTime > System.currentTimeMillis();
   }

   public static String formatShortStatus(long unbanTime) {
      if (unbanTime < 0L) {
         return "Perm";
      } else {
         long now = System.currentTimeMillis();
         if (unbanTime != 0L && unbanTime > now) {
            long diff = unbanTime - now;
            long s = diff / 1000L % 60L;
            long m = diff / 60000L % 60L;
            long h = diff / 3600000L % 24L;
            long d = diff / 86400000L;
            String formatted = String.format(
                  "%s%s%s%s",
                  d > 0L ? String.format("%dd", d) : "",
                  h > 0L ? String.format(" %dh", h) : "",
                  m > 0L ? String.format(" %dm", m) : "",
                  s > 0L ? String.format(" %ds", s) : ""
               )
               .trim();
            return formatted.isEmpty() ? "Clean" : formatted;
         } else {
            return "Clean";
         }
      }
   }

   public static String stripColorCodes(String text) {
      return text == null ? "" : COLOR_CODE.matcher(text).replaceAll("");
   }

   public static Long parseDurationEndTime(String durationText) {
      if (durationText != null && !durationText.trim().isEmpty()) {
         long endTime = System.currentTimeMillis();
         boolean found = false;
         Matcher matcher = DURATION_PART.matcher(stripColorCodes(durationText));

         while (matcher.find()) {
            found = true;
            long value = Long.parseLong(matcher.group(1));
            switch (matcher.group(2).toLowerCase(Locale.ROOT)) {
               case "d":
                  endTime += value * 86400000L;
                  break;
               case "h":
                  endTime += value * 3600000L;
                  break;
               case "m":
                  endTime += value * 60000L;
                  break;
               case "s":
                  endTime += value * 1000L;
            }
         }

         return found ? endTime : null;
      } else {
         return null;
      }
   }
}
