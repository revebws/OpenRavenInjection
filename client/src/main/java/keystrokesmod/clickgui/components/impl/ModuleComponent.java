package keystrokesmod.clickgui.components.impl;

import io.github.raveninjection.client.gui.GuiTheme;
import io.github.raveninjection.client.gui.UiMotion;
import io.github.raveninjection.client.render.AtlasText;
import io.github.raveninjection.client.render.GuiBatch;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import keystrokesmod.Raven;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.client.Detach;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.BlockListSetting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.InventoryItemListSetting;
import keystrokesmod.module.setting.impl.ItemListSetting;
import keystrokesmod.module.setting.impl.KeySetting;
import keystrokesmod.module.setting.impl.PlayerListSetting;
import keystrokesmod.module.setting.impl.PotionListSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.module.setting.impl.StringListSetting;
import keystrokesmod.module.setting.impl.TextSetting;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Timer;
import keystrokesmod.utility.font.RavenFontRenderer;
import keystrokesmod.utility.profile.ProfileModule;
import net.minecraft.util.MathHelper;

public class ModuleComponent extends Component {
   public Module mod;
   public CategoryComponent categoryComponent;
   public float yPos;
   public ArrayList<Component> settings;
   public boolean isOpened;
   private boolean hovering;
   private Timer hoverTimer;
   private boolean hoverStarted;
   private Timer smoothTimer;
   private float smoothingY = 16.0F;
   private float animationStartY = 16.0F;
   private float animationTargetY = 16.0F;
   private static final int SETTINGS_ANIMATION_MS = 205;
   private static final long TOGGLE_ON_NANOS = 220000000L;
   private static final long TOGGLE_OFF_NANOS = 165000000L;
   private boolean toggleTarget;
   private float toggleFrom;
   private float toggleAmount;
   private float toggleOrigin = 0.5F;
   private long toggleAt;
   private String lastName;
   private String visibleName;
   private RavenFontRenderer nameFont;
   private float nameWidth;
   private static final float GROUP_CHILD_INDENT = 6.0F;
   private static final int ORIGINAL_HOVER_ALPHA = 120;
   private final Map<Component, GroupComponent> owningGroups = new IdentityHashMap<>();
   private final Map<String, GroupComponent> groupsByName = new HashMap<>();

   public ModuleComponent(Module mod, CategoryComponent p, float yPos) {
      this.mod = mod;
      this.categoryComponent = p;
      this.yPos = yPos;
      this.settings = new ArrayList<>();
      this.isOpened = false;
      this.toggleTarget = mod.isEnabled();
      this.toggleFrom = this.toggleAmount = this.toggleTarget ? 1.0F : 0.0F;
      float collapsedHeight = this.getCollapsedHeight();
      this.smoothingY = collapsedHeight;
      this.animationStartY = collapsedHeight;
      this.animationTargetY = collapsedHeight;
      this.rebuildSettingsList();
   }

