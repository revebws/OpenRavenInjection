package keystrokesmod.lazify;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import keystrokesmod.lazify.BedwarsMonitor.PlayerRow;
import keystrokesmod.lazify.LegacyDenickSupport.BordicPlayer;
import keystrokesmod.lazify.LegacyDenickSupport.KillMatch;
import keystrokesmod.lazify.LegacyDenickSupport.ResolvedProfile;
import keystrokesmod.lazify.bridge.LazifyPlatform.Component;
import keystrokesmod.lazify.bridge.LazifyPlatform.DisplaySlot;
import keystrokesmod.lazify.bridge.LazifyPlatform.Item;
import keystrokesmod.lazify.bridge.LazifyPlatform.ItemStack;
import keystrokesmod.lazify.bridge.LazifyPlatform.Items;
import keystrokesmod.lazify.bridge.LazifyPlatform.Minecraft;
import keystrokesmod.lazify.bridge.LazifyPlatform.Objective;
import keystrokesmod.lazify.bridge.LazifyPlatform.Player;
import keystrokesmod.lazify.bridge.LazifyPlatform.PlayerInfo;
import keystrokesmod.lazify.bridge.LazifyPlatform.PlayerScoreEntry;
import keystrokesmod.lazify.bridge.LazifyPlatform.PlayerTeam;
import keystrokesmod.lazify.bridge.LazifyPlatform.SoundEvents;

final class LegacyGameplayTracker {
   private static final Pattern FORMATTING = Pattern.compile("(?i)\\u00a7[0-9A-FK-ORX]");
   private static final Pattern TEAM_ELIMINATED = Pattern.compile("(?i)^TEAM ELIMINATED\\s*>\\s*(\\w+)\\s+Team\\s+has\\s+been\\s+eliminated!?$");
   private static final Pattern KILL = Pattern.compile("(?i)^([\\w+]{1,16}) .*(?:by|to|for) ([\\w+]{1,16})(?:'s Golem)?\\.?$");
   private static final Pattern BED = Pattern.compile("(?i)^(.+?) Bed (?:was [\\w #']+|has [\\w #']+) by ([\\w+]{1,16})!*$");
   private static final Pattern PLAYER_LINE = Pattern.compile("(?i)^([\\w+]{1,16}) has (?:quit|disconnected|left)(?: the game)?!?$");
   private static final Pattern LOBBY_JOIN = Pattern.compile("^(\\w+) has joined \\((\\d+)/(\\d+)\\)!$");
   private static final Pattern PREGAME_JOIN = Pattern.compile("^\\+ \\((\\d+)/(\\d+)\\) (\\w+)$");
   private static final long COMMAND_DELAY_TICKS = 30L;
   private volatile List<PlayerRow> players = List.of();
   private volatile boolean inBedwars;
   private volatile boolean lobby;
   private volatile Set<String> party = Set.of();
   private final Map<String, List<Long>> encounterTimes = new HashMap<>();
   private final Map<String, LegacyGameplayTracker.TeamInfo> teams = new HashMap<>();
   private final Map<String, LegacyGameplayTracker.CombatCounts> combat = new HashMap<>();
   private final Map<String, String> combatNames = new HashMap<>();
   private final Set<String> partyNames = new LinkedHashSet<>();
   private String lobbyId = "";
   private int previousStatus = -1;
   private int ticks;
   private int whoDelay;
   private int partyDelay;
   private boolean whoQueued;
   private boolean partyQueued;
   private boolean parseParty;
   private boolean selfEliminated;
   private boolean teamWiped;
   private long gameStartedAt;
   private final Map<String, Long> joinedAt = new HashMap<>();
   private final Set<String> filteredAnnouncements = new HashSet<>();
   private final Map<String, String> encounterLobby = new HashMap<>();
   private boolean suppressPartyOutput;
   private boolean suppressWhoOutput;
   private final Set<String> whoNames = new LinkedHashSet<>();
   private boolean clearOnWho;
   private boolean teamFkdrSent;
   private boolean teamThreatSent;
   private boolean dodgeWarned;
   private boolean resultSent;
   private List<String> gameResult = List.of();
   private boolean gameResultEnabled;
   private boolean overlayCleared;
   private boolean partyDetectorEnabled;
   private boolean partyDetectorPregame;
   private boolean partyDetectorGameStarting;
   private int partyDetectorExpected;
   private int partyDetectorCounter;
   private long partyDetectorLastJoinAt;
   private boolean partyDetectorPing;
   private boolean partyDetectorShowMissed;
   private boolean partyDetectorMissedDone;
   private int partyDetectorMissedTicks;
   private boolean denickEnabled;
   private long denickGeneration;
   private final Set<UUID> activeNickUuids = new HashSet<>();
   private final Map<String, Set<UUID>> nickUuidsByName = new HashMap<>();
   private final Map<UUID, LegacyGameplayTracker.NickEvidence> nickEvidence = new HashMap<>();
   private final Map<UUID, Map<UUID, LegacyGameplayTracker.ResolvedIdentity>> denickCandidates = new HashMap<>();
   private final Map<UUID, LegacyGameplayTracker.ResolvedIdentity> denickedPlayers = new HashMap<>();
   private final Set<String> profileLookupsStarted = new HashSet<>();
   private final Map<UUID, String> statDenickAttempts = new HashMap<>();

