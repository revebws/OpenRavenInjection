package keystrokesmod.slinky.setting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import keystrokesmod.slinky.setting.ColorSetting.Value;

public final class NamedColorListSetting extends Setting<List<NamedColorListSetting.Entry>> {
   public NamedColorListSetting(String key, String label) {
      super(key, label, Collections.emptyList());
   }

   @Override
   public synchronized void restoreSaved() {
      this.set(Collections.emptyList());
   }

   @Override
   public String format() {
      return this.encode().toString();
   }

   public JsonArray encode() {
      JsonArray result = new JsonArray();

      for (NamedColorListSetting.Entry entry : this.get()) {
         JsonObject row = new JsonObject();
         JsonObject rgb = new JsonObject();
         rgb.addProperty("r", (double)entry.color.red);
         rgb.addProperty("g", (double)entry.color.green);
         rgb.addProperty("b", (double)entry.color.blue);
         row.addProperty("name", entry.name);
         row.add("color", rgb);
         result.add(row);
      }

      return result;
   }

   protected List<NamedColorListSetting.Entry> parse(String text) {
      return decodeRows(new JsonParser().parse(text).getAsJsonArray());
   }

   public void loadRows(JsonArray rows) {
      this.set(decodeRows(rows));
   }

   private static List<NamedColorListSetting.Entry> decodeRows(JsonArray rows) {
      List<NamedColorListSetting.Entry> result = new ArrayList<>();

      for (JsonElement element : rows) {
         if (element.isJsonObject()) {
            JsonObject row = element.getAsJsonObject();
            JsonElement name = row.get("name");
            if (name != null && name.isJsonPrimitive() && name.getAsJsonPrimitive().isString()) {
               Value color = new Value(1.0F, 1.0F, 1.0F);
               JsonElement value = row.get("color");
               if (value != null && value.isJsonObject()) {
                  JsonObject c = value.getAsJsonObject();

                  try {
                     for (String channel : new String[]{"r", "g", "b"}) {
                        JsonElement number = c.get(channel);
                        if (number == null || !number.isJsonPrimitive() || !number.getAsJsonPrimitive().isNumber()) {
                           throw new IllegalArgumentException("Color channel is not a JSON number");
                        }
                     }

                     float r = c.get("r").getAsFloat();
                     float g = c.get("g").getAsFloat();
                     float b = c.get("b").getAsFloat();
                     if (r >= 0.0F && r <= 1.0F && g >= 0.0F && g <= 1.0F && b >= 0.0F && b <= 1.0F) {
                        color = new Value(r, g, b);
                     }
                  } catch (RuntimeException exception) {
                  }
               }

               result.add(new NamedColorListSetting.Entry(name.getAsString(), color));
            }
         }
      }

      return result;
   }

   protected List<NamedColorListSetting.Entry> requireValid(List<NamedColorListSetting.Entry> value) {
      return Collections.unmodifiableList(new ArrayList<>(super.requireValid(value)));
   }

   public static final class Entry {
      public final String name;
      public final Value color;

      public Entry(String name, Value color) {
         this.name = name;
         this.color = color;
      }
   }
}
