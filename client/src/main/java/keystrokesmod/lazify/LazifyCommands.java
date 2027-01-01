package keystrokesmod.lazify;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import keystrokesmod.lazify.BedwarsMonitor.PlayerRow;
import keystrokesmod.lazify.LegacySettingCatalog.Option;
import keystrokesmod.lazify.LegacySettingCatalog.ValueType;
import keystrokesmod.lazify.bridge.LazifyCommandTree.ArgumentType;
import keystrokesmod.lazify.bridge.LazifyCommandTree.CommandDispatcher;
import keystrokesmod.lazify.bridge.LazifyCommandTree.CommandSource;
import keystrokesmod.lazify.bridge.LazifyCommandTree.LiteralArgumentBuilder;
import keystrokesmod.lazify.bridge.LazifyCommandTree.RequiredArgumentBuilder;
import keystrokesmod.lazify.bridge.LazifyCommandTree.StringArgumentType;
import keystrokesmod.lazify.bridge.LazifyHttp.HttpClient;
import keystrokesmod.lazify.bridge.LazifyHttp.HttpRequest;
import keystrokesmod.lazify.bridge.LazifyHttp.HttpResponse;
import keystrokesmod.lazify.bridge.LazifyHttp.HttpClient.Redirect;
import keystrokesmod.lazify.bridge.LazifyHttp.HttpResponse.BodyHandlers;
import keystrokesmod.lazify.bridge.LazifyPlatform.Component;
import keystrokesmod.lazify.bridge.LazifyPlatform.Minecraft;

