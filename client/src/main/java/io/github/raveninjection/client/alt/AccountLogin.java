package io.github.raveninjection.client.alt;

import io.github.raveninjection.client.alt.MicrosoftAuth.AccessTokenCheck;
import io.github.raveninjection.client.alt.MicrosoftAuth.AuthException;
import io.github.raveninjection.client.alt.MicrosoftAuth.Progress;
import io.github.raveninjection.client.alt.MicrosoftAuth.Result;
import java.io.IOException;
import net.minecraft.util.Session;

public final class AccountLogin {
   private AccountLogin() {
   }

   public static AltAccount login(AltAccount account, Progress progress) throws IOException {
      if (account == null) {
         throw new AuthException("No account selected.");
      }

      if (account.isOffline()) {
         AltAccount updated = CrackedAuth.login(account.name);
         if (updated == null) {
            throw new AuthException("Invalid offline username.");
         } else {
            return updated;
         }
      } else {
         if (account.accessToken != null && !account.accessToken.trim().isEmpty()) {
            if (progress != null) {
               progress.update("Checking Minecraft session (" + account.name + ")...");
            }

            AccessTokenCheck check = MicrosoftAuth.checkAccessToken(account.accessToken);
            if (check.isValid()) {
               Session session = check.getSession();
               SessionManager.set(session);
               return AltAccounts.upsert(
                  account.type, session.getUsername(), session.getPlayerID(), session.getToken(), account.refreshToken, account.oauthClientId
               );
            }

            if (check.isTransient()) {
               throw new AuthException(check.getMessage() != null ? check.getMessage() : "Unable to contact Minecraft services right now.");
            }
         }

         if (account.type == AccountType.COOKIE) {
            if (account.refreshToken != null && !account.refreshToken.trim().isEmpty()) {
               AltAccount refreshed = CookieAuth.loginWithStoredCookies(account.refreshToken, progress);
               SessionManager.set(new Session(refreshed.name, refreshed.uuid, refreshed.accessToken, "mojang"));
               return AltAccounts.upsert(AccountType.COOKIE, refreshed.name, refreshed.uuid, refreshed.accessToken, refreshed.refreshToken, null);
            } else {
               throw new AuthException("No saved cookie data for " + account.name + ".");
            }
         } else if (account.type == AccountType.REFRESH) {
            if (account.refreshToken != null && !account.refreshToken.trim().isEmpty()) {
               AltAccount refreshed = RefreshTokenAuth.authenticate(account.refreshToken, progress);
               SessionManager.set(new Session(refreshed.name, refreshed.uuid, refreshed.accessToken, "mojang"));
               return AltAccounts.upsert(
                  AccountType.REFRESH, refreshed.name, refreshed.uuid, refreshed.accessToken, refreshed.refreshToken, refreshed.oauthClientId
               );
            } else {
               throw new AuthException("No refresh token saved for " + account.name + ".");
            }
         } else if (account.type == AccountType.MICROSOFT && account.refreshToken != null && !account.refreshToken.trim().isEmpty()) {
            Result result = MicrosoftAuth.refresh(account.refreshToken, account.oauthClientId, progress);
            SessionManager.set(new Session(result.name(), result.uuid(), result.accessToken(), "mojang"));
            return AltAccounts.upsert(AccountType.MICROSOFT, result.name(), result.uuid(), result.accessToken(), result.refreshToken(), result.oauthClientId());
         } else {
            throw new AuthException("Session token expired for " + account.name + ". Add a new token.");
         }
      }
   }
}
