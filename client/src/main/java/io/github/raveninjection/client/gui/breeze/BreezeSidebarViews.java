package io.github.raveninjection.client.gui.breeze;

import io.github.raveninjection.client.gui.breeze.BreezeLayout.Face;
import io.github.raveninjection.client.gui.breeze.BreezeLayout.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.function.IntConsumer;
import keystrokesmod.Raven;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.module.impl.client.Settings;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.TextSetting;
import keystrokesmod.script.Script;
import keystrokesmod.utility.CommandHandler;
import keystrokesmod.utility.PlayerRelationsManager;
import keystrokesmod.utility.PlayerRelationsManager.PlayerEntry;
import keystrokesmod.utility.PlayerRelationsManager.RelationType;
import keystrokesmod.utility.profile.Profile;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.util.Session;

final class BreezeSidebarViews {
   private static final float ROW_H = 34.0F;
   private static final float ROW_PITCH = 38.0F;
   private static final float ENTRY_PITCH = 24.0F;
   private final BreezeLayout ui;
   private final BreezeSettingsView embedded;
   private final Field input = new Field(256);
   private final String[] drafts = new String[7];
   private final List<BreezeSidebarViews.Hit> hits = new ArrayList<>();
   private final Map<String, float[]> motion = new HashMap<>();
   private final List<String> history = new ArrayList<>();
   private final List<String> chatLines = new ArrayList<>();
   private int view;
   private int historyIndex = -1;
   private int settingsTab;
   private int relation;
   private int chatSource = -1;
   private int frame;
   private float chatWidth = -1.0F;
   private float x;
   private float y;
   private float w;
   private float h;
   private float scroll;
   private float target;
   private float content;
   private float viewport;
   private boolean shapes;

   BreezeSidebarViews(BreezeLayout ui) {
      this.ui = ui;
      this.embedded = new BreezeSettingsView(ui, true);
   }

   void open() {
      this.input.focused = false;
      this.hits.clear();
      if (this.view == 6) {
         this.embedded.open(this.settingsModule());
      }
   }

   void show(int next) {
      this.drafts[this.view] = this.input.text;
      this.commit();
      this.view = next;
      this.input.set(this.drafts[next]);
      this.input.focused = false;
      this.historyIndex = -1;
      this.scroll = this.target = 0.0F;
      this.hits.clear();
      if (next == 6) {
         this.embedded.open(this.settingsModule());
      }

      if (next == 3) {
         this.input.focus();
         this.ui.search.focused = false;
      }
   }

   void update() {
   }

   void reload() {
      if (this.view == 6) {
         this.embedded.open(this.settingsModule());
      }
   }

   void resetScroll() {
      this.scroll = this.target = 0.0F;
      this.embedded.resetScroll();
   }

   void markDirty(Module module) {
      this.embedded.markDirty(module);
   }

   void searchChanged(String query) {
      this.scroll = this.target = 0.0F;
   }

   boolean capturing() {
      return this.embedded.capturing();
   }

   void releasePointer() {
      this.embedded.releasePointer();
   }

   void commit() {
      this.embedded.commit();
   }

   void unfocus() {
      this.input.focused = false;
      this.embedded.unfocus();
   }

   void release(int button) {
      this.embedded.release(button);
   }

   private Module settingsModule() {
      for (Module module : ModuleManager.modules) {
         if (this.settingsTab == 0 ? module instanceof Gui : module instanceof Settings) {
            return module;
         }
      }

      return null;
   }

   private static Module manager(Module.category category) {
      for (Module module : ModuleManager.modules) {
         if (module.moduleCategory() == category) {
            String name = module.getClass().getSimpleName();
            if (name.equals("Manager")) {
               return module;
            }
         }
      }

      return null;
   }

   private float anim(String key, boolean on) {
      float[] value = this.motion.get(key);
      if (value == null) {
         value = new float[]{0.0F, this.frame - 1};
         this.motion.put(key, value);
      }

      if (value[1] != this.frame) {
         value[0] = this.ui.approach(value[0], on ? 1.0F : 0.0F);
         value[1] = this.frame;
      }

      return value[0];
   }

   private void hit(float hx, float hy, float hw, float hh, IntConsumer action) {
      if (!this.shapes) {
         this.hits.add(new BreezeSidebarViews.Hit(hx, hy, hw, hh, action));
      }
   }

   private boolean matches(String name) {
      String query = BreezeLayout.searchKey(this.ui.query());
      return query.isEmpty() || BreezeLayout.searchKey(name).contains(query);
   }

   void draw(int view, float x, float y, float w, float h) {
      this.x = x;
      this.y = y;
      this.w = w;
      this.h = h;
      this.frame++;
      if (view != this.view) {
         this.show(view);
      }

      if (view == 6) {
         this.drawSettings();
      } else {
         this.hits.clear();

         for (int pass = 0; pass < 2; pass++) {
            this.shapes = pass == 0;
            if (this.shapes) {
               this.ui.pen.begin();
            }

            try {
               switch (view) {
                  case 1:
                     this.drawScripting();
                     break;
                  case 2:
                     this.drawCloud();
                     break;
                  case 3:
                     this.drawChat();
                     break;
                  case 4:
                     this.drawSocial();
                     break;
                  case 5:
                     this.drawAlts();
               }
            } finally {
               if (this.shapes) {
                  this.ui.pen.end();
               }
            }
         }

         this.shapes = false;
      }
   }