final class LazifyCommands {
   private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5L)).followRedirects(Redirect.NORMAL).build();
   private static final ExecutorService LOOKUPS = Executors.newSingleThreadExecutor(runnable -> {
      Thread thread = new Thread(runnable, "Lazify profile lookup");
      thread.setDaemon(true);
      return thread;
   });

   private LazifyCommands() {
   }

   static void register(
      CommandDispatcher<CommandSource> dispatcher, LazifyConfig config, BedwarsMonitor monitor, PlayerStatsService statsService, Runnable openSettings
   ) {
      dispatcher.register(root("ov", config, monitor, statsService, openSettings));
      dispatcher.register(root("overlay", config, monitor, statsService, openSettings));
      dispatcher.register(root("lazify", config, monitor, statsService, openSettings));
   }

   private static LiteralArgumentBuilder<CommandSource> root(
      String name, LazifyConfig config, BedwarsMonitor monitor, PlayerStatsService statsService, Runnable openSettings
   ) {
      LiteralArgumentBuilder<CommandSource> root = (((((((LiteralArgumentBuilder.<CommandSource>literal(
                                 name
                              )
                              .executes(context -> {
                                 openSettings.run();
                                 return 1;
                              }))
                           .then(LiteralArgumentBuilder.<CommandSource>literal("help").executes(context -> {
                              help(context.getSource());
                              return 1;
                           })))
                        .then(LiteralArgumentBuilder.<CommandSource>literal("1").executes(context -> {
                           help(context.getSource());
                           return 1;
                        })))
                     .then(LiteralArgumentBuilder.<CommandSource>literal("2").executes(context -> {
                        status(context.getSource(), config, monitor);
                        return 1;
                     })))
                  .then(LiteralArgumentBuilder.<CommandSource>literal("status").executes(context -> {
                     status(context.getSource(), config, monitor);
                     return 1;
                  })))
               .then(LiteralArgumentBuilder.<CommandSource>literal("clear").executes(context -> {
                  monitor.clearOverlay();
                  feedback(context.getSource(), "Cleared tracked players.");
                  return 1;
               })))
            .then(LiteralArgumentBuilder.<CommandSource>literal("reload").executes(string -> {
               config.reload();
               statsService.clear();
               monitor.refreshNow();
               feedback(string.getSource(), "Reloaded Lazify configuration and player data.");
               return 1;
            })))
         .then(
            LiteralArgumentBuilder.<CommandSource>literal("key")
               .then(argument("provider", StringArgumentType.word()).then(argument("key", StringArgumentType.greedyString()).executes(string -> {
                  String string2 = StringArgumentType.getString(string, "provider").toLowerCase(Locale.ROOT);
                  String string3 = StringArgumentType.getString(string, "key").trim();

                  String text = switch (string2) {
                     case "urchin", "coral", "urchin/coral" -> "urchinApiKey";
                     case "seraph" -> "seraphApiKey";
                     case "bordic" -> "bordicApiKey";
                     case "hypixel" -> "hypixelApiKey";
                     default -> null;
                  };
                  if (text == null) {
                     feedback(string.getSource(), "Use /ov key <urchin/coral|seraph|bordic|hypixel> <key>.");
                     return 0;
                  } else {
                     config.setString(text, string3);
                     config.save();
                     statsService.clear();
                     monitor.refreshNow();
                     feedback(string.getSource(), string2 + " API key saved locally.");
                     return 1;
                  }
               })))
         )
         .then(LiteralArgumentBuilder.<CommandSource>literal("tag").then(argument("username", StringArgumentType.word()).executes(list -> {
            String string = StringArgumentType.getString(list, "username");
            resolvePlayer(string, list.getSource(), (value2, string2) -> {
               statsService.request(value2, string2, config.hypixelApiKey(), config.bordicApiKey(), config.urchinApiKey(), config.seraphApiKey());
               LOOKUPS.execute(() -> awaitTag(value2, string2, list.getSource(), statsService));
            });
            return 1;
         })))
         .then(LiteralArgumentBuilder.<CommandSource>literal("tags").executes(value3 -> {
            tagLegend(value3.getSource());
            return 1;
         }))
         .then(LiteralArgumentBuilder.<CommandSource>literal("party").executes(value4 -> {
            List list = monitor.partyMembers().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
            feedback(value4.getSource(), list.isEmpty() ? "No detected party members." : "Detected party: " + String.join(", ", list));
            return 1;
         }))
         .then(
            LiteralArgumentBuilder.<CommandSource>literal("set")
               .then(
                  argument("setting", StringArgumentType.word())
                     .then(
                        argument("value", StringArgumentType.greedyString())
                           .executes(
                              value4 -> setSetting(
                                 value4.getSource(), config, StringArgumentType.getString(value4, "setting"), StringArgumentType.getString(value4, "value")
                              )
                           )
                     )
               )
         );

      for (Option option : LegacySettingCatalog.all()) {
         if (!LegacySettingCatalog.display(option) && !option.key().endsWith("ApiKey")) {
            String command = option.key().toLowerCase(Locale.ROOT);
            LiteralArgumentBuilder<CommandSource> setting = LiteralArgumentBuilder.<CommandSource>literal(command);
            if (option.type() == ValueType.BOOLEAN) {
               setting.executes(list -> {
                  config.setBoolean(option.key(), !config.getBoolean(option.key()));
                  config.save();
                  feedback(list.getSource(), option.label() + " " + (config.getBoolean(option.key()) ? "enabled" : "disabled"));
                  return 1;
               });
            }

            setting.then(valueArgument(option, config));
            root.then(setting);
         }
      }

      return root;
   }

   private static RequiredArgumentBuilder<CommandSource, String> valueArgument(Option option, LazifyConfig config) {
      return argument("value", StringArgumentType.greedyString())
         .executes(context -> setSetting(context.getSource(), config, option.key(), StringArgumentType.getString(context, "value")));
   }

   private static int setSetting(CommandSource source, LazifyConfig config, String name, String raw) {
      Option option = LegacySettingCatalog.all().stream().filter(value2 -> value2.key().equalsIgnoreCase(name)).findFirst().orElse(null);
      if (option != null && !LegacySettingCatalog.display(option)) {
         try {
            switch (option.type()) {
               case BOOLEAN:
                  config.setBoolean(option.key(), parseBoolean(raw));
                  break;
               case INTEGER:
                  config.setInt(option.key(), Integer.parseInt(raw.trim()));
                  break;
               case DECIMAL:
                  config.setDouble(option.key(), Double.parseDouble(raw.trim()));
                  break;
               case TEXT:
                  config.setString(option.key(), raw.trim());
            }

            config.save();
            feedback(source, option.label() + " updated.");
            return 1;
         } catch (IllegalArgumentException e) {
            feedback(source, "Invalid value for " + option.label() + ".");
            return 0;
         }
      } else {
         feedback(source, "Unknown setting: " + name);
         return 0;
      }
   }

   private static boolean parseBoolean(String raw) {
      if (raw.equalsIgnoreCase("true")) {
         return true;
      } else if (raw.equalsIgnoreCase("false")) {
         return false;
      } else {
         throw new IllegalArgumentException("Expected true or false");
      }
   }

   private static void status(CommandSource source, LazifyConfig config, BedwarsMonitor monitor) {
      feedback(source, "Tracked players: " + monitor.players().size() + ".");
      feedback(
         source,
         "API keys configured: Hypixel="
            + !config.hypixelApiKey().isBlank()
            + ", Bordic="
            + !config.bordicApiKey().isBlank()
            + ", Urchin="
            + !config.urchinApiKey().isBlank()
            + ", Seraph="
            + !config.seraphApiKey().isBlank()
            + "."
      );
   }

   private static void resolvePlayer(String username, CommandSource source, LazifyCommands.ResolvedPlayer callback) {
      BedwarsMonitor monitor = LazifyClient.monitor();
      if (monitor != null) {
         PlayerRow row = monitor.players().stream().filter(candidate -> candidate.name().equalsIgnoreCase(username)).findFirst().orElse(null);
         if (row != null) {
            callback.accept(row.uuid(), row.name());
            return;
         }
      }

      LOOKUPS.execute(
         () -> {
            try {
               HttpRequest request = HttpRequest.newBuilder(
                     URI.create("https://api.mojang.com/users/profiles/minecraft/" + URLEncoder.encode(username, StandardCharsets.UTF_8))
                  )
                  .timeout(Duration.ofSeconds(5L))
                  .header("User-Agent", "Modern-Lazify/1.0.0")
                  .GET()
                  .build();
               HttpResponse<String> response = HTTP.send(request, BodyHandlers.ofString());
               if (response.statusCode() != 200) {
                  Minecraft.getInstance().execute(() -> feedback(source, "Could not resolve " + username + " to a Minecraft profile."));
                  return;
               }

               JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
               UUID uuid = uuidFromHex(json.get("id").getAsString());
               String resolved = json.has("name") ? json.get("name").getAsString() : username;
               Minecraft.getInstance().execute(() -> callback.accept(uuid, resolved));
            } catch (InterruptedException e) {
               Thread.currentThread().interrupt();
               Minecraft.getInstance().execute(() -> feedback(source, "Profile lookup was interrupted."));
            } catch (IOException | RuntimeException e) {
               Minecraft.getInstance().execute(() -> feedback(source, "Profile lookup failed: " + e.getMessage()));
            }
         }
      );
   }

   private static UUID uuidFromHex(String hex) {
      if (hex != null && hex.matches("(?i)[0-9a-f]{32}")) {
         return UUID.fromString(
            hex.substring(0, 8) + "-" + hex.substring(8, 12) + "-" + hex.substring(12, 16) + "-" + hex.substring(16, 20) + "-" + hex.substring(20)
         );
      } else {
         throw new IllegalArgumentException("Invalid profile UUID");
      }
   }

   private static void awaitTag(UUID uuid, String name, CommandSource source, PlayerStatsService service) {
      long deadline = System.currentTimeMillis() + Duration.ofSeconds(10L).toMillis();

      while (System.currentTimeMillis() < deadline) {
         String tag = service.tag(uuid);
         if (!tag.isBlank()) {
            String result = tag;
            Minecraft.getInstance().execute(() -> feedback(source, name + " tags: " + result));
            return;
         }

         try {
            Thread.sleep(200L);
         } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
         }
      }

      Minecraft.getInstance().execute(() -> feedback(source, "No tags returned for " + name + " (or tag lookup is still pending)."));
   }

   private static void tagLegend(CommandSource source) {
      feedback(source, "Tag legend: [C] confirmed cheater, [CC] closet cheater, [BC] blatant cheater, [S] sniper, [BL] blacklisted.");
      feedback(source, "Urchin/Coral and Seraph tags need their own configured API keys.");
   }

   private static void help(CommandSource source) {
      feedback(source, "/ov, /overlay, and /lazify open settings; /ov 1 prints help and /ov 2 shows status.");
      feedback(source, "/ov clear, reload, tag <player>, tags, party.");
      feedback(source, "/ov key <provider> <key>; /ov set <setting> <value>.");
   }

   private static void feedback(CommandSource source, String text) {
      source.sendFeedback(Component.literal("[Lazify] " + text));
   }

   private static RequiredArgumentBuilder<CommandSource, String> argument(String name, ArgumentType<String> type) {
      return RequiredArgumentBuilder.argument(name, type);
   }

   @FunctionalInterface
   private interface ResolvedPlayer {
      void accept(UUID uuid, String text);
   }
}
