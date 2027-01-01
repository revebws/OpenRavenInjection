package keystrokesmod.module.impl.minigames;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.ClientChatReceivedEvent;
import io.github.raveninjection.client.event.game.EntityJoinWorldEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import java.util.ArrayList;
import keystrokesmod.lazify.LazifyClient;
import keystrokesmod.lazify.StatsTable.Column;
import keystrokesmod.lazify.StatsTable.Style;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import net.minecraft.entity.player.EntityPlayer;

public final class Overlay extends Module {
   public static final int RESOURCES_OFF = 0;
   public static final int RESOURCES_TAB = 1;
   public static final int RESOURCES_SCOREBOARD = 2;
   private final ButtonSetting table;
   private final SliderSetting opacity;
   private final ColorSetting color;
   private final ButtonSetting[] columns = new ButtonSetting[Column.values().length];
   private final SliderSetting resources;
   private final ButtonSetting diamonds;
   private final ButtonSetting emeralds;

   public Overlay() {
      super("Overlay", category.minigames);
      this.registerSetting(new DescriptionSetting("Bed Wars stats table on Tab. L: stats settings."));
      this.registerSetting(new ButtonSetting("Open settings", LazifyClient::openSettings));
      this.registerSetting(new ButtonSetting("Refresh players", LazifyClient::refresh));
      GroupSetting groupSetting = new GroupSetting("Tab table");
      this.registerSetting(groupSetting);
      this.registerSetting(this.table = new ButtonSetting(groupSetting, "Replace Tab", true));
      this.registerSetting(this.opacity = new SliderSetting(groupSetting, "Opacity", "%", 60.0, 0.0, 100.0, 1.0));
      this.registerSetting(this.color = new ColorSetting(groupSetting, "Color", 15, 19, 22));

      for (Column column : Column.values()) {
         boolean flag = column != Column.KDR && column != Column.BBLR && column != Column.INDEX;
         this.registerSetting(this.columns[column.ordinal()] = new ButtonSetting(groupSetting, "Show " + column.title(), flag));
      }

      GroupSetting groupSetting2 = new GroupSetting("Resource timers");
      this.registerSetting(groupSetting2);
      this.registerSetting(this.resources = new SliderSetting(groupSetting2, "Location", 1, new String[]{"Off", "Tab", "Scoreboard"}));
      this.registerSetting(this.diamonds = new ButtonSetting(groupSetting2, "Diamonds", true));
      this.registerSetting(this.emeralds = new ButtonSetting(groupSetting2, "Emeralds", true));
   }

   public boolean tableEnabled() {
      return this.table.isToggled();
   }

   public int resourceLocation() {
      return (int)this.resources.getInput();
   }

   public boolean showDiamonds() {
      return this.diamonds.isToggled();
   }

   public boolean showEmeralds() {
      return this.emeralds.isToggled();
   }

   public Style tableStyle(String text) {
      ArrayList arrayList = new ArrayList();

      for (Column column : Column.values()) {
         if (this.columns[column.ordinal()].isToggled()) {
            arrayList.add(column);
         }
      }

      return new Style(arrayList, (int)this.opacity.getInput(), this.color.getRGB(), text);
   }

   @Override
   public void onEnable() {
      LazifyClient.start();
   }

   @Override
   public void onDisable() {
      LazifyClient.stop();
   }

   @Override
   public void onUpdate() {
      LazifyClient.tick();
   }

   @SubscribeEvent
   public void chat(ClientChatReceivedEvent event) {
      if (event.message != null && LazifyClient.message(event.message.getUnformattedText())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   public void join(EntityJoinWorldEvent event) {
      if (event.entity instanceof EntityPlayer && event.entity != mc.thePlayer) {
         LazifyClient.playerJoined(event.entity.getName());
      }
   }

   @SubscribeEvent
   public void unload(Unload event) {
      LazifyClient.worldChanged();
   }
}
