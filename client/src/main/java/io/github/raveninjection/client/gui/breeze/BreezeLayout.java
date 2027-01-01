package io.github.raveninjection.client.gui.breeze;

import io.github.raveninjection.client.gui.ClientScreen;
import io.github.raveninjection.client.gui.UiMotion;
import io.github.raveninjection.client.render.AtlasText;
import io.github.raveninjection.client.render.RenderBackend;
import io.github.raveninjection.client.runtime.GuiKeyBinding;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import keystrokesmod.Raven;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.client.Detach;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.utility.PlayerSkinCache;
import keystrokesmod.utility.font.FontManager;
import keystrokesmod.utility.shader.BlurUtils;
import keystrokesmod.utility.shader.RoundedUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatAllowedCharacters;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

public final class BreezeLayout {
   static final float W = 540.0F;
   static final float H = 344.0F;
   static final float SIDEBAR = 124.0F;
   static final float HEADER = 39.0F;
   static final float MAIN_X = 124.0F;
   static final float MAIN_W = 416.0F;
   static final float CONTENT_X = 129.0F;
   static final float CONTENT_W = 407.0F;
   static final float LIST_TOP = 66.0F;
   static final float LIST_BOTTOM = 339.0F;
   static final float CARD_H = 39.5F;
   static final float CARD_PITCH = 44.5F;
   static final int XS = 0;
   static final int S = 1;
   static final int M = 2;
   static final int L = 3;
   static final int XL = 4;
   static final int XXL = 5;
   static final int MODULES = 0;
   static final int SCRIPTING = 1;
   static final int CLOUD = 2;
   static final int CHAT = 3;
   static final int SOCIAL = 4;
   static final int ALTS = 5;
   static final int SETTINGS = 6;
   private static final float[] SIZES = new float[]{8.5F, 9.5F, 10.5F, 11.5F, 12.5F, 14.0F};
   private static final String[] NAV = new String[]{"Modules", "Scripting", "Cloud", "Chat", "Social", "Alts", "Settings"};
   private static final String[] TABS = new String[]{"Combat", "Movement", "Misc", "Visual", "HUD", "Favorite", "All"};
   private static final int TAB_FAVORITE = 5;
   private static final int TAB_ALL = 6;
   private static final String[] HUD_MODULES = new String[]{
      "hud",
      "targethud",
      "potionhud",
      "radar",
      "indicators",
      "notifications",
      "saturation",
      "bridgeinfo",
      "overlay",
      "duelsstats",
      "breakprogress",
      "tnttimer",
      "armorhud",
      "latencyalerts"
   };
   private static final float[] UTILITY_X = new float[]{19.8F, 40.6F, 61.4F, 82.6F, 103.8F};
   private static final String[] UTILITY_TIPS = new String[]{"About", "Help", "Edit HUD layout", "Reload scripts and profiles", "Unload client"};
   private static final float SEARCH_X = 257.5F;
   private static final float SEARCH_Y = 7.0F;
   private static final float SEARCH_W = 149.0F;
   private static final float SEARCH_H = 25.0F;
   private static final long OPEN_NANOS = 240000000L;
   private static final long CLOSE_NANOS = 170000000L;
   private static final Comparator<BreezeModuleCard> ORDER = (a, b) -> a.module.getDisplayName().compareToIgnoreCase(b.module.getDisplayName());
   private static boolean blurUnavailable;
   final ClientScreen screen;
   final BreezeIcons pen = new BreezeIcons();
   final BreezeSettingsView settings;
   final BreezeSidebarViews sidebar;
   final BreezeLayout.Field search = new BreezeLayout.Field(64);
   Minecraft mc;
   float scale = 1.0F;
   float left;
   float top;
   float density = 1.0F;
   float opacity = 1.0F;
   float seconds = 0.016666668F;
   float mouseX = -1000.0F;
   float mouseY = -1000.0F;
   int screenWidth = 1;
   int screenHeight = 1;
   boolean holdScale;
   private float targetScale = -1.0F;
   private float pixelRatio = 1.0F;
   private float fontDensity;
   private final List<BreezeModuleCard> cards = new ArrayList<>();
   private final IdentityHashMap<Module, BreezeModuleCard> cardCache = new IdentityHashMap<>();
   private final BreezeLayout.Face[] faces = new BreezeLayout.Face[SIZES.length * 2];
   private final float[] navHover = new float[NAV.length];
   private final float[] tabHover = new float[TABS.length];
   private final float[] tabX = new float[TABS.length];
   private final float[] tabW = new float[TABS.length];
   private final float[] utilityHover = new float[UTILITY_X.length];
   private final int[] clips = new int[64];
   private int clipDepth;
   private int frame;
   private int view = 0;
   private int tab = 6;
   private int overlay;
   private boolean settingsOpen;
   private boolean listDirty = true;
   private float listScroll;
   private float listTarget;
   private float navPill = 50.0F;
   private float searchFocus;
   private float scrollbarAmount;
   private float overlayAmount;
   private float settingsAmount;
   private long lastFrame;
   private long lastScrollAt;
   private long toastAt;
   private String toast;
   private String regularFamily;
   private String boldFamily;
   private String lastQuery = "";
   private long fontGeneration = -1L;

   public BreezeLayout(ClientScreen screen) {
      this.screen = screen;
      this.settings = new BreezeSettingsView(this, false);
      this.sidebar = new BreezeSidebarViews(this);
   }

   public float open(Minecraft mc, int width, int height) {
      this.mc = mc;
      this.lastFrame = 0L;
      this.listDirty = true;
      this.settingsOpen = false;
      this.settingsAmount = 0.0F;
      this.overlay = 0;
      this.overlayAmount = 0.0F;
      this.toast = null;
      this.search.focus();
      this.search.cursor = this.search.text.length();
      this.settings.releasePointer();
      this.sidebar.open();
      this.targetScale = -1.0F;
      this.geometry(width, height, 1.0F);
      return this.scale;
   }

   public void update() {
      if (this.settingsOpen && this.settings.module != null) {
         this.settings.module.guiUpdate();
      }

      this.sidebar.update();
   }

   public void reload() {
      this.listDirty = true;
      BreezeDescriptions.invalidate();
      this.sidebar.reload();
   }

   public void resetPositions() {
      this.listScroll = this.listTarget = 0.0F;
      this.settings.resetScroll();
      this.sidebar.resetScroll();
   }

   public void settingsChanged(Module module) {
      this.settings.markDirty(module);
      this.sidebar.markDirty(module);
   }