   private void button(String key, String label, float bx, float by, float bw, float bh, boolean primary, IntConsumer action) {
      boolean over = this.ui.hover(bx, by, bw, bh);
      float amount = this.anim(key, over);
      if (this.shapes) {
         int fill = primary ? BreezePalette.mix(-12303938, -11646005, amount) : BreezePalette.mix(-14080211, -13619658, amount);
         this.ui.pen.round(bx, by, bw, bh, 4.0F, fill);
      } else {
         this.ui.textCenter(this.ui.face(1, false), label, bx + bw * 0.5F, by + bh * 0.5F, primary ? -2563852 : BreezePalette.mix(-5989450, -2563852, amount));
         this.hit(bx, by, bw, bh, action);
      }
   }

   private float chipWidth(String label) {
      return this.ui.face(1, false).width(label) + 16;
   }

   private void field(float fx, float fy, float fw, float fh, String placeholder) {
      boolean focused = this.input.focused;
      if (this.shapes) {
         this.ui.pen.round(fx, fy, fw, fh, 4.5F, -15001316);
         this.ui.pen.roundStroke(fx, fy, fw, fh, 4.5F, 1.0F, focused ? -13356710 : -14803936);
      } else {
         Face face = this.ui.face(2, false);
         this.input.draw(this.ui, face, fx + 8.0F, fy + fh * 0.5F, fw - 16.0F, -2563852, placeholder, -8752756);
         this.hit(fx, fy, fw, fh, button -> {
            this.ui.search.focused = false;
            if (button == 1) {
               this.input.set("");
            }

            this.input.click(face, this.ui.mouseX - (fx + 8.0F));
         });
      }
   }

   private void toolbar(Module manager, String placeholder) {
      TextSetting text = null;
      List<ButtonSetting> actions = new ArrayList<>();
      if (manager != null) {
         for (Setting setting : manager.getSettings()) {
            if (setting instanceof TextSetting t && text == null) {
               text = t;
            } else if (setting instanceof ButtonSetting b && b.isMethodButton) {
               actions.add(b);
            }
         }
      }

      float primaryW = 0.0F;
      ButtonSetting first = actions.isEmpty() ? null : actions.get(0);
      if (first != null && text != null) {
         primaryW = Math.max(70.0F, this.chipWidth(first.getName()));
      }

      TextSetting submit = text;
      this.field(this.x, this.y, this.w - (primaryW > 0.0F ? primaryW + 6.0F : 0.0F), 22.0F, placeholder);
      if (primaryW > 0.0F) {
         this.button("primary", first.getName(), this.x + this.w - primaryW, this.y, primaryW, 22.0F, true, button -> this.submitTo(submit));
      }

      float cx = this.x;

      for (int i = submit != null ? 1 : 0; i < actions.size(); i++) {
         ButtonSetting action = actions.get(i);
         float cw = this.chipWidth(action.getName());
         if (cx + cw > this.x + this.w - 70.0F) {
            break;
         }

         this.button("action:" + action.getName(), action.getName(), cx, this.y + 28.0F, cw, 18.0F, false, button -> {
            if (button == 0) {
               action.runMethod();
               manager.guiButtonToggled(action);
               this.ui.changed(manager);
            }
         });
         cx += cw + 5.0F;
      }

      if (manager != null) {
         float ow = this.chipWidth("Options");
         this.button("options", "Options", this.x + this.w - ow, this.y + 28.0F, ow, 18.0F, false, button -> this.ui.openSettings(manager));
      }
   }

   private void submitTo(TextSetting text) {
      if (text != null) {
         String value = this.input.text.trim();
         if (value.isEmpty()) {
            this.ui.toast("Type a name first");
            this.input.focus();
         } else {
            text.setText(value);
            text.submit();
            this.input.set("");
            this.ui.changed(null);
         }
      }
   }

   private void beginList(float top) {
      this.viewport = this.y + this.h - top;
      if (this.shapes) {
         this.target = Math.max(0.0F, Math.min(Math.max(0.0F, this.content - this.viewport), this.target));
         this.scroll = BreezeLayout.animated() ? this.ui.approach(this.scroll, this.target) : this.target;
         this.scroll = Math.max(0.0F, Math.min(Math.max(0.0F, this.content - this.viewport), this.scroll));
      }

      if (this.shapes) {
         this.ui.pen.end();
      }

      this.ui.clip(125.0F, top - 2.0F, 415.0F, this.viewport + 2.0F);
      if (this.shapes) {
         this.ui.pen.begin();
      }
   }