   void tick(Minecraft client, LazifyConfig config, PlayerStatsService service) {
      if (client != null && client.player != null && client.level != null && client.getConnection() != null) {
         this.denickEnabled = config.getBoolean("denick");
         if (!this.denickEnabled
            && (!this.activeNickUuids.isEmpty() || !this.nickEvidence.isEmpty() || !this.denickCandidates.isEmpty() || !this.denickedPlayers.isEmpty())) {
            this.clearDenickState();
         }

         this.clearOnWho = config.getBoolean("clearOnWho");
         this.suppressWhoOutput = config.getBoolean("hideWho");
         this.tickPartyDetector(client);
         if (++this.ticks < 5) {
            this.tickCommands(client);
         } else {
            this.ticks = 0;
            List<String> sidebar = sidebarLines(client);
            int status = this.status(client, sidebar);
            boolean oldInBedwars = this.inBedwars;
            this.inBedwars = status >= 1;
            this.lobby = status == 1 || status == 2;
            if (!this.inBedwars) {
               if (oldInBedwars || this.previousStatus != -1) {
                  this.onWorldChange();
               }

               this.previousStatus = status;
               this.tickCommands(client);
            } else {
               String detectedLobbyId = extractLobbyId(sidebar);
               boolean lobbyChanged = !this.lobbyId.equals(detectedLobbyId);
               if (lobbyChanged || this.previousStatus == 3 && status != 3) {
                  this.clearDenickState();
               }

               if (lobbyChanged) {
                  this.lobbyId = detectedLobbyId;
                  this.joinedAt.clear();
                  this.partyNames.clear();
                  this.party = Set.of();
                  this.partyQueued = false;
                  this.partyDetectorPregame = false;
                  this.partyDetectorGameStarting = false;
                  this.partyDetectorCounter = 0;
                  this.partyDetectorLastJoinAt = 0L;
                  this.combat.clear();
                  this.combatNames.clear();
                  this.teams.clear();
                  this.selfEliminated = false;
                  this.teamWiped = false;
                  this.whoNames.clear();
                  this.teamFkdrSent = false;
                  this.teamThreatSent = false;
                  this.dodgeWarned = false;
                  this.gameStartedAt = 0L;
                  this.partyDetectorMissedDone = false;
                  this.partyDetectorMissedTicks = 0;
               }

               if (status == 3 && this.previousStatus != 3) {
                  this.combat.clear();
                  this.combatNames.clear();
                  this.selfEliminated = false;
                  this.teamWiped = false;
                  this.teamFkdrSent = false;
                  this.teamThreatSent = false;
                  this.gameStartedAt = System.currentTimeMillis();
                  if (config.getBoolean("autoWho") && !this.whoQueued) {
                     this.whoQueued = true;
                     this.suppressWhoOutput = config.getBoolean("hideWho");
                     this.whoDelay = Math.max(1, (int)(config.getDouble("whoDelay") * 20.0));
                  }
               }

               this.previousStatus = status;
               if (this.lobby && config.getBoolean("autoPl") && !this.partyQueued) {
                  this.partyQueued = true;
                  this.suppressPartyOutput = config.getBoolean("hidePl");
                  this.partyDelay = 30;
               }

               this.gameResultEnabled = config.getBoolean("gameResultChat");
               this.partyDetectorPing = config.getBoolean("partyDetectorPing");
               this.partyDetectorShowMissed = config.getBoolean("partyDetectorShowMissed");
               this.partyDetectorEnabled = config.getBoolean("partyDetector");
               int mode = detectMode(sidebar);

               this.partyDetectorExpected = switch (mode) {
                  case 2 -> config.getBoolean("partyDetectorBw2s") ? 2 : 0;
                  case 3 -> config.getBoolean("partyDetectorBw3s") ? 3 : 0;
                  case 4 -> config.getBoolean("partyDetectorBw4s") ? 4 : 0;
                  case 5 -> config.getBoolean("partyDetectorBw4v4") ? 4 : 0;
                  default -> 0;
               };
               if (status == 2) {
                  this.partyDetectorPregame = true;
               }

               if (status == 3 || this.partyDetectorGameStarting) {
                  this.partyDetectorCounter = 0;
                  this.partyDetectorMissedDone = true;
                  this.partyDetectorLastJoinAt = 0L;
               }

               if (status == 3) {
                  this.partyDetectorPregame = false;
                  this.partyDetectorGameStarting = false;
               }

               if (this.overlayCleared) {
                  this.players = List.of();
                  this.tickCommands(client);
               } else {
                  this.discoverPlayers(client, config, service, status);
                  if (this.denickEnabled) {
                     this.tryStatDenickForActiveNicks(config);
                  }

                  this.tickTeamAlerts(client, config, status);
                  this.tickCommands(client);
               }
            }
         }
      } else {
         this.clearWorldState();
      }
   }

   List<PlayerRow> players() {
      return this.players;
   }

   boolean inBedwars() {
      return this.inBedwars;
   }

   boolean isLobby() {
      return this.lobby;
   }

   Set<String> partyMembers() {
      return this.party;
   }

   void clearOverlay() {
      this.players = List.of();
      this.overlayCleared = true;
   }

   void refreshNow() {
      this.overlayCleared = false;
      this.ticks = 4;
   }

   void onWorldChange() {
      this.players = List.of();
      this.inBedwars = false;
      this.lobby = false;
      this.lobbyId = "";
      this.clearDenickState();
      this.previousStatus = -1;
      this.partyDetectorPregame = false;
      this.partyDetectorGameStarting = false;
      this.partyDetectorCounter = 0;
      this.partyDetectorLastJoinAt = 0L;
      this.partyDetectorMissedDone = false;
      this.whoNames.clear();
      this.teamFkdrSent = false;
      this.teamThreatSent = false;
      this.dodgeWarned = false;
      this.partyDetectorMissedTicks = 0;
      this.teams.clear();
      this.combat.clear();
      this.combatNames.clear();
      this.partyNames.clear();
      this.party = Set.of();
      this.whoQueued = false;
      this.partyQueued = false;
      this.parseParty = false;
      this.selfEliminated = false;
      this.teamWiped = false;
      this.gameStartedAt = 0L;
      this.joinedAt.clear();
      this.encounterLobby.clear();
      this.filteredAnnouncements.clear();
      this.whoDelay = 0;
      this.partyDelay = 0;
      this.suppressPartyOutput = false;
      this.suppressWhoOutput = false;
      this.resultSent = false;
      this.gameResult = List.of();
      this.overlayCleared = false;
   }

