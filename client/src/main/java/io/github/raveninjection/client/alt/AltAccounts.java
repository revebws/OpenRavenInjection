package io.github.raveninjection.client.alt;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.raveninjection.client.runtime.ClientPaths;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.util.Session;

public final class AltAccounts {
   private static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   private static final List<AltAccount> accounts = new ArrayList<>();
   private static boolean loaded;

   private AltAccounts() {
   }

   private static Path file() {
      return ClientPaths.root().resolve("alts.json");
   }

   public static synchronized List<AltAccount> list() {
      load();
      return Collections.unmodifiableList(new ArrayList<>(accounts));
   }

   private static void load() {
      if (!loaded) {
         loaded = true;
         Path path = file();
         if (Files.isRegularFile(path)) {
            try {
               String raw = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
               accounts.clear();
               accounts.addAll(parseJson(raw));
            } catch (IOException | RuntimeException failure) {
               System.err.println("[RavenInjection] Could not read alts.json: " + failure);
            }
         }
      }
   }

   public static List<AltAccount> parseJson(String raw) {
      List<AltAccount> parsed = new ArrayList<>();
      if (raw != null && !raw.trim().isEmpty()) {
         JsonElement root = new JsonParser().parse(raw);
         JsonArray array;
         if (root.isJsonArray()) {
            array = root.getAsJsonArray();
         } else {
            if (!root.isJsonObject() || !root.getAsJsonObject().has("accounts")) {
               return parsed;
            }

            array = root.getAsJsonObject().getAsJsonArray("accounts");
         }

         for (JsonElement element : array) {
            if (element.isJsonObject()) {
               JsonObject value = element.getAsJsonObject();
               AccountType type = AccountType.parse(text(value, "type"));
               if (type != null) {
                  boolean legacyAccountManagerFormat = !value.has("name") && value.has("username");
                  String name = text(value, "name");
                  if (name == null) {
                     name = text(value, "username");
                  }

                  String uuid = text(value, "uuid");
                  if (name != null) {
                     String refreshToken = text(value, "refreshToken");
                     String oauthClientId = text(value, "oauthClientId");
                     String accessToken = text(value, "accessToken");
                     if (type == AccountType.MICROSOFT) {
                        if ((refreshToken == null || refreshToken.isEmpty()) && accessToken != null && !accessToken.isEmpty()) {
                           type = AccountType.TOKEN;
                        } else if ("00000000402b5328".equals(oauthClientId)) {
                           type = AccountType.REFRESH;
                        }
                     }

                     if (oauthClientId == null || oauthClientId.isEmpty()) {
                        if (type == AccountType.REFRESH) {
                           oauthClientId = "00000000402b5328";
                        } else if (type == AccountType.MICROSOFT) {
                           String inferred = inferClientIdFromJwt(accessToken);
                           if (inferred != null) {
                              oauthClientId = inferred;
                           } else if (legacyAccountManagerFormat) {
                              oauthClientId = "42a60a84-599d-44b2-a7c6-b00cdef1d6a2";
                           }
                        }
                     }

                     if (uuid == null || uuid.isEmpty()) {
                        uuid = type == AccountType.OFFLINE ? offlineUuid(name) : "";
                     }

                     long unban = value.has("unban") && !value.get("unban").isJsonNull() ? value.get("unban").getAsLong() : 0L;
                     long lastUsed = value.has("lastUsed") && !value.get("lastUsed").isJsonNull() ? value.get("lastUsed").getAsLong() : 0L;
                     parsed.add(new AltAccount(type, name, uuid, accessToken, refreshToken, oauthClientId, unban, lastUsed));
                  }
               }
            }
         }

         return parsed;
      } else {
         return parsed;
      }
   }

   private static String inferClientIdFromJwt(String accessToken) {
      if (accessToken != null && !accessToken.isEmpty()) {
         String[] parts = accessToken.split("\\.");
         if (parts.length < 2) {
            return null;
         }

         try {
            byte[] decoded = Base64.getUrlDecoder().decode(parts[1]);
            JsonElement element = new JsonParser().parse(new String(decoded, StandardCharsets.UTF_8));
            if (!element.isJsonObject()) {
               return null;
            }

            String aid = text(element.getAsJsonObject(), "aid");
            if (aid == null) {
               return null;
            }

            if ("42a60a84-599d-44b2-a7c6-b00cdef1d6a2".equalsIgnoreCase(aid)) {
               return "42a60a84-599d-44b2-a7c6-b00cdef1d6a2";
            }

            if ("00000000-0000-0000-0000-0000402b5328".equalsIgnoreCase(aid)) {
               return "00000000402b5328";
            }
         } catch (RuntimeException exception) {
         }

         return null;
      } else {
         return null;
      }
   }