   private void rebuildSettingsList() {
      this.settings = new ArrayList<>();
      float y = this.yPos + this.getSettingStartOffset();
      if (this.mod != null && !this.mod.getSettings().isEmpty()) {
         for (Setting v : this.mod.getSettings()) {
            if (v instanceof SliderSetting n) {
               SliderComponent s = new SliderComponent(n, this, y);
               this.settings.add(s);
               y += 12.0F;
            } else if (v instanceof ButtonSetting b) {
               ButtonComponent c = new ButtonComponent(this.mod, b, this, y);
               this.settings.add(c);
               y += 12.0F;
            } else if (v instanceof DescriptionSetting d) {
               DescriptionComponent m = new DescriptionComponent(d, this, y);
               this.settings.add(m);
               y += 12.0F;
            } else if (v instanceof KeySetting setting) {
               BindComponent keyComponent = new BindComponent(this, setting, y);
               this.settings.add(keyComponent);
               y += 12.0F;
            } else if (v instanceof GroupSetting b) {
               GroupComponent c = new GroupComponent(b, this, y);
               this.settings.add(c);
               y += 12.0F;
            } else if (v instanceof ColorSetting cs) {
               ColorComponent cc = new ColorComponent(cs, this, y);
               this.settings.add(cc);
               y += 12.0F;
            } else if (v instanceof PotionListSetting pls) {
               PotionSearchComponent psc = new PotionSearchComponent(pls, this, y);
               this.settings.add(psc);
               y += 12.0F;
            } else if (v instanceof InventoryItemListSetting iils) {
               InventoryItemSearchComponent iisc = new InventoryItemSearchComponent(iils, this, y);
               this.settings.add(iisc);
               y += 12.0F;
            } else if (v instanceof ItemListSetting ils) {
               ItemSearchComponent isc = new ItemSearchComponent(ils, this, y);
               this.settings.add(isc);
               y += 12.0F;
            } else if (v instanceof PlayerListSetting pls) {
               PlayerListComponent plc = new PlayerListComponent(pls, this, y);
               this.settings.add(plc);
               y += plc.getHeightF();
            } else if (v instanceof StringListSetting sls) {
               StringListComponent slc = new StringListComponent(sls, this, y);
               this.settings.add(slc);
               y += slc.getHeightF();
            } else if (v instanceof BlockListSetting bls) {
               BlockSearchComponent bsc = new BlockSearchComponent(bls, this, y);
               this.settings.add(bsc);
               y += 12.0F;
            } else if (v instanceof TextSetting ts) {
               TextFieldComponent tfc = new TextFieldComponent(ts, this, y);
               this.settings.add(tfc);
               y += tfc.getHeightF();
            }
         }
      }

      this.settings.add(new BindComponent(this, y));
      this.rebuildGroupOwnershipCache();
      this.normalizeGroupedSettingsOrder();
   }

   private void normalizeGroupedSettingsOrder() {
      ArrayList<Component> orderedSettings = new ArrayList<>();

      for (Component component : this.settings) {
         if (component instanceof GroupComponent group) {
            orderedSettings.add(group);

            for (Component candidate : this.settings) {
               if (this.getOwningGroup(candidate) == group) {
                  orderedSettings.add(candidate);
               }
            }
         } else if (this.getOwningGroup(component) == null) {
            orderedSettings.add(component);
         }
      }

      this.settings = orderedSettings;
   }

   public void reloadSettings() {
      boolean wasOpened = this.isOpened;
      Map<SliderSetting, Boolean> sliderHeldStates = new HashMap<>();
      Map<ColorSetting, Boolean> colorExpandedStates = new HashMap<>();

      for (Component component : this.settings) {
         if (component instanceof SliderComponent sliderComponent) {
            sliderHeldStates.put(sliderComponent.sliderSetting, sliderComponent.heldDown);
         } else if (component instanceof ColorComponent colorComponent) {
            colorExpandedStates.put(colorComponent.colorSetting, colorComponent.expanded);
         }
      }

      this.rebuildSettingsList();

      for (Component component : this.settings) {
         if (component instanceof SliderComponent sliderComponent) {
            Boolean wasHeldDown = sliderHeldStates.get(sliderComponent.sliderSetting);
            if (wasHeldDown != null) {
               sliderComponent.heldDown = wasHeldDown;
            }
         } else if (component instanceof ColorComponent colorComponent) {
            Boolean wasExpanded = colorExpandedStates.get(colorComponent.colorSetting);
            if (wasExpanded != null) {
               colorComponent.restoreExpandedState(wasExpanded);
            }
         }
      }

      this.restoreOpenState(wasOpened);
      this.updateSettingPositions();
   }

   public void restoreOpenState(boolean opened) {
      this.isOpened = opened;
      this.smoothTimer = null;
      float height = this.isOpened ? this.getHeightF() : this.getCollapsedHeight();
      this.smoothingY = height;
      this.animationStartY = height;
      this.animationTargetY = height;
   }

