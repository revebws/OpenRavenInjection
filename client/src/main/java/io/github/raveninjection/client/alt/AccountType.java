package io.github.raveninjection.client.alt;

import java.util.Locale;

public enum AccountType {
   MICROSOFT("Microsoft"),
   COOKIE("Cookie"),
   REFRESH("Refresh"),
   TOKEN("Token"),
   OFFLINE("Offline");

   private final String label;

   AccountType(String label) {
      this.label = label;
   }

   public String label() {
      return this.label;
   }

   public static AccountType parse(String raw) {
      if (raw == null) {
         return null;
      }

      String normalized = raw.trim().toUpperCase(Locale.ROOT);
      if ("CRACKED".equals(normalized)) {
         return OFFLINE;
      }

      for (AccountType value : values()) {
         if (value.name().equals(normalized)) {
            return value;
         }
      }

      return null;
   }
}
