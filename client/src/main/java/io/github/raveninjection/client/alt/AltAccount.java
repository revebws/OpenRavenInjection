package io.github.raveninjection.client.alt;

import java.util.Locale;

public final class AltAccount {
   public AccountType type;
   public String name;
   public String uuid;
   public String accessToken;
   public String refreshToken;
   public String oauthClientId;
   public long unban;
   public long lastUsed;

   public AltAccount(AccountType type, String name, String uuid, long unban, long lastUsed) {
      this.type = type;
      this.name = name == null ? "" : name;
      this.uuid = normalizeUuid(uuid);
      this.unban = unban;
      this.lastUsed = lastUsed;
   }

   public AltAccount(AccountType type, String name, String uuid, String accessToken, String refreshToken, String oauthClientId, long unban, long lastUsed) {
      this(type, name, uuid, unban, lastUsed);
      this.accessToken = accessToken;
      this.refreshToken = refreshToken;
      this.oauthClientId = oauthClientId;
   }

   public boolean isOffline() {
      return this.type == AccountType.OFFLINE;
   }

   public String label() {
      if (this.type == null) {
         return "Unknown";
      } else {
         return this.type == AccountType.MICROSOFT
               && (this.refreshToken == null || this.refreshToken.isEmpty())
               && this.accessToken != null
               && !this.accessToken.isEmpty()
            ? AccountType.TOKEN.label()
            : this.type.label();
      }
   }

   public String normalizedUuid() {
      return normalizeUuid(this.uuid);
   }

   public static String normalizeUuid(String raw) {
      return raw == null ? "" : raw.replace("-", "").toLowerCase(Locale.ROOT);
   }
}
