package io.github.raveninjection.client.gui.breeze;

import io.github.raveninjection.client.gui.breeze.BreezeLayout.Face;
import io.github.raveninjection.client.gui.breeze.BreezeLayout.Field;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import keystrokesmod.module.Module;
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
import keystrokesmod.utility.BlockSearchIndex;
import keystrokesmod.utility.ItemSearchIndex;
import keystrokesmod.utility.PotionSearchIndex;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.ItemSearchIndex.GroupedItemResult;
import keystrokesmod.utility.ItemSearchIndex.ItemEntry;
import keystrokesmod.utility.PlayerRelationsManager.PlayerEntry;
import keystrokesmod.utility.PotionSearchIndex.PotionEntry;
import net.minecraft.item.ItemStack;
import org.lwjgl.input.Mouse;

final class BreezeSettingsView {
   private static final float ROW = 24.0F;
   private static final float GAP = 4.0F;
   private static final float HEADER_SPACE = 44.0F;
   private static final float LINE = 18.0F;
   private static final int MAX_SUGGESTIONS = 5;
   private final BreezeLayout ui;
   private final boolean embedded;
   Module module;
   private final List<BreezeSettingsView.Row> rows = new ArrayList<>();
   private final IdentityHashMap<Setting, BreezeSettingsView.Row> cache = new IdentityHashMap<>();
   private final Set<Setting> expanded = Collections.newSetFromMap(new IdentityHashMap<>());
   private final Map<String, BreezeSettingsView.Entry> labels = new HashMap<>();
   private final List<BreezeSettingsView.Entry> suggestions = new ArrayList<>();
   private final Field input = new Field(256);
   private float[] chips = new float[96];
   private float x;
   private float y;
   private float w;
   private float h;
   private float listTop;
   private float scroll;
   private float target;
   private float contentHeight;
   private SliderSetting dragging;
   private float dragLeft;
   private float dragWidth;
   private ColorSetting colorDrag;
   private int colorPart;
   private float pickX;
   private float pickY;
   private float pickW;
   private float pickH;
   private float pickHue;
   private float pickSaturation;
   private float pickBrightness;
   private ColorSetting picking;
   private boolean bindingModule;
   private KeySetting bindingKey;
   private Setting editing;
   private String suggestionQuery;
   private Setting suggestionOwner;
   private float backHover;
   private float favoriteHover;
   private float bindHover;
   private float toggleHover;
   private float toggleAmount;
   private float backX;
   private float favoriteX;
   private float bindX;
   private float bindW;
   private float toggleX;
   private boolean toggleable;

   BreezeSettingsView(BreezeLayout ui, boolean embedded) {
      this.ui = ui;
      this.embedded = embedded;
   }

   void open(Module next) {
      if (this.module != next) {
         this.commit();
         this.module = next;
         this.cache.clear();
         this.expanded.clear();
         this.labels.clear();
         this.scroll = this.target = 0.0F;
         this.toggleAmount = next != null && next.isEnabled() ? 1.0F : 0.0F;
      }

      this.releasePointer();
      if (this.module != null) {
         this.module.guiUpdate();
      }
   }

   void markDirty(Module changed) {
      if (changed == this.module) {
         this.labels.clear();
      }
   }

   void resetScroll() {
      this.scroll = this.target = 0.0F;
   }

   boolean capturing() {
      return this.bindingModule || this.bindingKey != null;
   }

   void releasePointer() {
      this.dragging = null;
      this.colorDrag = null;
      this.bindingModule = false;
      this.bindingKey = null;
      this.ui.holdScale = false;
   }

   void unfocus() {
      this.commit();
   }

   void commit() {
      if (this.editing instanceof TextSetting text && this.input.focused) {
         text.setText(this.input.text);
         text.submit();
         this.changed();
      }

      if (this.editing instanceof TextSetting || !this.input.focused) {
         this.editing = null;
      }

      this.input.focused = false;
   }

   private void changed() {
      this.ui.changed(this.module);
   }

   private static GroupSetting group(Setting setting) {
      if (setting instanceof SliderSetting s) {
         return s.groupSetting;
      } else if (setting instanceof ButtonSetting s) {
         return s.group;
      } else if (setting instanceof BlockListSetting s) {
         return s.group;
      } else if (setting instanceof TextSetting s) {
         return s.group;
      } else if (setting instanceof KeySetting s) {
         return s.group;
      } else if (setting instanceof ColorSetting s) {
         return s.groupSetting;
      } else if (setting instanceof StringListSetting s) {
         return s.group;
      } else {
         return setting instanceof PlayerListSetting s ? s.group : null;
      }
   }

   private static boolean isList(Setting setting) {
      return setting instanceof StringListSetting || setting instanceof PlayerListSetting || setting instanceof BlockListSetting;
   }

   private void layout() {
      this.rows.clear();
      this.contentHeight = 0.0F;
      if (this.module != null) {
         List<Setting> all = this.module.getSettings();
         float cursor = 0.0F;

         for (Setting setting : all) {
            GroupSetting parent = group(setting);
            boolean nested = parent != null && parent.visible && all.contains(parent);
            if (setting.visible && (!nested || parent.isOpened())) {
               BreezeSettingsView.Row row = this.cache.get(setting);
               if (row == null) {
                  row = new BreezeSettingsView.Row(setting);
                  this.cache.put(setting, row);
               }

               row.depth = nested ? 1 : 0;
               row.h = this.height(row);
               row.y = cursor;
               cursor += row.h + 4.0F;
               this.rows.add(row);
            }
         }

         this.contentHeight = Math.max(0.0F, cursor - 4.0F);
      }
   }

   private float indent(BreezeSettingsView.Row row) {
      return row.depth * 10;
   }

   private float height(BreezeSettingsView.Row row) {
      Setting setting = row.setting;
      float inner = this.w - this.indent(row) - 20.0F;
      if (setting instanceof DescriptionSetting description) {
         String text = description.getDesc() == null ? "" : description.getDesc();
         if (row.lines == null || !text.equals(row.wrappedText) || row.wrappedWidth != inner) {
            row.lines = this.ui.wrap(this.ui.face(1, false), text, inner + 10.0F);
            row.wrappedText = text;
            row.wrappedWidth = inner;
         }

         return row.lines.size() * 12 + 6;
      } else if (setting instanceof GroupSetting) {
         return 22.0F;
      } else if (setting instanceof SliderSetting slider) {
         return !slider.isString ? 36.0F : 24.0F + (this.expanded.contains(setting) ? this.chipLayout(slider, 0.0F, 0.0F, inner) + 2.0F : 0.0F);
      } else if (setting instanceof ColorSetting color) {
         return 24.0F + (this.expanded.contains(setting) ? (color.hasAlpha() ? 56 : 42) : 0);
      } else if (isList(setting) && this.expanded.contains(setting)) {
         int count = this.entryCount(setting);
         int suggested = this.suggestionOwner == setting ? this.suggestions.size() : 0;
         return 48.0F + suggested * 18.0F + Math.max(1, count) * 18.0F + 4.0F;
      } else {
         return 24.0F;
      }
   }

