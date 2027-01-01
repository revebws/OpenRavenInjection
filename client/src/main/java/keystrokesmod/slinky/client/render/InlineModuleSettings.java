package keystrokesmod.slinky.client.render;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import keystrokesmod.slinky.client.ItemPolicyService;
import keystrokesmod.slinky.client.render.RecoveredGui.Filter;
import keystrokesmod.slinky.client.render.RecoveredGui.Layout;
import keystrokesmod.slinky.client.render.RecoveredGui.Runtime;
import keystrokesmod.slinky.client.render.RecoveredGui.Slider;
import keystrokesmod.slinky.client.render.RecoveredGui.Toggle;
import keystrokesmod.slinky.inject.Platform;
import keystrokesmod.slinky.module.EvidenceCatalog;
import keystrokesmod.slinky.module.Module;
import keystrokesmod.slinky.module.ModuleManager;
import keystrokesmod.slinky.module.NativeModule;
import keystrokesmod.slinky.module.RecoveredUiLayout;
import keystrokesmod.slinky.module.RecoveredUiLayout.Control;
import keystrokesmod.slinky.setting.BooleanSetting;
import keystrokesmod.slinky.setting.ChoiceSetting;
import keystrokesmod.slinky.setting.ColorSetting;
import keystrokesmod.slinky.setting.NamedColorListSetting;
import keystrokesmod.slinky.setting.NumberSetting;
import keystrokesmod.slinky.setting.RangeSetting;
import keystrokesmod.slinky.setting.Setting;
import keystrokesmod.slinky.setting.StringListSetting;
import keystrokesmod.slinky.setting.RangeSetting.Value;

public final class InlineModuleSettings {
   private static final JsonObject METADATA = readMetadata();
   private static final Map<String, List<String>> ORDER = readOrder();
   private static final List<String> ITEMS = readItems(false);
   private static final List<String> BLOCKS = readItems(true);
   private final ModuleManager manager;
   private final GuiWidgets widgets;
   private final Map<Setting<?>, InlineModuleSettings.Record> records = new IdentityHashMap<>();
   private final Toggle sticks = new Toggle();
   private final Toggle swordExcluded = new Toggle();

   public InlineModuleSettings(ModuleManager manager, GuiPresentation presentation, GuiPresentation.Tooltip tooltip) {
      this.manager = manager;
      this.widgets = new GuiWidgets(presentation, tooltip, (format, values) -> {
         Object[] args = new Object[values.length];

         for (int i = 0; i < values.length; i++) {
            args[i] = values[i];
         }

         return String.format(Locale.ROOT, format.replace("%0.", "%."), args);
      });
   }

   private static JsonObject readMetadata() {
      try (InputStreamReader reader = new InputStreamReader(Platform.resource("/assets/slinkysemantic/WidgetMetadata.json"), StandardCharsets.UTF_8)) {
         return new JsonParser().parse(reader).getAsJsonObject();
      } catch (IOException exception) {
         throw new ExceptionInInitializerError(exception);
      }
   }

   private static Map<String, List<String>> readOrder() {
      Map<String, List<String>> result = new LinkedHashMap<>();

      try (InputStreamReader reader = new InputStreamReader(Platform.resource("/assets/slinkysemantic/ModuleUi.json"), StandardCharsets.UTF_8)) {
         for (JsonElement element : new JsonParser().parse(reader).getAsJsonObject().getAsJsonArray("modules")) {
            JsonObject module = element.getAsJsonObject();
            Map<String, Set<String>> edges = new LinkedHashMap<>();

            for (JsonElement variant : module.getAsJsonArray("variants")) {
               String previous = null;
               Map<String, Integer> counts = new HashMap<>();

               for (JsonElement control : variant.getAsJsonObject().getAsJsonArray("controls")) {
                  JsonObject row = control.getAsJsonObject();
                  String token;
                  if (row.has("section")) {
                     String label = row.get("section").getAsString();
                     int count = counts.containsKey(label) ? counts.get(label) : 0;
                     counts.put(label, count + 1);
                     token = "section:" + count + ":" + label;
                  } else {
                     token = row.get("key").getAsString();
                  }

                  if (!edges.containsKey(token)) {
                     edges.put(token, new LinkedHashSet<>());
                  }

                  if (previous != null) {
                     edges.get(previous).add(token);
                  }

                  previous = token;
               }
            }

            List<String> order = new ArrayList<>();

            while (order.size() < edges.size()) {
               String next = null;

               for (String tokenx : edges.keySet()) {
                  if (!order.contains(tokenx)) {
                     boolean incoming = false;

                     for (Entry<String, Set<String>> edge : edges.entrySet()) {
                        if (!order.contains(edge.getKey()) && edge.getValue().contains(tokenx)) {
                           incoming = true;
                           break;
                        }
                     }

                     if (!incoming) {
                        next = tokenx;
                        break;
                     }
                  }
               }

               if (next == null) {
                  throw new IllegalStateException("Contradictory recovered UI order " + module.get("module").getAsString());
               }

               order.add(next);
            }

            result.put(module.get("module").getAsString(), Collections.unmodifiableList(order));
         }

         return Collections.unmodifiableMap(result);
      } catch (IOException exception) {
         throw new ExceptionInInitializerError(exception);
      }
   }