   public void updateAnimationState() {
      if (this.smoothTimer != null) {
         if (System.currentTimeMillis() - this.smoothTimer.last >= 205L) {
            this.smoothTimer = null;
            this.smoothingY = this.animationTargetY;
            this.animationStartY = this.animationTargetY;
         } else {
            this.smoothingY = this.smoothTimer.getValueFloat(this.animationStartY, this.animationTargetY, 1);
            if (this.smoothingY == this.animationTargetY) {
               this.smoothTimer = null;
               this.animationStartY = this.animationTargetY;
            }
         }
      }
   }

   @Override
   public void updateHeight(float newY) {
      this.yPos = newY;
      if (this.isOpened || this.smoothTimer != null) {
         float y = this.yPos + this.getCollapsedHeight();
         int idx = 0;

         while (idx < this.settings.size()) {
            Component co = this.settings.get(idx);
            if (!this.isVisibleBase(co)) {
               idx++;
            } else if (co instanceof GroupComponent group) {
               float progress = group.getAnimationProgress();
               co.updateHeight(y);
               float groupHeaderY = y;
               y += this.getBaseComponentHeightF(co);
               idx++;
               float childY = y;
               float totalChildrenFullHeight = 0.0F;

               while (true) {
                  if (idx < this.settings.size()) {
                     Component child = this.settings.get(idx);
                     if (!this.isVisibleBase(child)) {
                        idx++;
                        continue;
                     }

                     if (this.getOwningGroup(child) == group) {
                        child.updateHeight(childY);
                        float baseH = this.getBaseComponentHeightF(child);
                        childY += baseH;
                        totalChildrenFullHeight += baseH;
                        if (child instanceof SliderComponent) {
                           ((SliderComponent)child).xOffset = 6.0F;
                        } else if (child instanceof ButtonComponent) {
                           ((ButtonComponent)child).xOffset = 6.0F;
                        } else if (child instanceof BindComponent && ((BindComponent)child).keySetting != null) {
                           ((BindComponent)child).xOffset = 6.0F;
                        } else if (child instanceof ColorComponent) {
                           ((ColorComponent)child).xOffset = 6.0F;
                        } else if (child instanceof AbstractTextInputComponent) {
                           ((AbstractTextInputComponent)child).setXOffset(6.0F);
                        }

                        idx++;
                        continue;
                     }
                  }

                  y = groupHeaderY + this.getBaseComponentHeightF(group) + totalChildrenFullHeight * progress;
                  break;
               }
            } else {
               co.updateHeight(y);
               GroupComponent group = this.getOwningGroup(co);
               float indent = group != null ? 6.0F : 0.0F;
               if (co instanceof SliderComponent) {
                  ((SliderComponent)co).xOffset = indent;
               } else if (co instanceof ButtonComponent) {
                  ((ButtonComponent)co).xOffset = indent;
               } else if (co instanceof BindComponent && ((BindComponent)co).keySetting != null) {
                  ((BindComponent)co).xOffset = indent;
               } else if (co instanceof ColorComponent) {
                  ((ColorComponent)co).xOffset = indent;
               } else if (co instanceof AbstractTextInputComponent) {
                  ((AbstractTextInputComponent)co).setXOffset(indent);
               }

               y += this.getBaseComponentHeightF(co);
               idx++;
            }
         }
      }
   }