   private float chipLayout(SliderSetting slider, float originX, float originY, float width) {
      String[] options = slider.getOptions();
      int count = options.length + (slider.canBeDisabled ? 1 : 0);
      if (this.chips.length < count * 3) {
         this.chips = new float[count * 3 + 12];
      }

      Face face = this.ui.face(1, false);
      float cx = 0.0F;
      float cy = 0.0F;

      for (int i = 0; i < count; i++) {
         String label = chipLabel(slider, i);
         float cw = face.width(label) + 12;
         if (cx > 0.0F && cx + cw > width) {
            cx = 0.0F;
            cy += 20.0F;
         }

         this.chips[i * 3] = originX + cx;
         this.chips[i * 3 + 1] = originY + cy;
         this.chips[i * 3 + 2] = cw;
         cx += cw + 4.0F;
      }

      return cy + 20.0F;
   }

   private static String chipLabel(SliderSetting slider, int index) {
      if (slider.canBeDisabled) {
         if (index == 0) {
            return "Off";
         }

         index--;
      }

      return slider.getOptions()[index];
   }

   private static int chipValue(SliderSetting slider, int index) {
      return slider.canBeDisabled ? index - 1 : index;
   }

   private int entryCount(Setting setting) {
      if (setting instanceof StringListSetting list) {
         return list.getEntries().size();
      } else if (setting instanceof PlayerListSetting list) {
         return list.getEntries().size();
      } else {
         return setting instanceof BlockListSetting list ? list.getBlocks().size() : 0;
      }
   }

   private BreezeSettingsView.Entry entry(Setting setting, int index) {
      if (setting instanceof StringListSetting list) {
         String value = list.getEntries().get(index);
         return new BreezeSettingsView.Entry(value, value, null);
      } else if (setting instanceof PlayerListSetting list) {
         PlayerEntry value = list.getEntries().get(index);
         return new BreezeSettingsView.Entry(value.getKey(), value.getDisplayName(), null);
      } else if (setting instanceof BlockListSetting list) {
         String id = list.getBlocks().get(index);
         String kind = setting instanceof PotionListSetting ? "p:" : (setting instanceof ItemListSetting ? "i:" : "b:");
         BreezeSettingsView.Entry cached = this.labels.get(kind + id);
         if (cached == null) {
            String label;
            ItemStack icon;
            try {
               if (setting instanceof PotionListSetting) {
                  label = PotionSearchIndex.getDisplayName(id);
                  icon = PotionSearchIndex.getItemStack(id);
               } else if (setting instanceof ItemListSetting) {
                  label = ItemSearchIndex.getDisplayName(id);
                  icon = ItemSearchIndex.getItemStack(id);
               } else {
                  label = BlockSearchIndex.getDisplayName(id);
                  icon = BlockSearchIndex.getItemStack(id);
               }
            } catch (RuntimeException failure) {
               label = id;
               icon = null;
            }

            cached = new BreezeSettingsView.Entry(id, label == null ? id : label, icon);
            this.labels.put(kind + id, cached);
         }

         return cached;
      } else {
         return new BreezeSettingsView.Entry("", "", null);
      }
   }

   private void removeEntry(Setting setting, BreezeSettingsView.Entry entry) {
      if (setting instanceof StringListSetting list) {
         list.removeEntry(entry.id);
      } else if (setting instanceof PlayerListSetting list) {
         list.removePlayer(entry.id);
      } else if (setting instanceof ItemListSetting list) {
         list.removeItem(entry.id);
      } else if (setting instanceof PotionListSetting list) {
         list.removePotion(entry.id);
      } else if (setting instanceof BlockListSetting list) {
         list.removeBlock(entry.id);
      }

      this.refreshSuggestions(true);
      this.changed();
   }

   private void addFromInput(Setting setting) {
      String value = this.input.text.trim();
      if (!value.isEmpty()) {
         boolean added = false;
         if (setting instanceof StringListSetting list) {
            added = list.addEntry(value);
         } else if (setting instanceof PlayerListSetting list) {
            added = list.addPlayer(value);
         } else if (setting instanceof BlockListSetting) {
            this.refreshSuggestions(false);
            if (this.suggestionOwner == setting && !this.suggestions.isEmpty()) {
               this.addSuggestion(setting, this.suggestions.get(0));
               return;
            }
         }

         if (added) {
            this.input.set("");
            this.changed();
         } else {
            this.ui.toast("Could not add \"" + value + "\"");
         }
      }
   }

   private void addSuggestion(Setting setting, BreezeSettingsView.Entry entry) {
      if (setting instanceof ItemListSetting list) {
         list.addItem(entry.id);
      } else if (setting instanceof PotionListSetting list) {
         list.addPotion(entry.id);
      } else if (setting instanceof BlockListSetting list) {
         list.addBlock(entry.id);
      }

      this.input.set("");
      this.refreshSuggestions(true);
      this.changed();
   }

   private void refreshSuggestions(boolean force) {
      if (this.editing instanceof BlockListSetting && this.expanded.contains(this.editing)) {
         String query = this.input.text.trim();
         if (force || this.editing != this.suggestionOwner || !query.equals(this.suggestionQuery)) {
            this.suggestionOwner = this.editing;
            this.suggestionQuery = query;
            this.suggestions.clear();
            if (!query.isEmpty()) {
               try {
                  if (this.editing instanceof PotionListSetting potions) {
                     for (PotionEntry result : PotionSearchIndex.search(query, potions)) {
                        if (!potions.containsPotion(result.key)) {
                           this.suggestions.add(new BreezeSettingsView.Entry(result.key, result.displayName, PotionSearchIndex.getItemStack(result.key)));
                           if (this.suggestions.size() >= 5) {
                              break;
                           }
                        }
                     }
                  } else if (this.editing instanceof ItemListSetting items) {
                     for (GroupedItemResult result : ItemSearchIndex.searchGrouped(query, items)) {
                        if (!result.variants.isEmpty()) {
                           ItemEntry first = result.variants.get(0);
                           String id = result.isSingleVariant()
                              ? first.storageId
                              : (result.getAllSelectionStorageId() != null ? result.getAllSelectionStorageId() : result.registryId + ":*");
                           if (!items.getItems().contains(id)) {
                              String label = result.isSingleVariant() ? first.displayName : result.getGroupDisplayName() + " (all)";
                              this.suggestions.add(new BreezeSettingsView.Entry(id, label, result.getCyclingIcon()));
                              if (this.suggestions.size() >= 5) {
                                 break;
                              }
                           }
                        }
                     }
                  } else {
                     BlockListSetting blocks = (BlockListSetting)this.editing;

                     for (BlockSearchIndex.GroupedBlockResult result : BlockSearchIndex.searchGrouped(query, blocks)) {
                        if (!result.variants.isEmpty()) {
                           BlockSearchIndex.BlockEntry first = result.variants.get(0);
                           String id = result.isSingleVariant() ? first.storageId : result.registryId + ":*";
                           if (!blocks.getBlocks().contains(id)) {
                              String label = result.isSingleVariant() ? first.displayName : first.displayName + " (all)";
                              this.suggestions.add(new BreezeSettingsView.Entry(id, label, result.getCyclingIcon()));
                              if (this.suggestions.size() >= 5) {
                                 break;
                              }
                           }
                        }
                     }
                  }
               } catch (RuntimeException failure) {
                  this.suggestions.clear();
               }
            }
         }
      } else {
         if (this.suggestionOwner != null) {
            this.suggestions.clear();
            this.suggestionOwner = null;
            this.suggestionQuery = null;
         }
      }
   }

