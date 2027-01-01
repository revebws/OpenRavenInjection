package keystrokesmod.lazify;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ThreadPoolExecutor.AbortPolicy;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import keystrokesmod.lazify.bridge.LazifyHttp;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

final class PlayerStatsService {
   private static final Logger LOGGER = LogManager.getLogger("lazify");
   private static final long SUCCESS_TTL_MS = TimeUnit.MINUTES.toMillis(10L);
   private static final long FAILURE_TTL_MS = TimeUnit.SECONDS.toMillis(45L);
   private static final long SESSION_TTL_MS = TimeUnit.MINUTES.toMillis(5L);
   private static final long PENDING_TIMEOUT_MS = TimeUnit.SECONDS.toMillis(60L);
   private static final int REQUEST_TIMEOUT_MS = 10000;
   private static final int SESSION_TIMEOUT_MS = 12000;
   private static final int MAX_BULK = 10;
   private static final int MAX_PENDING_SESSIONS = 512;
   private static final String ABYSS_URL = "http://api.abyssoverlay.com/player?uuid=";
   private static final String PRISM_URL = "https://flashlight.prismoverlay.com/v1/playerdata?uuid=";
   private static final String HYPIXEL_URL = "https://api.hypixel.net/v2/player?uuid=";
   private static final String BORDIC_CACHE_URL = "https://bordic.xyz/api/v2/resources/cache/hypixel?uuid=";
   private static final String BORDIC_CACHE_KEY_URL = "https://bordic.xyz/api/v2/resources/cache/hypixel?key=";
   private static final String BORDIC_WINSTREAK_URL = "https://bordic.xyz/api/v2/resources/winstreak?uuid=";
   private static final String BORDIC_SESSIONS_URL = "https://api.bordic.xyz/v4/sessions/";
   private static final String CORAL_URL = "https://api.urchin.gg/v3/player/tags?player=";
   private static final String LEGACY_URCHIN_URL = "https://urchin.ws/player/";
   private static final String SERAPH_URL = "https://api.seraph.si/";
   private static final Map<String, String> ABYSS_HEADERS = Map.of("User-Agent", "node-ao/2.0.3");
   private final LazifyHttp.HttpClient http;
   private final ThreadPoolExecutor executor = new ThreadPoolExecutor(
      3, 3, 0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(512), daemonThreadFactory("Lazify API worker"), new AbortPolicy()
   );
   private final ScheduledThreadPoolExecutor sessionScheduler = new ScheduledThreadPoolExecutor(1, daemonThreadFactory("Lazify Bordic sessions"));
   private final ConcurrentMap<UUID, PlayerStatsService.CachedStats> statsCache = new ConcurrentHashMap<>();
   private final ConcurrentMap<UUID, PlayerStatsService.Pending> statsPending = new ConcurrentHashMap<>();
   private final ConcurrentMap<UUID, PlayerStatsService.CachedTag> tagCache = new ConcurrentHashMap<>();
   private final ConcurrentMap<UUID, PlayerStatsService.Pending> tagsPending = new ConcurrentHashMap<>();
   private final ConcurrentMap<UUID, PlayerStatsService.SessionCache> sessionCache = new ConcurrentHashMap<>();
   private final ConcurrentMap<UUID, PlayerStatsService.SessionRequest> sessionsPending = new ConcurrentHashMap<>();
   private final ArrayBlockingQueue<PlayerStatsService.SessionRequest> sessionQueue = new ArrayBlockingQueue<>(512);
   private final ConcurrentMap<UUID, String> usernames = new ConcurrentHashMap<>();
   private final AtomicBoolean sessionFlushScheduled = new AtomicBoolean();
   private final AtomicLong generation = new AtomicLong();
   private final String prismUserId = UUID.randomUUID().toString().replace("-", "");

