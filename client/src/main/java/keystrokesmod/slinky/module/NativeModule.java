package keystrokesmod.slinky.module;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Map.Entry;
import keystrokesmod.Raven;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.BlockListSetting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.ItemListSetting;
import keystrokesmod.module.setting.impl.KeySetting;
import keystrokesmod.module.setting.impl.PlayerListSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.module.setting.impl.TextSetting;
import keystrokesmod.slinky.client.ClientContext;
import keystrokesmod.slinky.client.KeyNames;
import keystrokesmod.slinky.client.render.CanvasFonts;
import keystrokesmod.slinky.client.render.DrawPlan;
import keystrokesmod.slinky.client.render.GuiPresentation;
import keystrokesmod.slinky.client.render.GuiWidgets;
import keystrokesmod.slinky.client.render.RecoveredGui;
import keystrokesmod.slinky.client.render.GuiPresentation.Binding;
import keystrokesmod.slinky.client.render.RecoveredGui.Layout;
import keystrokesmod.slinky.client.render.RecoveredGui.Runtime;
import keystrokesmod.slinky.client.render.RenderMath.Rect;
import keystrokesmod.slinky.module.RecoveredUiLayout.Control;
import keystrokesmod.slinky.setting.BooleanSetting;
import keystrokesmod.slinky.setting.ChoiceSetting;
import keystrokesmod.slinky.setting.NumberSetting;
import keystrokesmod.slinky.setting.StringListSetting;
import keystrokesmod.slinky.setting.ColorSetting.Value;
import keystrokesmod.utility.PlayerRelationsManager;

public final class NativeModule extends Module {
   private final keystrokesmod.module.Module host;
   private final Map<keystrokesmod.slinky.setting.Setting<?>, Setting> settings = new LinkedHashMap<>();
   private final Map<keystrokesmod.slinky.setting.Setting<?>, Object> synchronizedValues = new IdentityHashMap<>();
   private final Map<keystrokesmod.slinky.setting.Setting<?>, Binding> bindings = new IdentityHashMap<>();
   private final Map<ChoiceSetting, NativeModule.NativeChoice> choices = new IdentityHashMap<>();
   private final GuiPresentation presentation = new GuiPresentation(CanvasFonts::width, true);

   public NativeModule(keystrokesmod.module.Module host) {
      super(
         "host:" + host.getName(), host.getName().equals("Gui") ? "Client GUI" : host.getName(), "Settings for " + host.getName() + ".", ModuleCategory.UNKNOWN
      );
      this.host = host;
      List<Setting> all = new ArrayList<>(host.getSettings());

      for (int i = 0; i < all.size(); i++) {
         Setting original = all.get(i);
         if (original instanceof GroupSetting) {
            for (Setting child : ((GroupSetting)original).getSettings()) {
               if (!all.contains(child)) {
                  all.add(child);
               }
            }
         } else {
            String key = "setting_" + i;
            keystrokesmod.slinky.setting.Setting<?> converted;
            if (original instanceof ButtonSetting && !((ButtonSetting)original).isMethodButton) {
               converted = new BooleanSetting(key, original.getName(), ((ButtonSetting)original).isToggled());
            } else if (original instanceof SliderSetting slider) {
               converted = slider.isString ? this.choiceView(key, slider) : numberView(key, slider);
            } else if (original instanceof ColorSetting) {
               converted = new keystrokesmod.slinky.setting.ColorSetting(key, original.getName());
            } else {
               converted = new StringListSetting(key, original.getName(), new ArrayList<>());
            }

            this.add(converted);
            this.settings.put(converted, original);
         }
      }

      this.synchronize();
   }

   private static NumberSetting numberView(String key, SliderSetting slider) {
      float minimum = (float)slider.getMin();
      float maximum = (float)slider.getMax();
      float initial = (float)Math.max(slider.getMin(), Math.min(slider.getMax(), slider.getInput()));
      return new NumberSetting(key, slider.getName(), initial, minimum, maximum, slider.getInterval());
   }

   private ChoiceSetting choiceView(String key, SliderSetting slider) {
      NativeModule.NativeChoice binding = new NativeModule.NativeChoice(key, slider);
      this.choices.put(binding.view, binding);
      return binding.view;
   }

   @Override
   public int metadataCategory() {
      switch (this.host.moduleCategory()) {
         case combat:
            return 0;
         case movement:
            return 1;
         case render:
            return 2;
         case player:
         case world:
            return 3;
         default:
            return 4;
      }
   }

   @Override
   public int descriptorFlags() {
      return (this.host.canBeEnabled() ? 0 : 2) | 8;
   }

   @Override
   public boolean isEnabled() {
      return this.host.isEnabled();
   }

   @Override
   public int getBinding() {
      return KeyNames.toNative(this.host.getKeycode());
   }

   @Override
   public void setBinding(int key) {
      this.host.setBind(KeyNames.toGame(key));
   }

   @Override
   public String statusText() {
      return this.host.getInfo();
   }