   void drawRow(GuiBatch batch, long now, boolean animated) {
      GuiTheme palette = this.categoryComponent.palette();
      float x = this.categoryComponent.getX();
      float y = this.categoryComponent.getY() + this.yPos;
      float width = this.categoryComponent.getWidth();
      float scrollOffset = this.categoryComponent.getModuleY() - this.categoryComponent.getY();
      float height = this.getHeightF();
      float settingsHeight = Math.max(0.0F, height - this.getCollapsedHeight());
      int accent = this.categoryComponent.accentAt(y + scrollOffset);
      boolean enabled = this.mod.isEnabled();
      if (enabled != this.toggleTarget) {
         this.startToggle(enabled, 0.5F, now, animated);
      }

      this.toggleAmount = this.toggleAmountAt(now, animated);
      int fill = palette.raised;
      if (this.toggleAmount < 1.0F && this.hoverTimer != null) {
         float alpha = this.hoverTimer.getValueFloat(0.0F, 120.0F, 1) / 120.0F;
         fill = GuiBatch.mix(fill, palette.border, (this.hovering ? alpha : 1.0F - alpha) * 0.56F);
      }

      if (settingsHeight > 0.0F) {
         batch.box(x + 1.0F, y + this.getCollapsedHeight() - 1.0F, width - 2.0F, settingsHeight + 1.0F, 2.0F, palette.panel);
         batch.box(x + 1.0F, y + this.getCollapsedHeight(), 1.5F, settingsHeight, 0.75F, accent);
      }

      float rowX = x + 1.0F;
      float rowY = y + 0.75F;
      float rowWidth = width - 2.0F;
      float rowHeight = this.getCollapsedHeight() - 1.5F;
      if (this.toggleAmount < 1.0F) {
         batch.box(rowX, rowY, rowWidth, rowHeight, 2.5F, fill);
      }

      if (this.toggleAmount > 0.0F) {
         float left = rowX + rowWidth * this.toggleOrigin * (1.0F - this.toggleAmount);
         float spread = MathHelper.clamp_float((this.toggleAmount - 0.9F) * 10.0F, 0.0F, 1.0F);
         float radius = rowHeight * 0.5F + (2.5F - rowHeight * 0.5F) * spread;
         float tint = Math.min(1.0F, this.toggleAmount * 5.0F);
         batch.verticalGradientBox(
            left,
            rowY,
            rowWidth * this.toggleAmount,
            rowHeight,
            radius,
            GuiBatch.mix(fill, this.categoryComponent.accentAt(rowY + scrollOffset), tint),
            GuiBatch.mix(fill, this.categoryComponent.accentAt(rowY + rowHeight + scrollOffset), tint)
         );
      }
   }

   private void startToggle(boolean enabled, float origin, long now, boolean animated) {
      this.toggleAmount = this.toggleAmountAt(now, animated);
      if (this.toggleAmount <= 0.0F || this.toggleAmount >= 1.0F) {
         this.toggleOrigin = origin;
      }

      this.toggleFrom = this.toggleAmount;
      this.toggleTarget = enabled;
      this.toggleAt = now;
   }

   private float toggleAmountAt(long now, boolean animated) {
      float target = this.toggleTarget ? 1.0F : 0.0F;
      if (animated && this.toggleFrom != target) {
         long duration = this.toggleTarget ? 220000000L : 165000000L;
         float progress = MathHelper.clamp_float((float)(now - this.toggleAt) / (float)duration, 0.0F, 1.0F);
         if (progress >= 1.0F) {
            return target;
         }

         float amount = this.toggleTarget ? UiMotion.ease(progress) : progress;
         return this.toggleFrom + (target - this.toggleFrom) * amount;
      } else {
         return target;
      }
   }

   void drawName(RavenFontRenderer font, AtlasText batch) {
      int text = this.categoryComponent.palette().text;
      if (this.mod instanceof Detach) {
         text = -43691;
      }

      if (this.mod.script != null && this.mod.script.error) {
         text = Gui.INVALID_COLOR;
      }

      if (this.mod instanceof ProfileModule profile && !profile.saved && Raven.currentProfile != null && Raven.currentProfile.getModule() == this.mod) {
         text = Gui.UNSAVED_COLOR;
      }

      float width = this.categoryComponent.getWidth();
      String name = this.fittedName(font, width - 6.0F);
      float x = this.categoryComponent.getX() + (width - font.getStringWidth(name)) * 0.5F;
      float y = this.categoryComponent.getY() + this.yPos + (this.getCollapsedHeight() - font.getFontHeight()) * 0.5F;
      if (batch != null) {
         batch.drawBatched(name, x, y, text, true);
      } else {
         font.drawString(name, x, y, text, true);
      }
   }

