package keystrokesmod.module.impl.client;

import com.google.gson.JsonObject;
import io.github.raveninjection.client.discord.DiscordIPC;
import io.github.raveninjection.client.discord.RichPresence;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.TickEvent.ClientTickEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.TextSetting;

public final class DiscordRPC extends Module {
   private static final String DEFAULT_APPLICATION_ID = "1578724308677824573";
   private final TextSetting applicationId;
   private final ExecutorService worker = Executors.newSingleThreadExecutor(value -> {
      Thread thread = new Thread(value, "Raven Discord RPC");
      thread.setDaemon(true);
      return thread;
   });
   private volatile boolean active;
   private volatile boolean connecting;
   private volatile boolean connectionOpen;
   private volatile String activityState = "Main menu";
   private volatile int enabledModuleCount;
   private long startedAt;
   private int retryTicks;

   public DiscordRPC() {
      super("Discord RPC", category.client);
      this.liteModule = true;
      DiscordIPC.setOnError((value, value2) -> this.connectionOpen = false);
      this.registerSetting(new DescriptionSetting("Uses this Discord application ID and shows the enabled module count."));
      this.registerSetting(this.applicationId = new TextSetting("Application ID", "1578724308677824573", "Discord application ID", 20, this::restart) {
         @Override
         public void loadProfile(JsonObject jsonObject) {
            if (jsonObject != null) {
               super.loadProfile(jsonObject);
            }

            if (this.getText().trim().isEmpty()) {
               this.setText("1578724308677824573");
            }
         }
      });
   }

   @Override
   public boolean canBeEnabled() {
      return super.canBeEnabled() && this.parseApplicationId() != null;
   }

   @Override
   public void onEnable() {
      this.active = true;
      this.startedAt = System.currentTimeMillis() / 1000L;
      this.retryTicks = 0;
      this.activityState = mc.theWorld == null ? "Main menu" : "In a world";
      this.enabledModuleCount = this.countEnabledModules();
      this.connect();
   }

   @Override
   public void onDisable() {
      this.active = false;
      this.connectionOpen = false;
      this.worker.execute(DiscordIPC::stop);
   }

   @SubscribeEvent
   public void onTick(ClientTickEvent clientTickEvent) {
      if (this.active && clientTickEvent.phase == Phase.END) {
         String text = mc.theWorld == null ? "Main menu" : "In a world";
         if (!text.equals(this.activityState)) {
            this.activityState = text;
            this.publish();
         }

         int index = this.countEnabledModules();
         if (index != this.enabledModuleCount) {
            this.enabledModuleCount = index;
            this.publish();
         }

         if (!this.connectionOpen && ++this.retryTicks >= 200) {
            this.retryTicks = 0;
            this.connect();
         }
      }
   }

   private void restart() {
      if (this.isEnabled()) {
         Long long2 = this.parseApplicationId();
         if (long2 == null) {
            this.active = false;
            this.connectionOpen = false;
            this.worker.execute(DiscordIPC::stop);
         } else {
            this.active = true;
            this.connectionOpen = false;
            this.retryTicks = 0;
            this.connecting = true;
            this.worker.execute(() -> {
               try {
                  DiscordIPC.stop();
                  if (this.active) {
                     this.openConnection(long2);
                  }
               } catch (RuntimeException exception) {
                  this.connectionOpen = false;
               } finally {
                  this.connecting = false;
               }
            });
         }
      }
   }

   private void connect() {
      Long long2 = this.parseApplicationId();
      if (this.active && long2 != null && !this.connecting) {
         this.connecting = true;
         this.worker.execute(() -> {
            try {
               DiscordIPC.stop();
               if (this.active) {
                  this.openConnection(long2);
                  return;
               }
            } catch (RuntimeException exception) {
               this.connectionOpen = false;
               return;
            } finally {
               this.connecting = false;
            }
         });
      }
   }

   private void openConnection(long time) {
      if (this.active) {
         this.connectionOpen = DiscordIPC.start(time, null);
         if (this.connectionOpen) {
            this.publish();
         }
      }
   }

   private void publish() {
      if (this.active && this.connectionOpen) {
         this.worker.execute(() -> {
            if (this.active && this.connectionOpen) {
               RichPresence richPresence = new RichPresence();
               richPresence.setDetails(this.moduleCountText());
               richPresence.setState(this.activityState);
               richPresence.setStart(this.startedAt);
               DiscordIPC.setActivity(richPresence);
            }
         });
      }
   }

   private int countEnabledModules() {
      int index = 0;

      for (Module module : ModuleManager.modules) {
         if (module != this && module.isEnabled()) {
            index++;
         }
      }

      return index;
   }

   private String moduleCountText() {
      return this.enabledModuleCount + (this.enabledModuleCount == 1 ? " module enabled" : " modules enabled");
   }

   private Long parseApplicationId() {
      String text = this.applicationId == null ? "" : this.applicationId.getText().trim();
      if (!text.matches("[0-9]{17,20}")) {
         return null;
      }

      try {
         return Long.parseLong(text);
      } catch (NumberFormatException exception) {
         return null;
      }
   }
}