   private void synchronize() {
      this.host.guiUpdate();

      for (Entry<keystrokesmod.slinky.setting.Setting<?>, Setting> entry : this.settings.entrySet()) {
         keystrokesmod.slinky.setting.Setting<?> value = entry.getKey();
         Setting original = entry.getValue();
         if (value instanceof BooleanSetting) {
            ((BooleanSetting)value).set(((ButtonSetting)original).isToggled());
         } else if (value instanceof ChoiceSetting) {
            this.choices.get(value).synchronize();
         } else if (value instanceof NumberSetting) {
            ((NumberSetting)value).loadNumber(((SliderSetting)original).getInput());
         } else if (value instanceof keystrokesmod.slinky.setting.ColorSetting) {
            ColorSetting color = (ColorSetting)original;
            ((keystrokesmod.slinky.setting.ColorSetting)value).set(new Value(color.getRed() / 255.0F, color.getGreen() / 255.0F, color.getBlue() / 255.0F));
         } else if (original instanceof keystrokesmod.module.setting.impl.StringListSetting) {
            ((StringListSetting)value).set(new ArrayList<>(((keystrokesmod.module.setting.impl.StringListSetting)original).getEntries()));
         } else if (original instanceof BlockListSetting) {
            ((StringListSetting)value).set(new ArrayList<>(((BlockListSetting)original).getBlocks()));
         } else if (original instanceof PlayerListSetting) {
            List<String> players = new ArrayList<>();

            for (PlayerRelationsManager.PlayerEntry player : ((PlayerListSetting)original).getEntries()) {
               players.add(player.getDisplayName());
            }

            ((StringListSetting)value).set(players);
         }

         this.synchronizedValues.put(value, value.get());
      }
   }

   public List<Control> controls() {
      List<Control> result = new ArrayList<>();

      for (Entry<keystrokesmod.slinky.setting.Setting<?>, Setting> row : this.settings.entrySet()) {
         if (row.getValue().visible) {
            result.add(new Control(null, row.getKey()));
         }
      }

      return result;
   }

   public List<String> order() {
      this.synchronize();
      List<String> result = new ArrayList<>();

      for (keystrokesmod.slinky.setting.Setting<?> setting : this.settings.keySet()) {
         result.add(setting.getKey());
      }

      return result;
   }

   public JsonObject metadata(keystrokesmod.slinky.setting.Setting<?> setting) {
      JsonObject result = new JsonObject();
      result.addProperty("label", setting.getLabel());
      result.addProperty("flag", 0);
      result.addProperty("suggestions_endpoint_present", false);
      if (setting instanceof NumberSetting) {
         SliderSetting nativeSetting = (SliderSetting)this.settings.get(setting);
         result.addProperty("format", nativeSetting.getInterval() >= 1.0 ? "%.0f" : "%.2f");
      }

      return result;
   }

   public JsonObject schema(keystrokesmod.slinky.setting.Setting<?> setting) {
      JsonObject result = new JsonObject();
      if (setting instanceof NumberSetting) {
         JsonObject step = new JsonObject();
         step.addProperty("value", ((NumberSetting)setting).getStep());
         result.add("step_observation", step);
      }

      return result;
   }

   @Override
   public boolean afterSettingControl(String key, ClientContext context) {
      keystrokesmod.slinky.setting.Setting<?> value = this.findSetting(key);
      if (Objects.equals(this.synchronizedValues.get(value), value.get())) {
         return false;
      }

      Setting original = this.settings.get(value);
      if (value instanceof BooleanSetting) {
         ButtonSetting button = (ButtonSetting)original;
         boolean changed = button.isToggled() != ((BooleanSetting)value).isEnabled();
         if (changed) {
            button.setEnabled(((BooleanSetting)value).isEnabled());
            this.host.guiButtonToggled(button);
         }
      } else if (value instanceof ChoiceSetting || value instanceof NumberSetting) {
         SliderSetting slider = (SliderSetting)original;
         double next = value instanceof ChoiceSetting ? this.choices.get(value).hostIndex() : ((NumberSetting)value).doubleValue();
         if (slider.getInput() != next) {
            if (next == -1.0 && slider.canBeDisabled) {
               slider.setValueRawWithEvent(-1.0);
            } else {
               slider.setValueWithEvent(next);
            }

            this.host.onSlide(slider);
         }
      } else if (value instanceof keystrokesmod.slinky.setting.ColorSetting) {
         Value color = ((keystrokesmod.slinky.setting.ColorSetting)value).get();
         ((ColorSetting)original).setColor(Math.round(color.red * 255.0F), Math.round(color.green * 255.0F), Math.round(color.blue * 255.0F));
      } else if (original instanceof keystrokesmod.module.setting.impl.StringListSetting list) {
         list.clearEntries();

         for (String item : ((StringListSetting)value).get()) {
            list.addEntry(item);
         }
      } else if (original instanceof BlockListSetting list) {
         List<String> next = ((StringListSetting)value).get();

         for (String item : new ArrayList<>(list.getBlocks())) {
            if (!next.contains(item)) {
               if (list instanceof ItemListSetting) {
                  ((ItemListSetting)list).removeItem(item);
               } else {
                  list.removeBlock(item);
               }
            }
         }

         for (String item : next) {
            if (!list.getBlocks().contains(item)) {
               if (list instanceof ItemListSetting) {
                  ((ItemListSetting)list).addItem(item);
               } else {
                  list.addBlock(item);
               }
            }
         }
      } else if (original instanceof PlayerListSetting list) {
         List<String> next = ((StringListSetting)value).get();
         List<String> old = new ArrayList<>();

         for (PlayerRelationsManager.PlayerEntry player : list.getEntries()) {
            old.add(player.getDisplayName());
         }

         for (String player : old) {
            if (!next.contains(player)) {
               list.removePlayer(player);
            }
         }

         for (String player : next) {
            if (!old.contains(player)) {
               list.addPlayer(player);
            }
         }
      }

      this.synchronizedValues.put(value, value.get());
      return false;
   }

