package keystrokesmod.module.impl.player;

import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.client.entity.EntityPlayerSP;

public final class ToggleSounds extends Module {
   public final SliderSetting mode;
   public final SliderSetting volume;

   public ToggleSounds() {
      super("ToggleSounds", category.player);
      this.liteModule = true;
      this.closetModule = true;
      this.registerSetting(this.mode = new SliderSetting("Mode", 0, new String[]{"Minecraft", "Sigma"}));
      this.registerSetting(this.volume = new SliderSetting("Volume", "%", 100.0, 0.0, 100.0, 1.0));
   }

   public static void changed(Module module, boolean enabled) {
      ToggleSounds sounds = ModuleManager.toggleSounds;
      if (sounds != null && (sounds.isEnabled() || module == sounds) && module.canBeEnabled() && Utils.nullCheck() && mc.getRenderViewEntity() != null) {
         float volume = (float)sounds.volume.getInput() / 100.0F;
         if (!(volume <= 0.0F)) {
            String sound = sounds.mode.getInput() == 0.0 ? "random.click" : (enabled ? "raveninjection:toggle_enable" : "raveninjection:toggle_disable");
            EntityPlayerSP player = mc.thePlayer;
            if (mc.isCallingFromMinecraftThread()) {
               player.playSound(sound, volume, 1.0F);
            } else {
               mc.addScheduledTask(() -> {
                  if (mc.thePlayer == player && Utils.nullCheck() && mc.getRenderViewEntity() != null) {
                     player.playSound(sound, volume, 1.0F);
                  }
               });
            }
         }
      }
   }
}
