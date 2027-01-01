package keystrokesmod.utility.hypixel;

import io.github.raveninjection.client.event.game.ClientChatReceivedEvent;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.world.World;

public final class HypixelQueue {
   public static final HypixelQueue INSTANCE = new HypixelQueue();
   private static final String MATCH_START = "Protect your bed and destroy the enemy beds.";
   private Object lastTick;
   private Object lastChat;
   private World world;
   private boolean hypixel;
   private int hypixelCheckTicks;
   private boolean match;
   private HypixelLocation location;
   private int locrawTicks = -1;
   private long locrawSentAt;
   private long ownLocrawUntil;
   private Object queuedBy;
   private String queued;
   private long queuedAt = -1L;
   private long lastQueueAt;

   private HypixelQueue() {
   }

   public HypixelLocation location() {
      return this.location;
   }

   public boolean inMatch() {
      return this.match;
   }

   public World world() {
      return this.world;
   }

   public void tick(Object object) {
      if (object == null || object != this.lastTick) {
         this.lastTick = object;
         Minecraft minecraft = Minecraft.getMinecraft();
         if (minecraft.theWorld != this.world) {
            this.world = minecraft.theWorld;
            this.reset();
            this.hypixel = this.world != null && Utils.isHypixel();
            this.locrawTicks = this.hypixel ? 40 : -1;
         }

         if (this.world != null && minecraft.thePlayer != null) {
            if (!this.hypixel && ++this.hypixelCheckTicks >= 20) {
               this.hypixelCheckTicks = 0;
               this.hypixel = Utils.isHypixel();
               if (this.hypixel) {
                  this.locrawTicks = 40;
               }
            }

            if (this.hypixel) {
               if (this.locrawTicks > 0 && --this.locrawTicks == 0) {
                  this.requestLocraw(minecraft);
               }

               if (this.queuedAt >= 0L && System.currentTimeMillis() >= this.queuedAt) {
                  this.flush(minecraft);
               }
            }
         }
      }
   }

   public void receive(ClientChatReceivedEvent clientChatReceivedEvent) {
      if (clientChatReceivedEvent != this.lastChat) {
         this.lastChat = clientChatReceivedEvent;
         if (clientChatReceivedEvent.type != 2 && clientChatReceivedEvent.message != null && this.hypixel && this.world != null) {
            String unformattedText = HypixelLocation.plain(clientChatReceivedEvent.message.getUnformattedText());
            if (HypixelLocation.looksLikeLocraw(unformattedText)) {
               HypixelLocation hypixelLocation = HypixelLocation.parse(unformattedText);
               if (hypixelLocation != null) {
                  this.location = hypixelLocation;
               }

               if (System.currentTimeMillis() < this.ownLocrawUntil) {
                  clientChatReceivedEvent.setCanceled(true);
               }
            } else {
               if (!this.match && unformattedText.contains("Protect your bed and destroy the enemy beds.")) {
                  this.match = true;
                  this.locrawTicks = 10;
               }
            }
         }
      }
   }

   public boolean schedule(Object object, String text, long time) {
      if (text == null) {
         return false;
      }

      long time2 = System.currentTimeMillis();
      this.queuedBy = object;
      this.queued = text;
      this.queuedAt = Math.max(time2 + Math.max(0L, Math.min(10000L, time)), this.lastQueueAt + 4000L);
      return true;
   }

   public boolean pending() {
      return this.queued != null;
   }

   public void cancel(Object object) {
      if (object == null || object == this.queuedBy) {
         this.queuedBy = null;
         this.queued = null;
         this.queuedAt = -1L;
      }
   }

   private void flush(Minecraft minecraft) {
      String queued2 = this.queued;
      this.cancel(null);
      if (queued2 != null) {
         minecraft.thePlayer.sendChatMessage(queued2);
         this.lastQueueAt = System.currentTimeMillis();
         this.locrawTicks = 40;
      }
   }

   private void requestLocraw(Minecraft minecraft) {
      long time = System.currentTimeMillis();
      if (time - this.locrawSentAt < 2500L) {
         this.locrawTicks = 30;
      } else {
         this.locrawSentAt = time;
         this.ownLocrawUntil = time + 5000L;
         minecraft.thePlayer.sendChatMessage("/locraw");
      }
   }

   private void reset() {
      this.match = false;
      this.location = null;
      this.ownLocrawUntil = 0L;
      this.hypixelCheckTicks = 0;
      this.cancel(null);
   }
}