   private float maximum() {
      return Math.max(0.0F, this.contentHeight - (this.y + this.h - this.listTop) + 4.0F);
   }

   void draw(float x, float y, float w, float h) {
      this.x = x;
      this.y = y;
      this.w = w;
      this.h = h;
      this.listTop = this.embedded ? y : y + 44.0F;
      if (this.module != null) {
         if (this.dragging != null && !Mouse.isButtonDown(0)) {
            this.dragging = null;
         }

         if (this.colorDrag != null && !Mouse.isButtonDown(0)) {
            this.colorDrag = null;
         }

         if (this.dragging != null) {
            this.drag();
         }

         if (this.colorDrag != null) {
            this.pick();
         }

         this.ui.holdScale = this.dragging == Gui.breezeScale;
         this.refreshSuggestions(false);
         this.layout();
         this.target = Math.max(0.0F, Math.min(this.maximum(), this.target));
         this.scroll = BreezeLayout.animated() ? this.ui.approach(this.scroll, this.target) : this.target;
         this.scroll = Math.max(0.0F, Math.min(this.maximum(), this.scroll));
         if (!this.embedded) {
            this.drawHeader();
         }

         float bottom = y + h;
         boolean listHover = BreezeLayout.inside(this.ui.mouseX, this.ui.mouseY, 124.0F, this.listTop, 416.0F, bottom - this.listTop);

         for (BreezeSettingsView.Row row : this.rows) {
            float ry = this.listTop + row.y - this.scroll;
            if (!(ry > bottom) && !(ry + row.h < this.listTop)) {
               boolean over = listHover && BreezeLayout.inside(this.ui.mouseX, this.ui.mouseY, x + this.indent(row), ry, w - this.indent(row), row.h);
               row.hover = this.ui.approach(row.hover, over ? 1.0F : 0.0F);
               if (row.setting instanceof ButtonSetting button) {
                  row.on = this.ui.approach(row.on, button.isToggled() ? 1.0F : 0.0F);
               }

               if (row.setting instanceof GroupSetting group) {
                  row.open = this.ui.approach(row.open, group.isOpened() ? 1.0F : 0.0F);
               }
            }
         }

         this.ui.clip(125.0F, this.listTop - 2.0F, 415.0F, bottom - this.listTop + 2.0F);

         try {
            this.ui.pen.begin();

            for (BreezeSettingsView.Row row : this.rows) {
               float ry = this.listTop + row.y - this.scroll;
               if (!(ry > bottom) && !(ry + row.h < this.listTop - 2.0F)) {
                  this.shapes(row, ry);
               }
            }

            this.ui.pen.end();

            for (BreezeSettingsView.Row row : this.rows) {
               float ry = this.listTop + row.y - this.scroll;
               if (!(ry > bottom) && !(ry + row.h < this.listTop - 2.0F)) {
                  this.labels(row, ry);
               }
            }
         } finally {
            this.ui.pen.end();
            this.ui.unclip();
         }

         if (this.rows.isEmpty()) {
            this.ui.textCenter(this.ui.face(2, false), "This module has no settings.", x + w * 0.5F, this.listTop + 24.0F, -7436640);
         }

         float maximum = this.maximum();
         if (maximum > 0.0F) {
            float viewport = bottom - this.listTop;
            float content = viewport + maximum;
            float thumb = Math.max(18.0F, viewport * viewport / content);
            float ty = this.listTop + (viewport - thumb) * (this.scroll / maximum);
            this.ui.pen.begin();
            this.ui.pen.round(536.8F, ty, 2.0F, thumb, 1.0F, -2142615722);
            this.ui.pen.end();
         }
      }
   }

   private void drawHeader() {
      float top = this.y + 1.0F;
      this.toggleable = this.module.canBeEnabled() && !(this.module instanceof Gui);
      float right = this.x + this.w;
      this.toggleX = right - 26.0F;
      if (this.toggleable) {
         right = this.toggleX - 8.0F;
      }

      Face small = this.ui.face(1, false);
      String bind = this.bindingModule ? "Press a key..." : BreezeLayout.keyName(this.module.getKeycode());
      this.bindW = Math.max(54, small.width(bind) + 28);
      this.bindX = right - this.bindW;
      this.favoriteX = this.bindX - 24.0F;
      this.backX = this.x;
      this.backHover = this.ui.approach(this.backHover, this.ui.hover(this.backX, top, 18.0F, 18.0F) ? 1.0F : 0.0F);
      this.favoriteHover = this.ui.approach(this.favoriteHover, this.ui.hover(this.favoriteX, top, 18.0F, 18.0F) ? 1.0F : 0.0F);
      this.bindHover = this.ui.approach(this.bindHover, !this.ui.hover(this.bindX, top, this.bindW, 18.0F) && !this.bindingModule ? 0.0F : 1.0F);
      this.toggleHover = this.ui.approach(this.toggleHover, this.toggleable && this.ui.hover(this.toggleX, top + 2.0F, 26.0F, 14.0F) ? 1.0F : 0.0F);
      this.toggleAmount = this.ui.approach(this.toggleAmount, this.module.isEnabled() ? 1.0F : 0.0F);
      boolean favorite = BreezeLayout.isFavorite(this.module);
      BreezeIcons pen = this.ui.pen;
      pen.begin();
      pen.round(this.backX, top, 18.0F, 18.0F, 4.0F, BreezePalette.mix(-14080211, -13619658, this.backHover));
      pen.chevronLeft(this.backX + 9.0F, top + 9.0F, 10.0F, 1.3F, -2563852);
      pen.round(this.favoriteX, top, 18.0F, 18.0F, 4.0F, BreezePalette.mix(-14080211, -13619658, this.favoriteHover));
      pen.star(this.favoriteX + 9.0F, top + 9.0F, 5.4F, favorite, 1.1F, favorite ? -868018 : -7436640);
      int bindFill = this.bindingModule ? -12303938 : BreezePalette.mix(-14080211, -13619658, this.bindHover);
      pen.round(this.bindX, top, this.bindW, 18.0F, 4.0F, bindFill);
      pen.keyboard(this.bindX + 6.0F, top + 3.0F, 12.0F, this.bindingModule ? -2563852 : -7436640);
      if (this.toggleable) {
         this.toggleSwitch(this.toggleX, top + 2.5F, this.toggleAmount, this.toggleHover);
      }

      pen.end();
      float titleRight = this.favoriteX - 8.0F;
      Face title = this.ui.face(5, true);
      this.ui.textMid(title, this.ui.trim(title, this.module.getDisplayName(), titleRight - (this.x + 26.0F)), this.x + 26.0F, top + 9.0F, -2234373);
      this.ui.textMid(small, this.ui.trim(small, BreezeDescriptions.of(this.module), this.w - 30.0F), this.x + 2.0F, top + 30.0F, -7436640);
      this.ui.textMid(small, bind, this.bindX + 22.0F, top + 9.0F, this.bindingModule ? -2563852 : -5989450);
   }

