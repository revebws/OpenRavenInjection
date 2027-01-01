package keystrokesmod.module.impl.minigames.opsec;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;

public final class OpsecStore {
   private static final int SCHEMA_VERSION = 1;
   private final Map<String, OpsecStore.Account> accounts = new LinkedHashMap<>();
   private final File file;

   public OpsecStore(File file) {
      this.file = file;
      this.load();
   }

   public synchronized OpsecStore.Account account(UUID uuid) {
      OpsecStore.Account account2 = this.accounts.get(key(uuid));
      return account2 == null ? null : account2.copy();
   }

   public synchronized boolean markDirty(UUID uuid, List<String> list) {
      if (uuid == null) {
         return false;
      }

      String text = key(uuid);
      OpsecStore.Account account = this.accounts.get(text);
      OpsecStore.Account account2 = account == null ? new OpsecStore.Account() : account.copy();
      account2.dirty = true;
      account2.recoveryLayout = QuickBuyLayout.copy(list);
      this.accounts.put(text, account2);
      return this.saveOrRestore(text, account);
   }

   public synchronized boolean clearDirty(UUID uuid) {
      String text = key(uuid);
      OpsecStore.Account account = this.accounts.get(text);
      if (account == null) {
         return false;
      }

      OpsecStore.Account account2 = account.copy();
      account2.dirty = false;
      account2.recoveryLayout = Collections.emptyList();
      this.accounts.put(text, account2);
      return this.saveOrRestore(text, account);
   }

   public synchronized boolean markVerified(UUID uuid, String text, List<String> list, List<String> list2) {
      if (uuid == null) {
         return false;
      }

      String text2 = key(uuid);
      OpsecStore.Account account = this.accounts.get(text2);
      OpsecStore.Account account2 = account == null ? new OpsecStore.Account() : account.copy();
      account2.sourceUsername = text == null ? "" : text.trim();
      account2.desired = QuickBuyLayout.copy(list);
      account2.randomized = QuickBuyLayout.copy(list2);
      account2.verifiedAt = System.currentTimeMillis();
      account2.dirty = false;
      account2.recoveryLayout = Collections.emptyList();
      this.accounts.put(text2, account2);
      return this.saveOrRestore(text2, account);
   }

   private void load() {
      if (this.file.isFile()) {
         try (BufferedReader bufferedReader = Files.newBufferedReader(this.file.toPath(), StandardCharsets.UTF_8)) {
            JsonObject jsonObject = new JsonParser().parse(bufferedReader).getAsJsonObject();
            if (jsonObject.has("schemaVersion") && jsonObject.get("schemaVersion").getAsInt() == 1 && jsonObject.has("accounts") && jsonObject.get("accounts").isJsonObject()) {
               for (Entry entry : jsonObject.getAsJsonObject("accounts").entrySet()) {
                  if (((JsonElement)entry.getValue()).isJsonObject()) {
                     JsonObject asJsonObject = ((JsonElement)entry.getValue()).getAsJsonObject();
                     OpsecStore.Account account = new OpsecStore.Account();
                     account.sourceUsername = string(asJsonObject, "sourceUsername");
                     account.desired = list(asJsonObject, "desired");
                     account.randomized = list(asJsonObject, "randomized");
                     account.recoveryLayout = list(asJsonObject, "recoveryLayout");
                     account.dirty = bool(asJsonObject, "dirty");
                     account.verifiedAt = number(asJsonObject, "verifiedAt");
                     this.accounts.put((String)entry.getKey(), account);
                  }
               }
            }
         } catch (Exception exception) {
         }
      }
   }

   private boolean saveOrRestore(String text, OpsecStore.Account account) {
      if (this.save()) {
         return true;
      }

      if (account == null) {
         this.accounts.remove(text);
      } else {
         this.accounts.put(text, account);
      }

      return false;
   }