   void onMessage(String plainText) {
      if (plainText != null && !plainText.isBlank()) {
         String msg = strip(plainText).trim();
         if (msg.startsWith("ONLINE:")) {
            this.whoNames.clear();
            if (this.clearOnWho) {
               String names = msg.substring("ONLINE:".length()).trim();

               for (String name : names.split(",")) {
                  String cleaned = strip(name).trim();
                  if (!cleaned.isEmpty()) {
                     this.whoNames.add(cleaned.toLowerCase(Locale.ROOT));
                  }
               }

               this.players = List.of();
               this.overlayCleared = false;
               this.ticks = 4;
            }
         }

         if (msg.startsWith("Party Leader:")) {
            this.partyNames.clear();
         }

         if (msg.startsWith("Party Leader:") || msg.startsWith("Party Members") || msg.startsWith("Party Moderators")) {
            this.parseParty = true;
            this.parsePartyLine(msg);
         } else if (msg.startsWith("-----") && this.parseParty) {
            this.parseParty = false;
         } else if (msg.equalsIgnoreCase("You are not currently in a party.")) {
            this.partyNames.clear();
            this.party = Set.of();
            this.parseParty = false;
         } else if (this.parseParty) {
            this.parsePartyLine(msg);
         }

         Matcher elimination = TEAM_ELIMINATED.matcher(msg);
         if (this.inBedwars && msg.equalsIgnoreCase("You have been eliminated!")) {
            this.selfEliminated = true;
         }

         if (this.inBedwars && msg.endsWith("FINAL KILL!") && Minecraft.getInstance().player != null) {
            String victim = msg.substring(0, msg.indexOf(32));
            if (victim.equalsIgnoreCase(Minecraft.getInstance().player.getName().getString())) {
               this.selfEliminated = true;
            }
         }

         if (elimination.matches() && this.selfTeamMatches(elimination.group(1))) {
            this.teamWiped = true;
         }

         Matcher join = LOBBY_JOIN.matcher(msg);
         if (join.matches()) {
            this.markJoin(join.group(1));
         }

         Matcher pregameJoin = PREGAME_JOIN.matcher(msg);
         if (pregameJoin.matches()) {
            this.markJoin(pregameJoin.group(3));
         }

         if (msg.endsWith(" reconnected.")) {
            this.markJoin(msg.substring(0, msg.length() - " reconnected.".length()));
         }

         Matcher playerEvent = PLAYER_LINE.matcher(msg);
         if (playerEvent.matches()) {
            this.removePlayer(playerEvent.group(1));
         }

         if (this.denickEnabled && this.inBedwars) {
            this.recordDenickEvidence(msg);
         }

         this.recordCombat(msg);
         this.maybePublishGameResult();
         if (msg.contains("Protect your bed and destroy the enemy beds")) {
            this.partyDetectorPregame = true;
         }

         if (msg.equals("The game starts in 1 second!")) {
            this.partyDetectorGameStarting = true;
            this.partyDetectorCounter = 0;
            this.partyDetectorLastJoinAt = 0L;
         }
      }
   }

   boolean shouldHideMessage(String plainText) {
      if (plainText == null) {
         return false;
      }

      String msg = strip(plainText).trim();
      if (this.suppressWhoOutput && msg.startsWith("ONLINE: ")) {
         return true;
      }

      boolean hide = this.suppressPartyOutput
         && (
            msg.startsWith("Party Leader:")
               || msg.startsWith("Party Members")
               || msg.startsWith("Party Moderators")
               || msg.startsWith("-----")
               || msg.equalsIgnoreCase("You are not currently in a party.")
         );
      if (hide && (msg.startsWith("-----") || msg.equalsIgnoreCase("You are not currently in a party."))) {
         this.suppressPartyOutput = false;
      }

      return hide;
   }

   private void discoverPlayers(Minecraft client, LazifyConfig config, PlayerStatsService service, int status) {
      List<PlayerRow> next = new ArrayList<>();
      UUID self = client.player.getUUID();
      long now = System.currentTimeMillis();
      boolean scanTablist = config.getBoolean("autoTablist") && (status != 1 || !config.getBoolean("disableInLobby"));
      Collection<PlayerInfo> tabPlayers = client.getConnection().getOnlinePlayers();
      Map<String, List<PlayerInfo>> tabNames = new HashMap<>();
      this.activeNickUuids.clear();
      this.nickUuidsByName.clear();

      for (PlayerInfo info : tabPlayers) {
         if (info.getProfile() != null && info.getProfile().getId() != null) {
            String profileName = info.getProfile().getName();
            if (profileName != null && !profileName.isBlank()) {
               tabNames.computeIfAbsent(profileName.toLowerCase(Locale.ROOT), ignored -> new ArrayList<>()).add(info);
            }
         }
      }

      if (scanTablist || !this.whoNames.isEmpty()) {
         for (PlayerInfo info : tabPlayers) {
            if (info.getProfile() != null && info.getProfile().getId() != null) {
               UUID uuid = info.getProfile().getId();
               String name = info.getProfile().getName();
               if (name != null && !name.isBlank()) {
                  String normalized = name.toLowerCase(Locale.ROOT);
                  if (scanTablist || this.whoNames.contains(normalized)) {
                     boolean isSelf = uuid.equals(self);
                     if (isSelf) {
                        LegacyGameplayTracker.TeamInfo selfTeam = config.getBoolean("teams")
                           ? teamFor(client, name, info, config.getBoolean("teamPrefix"))
                           : null;
                        if (selfTeam != null) {
                           this.teams.put(uuid.toString(), selfTeam);
                        }
                     }

                     if (this.denickEnabled && !isV4Uuid(uuid)) {
                        this.observeNick(info, name, tabNames);
                     }

                     next.add(this.makeRow(client, config, service, uuid, name, info.getLatency(), isSelf, now));
                  }
               }
            }
         }
      }

      this.pruneInactiveDenicks();
      if (this.denickEnabled && !config.bordicApiKey().isBlank() && status >= 2) {
         this.scanNickWood(client);
      }

      if (config.getBoolean("statFilter") && config.getBoolean("statFilterChat")) {
         double minFkdr = config.getDouble("statFilterMinFkdr");
         int minStars = config.getInt("statFilterMinStars");

         for (PlayerRow row : next) {
            if (!row.self() && row.stats() != null && (!(minFkdr <= 0.0) || minStars > 0)) {
               String fkdrText = row.stats().column("fkdr");
               String starsText = row.stats().column("star");
               if ((!(minFkdr > 0.0) || isNumeric(fkdrText)) && (minStars <= 0 || isNumeric(starsText))) {
                  boolean matches = minFkdr > 0.0 && statNumber(row, "fkdr") >= minFkdr || minStars > 0 && statNumber(row, "star") >= minStars;
                  if (matches && this.filteredAnnouncements.add(row.uuid().toString())) {
                     client.player
                        .sendSystemMessage(Component.literal("Stat filter: " + row.name() + " matches (FKDR " + fkdrText + ", stars " + starsText + ")."));
                  }
               }
            }
         }
      }

      this.players = List.copyOf(next);
   }