   private InlineModuleSettings.Record record(Setting<?> setting) {
      InlineModuleSettings.Record record = this.records.get(setting);
      if (record == null) {
         record = new InlineModuleSettings.Record();
         this.records.put(setting, record);
      }

      return record;
   }

   private static String text(JsonObject row, String key, String fallback) {
      JsonElement value = row.get(key);
      return value != null && !value.isJsonNull() ? value.getAsString() : fallback;
   }

   private static float parameter(JsonObject row, String key) {
      JsonElement value = row.get(key);
      return value == null ? 0.0F : value.getAsJsonObject().get("value").getAsFloat();
   }

   private static JsonObject schema(Module module, Setting<?> setting) {
      if (module instanceof NativeModule) {
         return ((NativeModule)module).schema(setting);
      }

      for (JsonElement row : EvidenceCatalog.module(module.getName()).getAsJsonArray("settings")) {
         JsonObject value = row.getAsJsonObject();
         if (value.get("key").getAsString().equals(setting.getKey())) {
            return value;
         }
      }

      throw new IllegalStateException("Missing widget schema");
   }

   private static JsonObject metadata(Module module, Setting<?> setting) {
      return module instanceof NativeModule
         ? ((NativeModule)module).metadata(setting)
         : METADATA.getAsJsonObject(module.getName()).getAsJsonObject(setting.getKey());
   }

   public List<String> render(Module module, Runtime state, DrawPlan plan, Layout layout, float[] accent, double now) {
      List<String> drawn = new ArrayList<>();

      for (String token : module instanceof NativeModule ? ((NativeModule)module).order() : ORDER.get(module.getName())) {
         Control next = null;
         Map<String, Integer> counts = new HashMap<>();

         for (Control control : RecoveredUiLayout.controls(module)) {
            String candidate;
            if (control.setting == null) {
               int count = counts.containsKey(control.section) ? counts.get(control.section) : 0;
               counts.put(control.section, count + 1);
               candidate = "section:" + count + ":" + control.section;
            } else {
               candidate = control.setting.getKey();
            }

            if (token.equals(candidate)) {
               next = control;
               break;
            }
         }

         if (next != null) {
            drawn.add(token);
            if (next.setting == null) {
               this.widgets.section(plan, layout, next.section);
            } else {
               Setting<?> setting = next.setting;
               this.draw(module, setting, state, plan, layout, accent, now);
            }
         }
      }

      return Collections.unmodifiableList(drawn);
   }

   private void changed(Module module, Setting<?> setting, boolean dirty) {
      module.afterSettingControl(setting.getKey(), this.manager.context());
      if (dirty) {
         this.manager.configurationSession().controlChanged();
      }

      this.manager.persist();
   }