   void drawDetails() {
      if (this.isOpened || this.smoothTimer != null) {
         float settingsHeight = this.getHeightF() - this.getCollapsedHeight();
         if (settingsHeight > 0.0F) {
            RenderUtils.scissorPushGui(
               this.categoryComponent.getX() + 1.0F,
               this.categoryComponent.getModuleY() + this.yPos + this.getCollapsedHeight(),
               this.categoryComponent.getWidth() - 2.0F,
               settingsHeight
            );

            try {
               this.renderSettingsWithGroupScissorReveal();
            } finally {
               RenderUtils.scissorPop();
            }
         }
      }
   }

   private String fittedName(RavenFontRenderer font, float width) {
      String name = this.mod.getDisplayName();
      if (font == this.nameFont && this.nameWidth == width && name.equals(this.lastName)) {
         return this.visibleName;
      }

      this.nameFont = font;
      this.nameWidth = width;
      this.lastName = name;
      if (font.getStringWidth(name) <= width) {
         return this.visibleName = name;
      }

      int length = name.length();

      while (length > 1 && font.getStringWidth(name.substring(0, length) + "…") > width) {
         length--;
      }

      return this.visibleName = name.substring(0, length) + "…";
   }

   @Override
   public float getHeightF() {
      if (this.smoothTimer != null) {
         return this.smoothingY;
      }

      if (!this.isOpened) {
         return this.getCollapsedHeight();
      }

      float h = this.getCollapsedHeight();

      for (Component c : this.settings) {
         h += this.getAnimatedComponentHeightF(c);
      }

      return h;
   }

   @Override
   public int getHeight() {
      return Math.round(this.getHeightF());
   }

   public void onSliderChange() {
      for (Component c : this.settings) {
         if (c instanceof SliderComponent) {
            ((SliderComponent)c).onSliderChange();
         }
      }
   }

   public float getScrollExtentHeightF() {
      if (this.isOpened || this.smoothTimer != null && this.animationTargetY > 16.0F) {
         float h = this.getCollapsedHeight();

         for (Component c : this.settings) {
            if (this.isVisibleBase(c)) {
               GroupComponent group = this.getOwningGroup(c);
               float progress = group != null ? group.getAnimationProgress() : 1.0F;
               float effectiveProgress = group != null && group.opened ? Math.max(progress, 1.0F) : progress;
               h += this.getBaseComponentHeightF(c) * effectiveProgress;
            }
         }

         return h;
      } else {
         return this.getHeightF();
      }
   }

   @Override
   public void drawScreen(int x, int y) {
      this.drawScreen(x, y, true);
   }

   public void drawScreen(int x, int y, boolean pointed) {
      if (this.isOpened) {
         for (Component component : this.settings) {
            if (this.isVisible(component)) {
               component.drawScreen(pointed ? x : -1000, pointed ? y : -1000);
            }
         }
      }

      if (!Gui.animations.isToggled()) {
         this.hoverTimer = null;
      } else {
         if (pointed && this.overModuleName(x, y) && this.categoryComponent.opened) {
            this.hovering = true;
            if (this.hoverTimer == null) {
               (this.hoverTimer = new Timer(75.0F)).start();
               this.hoverStarted = true;
            }
         } else {
            if (this.hovering && this.hoverStarted) {
               (this.hoverTimer = new Timer(75.0F)).start();
            }

            this.hoverStarted = false;
            this.hovering = false;
         }
      }
   }