   private void endList(float top, float height) {
      if (this.shapes) {
         this.ui.pen.end();
      }

      this.ui.unclip();
      if (this.shapes) {
         this.ui.pen.begin();
      }

      this.content = height;
      float maximum = Math.max(0.0F, this.content - this.viewport);
      if (this.shapes && maximum > 0.0F) {
         float thumb = Math.max(18.0F, this.viewport * this.viewport / this.content);
         this.ui.pen.round(536.8F, top + (this.viewport - thumb) * (this.scroll / maximum), 2.0F, thumb, 1.0F, -2142615722);
      }
   }

   private boolean visible(float top, float rowY, float rowH) {
      return rowY + rowH >= top - 2.0F && rowY <= this.y + this.h;
   }

   private boolean listHover(float top, float hx, float hy, float hw, float hh) {
      return this.ui.mouseY >= top && this.ui.mouseY < this.y + this.h && this.ui.hover(hx, hy, hw, hh);
   }

   private void listHit(float top, float hx, float hy, float hw, float hh, IntConsumer action) {
      float clippedTop = Math.max(top, hy);
      float clippedBottom = Math.min(this.y + this.h, hy + hh);
      if (clippedBottom > clippedTop) {
         this.hit(hx, clippedTop, hw, clippedBottom - clippedTop, action);
      }
   }

   private void card(String key, float top, float ry, String title, String subtitle, int status, Module settings, IntConsumer body) {
      boolean over = this.listHover(top, this.x, ry, this.w, 34.0F);
      float amount = this.anim(key, over);
      float dotsX = this.x + this.w - 14.0F;
      boolean dotsOver = over && this.ui.mouseX >= dotsX - 8.0F;
      if (this.shapes) {
         this.ui.pen.round(this.x, ry, this.w, 34.0F, 6.0F, BreezePalette.mix(-15066849, -14737883, amount));
         this.ui.pen.circle(this.x + 13.0F, ry + 17.0F, 3.0F, status);
         if (settings != null) {
            this.ui.pen.dots(dotsX, ry + 17.0F, 2.4F, 6.4F, dotsOver ? -2563852 : -7436640);
         }
      } else {
         Face bold = this.ui.face(3, true);
         Face small = this.ui.face(1, false);
         this.ui.text(bold, this.ui.trim(bold, title, this.w - 140.0F), this.x + 25.0F, ry + 6.5F, -1905926);
         this.ui.text(small, this.ui.trim(small, subtitle, this.w - 140.0F), this.x + 25.0F, ry + 20.5F, -7436640);
         this.listHit(top, this.x, ry, this.w, 34.0F, button -> {
            if (settings == null || button != 1 && !(this.ui.mouseX >= dotsX - 8.0F)) {
               body.accept(button);
            } else {
               this.ui.openSettings(settings);
            }
         });
      }
   }

   private void toggle(String key, float sx, float sy, boolean on) {
      float amount = this.anim(key, on);
      if (this.shapes) {
         this.ui.pen.round(sx, sy, 24.0F, 13.0F, 6.5F, BreezePalette.mix(-13948623, -12303938, amount));
         this.ui.pen.circle(sx + 6.5F + 11.0F * amount, sy + 6.5F, 4.6F, BreezePalette.mix(-6515538, -788737, amount));
      }
   }

   private void empty(float top, String message) {
      if (!this.shapes) {
         this.ui.textCenter(this.ui.face(2, false), message, this.x + this.w * 0.5F, top + 26.0F, -7436640);
      }
   }

   private void drawScripting() {
      Module manager = manager(Module.category.scripts);
      this.toolbar(manager, "New script name...");
      float top = this.y + 54.0F;
      this.beginList(top);
      float cursor = 0.0F;

      try {
         if (Raven.scriptManager != null) {
            for (Entry<Script, Module> entry : new ArrayList<>(Raven.scriptManager.scripts.entrySet())) {
               Script script = entry.getKey();
               Module module = entry.getValue();
               if (module != null && this.matches(module.getName())) {
                  float ry = top + cursor - this.scroll;
                  cursor += 38.0F;
                  if (this.visible(top, ry, 34.0F)) {
                     String subtitle = script.error
                        ? "Failed to compile"
                        : String.format(
                           Locale.ROOT,
                           "Loaded in %.1f ms%s",
                           (script.compilationNanos + script.loadingNanos) / 1000000.0,
                           script.compilationCacheHit ? " (cached)" : ""
                        );
                     int status = script.error ? -1747350 : (module.isEnabled() ? -10759782 : -10528655);
                     this.card(
                        "script:" + module.getName(),
                        top,
                        ry,
                        module.getName(),
                        subtitle,
                        status,
                        module,
                        button -> {
                           if (button == 0) {
                              if (!script.error) {
                                 module.toggle();
                                 this.ui.changed(module);
                              } else {
                                 this.ui
                                    .toast(script.compileError != null && !script.compileError.isEmpty() ? firstLine(script.compileError) : "Script has errors");
                              }
                           }
                        }
                     );
                     this.toggle("script-toggle:" + module.getName(), this.x + this.w - 56.0F, ry + 17.0F - 6.5F, module.isEnabled());
                  }
               }
            }
         }

         if (cursor == 0.0F) {
            this.empty(
               top,
               Raven.scriptManager != null && !Raven.scriptManager.scripts.isEmpty()
                  ? "No scripts match your search."
                  : "No scripts loaded. Create one or open the folder."
            );
         }
      } finally {
         this.endList(top, Math.max(0.0F, cursor - 4.0F));
      }
   }