   private void draw(Module module, Setting<?> setting, Runtime state, DrawPlan plan, Layout layout, float[] accent, double now) {
      if (!(module instanceof NativeModule) || !((NativeModule)module).drawSpecial(setting, state, plan, layout, accent, now, this.widgets)) {
         JsonObject info = metadata(module, setting);
         JsonObject schema = schema(module, setting);
         String label = text(info, "label", setting.getLabel());
         InlineModuleSettings.Record r = this.record(setting);
         boolean dirty = false;
         boolean mutated = false;
         if (setting instanceof BooleanSetting value) {
            boolean next = this.widgets.checkbox(state, plan, layout, label, r.toggle, value.isEnabled(), accent, now);
            if (next != value.isEnabled()) {
               value.set(next);
               mutated = true;
               dirty = true;
            }
         } else if (setting instanceof NumberSetting value) {
            float next = this.widgets
               .number(
                  state,
                  plan,
                  layout,
                  label,
                  text(info, "format", null),
                  r.lower,
                  r.number,
                  (float)value.getMinimum(),
                  (float)value.getMaximum(),
                  parameter(schema, "step_observation"),
                  parameter(schema, "extra_ui_parameter_observation"),
                  value.floatValue(),
                  accent,
                  now
               );
            dirty = r.number.active;
            if (Float.floatToRawIntBits(next) != Float.floatToRawIntBits(value.floatValue())) {
               value.set((double)next);
               mutated = true;
            }
         } else if (setting instanceof RangeSetting value) {
            Value old = value.get();
            JsonObject extra = schema.getAsJsonObject("extra_ui_parameter_observations");
            float step = extra == null ? 0.0F : parameter(extra, "0x30");
            float scale = extra == null ? 0.0F : parameter(extra, "0x34");
            float[] next = this.widgets
               .range(
                  state,
                  plan,
                  layout,
                  label,
                  text(info, "format", null),
                  text(info, "pair_format", null),
                  r.lower,
                  r.upper,
                  r.range,
                  (float)value.minimum(),
                  (float)value.maximum(),
                  step,
                  scale,
                  (float)old.lower,
                  (float)old.upper,
                  accent,
                  now
               );
            dirty = r.range.lower.active || r.range.upper.active;
            if (next[0] != (float)old.lower || next[1] != (float)old.upper) {
               value.set(new Value(next[0], next[1]));
               mutated = true;
            }
         } else if (setting instanceof ChoiceSetting value) {
            r.selected[0] = value.index();
            dirty = (
                  this.widgets
                        .choice(state, plan, layout, label, r.choice, value.getOptions(), r.selected, info.get("flag").getAsInt(), accent, now, index -> {
                           value.set(index);
                           this.changed(module, setting, false);
                        })
                     & 0xFF
               )
               != 0;
            if (r.selected[0] != value.index()) {
               value.set(r.selected[0]);
               mutated = true;
            }
         } else if (setting instanceof ColorSetting value) {
            keystrokesmod.slinky.setting.ColorSetting.Value rgb = value.get();
            dirty = this.widgets.color(state, plan, layout, label, new float[]{rgb.red, rgb.green, rgb.blue}, nextx -> {
               value.set(new keystrokesmod.slinky.setting.ColorSetting.Value(nextx[0], nextx[1], nextx[2]));
               this.changed(module, setting, false);
            }, now);
         } else {
            dirty = this.widgets
               .list(
                  state,
                  plan,
                  layout,
                  label,
                  text(info, "title", label),
                  filter(module, setting),
                  setting instanceof NamedColorListSetting ? 1 : 0,
                  this.list(module, setting),
                  info.get("suggestions_endpoint_present").getAsBoolean() ? suggestions(module) : null,
                  now
               );
         }

         boolean coupled = false;
         if (!(setting instanceof NamedColorListSetting) && !(setting instanceof StringListSetting) || dirty || mutated) {
            coupled = module.afterSettingControl(setting.getKey(), this.manager.context());
         }

         if (dirty) {
            this.manager.configurationSession().controlChanged();
         }

         if (mutated || coupled) {
            this.manager.persist();
         }
      }
   }

   private static Filter filter(Module module, Setting<?> setting) {
      return module.getName().equals("Friends") ? (text, ch) -> {
         if (text.length() < 16 && (ch >= 97 && ch <= 122 || ch >= 65 && ch <= 90 || ch >= 48 && ch <= 57 || ch == 95)) {
            text.append((char)ch);
         }
      } : RecoveredGui::catalogFilter;
   }