   @Override
   public boolean onClick(int x, int y, int mouse) {
      if (this.overModuleName(x, y) && mouse == 0 && this.mod instanceof Detach) {
         this.mod.toggle();
         return true;
      }

      if (this.overModuleName(x, y) && mouse == 0 && this.mod.canBeEnabled()) {
         boolean enabled = this.mod.isEnabled();
         this.mod.toggle();
         if (this.mod.isEnabled() != enabled) {
            float origin = MathHelper.clamp_float((x - this.categoryComponent.getX() - 1.0F) / (this.categoryComponent.getWidth() - 2.0F), 0.0F, 1.0F);
            this.startToggle(this.mod.isEnabled(), origin, System.nanoTime(), Gui.animations.isToggled());
         }

         if (this.mod.moduleCategory() != category.profiles && Raven.currentProfile != null) {
            Raven.currentProfile.getModule().saved = false;
         }

         return true;
      } else if (this.overModuleName(x, y) && mouse == 1) {
         float currentHeight = this.smoothTimer != null ? this.smoothingY : (this.isOpened ? this.getHeightF() : 16.0F);
         this.animationStartY = currentHeight;
         this.isOpened = !this.isOpened;
         float targetHeight;
         if (this.isOpened) {
            this.mod.guiUpdate();
            float h = this.getCollapsedHeight();

            for (Component c : this.settings) {
               h += this.getAnimatedComponentHeightF(c);
            }

            targetHeight = h;
         } else {
            targetHeight = this.getCollapsedHeight();
         }

         this.animationTargetY = targetHeight;
         this.smoothTimer = Gui.animations.isToggled() ? new Timer(205.0F) : null;
         if (this.smoothTimer != null) {
            this.smoothTimer.start();
         }

         return true;
      } else if (this.isOpened
         && !(y < this.categoryComponent.getModuleY() + this.yPos + this.getCollapsedHeight())
         && !(y >= this.categoryComponent.getModuleY() + this.yPos + this.getHeightF())) {
         for (Component settingComponent : this.settings) {
            if (this.isVisible(settingComponent) && settingComponent.onClick(x, y, mouse)) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   @Override
   public void mouseReleased(int x, int y, int m) {
      for (Component c : this.settings) {
         c.mouseReleased(x, y, m);
      }
   }

   @Override
   public void keyTyped(char t, int k) {
      for (Component c : this.settings) {
         c.keyTyped(t, k);
      }
   }

   @Override
   public void onScroll(int scroll) {
      for (Component component : this.settings) {
         component.onScroll(scroll);
      }
   }

   @Override
   public void onGuiClosed() {
      for (Component c : this.settings) {
         c.onGuiClosed();
      }

      this.smoothTimer = null;
      this.hoverTimer = null;
      float finalHeight = this.isOpened ? this.getHeightF() : this.getCollapsedHeight();
      this.smoothingY = finalHeight;
      this.animationStartY = finalHeight;
      this.animationTargetY = finalHeight;
   }

   public boolean overModuleName(int x, int y) {
      return x > this.categoryComponent.getX()
         && x < this.categoryComponent.getX() + this.categoryComponent.getWidth()
         && y > this.categoryComponent.getModuleY() + this.yPos
         && y < this.categoryComponent.getModuleY() + 16.0F + this.yPos;
   }

   public void updateSettingPositions() {
      this.categoryComponent.updateHeight();
   }

   public boolean isVisible(Component component) {
      if (!this.isVisibleBase(component)) {
         return false;
      }

      GroupComponent group = this.getOwningGroup(component);
      return group == null ? true : group.getAnimationProgress() > 0.0F;
   }

   private GroupComponent getOwningGroup(Component component) {
      return this.owningGroups.get(component);
   }

   private String getGroupName(Component component) {
      if (component instanceof SliderComponent && ((SliderComponent)component).sliderSetting.groupSetting != null) {
         return ((SliderComponent)component).sliderSetting.groupSetting.getName();
      } else if (component instanceof ButtonComponent && ((ButtonComponent)component).buttonSetting.group != null) {
         return ((ButtonComponent)component).buttonSetting.group.getName();
      } else if (component instanceof BindComponent && ((BindComponent)component).keySetting != null && ((BindComponent)component).keySetting.group != null) {
         return ((BindComponent)component).keySetting.group.getName();
      } else if (component instanceof ColorComponent && ((ColorComponent)component).colorSetting.groupSetting != null) {
         return ((ColorComponent)component).colorSetting.groupSetting.getName();
      } else {
         return component instanceof AbstractTextInputComponent ? ((AbstractTextInputComponent)component).getGroupName() : "";
      }
   }

   private void rebuildGroupOwnershipCache() {
      this.owningGroups.clear();
      this.groupsByName.clear();

      for (Component component : this.settings) {
         if (component instanceof GroupComponent groupComponent) {
            this.groupsByName.put(groupComponent.setting.getName(), groupComponent);
         }
      }

      for (Component component : this.settings) {
         String groupName = this.getGroupName(component);
         if (!groupName.isEmpty()) {
            GroupComponent groupComponent = this.groupsByName.get(groupName);
            if (groupComponent != null) {
               this.owningGroups.put(component, groupComponent);
            }
         }
      }
   }

   private float getBaseComponentHeightF(Component component) {
      if (component instanceof SliderComponent slider) {
         return slider.sliderSetting.isString ? 12.0F : 18.0F;
      } else if (component instanceof ColorComponent cc) {
         float progress = cc.getAnimationProgress();
         return 12.0F + (cc.getExpandedHeight() - 12.0F) * progress;
      } else {
         return !(component instanceof AbstractSearchListComponent)
               && !(component instanceof TextFieldComponent)
               && !(component instanceof PlayerListComponent)
               && !(component instanceof StringListComponent)
            ? 12.0F
            : component.getHeightF();
      }
   }

   private float getAnimatedComponentHeightF(Component component) {
      if (!this.isVisibleBase(component)) {
         return 0.0F;
      }

      float base = this.getBaseComponentHeightF(component);
      GroupComponent group = this.getOwningGroup(component);
      float progress = group != null ? group.getAnimationProgress() : 1.0F;
      return base * progress;
   }

   private void renderSettingsWithGroupScissorReveal() {
      int i = 0;

      while (i < this.settings.size()) {
         Component c = this.settings.get(i);
         if (!this.isVisibleBase(c)) {
            i++;
         } else if (c instanceof GroupComponent) {
            ((GroupComponent)c).render();
            i++;

            while (i < this.settings.size()) {
               Component child = this.settings.get(i);
               if (!this.isVisibleBase(child)) {
                  i++;
               } else {
                  if (this.getOwningGroup(child) != c) {
                     break;
                  }

                  i++;
               }
            }
         } else {
            c.render();
            i++;
         }
      }

      i = 0;

      while (i < this.settings.size()) {
         Component c = this.settings.get(i);
         if (!this.isVisibleBase(c)) {
            i++;
         } else if (!(c instanceof GroupComponent group)) {
            i++;
         } else {
            i++;
            float progress = group.getAnimationProgress();
            float groupContentTop = this.categoryComponent.getModuleY() + group.getOffset() + this.getBaseComponentHeightF(group);
            float groupContentHeight = 0.0F;
            int j = i;

            while (j < this.settings.size()) {
               Component child = this.settings.get(j);
               if (!this.isVisibleBase(child)) {
                  j++;
               } else {
                  if (this.getOwningGroup(child) != group) {
                     break;
                  }

                  groupContentHeight += this.getBaseComponentHeightF(child);
                  j++;
               }
            }

            if (progress > 0.0F && groupContentHeight > 0.0F) {
               float revealHeight = groupContentHeight * progress;
               RenderUtils.scissorPushGui(this.categoryComponent.getX() + 1.0F, groupContentTop, this.categoryComponent.getWidth() - 2.0F, revealHeight);

               for (; i < j; i++) {
                  Component child = this.settings.get(i);
                  if (this.isVisibleBase(child) && this.getOwningGroup(child) == group) {
                     child.render();
                  }
               }

               RenderUtils.scissorPop();
            } else {
               i = j;
            }
         }
      }
   }

   private boolean isVisibleBase(Component component) {
      return component.isBaseVisible();
   }

   private float getCollapsedHeight() {
      return 16.0F;
   }

   private float getSettingStartOffset() {
      return 12.0F;
   }
}