   private PlayerRow makeRow(Minecraft client, LazifyConfig config, PlayerStatsService service, UUID uuid, String name, int ping, boolean self, long now) {
      String key = uuid.toString();
      PlayerInfo info = client.getConnection().getPlayerInfo(uuid);
      LegacyGameplayTracker.TeamInfo teamInfo = !config.getBoolean("teams") && !config.getBoolean("teamFkdrChat") && !config.getBoolean("teamThreatChat")
         ? null
         : teamFor(client, name, info, config.getBoolean("teamPrefix"));
      if (teamInfo != null) {
         this.teams.put(key, teamInfo);
      }

      List<Long> seen = this.encounterTimes.computeIfAbsent(key, ignored -> new ArrayList<>());
      long ttl = Math.max(0, config.getInt("encountersTimeoutMins")) * 60000L;
      seen.removeIf(time -> now - time > ttl);
      if (seen.isEmpty() || !this.lobbyId.equals(this.encounterLobby.get(key))) {
         seen.add(now);
         this.encounterLobby.put(key, this.lobbyId);
      }

      long joined = this.joinedAt.computeIfAbsent(key, ignored -> now);
      LegacyGameplayTracker.ResolvedIdentity identity = this.denickEnabled ? this.denickedPlayers.get(uuid) : null;
      UUID statsUuid = identity == null ? uuid : identity.uuid;
      String statsName = identity == null ? name : identity.name;
      service.request(statsUuid, statsName, config.hypixelApiKey(), config.bordicApiKey(), config.urchinApiKey(), config.seraphApiKey());
      LegacyPlayerStats stats = service.stats(statsUuid);
      if (identity != null && stats != null) {
         stats = new LegacyPlayerStats(stats.columns(), true, "denicked", stats.rankPrefix(), stats.provider());
      }

      return new PlayerRow(uuid, name, ping, self, teamInfo == null ? "" : teamInfo.color, seen.size(), stats, service.tag(statsUuid), joined);
   }

   private void observeNick(PlayerInfo info, String name, Map<String, List<PlayerInfo>> tabNames) {
      UUID nickUuid = info.getProfile().getId();
      this.activeNickUuids.add(nickUuid);
      String normalized = name.toLowerCase(Locale.ROOT);
      this.nickUuidsByName.computeIfAbsent(normalized, ignored -> new HashSet<>()).add(nickUuid);
      this.nickEvidence.computeIfAbsent(nickUuid, ignored -> new LegacyGameplayTracker.NickEvidence());
      String skinName = LegacyDenickSupport.skinProfileName(info);
      if (skinName != null) {
         this.queueProfileLookup(nickUuid, "skin|" + skinName.toLowerCase(Locale.ROOT), LegacyDenickSupport.profileByName(skinName));
      }

      Set<UUID> realUuids = new HashSet<>();

      for (PlayerInfo sameName : tabNames.getOrDefault(normalized, List.of())) {
         UUID candidate = sameName.getProfile().getId();
         if (!candidate.equals(nickUuid) && isV4Uuid(candidate)) {
            realUuids.add(candidate);
         }
      }

      if (realUuids.size() == 1) {
         UUID realUuid = realUuids.iterator().next();
         this.queueProfileLookup(nickUuid, "tab|" + realUuid, LegacyDenickSupport.profileByUuid(realUuid));
      }
   }

   private void queueProfileLookup(UUID nickUuid, String evidenceKey, CompletableFuture<ResolvedProfile> lookup) {
      String requestKey = nickUuid + "|" + evidenceKey;
      if (this.profileLookupsStarted.add(requestKey)) {
         long generation = this.denickGeneration;
         String scopeLobby = this.lobbyId;
         Minecraft client = Minecraft.getInstance();
         lookup.whenComplete(
            (profile, failure) -> client.execute(
               () -> {
                  if (failure == null
                     && profile != null
                     && this.denickEnabled
                     && generation == this.denickGeneration
                     && scopeLobby.equals(this.lobbyId)
                     && this.activeNickUuids.contains(nickUuid)) {
                     this.addDenickCandidate(nickUuid, new LegacyGameplayTracker.ResolvedIdentity(profile.uuid(), profile.name()));
                  }
               }
            )
         );
      }
   }

   private void recordDenickEvidence(String msg) {
      for (Entry<String, Set<UUID>> entry : this.nickUuidsByName.entrySet()) {
         if (entry.getValue().size() == 1) {
            UUID nickUuid = entry.getValue().iterator().next();
            if (this.activeNickUuids.contains(nickUuid)) {
               Integer star = LegacyDenickSupport.extractStar(msg, entry.getKey());
               if (star != null && star > 0) {
                  LegacyGameplayTracker.NickEvidence evidence = this.nickEvidence
                     .computeIfAbsent(nickUuid, ignored -> new LegacyGameplayTracker.NickEvidence());
                  evidence.star = star;
               }
            }
         }
      }

      if (this.previousStatus >= 2) {
         KillMatch match = LegacyDenickSupport.detectKillMessage(msg);
         if (match != null && match.killer() != null && !match.killer().isBlank()) {
            Set<UUID> candidates = this.nickUuidsByName.get(match.killer().toLowerCase(Locale.ROOT));
            if (candidates != null && candidates.size() == 1) {
               UUID nickUuid = candidates.iterator().next();
               if (this.activeNickUuids.contains(nickUuid)) {
                  LegacyGameplayTracker.NickEvidence evidence = this.nickEvidence
                     .computeIfAbsent(nickUuid, ignored -> new LegacyGameplayTracker.NickEvidence());
                  if (match.packageId() != null
                     && !match.packageId().isEmpty()
                     && (!"stat".equals(match.packageId()) || evidence.packageId == null || "stat".equals(evidence.packageId))) {
                     evidence.packageId = match.packageId();
                  }

                  if (match.observedFinals() != null) {
                     evidence.finals = match.observedFinals();
                  }

                  if (match.observedBeds() != null) {
                     evidence.beds = match.observedBeds();
                  }
               }
            }
         }
      }
   }

   private void scanNickWood(Minecraft client) {
      for (Player player : client.level.players()) {
         UUID uuid = player.getUUID();
         if (this.activeNickUuids.contains(uuid)) {
            String wood = woodType(player.getMainHandItem());
            if (wood != null) {
               LegacyGameplayTracker.NickEvidence evidence = this.nickEvidence.computeIfAbsent(uuid, ignored -> new LegacyGameplayTracker.NickEvidence());
               if (evidence.wood == null) {
                  evidence.wood = wood;
               }
            }
         }
      }
   }

