package keystrokesmod.clickgui.components.impl;

import io.github.raveninjection.client.gui.GuiTheme;
import keystrokesmod.Raven;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.KeySetting;
import keystrokesmod.utility.RenderUtils;
import org.lwjgl.input.Keyboard;

public class BindComponent extends Component {
   private static final String EYE_ICON_PATH = "/assets/keystrokesmod/textures/gui/eye.png";
   private static final String EYE_OFF_ICON_PATH = "/assets/keystrokesmod/textures/gui/eye_off.png";
   private static final int ROW_HEIGHT = 12;
   private static final int EYE_ICON_SIZE = 8;
   private static final int EYE_ICON_PADDING = 4;
   public boolean isBinding;
   public ModuleComponent moduleComponent;
   public float o;
   public float x;
   private float y;
   public KeySetting keySetting;
   public float xOffset;

   public BindComponent(ModuleComponent moduleComponent, float o) {
      this.moduleComponent = moduleComponent;
      this.x = moduleComponent.categoryComponent.getX() + moduleComponent.categoryComponent.getWidth();
      this.y = moduleComponent.categoryComponent.getY() + moduleComponent.yPos;
      this.o = o;
   }

   public BindComponent(ModuleComponent moduleComponent, KeySetting keySetting, float o) {
      this.moduleComponent = moduleComponent;
      this.x = moduleComponent.categoryComponent.getX() + moduleComponent.categoryComponent.getWidth();
      this.y = moduleComponent.categoryComponent.getY() + moduleComponent.yPos;
      this.keySetting = keySetting;
      this.o = o;
   }

   @Override
   public void updateHeight(float n) {
      this.o = n;
   }

   @Override
   public float getOffset() {
      return this.o;
   }

   @Override
   public boolean isBaseVisible() {
      return this.keySetting == null || this.keySetting.visible;
   }

   @Override
   public void render() {
      CategoryComponent panel = this.moduleComponent.categoryComponent;
      GuiTheme palette = panel.palette();
      float top = panel.getY() + this.o;
      int accent = panel.accentAt(panel.getModuleY() + this.o + 6.0F);
      boolean unavailable = this.keySetting == null && !this.moduleComponent.mod.canBeEnabled() && this.moduleComponent.mod.script == null;
      String label = unavailable
         ? "Module cannot be bound."
         : (this.isBinding ? "Press a key..." : (this.keySetting == null ? "Current bind" : this.keySetting.getName()));
      String key = !unavailable && !this.isBinding ? this.getKeyAsStr(this.keySetting != null) : "";
      boolean eye = this.hasEyeIcon();
      panel.drawSettingText(label, key, top, 12.0F, this.xOffset * 0.5F, eye ? 11.0F : 0.0F, this.isBinding ? accent : palette.text, palette.muted);
      if (eye) {
         boolean hidden = this.moduleComponent.mod.isHidden();
         String iconPath = hidden ? "/assets/keystrokesmod/textures/gui/eye_off.png" : "/assets/keystrokesmod/textures/gui/eye.png";
         RenderUtils.drawIcon(RenderUtils.getIcon(iconPath), this.eyeIconX(), top + 2.0F, 8, hidden ? -707774 : accent);
      }
   }

   @Override
   public void drawScreen(int x, int y) {
      this.y = this.moduleComponent.categoryComponent.getModuleY() + this.o;
      this.x = this.moduleComponent.categoryComponent.getX();
   }

   @Override
   public boolean onClick(int x, int y, int button) {
      if (!this.overSetting(x, y) || !this.moduleComponent.isOpened || !this.moduleComponent.isVisible(this)) {
         return false;
      }

      if (button == 0 && this.hasEyeIcon() && this.overEyeIcon(x, y)) {
         this.moduleComponent.mod.setHidden(!this.moduleComponent.mod.isHidden());
         if (Raven.currentProfile != null) {
            Raven.currentProfile.getModule().saved = false;
         }

         return true;
      } else {
         if (this.moduleComponent.mod.canBeEnabled() && button == 0) {
            this.isBinding = !this.isBinding;
            return true;
         }

         if (this.moduleComponent.mod.canBeEnabled() && button > 1 && this.isBinding) {
            if (this.keySetting != null) {
               this.keySetting.setKey(button + 1000);
            } else {
               this.moduleComponent.mod.setBind(button + 1000);
            }

            if (Raven.currentProfile != null) {
               Raven.currentProfile.getModule().saved = false;
            }

            this.isBinding = false;
            return true;
         } else {
            return false;
         }
      }
   }

   private boolean overEyeIcon(int x, int y) {
      float iconX = this.eyeIconX();
      float iconY = this.moduleComponent.categoryComponent.getModuleY() + this.o + 2.0F;
      return x >= iconX && x < iconX + 8.0F && y >= iconY && y < iconY + 8.0F;
   }

   private boolean hasEyeIcon() {
      return this.keySetting == null && this.moduleComponent.mod.canBeEnabled() && this.moduleComponent.mod.moduleCategory() != category.profiles;
   }

   private float eyeIconX() {
      return this.moduleComponent.categoryComponent.getX() + this.moduleComponent.categoryComponent.getWidth() - 8.0F - 4.0F;
   }

   @Override
   public void onScroll(int scroll) {
      if (this.isBinding && scroll != 0) {
         if (this.keySetting != null) {
            this.keySetting.setKey(scroll > 0 ? 1069 : 1070);
         } else {
            this.moduleComponent.mod.setBind(scroll > 0 ? 1069 : 1070);
         }

         if (Raven.currentProfile != null) {
            Raven.currentProfile.getModule().saved = false;
         }

         this.isBinding = false;
      }
   }

   @Override
   public void keyTyped(char t, int keybind) {
      if (this.isBinding) {
         if (keybind != 11 && keybind != 1) {
            if (this.keySetting != null) {
               this.keySetting.setKey(keybind);
            } else {
               this.moduleComponent.mod.setBind(keybind);
            }
         } else if (this.keySetting != null) {
            this.keySetting.setKey(0);
         } else {
            this.moduleComponent.mod.setBind(0);
         }

         if (Raven.currentProfile != null) {
            Raven.currentProfile.getModule().saved = false;
         }

         this.isBinding = false;
      }
   }

   public boolean overSetting(int mouseX, int mouseY) {
      float rowX = this.moduleComponent.categoryComponent.getX();
      float rowY = this.moduleComponent.categoryComponent.getModuleY() + this.o;
      float rowW = this.moduleComponent.categoryComponent.getWidth();
      return mouseX > rowX && mouseX < rowX + rowW && mouseY >= rowY && mouseY < rowY + 12.0F;
   }

   public String getKeyAsStr(boolean isKey) {
      int key = isKey ? this.keySetting.getKey() : this.moduleComponent.mod.getKeycode();
      if (key >= 1000) {
         return key != 1069 && key != 1070 ? "M" + (key - 1000) : this.getScroll(key);
      }

      String name = key >= 0 && key < 256 ? Keyboard.getKeyName(key) : null;
      return name == null ? "Unbound" : name;
   }

   public String getScroll(int key) {
      if (key == 1069) {
         return "MScrollUp";
      } else {
         return key == 1070 ? "MScrollDown" : "&cERROR";
      }
   }

   @Override
   public float getHeightF() {
      return this.keySetting != null ? 0.0F : 16.0F;
   }

   @Override
   public int getHeight() {
      return Math.round(this.getHeightF());
   }

   @Override
   public void onGuiClosed() {
      this.isBinding = false;
   }
}