   private static String firstLine(String text) {
      int index = text.indexOf(10);
      String line = index < 0 ? text : text.substring(0, index);
      return line.length() > 80 ? line.substring(0, 80) + "..." : line;
   }

   private void drawCloud() {
      Module manager = manager(Module.category.profiles);
      this.toolbar(manager, "New profile name...");
      float top = this.y + 54.0F;
      this.beginList(top);
      float cursor = 0.0F;

      try {
         if (Raven.profileManager != null) {
            for (Profile profile : new ArrayList<>(Raven.profileManager.profiles)) {
               if (this.matches(profile.getName())) {
                  float ry = top + cursor - this.scroll;
                  cursor += 38.0F;
                  if (this.visible(top, ry, 34.0F)) {
                     Module module = profile.getModule();
                     boolean active = Raven.currentProfile == profile;
                     boolean isDefault = Raven.profileManager.isDefaultProfile(profile);
                     String subtitle = (active ? (module != null && !profile.getModule().saved ? "Active, unsaved changes" : "Active") : "Click to load")
                        + (isDefault ? " · Default" : "")
                        + (profile.getBind() != 0 ? " · " + BreezeLayout.keyName(profile.getBind()) : "");
                     int status = active ? -10759782 : (isDefault ? -12303938 : -10528655);
                     this.card("profile:" + profile.getName(), top, ry, profile.getName(), subtitle, status, module, button -> {
                        if (button == 0 && module != null) {
                           module.toggle();
                           this.ui.screen.refreshAfterProfileLoad();
                           this.ui.toast("Loaded " + profile.getName());
                        }
                     });
                     float saveW = this.chipWidth("Save");
                     this.button("save:" + profile.getName(), "Save", this.x + this.w - 30.0F - saveW, ry + 8.0F, saveW, 18.0F, false, button -> {
                        if (button == 0) {
                           Raven.profileManager.saveProfile(profile);
                           if (profile.getModule() != null) {
                              profile.getModule().saved = true;
                           }

                           this.ui.toast("Saved " + profile.getName());
                        }
                     });
                  }
               }
            }
         }

         if (cursor == 0.0F) {
            this.empty(
               top,
               Raven.profileManager != null && !Raven.profileManager.profiles.isEmpty()
                  ? "No profiles match your search."
                  : "No profiles yet. Type a name and create one."
            );
         }
      } finally {
         this.endList(top, Math.max(0.0F, cursor - 4.0F));
      }
   }

   private void drawChat() {
      Face small = this.ui.face(1, false);
      float panelH = this.h - 30.0F;
      float top = this.y + 8.0F;
      if (this.shapes) {
         this.ui.pen.round(this.x, this.y, this.w, panelH, 6.0F, -15066849);
      }

      List<String> source = CommandHandler.responseLines;
      if (source.size() != this.chatSource || this.chatWidth != this.w - 24.0F) {
         this.chatSource = source.size();
         this.chatWidth = this.w - 24.0F;
         this.chatLines.clear();

         for (String line : new ArrayList<>(source)) {
            this.chatLines.addAll(this.ui.wrap(small, line, this.chatWidth));
         }
      }

      float lineH = 12.0F;
      float total = this.chatLines.size() * lineH;
      float inner = panelH - 16.0F;
      this.viewport = inner;
      this.content = total;
      float maximum = Math.max(0.0F, total - inner);
      if (this.shapes) {
         this.target = Math.max(0.0F, Math.min(maximum, this.target));
         this.scroll = BreezeLayout.animated() ? this.ui.approach(this.scroll, this.target) : this.target;
         this.scroll = Math.max(0.0F, Math.min(maximum, this.scroll));
      }

      if (!this.shapes) {
         this.ui.clip(this.x + 1.0F, top, this.w - 2.0F, inner);

         try {
            float base = top + Math.max(0.0F, inner - total) - (maximum - this.scroll);

            for (int i = 0; i < this.chatLines.size(); i++) {
               float ly = base + i * lineH;
               if (!(ly + lineH < top) && !(ly > top + inner)) {
                  this.ui.text(small, this.chatLines.get(i), this.x + 12.0F, ly + 1.5F, -2563852);
               }
            }
         } finally {
            this.ui.unclip();
         }

         if (this.chatLines.isEmpty()) {
            this.ui.textCenter(this.ui.face(2, false), "Type \"help\" to list every command.", this.x + this.w * 0.5F, this.y + panelH * 0.5F, -7436640);
         }
      } else if (maximum > 0.0F) {
         float thumb = Math.max(18.0F, inner * inner / total);
         this.ui.pen.round(this.x + this.w - 5.0F, top + (inner - thumb) * (1.0F - this.scroll / maximum), 2.0F, thumb, 1.0F, -2142615722);
      }

      float fy = this.y + this.h - 24.0F;
      this.field(this.x, fy, this.w - 34.0F, 24.0F, "Enter a command...");
      boolean over = this.ui.hover(this.x + this.w - 28.0F, fy, 28.0F, 24.0F);
      float amount = this.anim("send", over);
      if (this.shapes) {
         this.ui.pen.round(this.x + this.w - 28.0F, fy, 28.0F, 24.0F, 4.5F, BreezePalette.mix(-12303938, -11646005, amount));
         this.ui.pen.send(this.x + this.w - 20.0F, fy + 6.0F, 12.0F, -2563852);
      } else {
         this.hit(this.x + this.w - 28.0F, fy, 28.0F, 24.0F, button -> this.sendCommand());
      }
   }