   public boolean closed(long elapsed) {
      return !animated() || elapsed >= 170000000L;
   }

   public boolean capturing() {
      return this.settingsOpen && this.settings.capturing() || this.view == 6 && this.sidebar.capturing();
   }

   public void releasePointer() {
      this.settings.releasePointer();
      this.sidebar.releasePointer();
   }

   public void onClosed() {
      this.settings.commit();
      this.sidebar.commit();
      this.search.focused = false;
   }

   public boolean openSettings(Module module) {
      if (module == null) {
         return false;
      }

      this.settings.open(module);
      this.settingsOpen = true;
      this.search.focused = false;
      this.overlay = 0;
      return true;
   }

   void closeSettings() {
      this.settings.commit();
      this.settings.releasePointer();
      this.settingsOpen = false;
   }

   boolean settingsOpen() {
      return this.settingsOpen;
   }

   static boolean animated() {
      return Gui.animations == null || Gui.animations.isToggled();
   }

   private void geometry(int width, int height, float progress) {
      this.screenWidth = Math.max(1, width);
      this.screenHeight = Math.max(1, height);
      this.pixelRatio = this.mc == null ? 1.0F : Math.max(1.0F, (float)this.mc.displayWidth / this.screenWidth);
      if (!this.holdScale || this.targetScale < 0.0F) {
         float fit = Math.min(this.screenWidth * 0.866F / 540.0F, this.screenHeight * 0.901F / 344.0F);
         float limit = Math.min((this.screenWidth - 10.0F) / 540.0F, (this.screenHeight - 10.0F) / 344.0F);
         this.targetScale = Math.max(0.2F, Math.min(fit * Gui.getClickGuiScale(), limit));
      }

      this.scale = this.targetScale * (0.94F + 0.06F * progress);
      this.left = (this.screenWidth - 540.0F * this.scale) * 0.5F;
      this.top = (this.screenHeight - 344.0F * this.scale) * 0.5F;
      if (progress >= 1.0F) {
         this.left = Math.round(this.left * this.pixelRatio) / this.pixelRatio;
         this.top = Math.round(this.top * this.pixelRatio) / this.pixelRatio;
      }

      this.density = this.scale * this.pixelRatio;
      float nextFontDensity = Math.max(1.0F, Math.round(this.targetScale * this.pixelRatio * 4.0F) / 4.0F);
      if (nextFontDensity != this.fontDensity) {
         this.fontDensity = nextFontDensity;
         this.fontGeneration = -1L;
      }
   }

   private void refreshFonts() {
      this.frame++;
      String selected = Gui.getSelectedFontName();
      boolean product = "Product Sans".equals(selected);
      String regular = product ? "Product Sans" : "Inter";
      String bold = product ? "Product Sans" : "Inter SemiBold";
      long generation = FontManager.getGeneration();
      if (generation != this.fontGeneration || !regular.equals(this.regularFamily) || !bold.equals(this.boldFamily)) {
         this.fontGeneration = generation;
         this.regularFamily = regular;
         this.boldFamily = bold;
         Arrays.fill(this.faces, null);
      }
   }

   BreezeLayout.Face face(int size, boolean bold) {
      int index = size * 2 + (bold ? 1 : 0);
      BreezeLayout.Face face = this.faces[index];
      if (face == null || face.frame != this.frame) {
         AtlasText atlas = FontManager.getBreezeRenderer(bold ? this.boldFamily : this.regularFamily, SIZES[size], this.fontDensity);
         if (face == null) {
            face = this.faces[index] = new BreezeLayout.Face(atlas, SIZES[size]);
         } else {
            face.atlas = atlas;
         }

         face.frame = this.frame;
      }

      return face;
   }

   void text(BreezeLayout.Face face, String value, float x, float y, int color) {
      if (value != null && !value.isEmpty()) {
         int alpha = Math.round((color >>> 24) * this.opacity);
         if (alpha >= 6) {
            AtlasText atlas = face.atlas;
            if (atlas.beginBatch()) {
               try {
                  atlas.drawBatched(value, this.pen.snapX(x), this.pen.snapY(y), alpha << 24 | color & 16777215);
               } finally {
                  atlas.endBatch();
               }
            }
         }
      }
   }

   void textMid(BreezeLayout.Face face, String value, float x, float centerY, int color) {
      this.text(face, value, x, centerY - face.size * 0.39F, color);
   }

   void textCenter(BreezeLayout.Face face, String value, float centerX, float centerY, int color) {
      this.textMid(face, value, centerX - face.width(value) * 0.5F, centerY, color);
   }

   void textRight(BreezeLayout.Face face, String value, float right, float centerY, int color) {
      this.textMid(face, value, right - face.width(value), centerY, color);
   }

   String trim(BreezeLayout.Face face, String value, float width) {
      if (value == null) {
         return "";
      }

      if (face.width(value) <= width) {
         return value;
      }

      int low = 0;
      int high = value.length();

      while (low < high) {
         int middle = low + high + 1 >>> 1;
         if (face.width(value.substring(0, middle)) + face.width("...") <= width) {
            low = middle;
         } else {
            high = middle - 1;
         }
      }

      return value.substring(0, low).trim() + "...";
   }

   List<String> wrap(BreezeLayout.Face face, String value, float width) {
      List<String> lines = new ArrayList<>();
      if (value == null) {
         return lines;
      }

      for (String paragraph : value.split("\n", -1)) {
         StringBuilder line = new StringBuilder();

         for (String word : paragraph.split(" ")) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0 && face.width(candidate) > width) {
               lines.add(line.toString());
               line.setLength(0);
               line.append(word);
            } else {
               line.setLength(0);
               line.append(candidate);
            }

            while (face.width(line.toString()) > width && line.length() > 1) {
               int cut = line.length() - 1;

               while (cut > 1 && face.width(line.substring(0, cut)) > width) {
                  cut--;
               }

               lines.add(line.substring(0, cut));
               line.delete(0, cut);
            }
         }