   private void toggleSwitch(float sx, float sy, float amount, float hover) {
      int track = BreezePalette.mix(BreezePalette.mix(-13948623, -13224899, hover * 0.6F), -12303938, amount);
      this.ui.pen.round(sx, sy, 24.0F, 13.0F, 6.5F, track);
      this.ui.pen.circle(sx + 6.5F + 11.0F * amount, sy + 6.5F, 4.6F, BreezePalette.mix(-6515538, -788737, amount));
   }

   private void shapes(BreezeSettingsView.Row row, float ry) {
      BreezeIcons pen = this.ui.pen;
      Setting setting = row.setting;
      float rx = this.x + this.indent(row);
      float rw = this.w - this.indent(row);
      float right = rx + rw - 10.0F;
      float cy = ry + 12.0F;
      if (!(setting instanceof DescriptionSetting)) {
         if (setting instanceof GroupSetting) {
            pen.round(rx, ry, rw, row.h, 5.0F, BreezePalette.mix(-14540503, -14014158, row.hover * 0.6F));
            pen.chevronDown(rx + 11.0F, ry + row.h * 0.5F, 9.0F, 1.3F, row.open, -7436640);
         } else {
            pen.round(rx, ry, rw, row.h, 5.0F, BreezePalette.mix(-15066849, -14737883, row.hover));
            if (setting instanceof ButtonSetting button) {
               if (button.isMethodButton) {
                  pen.round(right - 36.0F, ry + 4.0F, 36.0F, 16.0F, 4.0F, BreezePalette.mix(-14080211, -12303938, row.hover * 0.75F));
               } else {
                  this.toggleSwitch(right - 24.0F, cy - 6.5F, row.on, row.hover);
               }
            } else if (setting instanceof SliderSetting slider) {
               if (!slider.isString) {
                  Face face = this.ui.face(2, false);
                  String value = sliderValue(slider);
                  float vw = face.width(value) + 10;
                  pen.round(right - vw, ry + 4.0F, vw, 15.0F, 3.5F, BreezePalette.mix(-14080211, -13619658, row.hover));
                  float tx = rx + 10.0F;
                  float tw = rw - 20.0F;
                  float ty = ry + 27.0F;
                  float fraction = sliderFraction(slider);
                  pen.round(tx, ty - 1.5F, tw, 3.0F, 1.5F, -13948623);
                  if (fraction > 0.0F) {
                     pen.round(tx, ty - 1.5F, Math.max(3.0F, tw * fraction), 3.0F, 1.5F, -12303938);
                  }

                  float knob = tx + tw * fraction;
                  pen.circle(knob, ty, this.dragging == slider ? 5.2F : 4.4F, -2036993);
                  pen.circle(knob, ty, 1.8F, -12303938);
               } else {
                  Face face = this.ui.face(1, false);
                  String value = slider.canBeDisabled && slider.getInput() == -1.0 ? "Off" : slider.getSelectedOption();
                  float vw = face.width(value) + 24;
                  boolean open = this.expanded.contains(setting);
                  pen.round(right - vw, ry + 4.0F, vw, 16.0F, 4.0F, open ? -12303938 : BreezePalette.mix(-14080211, -13619658, row.hover));
                  pen.chevronDown(right - 8.0F, ry + 12.0F, 7.0F, 1.1F, open ? 1.0F : 0.0F, -2563852);
                  if (open) {
                     this.chipLayout(slider, rx + 10.0F, ry + 24.0F, rw - 20.0F);
                     int count = slider.getOptions().length + (slider.canBeDisabled ? 1 : 0);
                     int selected = (int)slider.getInput();

                     for (int i = 0; i < count; i++) {
                        float chipX = this.chips[i * 3];
                        float chipY = this.chips[i * 3 + 1];
                        float chipW = this.chips[i * 3 + 2];
                        boolean active = chipValue(slider, i) == selected;
                        boolean over = BreezeLayout.inside(this.ui.mouseX, this.ui.mouseY, chipX, chipY, chipW, 16.0F);
                        pen.round(chipX, chipY, chipW, 16.0F, 4.0F, active ? -12303938 : BreezePalette.mix(-14080211, -13619658, over ? 1.0F : 0.0F));
                     }
                  }
               }
            } else if (setting instanceof ColorSetting color) {
               int rgb = color.getColor();
               pen.round(right - 24.0F, ry + 6.0F, 24.0F, 12.0F, 3.0F, 0xFF000000 | rgb);
               pen.roundStroke(right - 24.0F, ry + 6.0F, 24.0F, 12.0F, 3.0F, pen.pixel(), 1090519039);
               if (this.expanded.contains(setting)) {
                  this.drawPicker(color, rx, ry, rw);
               }
            } else if (setting instanceof KeySetting key) {
               Face face = this.ui.face(1, false);
               String label = this.bindingKey == key ? "Press a key..." : BreezeLayout.keyName(key.getKey());
               float kw = Math.max(46, face.width(label) + 14);
               pen.round(right - kw, ry + 4.0F, kw, 16.0F, 4.0F, this.bindingKey == key ? -12303938 : BreezePalette.mix(-14080211, -13619658, row.hover));
            } else if (setting instanceof TextSetting) {
               float fw = Math.min(190.0F, rw * 0.5F);
               boolean active = this.editing == setting && this.input.focused;
               pen.round(right - fw, ry + 4.0F, fw, 16.0F, 4.0F, active ? -13619658 : -14080211);
               if (active) {
                  pen.roundStroke(right - fw, ry + 4.0F, fw, 16.0F, 4.0F, 1.0F, -13356710);
               }
            } else if (isList(setting)) {
               boolean open = this.expanded.contains(setting);
               pen.chevronDown(right - 6.0F, cy, 7.0F, 1.1F, open ? 1.0F : 0.0F, -7436640);
               if (open) {
                  this.listShapes(row, rx, ry, rw);
               }
            }
         }
      }
   }