   private void sendCommand() {
      String command = this.input.text.trim();
      if (!command.isEmpty()) {
         if (this.history.isEmpty() || !this.history.get(this.history.size() - 1).equals(command)) {
            this.history.add(command);
         }

         if (this.history.size() > 50) {
            this.history.remove(0);
         }

         this.historyIndex = -1;
         this.input.set("");
         this.input.focus();

         try {
            CommandHandler.runCommand(command);
         } catch (RuntimeException failure) {
            CommandHandler.print("&cCommand failed: " + failure.getMessage(), 1);
         }

         this.target = this.scroll = 0.0F;
      }
   }

   private void drawSocial() {
      PlayerRelationsManager relations = Raven.playerRelationsManager;
      float segment = 50.0F;
      float addW = 44.0F;
      float fieldW = this.w - segment * 2.0F - addW - 12.0F;
      this.field(this.x, this.y, fieldW, 22.0F, "Player name...");
      String[] kinds = new String[]{"Friend", "Enemy"};

      for (int i = 0; i < 2; i++) {
         int index = i;
         float sx = this.x + fieldW + 6.0F + i * segment;
         boolean selected = this.relation == i;
         float amount = this.anim("relation:" + i, this.ui.hover(sx, this.y, segment, 22.0F));
         if (this.shapes) {
            this.ui
               .pen
               .round(
                  sx,
                  this.y,
                  segment,
                  22.0F,
                  i == 0 ? 4.0F : 0.0F,
                  i == 1 ? 4.0F : 0.0F,
                  i == 1 ? 4.0F : 0.0F,
                  i == 0 ? 4.0F : 0.0F,
                  selected ? -12303938 : BreezePalette.mix(-14080211, -13619658, amount)
               );
         } else {
            this.ui.textCenter(this.ui.face(1, false), kinds[i], sx + segment * 0.5F, this.y + 11.0F, selected ? -2563852 : -5989450);
            this.hit(sx, this.y, segment, 22.0F, button -> this.relation = index);
         }
      }

      this.button(
         "social-add",
         "Add",
         this.x + this.w - addW,
         this.y,
         addW,
         22.0F,
         true,
         button -> this.addRelation(this.input.text.trim(), this.relation == 0 ? RelationType.FRIEND : RelationType.ENEMY)
      );
      if (relations == null) {
         this.empty(this.y + 54.0F, "Relationships are not available yet.");
      } else {
         float cx = this.x;
         cx = this.switchChip("Relationships active", cx, relations.isActive(), () -> relations.setActive(!relations.isActive()));
         this.switchChip(
            "Middle click friends", cx + 5.0F, relations.isMiddleClickFriends(), () -> relations.setMiddleClickFriends(!relations.isMiddleClickFriends())
         );
         float top = this.y + 54.0F;
         this.beginList(top);
         float cursor = 0.0F;

         try {
            cursor = this.relationSection(top, cursor, "Friends", RelationType.FRIEND, relations);
            cursor = this.relationSection(top, cursor, "Enemies", RelationType.ENEMY, relations);
            cursor = this.onlineSection(top, cursor, relations);
         } finally {
            this.endList(top, cursor);
         }
      }
   }

   private float switchChip(String label, float cx, boolean on, Runnable action) {
      float cw = this.chipWidth(label) + 18.0F;
      float amount = this.anim("chip:" + label, this.ui.hover(cx, this.y + 28.0F, cw, 18.0F));
      if (this.shapes) {
         this.ui.pen.round(cx, this.y + 28.0F, cw, 18.0F, 4.0F, BreezePalette.mix(-14080211, -13619658, amount));
         this.ui.pen.circle(cx + 10.0F, this.y + 37.0F, 3.2F, on ? -10759782 : -10528655);
      } else {
         this.ui.textMid(this.ui.face(1, false), label, cx + 18.0F, this.y + 37.0F, on ? -2563852 : -5989450);
         this.hit(cx, this.y + 28.0F, cw, 18.0F, button -> {
            if (button == 0) {
               action.run();
            }
         });
      }

      return cx + cw;
   }