   private static String woodType(ItemStack stack) {
      if (stack != null && !stack.isEmpty()) {
         Item item = stack.getItem();
         if (item == Items.OAK_PLANKS) {
            return "woodSkin_oak";
         } else if (item == Items.SPRUCE_PLANKS) {
            return "woodSkin_spruce";
         } else if (item == Items.BIRCH_PLANKS) {
            return "woodSkin_birch";
         } else if (item == Items.JUNGLE_PLANKS) {
            return "woodSkin_jungle";
         } else if (item == Items.ACACIA_PLANKS) {
            return "woodSkin_acacia";
         } else if (item == Items.DARK_OAK_PLANKS) {
            return "woodSkin_dark_oak";
         } else if (item == Items.OAK_LOG) {
            return "woodSkin_oak_log";
         } else if (item == Items.SPRUCE_LOG) {
            return "woodSkin_spruce_log";
         } else if (item == Items.BIRCH_LOG) {
            return "woodSkin_birch_log";
         } else if (item == Items.JUNGLE_LOG) {
            return "woodSkin_jungle_log";
         } else if (item == Items.ACACIA_LOG) {
            return "woodSkin_acacia_log";
         } else {
            return item == Items.DARK_OAK_LOG ? "woodSkin_dark_oak_log" : null;
         }
      } else {
         return null;
      }
   }

   private void tryStatDenickForActiveNicks(LazifyConfig config) {
      String apiKey = config.bordicApiKey();
      if (apiKey != null && !apiKey.isBlank()) {
         String keyFingerprint = LegacyDenickSupport.keyFingerprint(apiKey);

         for (UUID nickUuid : this.activeNickUuids) {
            LegacyGameplayTracker.NickEvidence evidence = this.nickEvidence.get(nickUuid);
            if (evidence != null && evidence.packageId != null && evidence.finals != null && evidence.beds != null) {
               String attempt = keyFingerprint
                  + "|"
                  + evidence.packageId
                  + "|"
                  + evidence.finals
                  + "|"
                  + evidence.beds
                  + "|"
                  + evidence.star
                  + "|"
                  + evidence.wood;
               if (!attempt.equals(this.statDenickAttempts.put(nickUuid, attempt))) {
                  String scopeLobby = this.lobbyId;
                  long generation = this.denickGeneration;
                  LegacyDenickSupport.findBordicMatch(apiKey, evidence.packageId, evidence.finals, evidence.beds, evidence.wood, evidence.star)
                     .whenComplete(
                        (result, failure) -> {
                           if (failure == null && result != null && !result.ambiguous()) {
                              Minecraft client = Minecraft.getInstance();
                              client.execute(
                                 () -> {
                                    if (this.denickEnabled
                                       && generation == this.denickGeneration
                                       && scopeLobby.equals(this.lobbyId)
                                       && this.activeNickUuids.contains(nickUuid)
                                       && this.nickEvidence.containsKey(nickUuid)
                                       && attempt.equals(this.statDenickAttempts.get(nickUuid))) {
                                       BordicPlayer player = result.player();
                                       UUID realUuid = LegacyDenickSupport.parseUuid(player.uuid());
                                       if (realUuid != null && realUuid.version() == 4) {
                                          this.addDenickCandidate(nickUuid, new LegacyGameplayTracker.ResolvedIdentity(realUuid, player.name()));
                                       }
                                    }
                                 }
                              );
                           }
                        }
                     );
               }
            }
         }
      }
   }

   private void addDenickCandidate(UUID nickUuid, LegacyGameplayTracker.ResolvedIdentity identity) {
      if (identity.uuid != null && identity.uuid.version() == 4 && identity.name != null && !identity.name.isBlank()) {
         Map<UUID, LegacyGameplayTracker.ResolvedIdentity> candidates = this.denickCandidates.computeIfAbsent(nickUuid, ignored -> new HashMap<>());
         candidates.put(identity.uuid, identity);
         if (candidates.size() == 1) {
            LegacyGameplayTracker.ResolvedIdentity resolved = candidates.values().iterator().next();
            if (!resolved.equals(this.denickedPlayers.put(nickUuid, resolved))) {
               this.refreshNow();
            }
         } else if (this.denickedPlayers.remove(nickUuid) != null) {
            this.statDenickAttempts.remove(nickUuid);
            this.refreshNow();
         }
      }
   }

   private void pruneInactiveDenicks() {
      this.nickEvidence.keySet().removeIf(uuid -> !this.activeNickUuids.contains(uuid));
      this.denickCandidates.keySet().removeIf(uuid -> !this.activeNickUuids.contains(uuid));
      this.denickedPlayers.keySet().removeIf(uuid -> !this.activeNickUuids.contains(uuid));
      this.statDenickAttempts.keySet().removeIf(uuid -> !this.activeNickUuids.contains(uuid));
      this.profileLookupsStarted.removeIf(key -> {
         int separator = key.indexOf(124);
         if (separator <= 0) {
            return true;
         }

         try {
            return !this.activeNickUuids.contains(UUID.fromString(key.substring(0, separator)));
         } catch (IllegalArgumentException malformed) {
            return true;
         }
      });
   }

   private void clearDenickState() {
      this.denickGeneration++;
      this.activeNickUuids.clear();
      this.nickUuidsByName.clear();
      this.nickEvidence.clear();
      this.denickCandidates.clear();
      this.denickedPlayers.clear();
      this.profileLookupsStarted.clear();
      this.statDenickAttempts.clear();
   }

   private static boolean isV4Uuid(UUID uuid) {
      return uuid != null && uuid.version() == 4;
   }

   private static LegacyGameplayTracker.TeamInfo teamFor(Minecraft client, String name, PlayerInfo info, boolean showPrefix) {
      if (client.level == null) {
         return null;
      }

      PlayerTeam team = client.level.getScoreboard().getPlayersTeam(name);
      if (team == null) {
         return null;
      }

      Component prefix = team.getPlayerPrefix();
      Component suffix = team.getPlayerSuffix();
      String formatted = showPrefix && prefix != null ? prefix.getString() + name + (suffix == null ? "" : suffix.getString()) : name;
      String display = info != null && info.getTabListDisplayName() != null ? info.getTabListDisplayName().getString() : name;
      if (!strip(display).equalsIgnoreCase(name)) {
         formatted = display;
      }

      return new LegacyGameplayTracker.TeamInfo(team.getName(), formatted, team.getColor().map(color -> color.getSerializedName()).orElse("white"));
   }

   private static double statNumber(PlayerRow row, String column) {
      if (row.stats() == null) {
         return 0.0;
      }

      try {
         return Double.parseDouble(row.stats().column(column).replaceAll("(?i)\\u00a7[0-9A-FK-ORX]", "").replace(",", "").trim());
      } catch (RuntimeException ignored) {
         return 0.0;
      }
   }

