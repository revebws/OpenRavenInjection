package io.github.raveninjection.client.alt;

import net.minecraft.util.Session;

public final class CrackedAuth {
   private CrackedAuth() {
   }

   public static AltAccount login(String username) {
      if (username == null) {
         return null;
      }

      String trimmed = username.trim();
      if (!AltAccounts.validOfflineName(trimmed)) {
         return null;
      }

      String uuid = AltAccounts.offlineUuid(trimmed);
      SessionManager.set(new Session(trimmed, uuid, "0", "legacy"));
      return AltAccounts.upsert(AccountType.OFFLINE, trimmed, uuid, null, null, null);
   }
}