   private void listShapes(BreezeSettingsView.Row row, float rx, float ry, float rw) {
      BreezeIcons pen = this.ui.pen;
      Setting setting = row.setting;
      float right = rx + rw - 10.0F;
      boolean active = this.editing == setting && this.input.focused;
      float fieldY = ry + 24.0F + 2.0F;
      pen.round(rx + 10.0F, fieldY, rw - 66.0F, 18.0F, 4.0F, active ? -13619658 : -14080211);
      if (active) {
         pen.roundStroke(rx + 10.0F, fieldY, rw - 66.0F, 18.0F, 4.0F, 1.0F, -13356710);
      }

      boolean addHover = BreezeLayout.inside(this.ui.mouseX, this.ui.mouseY, right - 40.0F, fieldY, 40.0F, 18.0F);
      pen.round(right - 40.0F, fieldY, 40.0F, 18.0F, 4.0F, addHover ? -11646005 : -12303938);
      float lineY = ry + 24.0F + 24.0F;
      if (this.suggestionOwner == setting) {
         for (BreezeSettingsView.Entry suggestion : this.suggestions) {
            boolean over = BreezeLayout.inside(this.ui.mouseX, this.ui.mouseY, rx + 10.0F, lineY, rw - 20.0F, 16.0F);
            pen.round(rx + 10.0F, lineY, rw - 20.0F, 16.0F, 3.0F, over ? -13751483 : -14409169);
            pen.plus(right - 8.0F, lineY + 8.0F, 6.0F, 1.2F, -4274704);
            lineY += 18.0F;
         }
      }

      int count = this.entryCount(setting);

      for (int i = 0; i < count; i++) {
         boolean over = BreezeLayout.inside(this.ui.mouseX, this.ui.mouseY, rx + 10.0F, lineY, rw - 20.0F, 16.0F);
         if (over) {
            pen.round(rx + 10.0F, lineY, rw - 20.0F, 16.0F, 3.0F, -14672090);
         }

         boolean removeHover = BreezeLayout.inside(this.ui.mouseX, this.ui.mouseY, right - 16.0F, lineY, 16.0F, 16.0F);
         pen.close(right - 8.0F, lineY + 8.0F, 5.4F, 1.15F, removeHover ? -1747350 : -10528655);
         if (setting instanceof InventoryItemListSetting) {
            pen.round(right - 74.0F, lineY + 1.0F, 34.0F, 14.0F, 3.0F, -14080211);
            pen.arrow(right - 30.0F, lineY + 8.0F, 6.0F, true, 1.1F, i > 0 ? -7436640 : -10528655);
            pen.arrow(right - 22.0F, lineY + 8.0F, 6.0F, false, 1.1F, i < count - 1 ? -7436640 : -10528655);
         }

         lineY += 18.0F;
      }
   }

   private void drawPicker(ColorSetting color, float rx, float ry, float rw) {
      BreezeIcons pen = this.ui.pen;
      if (this.picking != color) {
         this.picking = color;
         this.pickHue = color.getHue();
         this.pickSaturation = color.getSaturation();
         this.pickBrightness = color.getBrightness();
      } else if (this.colorDrag != color) {
         int expected = Color.HSBtoRGB(this.pickHue / 360.0F, this.pickSaturation, this.pickBrightness) & 16777215;
         if (expected != color.getRGB()) {
            this.pickHue = color.getHue();
            this.pickSaturation = color.getSaturation();
            this.pickBrightness = color.getBrightness();
         }
      }

      float boxH = color.hasAlpha() ? 50.0F : 36.0F;
      float bx = rx + 10.0F;
      float by = ry + 24.0F + 2.0F;
      float bw = 110.0F;
      int hue = 0xFF000000 | Color.HSBtoRGB(this.pickHue / 360.0F, 1.0F, 1.0F);
      pen.gradient(bx, by, bw, boxH, -1, hue, hue, -1);
      pen.gradient(bx, by, bw, boxH, 0, 0, -16777216, -16777216);
      pen.ring(bx + bw * this.pickSaturation, by + boxH * (1.0F - this.pickBrightness), 3.0F, 1.2F, -1);
      float hx = rx + 130.0F;
      float hw = rw - 140.0F;
      float hy = ry + 24.0F + 4.0F;

      for (int i = 0; i < 6; i++) {
         int from = 0xFF000000 | Color.HSBtoRGB(i / 6.0F, 1.0F, 1.0F);
         int to = 0xFF000000 | Color.HSBtoRGB((i + 1) / 6.0F, 1.0F, 1.0F);
         pen.gradient(hx + hw * i / 6.0F, hy, hw / 6.0F, 8.0F, from, to, to, from);
      }

      pen.round(hx + hw * this.pickHue / 360.0F - 1.5F, hy - 1.5F, 3.0F, 11.0F, 1.5F, -1);
      if (color.hasAlpha()) {
         float ay = hy + 14.0F;
         int rgb = color.getRGB();
         pen.rect(hx, ay, hw, 8.0F, -13948623);

         for (int i = 0; i < (int)(hw / 4.0F); i += 2) {
            pen.rect(hx + i * 4, ay, 4.0F, 4.0F, -12961726);
         }

         for (int i = 1; i < (int)(hw / 4.0F); i += 2) {
            pen.rect(hx + i * 4, ay + 4.0F, 4.0F, 4.0F, -12961726);
         }

         pen.gradient(hx, ay, hw, 8.0F, rgb, 0xFF000000 | rgb, 0xFF000000 | rgb, rgb);
         pen.round(hx + hw * color.getAlpha() / 255.0F - 1.5F, ay - 1.5F, 3.0F, 11.0F, 1.5F, -1);
      }
   }