   private static boolean isNumeric(String value) {
      if (value != null && !value.isBlank() && !value.equals("-")) {
         try {
            return Double.isFinite(Double.parseDouble(value.replaceAll("(?i)\\u00a7[0-9A-FK-ORX]", "").replace(",", "").trim()));
         } catch (NumberFormatException ignored) {
            return false;
         }
      } else {
         return false;
      }
   }

   private void tickTeamAlerts(Minecraft client, LazifyConfig config, int status) {
      if (this.lobby && config.getBoolean("dodgeWarning") && !this.dodgeWarned) {
         Set<String> excluded = new HashSet<>(this.partyNames);
         excluded.add(client.player.getUUID().toString().replace("-", ""));
         double total = 0.0;
         int count = 0;

         for (PlayerRow row : this.players) {
            if (!excluded.contains(row.uuid().toString().replace("-", "")) && row.stats() != null) {
               String fkdr = row.stats().column("fkdr");
               if (isNumeric(fkdr)) {
                  total += statNumber(row, "fkdr");
                  count++;
               }
            }
         }

         double threshold = config.getDouble("dodgeThreshold");
         if (count >= 2 && total / count >= threshold) {
            this.dodgeWarned = true;
            client.player
               .sendSystemMessage(
                  Component.literal(String.format(Locale.ROOT, "Lobby dodge warning! Avg FKDR: %.2f (threshold: %.2f)", total / count, threshold))
               );
         }
      }

      if (status == 3 && this.gameStartedAt != 0L && System.currentTimeMillis() - this.gameStartedAt >= 500L) {
         if (!this.teamFkdrSent && config.getBoolean("teamFkdrChat")) {
            Map<String, List<Double>> averages = new LinkedHashMap<>();

            for (PlayerRow row : this.players) {
               if (row.stats() != null && isNumeric(row.stats().column("fkdr"))) {
                  averages.computeIfAbsent(row.team().isBlank() ? "?" : row.team(), ignored -> new ArrayList<>()).add(statNumber(row, "fkdr"));
               }
            }

            if (!averages.isEmpty()) {
               List<String> teams = averages.entrySet()
                  .stream()
                  .sorted(
                     Entry.<String, List<Double>>comparingByValue(
                           Comparator.comparingDouble(values -> values.stream().mapToDouble(Double::doubleValue).average().orElse(0.0))
                        )
                        .reversed()
                  )
                  .map(
                     entry -> formatTeam(entry.getKey())
                        + ": "
                        + String.format(Locale.ROOT, "%.2f", entry.getValue().stream().mapToDouble(Double::doubleValue).average().orElse(0.0))
                  )
                  .toList();
               sendCommand(client, "pc Team FKDRs: " + String.join(" | ", teams));
               this.teamFkdrSent = true;
            }
         }

         if (!this.teamThreatSent && config.getBoolean("teamThreatChat")) {
            this.sendTeamThreat(client, config);
         }
      }
   }

   private void sendTeamThreat(Minecraft client, LazifyConfig config) {
      String selfTeam = this.players.stream().filter(PlayerRow::self).map(PlayerRow::team).filter(teamx -> !teamx.isBlank()).findFirst().orElse("");
      Map<String, LegacyGameplayTracker.ThreatAccumulator> threats = new LinkedHashMap<>();

      for (PlayerRow row : this.players) {
         String team = row.team();
         if (!team.isBlank() && !team.equals(selfTeam) && row.stats() != null) {
            LegacyPlayerStats stats = row.stats();
            double score = Math.min(15.0, statNumber(row, "fkdr")) * config.getDouble("threatFkdrWeight")
               + Math.min(10.0, statNumber(row, "star") / 100.0) * config.getDouble("threatStarWeight")
               + Math.min(8.0, statNumber(row, "winstreaks") / 25.0) * config.getDouble("threatWinstreakWeight")
               + Math.min(5, row.encounters()) * config.getDouble("threatEncounterWeight");
            boolean tagged = row.tag() != null && !row.tag().isBlank();
            if (tagged) {
               score += config.getDouble("threatUrchinWeight");
            }

            boolean nicked = stats.nicked();
            if (nicked) {
               score += config.getDouble("threatNickWeight");
            }

            threats.computeIfAbsent(team, ignored -> new LegacyGameplayTracker.ThreatAccumulator()).add(score, tagged, nicked);
         }
      }

      if (threats.size() >= 2) {
         List<Entry<String, LegacyGameplayTracker.ThreatAccumulator>> ranked = threats.entrySet()
            .stream()
            .sorted(
               (a, b) -> Double.compare(
                  b.getValue().score(config.getDouble("threatTeamSizeWeight")), a.getValue().score(config.getDouble("threatTeamSizeWeight"))
               )
            )
            .toList();
         double threshold = config.getDouble("teamThreatThreshold");
         double top = ranked.get(0).getValue().score(config.getDouble("threatTeamSizeWeight"));
         if (!(top < threshold)) {
            String message = ranked.stream()
               .limit(4L)
               .map(
                  entry -> {
                     LegacyGameplayTracker.ThreatAccumulator threat = entry.getValue();
                     double scorex = threat.score(config.getDouble("threatTeamSizeWeight"));
                     String level = scorex >= threshold * 1.75
                        ? "EXTREME"
                        : (scorex >= threshold * 1.3 ? "HIGH" : (scorex >= threshold ? "ELEVATED" : (scorex >= threshold * 0.65 ? "MEDIUM" : "LOW")));
                     return formatTeam(entry.getKey())
                        + " "
                        + level
                        + " "
                        + String.format(Locale.ROOT, "%.2f", scorex)
                        + " ["
                        + threat.players
                        + "p"
                        + (threat.tagged > 0 ? ", U" + threat.tagged : "")
                        + (threat.nicked > 0 ? ", N" + threat.nicked : "")
                        + "]";
                  }
               )
               .reduce((left, right) -> left + " | " + right)
               .orElse("");
            if (!message.isEmpty()) {
               sendCommand(client, "pc Threat: " + message);
               this.teamThreatSent = true;
            }
         }
      }
   }

   private static String formatTeam(String team) {
      return team.isEmpty() ? "?" : Character.toUpperCase(team.charAt(0)) + team.substring(1).toLowerCase(Locale.ROOT);
   }