   private boolean save() {
      File parentFile = this.file.getParentFile();
      if (parentFile != null && !parentFile.exists() && !parentFile.mkdirs()) {
         return false;
      }

      JsonObject jsonObject = new JsonObject();
      jsonObject.addProperty("schemaVersion", 1);
      JsonObject jsonObject2 = new JsonObject();

      for (Entry entry : this.accounts.entrySet()) {
         OpsecStore.Account value = (OpsecStore.Account)entry.getValue();
         JsonObject jsonObject3 = new JsonObject();
         jsonObject3.addProperty("sourceUsername", value.sourceUsername);
         jsonObject3.add("desired", array(value.desired));
         jsonObject3.add("randomized", array(value.randomized));
         jsonObject3.addProperty("verifiedAt", value.verifiedAt);
         jsonObject3.addProperty("dirty", value.dirty);
         jsonObject3.add("recoveryLayout", array(value.recoveryLayout));
         jsonObject2.add((String)entry.getKey(), jsonObject3);
      }

      jsonObject.add("accounts", jsonObject2);
      File file2 = new File(parentFile, this.file.getName() + ".tmp");

      try (BufferedWriter bufferedWriter = Files.newBufferedWriter(file2.toPath(), StandardCharsets.UTF_8)) {
         new GsonBuilder().setPrettyPrinting().create().toJson(jsonObject, bufferedWriter);
      } catch (Exception exception) {
         return false;
      }

      try {
         Files.move(file2.toPath(), this.file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
         return true;
      } catch (Exception exception2) {
         try {
            Files.move(file2.toPath(), this.file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return true;
         } catch (Exception exception3) {
            return false;
         }
      }
   }

   private static JsonArray array(List<String> list) {
      JsonArray jsonArray = new JsonArray();
      if (list != null) {
         for (String text : list) {
            jsonArray.add(text);
         }
      }

      return jsonArray;
   }

   private static List<String> list(JsonObject jsonObject, String text) {
      ArrayList arrayList = new ArrayList();
      if (jsonObject.has(text) && jsonObject.get(text).isJsonArray()) {
         for (JsonElement jsonElement : jsonObject.getAsJsonArray(text)) {
            if (jsonElement.isJsonPrimitive()) {
               arrayList.add(QuickBuyLayout.normalize(jsonElement.getAsString()));
            }
         }
      }

      return QuickBuyLayout.copy(arrayList);
   }

   private static String string(JsonObject jsonObject, String text) {
      try {
         return jsonObject.has(text) ? jsonObject.get(text).getAsString() : "";
      } catch (Exception exception) {
         return "";
      }
   }

   private static boolean bool(JsonObject jsonObject, String text) {
      try {
         return jsonObject.has(text) && jsonObject.get(text).getAsBoolean();
      } catch (Exception exception) {
         return false;
      }
   }

   private static long number(JsonObject jsonObject, String text) {
      try {
         return jsonObject.has(text) ? jsonObject.get(text).getAsLong() : 0L;
      } catch (Exception exception) {
         return 0L;
      }
   }

   private static String key(UUID uuid) {
      return uuid == null ? "" : uuid.toString().replace("-", "").toLowerCase(Locale.ROOT);
   }

   public static final class Account {
      private String sourceUsername = "";
      private List<String> desired = Collections.emptyList();
      private List<String> randomized = Collections.emptyList();
      private long verifiedAt;
      private boolean dirty;
      private List<String> recoveryLayout = Collections.emptyList();

      public String sourceUsername() {
         return this.sourceUsername;
      }

      public List<String> desired() {
         return this.desired;
      }

      public List<String> randomized() {
         return this.randomized;
      }

      public long verifiedAt() {
         return this.verifiedAt;
      }

      public boolean dirty() {
         return this.dirty;
      }

      public List<String> recoveryLayout() {
         return this.recoveryLayout;
      }

      private OpsecStore.Account copy() {
         OpsecStore.Account account = new OpsecStore.Account();
         account.sourceUsername = this.sourceUsername;
         account.desired = QuickBuyLayout.copy(this.desired);
         account.randomized = QuickBuyLayout.copy(this.randomized);
         account.verifiedAt = this.verifiedAt;
         account.dirty = this.dirty;
         account.recoveryLayout = QuickBuyLayout.copy(this.recoveryLayout);
         return account;
      }
   }
}
