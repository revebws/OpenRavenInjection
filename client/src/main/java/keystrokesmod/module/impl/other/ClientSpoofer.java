package keystrokesmod.module.impl.other;

import io.github.raveninjection.client.event.SubscribeEvent;
import java.util.Random;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.TextSetting;
import keystrokesmod.utility.PacketUtils;
import net.minecraft.network.play.client.C15PacketClientSettings;

public class ClientSpoofer extends Module {
   private static final String[] LANGUAGES = new String[]{"en_us", "en_gb", "de_de", "fr_fr", "es_es", "nl_nl"};
   private TextSetting brand;
   private ButtonSetting spoofSettings;
   private String spoofedLanguage;
   private int spoofedViewDistance;

   public ClientSpoofer() {
      super("ClientSpoofer", category.other);
      this.registerSetting(this.brand = new TextSetting("Brand", "oneclient", "client brand", 16));
      this.registerSetting(this.spoofSettings = new ButtonSetting("Spoof settings", true));
   }

   @Override
   public void onEnable() {
      Random random = new Random();
      this.spoofedLanguage = LANGUAGES[random.nextInt(LANGUAGES.length)];
      this.spoofedViewDistance = 2 + random.nextInt(15);
   }

   @Override
   public String getInfo() {
      return this.brand.getText();
   }

   public String getBrand() {
      return this.brand.getText();
   }

   @SubscribeEvent
   public void onSendPacket(SendPacketEvent event) {
      if (this.spoofSettings.isToggled() && event.getPacket() instanceof C15PacketClientSettings) {
         C15PacketClientSettings packet = (C15PacketClientSettings)event.getPacket();
         event.setCanceled(true);
         PacketUtils.sendPacketNoEvent(
            new C15PacketClientSettings(
               this.spoofedLanguage, this.spoofedViewDistance, packet.getChatVisibility(), packet.isColorsEnabled(), packet.getModelPartFlags()
            )
         );
      }
   }
}
