package keystrokesmod.module.impl.network;

import io.github.raveninjection.client.event.SubscribeEvent;
import keystrokesmod.Raven;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;

public class Limbo extends Module {
   private final ButtonSetting lock;

   public Limbo() {
      super("Limbo", category.network);
      this.registerSetting(new DescriptionSetting("Sends you to Hypixel limbo."));
      this.registerSetting(this.lock = new ButtonSetting("Lock", true));
   }

   @Override
   public void onEnable() {
      if (this.lock.isToggled()) {
         Utils.sendMessage("&cDisable 'Lock' to enable.");
         this.disable();
      } else {
         if (!Utils.nullCheck() || mc.getNetHandler() == null || !Utils.isHypixel()) {
            Utils.sendMessage("&cMust be on Hypixel.");
            this.disable();
         }
      }
   }

   @SubscribeEvent
   public void onPreUpdate(PreUpdateEvent event) {
      try {
         if (Utils.nullCheck() && mc.getNetHandler() != null && Utils.isHypixel()) {
            Raven.lagHandler.sendThroughLag(new C08PacketPlayerBlockPlacement());
         }
      } finally {
         this.disable();
      }
   }
}