   private void tickPartyDetector(Minecraft client) {
      if (this.partyDetectorEnabled
         && this.partyDetectorPregame
         && !this.partyDetectorGameStarting
         && this.partyDetectorShowMissed
         && this.partyDetectorExpected > 0
         && !this.partyDetectorMissedDone) {
         if (++this.partyDetectorMissedTicks >= 20) {
            this.partyDetectorMissedDone = true;
            int missed = Math.max(0, this.partyDetectorExpected - this.partyDetectorCounter);
            if (missed > 0 && client.player != null) {
               client.player.sendSystemMessage(Component.literal("PartyDetector: Missed " + missed + " player" + (missed == 1 ? "" : "s") + "."));
            }
         }
      }
   }

   private void tickCommands(Minecraft client) {
      if (this.whoDelay > 0 && --this.whoDelay == 0) {
         sendCommand(client, "who");
      }

      if (this.partyDelay > 0 && --this.partyDelay == 0) {
         sendCommand(client, "pl");
      }
   }

   private static void sendCommand(Minecraft client, String command) {
      client.execute(() -> {
         if (client.player != null && client.player.connection != null) {
            client.player.connection.sendCommand(command);
         }
      });
   }

   private int status(Minecraft client, List<String> sidebar) {
      Objective objective = client.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
      String title = objective == null ? "" : strip(objective.getDisplayName().getString()).trim();
      if (!title.toUpperCase(Locale.ROOT).startsWith("BED WARS")) {
         return -1;
      }

      String id = extractLobbyId(sidebar);
      if (id.startsWith("L")) {
         return 1;
      }

      for (String raw : sidebar) {
         String line = strip(raw).trim();
         if (line.equals("Waiting...") || line.startsWith("Starting in")) {
            return 2;
         }

         if (isTeamScore(line)) {
            return 3;
         }
      }

      return -1;
   }

   private static List<String> sidebarLines(Minecraft client) {
      Objective objective = client.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
      if (objective == null) {
         return List.of();
      }

      List<PlayerScoreEntry> scores = client.level
         .getScoreboard()
         .listPlayerScores(objective)
         .stream()
         .sorted(Comparator.comparingInt(PlayerScoreEntry::value).reversed())
         .toList();
      List<String> lines = new ArrayList<>(scores.size());

      for (PlayerScoreEntry score : scores) {
         PlayerTeam team = client.level.getScoreboard().getPlayersTeam(score.owner());
         String prefix = team != null && team.getPlayerPrefix() != null ? team.getPlayerPrefix().getString() : "";
         String suffix = team != null && team.getPlayerSuffix() != null ? team.getPlayerSuffix().getString() : "";
         lines.add(prefix + score.owner() + suffix);
      }

      return lines;
   }

   private static int detectMode(List<String> sidebar) {
      for (String raw : sidebar) {
         String line = strip(raw).toLowerCase(Locale.ROOT).trim();
         if (!line.equals("4v4") && !line.contains("2 x 4") && !line.contains("2x4")) {
            if (!line.equals("solo") && !line.equals("solos") && !line.endsWith(" solo")) {
               if (!line.equals("doubles") && !line.endsWith(" doubles")) {
                  if (!line.equals("threes") && !line.contains("3v3v3v3")) {
                     if (!line.equals("fours") && !line.contains("4v4v4v4")) {
                        continue;
                     }

                     return 4;
                  }

                  return 3;
               }

               return 2;
            }

            return 1;
         }

         return 5;
      }

      return 0;
   }

   private static String extractLobbyId(List<String> lines) {
      if (lines == null) {
         return "";
      }

      for (String raw : lines) {
         Matcher matcher = Pattern.compile("\\b(L\\d+)\\b").matcher(strip(raw).trim());
         if (matcher.find()) {
            return matcher.group(1);
         }
      }

      return "";
   }

   private static boolean isTeamScore(String line) {
      return line.matches("(?i)^.{1,3}\\s+(?:Red|Blue|Green|Yellow|Aqua|White|Pink|Gray):.*$");
   }

   private static String strip(String text) {
      return FORMATTING.matcher(text).replaceAll("");
   }

   private void addPartyNames(String text) {
      Minecraft client = Minecraft.getInstance();
      if (text != null && client.getConnection() != null) {
         String roster = strip(text);

         for (PlayerInfo info : client.getConnection().getOnlinePlayers()) {
            if (info.getProfile() != null && info.getProfile().getId() != null) {
               String name = info.getProfile().getName();
               if (name != null && Pattern.compile("(?i)(?<![A-Za-z0-9_])" + Pattern.quote(name) + "(?![A-Za-z0-9_])").matcher(roster).find()) {
                  this.partyNames.add(info.getProfile().getId().toString().replace("-", ""));
               }
            }
         }

         this.party = Set.copyOf(this.partyNames);
      }
   }

   private void parsePartyLine(String line) {
      int colon = line.indexOf(58);
      if (colon >= 0) {
         this.addPartyNames(line.substring(colon + 1).replace("●", " "));
      }
   }

   private void removePlayer(String name) {
      this.players = this.players.stream().filter(row -> !row.name().equalsIgnoreCase(name)).toList();
      String normalized = name.toLowerCase(Locale.ROOT);
      Set<UUID> removedNicks = this.nickUuidsByName.remove(normalized);
      if (removedNicks != null) {
         for (UUID uuid : removedNicks) {
            this.removeNickState(uuid);
         }
      }
   }

   private void removeNickState(UUID uuid) {
      this.activeNickUuids.remove(uuid);
      this.nickEvidence.remove(uuid);
      this.denickCandidates.remove(uuid);
      this.denickedPlayers.remove(uuid);
      this.statDenickAttempts.remove(uuid);
      this.profileLookupsStarted.removeIf(key -> key.startsWith(uuid + "|"));
   }

   private void markJoin(String name) {
      Minecraft client = Minecraft.getInstance();
      if (client.getConnection() != null) {
         for (PlayerInfo info : client.getConnection().getOnlinePlayers()) {
            if (info.getProfile() != null && info.getProfile().getName().equalsIgnoreCase(name)) {
               String key = info.getProfile().getId().toString();
               this.joinedAt.put(key, System.currentTimeMillis());
               this.partyDetectorPregame = true;
               break;
            }
         }
      }
   }