   PlayerStatsService() {
      this(LazifyHttp.HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5L)).followRedirects(LazifyHttp.HttpClient.Redirect.NORMAL).build());
   }

   PlayerStatsService(LazifyHttp.HttpClient http) {
      this.http = Objects.requireNonNull(http);
   }

   void request(UUID uuid, String username, String hypixelKey, String bordicKey, String urchinKey, String seraphKey) {
      if (uuid != null) {
         String name = username == null ? "" : username.trim();
         if (!name.isEmpty()) {
            this.usernames.put(uuid, name);
         }

         this.updateCachedUsername(uuid, name);
         long requestGeneration = this.generation.get();
         this.requestStats(uuid, name, cleanKey(hypixelKey), cleanKey(bordicKey), requestGeneration);
         this.requestTags(uuid, name, cleanKey(urchinKey), cleanKey(seraphKey), requestGeneration);
         this.requestSessions(uuid, name, cleanKey(bordicKey), requestGeneration);
      }
   }

   LegacyPlayerStats stats(UUID uuid) {
      if (uuid == null) {
         return LegacyPlayerStats.unavailable("", "unavailable", false, "");
      }

      PlayerStatsService.CachedStats cached = this.statsCache.get(uuid);
      return cached != null && cached.generation == this.generation.get()
         ? cached.value
         : LegacyPlayerStats.unavailable(this.usernames.get(uuid), "pending", false, "");
   }

   String tag(UUID uuid) {
      if (uuid == null) {
         return "";
      }

      PlayerStatsService.CachedTag cached = this.tagCache.get(uuid);
      return cached != null && cached.generation == this.generation.get() && cached.info.available ? cached.info.display : "";
   }

   void close() {
      this.clear();
      this.executor.shutdownNow();
      this.sessionScheduler.shutdownNow();
   }

   void clear() {
      this.generation.incrementAndGet();
      this.statsCache.clear();
      this.statsPending.clear();
      this.tagCache.clear();
      this.tagsPending.clear();
      this.sessionCache.clear();
      this.sessionsPending.clear();
      this.sessionQueue.clear();
      this.usernames.clear();
   }

   private void requestStats(UUID uuid, String username, String hypixelKey, String bordicKey, long requestGeneration) {
      long now = System.currentTimeMillis();
      PlayerStatsService.CachedStats cached = this.statsCache.get(uuid);
      if (cached == null || cached.generation != requestGeneration || cached.expiresAt <= now) {
         PlayerStatsService.Pending pending = new PlayerStatsService.Pending(requestGeneration, now);
         PlayerStatsService.Pending existing = this.statsPending.get(uuid);
         if (existing != null && (now - existing.startedAt > PENDING_TIMEOUT_MS || existing.generation != requestGeneration)) {
            this.statsPending.remove(uuid, existing);
         }

         if (this.statsPending.putIfAbsent(uuid, pending) == null) {
            try {
               this.executor.execute(() -> this.fetchStats(uuid, username, hypixelKey, bordicKey, pending));
            } catch (RejectedExecutionException rejected) {
               this.statsPending.remove(uuid, pending);
               LOGGER.debug("Player stats request skipped because the bounded worker queue is full");
            }
         }
      }
   }

   private void fetchStats(UUID uuid, String username, String hypixelKey, String bordicKey, PlayerStatsService.Pending pending) {
      try {
         PlayerStatsService.StatsResult result = this.fetchStats(uuid, username, hypixelKey, bordicKey);
         if (pending.generation == this.generation.get()) {
            long ttl = result.profile != null ? SUCCESS_TTL_MS : FAILURE_TTL_MS;
            this.cacheStats(uuid, username, result.profile, result.nicked, result.nickReason, ttl, pending.generation);
            return;
         }
      } catch (RuntimeException failure) {
         if (pending.generation == this.generation.get()) {
            this.cacheStats(uuid, username, null, false, "stats providers unavailable", FAILURE_TTL_MS, pending.generation);
         }

         LOGGER.debug("Player stats parsing failed; the cached result remains unavailable");
         return;
      } finally {
         this.statsPending.remove(uuid, pending);
      }
   }

   private PlayerStatsService.StatsResult fetchStats(UUID uuid, String username, String hypixelKey, String bordicKey) {
      String dashless = uuid.toString().replace("-", "").toLowerCase(Locale.ROOT);
      PlayerStatsService.ApiResponse abyssResponse = this.get("http://api.abyssoverlay.com/player?uuid=" + dashless, ABYSS_HEADERS, 10000);
      PlayerStatsService.ApiResponse prismResponse = this.get("https://flashlight.prismoverlay.com/v1/playerdata?uuid=" + dashless, this.prismHeaders(), 10000);
      BedwarsStats merged = profile(abyssResponse, "abyss", username);
      BedwarsStats prism = profile(prismResponse, "prism", username);
      if (prism != null) {
         merged = merged == null ? prism : merged.merge(prism);
      }

      PlayerStatsService.ApiResponse bordicResponse = null;
      PlayerStatsService.ApiResponse hypixelResponse = null;
      if (merged != null && needsRank(merged)) {
         bordicResponse = this.fetchBordicCache(dashless, bordicKey);
         BedwarsStats bordic = profile(bordicResponse, "bordic", username);
         if (bordic != null) {
            merged = merged.merge(bordic);
         }
      }

      if (merged != null && needsRank(merged) && !hypixelKey.isBlank()) {
         hypixelResponse = this.fetchHypixel(dashless, hypixelKey);
         BedwarsStats hypixel = profile(hypixelResponse, "hypixel", username);
         if (hypixel != null) {
            merged = merged.merge(hypixel);
         }
      }

      if (merged == null && !hypixelKey.isBlank()) {
         if (hypixelResponse == null) {
            hypixelResponse = this.fetchHypixel(dashless, hypixelKey);
         }

         merged = profile(hypixelResponse, "hypixel", username);
      }

      if (merged != null) {
         merged = merged.withUsername(username);
         if (!merged.hasWinstreak() || merged.winstreak() == 0L) {
            PlayerStatsService.BedwarsWinstreaks fallback = this.fetchBordicWinstreaks(dashless);
            if (fallback != null) {
               merged = merged.withWinstreakFallback(fallback.overall, fallback.modes);
            }
         }

         return new PlayerStatsService.StatsResult(merged, false, "");
      } else {
         boolean offlineUuid = isOfflineUuid(dashless);
         boolean abyssNick = isNullPlayerNick(abyssResponse, offlineUuid);
         boolean prismNick = isPrismNick(prismResponse);
         boolean bordicChecked = !bordicKey.isBlank();
         if (bordicChecked && bordicResponse == null) {
            bordicResponse = this.fetchBordicCache(dashless, bordicKey);
         }

         boolean bordicNick = !bordicChecked || isBordicNick(bordicResponse, offlineUuid);
         boolean hypixelChecked = !hypixelKey.isBlank();
         boolean hypixelNick = !hypixelChecked || isNullPlayerNick(hypixelResponse, offlineUuid);
         String reason = "abyss="
            + yn(abyssNick)
            + " prism="
            + yn(prismNick)
            + " bordic="
            + (bordicChecked ? yn(bordicNick) : "skip")
            + " hypixel="
            + (hypixelChecked ? yn(hypixelNick) : "skip");
         if (offlineUuid) {
            return new PlayerStatsService.StatsResult(null, true, reason + " offline=Y");
         }

         boolean confirmedNick = abyssNick && prismNick && bordicNick && hypixelNick;
         return new PlayerStatsService.StatsResult(null, confirmedNick, reason);
      }
   }

   private void cacheStats(UUID uuid, String username, BedwarsStats profile, boolean nicked, String nickReason, long ttl, long requestGeneration) {
      if (requestGeneration == this.generation.get()) {
         this.statsCache
            .compute(
               uuid,
               (ignored, previous) -> {
                  if (requestGeneration != this.generation.get()) {
                     return (PlayerStatsService.CachedStats)previous;
                  }

                  BedwarsStats source = profile;
                  PlayerStatsService.SessionCache sessions = this.freshSessions(uuid);
                  if (sessions != null) {
                     source = withSessionLifetime(source, username, sessions.snapshots);
                  }

                  LegacyPlayerStats value = source == null
                     ? LegacyPlayerStats.unavailable(username, nicked ? "nicked" : "unavailable", nicked, nickReason)
                     : LegacyPlayerStats.from(source.withUsername(username));
                  if (source != null && nicked) {
                     value = new LegacyPlayerStats(value.columns(), true, nickReason, value.rankPrefix(), value.provider());
                  }

                  if (sessions != null) {
                     value = value.withColumns(periodColumns(sessions.snapshots));
                  }

                  PlayerStatsService.CachedTag cachedTag = this.tagCache.get(uuid);
                  if (cachedTag != null && cachedTag.generation == requestGeneration) {
                     value = value.withColumns(tagColumns(cachedTag.info));
                  }

                  return new PlayerStatsService.CachedStats(source, value, System.currentTimeMillis() + ttl, requestGeneration);
               }
            );
      }
   }

   private void updateCachedUsername(UUID uuid, String username) {
      if (!username.isEmpty()) {
         long currentGeneration = this.generation.get();
         this.statsCache.computeIfPresent(uuid, (ignored, cached) -> {
            if (cached.generation != currentGeneration) {
               return (PlayerStatsService.CachedStats)cached;
            }

            BedwarsStats source = cached.source == null ? null : cached.source.withUsername(username);
            return new PlayerStatsService.CachedStats(source, cached.value.withColumns(Map.of("username", username)), cached.expiresAt, cached.generation);
         });
      }
   }

   private void requestTags(UUID uuid, String username, String urchinKey, String seraphKey, long requestGeneration) {
      if (!urchinKey.isBlank() || !seraphKey.isBlank()) {
         long now = System.currentTimeMillis();
         PlayerStatsService.CachedTag cached = this.tagCache.get(uuid);
         if (cached != null && cached.generation == requestGeneration && cached.expiresAt > now) {
            this.applyTagToStats(uuid, cached.info, requestGeneration);
         } else {
            PlayerStatsService.Pending pending = new PlayerStatsService.Pending(requestGeneration, now);
            PlayerStatsService.Pending existing = this.tagsPending.get(uuid);
            if (existing != null && (now - existing.startedAt > PENDING_TIMEOUT_MS || existing.generation != requestGeneration)) {
               this.tagsPending.remove(uuid, existing);
            }

            if (this.tagsPending.putIfAbsent(uuid, pending) == null) {
               try {
                  this.executor.execute(() -> this.fetchTags(uuid, username, urchinKey, seraphKey, pending));
               } catch (RejectedExecutionException rejected) {
                  this.tagsPending.remove(uuid, pending);
                  LOGGER.debug("Player tag request skipped because the bounded worker queue is full");
               }
            }
         }
      }
   }

   private void fetchTags(UUID uuid, String username, String urchinKey, String seraphKey, PlayerStatsService.Pending pending) {
      try {
         PlayerStatsService.TagPart urchin = urchinKey.isBlank() ? PlayerStatsService.TagPart.unavailable() : this.fetchUrchinTag(uuid, username, urchinKey);
         PlayerStatsService.TagPart seraph = seraphKey.isBlank() ? PlayerStatsService.TagPart.unavailable() : this.fetchSeraphTag(uuid, seraphKey);
         boolean available = urchin.available || seraph.available;
         PlayerStatsService.TagInfo info = new PlayerStatsService.TagInfo(
            available, urchin.type, urchin.reason, seraph.type, seraph.reason, tagDisplay(urchin.type, seraph.type)
         );
         if (pending.generation == this.generation.get()) {
            long ttl = available ? SUCCESS_TTL_MS : FAILURE_TTL_MS;
            this.tagCache.put(uuid, new PlayerStatsService.CachedTag(info, System.currentTimeMillis() + ttl, pending.generation));
            this.applyTagToStats(uuid, info, pending.generation);
         }
      } catch (RuntimeException failure) {
         LOGGER.debug("Player tag parsing failed; tags remain unavailable");
      } finally {
         this.tagsPending.remove(uuid, pending);
      }
   }

   private PlayerStatsService.TagPart fetchUrchinTag(UUID uuid, String username, String apiKey) {
      String id = uuid.toString().replace("-", "");
      boolean available = false;
      ArrayList<String> players = new ArrayList<>(2);
      players.add(id);
      if (username != null && !username.isBlank() && !username.equalsIgnoreCase(id)) {
         players.add(username);
      }

      for (String player : players) {
         String encodedPlayer = encode(player);
         PlayerStatsService.ApiResponse headerResponse = this.get(
            "https://api.urchin.gg/v3/player/tags?player=" + encodedPlayer, Map.of("X-API-Key", apiKey), 3000
         );
         PlayerStatsService.TagPart part = coralTag(headerResponse);
         if (part.available) {
            available = true;
         }

         if (!part.type.isEmpty()) {
            return part;
         }

         PlayerStatsService.ApiResponse queryResponse = this.get(
            "https://api.urchin.gg/v3/player/tags?player=" + encodedPlayer + "&key=" + encode(apiKey), Map.of(), 3000
         );
         part = coralTag(queryResponse);
         if (part.available) {
            available = true;
         }

         if (!part.type.isEmpty()) {
            return part;
         }
      }

      PlayerStatsService.ApiResponse legacy = this.get("https://urchin.ws/player/" + encode(id) + "?key=" + encode(apiKey) + "&sources=GAME", Map.of(), 3000);
      PlayerStatsService.TagPart legacyPart = coralTag(legacy);
      if (legacyPart.available) {
         available = true;
      }

      return !legacyPart.type.isEmpty() ? legacyPart : new PlayerStatsService.TagPart(available, "", "");
   }

   private PlayerStatsService.TagPart fetchSeraphTag(UUID uuid, String apiKey) {
      PlayerStatsService.ApiResponse response = this.get(
         "https://api.seraph.si/" + uuid.toString().replace("-", "") + "/blacklist", Map.of("seraph-api-key", apiKey), 3000
      );
      if (response.code == 200 && response.body != null && bool(response.body, "success", false)) {
         JsonObject data = object(response.body, "data");
         JsonObject blacklist = object(data, "blacklist");
         if (blacklist == null) {
            return new PlayerStatsService.TagPart(true, "", "");
         }

         if (!bool(blacklist, "tagged", false)) {
            return new PlayerStatsService.TagPart(true, "", "");
         }

         String type = text(blacklist, "report_type", "");
         String reason = text(blacklist, "reason", "");
         if (reason.isEmpty()) {
            reason = text(blacklist, "tooltip", "");
         }

         return type.isEmpty() && reason.isEmpty()
            ? new PlayerStatsService.TagPart(true, "", "")
            : new PlayerStatsService.TagPart(true, type.isEmpty() ? "blacklisted" : type, reason);
      } else {
         return PlayerStatsService.TagPart.unavailable();
      }
   }

   private void applyTagToStats(UUID uuid, PlayerStatsService.TagInfo info, long requestGeneration) {
      if (requestGeneration == this.generation.get()) {
         Map<String, String> columns = tagColumns(info);
         this.statsCache
            .computeIfPresent(
               uuid,
               (ignored, cached) -> (PlayerStatsService.CachedStats)(cached.generation != requestGeneration
                  ? cached
                  : new PlayerStatsService.CachedStats(cached.source, cached.value.withColumns(columns), cached.expiresAt, cached.generation))
            );
      }
   }

   private void requestSessions(UUID uuid, String username, String apiKey, long requestGeneration) {
      if (!apiKey.isBlank()) {
         PlayerStatsService.SessionCache cached = this.freshSessions(uuid);
         if (cached == null) {
            long now = System.currentTimeMillis();
            PlayerStatsService.SessionRequest existing = this.sessionsPending.get(uuid);
            if (existing != null && (now - existing.queuedAt > PENDING_TIMEOUT_MS || existing.generation != requestGeneration)) {
               this.sessionsPending.remove(uuid, existing);
            }

            PlayerStatsService.SessionRequest pending = new PlayerStatsService.SessionRequest(uuid, username, apiKey, requestGeneration, now);
            if (this.sessionsPending.putIfAbsent(uuid, pending) == null) {
               if (!this.sessionQueue.offer(pending)) {
                  this.sessionsPending.remove(uuid, pending);
                  LOGGER.debug("Bordic session request skipped because the bounded request queue is full");
               } else {
                  this.scheduleSessionFlush();
               }
            }
         }
      }
   }

   private void scheduleSessionFlush() {
      if (this.sessionFlushScheduled.compareAndSet(false, true)) {
         this.sessionScheduler.schedule(this::flushSessions, 200L, TimeUnit.MILLISECONDS);
      }
   }

   private void flushSessions() {
      try {
         ArrayList<PlayerStatsService.SessionRequest> batch = new ArrayList<>(10);

         for (int index = 0; index < 10; index++) {
            PlayerStatsService.SessionRequest next = this.sessionQueue.poll();
            if (next == null) {
               break;
            }

            batch.add(next);
         }

         LinkedHashMap<String, List<PlayerStatsService.SessionRequest>> byKey = new LinkedHashMap<>();

         for (PlayerStatsService.SessionRequest request : batch) {
            byKey.computeIfAbsent(request.apiKey, ignored -> new ArrayList<>()).add(request);
         }

         for (Entry<String, List<PlayerStatsService.SessionRequest>> group : byKey.entrySet()) {
            this.fetchSessionBatch(group.getKey(), group.getValue());
         }
      } catch (RuntimeException failure) {
         LOGGER.debug("Bordic session batch failed; snapshots remain unavailable");
      } finally {
         this.sessionFlushScheduled.set(false);
         if (!this.sessionQueue.isEmpty()) {
            this.scheduleSessionFlush();
         }
      }
   }

   private void fetchSessionBatch(String apiKey, List<PlayerStatsService.SessionRequest> requests) {
      EnumMap<PlayerStatsService.SessionPeriod, Map<String, PlayerStatsService.SessionSnapshot>> fetched = new EnumMap<>(PlayerStatsService.SessionPeriod.class);

      for (PlayerStatsService.SessionPeriod period : PlayerStatsService.SessionPeriod.values()) {
         fetched.put(period, this.fetchSessionPeriod(period, apiKey, requests));
      }

      long now = System.currentTimeMillis();

      for (PlayerStatsService.SessionRequest request : requests) {
         if (request.generation == this.generation.get()) {
            EnumMap<PlayerStatsService.SessionPeriod, PlayerStatsService.SessionSnapshot> snapshots = new EnumMap<>(PlayerStatsService.SessionPeriod.class);
            String key = normalizedUuid(request.uuid);

            for (PlayerStatsService.SessionPeriod period : PlayerStatsService.SessionPeriod.values()) {
               snapshots.put(period, fetched.get(period).getOrDefault(key, PlayerStatsService.SessionSnapshot.missing("no response")));
            }

            PlayerStatsService.SessionCache cache = new PlayerStatsService.SessionCache(
               Collections.unmodifiableMap(snapshots), now + SESSION_TTL_MS, request.generation
            );
            this.sessionCache.put(request.uuid, cache);
            this.applySessionsToStats(request, cache);
         }

         this.sessionsPending.remove(request.uuid, request);
      }
   }

   private Map<String, PlayerStatsService.SessionSnapshot> fetchSessionPeriod(
      PlayerStatsService.SessionPeriod period, String apiKey, List<PlayerStatsService.SessionRequest> requests
   ) {
      StringBuilder body = new StringBuilder(64 + requests.size() * 36).append("{\"uuids\":[");

      for (int index = 0; index < requests.size(); index++) {
         if (index > 0) {
            body.append(',');
         }

         body.append('"').append(normalizedUuid(requests.get(index).uuid)).append('"');
      }

      body.append("]}");
      PlayerStatsService.ApiResponse response = this.post(
         "https://api.bordic.xyz/v4/sessions/" + period.path + "?key=" + encode(apiKey), body.toString(), 12000
      );
      if (response.code == 200 && response.body != null && bool(response.body, "success", false)) {
         JsonArray sessions = array(response.body, "sessions");
         if (sessions == null) {
            return Map.of();
         }

         LinkedHashMap<String, PlayerStatsService.SessionSnapshot> result = new LinkedHashMap<>();

         for (JsonElement element : sessions) {
            if (element.isJsonObject()) {
               JsonObject session = element.getAsJsonObject();
               String uuid = text(session, "uuid", "").replace("-", "").toLowerCase(Locale.ROOT);
               if (!uuid.isEmpty()) {
                  String name = usernameFor(requests, uuid);
                  result.put(uuid, parseSession(session, name));
               }
            }
         }

         return result;
      } else {
         return Map.of();
      }
   }

   private void applySessionsToStats(PlayerStatsService.SessionRequest request, PlayerStatsService.SessionCache cache) {
      if (request.generation == this.generation.get()) {
         this.statsCache.compute(request.uuid, (uuid, cached) -> {
            if (request.generation != this.generation.get()) {
               return (PlayerStatsService.CachedStats)cached;
            }

            BedwarsStats source = cached == null ? null : cached.source;
            if (source == null || !source.hasBedwars()) {
               source = withSessionLifetime(source, request.username, cache.snapshots);
            }

            LegacyPlayerStats value;
            if (source != null) {
               value = LegacyPlayerStats.from(source.withUsername(request.username));
               if (cached != null && cached.value.nicked() && !source.hasBedwars()) {
                  value = new LegacyPlayerStats(value.columns(), true, cached.value.nickReason(), cached.value.rankPrefix(), cached.value.provider());
               }
            } else if (cached != null) {
               value = cached.value;
            } else {
               value = LegacyPlayerStats.unavailable(request.username, "unavailable", false, "");
            }

            value = value.withColumns(periodColumns(cache.snapshots));
            PlayerStatsService.CachedTag tag = this.tagCache.get(uuid);
            if (tag != null && tag.generation == request.generation) {
               value = value.withColumns(tagColumns(tag.info));
            }

            long expiresAt = cached == null ? System.currentTimeMillis() + FAILURE_TTL_MS : cached.expiresAt;
            return new PlayerStatsService.CachedStats(source, value, expiresAt, request.generation);
         });
      }
   }

   private static BedwarsStats withSessionLifetime(
      BedwarsStats profile, String username, Map<PlayerStatsService.SessionPeriod, PlayerStatsService.SessionSnapshot> snapshots
   ) {
      BedwarsStats lifetime = null;

      for (PlayerStatsService.SessionPeriod period : PlayerStatsService.SessionPeriod.values()) {
         PlayerStatsService.SessionSnapshot snapshot = snapshots.get(period);
         if (snapshot != null && snapshot.ok && snapshot.lifetime != null && snapshot.lifetime.hasBedwars()) {
            lifetime = snapshot.lifetime;
            break;
         }
      }

      if (lifetime == null) {
         return profile;
      }

      lifetime = lifetime.withUsername(username);
      return profile == null ? lifetime : profile.merge(lifetime);
   }

   private static Map<String, String> periodColumns(Map<PlayerStatsService.SessionPeriod, PlayerStatsService.SessionSnapshot> snapshots) {
      LinkedHashMap<String, String> values = new LinkedHashMap<>();

      for (PlayerStatsService.SessionPeriod period : PlayerStatsService.SessionPeriod.values()) {
         PlayerStatsService.SessionSnapshot snapshot = snapshots.get(period);
         String prefix = period.path;
         if (snapshot != null && snapshot.ok) {
            values.put(prefix + "fkdr", ratio(snapshot.fkdr));
            values.put(prefix + "wlr", ratio(snapshot.wlr));
            values.put(prefix + "bblr", ratio(snapshot.bblr));
            values.put(prefix + "kdr", ratio(snapshot.kdr));
            values.put(prefix + "stars", snapshot.stars > 0L ? "+" + snapshot.stars : Long.toString(snapshot.stars));
         } else {
            values.put(prefix + "fkdr", "-");
            values.put(prefix + "wlr", "-");
            values.put(prefix + "bblr", "-");
            values.put(prefix + "kdr", "-");
            values.put(prefix + "stars", "-");
         }
      }

      return values;
   }

   private PlayerStatsService.ApiResponse fetchHypixel(String uuid, String apiKey) {
      return this.get("https://api.hypixel.net/v2/player?uuid=" + uuid + "&key=" + encode(apiKey), Map.of(), 10000);
   }

   private PlayerStatsService.ApiResponse fetchBordicCache(String uuid, String apiKey) {
      String url = apiKey.isBlank()
         ? "https://bordic.xyz/api/v2/resources/cache/hypixel?uuid=" + uuid
         : "https://bordic.xyz/api/v2/resources/cache/hypixel?key=" + encode(apiKey) + "&uuid=" + uuid;
      return this.get(url, Map.of(), 10000);
   }

   private PlayerStatsService.BedwarsWinstreaks fetchBordicWinstreaks(String uuid) {
      PlayerStatsService.ApiResponse response = this.get("https://bordic.xyz/api/v2/resources/winstreak?uuid=" + uuid, Map.of(), 3000);
      if (response.code == 200 && response.body != null && bool(response.body, "success", false)) {
         JsonObject data = object(response.body, "data");
         if (data == null) {
            return null;
         }

         LinkedHashMap<String, Long> modes = new LinkedHashMap<>();
         modes.put("solo", number(data, "eight_one_winstreak", 0L));
         modes.put("doubles", number(data, "eight_two_winstreak", 0L));
         modes.put("threes", number(data, "four_three_winstreak", 0L));
         modes.put("fours", number(data, "four_four_winstreak", 0L));
         modes.put("4v4", number(data, "two_four_winstreak", 0L));
         return new PlayerStatsService.BedwarsWinstreaks(number(data, "winstreak", 0L), modes);
      } else {
         return null;
      }
   }

   private PlayerStatsService.ApiResponse get(String url, Map<String, String> headers, int timeoutMs) {
      try {
         LazifyHttp.HttpRequest.Builder builder = LazifyHttp.HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMillis(timeoutMs)).GET();
         headers.forEach(builder::header);
         LazifyHttp.HttpResponse<String> response = this.http.send(builder.build(), LazifyHttp.HttpResponse.BodyHandlers.ofString());
         return new PlayerStatsService.ApiResponse(response.statusCode(), parseObject(response.body()));
      } catch (InterruptedException interrupted) {
         Thread.currentThread().interrupt();
         return new PlayerStatsService.ApiResponse(0, null);
      } catch (IOException | RuntimeException failure) {
         return new PlayerStatsService.ApiResponse(0, null);
      }
   }

   private PlayerStatsService.ApiResponse post(String url, String jsonBody, int timeoutMs) {
      try {
         LazifyHttp.HttpRequest request = LazifyHttp.HttpRequest.newBuilder(URI.create(url))
            .timeout(Duration.ofMillis(timeoutMs))
            .header("Content-Type", "application/json")
            .header("User-Agent", "Lazify/1.0.0")
            .POST(LazifyHttp.HttpRequest.BodyPublishers.ofString(jsonBody))
            .build();
         LazifyHttp.HttpResponse<String> response = this.http.send(request, LazifyHttp.HttpResponse.BodyHandlers.ofString());
         return new PlayerStatsService.ApiResponse(response.statusCode(), parseObject(response.body()));
      } catch (InterruptedException interrupted) {
         Thread.currentThread().interrupt();
         return new PlayerStatsService.ApiResponse(0, null);
      } catch (IOException | RuntimeException failure) {
         return new PlayerStatsService.ApiResponse(0, null);
      }
   }

   private static BedwarsStats profile(PlayerStatsService.ApiResponse response, String provider, String username) {
      if (response != null && response.code == 200 && response.body != null && bool(response.body, "success", false)) {
         BedwarsStats stats = BedwarsStats.parse(response.body, provider);
         return stats == null ? null : stats.withUsername(username);
      } else {
         return null;
      }
   }

   private Map<String, String> prismHeaders() {
      return Map.of("X-User-Id", this.prismUserId, "X-Prism-Version", "v1.11.0");
   }

   private PlayerStatsService.SessionCache freshSessions(UUID uuid) {
      PlayerStatsService.SessionCache cached = this.sessionCache.get(uuid);
      return cached != null && cached.generation == this.generation.get() && cached.expiresAt > System.currentTimeMillis() ? cached : null;
   }

   private static PlayerStatsService.SessionSnapshot parseSession(JsonObject session, String username) {
      if (!bool(session, "success", false)) {
         return PlayerStatsService.SessionSnapshot.missing(text(session, "cause", "failed"));
      }

      JsonObject delta = object(session, "delta");
      long finals = number(delta, "final_kills_bedwars", 0L);
      long finalDeaths = number(delta, "final_deaths_bedwars", 0L);
      long wins = number(delta, "wins_bedwars", 0L);
      long losses = number(delta, "losses_bedwars", 0L);
      long bedsBroken = number(delta, "beds_broken_bedwars", 0L);
      long bedsLost = number(delta, "beds_lost_bedwars", 0L);
      long kills = number(delta, "kills_bedwars", 0L);
      long deaths = number(delta, "deaths_bedwars", 0L);
      JsonObject historicalValue = nestedObject(session, "historical", "value");
      JsonObject currentValue = nestedObject(session, "current", "value");
      long historicExperience = number(historicalValue, "Experience", number(historicalValue, "experience", 0L));
      long currentExperience = number(currentValue, "Experience", number(currentValue, "experience", 0L));
      long stars = BedwarsStats.levelFromExperience(currentExperience) - BedwarsStats.levelFromExperience(historicExperience);
      BedwarsStats lifetime = currentValue == null ? null : BedwarsStats.fromSession(username, currentValue);
      return new PlayerStatsService.SessionSnapshot(
         true, "", ratioValue(finals, finalDeaths), ratioValue(wins, losses), ratioValue(bedsBroken, bedsLost), ratioValue(kills, deaths), stars, lifetime
      );
   }

   private static PlayerStatsService.TagPart coralTag(PlayerStatsService.ApiResponse response) {
      if (response != null && response.code == 200 && response.body != null) {
         JsonArray tags = array(response.body, "tags");
         if (tags == null) {
            return new PlayerStatsService.TagPart(true, "", "");
         }

         String bestType = "";
         String bestReason = "";
         double bestThreat = 0.0;

         for (JsonElement element : tags) {
            if (element.isJsonObject()) {
               JsonObject tag = element.getAsJsonObject();
               String type = text(tag, "tag_type", text(tag, "type", "")).trim();
               String reason = text(tag, "reason", "");
               if (!type.isEmpty() && !isCoralNotice(type, reason)) {
                  double threat = tagThreat(type);
                  if (bestType.isEmpty() || threat > bestThreat) {
                     bestType = type;
                     bestReason = reason;
                     bestThreat = threat;
                  }
               }
            }
         }

         return new PlayerStatsService.TagPart(true, bestType, bestReason);
      } else {
         return PlayerStatsService.TagPart.unavailable();
      }
   }

   private static Map<String, String> tagColumns(PlayerStatsService.TagInfo info) {
      String value = info.available ? info.display : "-";
      return Map.of("tags", value, "urchin", value);
   }

   private static String tagDisplay(String urchinType, String seraphType) {
      boolean hasUrchin = urchinType != null && !urchinType.isEmpty();
      boolean hasSeraph = seraphType != null && !seraphType.isEmpty();
      if (!hasUrchin && !hasSeraph) {
         return "";
      } else {
         String urchin = hasUrchin ? urchinTagColor(urchinType) : "";
         String seraph = hasSeraph ? seraphTagColor(seraphType) : "";
         if (hasUrchin && hasSeraph) {
            return (seraph.isEmpty() ? "§cBL" : seraph) + "§7+" + (urchin.isEmpty() ? "§cT" : urchin);
         } else if (!urchin.isEmpty()) {
            return urchin;
         } else {
            return !seraph.isEmpty() ? seraph : "§cT";
         }
      }
   }

   private static String urchinTagColor(String type) {
      String normalized = type.toLowerCase(Locale.ROOT).replace(' ', '_');
      if (normalized.contains("blatant")) {
         return "§cBC";
      } else if (normalized.contains("confirmed")) {
         return "§cC";
      } else if (normalized.contains("closet")) {
         return "§eCC";
      } else {
         return normalized.contains("sniper") ? "§4S" : "";
      }
   }

   private static String seraphTagColor(String type) {
      String mapped = urchinTagColor(type);
      return mapped.isEmpty() ? "§cBL" : mapped;
   }

   private static double tagThreat(String type) {
      String normalized = type.toLowerCase(Locale.ROOT).replace(' ', '_');
      if (normalized.contains("blatant")) {
         return 4.0;
      } else if (normalized.contains("confirmed")) {
         return 3.5;
      } else if (normalized.contains("closet")) {
         return 2.25;
      } else {
         return normalized.contains("sniper") ? 1.5 : 2.0;
      }
   }

   private static boolean isCoralNotice(String type, String reason) {
      String lowerReason = reason.toLowerCase(Locale.ROOT);
      String normalizedType = type.toLowerCase(Locale.ROOT).replace(' ', '_');
      return lowerReason.contains("urchin api is deprecated")
         || lowerReason.contains("notice for the developer")
         || normalizedType.equals("caution") && lowerReason.contains("migrate to the new api");
   }

   private static boolean isNullPlayerNick(PlayerStatsService.ApiResponse response, boolean offlineUuid) {
      if (response == null || response.body == null) {
         return false;
      } else {
         return response.code == 200 && bool(response.body, "success", false)
            ? object(response.body, "player") == null
            : offlineUuid && invalidUuidError(response.body);
      }
   }

   private static boolean isPrismNick(PlayerStatsService.ApiResponse response) {
      if (response == null || response.body == null) {
         return false;
      }

      if (bool(response.body, "success", false)) {
         return response.code == 200 && object(response.body, "player") == null;
      }

      String cause = text(response.body, "cause", "").toLowerCase(Locale.ROOT);
      return cause.contains("well-known") || cause.contains("player not stored");
   }

   private static boolean isBordicNick(PlayerStatsService.ApiResponse response, boolean offlineUuid) {
      if (response == null || response.body == null) {
         return false;
      }

      if (bool(response.body, "success", true)) {
         return false;
      }

      String cause = text(response.body, "cause", "");
      return cause.contains("No data available for that request") ? true : offlineUuid && invalidUuidError(response.body);
   }

   private static boolean invalidUuidError(JsonObject body) {
      String error = (text(body, "error", "") + " " + text(body, "cause", "")).toLowerCase(Locale.ROOT);
      return error.contains("invalid") || error.contains("malformed");
   }

   private static boolean isOfflineUuid(String dashlessUuid) {
      return dashlessUuid != null && dashlessUuid.length() == 32 && dashlessUuid.charAt(12) != '4';
   }

   private static boolean needsRank(BedwarsStats stats) {
      return stats.rank().isBlank() || stats.rank().equalsIgnoreCase("NORMAL") || stats.rank().equalsIgnoreCase("NONE");
   }

   private static String usernameFor(List<PlayerStatsService.SessionRequest> requests, String dashlessUuid) {
      for (PlayerStatsService.SessionRequest request : requests) {
         if (normalizedUuid(request.uuid).equals(dashlessUuid)) {
            return request.username;
         }
      }

      return "";
   }

   private static String normalizedUuid(UUID uuid) {
      return uuid.toString().replace("-", "").toLowerCase(Locale.ROOT);
   }

   private static String encode(String value) {
      return URLEncoder.encode(value, StandardCharsets.UTF_8);
   }

   private static String cleanKey(String key) {
      return key == null ? "" : key.trim();
   }

   private static String yn(boolean value) {
      return value ? "Y" : "N";
   }

   private static String ratio(double value) {
      String result = String.format(Locale.ROOT, "%.2f", value);

      while (result.endsWith("0")) {
         result = result.substring(0, result.length() - 1);
      }

      if (result.endsWith(".")) {
         result = result.substring(0, result.length() - 1);
      }

      return result;
   }

   private static double ratioValue(long numerator, long denominator) {
      double value = denominator > 0L ? (double)numerator / denominator : numerator;
      return Math.round(value * 100.0) / 100.0;
   }

   private static ThreadFactory daemonThreadFactory(String prefix) {
      AtomicInteger nextId = new AtomicInteger();
      return task -> {
         Thread thread = new Thread(task, prefix + "-" + nextId.incrementAndGet());
         thread.setDaemon(true);
         return thread;
      };
   }

   private static JsonObject parseObject(String json) {
      if (json != null && !json.isBlank()) {
         try {
            JsonElement element = JsonParser.parseString(json);
            return element.isJsonObject() ? element.getAsJsonObject() : null;
         } catch (RuntimeException ignored) {
            return null;
         }
      } else {
         return null;
      }
   }

   private static JsonObject object(JsonObject parent, String key) {
      return parent != null && parent.has(key) && parent.get(key).isJsonObject() ? parent.getAsJsonObject(key) : null;
   }

   private static JsonObject nestedObject(JsonObject parent, String first, String second) {
      return object(object(parent, first), second);
   }

   private static JsonArray array(JsonObject parent, String key) {
      return parent != null && parent.has(key) && parent.get(key).isJsonArray() ? parent.getAsJsonArray(key) : null;
   }

   private static String text(JsonObject object, String key, String fallback) {
      if (object != null && object.has(key) && object.get(key).isJsonPrimitive()) {
         try {
            return object.get(key).getAsString();
         } catch (RuntimeException ignored) {
            return fallback;
         }
      } else {
         return fallback;
      }
   }

   private static long number(JsonObject object, String key, long fallback) {
      if (object != null && object.has(key) && object.get(key).isJsonPrimitive()) {
         try {
            return Math.max(0L, object.get(key).getAsLong());
         } catch (RuntimeException ignored) {
            return fallback;
         }
      } else {
         return fallback;
      }
   }

   private static boolean bool(JsonObject object, String key, boolean fallback) {
      if (object != null && object.has(key) && object.get(key).isJsonPrimitive()) {
         try {
            return object.get(key).getAsBoolean();
         } catch (RuntimeException ignored) {
            return fallback;
         }
      } else {
         return fallback;
      }
   }

   private record ApiResponse(int code, JsonObject body) {
   }

   private record BedwarsWinstreaks(long overall, Map<String, Long> modes) {
   }

   private record CachedStats(BedwarsStats source, LegacyPlayerStats value, long expiresAt, long generation) {
   }

   private record CachedTag(PlayerStatsService.TagInfo info, long expiresAt, long generation) {
   }

   private record Pending(long generation, long startedAt) {
   }

   private record SessionCache(Map<PlayerStatsService.SessionPeriod, PlayerStatsService.SessionSnapshot> snapshots, long expiresAt, long generation) {
   }

   private enum SessionPeriod {
      DAILY("daily"),
      WEEKLY("weekly"),
      MONTHLY("monthly");

      private final String path;

      SessionPeriod(String path) {
         this.path = path;
      }
   }

   private record SessionRequest(UUID uuid, String username, String apiKey, long generation, long queuedAt) {
   }

   private record SessionSnapshot(boolean ok, String cause, double fkdr, double wlr, double bblr, double kdr, long stars, BedwarsStats lifetime) {
      static PlayerStatsService.SessionSnapshot missing(String cause) {
         return new PlayerStatsService.SessionSnapshot(false, cause == null ? "" : cause, 0.0, 0.0, 0.0, 0.0, 0L, null);
      }
   }

   private record StatsResult(BedwarsStats profile, boolean nicked, String nickReason) {
   }

   private record TagInfo(boolean available, String urchinType, String urchinReason, String seraphType, String seraphReason, String display) {
   }

   private record TagPart(boolean available, String type, String reason) {
      static PlayerStatsService.TagPart unavailable() {
         return new PlayerStatsService.TagPart(false, "", "");
      }
   }
}