   private static List<String> readItems(boolean blocks) {
      try (InputStreamReader reader = new InputStreamReader(Platform.resource("/assets/slinkysemantic/ItemCatalog.json"), StandardCharsets.UTF_8)) {
         List<String> names = new ArrayList<>();

         for (JsonElement element : new JsonParser().parse(reader).getAsJsonArray()) {
            JsonObject item = element.getAsJsonObject();
            if (!blocks || item.get("id").getAsInt() < 256) {
               names.add(item.get("name").getAsString());
            }
         }

         return Collections.unmodifiableList(names);
      } catch (IOException exception) {
         throw new ExceptionInInitializerError(exception);
      }
   }

   private static List<String> suggestions(Module module) {
      return module.getName().equals("Block ESP") ? BLOCKS : ITEMS;
   }

   private GuiWidgets.ListData list(final Module module, final Setting<?> setting) {
      return new GuiWidgets.ListData() {
         @Override
         public long size() {
            return setting instanceof NamedColorListSetting ? ((NamedColorListSetting)setting).get().size() : ((StringListSetting)setting).get().size();
         }

         @Override
         public String name(long index) {
            return setting instanceof NamedColorListSetting
               ? ((NamedColorListSetting)setting).get().get((int)index).name
               : ((StringListSetting)setting).get().get((int)index);
         }

         @Override
         public float[] color(long index) {
            keystrokesmod.slinky.setting.ColorSetting.Value value = ((NamedColorListSetting)setting).get().get((int)index).color;
            return new float[]{value.red, value.green, value.blue};
         }

         @Override
         public void color(long index, float[] rgb) {
            NamedColorListSetting value = (NamedColorListSetting)setting;
            List<keystrokesmod.slinky.setting.NamedColorListSetting.Entry> rows = new ArrayList<>(value.get());
            rows.set(
               (int)index,
               new keystrokesmod.slinky.setting.NamedColorListSetting.Entry(
                  rows.get((int)index).name, new keystrokesmod.slinky.setting.ColorSetting.Value(rgb[0], rgb[1], rgb[2])
               )
            );
            value.set(rows);
            InlineModuleSettings.this.changed(module, setting, false);
         }

         @Override
         public void add(String name, float[] rgb) {
            if (setting instanceof NamedColorListSetting) {
               int id = module.getName().equals("Block ESP") ? ItemPolicyService.blockIdentifier(name) : ItemPolicyService.identifier(name);
               if (id < 0) {
                  return;
               }

               NamedColorListSetting value = (NamedColorListSetting)setting;
               List<keystrokesmod.slinky.setting.NamedColorListSetting.Entry> rows = new ArrayList<>(value.get());

               for (keystrokesmod.slinky.setting.NamedColorListSetting.Entry row : rows) {
                  if (row.name.equals(name)) {
                     return;
                  }
               }

               rows.add(
                  new keystrokesmod.slinky.setting.NamedColorListSetting.Entry(
                     name, new keystrokesmod.slinky.setting.ColorSetting.Value(rgb[0], rgb[1], rgb[2])
                  )
               );
               rows.sort((a, b) -> Integer.compare(ItemPolicyService.identifier(a.name), ItemPolicyService.identifier(b.name)));
               value.set(rows);
            } else {
               StringListSetting value = (StringListSetting)setting;
               List<String> rows = new ArrayList<>(value.get());
               if (rows.contains(name)) {
                  return;
               }

               rows.add(name);
               value.set(rows);
            }

            InlineModuleSettings.this.changed(module, setting, false);
         }

         @Override
         public void remove(long index) {
            if (setting instanceof NamedColorListSetting value) {
               List<keystrokesmod.slinky.setting.NamedColorListSetting.Entry> rows = new ArrayList<>(value.get());
               rows.remove((int)index);
               value.set(rows);
            } else {
               StringListSetting value = (StringListSetting)setting;
               List<String> rows = new ArrayList<>(value.get());
               rows.remove((int)index);
               value.set(rows);
            }

            InlineModuleSettings.this.changed(module, setting, false);
         }
      };
   }

   private static final class Record {
      final Object lower = new Object();
      final Object upper = new Object();
      final Toggle toggle = new Toggle();
      final Slider number = new Slider();
      final GuiWidgets.Range range = new GuiWidgets.Range();
      final GuiWidgets.Choice choice = new GuiWidgets.Choice();
      final int[] selected = new int[]{0};

      Record() {
      }
   }
}