   private void addRelation(String name, RelationType type) {
      PlayerRelationsManager relations = Raven.playerRelationsManager;
      if (relations != null && !name.isEmpty()) {
         if (relations.addRelation(type, name)) {
            this.ui.toast("Added " + name + (type == RelationType.FRIEND ? " as a friend" : " as an enemy"));
            if (name.equalsIgnoreCase(this.input.text.trim())) {
               this.input.set("");
            }
         } else {
            this.ui.toast("Could not add " + name);
         }
      }
   }

   private float header(float top, float cursor, String label) {
      float ry = top + cursor - this.scroll;
      if (!this.shapes && this.visible(top, ry, 18.0F)) {
         this.ui.textMid(this.ui.face(1, true), label, this.x + 2.0F, ry + 9.0F, -7436640);
      }

      return cursor + 20.0F;
   }

   private float relationSection(float top, float cursor, String title, RelationType type, PlayerRelationsManager relations) {
      List<PlayerEntry> entries = relations.getEntries(type);
      cursor = this.header(top, cursor, title + " · " + entries.size());
      int shown = 0;

      for (PlayerEntry entry : entries) {
         if (this.matches(entry.getDisplayName())) {
            shown++;
            float ry = top + cursor - this.scroll;
            cursor += 24.0F;
            if (this.visible(top, ry, 22.0F)) {
               String key = type.name() + ":" + entry.getKey();
               boolean over = this.listHover(top, this.x, ry, this.w, 22.0F);
               float amount = this.anim(key, over);
               boolean removeOver = over && this.ui.mouseX >= this.x + this.w - 24.0F;
               if (this.shapes) {
                  this.ui.pen.round(this.x, ry, this.w, 22.0F, 5.0F, BreezePalette.mix(-15066849, -14737883, amount));
                  this.ui.pen.close(this.x + this.w - 12.0F, ry + 11.0F, 5.4F, 1.15F, removeOver ? -1747350 : -10528655);
               } else {
                  this.ui.avatar(entry.getDisplayName(), this.playerInfo(entry.getDisplayName()), this.x + 6.0F, ry + 3.0F, 16.0F);
                  this.ui.textMid(this.ui.face(2, false), entry.getDisplayName(), this.x + 30.0F, ry + 11.0F, -2563852);
                  this.listHit(top, this.x + this.w - 24.0F, ry, 24.0F, 22.0F, button -> {
                     if (relations.removeRelation(type, entry.getKey())) {
                        this.ui.toast("Removed " + entry.getDisplayName());
                     }
                  });
               }
            }
         }
      }

      if (shown == 0) {
         float ry = top + cursor - this.scroll;
         if (!this.shapes && this.visible(top, ry, 16.0F)) {
            this.ui.textMid(this.ui.face(1, false), entries.isEmpty() ? "Nobody added yet." : "No matches.", this.x + 6.0F, ry + 7.0F, -10528655);
         }

         cursor += 18.0F;
      }

      return cursor + 6.0F;
   }

   private float onlineSection(float top, float cursor, PlayerRelationsManager relations) {
      if (this.ui.mc.getNetHandler() == null) {
         return cursor;
      }

      List<NetworkPlayerInfo> players = new ArrayList<>(this.ui.mc.getNetHandler().getPlayerInfoMap());
      String self = this.ui.mc.getSession() == null ? "" : this.ui.mc.getSession().getUsername();
      List<String> names = new ArrayList<>();

      for (NetworkPlayerInfo info : players) {
         if (info != null && info.getGameProfile() != null) {
            String name = info.getGameProfile().getName();
            if (name != null
               && !name.isEmpty()
               && !name.equalsIgnoreCase(self)
               && name.matches("[A-Za-z0-9_]{1,16}")
               && !relations.isFriend(name)
               && !relations.isEnemy(name)
               && this.matches(name)) {
               names.add(name);
            }
         }
      }

      if (names.isEmpty()) {
         return cursor;
      }

      names.sort(String.CASE_INSENSITIVE_ORDER);
      cursor = this.header(top, cursor, "Online · " + names.size());

      for (String name : names) {
         float ry = top + cursor - this.scroll;
         cursor += 24.0F;
         if (this.visible(top, ry, 22.0F)) {
            boolean over = this.listHover(top, this.x, ry, this.w, 22.0F);
            float amount = this.anim("online:" + name, over);
            if (this.shapes) {
               this.ui.pen.round(this.x, ry, this.w, 22.0F, 5.0F, BreezePalette.mix(-15066849, -14737883, amount));
            } else {
               this.ui.avatar(name, this.playerInfo(name), this.x + 6.0F, ry + 3.0F, 16.0F);
               this.ui.textMid(this.ui.face(2, false), name, this.x + 30.0F, ry + 11.0F, -2563852);
            }

            float fw = this.chipWidth("Friend");
            float ew = this.chipWidth("Enemy");
            if (over) {
               this.onlineButton(
                  "friend:" + name, "Friend", this.x + this.w - fw - ew - 9.0F, ry + 3.0F, fw, top, over, button -> this.addRelation(name, RelationType.FRIEND)
               );
               this.onlineButton(
                  "enemy:" + name, "Enemy", this.x + this.w - ew - 4.0F, ry + 3.0F, ew, top, over, button -> this.addRelation(name, RelationType.ENEMY)
               );
            }
         }
      }

      return cursor;
   }