   void onPartyDetectorPlayerJoin(String playerName) {
      Minecraft client = Minecraft.getInstance();
      if (this.partyDetectorEnabled
         && this.partyDetectorPregame
         && !this.partyDetectorGameStarting
         && this.partyDetectorExpected > 0
         && playerName != null
         && !playerName.isBlank()
         && client.player != null
         && !playerName.equalsIgnoreCase(client.player.getName().getString())) {
         long now = System.currentTimeMillis();
         if (this.partyDetectorCounter > 0 && now - this.partyDetectorLastJoinAt > 1000L) {
            this.partyDetectorCounter = 0;
            this.partyDetectorLastJoinAt = 0L;
         } else {
            if (this.partyDetectorCounter == 0) {
               this.partyDetectorLastJoinAt = now;
            }

            this.partyDetectorCounter++;
            if (this.partyDetectorCounter >= this.partyDetectorExpected) {
               client.player.sendSystemMessage(Component.literal("PartyDetector: A party of " + this.partyDetectorCounter + " joined."));
               this.partyDetectorCounter = 0;
               if (this.partyDetectorPing) {
                  client.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 1.2F);
               }

               this.partyDetectorLastJoinAt = 0L;
            }
         }
      }
   }

   private void recordCombat(String msg) {
      if (this.inBedwars) {
         boolean isFinal = msg.endsWith("FINAL KILL!");
         String body = isFinal ? msg.substring(0, msg.length() - "FINAL KILL!".length()).trim() : msg;
         Matcher bed = BED.matcher(body);
         String killer = null;
         LegacyGameplayTracker.Combat type = null;
         if (bed.matches()) {
            killer = bed.group(2);
            type = LegacyGameplayTracker.Combat.BED;
         } else {
            Matcher kill = KILL.matcher(body);
            if (kill.matches()) {
               killer = kill.group(2);
               type = isFinal ? LegacyGameplayTracker.Combat.FINAL : LegacyGameplayTracker.Combat.KILL;
            }
         }

         if (killer != null && type != null) {
            String key = this.findUuid(killer);
            this.combatNames.put(key, killer);
            int[] counts = this.combat.computeIfAbsent(key, ignored -> new LegacyGameplayTracker.CombatCounts()).values;
            if (type == LegacyGameplayTracker.Combat.BED) {
               counts[2]++;
            } else {
               counts[0]++;
               if (isFinal) {
                  counts[1]++;
               }
            }
         }
      }
   }

   private String findUuid(String name) {
      Minecraft client = Minecraft.getInstance();
      if (client.player != null && client.player.getName().getString().equalsIgnoreCase(name)) {
         return client.player.getUUID().toString();
      }

      for (PlayerRow row : this.players) {
         if (row.name().equalsIgnoreCase(name)) {
            return row.uuid().toString();
         }
      }

      return "name:" + name.toLowerCase(Locale.ROOT);
   }

   private boolean selfTeamMatches(String eliminated) {
      String selfTeam = this.selfTeamKey();
      return selfTeam != null && selfTeam.toLowerCase(Locale.ROOT).contains(eliminated.toLowerCase(Locale.ROOT));
   }

   private String selfTeamKey() {
      Minecraft client = Minecraft.getInstance();
      if (client.player == null) {
         return null;
      }

      LegacyGameplayTracker.TeamInfo tracked = this.teams.get(client.player.getUUID().toString());
      if (tracked != null) {
         return tracked.name;
      }

      if (client.level == null) {
         return null;
      }

      PlayerTeam team = client.level.getScoreboard().getPlayersTeam(client.player.getName().getString());
      return team == null ? null : team.getName();
   }

   private void maybePublishGameResult() {
      if (this.gameResultEnabled
         && !this.resultSent
         && this.selfEliminated
         && this.teamWiped
         && this.gameStartedAt != 0L
         && System.currentTimeMillis() - this.gameStartedAt >= 30000L) {
         this.resultSent = true;
         List<Entry<String, LegacyGameplayTracker.CombatCounts>> result = new ArrayList<>(this.combat.entrySet());
         result.sort(
            Comparator.<Entry<String, LegacyGameplayTracker.CombatCounts>>comparingInt(
                  entryx -> ((LegacyGameplayTracker.CombatCounts)entryx.getValue()).values[1]
               )
               .reversed()
               .thenComparing(
                  Comparator.<Entry<String, LegacyGameplayTracker.CombatCounts>>comparingInt(
                        entryx -> ((LegacyGameplayTracker.CombatCounts)entryx.getValue()).values[0]
                     )
                     .reversed()
               )
         );
         List<String> summary = new ArrayList<>();
         String selfTeam = this.selfTeamKey();
         String selfUuid = Minecraft.getInstance().player == null ? "" : Minecraft.getInstance().player.getUUID().toString();

         for (Entry<String, LegacyGameplayTracker.CombatCounts> entry : result) {
            LegacyGameplayTracker.TeamInfo playerTeam = this.teams.get(entry.getKey());
            if (selfTeam == null ? entry.getKey().equals(selfUuid) : playerTeam != null && selfTeam.equals(playerTeam.name)) {
               int[] counts = entry.getValue().values;
               summary.add(
                  this.combatNames.getOrDefault(entry.getKey(), entry.getKey()) + ": " + counts[0] + " kills, " + counts[1] + " finals, " + counts[2] + " beds"
               );
            }
         }

         this.gameResult = List.copyOf(summary);
         Minecraft client = Minecraft.getInstance();
         if (this.gameResultEnabled && client.player != null) {
            client.execute(() -> this.gameResult.forEach(line -> client.player.sendSystemMessage(Component.literal(line))));
         }
      }
   }

   private void clearWorldState() {
      if (this.inBedwars || !this.players.isEmpty() || !this.activeNickUuids.isEmpty() || !this.nickEvidence.isEmpty()) {
         this.onWorldChange();
      }
   }

   private enum Combat {
      KILL,
      FINAL,
      BED;
   }

   private static final class CombatCounts {
      final int[] values = new int[3];

      CombatCounts() {
      }
   }

   private static final class NickEvidence {
      String packageId;
      Integer finals;
      Integer beds;
      Integer star;
      String wood;

      NickEvidence() {
      }
   }

   private record ResolvedIdentity(UUID uuid, String name) {
   }

   private record TeamInfo(String name, String formatted, String color) {
   }

   private static final class ThreatAccumulator {
      double total;
      int players;
      int tagged;
      int nicked;

      ThreatAccumulator() {
      }

      void add(double score, boolean hasTag, boolean isNicked) {
         this.total += score;
         this.players++;
         if (hasTag) {
            this.tagged++;
         }

         if (isNicked) {
            this.nicked++;
         }
      }

      double score(double teamSizeWeight) {
         return this.total / this.players + Math.max(0, this.players - 1) * teamSizeWeight;
      }
   }
}