   private void labels(BreezeSettingsView.Row row, float ry) {
      Setting setting = row.setting;
      float rx = this.x + this.indent(row);
      float rw = this.w - this.indent(row);
      float right = rx + rw - 10.0F;
      float cy = ry + 12.0F;
      Face name = this.ui.face(3, false);
      Face small = this.ui.face(1, false);
      Face value = this.ui.face(2, false);
      if (setting instanceof DescriptionSetting) {
         for (int i = 0; i < row.lines.size(); i++) {
            this.ui.text(small, row.lines.get(i), rx + 4.0F, ry + 3.0F + i * 12, -7436640);
         }
      } else if (setting instanceof GroupSetting) {
         Face bold = this.ui.face(3, true);
         this.ui.textMid(bold, this.ui.trim(bold, setting.getName(), rw - 34.0F), rx + 22.0F, ry + row.h * 0.5F, -2563852);
      } else {
         float control = 0.0F;
         if (setting instanceof ButtonSetting button) {
            control = button.isMethodButton ? 36.0F : 24.0F;
            if (button.isMethodButton) {
               this.ui.textCenter(small, "Run", right - 18.0F, ry + 12.0F, -2563852);
            }
         } else if (setting instanceof SliderSetting slider) {
            if (!slider.isString) {
               String text = sliderValue(slider);
               control = value.width(text) + 10;
               this.ui.textRight(value, text, right - 5.0F, ry + 11.6F, -2563852);
               if (this.ui.screen.isEditingSlider(slider)) {
                  this.ui.screen.positionSliderValueEditor(slider, right, ry + 11.6F, 72.0F, 1.1666666F);
               }
            } else {
               String text = slider.canBeDisabled && slider.getInput() == -1.0 ? "Off" : slider.getSelectedOption();
               control = small.width(text) + 24;
               this.ui.textMid(small, text, right - control + 8.0F, ry + 12.0F, -2563852);
               if (this.expanded.contains(setting)) {
                  this.chipLayout(slider, rx + 10.0F, ry + 24.0F, rw - 20.0F);
                  int count = slider.getOptions().length + (slider.canBeDisabled ? 1 : 0);
                  int selected = (int)slider.getInput();

                  for (int i = 0; i < count; i++) {
                     boolean active = chipValue(slider, i) == selected;
                     this.ui.textMid(small, chipLabel(slider, i), this.chips[i * 3] + 6.0F, this.chips[i * 3 + 1] + 8.0F, active ? -2563852 : -5989450);
                  }
               }
            }
         } else if (setting instanceof ColorSetting color) {
            String hex = String.format(Locale.ROOT, "#%06X", color.getRGB());
            control = 30 + small.width(hex);
            this.ui.textRight(small, hex, right - 30.0F, cy, -7436640);
            if (this.expanded.contains(setting)) {
               float hx = rx + 130.0F;
               float hy = ry + 24.0F + 4.0F;
               String detail = color.hasAlpha() ? "Alpha " + Math.round(color.getAlpha() / 2.55F) + "%" : "Hue " + Math.round(this.pickHue) + "°";
               this.ui.text(small, detail, hx, hy + (color.hasAlpha() ? 30 : 16), -7436640);
            }
         } else if (setting instanceof KeySetting key) {
            String label = this.bindingKey == key ? "Press a key..." : BreezeLayout.keyName(key.getKey());
            control = Math.max(46, small.width(label) + 14);
            this.ui.textCenter(small, label, right - control * 0.5F, ry + 12.0F, -2563852);
         } else if (setting instanceof TextSetting text) {
            float fw = Math.min(190.0F, rw * 0.5F);
            control = fw;
            if (this.editing == setting && this.input.focused) {
               this.input.draw(this.ui, small, right - fw + 6.0F, ry + 12.0F, fw - 12.0F, -2563852, text.getPlaceholder(), -8752756);
            } else {
               String shown = text.getText().isEmpty() ? text.getPlaceholder() : text.getText();
               this.ui.textMid(small, this.ui.trim(small, shown, fw - 12.0F), right - fw + 6.0F, ry + 12.0F, text.getText().isEmpty() ? -8752756 : -2563852);
            }
         } else if (isList(setting)) {
            int count = this.entryCount(setting);
            String summary = count == 1 ? "1 entry" : count + " entries";
            control = small.width(summary) + 18;
            this.ui.textRight(small, summary, right - 14.0F, cy, -7436640);
            if (this.expanded.contains(setting)) {
               this.listLabels(row, rx, ry, rw);
            }
         }

         float nameY = setting instanceof SliderSetting slider && !slider.isString ? ry + 11.6F : cy;
         this.ui.textMid(name, this.ui.trim(name, setting.getName(), rw - 30.0F - control), rx + 10.0F, nameY, -2563852);
      }
   }

   private void listLabels(BreezeSettingsView.Row row, float rx, float ry, float rw) {
      Setting setting = row.setting;
      Face small = this.ui.face(1, false);
      float right = rx + rw - 10.0F;
      float fieldY = ry + 24.0F + 2.0F;
      String placeholder = setting instanceof StringListSetting list
         ? list.getPlaceholder()
         : (
            setting instanceof PlayerListSetting list
               ? list.getPlaceholder()
               : (setting instanceof PotionListSetting ? "Search effects..." : (setting instanceof ItemListSetting ? "Search items..." : "Search blocks..."))
         );
      if (this.editing == setting && this.input.focused) {
         this.input.draw(this.ui, small, rx + 16.0F, fieldY + 9.0F, rw - 78.0F, -2563852, placeholder, -8752756);
      } else {
         this.ui.textMid(small, this.ui.trim(small, placeholder, rw - 78.0F), rx + 16.0F, fieldY + 9.0F, -8752756);
      }

      this.ui.textCenter(small, "Add", right - 20.0F, fieldY + 9.0F, -2563852);
      float lineY = ry + 24.0F + 24.0F;
      boolean icons = setting instanceof BlockListSetting;
      if (this.suggestionOwner == setting) {
         for (BreezeSettingsView.Entry suggestion : this.suggestions) {
            if (icons) {
               this.ui.item(suggestion.icon, rx + 14.0F, lineY + 1.0F, 14.0F);
            }

            this.ui.textMid(small, this.ui.trim(small, suggestion.label, rw - 60.0F), rx + (icons ? 34 : 16), lineY + 8.0F, -4274704);
            lineY += 18.0F;
         }
      }

      int count = this.entryCount(setting);
      if (count == 0) {
         this.ui.textMid(small, "Nothing added yet.", rx + 16.0F, lineY + 8.0F, -10528655);
      } else {
         for (int i = 0; i < count; i++) {
            BreezeSettingsView.Entry entry = this.entry(setting, i);
            if (icons) {
               this.ui.item(entry.icon, rx + 14.0F, lineY + 1.0F, 14.0F);
            }

            float labelRight = setting instanceof InventoryItemListSetting ? right - 80.0F : right - 20.0F;
            float labelX = rx + (icons ? 34 : 16);
            this.ui.textMid(small, this.ui.trim(small, entry.label, labelRight - labelX), labelX, lineY + 8.0F, -2563852);
            if (setting instanceof InventoryItemListSetting inventory) {
               Integer slot = inventory.getAssignedSlot(entry.id);
               this.ui.textCenter(small, "Slot " + (slot == null ? "-" : slot), right - 57.0F, lineY + 8.0F, -5989450);
            }

            lineY += 18.0F;
         }
      }
   }

   private static String sliderValue(SliderSetting slider) {
      if (slider.canBeDisabled && slider.getInput() == -1.0) {
         return "Off";
      }

      if (slider.getMinString() != null && slider.getInput() == slider.getMin()) {
         return Utils.stripColor(slider.getMinString());
      }

      String suffix = slider.getSuffix();
      return Utils.asWholeNum(slider.getInput()) + (suffix == null ? "" : suffix);
   }

   private static float sliderFraction(SliderSetting slider) {
      double range = slider.getMax() - slider.getMin();
      return !(range <= 0.0) && (!slider.canBeDisabled || slider.getInput() != -1.0)
         ? (float)Math.max(0.0, Math.min(1.0, (slider.getInput() - slider.getMin()) / range))
         : 0.0F;
   }