   private void onlineButton(String key, String label, float bx, float by, float bw, float top, boolean rowOver, IntConsumer action) {
      if (rowOver) {
         boolean over = this.listHover(top, bx, by, bw, 16.0F);
         float amount = this.anim(key, over);
         if (this.shapes) {
            this.ui.pen.round(bx, by, bw, 16.0F, 4.0F, BreezePalette.mix(-14080211, -12303938, amount));
         } else {
            this.ui.textCenter(this.ui.face(1, false), label, bx + bw * 0.5F, by + 8.0F, -2563852);
            this.listHit(top, bx, by, bw, 16.0F, action);
         }
      }
   }

   private NetworkPlayerInfo playerInfo(String name) {
      return this.ui.mc.getNetHandler() == null ? null : this.ui.mc.getNetHandler().getPlayerInfo(name);
   }

   private void drawAlts() {
      Session session = this.ui.mc.getSession();
      String name = session == null ? "Player" : session.getUsername();
      String uuid = session != null && session.getPlayerID() != null ? session.getPlayerID() : "Unknown";
      String type = session != null && session.getSessionType() != null
         ? session.getSessionType().name().charAt(0) + session.getSessionType().name().substring(1).toLowerCase(Locale.ROOT)
         : "Unknown";
      float cardH = 74.0F;
      if (this.shapes) {
         this.ui.pen.round(this.x, this.y, this.w, cardH, 7.0F, -14540503);
      } else {
         this.ui.avatar(name, this.ui.localInfo(), this.x + 14.0F, this.y + 15.0F, 44.0F);
         Face title = this.ui.face(4, true);
         Face small = this.ui.face(1, false);
         this.ui.text(title, name, this.x + 70.0F, this.y + 16.0F, -1905926);
         this.ui.text(small, this.ui.trim(small, "UUID " + uuid, this.w - 84.0F), this.x + 70.0F, this.y + 33.0F, -7436640);
         this.ui.text(small, type + " account", this.x + 70.0F, this.y + 46.0F, -7436640);
      }

      float bx = this.x + this.w - 10.0F;
      float uw = this.chipWidth("Copy UUID");
      float nw = this.chipWidth("Copy name");
      this.button("copy-uuid", "Copy UUID", bx - uw, this.y + 10.0F, uw, 18.0F, false, button -> {
         GuiScreen.setClipboardString(uuid);
         this.ui.toast("Copied UUID");
      });
      this.button("copy-name", "Copy name", bx - uw - 5.0F - nw, this.y + 10.0F, nw, 18.0F, false, button -> {
         GuiScreen.setClipboardString(name);
         this.ui.toast("Copied " + name);
      });
      float sy = this.y + cardH + 8.0F;
      ServerData server = this.ui.mc.getCurrentServerData();
      NetworkPlayerInfo info = this.ui.localInfo();
      String address = this.ui.mc.isSingleplayer() ? "Singleplayer" : (server == null ? "Not connected" : server.serverIP);
      String ping = info == null ? "-" : info.getResponseTime() + " ms";
      String[][] rows = new String[][]{
         {"Server", address},
         {"Latency", ping},
         {"Client", "RavenInjection 1.2.15+build.17.rev.10"},
         {"Accounts", "Switch accounts from your launcher, then reopen this tab."}
      };

      for (int i = 0; i < rows.length; i++) {
         float ry = sy + i * 28;
         if (this.shapes) {
            this.ui.pen.round(this.x, ry, this.w, 24.0F, 5.0F, -15066849);
         } else {
            Face face = this.ui.face(2, false);
            this.ui.textMid(face, rows[i][0], this.x + 12.0F, ry + 12.0F, -7436640);
            this.ui.textRight(face, this.ui.trim(face, rows[i][1], this.w - 110.0F), this.x + this.w - 12.0F, ry + 12.0F, -2563852);
         }
      }
   }

