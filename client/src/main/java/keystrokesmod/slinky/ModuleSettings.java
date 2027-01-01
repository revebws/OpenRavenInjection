package keystrokesmod.slinky;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.awt.Color;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.slinky.module.Module;
import keystrokesmod.slinky.setting.BooleanSetting;
import keystrokesmod.slinky.setting.ChoiceSetting;
import keystrokesmod.slinky.setting.ColorSetting;
import keystrokesmod.slinky.setting.Setting;
import keystrokesmod.slinky.setting.ColorSetting.Value;

public final class ModuleSettings {
   public static void expose(Module source, keystrokesmod.module.Module target) {
      for (Setting<?> setting : source.getSettings()) {
         if (setting instanceof BooleanSetting value) {
            target.registerSetting(new ButtonSetting(value.getLabel(), value.isEnabled()) {
               @Override
               public String getProfileKey() {
                  return value.getKey();
               }

               @Override
               public boolean isToggled() {
                  return value.isEnabled();
               }

               @Override
               public void setEnabled(boolean enabled) {
                  value.set(enabled);
               }

               @Override
               public void toggle() {
                  this.setEnabled(!this.isToggled());
               }

               @Override
               public void enable() {
                  this.setEnabled(true);
               }

               @Override
               public void disable() {
                  this.setEnabled(false);
               }
            });
         } else if (setting instanceof ChoiceSetting value) {
            target.registerSetting(new SliderSetting(value.getLabel(), value.index(), value.getOptions().toArray(new String[0])) {
               @Override
               public String getProfileKey() {
                  return value.getKey();
               }

               @Override
               public double getInput() {
                  return value.index();
               }

               @Override
               public double setValue(double next) {
                  value.set((int)Math.max(0L, Math.min(value.getOptions().size() - 1, Math.round(next))));
                  return value.index();
               }

               @Override
               public String getSelectedOption() {
                  return value.selectedLabel();
               }

               @Override
               public void setValueRaw(double next) {
                  this.setValue(next);
               }
            });
         } else if (setting instanceof ColorSetting value) {
            target.registerSetting(new keystrokesmod.module.setting.impl.ColorSetting("Accent color", 255, 89, 0) {
               @Override
               public String getProfileKey() {
                  return value.getKey();
               }

               @Override
               public int getRed() {
                  return Math.round(value.get().red * 255.0F);
               }

               @Override
               public int getGreen() {
                  return Math.round(value.get().green * 255.0F);
               }

               @Override
               public int getBlue() {
                  return Math.round(value.get().blue * 255.0F);
               }

               @Override
               public int getRGB() {
                  return this.getRed() << 16 | this.getGreen() << 8 | this.getBlue();
               }

               @Override
               public int getColor() {
                  return 0xFF000000 | this.getRGB();
               }

               @Override
               public void setColor(int r, int g, int b) {
                  value.set(new Value(this.clamp(r), this.clamp(g), this.clamp(b)));
               }

               @Override
               public void setColor(int r, int g, int b, int a) {
                  this.setColor(r, g, b);
               }

               @Override
               public float getHue() {
                  return this.hsb()[0] * 360.0F;
               }

               @Override
               public float getSaturation() {
                  return this.hsb()[1];
               }

               @Override
               public float getBrightness() {
                  return this.hsb()[2];
               }

               @Override
               public void setFromHSB(float h, float s, float b) {
                  int rgb = Color.HSBtoRGB(h / 360.0F, s, b);
                  this.setColor(rgb >>> 16 & 0xFF, rgb >>> 8 & 0xFF, rgb & 0xFF);
               }

               @Override
               public void setHue(float h) {
                  this.setFromHSB(h, this.getSaturation(), this.getBrightness());
               }

               @Override
               public void setSaturation(float s) {
                  this.setFromHSB(this.getHue(), s, this.getBrightness());
               }

               @Override
               public void setBrightness(float b) {
                  this.setFromHSB(this.getHue(), this.getSaturation(), b);
               }

               @Override
               public void loadProfile(JsonObject data) {
                  JsonElement saved = data.has(this.getProfileKey()) ? data.get(this.getProfileKey()) : data.get(this.getName());
                  if (saved != null && saved.isJsonPrimitive()) {
                     try {
                        String[] rgb = saved.getAsString().split(",");
                        if (rgb.length >= 3) {
                           this.setColor(Integer.parseInt(rgb[0].trim()), Integer.parseInt(rgb[1].trim()), Integer.parseInt(rgb[2].trim()));
                        }
                     } catch (IllegalArgumentException exception) {
                     }
                  }
               }

               private float[] hsb() {
                  return Color.RGBtoHSB(this.getRed(), this.getGreen(), this.getBlue(), null);
               }

               private float clamp(int channel) {
                  return Math.max(0, Math.min(255, channel)) / 255.0F;
               }
            });
         }
      }
   }

   private ModuleSettings() {
   }
}