   private void drag() {
      float fraction = Math.max(0.0F, Math.min(1.0F, (this.ui.mouseX - this.dragLeft) / Math.max(1.0F, this.dragWidth)));
      double next = this.dragging.getMin() + fraction * (this.dragging.getMax() - this.dragging.getMin());
      double step = this.dragging.getInterval();
      double snapped = step > 0.0 ? Math.round(next / step) * step : next;
      if (!(Math.abs(snapped - this.dragging.getInput()) < 1.0E-5)) {
         this.dragging.setValueWithEvent(next);
         this.module.onSlide(this.dragging);
         this.changed();
      }
   }

   private void pick() {
      float fx = Math.max(0.0F, Math.min(1.0F, (this.ui.mouseX - this.pickX) / Math.max(1.0F, this.pickW)));
      float fy = Math.max(0.0F, Math.min(1.0F, (this.ui.mouseY - this.pickY) / Math.max(1.0F, this.pickH)));
      if (this.colorPart == 1) {
         this.pickSaturation = fx;
         this.pickBrightness = 1.0F - fy;
         this.colorDrag.setFromHSB(this.pickHue, this.pickSaturation, this.pickBrightness);
      } else if (this.colorPart == 2) {
         this.pickHue = fx * 360.0F;
         this.colorDrag.setFromHSB(this.pickHue, this.pickSaturation, this.pickBrightness);
      } else {
         this.colorDrag.setAlpha(Math.round(fx * 255.0F));
      }

      this.changed();
   }

   boolean click(float mx, float my, int button) {
      if (!this.bindingModule && this.bindingKey == null) {
         if (this.module == null) {
            return false;
         }

         float top = this.y + 1.0F;
         if (!this.embedded && my < this.listTop) {
            this.commit();
            if (button != 0) {
               return true;
            }

            if (BreezeLayout.inside(mx, my, this.backX, top, 18.0F, 18.0F)) {
               this.ui.closeSettings();
            } else if (BreezeLayout.inside(mx, my, this.favoriteX, top, 18.0F, 18.0F)) {
               this.ui.toggleFavorite(this.module);
            } else if (BreezeLayout.inside(mx, my, this.bindX, top, this.bindW, 18.0F)) {
               this.bindingModule = true;
            } else if (this.toggleable && BreezeLayout.inside(mx, my, this.toggleX, top, 26.0F, 18.0F)) {
               this.module.toggle();
               this.changed();
            }

            return true;
         } else if (!(my < this.listTop) && !(my > this.y + this.h)) {
            for (BreezeSettingsView.Row row : this.rows) {
               float ry = this.listTop + row.y - this.scroll;
               float rx = this.x + this.indent(row);
               float rw = this.w - this.indent(row);
               if (BreezeLayout.inside(mx, my, rx, ry, rw, row.h)) {
                  if (this.editing != row.setting) {
                     this.commit();
                  }

                  this.clickRow(row, rx, ry, rw, mx, my, button);
                  return true;
               }
            }

            this.commit();
            return true;
         } else {
            this.commit();
            return true;
         }
      } else {
         if (button > 1) {
            this.applyBind(1000 + button);
         } else {
            this.bindingModule = false;
            this.bindingKey = null;
         }

         return true;
      }
   }

   private void clickRow(BreezeSettingsView.Row row, float rx, float ry, float rw, float mx, float my, int button) {
      Setting setting = row.setting;
      float right = rx + rw - 10.0F;
      if (setting instanceof ButtonSetting b) {
         if (button != 0) {
            return;
         }

         if (b.isMethodButton) {
            b.runMethod();
         } else {
            b.toggle();
         }

         this.module.guiButtonToggled(b);
         this.changed();
      } else if (setting instanceof GroupSetting g) {
         g.setOpened(!g.isOpened());
      } else if (setting instanceof KeySetting k) {
         if (button == 0) {
            this.bindingKey = k;
         } else if (button == 1) {
            k.setKey(0);
            this.changed();
         }
      } else if (setting instanceof SliderSetting s) {
         if (!s.isString) {
            this.clickSlider(s, rx, ry, rw, mx, my, button);
         } else {
            this.clickChoice(s, rx, ry, rw, mx, my, button);
         }
      } else if (setting instanceof ColorSetting c) {
         if (my < ry + 24.0F) {
            if (button != 0) {
               return;
            }

            if (!this.expanded.remove(c)) {
               this.expanded.add(c);
               this.picking = null;
            }

            return;
         }

         float boxH = c.hasAlpha() ? 50.0F : 36.0F;
         float hx = rx + 130.0F;
         float hw = rw - 140.0F;
         float hy = ry + 24.0F + 4.0F;
         if (BreezeLayout.inside(mx, my, rx + 8.0F, ry + 24.0F, 114.0F, boxH + 4.0F)) {
            this.startPick(c, 1, rx + 10.0F, ry + 24.0F + 2.0F, 110.0F, boxH);
         } else if (BreezeLayout.inside(mx, my, hx - 2.0F, hy - 3.0F, hw + 4.0F, 14.0F)) {
            this.startPick(c, 2, hx, hy, hw, 8.0F);
         } else if (c.hasAlpha() && BreezeLayout.inside(mx, my, hx - 2.0F, hy + 11.0F, hw + 4.0F, 14.0F)) {
            this.startPick(c, 3, hx, hy + 14.0F, hw, 8.0F);
         }
      } else if (setting instanceof TextSetting t) {
         float fw = Math.min(190.0F, rw * 0.5F);
         if (this.editing != t || !this.input.focused) {
            this.editing = t;
            this.input.set(t.getText());
            this.input.focus();
         }

         if (BreezeLayout.inside(mx, my, right - fw, ry, fw, 24.0F)) {
            this.input.click(this.ui.face(1, false), mx - (right - fw + 6.0F));
         }
      } else if (isList(setting)) {
         this.clickList(row, rx, ry, rw, mx, my, button);
      }
   }

   private void startPick(ColorSetting color, int part, float px, float py, float pw, float ph) {
      if (this.picking != color) {
         this.picking = color;
         this.pickHue = color.getHue();
         this.pickSaturation = color.getSaturation();
         this.pickBrightness = color.getBrightness();
      }

      this.colorDrag = color;
      this.colorPart = part;
      this.pickX = px;
      this.pickY = py;
      this.pickW = pw;
      this.pickH = ph;
      this.pick();
   }

   private void clickSlider(SliderSetting s, float rx, float ry, float rw, float mx, float my, int button) {
      float right = rx + rw - 10.0F;
      if (button == 1) {
         if (s.canBeDisabled) {
            s.setValueRawWithEvent(-1.0);
            this.module.onSlide(s);
            this.changed();
         }
      } else if (button == 0) {
         Face face = this.ui.face(2, false);
         float vw = face.width(sliderValue(s)) + 10;
         if (my < ry + 20.0F && mx >= right - vw - 4.0F) {
            Module owner = this.module;
            this.ui.screen.editSliderValue(s, value -> {
               if (s.canBeDisabled && value == -1.0) {
                  s.setValueRawWithEvent(-1.0);
               } else {
                  s.setValueWithEvent(value);
               }

               owner.onSlide(s);
               owner.guiUpdate();
               this.ui.changed(owner);
            });
         } else {
            if (my >= ry + 17.0F) {
               this.dragging = s;
               this.dragLeft = rx + 10.0F;
               this.dragWidth = rw - 20.0F;
               this.drag();
            }
         }
      }
   }