   public boolean drawSpecial(
      keystrokesmod.slinky.setting.Setting<?> setting, Runtime state, DrawPlan plan, Layout layout, float[] accent, double now, GuiWidgets widgets
   ) {
      Setting original = this.settings.get(setting);
      if (original instanceof ButtonSetting && ((ButtonSetting)original).isMethodButton) {
         Rect row = layout.next(26.0F);
         this.button(plan, row, original.getName(), state.hover(row));
         if (state.click(row)) {
            ((ButtonSetting)original).runMethod();
         }
      } else if (original instanceof TextSetting text) {
         Rect row = layout.next(26.0F);
         this.button(plan, row, original.getName() + ": " + text.getText(), state.hover(row));
         if (state.click(row)) {
            state.beginText(original.getName(), setting, RecoveredGui::catalogFilter, next -> {
               if (next != null) {
                  text.setText(next);
                  this.changed();
               }
            }, now);
         }
      } else if (original instanceof KeySetting) {
         Binding binding = this.bindings
            .computeIfAbsent(setting, ignored -> new Binding(KeyNames.toNative(((KeySetting)original).getKey()), false, setting, key -> {
               ((KeySetting)original).setKey(KeyNames.toGame(key));
               this.changed();
            }));
         Rect row = layout.next(22.0F);
         this.presentation.text(plan, original.getName(), row, 0, 0, 14.0F, -2039584);
         if (state.mode != 1 || state.identity != setting) {
            binding.key = KeyNames.toNative(((KeySetting)original).getKey());
         }

         this.presentation.binding(state, plan, binding, row, accent, false);
      } else if (original instanceof DescriptionSetting) {
         widgets.section(plan, layout, original.getName());
      } else {
         if (!(setting instanceof StringListSetting)
            || original instanceof BlockListSetting
            || original instanceof keystrokesmod.module.setting.impl.StringListSetting
            || original instanceof PlayerListSetting) {
            return false;
         }

         Rect row = layout.next(26.0F);
         this.button(plan, row, original.getName() + " ...", state.hover(row));
         if (state.click(row)) {
            state.beginPrompt("This setting uses the client editor. Disable Slinky to edit it in Client GUI.", () -> {}, now);
         }
      }

      return true;
   }

   private void button(DrawPlan plan, Rect row, String text, boolean hover) {
      float shade = hover ? 0.24F : 0.18F;
      plan.color(shade, shade, shade, 1.0F).rect(row.x, row.y, row.width, row.height, 5.0F);
      this.presentation.text(plan, text, row.inset(5.0F), 0, 0, 14.0F, -2039584);
   }

   private void changed() {
      if (Raven.currentProfile != null) {
         Raven.currentProfile.getModule().saved = false;
      }
   }

   private static final class NativeChoice {
      private static final String[] EMPTY_OPTIONS = new String[]{""};
      final SliderSetting host;
      final ChoiceSetting view;
      private String[] labels;
      private boolean disabled;

      NativeChoice(String key, SliderSetting host) {
         this.host = host;
         this.labels = (String[])this.sourceOptions().clone();
         this.disabled = host.canBeDisabled;
         this.view = new ChoiceSetting(key, host.getName(), this.viewIndex(), this.displayOptions());
      }

      private String[] sourceOptions() {
         String[] values = this.host.getOptions();
         return values != null && values.length != 0 ? values : EMPTY_OPTIONS;
      }

      private String[] displayOptions() {
         if (!this.disabled) {
            return this.labels;
         }

         String[] values = new String[this.labels.length + 1];
         values[0] = "Disabled";
         System.arraycopy(this.labels, 0, values, 1, this.labels.length);
         return values;
      }

      private int viewIndex() {
         int minimum = this.disabled ? -1 : 0;
         int index = (int)Math.max(minimum, Math.min(this.labels.length - 1, Math.round(this.host.getInput())));
         return index + (this.disabled ? 1 : 0);
      }

      void synchronize() {
         if (this.disabled != this.host.canBeDisabled || !Arrays.equals(this.labels, this.sourceOptions())) {
            this.labels = (String[])this.sourceOptions().clone();
            this.disabled = this.host.canBeDisabled;
            this.view.setOptions(this.displayOptions());
         }

         this.view.set(this.viewIndex());
      }

      int hostIndex() {
         return this.view.index() - (this.disabled ? 1 : 0);
      }
   }
}
