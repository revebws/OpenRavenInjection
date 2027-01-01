package keystrokesmod.slinky.module;

import java.util.List;
import keystrokesmod.slinky.setting.BooleanSetting;
import keystrokesmod.slinky.setting.ChoiceSetting;
import keystrokesmod.slinky.setting.ColorSetting;
import keystrokesmod.slinky.setting.NumberSetting;
import keystrokesmod.slinky.setting.RangeSetting;
import keystrokesmod.slinky.setting.Setting;
import keystrokesmod.slinky.setting.StringListSetting;
import keystrokesmod.slinky.setting.ColorSetting.Value;

public abstract class EvidenceModule extends Module {
   protected EvidenceModule(String id, String name, ModuleCategory category) {
      super(id, name, "Recovered " + name + " behavior", category);

      for (Setting<?> setting : EvidenceCatalog.settings(name)) {
         this.add(setting);
      }
   }

   protected final boolean flag(String key) {
      return ((BooleanSetting)this.findSetting(key)).isEnabled();
   }

   protected final float number(String key) {
      return ((NumberSetting)this.findSetting(key)).floatValue();
   }

   protected final int choice(String key) {
      return ((ChoiceSetting)this.findSetting(key)).index();
   }

   protected final RangeSetting.Value range(String key) {
      return ((RangeSetting)this.findSetting(key)).get();
   }

   protected final List<String> names(String key) {
      return ((StringListSetting)this.findSetting(key)).get();
   }

   protected final Value color(String key) {
      return ((ColorSetting)this.findSetting(key)).get();
   }
}