   private void clickChoice(SliderSetting s, float rx, float ry, float rw, float mx, float my, int button) {
      if (my < ry + 24.0F) {
         if (button == 0) {
            if (!this.expanded.remove(s)) {
               this.expanded.add(s);
            }
         } else if (button == 1) {
            int value = (int)s.getInput() - 1;
            if (value < (s.canBeDisabled ? -1 : 0)) {
               value = (int)s.getMax();
            }

            if (value == -1) {
               s.setValueRawWithEvent(-1.0);
            } else {
               s.setValueWithEvent(value);
            }

            this.module.onSlide(s);
            this.changed();
         }
      } else if (button == 0) {
         this.chipLayout(s, rx + 10.0F, ry + 24.0F, rw - 20.0F);
         int count = s.getOptions().length + (s.canBeDisabled ? 1 : 0);

         for (int i = 0; i < count; i++) {
            if (BreezeLayout.inside(mx, my, this.chips[i * 3], this.chips[i * 3 + 1], this.chips[i * 3 + 2], 16.0F)) {
               int value = chipValue(s, i);
               if (value < 0) {
                  s.setValueRawWithEvent(-1.0);
               } else {
                  s.setValueWithEvent(value);
               }

               this.module.onSlide(s);
               this.module.guiUpdate();
               this.changed();
               this.expanded.remove(s);
               return;
            }
         }
      }
   }

   private void clickList(BreezeSettingsView.Row row, float rx, float ry, float rw, float mx, float my, int button) {
      Setting setting = row.setting;
      float right = rx + rw - 10.0F;
      if (my < ry + 24.0F) {
         if (button == 0) {
            if (this.expanded.remove(setting)) {
               if (this.editing == setting) {
                  this.editing = null;
                  this.input.focused = false;
               }
            } else {
               this.expanded.add(setting);
               this.editing = setting;
               this.input.set("");
               this.input.focus();
            }

            this.refreshSuggestions(true);
         }
      } else {
         float fieldY = ry + 24.0F + 2.0F;
         if (my < fieldY + 20.0F) {
            if (mx >= right - 40.0F) {
               if (this.editing != setting) {
                  this.editing = setting;
                  this.input.set("");
               }

               this.addFromInput(setting);
               this.input.focus();
            } else {
               if (this.editing != setting) {
                  this.editing = setting;
                  this.input.set("");
               }

               this.input.click(this.ui.face(1, false), mx - (rx + 16.0F));
               this.refreshSuggestions(true);
            }
         } else {
            float lineY = ry + 24.0F + 24.0F;
            if (this.suggestionOwner == setting) {
               for (BreezeSettingsView.Entry suggestion : new ArrayList<>(this.suggestions)) {
                  if (my >= lineY && my < lineY + 18.0F) {
                     this.addSuggestion(setting, suggestion);
                     return;
                  }

                  lineY += 18.0F;
               }
            }

            int count = this.entryCount(setting);

            for (int i = 0; i < count; i++) {
               if (my >= lineY && my < lineY + 18.0F) {
                  BreezeSettingsView.Entry entry = this.entry(setting, i);
                  if (mx >= right - 16.0F) {
                     this.removeEntry(setting, entry);
                  } else if (setting instanceof InventoryItemListSetting inventory) {
                     if (mx >= right - 34.0F && mx < right - 26.0F && i > 0) {
                        inventory.moveItem(entry.id, i - 1);
                     } else if (mx >= right - 26.0F && mx < right - 16.0F && i < count - 1) {
                        inventory.moveItem(entry.id, i + 1);
                     } else {
                        if (!(mx >= right - 74.0F) || !(mx < right - 40.0F)) {
                           return;
                        }

                        Integer slot = inventory.getAssignedSlot(entry.id);
                        int current = slot == null ? 0 : slot;
                        inventory.setAssignedSlot(entry.id, button == 1 ? (current <= 1 ? 9 : current - 1) : current % 9 + 1);
                     }

                     this.changed();
                  }

                  return;
               }

               lineY += 18.0F;
            }
         }
      }
   }

   private void applyBind(int key) {
      if (this.bindingModule) {
         if (this.module instanceof Gui && (key == 1069 || key == 1070)) {
            return;
         }

         this.module.setBind(key);
         this.bindingModule = false;
      } else if (this.bindingKey != null) {
         this.bindingKey.setKey(key);
         this.bindingKey = null;
      }

      this.changed();
   }

   void release(int button) {
      if (button == 0) {
         this.dragging = null;
         this.colorDrag = null;
         this.ui.holdScale = false;
      }
   }

   boolean scroll(float mx, float my, int wheel) {
      if (!this.bindingModule && this.bindingKey == null) {
         if (!BreezeLayout.inside(mx, my, 124.0F, this.listTop, 416.0F, this.y + this.h - this.listTop)) {
            return false;
         }

         this.target = Math.max(0.0F, Math.min(this.maximum(), this.target - wheel / 120.0F * BreezeLayout.scrollStep()));
         return true;
      } else {
         this.applyBind(wheel > 0 ? 1069 : 1070);
         return true;
      }
   }

   boolean key(char character, int key) {
      if (this.bindingModule || this.bindingKey != null) {
         this.applyBind(key == 1 ? 0 : key);
         return true;
      }

      if (this.editing == null || !this.input.focused) {
         return false;
      }

      if (key == 1) {
         this.input.focused = false;
         if (this.editing instanceof TextSetting) {
            this.editing = null;
         }

         return true;
      } else if (key != 28 && key != 156) {
         String before = this.input.text;
         this.input.key(character, key);
         if (!before.equals(this.input.text)) {
            this.refreshSuggestions(true);
         }

         return true;
      } else {
         if (this.editing instanceof TextSetting) {
            this.commit();
         } else {
            this.addFromInput(this.editing);
         }

         return true;
      }
   }

   static final class Entry {
      final String id;
      final String label;
      final ItemStack icon;

      Entry(String id, String label, ItemStack icon) {
         this.id = id;
         this.label = label;
         this.icon = icon;
      }
   }

   static final class Row {
      final Setting setting;
      float y;
      float h;
      float hover;
      float on;
      float open;
      int depth;
      List<String> lines;
      String wrappedText;
      float wrappedWidth;

      Row(Setting setting) {
         this.setting = setting;
         this.on = setting instanceof ButtonSetting b && b.isToggled() ? 1 : 0;
         this.open = setting instanceof GroupSetting g && g.isOpened() ? 1 : 0;
      }
   }
}