         lines.add(line.toString());
      }

      return lines;
   }

   void clip(float x, float y, float w, float h) {
      int x0 = (int)Math.floor((this.left + x * this.scale) * this.pixelRatio);
      int x1 = (int)Math.ceil((this.left + (x + w) * this.scale) * this.pixelRatio);
      int y0 = (int)Math.floor(this.mc.displayHeight - (this.top + (y + h) * this.scale) * this.pixelRatio);
      int y1 = (int)Math.ceil(this.mc.displayHeight - (this.top + y * this.scale) * this.pixelRatio);
      if (this.clipDepth > 0) {
         int base = (this.clipDepth - 1) * 4;
         x0 = Math.max(x0, this.clips[base]);
         y0 = Math.max(y0, this.clips[base + 1]);
         x1 = Math.min(x1, this.clips[base + 2]);
         y1 = Math.min(y1, this.clips[base + 3]);
      }

      if (this.clipDepth < this.clips.length / 4) {
         int base = this.clipDepth * 4;
         this.clips[base] = x0;
         this.clips[base + 1] = y0;
         this.clips[base + 2] = Math.max(x0, x1);
         this.clips[base + 3] = Math.max(y0, y1);
      }

      this.clipDepth++;
      this.applyClip();
   }

   void unclip() {
      if (this.clipDepth > 0) {
         this.clipDepth--;
      }

      this.applyClip();
   }

   private void applyClip() {
      if (this.clipDepth <= 0) {
         GL11.glDisable(3089);
      } else {
         int base = (Math.min(this.clipDepth, this.clips.length / 4) - 1) * 4;
         GL11.glEnable(3089);
         GL11.glScissor(this.clips[base], this.clips[base + 1], this.clips[base + 2] - this.clips[base], this.clips[base + 3] - this.clips[base + 1]);
      }
   }

   static boolean inside(float x, float y, float left, float top, float width, float height) {
      return x >= left && y >= top && x < left + width && y < top + height;
   }

   boolean hover(float left, float top, float width, float height) {
      return this.overlay == 0 && inside(this.mouseX, this.mouseY, left, top, width, height);
   }

   float approach(float value, float target) {
      return animated() ? UiMotion.approach(value, target, this.seconds, 18.0F) : target;
   }

   void changed(Module module) {
      if (Raven.currentProfile != null) {
         Raven.currentProfile.getModule().saved = false;
      }

      if (module != null) {
         module.guiUpdate();
      }
   }

   void toast(String message) {
      this.toast = message;
      this.toastAt = System.nanoTime();
   }

   static String keyName(int key) {
      if (key == 0) {
         return "None";
      }

      if (key >= 1000) {
         return key == 1069 ? "Wheel up" : (key == 1070 ? "Wheel down" : "Mouse " + (key - 999));
      }

      String name = Keyboard.getKeyName(key);
      return name == null ? "Key " + key : name;
   }

   static String searchKey(String text) {
      StringBuilder key = new StringBuilder(text.length());

      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         if (!Character.isWhitespace(c) && Character.getType(c) != 20) {
            key.append(Character.toLowerCase(c));
         }
      }

      return key.toString();
   }

   static boolean isFavorite(Module module) {
      if (Gui.breezeFavorites == null) {
         return false;
      }

      for (String entry : Gui.breezeFavorites.getEntries()) {
         if (entry.equalsIgnoreCase(module.getName())) {
            return true;
         }
      }

      return false;
   }

   void toggleFavorite(Module module) {
      if (Gui.breezeFavorites != null) {
         if (isFavorite(module)) {
            Gui.breezeFavorites.removeEntry(module.getName());
         } else {
            Gui.breezeFavorites.addEntry(module.getName());
         }

         this.changed(null);
         if (this.tab == 5) {
            this.listDirty = true;
         }
      }
   }

   void item(ItemStack stack, float x, float y, float size) {
      if (stack != null && stack.getItem() != null) {
         GlStateManager.pushMatrix();

         try {
            GlStateManager.translate(x, y, 0.0F);
            GlStateManager.scale(size / 16.0F, size / 16.0F, 1.0F);
            GlStateManager.enableDepth();
            RenderHelper.enableGUIStandardItemLighting();
            GlStateManager.enableRescaleNormal();
            this.mc.getRenderItem().renderItemAndEffectIntoGUI(stack, 0, 0);
         } catch (RuntimeException exception) {
         } finally {
            RenderHelper.disableStandardItemLighting();
            GlStateManager.disableRescaleNormal();
            GlStateManager.disableDepth();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.popMatrix();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
         }
      }
   }

   void avatar(String name, NetworkPlayerInfo info, float x, float y, float size) {
      ResourceLocation skin = PlayerSkinCache.getSkin(name, info);
      if (skin != null) {
         this.mc.getTextureManager().bindTexture(skin);
         float a = this.opacity;
         RoundedUtils.drawRoundTexturedUV(x, y, size, size, size * 0.5F, this.density, 0.125F, 0.125F, 0.25F, 0.25F, 1.0F, 1.0F, 1.0F, a);
         this.mc.getTextureManager().bindTexture(skin);
         RoundedUtils.drawRoundTexturedUV(x, y, size, size, size * 0.5F, this.density, 0.625F, 0.125F, 0.75F, 0.25F, 1.0F, 1.0F, 1.0F, a);
         GlStateManager.enableBlend();
         GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
         GlStateManager.alphaFunc(516, 0.001F);
         GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      }
   }

   NetworkPlayerInfo localInfo() {
      return this.mc.getNetHandler() != null && this.mc.thePlayer != null ? this.mc.getNetHandler().getPlayerInfo(this.mc.thePlayer.getUniqueID()) : null;
   }

   public void draw(Minecraft mc, int width, int height, int mouseX, int mouseY, long now, long openedAt, long closingAt) {
      this.mc = mc;
      this.seconds = this.lastFrame == 0L ? 0.016666668F : Math.max(0.0F, Math.min(0.1F, (float)(now - this.lastFrame) / 1.0E9F));
      this.lastFrame = now;
      float progress = 1.0F;
      if (animated()) {
         progress = closingAt != 0L ? 1.0F - UiMotion.smoothstep((float)(now - closingAt) / 1.7E8F) : UiMotion.ease((float)(now - openedAt) / 2.4E8F);
      }

      this.opacity = progress;
      this.geometry(width, height, progress);
      this.mouseX = (mouseX - this.left) / this.scale;
      this.mouseY = (mouseY - this.top) / this.scale;
      this.refreshFonts();
      if (this.listDirty) {
         this.rebuild();
      }

      this.animate();
      GlStateManager.disableDepth();
      GlStateManager.disableLighting();
      GlStateManager.alphaFunc(516, 0.001F);
      if (Gui.darkBackground != null && Gui.darkBackground.isToggled()) {
         this.pen.setup(this.pixelRatio, 0.0F, 0.0F, this.opacity);
         this.pen.begin();
         this.pen.rect(0.0F, 0.0F, width, height, 1711604745);
         this.pen.end();
      }

      this.blur();
      ClientScreen.setRenderTransform(this.scale, this.left, this.top);
      GlStateManager.pushMatrix();
      GlStateManager.translate(this.left, this.top, 0.0F);
      GlStateManager.scale(this.scale, this.scale, 1.0F);

      try {
         this.pen.setup(this.density, this.left * this.pixelRatio, this.top * this.pixelRatio, this.opacity);
         this.drawShell();
         this.drawSidebar();
         this.drawHeader();
         this.drawContent();
         this.drawToast();
         this.drawOverlay();
         this.drawTooltip();
      } finally {
         this.pen.end();
         this.clipDepth = 0;
         GL11.glDisable(3089);
         GlStateManager.popMatrix();
         GlStateManager.enableTexture2D();
         GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      }
   }

   private void blur() {
      if (!RenderBackend.usesCompatibilityRenderer() && !blurUnavailable && !(this.opacity < 0.05F) && OpenGlHelper.isFramebufferEnabled()) {
         try {
            BlurUtils.prepareBlur();
            RoundedUtils.drawRound(this.left, this.top, 540.0F * this.scale, 344.0F * this.scale, 12.0F * this.scale, -1);
            BlurUtils.blurEnd(2, 2.0F * this.opacity);
         } catch (Throwable failure) {
            blurUnavailable = true;
            this.mc.getFramebuffer().bindFramebuffer(true);
         } finally {
            GlStateManager.enableTexture2D();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            GlStateManager.alphaFunc(516, 0.001F);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
         }
      }
   }

   private void animate() {
      boolean blocked = this.overlay != 0;

      for (int i = 0; i < NAV.length; i++) {
         this.navHover[i] = this.approach(this.navHover[i], !blocked && inside(this.mouseX, this.mouseY, 10.0F, navTop(i), 104.0F, 18.0F) ? 1.0F : 0.0F);
      }

      this.navPill = this.approach(this.navPill, navTop(this.view));

      for (int i = 0; i < UTILITY_X.length; i++) {
         this.utilityHover[i] = this.approach(
            this.utilityHover[i], !blocked && inside(this.mouseX, this.mouseY, UTILITY_X[i] - 9.0F, 320.0F, 18.0F, 17.0F) ? 1.0F : 0.0F
         );
      }

      this.searchFocus = this.approach(this.searchFocus, this.search.focused ? 1.0F : 0.0F);
      this.overlayAmount = this.approach(this.overlayAmount, this.overlay != 0 ? 1.0F : 0.0F);
      this.settingsAmount = this.approach(this.settingsAmount, this.settingsOpen ? 1.0F : 0.0F);
      float maximum = this.listMaximum();
      this.listTarget = Math.max(0.0F, Math.min(maximum, this.listTarget));
      this.listScroll = animated() ? UiMotion.approach(this.listScroll, this.listTarget, this.seconds, 16.0F) : this.listTarget;
      this.listScroll = Math.max(0.0F, Math.min(maximum, this.listScroll));
      this.scrollbarAmount = this.approach(
         this.scrollbarAmount,
         System.nanoTime() - this.lastScrollAt >= 900000000L && !inside(this.mouseX, this.mouseY, 532.0F, 66.0F, 8.0F, 273.0F) ? 0.0F : 1.0F
      );
      if (this.view == 0 && !this.settingsOpen) {
         float x = 129.0F;
         BreezeLayout.Face face = this.face(2, false);

         for (int i = 0; i < TABS.length; i++) {
            this.tabX[i] = x;
            this.tabW[i] = face.width(TABS[i]) + 9;
            this.tabHover[i] = this.approach(this.tabHover[i], !blocked && inside(this.mouseX, this.mouseY, x, 44.0F, this.tabW[i], 18.0F) ? 1.0F : 0.0F);
            x += this.tabW[i] + 5.0F;
         }

         boolean listHover = !blocked && inside(this.mouseX, this.mouseY, 124.0F, 63.0F, 416.0F, 276.0F);
         int first = this.firstCard();
         int last = this.lastCard();

         for (int i = first; i < last; i++) {
            BreezeModuleCard card = this.cards.get(i);
            float y = 66.0F + i * 44.5F - this.listScroll;
            boolean over = listHover && inside(this.mouseX, this.mouseY, 129.0F, y, 407.0F, 39.5F);
            card.animate(this, over, over && this.mouseX >= 519.0F);
         }
      }
   }

   private static float navTop(int index) {
      return 50 + index * 22;
   }

   private int firstCard() {
      return Math.max(0, (int)(this.listScroll / 44.5F));
   }

   private int lastCard() {
      return Math.min(this.cards.size(), this.firstCard() + 6 + 2);
   }

   private float listMaximum() {
      return Math.max(0.0F, this.cards.size() * 44.5F - 5.0F - 273.0F);
   }

   private void rebuild() {
      this.listDirty = false;
      this.cards.clear();
      String query = searchKey(this.search.text);
      this.lastQuery = this.search.text;

      for (Module module : ModuleManager.modules) {
         if (Gui.shouldShowModule(module)
            && this.inTab(module)
            && (
               query.isEmpty()
                  || searchKey(module.getName()).contains(query)
                  || query.length() >= 3 && BreezeDescriptions.of(module).toLowerCase(Locale.ROOT).contains(this.search.text.trim().toLowerCase(Locale.ROOT))
            )) {
            BreezeModuleCard card = this.cardCache.get(module);
            if (card == null) {
               card = new BreezeModuleCard(module);
               this.cardCache.put(module, card);
            }

            this.cards.add(card);
         }
      }

      this.cards.sort(ORDER);
      this.listTarget = Math.max(0.0F, Math.min(this.listMaximum(), this.listTarget));
   }

   private boolean inTab(Module module) {
      category category = module.moduleCategory();
      boolean hud = isHud(module);

      return switch (this.tab) {
         case 0 -> category == category.combat;
         case 1 -> category == category.movement;
         case 2 -> !hud
            && (
               category == category.player
                  || category == category.world
                  || category == category.network
                  || category == category.minigames
                  || category == category.other
                  || category == category.client
            );
         case 3 -> !hud && category == category.render;
         case 4 -> hud;
         case 5 -> isFavorite(module);
         default -> true;
      };
   }

   private static boolean isHud(Module module) {
      String key = searchKey(module.getName());

      for (String name : HUD_MODULES) {
         if (name.equals(key)) {
            return true;
         }
      }

      return false;
   }

   private void drawShell() {
      this.pen.begin();
      this.pen.round(0.0F, 0.0F, 124.0F, 344.0F, 12.0F, 0.0F, 0.0F, 12.0F, -334623470);
      this.pen.round(124.0F, 0.0F, 416.0F, 344.0F, 0.0F, 12.0F, 12.0F, 0.0F, -502329836);
      this.pen.rect(124.0F, 0.0F, 1.0F, 344.0F, -14409177);
      this.pen.rect(125.0F, 39.0F, 415.0F, 1.0F, -14409177);
      this.pen.roundStroke(0.0F, 0.0F, 540.0F, 344.0F, 12.0F, 1.0F, -1724172188);
      this.pen.end();
   }

   private void drawSidebar() {
      this.pen.begin();
      this.pen.logo(14.0F, 11.0F, 49.0F, -10330148);

      for (int i = 0; i < NAV.length; i++) {
         if (i != this.view && this.navHover[i] > 0.01F) {
            this.pen.round(10.0F, navTop(i), 104.0F, 18.0F, 3.0F, BreezePalette.alpha(-14935262, this.navHover[i]));
         }
      }

      this.pen.round(10.0F, this.navPill, 104.0F, 18.0F, 3.0F, -12303938);

      for (int i = 0; i < NAV.length; i++) {
         float active = Math.max(0.0F, 1.0F - Math.abs(this.navPill - navTop(i)) / 22.0F);
         int color = BreezePalette.mix(BreezePalette.mix(-8095080, -2958343, this.navHover[i] * 0.45F), -3616524, active);
         int cutout = BreezePalette.mix(BreezePalette.mix(-15856366, -14935262, this.navHover[i]), -12303938, active);
         this.pen.navIcon(i, 16.0F, navTop(i) + 3.0F, 12.0F, color, cutout);
      }

      this.pen.round(8.0F, 283.0F, 109.0F, 54.0F, 4.0F, -15066852);
      this.pen.round(8.0F, 320.0F, 109.0F, 17.0F, 0.0F, 0.0F, 4.0F, 4.0F, -14343130);
      this.pen.circle(26.8F, 301.0F, 14.0F, -13948622);

      for (int i = 0; i < UTILITY_X.length; i++) {
         if (this.utilityHover[i] > 0.01F) {
            this.pen.round(UTILITY_X[i] - 8.5F, 321.5F, 17.0F, 14.0F, 3.0F, BreezePalette.alpha(-13356486, this.utilityHover[i]));
         }

         int color = BreezePalette.mix(-5726025, -2304280, this.utilityHover[i]);
         if (i == 4) {
            color = BreezePalette.mix(-5726025, -1747350, this.utilityHover[i]);
         }

         this.pen.utilityIcon(i, UTILITY_X[i], 328.5F, i == 0 ? 11.0F : 10.0F, color, BreezePalette.mix(-14343130, -13356486, this.utilityHover[i]));
      }

      this.pen.end();
      String name = this.mc.getSession() == null ? "Player" : this.mc.getSession().getUsername();
      this.avatar(name, this.localInfo(), 12.8F, 287.0F, 28.0F);
      this.text(this.face(5, true), "Breeze", 66.0F, 13.0F, -2366216);
      this.text(this.face(1, false), "b2.6", 66.0F, 26.5F, -6383954);

      for (int i = 0; i < NAV.length; i++) {
         float active = Math.max(0.0F, 1.0F - Math.abs(this.navPill - navTop(i)) / 22.0F);
         int color = BreezePalette.mix(BreezePalette.mix(-8555376, -2958343, this.navHover[i] * 0.4F), -2958343, active);
         this.textMid(this.face(3, i == this.view), NAV[i], 34.0F, navTop(i) + 9.0F, color);
      }

      BreezeLayout.Face nameFace = this.face(1, false);
      BreezeLayout.Face tagFace = this.face(0, true);
      String tag = "User";
      String shown = this.trim(nameFace, name, 72.4F - tagFace.width(tag) - 6.0F);
      this.text(nameFace, shown, 44.6F, 292.6F, -5462853);
      this.text(tagFace, tag, 44.6F + nameFace.width(shown) + 2.6F, 293.4F, -5367319);
      String profile = Raven.currentProfile == null ? "uid: 0" : "profile: " + Raven.currentProfile.getName();
      this.text(nameFace, this.trim(nameFace, profile, 69.4F), 44.6F, 304.2F, -6054990);
   }

   private void drawHeader() {
      this.textMid(this.face(5, true), NAV[this.view], 137.0F, 19.5F, -2234373);
      this.pen.begin();
      this.pen.round(257.5F, 7.0F, 149.0F, 25.0F, 4.5F, -15001316);
      this.pen.roundStroke(257.5F, 7.0F, 149.0F, 25.0F, 4.5F, 1.0F, BreezePalette.mix(-14803936, -13356710, this.searchFocus));
      this.pen.magnifier(264.7F, 14.0F, 11.0F, -5463108);
      boolean clear = !this.search.text.isEmpty();
      if (clear) {
         boolean over = this.hover(388.5F, 7.0F, 18.0F, 25.0F);
         this.pen.close(396.5F, 19.5F, 5.4F, 1.2F, over ? -2563852 : -8752756);
      }

      this.pen.end();
      this.search.draw(this, this.face(2, false), 282.3F, 19.5F, 124.2F - (clear ? 20 : 8), -2563852, "Search...", -8752756);
   }

   private void drawContent() {
      if (this.settingsOpen) {
         this.settings.draw(129.0F, 44.0F, 407.0F, 295.0F);
      } else if (this.view != 0) {
         this.sidebar.draw(this.view, 129.0F, 44.0F, 407.0F, 295.0F);
      } else {
         this.drawTabs();
         this.drawModules();
      }
   }

   private void drawTabs() {
      this.pen.begin();

      for (int i = 0; i < TABS.length; i++) {
         if (i == this.tab) {
            this.pen.round(this.tabX[i], 44.0F, this.tabW[i], 18.0F, 3.0F, -12303938);
         } else {
            this.pen.round(this.tabX[i], 44.0F, this.tabW[i], 18.0F, 3.0F, BreezePalette.mix(-15001058, -14540761, this.tabHover[i]));
            this.pen.roundStroke(this.tabX[i], 44.0F, this.tabW[i], 18.0F, 3.0F, this.pen.pixel(), -14869729);
         }
      }

      this.pen.end();
      BreezeLayout.Face face = this.face(2, false);

      for (int i = 0; i < TABS.length; i++) {
         int color = i == this.tab ? -4274704 : BreezePalette.mix(-8950136, -5989450, this.tabHover[i]);
         this.textMid(face, TABS[i], this.tabX[i] + 4.5F, 53.0F, color);
      }
   }

   private void drawModules() {
      this.clip(125.0F, 63.0F, 415.0F, 276.0F);

      try {
         int first = this.firstCard();
         int last = this.lastCard();
         this.pen.begin();

         for (int i = first; i < last; i++) {
            this.cards.get(i).drawShapes(this, 129.0F, 66.0F + i * 44.5F - this.listScroll, 407.0F);
         }

         this.pen.end();

         for (int i = first; i < last; i++) {
            this.cards.get(i).drawText(this, 129.0F, 66.0F + i * 44.5F - this.listScroll, 407.0F);
         }
      } finally {
         this.unclip();
      }

      if (this.cards.isEmpty()) {
         String message = this.tab == 5 && this.search.text.isEmpty() ? "Middle click a module to add it to your favorites." : "No modules match your search.";
         this.textCenter(this.face(2, false), message, 332.5F, 106.0F, -7436640);
      }

      float maximum = this.listMaximum();
      if (maximum > 0.0F && this.scrollbarAmount > 0.01F) {
         float viewport = 273.0F;
         float content = viewport + maximum;
         float thumb = Math.max(18.0F, viewport * viewport / content);
         float y = 66.0F + (viewport - thumb) * (this.listScroll / maximum);
         this.pen.begin();
         this.pen.round(536.8F, y, 2.0F, thumb, 1.0F, BreezePalette.alpha(-11909290, this.scrollbarAmount));
         this.pen.end();
      }
   }

   private void drawToast() {
      if (this.toast != null) {
         float age = (float)(System.nanoTime() - this.toastAt) / 1.0E9F;
         if (age > 2.8F) {
            this.toast = null;
         } else {
            float alpha = Math.min(1.0F, Math.min(age * 8.0F, (2.8F - age) * 3.0F));
            BreezeLayout.Face face = this.face(2, false);
            float width = face.width(this.toast) + 20;
            float x = 124.0F + (416.0F - width) * 0.5F;
            float y = 310.0F;
            float previous = this.pen.opacity();
            this.pen.opacity(previous * alpha);
            this.pen.begin();
            this.pen.round(x, y, width, 20.0F, 5.0F, -266330329);
            this.pen.roundStroke(x, y, width, 20.0F, 5.0F, this.pen.pixel(), -13356710);
            this.pen.end();
            this.pen.opacity(previous);
            this.textMid(face, this.toast, x + 10.0F, y + 10.0F, BreezePalette.alpha(-2563852, alpha));
         }
      }
   }

   private void drawTooltip() {
      if (this.overlay == 0) {
         for (int i = 0; i < UTILITY_X.length; i++) {
            if (!(this.utilityHover[i] < 0.6F)) {
               BreezeLayout.Face face = this.face(1, false);
               float width = face.width(UTILITY_TIPS[i]) + 12;
               float x = Math.max(4.0F, Math.min(540.0F - width - 4.0F, UTILITY_X[i] - width * 0.5F));
               float y = 304.0F;
               this.pen.begin();
               this.pen.round(x, y, width, 15.0F, 4.0F, BreezePalette.alpha(-182312663, this.utilityHover[i]));
               this.pen.end();
               this.textMid(face, UTILITY_TIPS[i], x + 6.0F, y + 7.5F, BreezePalette.alpha(-2563852, this.utilityHover[i]));
            }
         }
      }
   }

   private void drawOverlay() {
      if (!(this.overlayAmount < 0.01F)) {
         float previous = this.pen.opacity();
         this.pen.opacity(previous * this.overlayAmount);
         float x = 214.0F;
         float y = 86.0F;
         float w = 236.0F;
         float h = this.overlay == 2 ? 150.0F : 112.0F;
         this.pen.begin();
         this.pen.round(0.0F, 0.0F, 540.0F, 344.0F, 12.0F, 12.0F, 12.0F, 12.0F, -1610218231);
         this.pen.round(x, y, w, h, 8.0F, -15330021);
         this.pen.roundStroke(x, y, w, h, 8.0F, 1.0F, -1724172188);
         boolean closeHover = inside(this.mouseX, this.mouseY, x + w - 24.0F, y + 6.0F, 18.0F, 18.0F);
         this.pen.close(x + w - 15.0F, y + 15.0F, 6.0F, 1.2F, closeHover ? -2563852 : -7436640);
         if (this.overlay == 1) {
            this.pen.logo(x + 14.0F, y + 14.0F, 34.0F, -10330148);
         }

         this.pen.end();
         this.pen.opacity(previous);
         int text = BreezePalette.alpha(-2563852, this.overlayAmount);
         int muted = BreezePalette.alpha(-7436640, this.overlayAmount);
         BreezeLayout.Face title = this.face(4, true);
         BreezeLayout.Face body = this.face(2, false);
         if (this.overlay == 1) {
            this.text(title, "Breeze", x + 56.0F, y + 16.0F, text);
            this.text(this.face(1, false), "RavenInjection 1.2.15+build.17.rev.10", x + 56.0F, y + 31.0F, muted);
            this.textMid(body, "Community links are listed in the project README.", x + 14.0F, y + 62.0F, text);
            this.textMid(body, "Profiles and scripts sync from the Cloud tab.", x + 14.0F, y + 78.0F, muted);
            this.textMid(body, "Click anywhere to close.", x + 14.0F, y + 94.0F, muted);
         } else {
            this.text(title, "Shortcuts", x + 14.0F, y + 14.0F, text);
            String[] lines = new String[]{
               "Left click a module to toggle it.",
               "Right click or the dots open its settings.",
               "Middle click adds a module to favorites.",
               "Ctrl+F focuses the search bar.",
               "Right click a choice to step backwards.",
               "Escape goes back, then closes the GUI."
            };

            for (int i = 0; i < lines.length; i++) {
               this.textMid(body, lines[i], x + 14.0F, y + 44.0F + i * 16, i % 2 == 0 ? text : muted);
            }
         }
      }
   }

   public void click(int mouseX, int mouseY, int button) {
      float x = (mouseX - this.left) / this.scale;
      float y = (mouseY - this.top) / this.scale;
      this.mouseX = x;
      this.mouseY = y;
      if (this.overlay != 0) {
         this.overlay = 0;
      } else if (this.settingsOpen && this.settings.capturing()) {
         this.settings.click(x, y, button);
      } else if (this.view == 6 && !this.settingsOpen && this.sidebar.capturing()) {
         this.sidebar.click(this.view, x, y, button);
      } else {
         boolean searchHit = inside(x, y, 257.5F, 7.0F, 149.0F, 25.0F);
         if (searchHit) {
            if (button != 1 && (this.search.text.isEmpty() || !(x >= 388.5F))) {
               this.search.click(this.face(2, false), x - 257.5F - 24.8F);
            } else {
               this.search.set("");
               this.searchChanged();
               this.search.focus();
            }

            this.settings.unfocus();
            this.sidebar.unfocus();
         } else {
            this.search.focused = false;
            if (x < 124.0F) {
               this.clickSidebar(x, y, button);
            } else if (!inside(x, y, 0.0F, 0.0F, 540.0F, 344.0F)) {
               this.settings.unfocus();
               this.sidebar.unfocus();
            } else if (this.settingsOpen) {
               this.settings.click(x, y, button);
            } else if (this.view != 0) {
               this.sidebar.click(this.view, x, y, button);
            } else {
               for (int i = 0; i < TABS.length; i++) {
                  if (inside(x, y, this.tabX[i], 44.0F, this.tabW[i], 18.0F)) {
                     if (this.tab != i) {
                        this.tab = i;
                        this.listDirty = true;
                        this.listTarget = this.listScroll = 0.0F;
                     }

                     return;
                  }
               }

               if (inside(x, y, 124.0F, 63.0F, 416.0F, 276.0F)) {
                  int first = this.firstCard();
                  int last = this.lastCard();

                  for (int i = first; i < last; i++) {
                     BreezeModuleCard card = this.cards.get(i);
                     float cardY = 66.0F + i * 44.5F - this.listScroll;
                     int zone = card.zone(x, y, 129.0F, cardY, 407.0F);
                     if (zone != 0) {
                        Module module = card.module;
                        card.press();
                        if (button == 2) {
                           this.toggleFavorite(module);
                           this.toast(
                              isFavorite(module)
                                 ? "Added " + module.getDisplayName() + " to favorites"
                                 : "Removed " + module.getDisplayName() + " from favorites"
                           );
                        } else if (button == 1 || zone == 3) {
                           this.openSettings(module);
                        } else if (button == 0) {
                           if (module instanceof Detach) {
                              this.screen.requestUnloadConfirmation();
                           } else if (module.canBeEnabled()) {
                              module.toggle();
                              this.changed(module);
                           } else {
                              this.openSettings(module);
                           }
                        }

                        return;
                     }
                  }
               }
            }
         }
      }
   }

   private void clickSidebar(float x, float y, int button) {
      this.settings.unfocus();
      this.sidebar.unfocus();
      if (button == 0) {
         for (int i = 0; i < NAV.length; i++) {
            if (inside(x, y, 10.0F, navTop(i), 104.0F, 18.0F)) {
               if (this.settingsOpen) {
                  this.closeSettings();
               }

               if (this.view != i) {
                  this.view = i;
                  this.sidebar.show(i);
               }

               return;
            }
         }

         for (int i = 0; i < UTILITY_X.length; i++) {
            if (inside(x, y, UTILITY_X[i] - 9.0F, 320.0F, 18.0F, 17.0F)) {
               switch (i) {
                  case 0:
                     this.overlay = 1;
                     break;
                  case 1:
                     this.overlay = 2;
                     break;
                  case 2:
                     this.editHud();
                     break;
                  case 3:
                     this.reloadContent();
                     break;
                  case 4:
                     this.screen.requestUnloadConfirmation();
               }

               return;
            }
         }
      }
   }

   private void editHud() {
      Module hud = Raven.moduleManager == null ? null : ModuleManager.getModule("HUD");
      if (hud != null) {
         for (Setting setting : hud.getSettings()) {
            if (setting instanceof ButtonSetting button && button.isMethodButton && button.getName().toLowerCase(Locale.ROOT).contains("edit")) {
               button.runMethod();
               return;
            }
         }

         this.openSettings(hud);
      }
   }

   private void reloadContent() {
      int scripts = 0;
      int profiles = 0;
      if (Raven.scriptManager != null) {
         Raven.scriptManager.loadScripts();
         scripts = Raven.scriptManager.scripts.size();
      }

      if (Raven.profileManager != null) {
         Raven.profileManager.loadProfiles(false);
         profiles = Raven.profileManager.profiles.size();
      }

      this.screen.refreshAfterProfileLoad();
      this.toast("Reloaded " + scripts + (scripts == 1 ? " script" : " scripts") + " and " + profiles + (profiles == 1 ? " profile" : " profiles"));
   }

   public void release(int mouseX, int mouseY, int button) {
      this.settings.release(button);
      this.sidebar.release(button);
   }

   public void scroll(int mouseX, int mouseY, int wheel) {
      float x = (mouseX - this.left) / this.scale;
      float y = (mouseY - this.top) / this.scale;
      if (this.overlay == 0) {
         if (this.settingsOpen) {
            this.settings.scroll(x, y, wheel);
         } else if (this.view != 0) {
            this.sidebar.scroll(this.view, x, y, wheel);
         } else if (inside(x, y, 124.0F, 63.0F, 416.0F, 276.0F)) {
            this.listTarget = Math.max(0.0F, Math.min(this.listMaximum(), this.listTarget - wheel / 120.0F * scrollStep()));
            this.lastScrollAt = System.nanoTime();
         }
      }
   }

   static float scrollStep() {
      return Gui.scrollSpeed == null ? 30.0F : (float)Math.max(12.0, Gui.scrollSpeed.getInput() * 1.5);
   }

   public boolean keyTyped(char character, int key) {
      if (this.overlay != 0) {
         if (key == 1) {
            this.overlay = 0;
            return true;
         } else {
            return false;
         }
      } else {
         if (this.settingsOpen && this.settings.key(character, key)) {
            return true;
         }

         if (!this.settingsOpen && this.view != 0 && this.sidebar.key(this.view, character, key)) {
            return true;
         }

         if (key == 33 && GuiScreen.isCtrlKeyDown()) {
            this.settings.unfocus();
            this.sidebar.unfocus();
            this.search.focus();
            this.search.cursor = this.search.text.length();
            return true;
         }

         if (this.search.focused) {
            if (key == 1) {
               if (!this.search.text.isEmpty()) {
                  this.search.set("");
                  this.searchChanged();
                  return true;
               } else if (this.settingsOpen) {
                  this.closeSettings();
                  return true;
               } else {
                  return false;
               }
            } else if (key != 28 && key != 156) {
               String before = this.search.text;
               if (this.search.key(character, key)) {
                  if (!before.equals(this.search.text)) {
                     this.searchChanged();
                  }

                  return true;
               } else {
                  return false;
               }
            } else {
               this.search.focused = false;
               if (this.view == 0 && !this.settingsOpen && !this.cards.isEmpty() && !this.search.text.isEmpty()) {
                  this.openSettings(this.cards.get(0).module);
               }

               return true;
            }
         } else if (key == 1) {
            if (this.settingsOpen) {
               this.closeSettings();
               return true;
            } else {
               return false;
            }
         } else if (!this.settingsOpen && ChatAllowedCharacters.isAllowedCharacter(character) && character != ' ' && !GuiKeyBinding.keyboard(key)) {
            this.search.focus();
            this.search.cursor = this.search.text.length();
            String before = this.search.text;
            this.search.key(character, key);
            if (!before.equals(this.search.text)) {
               this.searchChanged();
            }

            return true;
         } else {
            return false;
         }
      }
   }

   private void searchChanged() {
      if (!this.lastQuery.equals(this.search.text)) {
         if (this.settingsOpen) {
            this.closeSettings();
         }

         this.listDirty = true;
         this.listTarget = this.listScroll = 0.0F;
         this.sidebar.searchChanged(this.search.text);
      }
   }

   String query() {
      return this.search.text;
   }

   static final class Face {
      AtlasText atlas;
      final float size;
      int frame;

      Face(AtlasText atlas, float size) {
         this.atlas = atlas;
         this.size = size;
      }

      int width(String text) {
         return text != null && !text.isEmpty() ? this.atlas.getStringWidth(text) : 0;
      }
   }

   static final class Field {
      String text = "";
      int cursor;
      boolean focused;
      private final int max;
      private float offset;
      private long blink = System.nanoTime();

      Field(int max) {
         this.max = max;
      }

      void set(String value) {
         this.text = value == null ? "" : (value.length() > this.max ? value.substring(0, this.max) : value);
         this.cursor = this.text.length();
         this.offset = 0.0F;
      }

      void focus() {
         this.focused = true;
         this.blink = System.nanoTime();
      }

      boolean key(char character, int key) {
         if (!this.focused) {
            return false;
         }

         this.blink = System.nanoTime();
         boolean ctrl = GuiScreen.isCtrlKeyDown();
         switch (key) {
            case 14:
               if (this.cursor > 0) {
                  int start = ctrl ? this.wordStart() : this.cursor - 1;
                  this.text = this.text.substring(0, start) + this.text.substring(this.cursor);
                  this.cursor = start;
               }

               return true;
            case 199:
               this.cursor = 0;
               return true;
            case 203:
               this.cursor = Math.max(0, ctrl ? this.wordStart() : this.cursor - 1);
               return true;
            case 205:
               this.cursor = Math.min(this.text.length(), this.cursor + 1);
               return true;
            case 207:
               this.cursor = this.text.length();
               return true;
            case 211:
               if (this.cursor < this.text.length()) {
                  this.text = this.text.substring(0, this.cursor) + this.text.substring(this.cursor + 1);
               }

               return true;
            default:
               if (ctrl && key == 47) {
                  this.insert(ChatAllowedCharacters.filterAllowedCharacters(GuiScreen.getClipboardString()));
                  return true;
               } else if (ctrl && key == 46) {
                  GuiScreen.setClipboardString(this.text);
                  return true;
               } else if (ctrl && key == 30) {
                  this.cursor = this.text.length();
                  return true;
               } else if (ChatAllowedCharacters.isAllowedCharacter(character)) {
                  this.insert(String.valueOf(character));
                  return true;
               } else {
                  return false;
               }
         }
      }

      private int wordStart() {
         int index = this.cursor;

         while (index > 0 && this.text.charAt(index - 1) == ' ') {
            index--;
         }

         while (index > 0 && this.text.charAt(index - 1) != ' ') {
            index--;
         }

         return index;
      }

      private void insert(String value) {
         if (value != null && !value.isEmpty()) {
            int room = this.max - this.text.length();
            if (room > 0) {
               if (value.length() > room) {
                  value = value.substring(0, room);
               }

               this.text = this.text.substring(0, this.cursor) + value + this.text.substring(this.cursor);
               this.cursor = this.cursor + value.length();
            }
         }
      }

      void click(BreezeLayout.Face face, float relativeX) {
         float target = relativeX + this.offset;
         int best = 0;
         float bestDistance = Float.MAX_VALUE;

         for (int i = 0; i <= this.text.length(); i++) {
            float distance = Math.abs(face.width(this.text.substring(0, i)) - target);
            if (distance < bestDistance) {
               bestDistance = distance;
               best = i;
            }
         }

         this.cursor = best;
         this.focus();
      }

      void draw(BreezeLayout ui, BreezeLayout.Face face, float x, float centerY, float width, int color, String placeholder, int placeholderColor) {
         float caret = face.width(this.text.substring(0, Math.min(this.cursor, this.text.length())));
         if (caret - this.offset > width - 2.0F) {
            this.offset = caret - width + 2.0F;
         }

         if (caret - this.offset < 0.0F) {
            this.offset = caret;
         }

         if (face.width(this.text) - this.offset < width - 2.0F) {
            this.offset = Math.max(0.0F, face.width(this.text) - width + 2.0F);
         }

         float height = face.size * 1.5F;
         ui.clip(x - 1.0F, centerY - height * 0.5F, width + 2.0F, height);

         try {
            if (this.text.isEmpty()) {
               if (placeholder != null) {
                  ui.textMid(face, placeholder, x, centerY, placeholderColor);
               }
            } else {
               ui.textMid(face, this.text, x - this.offset, centerY, color);
            }

            if (this.focused && (System.nanoTime() - this.blink) / 530000000L % 2L == 0L) {
               ui.pen.begin();
               ui.pen.rect(x + caret - this.offset, centerY - face.size * 0.45F, Math.max(ui.pen.pixel(), 0.7F), face.size * 0.9F, color);
               ui.pen.end();
            }
         } finally {
            ui.unclip();
         }
      }
   }
}