   public static String serializeJson(List<AltAccount> items) {
      JsonArray array = new JsonArray();

      for (AltAccount account : items) {
         JsonObject value = new JsonObject();
         value.addProperty("type", account.type.name().toLowerCase(Locale.ROOT));
         value.addProperty("name", account.name);
         value.addProperty("uuid", account.uuid);
         if (account.accessToken != null) {
            value.addProperty("accessToken", account.accessToken);
         }

         if (account.refreshToken != null) {
            value.addProperty("refreshToken", account.refreshToken);
         }

         if (account.oauthClientId != null) {
            value.addProperty("oauthClientId", account.oauthClientId);
         }

         value.addProperty("unban", account.unban);
         value.addProperty("lastUsed", account.lastUsed);
         array.add(value);
      }

      JsonObject root = new JsonObject();
      root.addProperty("version", 2);
      root.add("accounts", array);
      return PRETTY_GSON.toJson(root);
   }

   private static String text(JsonObject value, String key) {
      JsonElement element = value.get(key);
      return element != null && !element.isJsonNull() ? element.getAsString() : null;
   }

   public static synchronized void save() {
      load();
      Path path = file();
      Path temporary = path.resolveSibling("alts.json.tmp");

      try {
         if (path.getParent() != null) {
            Files.createDirectories(path.getParent());
         }

         Files.write(temporary, serializeJson(accounts).getBytes(StandardCharsets.UTF_8));

         try {
            Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
         } catch (IOException atomicUnsupported) {
            Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
         }
      } catch (IOException failure) {
         System.err.println("[RavenInjection] Could not save alts.json: " + failure);
      }
   }

   public static synchronized AltAccount upsert(AccountType type, String name, String uuid, String accessToken, String refreshToken, String oauthClientId) {
      load();
      String id = AltAccount.normalizeUuid(uuid);
      AltAccount account = null;

      for (AltAccount existing : accounts) {
         if (type == AccountType.OFFLINE) {
            if (existing.isOffline() && existing.name.equalsIgnoreCase(name)) {
               account = existing;
               break;
            }
         } else if (!existing.isOffline()) {
            boolean sameUuid = !id.isEmpty() && id.equals(existing.normalizedUuid());
            boolean sameRefresh = refreshToken != null && !refreshToken.isEmpty() && refreshToken.equals(existing.refreshToken);
            boolean sameAccess = accessToken != null && !accessToken.isEmpty() && accessToken.equals(existing.accessToken);
            if (sameUuid || sameRefresh || sameAccess) {
               account = existing;
               break;
            }
         }
      }

      if (account == null) {
         account = new AltAccount(type, name, id, 0L, 0L);
         accounts.add(0, account);
      } else {
         account.type = type;
         account.name = name;
         if (!id.isEmpty()) {
            account.uuid = id;
         }
      }

      if (accessToken != null && !accessToken.isEmpty()) {
         account.accessToken = accessToken;
      } else if (type == AccountType.OFFLINE) {
         account.accessToken = null;
      }

      if (refreshToken != null && !refreshToken.isEmpty()) {
         account.refreshToken = refreshToken;
      } else if (type == AccountType.OFFLINE || type == AccountType.TOKEN) {
         account.refreshToken = null;
      }

      account.oauthClientId = oauthClientId;
      account.lastUsed = System.currentTimeMillis();
      save();
      return account;
   }

   public static synchronized void remove(AltAccount account) {
      load();
      if (accounts.remove(account)) {
         save();
      }
   }

   public static synchronized void removeAt(int index) {
      load();
      if (index >= 0 && index < accounts.size()) {
         accounts.remove(index);
         save();
      }
   }

   public static synchronized boolean swap(int first, int second) {
      load();
      if (first >= 0 && second >= 0 && first < accounts.size() && second < accounts.size() && first != second) {
         Collections.swap(accounts, first, second);
         save();
         return true;
      } else {
         return false;
      }
   }

   public static synchronized boolean updateBanForUsername(String username, long unban) {
      if (username != null && !username.isEmpty()) {
         load();
         boolean changed = false;

         for (AltAccount account : accounts) {
            if (username.equalsIgnoreCase(account.name) && account.unban != unban) {
               account.unban = unban;
               changed = true;
            }
         }

         if (changed) {
            save();
         }

         return changed;
      } else {
         return false;
      }
   }

   public static synchronized boolean clearBanForUsername(String username) {
      if (username != null && !username.isEmpty()) {
         load();
         boolean changed = false;

         for (AltAccount account : accounts) {
            if (username.equalsIgnoreCase(account.name) && account.unban != 0L) {
               account.unban = 0L;
               changed = true;
            }
         }

         if (changed) {
            save();
         }

         return changed;
      } else {
         return false;
      }
   }

   public static String offlineUuid(String name) {
      return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
   }

   public static boolean validOfflineName(String name) {
      return name != null && name.matches("[A-Za-z0-9_]{3,16}");
   }

   public static boolean active(AltAccount account) {
      Session session = SessionManager.get();
      if (session == null || account == null) {
         return false;
      } else if (!account.isOffline()) {
         String sessionId = AltAccount.normalizeUuid(session.getPlayerID());
         return !account.normalizedUuid().isEmpty() && !sessionId.isEmpty() && account.normalizedUuid().equals(sessionId)
            ? true
            : account.name.equalsIgnoreCase(session.getUsername()) && "mojang".equalsIgnoreCase(String.valueOf(session.getSessionType()));
      } else {
         return account.name.equalsIgnoreCase(session.getUsername()) && !"mojang".equalsIgnoreCase(String.valueOf(session.getSessionType()));
      }
   }
}