   private void drawSettings() {
      this.hits.clear();
      String[] tabs = new String[]{"Interface", "Client"};
      Face face = this.ui.face(2, false);
      float tx = this.x;
      float[] widths = new float[tabs.length];
      float[] xs = new float[tabs.length];

      for (int i = 0; i < tabs.length; i++) {
         widths[i] = face.width(tabs[i]) + 14;
         xs[i] = tx;
         tx += widths[i] + 5.0F;
      }

      this.ui.pen.begin();

      for (int i = 0; i < tabs.length; i++) {
         float amount = this.anim("settings-tab:" + i, this.ui.hover(xs[i], this.y, widths[i], 18.0F));
         if (i == this.settingsTab) {
            this.ui.pen.round(xs[i], this.y, widths[i], 18.0F, 3.0F, -12303938);
         } else {
            this.ui.pen.round(xs[i], this.y, widths[i], 18.0F, 3.0F, BreezePalette.mix(-15001058, -14540761, amount));
            this.ui.pen.roundStroke(xs[i], this.y, widths[i], 18.0F, 3.0F, this.ui.pen.pixel(), -14869729);
         }
      }

      this.ui.pen.end();

      for (int i = 0; i < tabs.length; i++) {
         int index = i;
         float amount = this.anim("settings-tab:" + i, this.ui.hover(xs[i], this.y, widths[i], 18.0F));
         this.ui.textMid(face, tabs[i], xs[i] + 7.0F, this.y + 9.0F, i == this.settingsTab ? -4274704 : BreezePalette.mix(-8950136, -5989450, amount));
         this.hits.add(new BreezeSidebarViews.Hit(xs[i], this.y, widths[i], 18.0F, button -> {
            if (this.settingsTab != index) {
               this.embedded.commit();
               this.settingsTab = index;
               this.embedded.open(this.settingsModule());
            }
         }));
      }

      Module module = this.settingsModule();
      if (this.embedded.module != module) {
         this.embedded.open(module);
      }

      this.embedded.draw(this.x, this.y + 24.0F, this.w, this.h - 24.0F);
   }

   boolean click(int view, float mx, float my, int button) {
      if (view != 6) {
         boolean wasFocused = this.input.focused;
         this.input.focused = false;

         for (int i = this.hits.size() - 1; i >= 0; i--) {
            BreezeSidebarViews.Hit hit = this.hits.get(i);
            if (BreezeLayout.inside(mx, my, hit.x, hit.y, hit.w, hit.h)) {
               if (wasFocused && view == 3) {
                  this.input.focused = true;
               }

               hit.action.accept(button);
               return true;
            }
         }

         if (view == 3 && BreezeLayout.inside(mx, my, this.x, this.y, this.w, this.h)) {
            this.input.focus();
         }

         return false;
      } else {
         if (!this.embedded.capturing()) {
            for (BreezeSidebarViews.Hit hit : this.hits) {
               if (BreezeLayout.inside(mx, my, hit.x, hit.y, hit.w, hit.h)) {
                  hit.action.accept(button);
                  return true;
               }
            }
         }

         return this.embedded.click(mx, my, button);
      }
   }

   boolean scroll(int view, float mx, float my, int wheel) {
      if (view == 6) {
         return this.embedded.scroll(mx, my, wheel);
      }

      if (!BreezeLayout.inside(mx, my, 124.0F, this.y, 416.0F, this.h)) {
         return false;
      }

      float step = wheel / 120.0F * BreezeLayout.scrollStep();
      float maximum = Math.max(0.0F, this.content - this.viewport);
      this.target = Math.max(0.0F, Math.min(maximum, view == 3 ? this.target + step : this.target - step));
      return true;
   }

   boolean key(int view, char character, int key) {
      if (view == 6) {
         return this.embedded.key(character, key);
      }

      if (!this.input.focused) {
         if (view == 3 && key != 1 && character >= ' ' && !this.ui.search.focused) {
            this.input.focus();
            this.input.key(character, key);
            return true;
         } else {
            return false;
         }
      } else {
         if (key == 1) {
            this.input.focused = false;
            return true;
         }

         if (key != 28 && key != 156) {
            if (view == 3 && (key == 200 || key == 208) && !this.history.isEmpty()) {
               if (key == 200) {
                  this.historyIndex = this.historyIndex < 0 ? this.history.size() - 1 : Math.max(0, this.historyIndex - 1);
               } else {
                  this.historyIndex = this.historyIndex < 0 ? -1 : (this.historyIndex + 1 >= this.history.size() ? -1 : this.historyIndex + 1);
               }

               this.input.set(this.historyIndex < 0 ? "" : this.history.get(this.historyIndex));
               return true;
            } else {
               this.input.key(character, key);
               return true;
            }
         } else {
            switch (view) {
               case 1:
                  this.submitTo(managerText(Module.category.scripts));
                  break;
               case 2:
                  this.submitTo(managerText(Module.category.profiles));
                  break;
               case 3:
                  this.sendCommand();
                  break;
               case 4:
                  this.addRelation(this.input.text.trim(), this.relation == 0 ? RelationType.FRIEND : RelationType.ENEMY);
            }

            return true;
         }
      }
   }

   private static TextSetting managerText(Module.category category) {
      Module manager = manager(category);
      if (manager == null) {
         return null;
      }

      for (Setting setting : manager.getSettings()) {
         if (setting instanceof TextSetting text) {
            return text;
         }
      }

      return null;
   }

   private static final class Hit {
      final float x;
      final float y;
      final float w;
      final float h;
      final IntConsumer action;

      Hit(float x, float y, float w, float h, IntConsumer action) {
         this.x = x;
         this.y = y;
         this.w = w;
         this.h = h;
         this.action = action;
      }
   }
}
